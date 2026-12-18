package app.pwdr.tracking

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Collections

class SerialWriterTest {

    @Test
    fun laterJobWaitsForSlowerEarlierJob() = runTest {
        val writer = SerialWriter(backgroundScope)
        val log = mutableListOf<String>()
        writer.submit { delay(500); log += "punkte" }
        val done = writer.submit { log += "abschluss" }
        done.join()
        assertEquals(listOf("punkte", "abschluss"), log)
    }

    @Test
    fun failedOrCancelledJobDoesNotBlockLaterOnes() = runTest {
        val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.CoroutineExceptionHandler { _, _ -> })
        val writer = SerialWriter(scope)
        val log = mutableListOf<String>()
        writer.submit { error("Datenbankfehler") }
        val slow = writer.submit { delay(10_000); log += "nie" }
        slow.cancel()
        writer.submit { log += "weiter" }.join()
        assertEquals(listOf("weiter"), log)
        scope.cancel()
    }

    /** Wie im Dienst: mehrere Threads (Dispatchers.Default), Aufträge unterschiedlich lang. */
    @Test
    fun orderHoldsOnMultiThreadedDispatcher() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val writer = SerialWriter(scope)
        val log = Collections.synchronizedList(mutableListOf<Int>())
        val jobs = (0 until 50).map { i ->
            writer.submit {
                if (i % 3 == 0) delay(2)
                log += i
            }
        }
        jobs.last().join()
        assertEquals((0 until 50).toList(), log.toList())
        scope.cancel()
    }
}
