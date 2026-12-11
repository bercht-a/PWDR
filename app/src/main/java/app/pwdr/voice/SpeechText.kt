package app.pwdr.voice

import java.util.Locale

/**
 * Sprechtexte auf Deutsch (PLAN.md 5b, "Texte natürlich halten"): Einheiten ausgeschrieben, kurze Sätze,
 * Dezimalkomma. Zahlen werden als Ziffern übergeben, die deutsche Stimme liest sie vor.
 */
object SpeechText {
    private val DE = Locale.GERMAN

    fun kmh(speedMs: Double): Int = Math.round(speedMs * 3.6).toInt()

    fun speed(kmh: Int, detail: Detail = Detail.NORMAL) = when (detail) {
        Detail.SHORT -> "$kmh."
        Detail.NORMAL -> "$kmh Kilometer pro Stunde."
        Detail.LONG -> "Du fährst $kmh Kilometer pro Stunde."
    }

    fun record(kmh: Int, detail: Detail = Detail.NORMAL) = when (detail) {
        Detail.SHORT -> "Rekord, $kmh."
        Detail.NORMAL -> "Neuer Rekord: $kmh Kilometer pro Stunde."
        Detail.LONG -> "Neuer Tagesrekord: $kmh Kilometer pro Stunde."
    }

    fun onDemand(currentKmh: Int, maxKmh: Int, detail: Detail = Detail.NORMAL) = when (detail) {
        Detail.SHORT -> "$currentKmh, Spitze $maxKmh."
        Detail.NORMAL -> "Aktuell $currentKmh, Höchstwert $maxKmh."
        Detail.LONG -> "Aktuell $currentKmh Kilometer pro Stunde, Höchstwert heute $maxKmh Kilometer pro Stunde."
    }

    /** [runNumber]: wievielte Abfahrt des Tages, nur für die ausführliche Ansage (null = weglassen). */
    fun runEnd(distanceM: Double, vertDownM: Double, maxKmh: Int, detail: Detail = Detail.NORMAL, runNumber: Int? = null) =
        when (detail) {
            Detail.SHORT -> "${Math.round(vertDownM)} Höhenmeter, Spitze $maxKmh."
            Detail.NORMAL -> "Abfahrt beendet. ${distance(distanceM)}, ${Math.round(vertDownM)} Höhenmeter, Höchstwert $maxKmh."
            Detail.LONG -> {
                val head = if (runNumber != null && runNumber > 0) "Abfahrt Nummer $runNumber beendet." else "Abfahrt beendet."
                "$head ${distance(distanceM)}, ${Math.round(vertDownM)} Höhenmeter, Höchstwert $maxKmh Kilometer pro Stunde."
            }
        }

    fun daySummary(runs: Int, vertDownM: Double, maxKmh: Int, detail: Detail = Detail.NORMAL): String {
        val runText = if (runs == 1) "Eine Abfahrt" else "$runs Abfahrten"
        val vert = "${Math.round(vertDownM)} Höhenmeter"
        return when (detail) {
            Detail.SHORT -> "$runText, $vert."
            Detail.NORMAL -> "$runText, $vert, Höchstwert $maxKmh."
            Detail.LONG -> "Heute bisher: ${if (runs == 1) "eine Abfahrt" else "$runs Abfahrten"}, $vert, " +
                "Höchstwert $maxKmh Kilometer pro Stunde."
        }
    }

    /**
     * "Marco ist 150 Meter entfernt." Bei der engsten Stufe mit "Achtung, " davor. Kurz: "Marco, 150 Meter." Eine
     * Warnung wird nie gekürzt.
     */
    fun friendNear(name: String, distanceM: Double, safety: Boolean, detail: Detail = Detail.NORMAL): String {
        if (detail == Detail.SHORT && !safety) return "$name, ${distance(distanceM)}."
        val text = "$name ist ${distance(distanceM)} entfernt."
        return if (safety) "Achtung, $text" else text
    }

    /** "Marco und Lena sind in der Nähe." und "Marco, Lena und Tom sind in der Nähe." */
    fun friendsNear(names: List<String>, safety: Boolean): String {
        val list = when (names.size) {
            1 -> names[0]
            2 -> "${names[0]} und ${names[1]}"
            else -> names.dropLast(1).joinToString(", ") + " und " + names.last()
        }
        val verb = if (names.size == 1) "ist" else "sind"
        val text = "$list $verb in der Nähe."
        return if (safety) "Achtung, $text" else text
    }

    /** Unter 200 m auf 10 m, bis 1 km auf 50 m, darüber Kilometer mit einer Nachkommastelle. */
    fun distance(m: Double): String = when {
        m < 200 -> "${(Math.round(m / 10.0) * 10).toInt()} Meter"
        m < 1000 -> "${(Math.round(m / 50.0) * 50).toInt()} Meter"
        else -> String.format(DE, "%.1f Kilometer", m / 1000.0)
    }
}
