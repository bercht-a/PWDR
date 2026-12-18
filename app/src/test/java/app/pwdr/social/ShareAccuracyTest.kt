package app.pwdr.social

import app.pwdr.social.ShareAccuracyGate.Decision
import app.pwdr.tracking.haversineM
import app.pwdr.voice.ProximityAnnouncer
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ShareAccuracyTest {

    private val t0 = 1_000_000L
    private fun at(sec: Long) = t0 + sec * 1000

    @Test
    fun preciseOrUnknownAccuracyIsSentImmediately() {
        val g = ShareAccuracyGate()
        assertEquals(Decision.PRECISE, g.decide(8f, at(0)))
        assertEquals(Decision.PRECISE, g.decide(50f, at(1)))
        assertEquals(Decision.PRECISE, g.decide(null, at(2)))
        assertNull(g.note(Decision.PRECISE, 8f))
    }

    @Test
    fun coarseOnlyAfterTwoMinutesWithoutPreciseFix() {
        val g = ShareAccuracyGate()
        assertEquals(Decision.PRECISE, g.decide(10f, at(0)))
        assertEquals(Decision.SKIP, g.decide(200f, at(30)))
        assertEquals(Decision.SKIP, g.decide(200f, at(119)))
        assertEquals(Decision.COARSE, g.decide(200f, at(120)))
        assertEquals(Decision.COARSE, g.decide(400f, at(200)))
        // Wieder genau: die Wartezeit beginnt von vorn.
        assertEquals(Decision.PRECISE, g.decide(12f, at(210)))
        assertEquals(Decision.SKIP, g.decide(200f, at(250)))
        assertEquals(Decision.COARSE, g.decide(200f, at(330)))
    }

    @Test
    fun waitingStartsWithFirstFixWhenNeverPrecise() {
        val g = ShareAccuracyGate()
        assertEquals(Decision.SKIP, g.decide(300f, at(0)))
        assertEquals(Decision.SKIP, g.decide(300f, at(60)))
        assertEquals(Decision.COARSE, g.decide(300f, at(120)))
    }

    @Test
    fun beyondCoarseLimitIsNeverSent() {
        val g = ShareAccuracyGate()
        g.decide(800f, at(0))
        assertEquals(Decision.SKIP, g.decide(800f, at(600)))
        assertEquals("GPS zu ungenau: 800 m", g.note(Decision.SKIP, 800f))
        assertEquals("GPS zu ungenau: 120 m, ungefähre Position nach 2 min", g.note(Decision.SKIP, 120f))
        assertEquals("GPS ungenau: 120 m, ungefähre Position geteilt", g.note(Decision.COARSE, 120f))
    }

    @Test
    fun resetRestartsWaiting() {
        val g = ShareAccuracyGate()
        g.decide(200f, at(0))
        assertEquals(Decision.COARSE, g.decide(200f, at(130)))
        g.reset()
        assertEquals(Decision.SKIP, g.decide(200f, at(140)))
    }

    // ------------------------------------------------------------ Empfang: Karte und Annäherung

    private val now = Instant.parse("2026-12-18T12:00:00Z").toEpochMilli()
    private val ts = Instant.ofEpochMilli(now - 5_000).toString()
    private val anna = Friend("a", "Anna", null, "#FF5A5F", "accepted")
    private val ben = Friend("b", "Ben", null, "#2EC4B6", "accepted")
    private val live = mapOf(
        "a" to LiveRow(userId = "a", lat = 46.4, lon = 7.7, accuracy = 8.0, updatedAt = ts),
        "b" to LiveRow(userId = "b", lat = 46.5, lon = 7.8, accuracy = 304.0, updatedAt = ts),
    )

    @Test
    fun coarseFriendIsDimmedAndLabelled() {
        val m = FriendsOnMap.markers(live, listOf(anna, ben), now).associateBy { it.id }
        assertFalse(m.getValue("a").coarse)
        assertTrue(m.getValue("b").coarse)
        assertNull(FriendsOnMap.accuracyText(m.getValue("a")))
        assertEquals("ungefähr ±300 m", FriendsOnMap.accuracyText(m.getValue("b")))

        val features = JSONObject(FriendsOnMap.geoJson(m.values.toList())).getJSONArray("features")
        val props = (0 until features.length()).map { features.getJSONObject(it).getJSONObject("properties") }
            .associateBy { it.getString("name") }
        assertFalse(props.getValue("Anna").getBoolean("dim"))
        assertTrue(props.getValue("Ben").getBoolean("coarse"))
        assertTrue(props.getValue("Ben").getBoolean("dim"))
    }

    @Test
    fun accuracyCircleOnlyForCoarseWithRadiusInMetres() {
        val markers = FriendsOnMap.markers(live, listOf(anna, ben), now)
        val features = JSONObject(FriendsOnMap.accuracyGeoJson(markers)).getJSONArray("features")
        assertEquals(1, features.length())
        val f = features.getJSONObject(0)
        assertEquals("#2EC4B6", f.getJSONObject("properties").getString("color"))
        val ring = f.getJSONObject("geometry").getJSONArray("coordinates").getJSONArray(0)
        assertEquals(ring.getJSONArray(0).toString(), ring.getJSONArray(ring.length() - 1).toString())
        for (i in 0 until ring.length()) {
            val p = ring.getJSONArray(i)
            val d = haversineM(46.5, 7.8, p.getDouble(1), p.getDouble(0))
            assertEquals(304.0, d, 3.0)
        }
    }

    @Test
    fun proximityIgnoresCoarsePositions() {
        val ids = ProximityAnnouncer.nearbyFrom(listOf(anna, ben), live).map { it.id }
        assertEquals(listOf("a"), ids)
    }
}
