package app.pwdr.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.pwdr.map.AvatarIcons
import app.pwdr.social.Avatar
import app.pwdr.social.Profile

internal val PROFILE_COLORS = listOf("#4CC9F0", "#2EC4B6", "#FFD23F", "#FF5A5F", "#B388FF", "#FF9F43")

/** Figur in Profilfarbe, wie sie auf der Karte erscheint. */
@Composable
fun AvatarImage(avatar: String?, color: String, size: Dp, modifier: Modifier = Modifier) {
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceAtLeast(1)
    val bmp = remember(avatar, color, px) { AvatarIcons.bitmap(avatar, color, px).asImageBitmap() }
    Image(bmp, contentDescription = Avatar.of(avatar).label, modifier = modifier.size(size))
}

/** Auswahl der Figur, vier pro Zeile, mit Namen darunter. */
@Composable
internal fun AvatarGrid(selected: Avatar, color: String, onSelect: (Avatar) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Avatar.entries.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                row.forEach { a ->
                    val on = a == selected
                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 2.dp)
                            .then(if (on) Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), RoundedCornerShape(12.dp)) else Modifier)
                            .clickable { onSelect(a) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        AvatarImage(
                            a.key,
                            color,
                            52.dp,
                            if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier,
                        )
                        Text(
                            a.label,
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Farbwahl als Reihe runder Felder. */
@Composable
internal fun ColorRow(selected: String, onSelect: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PROFILE_COLORS.forEach { hex ->
            val on = hex.equals(selected, ignoreCase = true)
            Box(
                Modifier
                    .size(36.dp)
                    .background(parseColor(hex), CircleShape)
                    .clickable { onSelect(hex) }
                    .then(
                        if (on) Modifier.padding(3.dp).background(MaterialTheme.colorScheme.surface, CircleShape).padding(3.dp).background(parseColor(hex), CircleShape)
                        else Modifier,
                    ),
            )
        }
    }
}

/** Profil ändern: Name, Aussprache, Farbe und Figur. */
@Composable
internal fun ProfileEditDialog(
    profile: Profile,
    busy: Boolean,
    onSave: (name: String, color: String, spoken: String?, avatar: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(profile.displayName) }
    var spoken by remember { mutableStateOf(profile.spokenName.orEmpty()) }
    var color by remember { mutableStateOf(profile.color) }
    var avatar by remember { mutableStateOf(Avatar.of(profile.avatar)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Dein Profil") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Figur auf der Karte", style = MaterialTheme.typography.titleSmall)
                AvatarGrid(avatar, color) { avatar = it }
                Text("Farbe", style = MaterialTheme.typography.titleSmall)
                ColorRow(color) { color = it }
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 30) name = it },
                    label = { Text("Anzeigename") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = spoken,
                    onValueChange = { if (it.length <= 30) spoken = it },
                    label = { Text("Aussprache (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, color, spoken, avatar.key) }, enabled = !busy && name.isNotBlank()) { Text("Speichern") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    )
}
