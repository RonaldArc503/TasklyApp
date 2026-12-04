package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.outlined.AddBox
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.MediaDownloadState
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.ChatFont
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceLight
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryLight
import com.ronaldcolocho.taskly.ui.theme.MareaSurfaceLight
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistTrackActionsSheet(
    track: MusicTrack,
    favorite: Boolean,
    offline: Boolean,
    download: MediaDownloadState?,
    onNext: () -> Unit,
    onEnd: () -> Unit,
    onFavorite: () -> Unit,
    onAdd: () -> Unit,
    onDownload: () -> Unit,
    onRemove: (() -> Unit)? = null,
    searchResult: Boolean = false,
    saving: Boolean = false,
    onDismiss: () -> Unit
) {
    val dark = isSystemInDarkTheme() || searchResult
    val surface = when {
        searchResult -> Color(0xFF142E39)
        dark -> Color(0xFF152638)
        else -> MareaSurfaceLight
    }
    val text = if (dark) Color(0xFFEAF0F7) else MareaOnSurfaceLight
    val secondary = if (dark) Color(0xFF9EB2C6) else MareaSecondaryLight
    val mint = if (dark) Color(0xFF00E6BC) else Color(0xFF006D59)
    val red = if (dark) Color(0xFFFF7478) else Color(0xFFAE3038)
    val divider = secondary.copy(alpha = 0.16f)
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }
    val downloaded = offline || download is MediaDownloadState.Downloaded
    val downloading = download is MediaDownloadState.Downloading || download is MediaDownloadState.Queued
    val downloadLabel = when {
        downloaded -> "Descargada"
        download is MediaDownloadState.Queued -> "En cola de descarga"
        download is MediaDownloadState.Downloading -> "Descargando ${(download.progress * 100).toInt().coerceIn(0, 100)} %"
        download is MediaDownloadState.Error -> "Reintentar descarga sin conexión"
        else -> "Descargar esta música"
    }

    fun runAction(action: () -> Unit) {
        if (closing) return
        closing = true
        scope.launch {
            try {
                sheet.hide()
                if (!sheet.isVisible) {
                    onDismiss()
                    action()
                }
            } finally {
                closing = false
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = surface,
        contentColor = text,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = secondary.copy(alpha = 0.32f), width = 40.dp, height = 4.dp)
        }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().testTag("playlist_track_actions"),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)
        ) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp))
                        .background(secondary.copy(alpha = 0.16f))) {
                        if (track.thumbnailUrl.isNotBlank()) {
                            AsyncImage(track.thumbnailUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                    Column {
                        Text(track.name, fontFamily = ChatFont, fontSize = 16.sp, lineHeight = 20.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val artist = track.artist.ifBlank { track.sourceChannel }
                        val duration = track.durationSeconds.takeIf { searchResult && it > 0 }?.let {
                            "${it / 60}:${(it % 60).toString().padStart(2, '0')}"
                        }
                        val subtitle = listOfNotNull(artist.takeIf { it.isNotBlank() }, duration).joinToString(" · ")
                        if (subtitle.isNotEmpty()) {
                            Text(subtitle, color = secondary, fontFamily = ChatFont, fontSize = 14.sp, lineHeight = 18.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                HorizontalDivider(color = divider)
                Spacer(Modifier.height(4.dp))
            }
            item {
                val label = if (searchResult) "Reproducir después" else "Reproducir a continuación"
                PlaylistTrackAction(label, Icons.AutoMirrored.Filled.PlaylistPlay, mint, !closing) {
                    runAction(onNext)
                }
            }
            item {
                val label = if (searchResult) "Agregar al final de la cola" else "Agregar al final"
                PlaylistTrackAction(label, Icons.AutoMirrored.Filled.PlaylistAdd, mint, !closing) {
                    runAction(onEnd)
                }
                HorizontalDivider(Modifier.padding(start = 56.dp, top = 4.dp, bottom = 4.dp), color = divider)
            }
            item {
                PlaylistTrackAction(
                    if (favorite) "Quitar de favoritas" else "Guardar en favoritas",
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, mint, !closing && !saving
                ) { runAction(onFavorite) }
            }
            item {
                val label = if (searchResult) "Guardar en una lista" else "Agregar a lista"
                PlaylistTrackAction(label, Icons.Outlined.AddBox, mint, !closing && !saving) { runAction(onAdd) }
            }
            item {
                PlaylistTrackAction(
                    downloadLabel, if (downloaded) Icons.Default.Check else Icons.Default.Download, mint,
                    enabled = !closing && !downloaded && !downloading,
                    subtitle = "Disponible sin conexión".takeIf { downloaded }
                ) { runAction(onDownload) }
            }
            if (onRemove != null) item {
                HorizontalDivider(Modifier.padding(start = 56.dp, top = 4.dp, bottom = 4.dp), color = divider)
                PlaylistTrackAction("Quitar de la lista", Icons.Outlined.DeleteOutline, red, !closing, labelColor = red) {
                    runAction(onRemove)
                }
            }
        }
    }
}

@Composable
private fun PlaylistTrackAction(
    label: String,
    icon: ImageVector,
    accent: Color,
    enabled: Boolean,
    subtitle: String? = null,
    labelColor: Color = LocalContentColor.current,
    onClick: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(40.dp).background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp)) }
        Column {
            Text(label, color = labelColor, fontFamily = ChatFont, fontSize = 16.sp, lineHeight = 20.sp)
            if (subtitle != null) {
                Text(subtitle, color = labelColor.copy(alpha = 0.68f), fontFamily = ChatFont,
                    fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
    }
}
