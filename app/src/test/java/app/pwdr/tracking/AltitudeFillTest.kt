package app.pwdr.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AltitudeFillTest {

    private fun s(t: Long) = Sample(timeMs = t * 1000, lat = 46.0, lon = 7.0, altM = 0.0, speedMs = 0.0)

    @Test
    fun pointsWithoutAltitudeWaitForFirstAltitudeAndGetIt() {
        val fill = AltitudeFill()
        assertTrue(fill.offer(s(1), null).isEmpty())
        assertTrue(fill.offer(s(2), null).isEmpty())
        assertFalse(fill.hasAltitude)

        val out = fill.offer(s(3), 2012.0)
        assertTrue(fill.hasAltitude)
        assertEquals(listOf(1000L, 2000L, 3000L), out.map { it.timeMs })
        assertTrue(out.all { it.altM == 2012.0 })
    }

    @Test
    fun laterMissingAltitudeKeepsLastKnown() {
        val fill = AltitudeFill()
        fill.offer(s(1), 2000.0)
        fill.offer(s(2), 1995.0)
        val out = fill.offer(s(3), null)
        assertEquals(1, out.size)
        assertEquals(1995.0, out[0].altM, 0.0)
    }

    @Test
    fun noArtificialClimbFromZero() {
        // Früher: erste Punkte bei 0 m, dann Sprung auf 2000 m → ~2000 Hm Aufstieg in der Auswertung.
        val fill = AltitudeFill()
        val samples = mutableListOf<Sample>()
        for (t in 1L..5L) samples += fill.offer(s(t), null)
        samples += fill.offer(s(6), 2000.0)
        samples += fill.offer(s(7), 2000.0)
        assertEquals(7, samples.size)
        assertEquals(0.0, samples.maxOf { it.altM } - samples.minOf { it.altM }, 0.0)
        val st = SegmentStatsCalculator.compute(samples)
        assertTrue("Aufstieg ${st.vertUpM}", st.vertUpM < 1.0)
    }

    @Test
    fun pendingIsCappedDroppingOldest() {
        val fill = AltitudeFill(maxPending = 3)
        for (t in 1L..5L) fill.offer(s(t), null)
        val out = fill.offer(s(6), 1800.0)
        assertEquals(listOf(3000L, 4000L, 5000L, 6000L), out.map { it.timeMs })
    }
}
