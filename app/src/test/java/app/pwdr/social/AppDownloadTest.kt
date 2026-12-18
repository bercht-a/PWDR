package app.pwdr.social

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppDownloadTest {

    @Test
    fun releaseVersionLinksDirectlyToApk() {
        assertEquals(
            "https://github.com/bercht-a/PWDR/releases/download/v0.1.0-alpha.18/pwdr-0.1.0-alpha.18.apk",
            AppDownload.apkUrl("0.1.0-alpha.18"),
        )
        assertEquals(
            "https://github.com/bercht-a/PWDR/releases/download/v1.0.0/pwdr-1.0.0.apk",
            AppDownload.apkUrl("1.0.0"),
        )
    }

    @Test
    fun unknownOrOddVersionFallsBackToReleaseList() {
        assertEquals(AppDownload.RELEASES_URL, AppDownload.apkUrl(null))
        assertEquals(AppDownload.RELEASES_URL, AppDownload.apkUrl(""))
        assertEquals(AppDownload.RELEASES_URL, AppDownload.apkUrl("0.1.0 debug"))
        assertEquals(AppDownload.RELEASES_URL, AppDownload.apkUrl("../evil"))
    }

    @Test
    fun originalInviteTextStaysAndDownloadIsAppended() {
        val invite = "Komm zu PWDR! Code: ABC234 (24 Stunden gültig) oder Link: pwdr://join/ABC234"
        val t = AppDownload.withDownload(invite, "0.1.0-alpha.18")
        assertTrue(t.startsWith(invite))
        assertTrue(t.endsWith("Noch kein PWDR? App für Android: https://github.com/bercht-a/PWDR/releases/download/v0.1.0-alpha.18/pwdr-0.1.0-alpha.18.apk"))
    }
}
