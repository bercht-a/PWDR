package app.pwdr.social

import app.pwdr.voice.Detail
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportNewsTest {
    private val now = parseInstantMs("2026-12-14T11:00:00+00:00")

    private fun row(
        id: String,
        lat: Double = 46.41,
        lon: Double = 7.70,
        type: String = "lunch",
        text: String? = null,
        mine: Boolean = false,
        author: String? = "Mia",
        expires: String = "2026-12-14T13:00:00+00:00",
    ) = ReportRow(id, type, lat, lon, text, "2026-12-14T10:30:00+00:00", expires, mine = mine, authorName = author)

    @Test fun firstListIsBaselineWithoutNews() {
        val n = ReportNews()
        assertTrue(n.onList(listOf(row("a")), 46.40, 7.70, now).isEmpty())
        assertTrue(n.onList(listOf(row("a")), 46.40, 7.70, now).isEmpty())
    }

    @Test fun newReportIsNewExactlyOnce() {
        val n = ReportNews()
        n.onList(emptyList(), 46.40, 7.70, now)
        assertEquals(listOf("b"), n.onList(listOf(row("b")), 46.40, 7.70, now).map { it.row.id })
        assertTrue(n.onList(listOf(row("b")), 46.40, 7.70, now).isEmpty())
    }

    @Test fun ownFarAndExpiredReportsAreSkipped() {
        val n = ReportNews()
        n.onList(emptyList(), 46.40, 7.70, now)
        val rows = listOf(
            row("mine", mine = true),
            row("far", lat = 46.60),
            row("old", expires = "2026-12-14T10:59:00+00:00"),
            row("ok"),
        )
        assertEquals(listOf("ok"), n.onList(rows, 46.40, 7.70, now).map { it.row.id })
    }

    @Test fun directionInEightSteps() {
        assertEquals("nördlich", ReportNews.direction(46.40, 7.70, 46.41, 7.70))
        assertEquals("östlich", ReportNews.direction(46.40, 7.70, 46.40, 7.72))
        assertEquals("südwestlich", ReportNews.direction(46.40, 7.70, 46.39, 7.685))
        assertEquals("nordwestlich", ReportNews.direction(46.40, 7.70, 46.41, 7.685))
    }

    @Test fun speechSaysWhoWhereWhat() {
        val n = ReportNews()
        n.onList(emptyList(), 46.40, 7.70, now)
        val item = n.onList(listOf(row("a", text = "Burger auf der Hockenalp")), 46.40, 7.70, now).single()
        assertEquals("Mia meldet Mittagessen, 1,1 Kilometer nördlich: Burger auf der Hockenalp.", ReportNews.speech(item))
        assertEquals("Mia: Mittagessen.", ReportNews.speech(item, Detail.SHORT))
        assertEquals("Mia: Mittagessen", ReportNews.title(item))
        assertEquals("1,1 km nördlich · Burger auf der Hockenalp", ReportNews.body(item))
    }

    @Test fun withoutNameSaysJemand() {
        val item = ReportNewsItem(row("a", type = "queue", author = null), 420.0, "südlich")
        assertEquals("Jemand meldet Hier ist viel los, 400 Meter südlich.", ReportNews.speech(item))
        assertEquals("400 m südlich", ReportNews.body(item))
    }

    @Test fun veryCloseSaysHere() {
        val item = ReportNewsItem(row("a", type = "apres"), 40.0, "östlich")
        assertEquals("Mia meldet Après-Ski, hier in der Nähe.", ReportNews.speech(item))
    }
}
