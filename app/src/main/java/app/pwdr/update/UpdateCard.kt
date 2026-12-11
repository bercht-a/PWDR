package app.pwdr.update

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** Hinweis auf eine neuere Version. Zeigt nichts, wenn es keine gibt oder sie weggeklickt wurde. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val info by UpdateChecker.available.collectAsState()
    val u = info ?: return
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Neue Version ${u.version} verfügbar",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                "PWDR lädt die Datei und startet die Installation. Deine Fahrten und Einstellungen bleiben erhalten.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            UpdateActions(u, showLater = true)
        }
    }
}

/** Knopf zum Herunterladen und Installieren, mit Fortschritt und Hinweisen. Wird von Karte und Freunde-Tab geteilt. */
@Composable
private fun UpdateActions(info: UpdateInfo, showLater: Boolean) {
    val state by UpdateInstaller.state.collectAsState()
    val ui = UpdateTexts.ui(info, state)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ui.progress?.let { LinearProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
        ui.hint?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (ui.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { UpdateInstaller.downloadAndInstall(info) }, enabled = ui.enabled) { Text(ui.button) }
            if (showLater && state !is InstallState.Downloading) {
                TextButton(onClick = { UpdateChecker.dismiss() }) { Text("Später") }
            }
        }
    }
}

/** Einstellung im Freunde-Tab: automatische Prüfung ein/aus, Prüfung von Hand und Download, wenn es eine neue Version gibt. */
@Composable
fun UpdateSettings(modifier: Modifier = Modifier) {
    val enabled by UpdateChecker.enabled.collectAsState()
    val status by UpdateChecker.status.collectAsState()
    val newest by UpdateChecker.newest.collectAsState()
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Einmal am Tag nach einer neuen Version suchen (GitHub, ohne persönliche Angaben)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f),
            )
            Switch(checked = enabled, onCheckedChange = { UpdateChecker.setEnabled(it) })
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { scope.launch { UpdateChecker.checkNow() } }) { Text("Jetzt prüfen") }
            if (status != null) {
                Text(status.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        newest?.let { n ->
            Text(
                "Neue Version ${n.version} verfügbar",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
            UpdateActions(n, showLater = false)
        }
    }
}
