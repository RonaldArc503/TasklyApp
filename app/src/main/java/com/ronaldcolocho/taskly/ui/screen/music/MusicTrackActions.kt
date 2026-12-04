package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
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
internal fun MusicPlayerAddToPlaylist(track: MusicTrack?, actions: MusicTrackActionsViewModel, iconTint: Color) {
    var adding by remember { mutableStateOf<MusicTrack?>(null) }
    IconButton(enabled = track != null, onClick = { adding = track }) {
        Icon(Icons.AutoMirrored.Filled.PlaylistAdd, "Agregar a lista", tint = iconTint)
    }
    MusicPlaylistPickerSheet(adding, actions, dismissOnAdd = true) { adding = null }
}
