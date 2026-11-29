package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.domain.model.*

@Composable
internal fun MusicDownloadBadge(
    offline: Boolean, state: MediaDownloadState?, name: String, onDownload: () -> Unit
) {
    if (offline || state is MediaDownloadState.Downloaded) return
    val busy = state is MediaDownloadState.Downloading || state is MediaDownloadState.Queued
    val accent = PlaylistDetailAccent
    IconButton(onClick = onDownload, enabled = !busy, modifier = Modifier.size(48.dp)) {
        Box(
            Modifier.size(32.dp)
                .background(PlaylistDetailBackground.copy(alpha = 0.94f), CircleShape)
                .border(1.dp, accent.copy(alpha = if (busy) 0.35f else 1f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            when (state) {
                is MediaDownloadState.Downloading -> {
                    val progress = state.progress.coerceIn(0f, 1f)
                    val progressModifier = Modifier.fillMaxSize().semantics {
                        val percent = (progress * 100).toInt()
                        contentDescription = if (percent > 0) "Descargando $name: $percent %" else "Descargando $name"
                    }
                    if (progress > 0f) CircularProgressIndicator(progress = { progress },
                        modifier = progressModifier, color = accent, strokeWidth = 2.dp)
                    else CircularProgressIndicator(modifier = progressModifier, color = accent, strokeWidth = 2.dp)
                }
                MediaDownloadState.Queued -> Icon(Icons.Default.Schedule, "Descarga de $name en cola",
                    tint = accent, modifier = Modifier.size(18.dp))
                is MediaDownloadState.Error -> Icon(Icons.Default.Refresh, "Reintentar descarga de $name: ${state.message}",
                    tint = accent, modifier = Modifier.size(18.dp))
                else -> Icon(Icons.Default.Download, "Descargar $name", tint = accent, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
internal fun AddMusicToPlaylistDialog(track: MusicTrack?, actions: MusicTrackActionsViewModel, onDismiss: () -> Unit) {
    track ?: return
    val pickerFlow = remember(actions, track.id) { actions.observePicker(track.id) }
    val picker by pickerFlow.collectAsStateWithLifecycle(initialValue = MusicPlaylistPicker())
    val busy by actions.busy.collectAsStateWithLifecycle()
    var confirmed by remember(track.id) { mutableStateOf(emptySet<MusicPlaylist>()) }
    var saveError by remember(track.id) { mutableStateOf(false) }
    val currentChoices by rememberUpdatedState(picker.choices)
    LaunchedEffect(picker.choices) {
        confirmed = confirmed.filterTo(mutableSetOf()) { playlist ->
            picker.choices.any { it.playlist == playlist && it.membership == PlaylistTrackMembership.AVAILABLE }
        }
    }
    val error = picker.error ?: when {
        saveError -> "No se pudo agregar la canción. Inténtalo de nuevo."
        picker.choices.any { it.membership == PlaylistTrackMembership.UNAVAILABLE } -> "No se pudieron comprobar todas las listas."
        else -> null
    }
    AlertDialog(onDismissRequest = { if (!busy) onDismiss() }, title = { Text("Agregar a lista") },
        text = {
            Column {
                if (!picker.loading && picker.choices.isEmpty() && error == null) {
                    Text("Crea una lista en Mis listas para agregar esta canción.")
                }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(picker.choices, key = { it.playlist.id }) { choice ->
                        val playlist = choice.playlist
                        val added = choice.membership == PlaylistTrackMembership.ADDED || playlist in confirmed
                        TextButton(
                            enabled = !busy && !added && choice.membership == PlaylistTrackMembership.AVAILABLE,
                            onClick = {
                                saveError = false
                                actions.add(track, choice) { success ->
                                    if (success) {
                                        if (currentChoices.any { it.playlist == playlist && it.membership == PlaylistTrackMembership.AVAILABLE }) {
                                            confirmed = confirmed + playlist
                                        }
                                    } else saveError = true
                                }
                            },
                            modifier = Modifier.fillMaxWidth().semantics {
                                if (added) stateDescription = "Ya contiene la canción"
                            }
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(playlist.name, Modifier.weight(1f))
                                if (added) Icon(Icons.Default.Check, contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                if (busy || picker.loading || picker.choices.any { it.membership == PlaylistTrackMembership.CHECKING }) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }, confirmButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cerrar") } })
}

/** Exactly the same two actions for the current track and the library. */
@Composable
internal fun MusicTrackActionItems(offline: Boolean, download: MediaDownloadState?, onAdd: () -> Unit, onDownload: () -> Unit) {
    DropdownMenuItem(text = { Text("Agregar a lista") }, onClick = onAdd)
    DropdownMenuItem(text = { Text(when {
        offline || download is MediaDownloadState.Downloaded -> "Disponible sin conexión"
        download is MediaDownloadState.Queued -> "En cola de descarga"
        download is MediaDownloadState.Downloading -> "Descargando ${(download.progress * 100).toInt()} %"
        download is MediaDownloadState.Error -> "Reintentar descarga sin conexión"
        else -> "Descargar sin conexión"
    }) }, enabled = !offline && download !is MediaDownloadState.Downloaded &&
        download !is MediaDownloadState.Downloading && download !is MediaDownloadState.Queued,
        onClick = onDownload)
}

@Composable
internal fun MusicPlayerTrackMenu(track: MusicTrack?, actions: MusicTrackActionsViewModel, iconTint: Color) {
    var expanded by remember(track?.id) { mutableStateOf(false) }
    var adding by remember { mutableStateOf<MusicTrack?>(null) }
    val states by actions.downloadStates.collectAsStateWithLifecycle()
    LaunchedEffect(track?.id) { track?.let(actions::inspect) }
    Box {
        IconButton(enabled = track != null, onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, "Opciones de canción", tint = iconTint)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            MusicTrackActionItems(false, states[track?.id] ?: track?.let { actions.downloadState(it.id) },
                onAdd = { adding = track; expanded = false },
                onDownload = { track?.let(actions::download); expanded = false })
        }
    }
    AddMusicToPlaylistDialog(adding, actions) { adding = null }
}
