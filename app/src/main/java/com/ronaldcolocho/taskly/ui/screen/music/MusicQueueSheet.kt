package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerState
import com.ronaldcolocho.taskly.audio.AudioTrack
import com.ronaldcolocho.taskly.ui.theme.MareaContextStyle
import com.ronaldcolocho.taskly.ui.theme.MareaQueueSubtitleStyle
import com.ronaldcolocho.taskly.ui.theme.MareaQueueTitleStyle
import com.ronaldcolocho.taskly.ui.theme.MareaTitleStyle
import kotlinx.coroutines.launch

@Composable
internal fun EditableMusicQueue(
    playback: AudioPlayerState, surface: Color, onSurface: Color, secondary: Color, accent: Color,
    onSelect: (String) -> Unit, onReorder: (List<AudioTrack>) -> Unit, onRemove: (String) -> Unit,
    onShuffle: () -> Unit, onAdd: () -> Unit
) {
    val tracks = playback.tracks
    val currentId = playback.currentTrack?.id
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var expandedHistory by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf<List<AudioTrack>?>(null) }
    var draggedId by remember { mutableStateOf<String?>(null) }
    var draggedCenter by remember { mutableFloatStateOf(0f) }
    val latestReorder by rememberUpdatedState(onReorder)
    val latestTracks by rememberUpdatedState(tracks)
    val preview = draft ?: tracks
    val currentIndex = preview.indexOfFirst { it.id == currentId }
    val history = preview.take(currentIndex.coerceAtLeast(0))
    val upcoming = preview.drop(currentIndex + 1)
    val latestUpcomingIds by rememberUpdatedState(upcoming.map(AudioTrack::id).toSet())
    LaunchedEffect(tracks, currentId) {
        draggedId = null
        draft = null
    }

    Column(Modifier.fillMaxWidth().fillMaxHeight(0.83f).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Cola de reproducción", color = onSurface,
                    style = MareaTitleStyle.copy(fontSize = 22.sp, lineHeight = 26.sp, letterSpacing = (-0.3).sp),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                val minutes = remember(tracks) { tracks.sumOf { it.durationSeconds.coerceAtLeast(0).toLong() } / 60 }
                val count = if (tracks.size == 1) "1 canción" else "${tracks.size} canciones"
                Text(if (minutes > 0) "$count · $minutes min" else count,
                    color = secondary, style = MareaContextStyle.copy(fontSize = 13.sp))
            }
            IconButton(enabled = upcoming.size >= 2 && draggedId == null, onClick = onShuffle,
                modifier = Modifier.testTag("music_queue_shuffle")) {
                Icon(Icons.Default.Shuffle, "Mezclar canciones pendientes",
                    tint = secondary.copy(alpha = if (upcoming.size >= 2 && draggedId == null) 1f else 0.42f))
            }
        }
        if (upcoming.size >= 2) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(surface)
                .padding(horizontal = 12.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                Text(if (playback.shuffleModeEnabled)
                    "Mantén el asa para arrastrar. Al ordenar se desactiva el modo aleatorio."
                else "Mantén el asa para arrastrar las canciones.", color = secondary,
                    style = MareaQueueSubtitleStyle.copy(fontSize = 12.sp, lineHeight = 17.sp))
            }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(top = 4.dp, bottom = 8.dp)) {
            if (history.isNotEmpty()) {
                item("queue_history") {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = { expandedHistory = !expandedHistory })
                        .heightIn(min = 48.dp).padding(horizontal = 9.dp).testTag("music_queue_history"),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(if (history.size == 1) "1 canción anterior" else "${history.size} canciones anteriores",
                            modifier = Modifier.weight(1f), color = secondary, style = MareaContextStyle)
                        Icon(if (expandedHistory) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null, tint = secondary)
                    }
                }
                if (expandedHistory) itemsIndexed(history, key = { _, track -> track.id }) { _, track ->
                    QueueSongRow(track, onSurface, secondary, accent, onSelect, onRemove)
                }
            }
            if (currentIndex >= 0) {
                item("queue_now_playing") {
                    QueueHeading("SONANDO AHORA", secondary)
                    ActiveQueueSong(preview[currentIndex], playback, accent, onSurface, secondary, onRemove)
                }
            }
            if (upcoming.isNotEmpty()) {
                item("queue_upcoming") { QueueHeading("A CONTINUACIÓN", secondary) }
                itemsIndexed(upcoming, key = { _, track -> track.id }) { index, track ->
                    val isDragged = draggedId == track.id
                    val shape = RoundedCornerShape(17.dp)
                    Surface(
                        modifier = Modifier.fillMaxWidth().zIndex(if (isDragged) 1f else 0f)
                            .graphicsLayer {
                                val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                translationY = if (isDragged && row != null) draggedCenter - (row.offset + row.size / 2f) else 0f
                            },
                        shape = shape, color = if (isDragged) surface else Color.Transparent,
                        border = if (isDragged) BorderStroke(1.dp, accent.copy(alpha = 0.65f)) else null
                    ) {
                        QueueSongRow(track, onSurface, secondary, accent, onSelect, onRemove,
                            onUp = if (index == 0) null else ({ onReorder(preview.moveQueueSong(track.id, upcoming[index - 1].id)) }),
                            onDown = if (index == upcoming.lastIndex) null else ({ onReorder(preview.moveQueueSong(track.id, upcoming[index + 1].id)) }),
                            handle = {
                                Icon(Icons.Default.DragHandle, "Arrastrar ${track.name}",
                                    tint = if (isDragged) accent else secondary,
                                    modifier = Modifier.size(42.dp).padding(11.dp).pointerInput(track.id, currentId) {
                                        detectDragGesturesAfterLongPress(
                                            onDragStart = {
                                                val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == track.id }
                                                if (row != null) {
                                                    draggedId = track.id
                                                    draggedCenter = row.offset + row.size / 2f
                                                }
                                            },
                                            onDragCancel = { draggedId = null; draft = null },
                                            onDragEnd = {
                                                if (draggedId == track.id) draft?.let(latestReorder)
                                                draggedId = null
                                                draft = null
                                            },
                                            onDrag = drag@ { change, amount ->
                                                if (draggedId != track.id) return@drag
                                                change.consume()
                                                draggedCenter += amount.y
                                                val layout = listState.layoutInfo
                                                val target = layout.visibleItemsInfo.firstOrNull {
                                                    (it.key as? String)?.let(latestUpcomingIds::contains) == true && draggedCenter >= it.offset &&
                                                        draggedCenter < it.offset + it.size
                                                }?.key as? String
                                                if (target != null && target != track.id) {
                                                    draft = (draft ?: latestTracks).moveQueueSong(track.id, target)
                                                }
                                                val edge = 48.dp.toPx()
                                                val scroll = when {
                                                    draggedCenter < layout.viewportStartOffset + edge -> -14f
                                                    draggedCenter > layout.viewportEndOffset - edge -> 14f
                                                    else -> 0f
                                                }
                                                if (scroll != 0f) scope.launch { listState.scrollBy(scroll) }
                                            }
                                        )
                                    })
                            }
                        )
                    }
                }
            } else if (tracks.isEmpty()) {
                item("queue_empty") {
                    Text("La cola está vacía.", color = secondary, modifier = Modifier.padding(vertical = 14.dp))
                }
            }
        }
        OutlinedButton(onClick = onAdd, border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = Modifier.fillMaxWidth().padding(top = 5.dp, bottom = 9.dp).heightIn(min = 48.dp),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = accent)) {
            Icon(Icons.Default.Add, contentDescription = null)
            Spacer(Modifier.width(7.dp))
            Text("Añadir canciones", style = MareaContextStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold))
        }
    }
}

