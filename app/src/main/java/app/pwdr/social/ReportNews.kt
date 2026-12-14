package app.pwdr.social

import app.pwdr.tracking.haversineM
import app.pwdr.voice.Detail
import app.pwdr.voice.SpeechText
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Eine neue Meldung mit Abstand und Richtung vom eigenen Standort. */
data class ReportNewsItem(val row: ReportRow, val distanceM: Double, val direction: String)

/**
 * Erkennt neue Meldungen anderer Nutzer in der Nähe, für Benachrichtigung und Ansage während der Aufzeichnung.
 * Die erste Liste gilt als bekannt (sonst gäbe es beim Start eine Flut). Danach ist jede Meldung genau einmal neu.
 * Unabhängig von Android, die Uhr wird übergeben.
 */
class ReportNews(private val radiusM: Double = RADIUS_M) {
    private val seen = HashSet<String>()
    private var primed = false

    fun onList(rows: List<ReportRow>, lat: Double, lon: Double, nowMs: Long): List<ReportNewsItem> {
        val active = ReportsOnMap.active(rows, nowMs)
        if (!primed) {
            primed = true
            active.forEach { seen += it.id }
            return emptyList()
        }
        val out = ArrayList<ReportNewsItem>()
        for (r in active.sortedBy { it.createdAt }) {
            if (!seen.add(r.id) || r.mine) continue
            val d = haversineM(lat, lon, r.lat, r.lon)
            if (d > radiusM) continue
            out += ReportNewsItem(r, d, direction(lat, lon, r.lat, r.lon))
        }
        return out
    }

    companion object {
        /** Weiter weg liegt meist ein anderes Skigebiet. */
        const val RADIUS_M = 8_000.0

        private val DIRS = listOf("nördlich", "nordöstlich", "östlich", "südöstlich", "südlich", "südwestlich", "westlich", "nordwestlich")

        /** Himmelsrichtung von A nach B in acht Stufen ("nordwestlich"). */
        fun direction(lat1: Double, lon1: Double, lat2: Double, lon2: Double): String {
            val p1 = Math.toRadians(lat1)
            val p2 = Math.toRadians(lat2)
            val dl = Math.toRadians(lon2 - lon1)
            val y = sin(dl) * cos(p2)
            val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
            val deg = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
            return DIRS[((deg / 45.0).roundToInt()) % 8]
        }

        private fun who(r: ReportRow) = r.authorName?.takeIf { it.isNotBlank() } ?: "Jemand"

        private fun where(item: ReportNewsItem) =
            if (item.distanceM < 100) "hier in der Nähe" else "${SpeechText.distance(item.distanceM)} ${item.direction}"

        /** "Mia meldet Mittagessen, 800 Meter nordwestlich: Burger auf der Hockenalp." */
        fun speech(item: ReportNewsItem, detail: Detail = Detail.NORMAL): String {
            val type = ReportType.of(item.row.type).label
            val text = item.row.text?.trim()?.takeIf { it.isNotEmpty() }
            return when (detail) {
                Detail.SHORT -> "${who(item.row)}: $type."
                Detail.NORMAL, Detail.LONG ->
                    "${who(item.row)} meldet $type, ${where(item)}" + (if (text != null) ": $text" else "") + "."
            }
        }

        /** Titel der Benachrichtigung: "Mia: Mittagessen". */
        fun title(item: ReportNewsItem) = "${who(item.row)}: ${ReportType.of(item.row.type).label}"

        /** Text der Benachrichtigung: "800 m nordwestlich · Burger auf der Hockenalp". */
        fun body(item: ReportNewsItem): String {
            val d = item.distanceM
            val dist = when {
                d < 100 -> "Hier in der Nähe"
                d < 1000 -> "${(Math.round(d / 50.0) * 50).toInt()} m ${item.direction}"
                else -> String.format(java.util.Locale.GERMAN, "%.1f km %s", d / 1000.0, item.direction)
            }
            val text = item.row.text?.trim()?.takeIf { it.isNotEmpty() }
            return if (text != null) "$dist · $text" else dist
        }
    }
}
