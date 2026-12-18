package app.pwdr.social

/**
 * Entscheidet beim Teilen, ob ein Fix genau genug ist.
 *
 * Normal werden nur Positionen bis [PRECISE_M] geteilt: ein Fix aus dem Mobilfunknetz liegt oft Hunderte Meter
 * daneben und würde Freunde auf die falsche Piste schicken. Kommt aber länger als [COARSE_AFTER_MS] kein genauer
 * Fix (Restaurant, Gondel, Talstation), wird eine ungefähre Position bis [COARSE_M] geteilt. Freunde sehen sie
 * blass mit Genauigkeitskreis, statt dass man nach 5 Minuten ganz von der Karte verschwindet.
 */
class ShareAccuracyGate {
    enum class Decision { PRECISE, COARSE, SKIP }

    private var sinceMs: Long? = null

    /** [accuracyM] null (Gerät liefert keine Genauigkeit) gilt als genau, wie bisher. */
    fun decide(accuracyM: Float?, nowMs: Long): Decision {
        val start = sinceMs ?: nowMs.also { sinceMs = it }
        if (accuracyM == null || accuracyM <= PRECISE_M) {
            sinceMs = nowMs
            return Decision.PRECISE
        }
        if (accuracyM > COARSE_M) return Decision.SKIP
        return if (nowMs - start >= COARSE_AFTER_MS) Decision.COARSE else Decision.SKIP
    }

    /** Neue Freigabe: Wartezeit beginnt neu. */
    fun reset() {
        sinceMs = null
    }

    /** Grund für die Diagnose im Tab Freunde. */
    fun note(decision: Decision, accuracyM: Float?): String? {
        val m = accuracyM?.toInt() ?: return null
        return when (decision) {
            Decision.PRECISE -> null
            Decision.COARSE -> "GPS ungenau: $m m, ungefähre Position geteilt"
            Decision.SKIP -> if (accuracyM > COARSE_M) "GPS zu ungenau: $m m"
            else "GPS zu ungenau: $m m, ungefähre Position nach ${COARSE_AFTER_MS / 60_000} min"
        }
    }

    companion object {
        const val PRECISE_M = 50f
        const val COARSE_M = 500f
        const val COARSE_AFTER_MS = 120_000L

        /** Eine empfangene Position ist nur ungefähr (Genauigkeit schlechter als [PRECISE_M]). */
        fun isCoarse(accuracyM: Double?): Boolean = accuracyM != null && accuracyM > PRECISE_M
    }
}
