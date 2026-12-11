package app.pwdr.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import app.pwdr.resort.Http
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Lädt die APK einer neuen Version in den Cache der App, prüft sie gegen die Prüfsumme des Releases und den Paketnamen
 * und übergibt sie dann dem Android-Installer. Installiert wird nie still: Android fragt immer nach, und ein Update
 * klappt nur, wenn es mit demselben Schlüssel signiert ist.
 */
object UpdateInstaller {
    private const val TAG = "PWDR-Update"
    private const val DIR = "updates"
    private const val APK_MIME = "application/vnd.android.package-archive"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    private var app: Context? = null
    private var file: File? = null

    private val _state = MutableStateFlow<InstallState>(InstallState.Idle)
    val state: StateFlow<InstallState> = _state.asStateFlow()

    /** Beim Start: Dateien von Versionen löschen, die schon installiert (oder älter) sind. */
    fun init(context: Context, installed: String?) {
        app = context.applicationContext
        val current = AppVersion.parse(installed) ?: return
        dir(context).listFiles()?.forEach { f ->
            val v = UpdateLogic.versionOfFile(f.name)
            if (v == null || v <= current) f.delete()
        }
    }

    /** Lädt [info] herunter (oder nimmt die schon geprüfte Datei) und startet danach die Installation. */
    fun downloadAndInstall(info: UpdateInfo) {
        val context = app ?: return
        if (info.apkUrl.isEmpty()) {
            openPage(context, info.pageUrl)
            return
        }
        val s = _state.value
        if (s is InstallState.Downloading) return
        if ((s is InstallState.Ready || s is InstallState.NeedsPermission) && file?.exists() == true && versionOf(s) == info.version) {
            install(info.version)
            return
        }
        job = scope.launch {
            try {
                val target = download(context, info)
                file = target
                _state.value = InstallState.Ready(info.version)
                install(info.version)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Download fehlgeschlagen: $e")
                _state.value = InstallState.Failed(info.version, e.message ?: "Download fehlgeschlagen")
            }
        }
    }

    /** Wartet die Installation auf die Erlaubnis und ist sie inzwischen erteilt, geht es direkt weiter. */
    fun onResume() {
        val context = app ?: return
        val s = _state.value
        if (s is InstallState.NeedsPermission && context.packageManager.canRequestPackageInstalls()) install(s.version)
    }

    /** Startet den Android-Installer, vorher bei Bedarf die Erlaubnis in den Einstellungen. */
    private fun install(version: String) {
        val context = app ?: return
        val f = file ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = InstallState.NeedsPermission(version)
            try {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Einstellung nicht erreichbar: $e")
            }
            return
        }
        _state.value = InstallState.Ready(version)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", f)
        try {
            context.startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, APK_MIME)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            _state.value = InstallState.Failed(version, "Installation liess sich nicht starten")
        }
    }

    private fun download(context: Context, info: UpdateInfo): File {
        val dir = dir(context)
        val target = File(dir, UpdateLogic.apkFileName(info.version))
        val part = File(dir, target.name + ".part")
        val expected = if (info.shaUrl.isNotEmpty()) {
            UpdateLogic.parseSha256(Http.get(info.shaUrl)) ?: throw java.io.IOException("Prüfsumme nicht lesbar")
        } else {
            null
        }

        _state.value = InstallState.Downloading(info.version, 0)
        val digest = MessageDigest.getInstance("SHA-256")
        val conn = URL(info.apkUrl).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "PWDR/0.1 (private hobby project)")
        try {
            if (conn.responseCode != 200) throw java.io.IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong.takeIf { it > 0 }
            var done = 0L
            var lastPercent: Int? = 0
            var lastBytesShown = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        val percent = total?.let { (done * 100 / it).toInt().coerceIn(0, 100) }
                        // Ohne bekannte Grösse nur alle 512 KB melden, sonst bei jedem neuen Prozent.
                        val changed = if (percent != null) percent != lastPercent else done - lastBytesShown >= 512 * 1024
                        if (changed) {
                            lastPercent = percent
                            lastBytesShown = done
                            _state.value = InstallState.Downloading(info.version, percent)
                        }
                    }
                }
            }
        } finally {
            conn.disconnect()
        }

        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (expected != null && actual != expected) {
            part.delete()
            throw java.io.IOException("Prüfsumme stimmt nicht, Datei verworfen")
        }
        val archive = context.packageManager.getPackageArchiveInfo(part.path, 0)
        if (archive?.packageName != context.packageName) {
            part.delete()
            throw java.io.IOException("Datei ist keine PWDR-Version")
        }
        target.delete()
        if (!part.renameTo(target)) throw java.io.IOException("Datei liess sich nicht speichern")
        return target
    }

    private fun openPage(context: Context, url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
        }
    }

    private fun dir(context: Context): File = File(context.cacheDir, DIR).apply { mkdirs() }

    private fun versionOf(s: InstallState): String? = s.version
}
