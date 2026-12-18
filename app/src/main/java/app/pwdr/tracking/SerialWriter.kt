package app.pwdr.tracking

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Führt Schreibaufträge strikt in der Reihenfolge aus, in der sie eingereicht wurden: jeder Auftrag wartet,
 * bis der vorige fertig ist (auch wenn dieser fehlschlug oder abgebrochen wurde). So kann zum Beispiel das
 * Beenden einer Aufzeichnung nicht vor dem Speichern der letzten Punkte laufen.
 */
class SerialWriter(private val scope: CoroutineScope) {
    private var last: Job? = null

    @Synchronized
    fun submit(block: suspend () -> Unit): Job {
        val prev = last
        val job = scope.launch {
            prev?.join()
            block()
        }
        last = job
        return job
    }
}
