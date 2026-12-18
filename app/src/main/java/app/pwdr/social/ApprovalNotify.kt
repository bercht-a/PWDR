package app.pwdr.social

import android.content.Context

/**
 * Wann eine Benachrichtigung zur Kontofreigabe fällig ist (Hintergrundabfrage, [ApprovalCheckWorker]).
 *
 * - Admin: neue wartende Konten, also mehr als beim letzten Hinweis. Wird die Zahl kleiner (freigegeben, abgelehnt),
 *   gilt der kleinere Stand, damit ein späteres neues Konto wieder meldet.
 * - Neues Konto: einmal, wenn es von "wartet" auf "freigegeben" wechselt.
 *
 * Was die App im Vordergrund schon gezeigt hat, gilt als gesehen ([ApprovalPrefs.markSeen]) und meldet nicht nochmals.
 */
object ApprovalNotifyLogic {

    /** Zuletzt bekannter Stand. [approved] null = noch nie abgefragt. */
    data class Seen(val approved: Boolean?, val pendingNotified: Int)

    sealed interface Notice {
        data object Approved : Notice
        data class Pending(val count: Int) : Notice
    }

    data class Result(val seen: Seen, val notices: List<Notice>)

    fun decide(seen: Seen, state: ApprovalState): Result {
        val notices = mutableListOf<Notice>()
        if (seen.approved == false && state.approved) notices += Notice.Approved
        val pending = if (state.approved && state.isAdmin) state.pendingCount.coerceAtLeast(0) else 0
        if (pending > seen.pendingNotified) notices += Notice.Pending(pending)
        return Result(Seen(state.approved, pending), notices)
    }

    /** Die App hat den Stand gezeigt: nichts davon nochmals melden. */
    fun seen(state: ApprovalState): Seen =
        Seen(state.approved, if (state.approved && state.isAdmin) state.pendingCount.coerceAtLeast(0) else 0)

    fun title(n: Notice): String = when (n) {
        Notice.Approved -> "Dein PWDR-Konto ist freigegeben"
        is Notice.Pending -> if (n.count == 1) "1 Konto wartet auf Freigabe" else "${n.count} Konten warten auf Freigabe"
    }

    fun body(n: Notice): String = when (n) {
        Notice.Approved -> "Du kannst jetzt Freunde einladen, einer Gruppe beitreten und deinen Code einlösen."
        is Notice.Pending -> "Im Tab Freunde freigeben oder ablehnen."
    }
}

/** Gespeicherter Stand für [ApprovalNotifyLogic], getrennt pro Gerät. */
class ApprovalPrefs(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("approval_notify", Context.MODE_PRIVATE)

    var seen: ApprovalNotifyLogic.Seen
        get() = ApprovalNotifyLogic.Seen(
            approved = when (prefs.getInt(KEY_APPROVED, -1)) {
                0 -> false
                1 -> true
                else -> null
            },
            pendingNotified = prefs.getInt(KEY_PENDING, 0),
        )
        set(value) {
            prefs.edit()
                .putInt(KEY_APPROVED, when (value.approved) { null -> -1; false -> 0; true -> 1 })
                .putInt(KEY_PENDING, value.pendingNotified)
                .apply()
        }

    /** Aus der sichtbaren App: diesen Stand nicht mehr melden. */
    fun markSeen(state: ApprovalState) {
        if (state.known) seen = ApprovalNotifyLogic.seen(state)
    }

    /** Nach dem Abmelden: ein neues Konto auf diesem Gerät beginnt von vorn. */
    fun clear() {
        prefs.edit().clear().apply()
    }

    private companion object {
        const val KEY_APPROVED = "approved"
        const val KEY_PENDING = "pending_notified"
    }
}
