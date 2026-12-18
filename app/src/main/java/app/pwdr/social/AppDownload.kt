package app.pwdr.social

import android.content.Context

/**
 * Download-Link zur App für Einladungen (z. B. per WhatsApp), damit Eingeladene ohne PWDR die App finden.
 *
 * Verlinkt wird die APK der eigenen Version auf GitHub. "releases/latest" geht nicht, weil alle Releases
 * Vorabversionen sind und GitHub dann nur auf die Liste weiterleitet. Neuere Versionen meldet die App nach der
 * Installation selbst.
 */
object AppDownload {
    const val RELEASES_URL = "https://github.com/bercht-a/PWDR/releases"

    private val RELEASE_VERSION = Regex("""^\d+\.\d+\.\d+(-[A-Za-z0-9.]+)?$""")

    /** Direkter Link zur APK dieser Version (Namen wie im Release-Workflow), sonst die Release-Liste. */
    fun apkUrl(versionName: String?): String {
        val v = versionName?.trim()
        if (v == null || !RELEASE_VERSION.matches(v)) return RELEASES_URL
        return "$RELEASES_URL/download/v$v/pwdr-$v.apk"
    }

    /** Hängt den Download-Hinweis an einen Einladungstext an, der Text selbst bleibt unverändert. */
    fun withDownload(text: String, versionName: String?): String =
        "$text\n\nNoch kein PWDR? App für Android: ${apkUrl(versionName)}"

    fun installedVersion(context: Context): String? = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    } catch (e: Exception) {
        null
    }
}
