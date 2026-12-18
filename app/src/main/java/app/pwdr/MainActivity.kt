package app.pwdr

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.pwdr.data.OsmRepository
import app.pwdr.data.PwdrDatabase
import app.pwdr.data.TrackingRepository
import app.pwdr.osm.Resorts
import app.pwdr.social.Social
import app.pwdr.ui.AppRoot
import app.pwdr.ui.theme.PwdrTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre

// FragmentActivity (statt ComponentActivity), weil die Captcha-Aufgabe von hCaptcha als Dialog-Fragment erscheint.
class MainActivity : FragmentActivity() {
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Social.handleDeepLink(intent)
    }

    override fun onResume() {
        super.onResume()
        // Zurück aus der Einstellung "Apps installieren erlauben": Installation gleich fortsetzen.
        app.pwdr.update.UpdateInstaller.onResume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        MapLibre.getInstance(this)
        Social.start(applicationContext)
        Social.handleDeepLink(intent)

        // Einmal am Tag nach einer neueren Version auf GitHub schauen (ohne Netz still).
        app.pwdr.update.UpdateChecker.init(applicationContext)

        // Etwa alle 15 Minuten im Hintergrund nach der Kontofreigabe schauen (Hinweis für Admin und neue Konten).
        app.pwdr.social.ApprovalCheckWorker.schedule(applicationContext)
        lifecycleScope.launch { app.pwdr.update.UpdateChecker.checkIfDue() }

        // Aufzeichnungen, die nicht sauber beendet wurden (Absturz), nachträglich auswerten.
        // Nicht ausführen, solange gerade aufgezeichnet wird.
        lifecycleScope.launch(Dispatchers.IO) {
            // Pisten und Lifte laden (nur wenn sie fehlen oder alt sind). Ohne Netz bleibt alles beim Alten.
            val osm = OsmRepository(PwdrDatabase.get(this@MainActivity))
            for (resort in Resorts.ALL) osm.ensureLoaded(resort)
            if (!app.pwdr.tracking.TrackingStore.recording.value) {
                TrackingRepository(PwdrDatabase.get(this@MainActivity)).recoverUnfinished()
            }
        }

        setContent {
            PwdrTheme {
                AppRoot()
            }
        }
    }
}
