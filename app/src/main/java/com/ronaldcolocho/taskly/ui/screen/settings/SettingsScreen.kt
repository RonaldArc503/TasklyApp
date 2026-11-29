package com.ronaldcolocho.taskly.ui.screen.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.audio.LyricsAnimationMode
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileHeader
import com.ronaldcolocho.taskly.ui.screen.profile.ProfilePagePadding
import com.ronaldcolocho.taskly.ui.screen.reminders.ReminderPermissionsCard

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val lyricsAnimation by viewModel.lyricsAnimation.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    var showLyricsDialog by rememberSaveable { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(horizontal = ProfilePagePadding).padding(top = 12.dp)) {
        ProfileHeader("Configuración", Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver", true, onNavigateBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp)
        ) {
            SettingsSection("Recordatorios") {
                ReminderPermissionsCard(compact = true)
            }
            SettingsSection("Apariencia") {
                SettingsCard { ThemeSetting(settings.darkTheme, viewModel::setDarkTheme) }
            }
            SettingsSection("Multimedia") {
                SettingsCard {
                    val downloads = settings.automaticDownloadsEnabled
                    MultimediaRow(
                        Icons.Outlined.Download, "Descargas automáticas", "Al navegar por los chats",
                        Modifier.toggleable(downloads, role = Role.Switch,
                            onValueChange = viewModel::setAutomaticDownloadsEnabled)
                    ) {
                        Switch(
                            checked = downloads,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(
                                uncheckedThumbColor = colors.onSurfaceVariant,
                                uncheckedTrackColor = colors.secondaryContainer,
                                uncheckedBorderColor = colors.secondaryContainer
                            )
                        )
                    }
                    HorizontalDivider(Modifier.padding(start = 58.dp, end = 18.dp))
                    MultimediaRow(
                        Icons.Outlined.MusicNote, "Animación de letra", lyricsAnimation.title,
                        Modifier.clickable(role = Role.Button) { showLyricsDialog = true }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = colors.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showLyricsDialog) {
        AlertDialog(
            onDismissRequest = { showLyricsDialog = false },
            title = { Text("Animación de la letra", fontWeight = FontWeight.SemiBold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                    LyricsAnimationMode.entries.forEach { mode ->
                        LyricsAnimationDialogOption(mode, selected = lyricsAnimation == mode) {
                            viewModel.setLyricsAnimation(mode)
                            showLyricsDialog = false
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLyricsDialog = false }) { Text("Cerrar") } }
        )
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, Modifier.padding(start = 2.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.SemiBold)
        content()
    }
}

@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface),
        content = content
    )
}

@Composable
private fun ThemeSetting(darkTheme: Boolean, onSelect: (Boolean) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
        if (maxWidth < 260.dp || LocalDensity.current.fontScale > 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tema", style = MaterialTheme.typography.titleMedium)
                ThemeSelector(darkTheme, onSelect, Modifier.fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Text("Tema", style = MaterialTheme.typography.titleMedium)
                ThemeSelector(darkTheme, onSelect, Modifier.width(206.dp))
            }
        }
    }
}

@Composable
private fun ThemeSelector(darkTheme: Boolean, onSelect: (Boolean) -> Unit, modifier: Modifier) {
    Row(
        modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.background)
            .selectableGroup().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        ThemeOption("Oscuro", Icons.Outlined.DarkMode, darkTheme) { onSelect(true) }
        ThemeOption("Claro", Icons.Outlined.LightMode, !darkTheme) { onSelect(false) }
    }
}

@Composable
private fun RowScope.ThemeOption(title: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val tint = if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant
    Row(
        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(10.dp))
            .then(if (selected) Modifier.background(colors.secondaryContainer) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(20.dp), tint = tint)
        Text(title, color = tint, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun MultimediaRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier,
    trailing: @Composable () -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp).then(modifier).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, Modifier.size(24.dp), tint = muted)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = muted)
        }
        trailing()
    }
}

@Composable
private fun LyricsAnimationDialogOption(mode: LyricsAnimationMode, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(mode.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            Text(mode.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
