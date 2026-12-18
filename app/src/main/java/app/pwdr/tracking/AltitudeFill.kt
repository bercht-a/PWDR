package app.pwdr.tracking

/**
 * Sorgt dafür, dass kein Punkt mit erfundener Höhe gespeichert wird.
 *
 * Die ersten Fixes nach dem Start (WLAN/Mobilfunk) haben oft keine Höhe. Solche Punkte werden zurückgehalten,
 * bis die erste echte Höhe eintrifft, und dann mit dieser Höhe nachgereicht. Sonst stünden sie bei 0 m und
 * der Sprung auf die echte Höhe (z. B. 2000 m) erschiene als Aufstieg. Fehlt die Höhe später einmal, gilt
 * die letzte bekannte.
 *
 * Kommt lange gar keine Höhe, werden höchstens [maxPending] Punkte gehalten; die ältesten fallen weg.
 */
class AltitudeFill(private val maxPending: Int = MAX_PENDING) {
    private val pending = ArrayDeque<Sample>()
    private var lastAlt: Double? = null

    /** Höhe bekannt seit dem ersten Punkt mit Höhe. */
    val hasAltitude: Boolean get() = lastAlt != null

    /**
     * Neuer Punkt; [altM] ist seine Höhe oder null. Gibt die Punkte zurück, die jetzt weiterverarbeitet
     * werden können (in zeitlicher Reihenfolge, mit gesetzter Höhe), sonst eine leere Liste.
     */
    fun offer(sample: Sample, altM: Double?): List<Sample> {
        if (altM != null) lastAlt = altM
        val alt = lastAlt
        if (alt == null) {
            pending.addLast(sample)
            while (pending.size > maxPending) pending.removeFirst()
            return emptyList()
        }
        val out = ArrayList<Sample>(pending.size + 1)
        for (p in pending) out.add(p.copy(altM = alt))
        pending.clear()
        out.add(sample.copy(altM = alt))
        return out
    }

    companion object {
        /** Bei rund einem Fix pro Sekunde etwa fünf Minuten. */
        const val MAX_PENDING = 300
    }
}