private fun List<AudioTrack>.moveQueueSong(fromId: String, toId: String): List<AudioTrack> {
    val from = indexOfFirst { it.id == fromId }
    val to = indexOfFirst { it.id == toId }
    if (from < 0 || to < 0 || from == to) return this
    return toMutableList().apply { add(to, removeAt(from)) }
}

@Composable
private fun QueueHeading(text: String, color: Color) {
    Text(text, color = color, style = MareaContextStyle.copy(fontSize = 12.sp),
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 5.dp))
}

@Composable
private fun ActiveQueueSong(
    track: AudioTrack, playback: AudioPlayerState, accent: Color, onSurface: Color, secondary: Color,
    onRemove: (String) -> Unit
) {
    val duration = playback.durationMs.takeIf { it > 0 } ?: track.durationSeconds * 1000L
    val progress = if (duration > 0) (playback.currentTimeMs.toFloat() / duration).coerceIn(0f, 1f) else 0f
    Surface(shape = RoundedCornerShape(18.dp), color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.38f)), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QueueArtwork(track, accent, Modifier.size(49.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(track.name, color = onSurface, style = MareaQueueTitleStyle.copy(fontSize = 17.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Icon(if (playback.playing) Icons.Default.Equalizer else Icons.Default.Pause,
                            contentDescription = null, tint = accent, modifier = Modifier.size(15.dp))
                        val status = if (playback.playing) "Sonando" else "En pausa"
                        val elapsed = formatMs(playback.currentTimeMs)
                        Text(if (duration > 0) "$status · $elapsed / ${formatMs(duration)}" else "$status · $elapsed",
                            color = accent, style = MareaQueueSubtitleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                QueueSongMenu(track, secondary, onRemove)
            }
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
                color = accent, trackColor = secondary.copy(alpha = 0.19f))
        }
    }
}

@Composable
private fun QueueSongRow(
    track: AudioTrack, onSurface: Color, secondary: Color, accent: Color,
    onSelect: (String) -> Unit, onRemove: (String) -> Unit,
    onUp: (() -> Unit)? = null, onDown: (() -> Unit)? = null, handle: (@Composable () -> Unit)? = null
) {
    Row(Modifier.fillMaxWidth().clickable { onSelect(track.id) }.heightIn(min = 61.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        handle?.invoke()
        QueueArtwork(track, accent, Modifier.size(41.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(track.name, color = onSurface, style = MareaQueueTitleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.durationSeconds > 0) Text(formatMs(track.durationSeconds * 1000L), color = secondary,
                style = MareaQueueSubtitleStyle)
        }
        QueueSongMenu(track, secondary, onRemove, onUp, onDown)
    }
}

@Composable
private fun QueueSongMenu(
    track: AudioTrack, color: Color, onRemove: (String) -> Unit,
    onUp: (() -> Unit)? = null, onDown: (() -> Unit)? = null
) {
    var menu by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "Opciones de ${track.name}", tint = color) }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            if (onUp != null) DropdownMenuItem(text = { Text("Subir") }, onClick = { menu = false; onUp() })
            if (onDown != null) DropdownMenuItem(text = { Text("Bajar") }, onClick = { menu = false; onDown() })
            DropdownMenuItem(text = { Text("Quitar de la cola") }, onClick = { menu = false; onRemove(track.id) })
        }
    }
}

@Composable
private fun QueueArtwork(track: AudioTrack, accent: Color, modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(accent, accent.copy(alpha = 0.35f)))),
        contentAlignment = Alignment.Center) {
        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White.copy(alpha = 0.75f))
        AsyncImage(model = track.thumbnailUrl, contentDescription = null,
            contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
    }
}
