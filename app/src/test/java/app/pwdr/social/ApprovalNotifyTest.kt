package app.pwdr.social

import app.pwdr.social.ApprovalNotifyLogic.Notice
import app.pwdr.social.ApprovalNotifyLogic.Seen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApprovalNotifyTest {

    private fun waiting() = ApprovalState(known = true, approved = false)
    private fun user() = ApprovalState(known = true, approved = true)
    private fun admin(pending: Int) = ApprovalState(known = true, approved = true, isAdmin = true, pendingCount = pending)

    @Test
    fun newAccountIsNotifiedOnceWhenApproved() {
        var seen = Seen(null, 0)
        seen = ApprovalNotifyLogic.decide(seen, waiting()).also { assertTrue(it.notices.isEmpty()) }.seen
        seen = ApprovalNotifyLogic.decide(seen, waiting()).also { assertTrue(it.notices.isEmpty()) }.seen
        val r = ApprovalNotifyLogic.decide(seen, user())
        assertEquals(listOf(Notice.Approved), r.notices)
        assertTrue(ApprovalNotifyLogic.decide(r.seen, user()).notices.isEmpty())
    }

    @Test
    fun alreadyApprovedOnFirstCheckIsNotNotified() {
        assertTrue(ApprovalNotifyLogic.decide(Seen(null, 0), user()).notices.isEmpty())
    }

    @Test
    fun adminIsNotifiedOnlyForNewWaitingAccounts() {
        var r = ApprovalNotifyLogic.decide(Seen(true, 0), admin(1))
        assertEquals(listOf(Notice.Pending(1)), r.notices)
        r = ApprovalNotifyLogic.decide(r.seen, admin(1))
        assertTrue(r.notices.isEmpty())
        r = ApprovalNotifyLogic.decide(r.seen, admin(2))
        assertEquals(listOf(Notice.Pending(2)), r.notices)
        // Beide erledigt, später ein neues: wieder melden.
        r = ApprovalNotifyLogic.decide(r.seen, admin(0))
        assertTrue(r.notices.isEmpty())
        r = ApprovalNotifyLogic.decide(r.seen, admin(1))
        assertEquals(listOf(Notice.Pending(1)), r.notices)
    }

    @Test
    fun whatTheVisibleAppShowedIsNotNotifiedAgain() {
        val seen = ApprovalNotifyLogic.seen(admin(2))
        assertTrue(ApprovalNotifyLogic.decide(seen, admin(2)).notices.isEmpty())
        val approvedInApp = ApprovalNotifyLogic.seen(user())
        assertTrue(ApprovalNotifyLogic.decide(approvedInApp, user()).notices.isEmpty())
    }

    @Test
    fun nonAdminNeverGetsPendingNotice() {
        val r = ApprovalNotifyLogic.decide(Seen(true, 0), ApprovalState(known = true, approved = true, isAdmin = false, pendingCount = 3))
        assertTrue(r.notices.isEmpty())
    }

    @Test
    fun texts() {
        assertEquals("1 Konto wartet auf Freigabe", ApprovalNotifyLogic.title(Notice.Pending(1)))
        assertEquals("3 Konten warten auf Freigabe", ApprovalNotifyLogic.title(Notice.Pending(3)))
        assertEquals("Dein PWDR-Konto ist freigegeben", ApprovalNotifyLogic.title(Notice.Approved))
    }
}
