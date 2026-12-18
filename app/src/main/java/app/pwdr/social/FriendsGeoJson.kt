package app.pwdr.social

import java.util.Locale

/** Ein Freund, der auf der Karte erscheint. */
data class FriendMarker(
    val id: String,
    val name: String,
    val color: String,
    val lat: Double,
    val lon: Double,
    val stale: Boolean,
    val ageText: String,
    /** downhill, lift oder pause, sofern bekannt. */
    val state: String? = null,
    /** Geschwindigkeit in m/s, sofern bekannt. */
    val speedMs: Double? = null,
    /** Schlüssel aus [Avatar], null = Standardfigur. */
    val avatar: String? = null,
    /** Genauigkeit der Position in m, sofern bekannt. */
    val accuracyM: Double? = null,
) {
    /** Nur ungefähre Position (siehe [ShareAccuracyGate]): blass und mit Genauigkeitskreis. */
    val coarse: Boolean get() = ShareAccuracyGate.isCoarse(accuracyM)
}

/**
 * Wählt aus den Live-Positionen die Freunde aus, die auf der Karte erscheinen (PLAN.md 5c, "Staleness"):
 * ab 60 s ohne Update ausgegraut, ab 5 min ausgeblendet. Nur akzeptierte Freunde.
 */
object FriendsOnMap {
    fun markers(live: Map<String, LiveRow>, friends: List<Friend>, nowMs: Long): List<FriendMarker> {
        val byId = friends.filter { it.status == "accepted" }.associateBy { it.friendId }
        return live.values.mapNotNull { row ->
            val friend = byId[row.userId] ?: return@mapNotNull null
            val lat = row.lat ?: return@mapNotNull null
            val lon = row.lon ?: return@mapNotNull null
            val updated = try {
                parseInstantMs(row.updatedAt)
            } catch (e: Exception) {
                return@mapNotNull null
            }
            when (FriendFreshness.of(updated, nowMs)) {
                Freshness.HIDDEN -> null
                Freshness.STALE -> FriendMarker(friend.friendId, friend.displayName, friend.color, lat, lon, true, FriendFreshness.ageLabel(updated, nowMs), row.state, row.speed, friend.avatar, row.accuracy)
                Freshness.FRESH -> FriendMarker(friend.friendId, friend.displayName, friend.color, lat, lon, false, FriendFreshness.ageLabel(updated, nowMs), row.state, row.speed, friend.avatar, row.accuracy)
            }
        }.sortedBy { it.name }
    }

    /** "Abfahrt 54 km/h", "Lift" oder "Pause" für die Liste auf der Karte. Leer, wenn der Zustand unbekannt ist. */
    fun stateText(m: FriendMarker): String? = when (m.state) {
        "downhill" -> m.speedMs?.let { "Abfahrt ${Math.round(it * 3.6)} km/h" } ?: "Abfahrt"
        "lift" -> "Lift"
        "pause" -> "Pause"
        else -> null
    }

    /** "ungefähr ±300 m" für die Liste auf der Karte, null bei genauer Position. */
    fun accuracyText(m: FriendMarker): String? =
        m.accuracyM?.takeIf { m.coarse }?.let { "ungefähr ±${(Math.round(it / 10.0) * 10)} m" }

    /**
     * GeoJSON mit den Eigenschaften name, color, stale, coarse und icon (Bildname der Figur, siehe [Avatar.imageName]).
     * dim ist true, wenn die Figur blass erscheint (alt oder ungefähr).
     */
    fun geoJson(markers: List<FriendMarker>): String {
        val sb = StringBuilder("""{"type":"FeatureCollection","features":[""")
        markers.forEachIndexed { i, m ->
            if (i > 0) sb.append(',')
            sb.append("""{"type":"Feature","properties":{"name":${quote(m.name)},"color":${quote(m.color)},"stale":${m.stale},"coarse":${m.coarse},"dim":${m.stale || m.coarse},"icon":${quote(Avatar.imageName(m.avatar, m.color))}},""")
            sb.append("\"geometry\":{\"type\":\"Point\",\"coordinates\":")
            sb.append(String.format(Locale.ROOT, "[%.6f,%.6f]}}", m.lon, m.lat))
        }
        return sb.append("]}").toString()
    }

    /**
     * Genauigkeitskreise der ungefähren Positionen als Polygone (Radius in Metern, unabhängig vom Zoom), mit der
     * Eigenschaft color.
     */
    fun accuracyGeoJson(markers: List<FriendMarker>): String {
        val sb = StringBuilder("""{"type":"FeatureCollection","features":[""")
        var first = true
        for (m in markers) {
            val r = m.accuracyM?.takeIf { m.coarse } ?: continue
            if (!first) sb.append(',')
            first = false
            sb.append("""{"type":"Feature","properties":{"color":${quote(m.color)}},"geometry":{"type":"Polygon","coordinates":[[""")
            for (k in 0..CIRCLE_POINTS) {
                val (lat, lon) = circlePoint(m.lat, m.lon, r, 2 * Math.PI * k / CIRCLE_POINTS)
                if (k > 0) sb.append(',')
                sb.append(String.format(Locale.ROOT, "[%.6f,%.6f]", lon, lat))
            }
            sb.append("]]}}")
        }
        return sb.append("]}").toString()
    }

    private const val CIRCLE_POINTS = 48
    private const val EARTH_RADIUS_M = 6_371_000.0

    /** Punkt im Abstand [radiusM] in Richtung [angle] (Bogenmass, 0 = Nord). Für Radien bis wenige km genau genug. */
    internal fun circlePoint(lat: Double, lon: Double, radiusM: Double, angle: Double): Pair<Double, Double> {
        val dLat = radiusM * Math.cos(angle) / EARTH_RADIUS_M
        val dLon = radiusM * Math.sin(angle) / (EARTH_RADIUS_M * Math.cos(Math.toRadians(lat)))
        return (lat + Math.toDegrees(dLat)) to (lon + Math.toDegrees(dLon))
    }

    private fun quote(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c < ' ' -> sb.append(String.format("\\u%04x", c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}
