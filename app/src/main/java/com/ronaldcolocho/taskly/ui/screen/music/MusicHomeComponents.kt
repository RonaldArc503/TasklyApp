package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerState
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque

internal val MusicHomeBackground = Color(0xFF0B1726)
internal val MusicHomeSurface = Color(0xFF13283C)
internal val MusicHomeAccent = Color(0xFF8CD6B5)
internal val MusicHomeAccentLight = Color(0xFF28634F)
internal val MusicHomeOutline = Color(0xFF24415A)

internal data class MusicHomeColors(
    val surface: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color
)

@Composable
internal fun MusicResumeCard(
    state: AudioPlayerState, onToggle: () -> Unit, onOpenPlayer: () -> Unit
) {
    val track = state.currentTrack ?: return
    val duration = state.durationMs.takeIf { it > 0 } ?: (track.durationSeconds * 1000L)
    val seconds = state.currentTimeMs.coerceAtLeast(0) / 1000
    val time = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
    val artist = track.artist.ifBlank { track.sourceChannel.ifBlank { "Taskly" } }
    val shade = Color(0xFF07121F)
    val accent = MusicHomeAccent

    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
            .clip(RoundedCornerShape(26.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF466779), MusicHomeSurface, shade)))
            .clickable(role = Role.Button, onClickLabel = "Abrir reproductor", onClick = onOpenPlayer)
    ) {
        if (track.thumbnailUrl.isNotBlank()) {
            AsyncImage(
                model = track.thumbnailUrl, contentDescription = null,
                contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize()
            )
        }
        Box(
            Modifier.matchParentSize().background(
                Brush.verticalGradient(
                    0f to shade.copy(alpha = 0.24f),
                    0.35f to shade.copy(alpha = 0.16f),
                    0.70f to shade.copy(alpha = 0.77f),
                    1f to shade.copy(alpha = 0.96f)
                )
            )
        )
        val minimumHeight = (maxWidth / 1.95f).coerceIn(156.dp, 184.dp)
        Column(
            Modifier.fillMaxWidth().heightIn(min = minimumHeight)
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 17.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.background(shade.copy(alpha = 0.75f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null, tint = accent, modifier = Modifier.size(14.dp)
                )
                Text(
                    if (state.playing) "Estás escuchando" else "Continúa donde te quedaste",
                    color = accent, fontFamily = BricolageGrotesque, fontWeight = FontWeight.Bold,
                    fontSize = 13.sp, lineHeight = 16.sp
                )
            }

            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        track.name, color = Color.White, fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 31.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "$artist · $time", color = Color(0xFFD3E0EA), fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp,
                        maxLines = 2, overflow = TextOverflow.Ellipsis
                    )
                }
                FilledIconButton(
                    onClick = onToggle,
                    modifier = Modifier.size(57.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = accent, contentColor = Color(0xFF102E27)
                    )
                ) {
                    Icon(
                        if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        if (state.playing) "Pausar" else "Continuar reproducción",
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }

        if (duration > 0L) {
            val progress = (state.currentTimeMs.toFloat() / duration).coerceIn(0f, 1f)
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
                    .background(Color.White.copy(alpha = 0.22f)).progressSemantics(progress)
            ) {
                Box(Modifier.fillMaxWidth(progress).height(3.dp).background(accent))
            }
        }
    }
}

@Composable
internal fun MusicQuickAccess(
    tracks: List<MusicTrack>,
    playlists: List<MusicPlaylist>,
    currentTrackId: String?,
    colors: MusicHomeColors,
    onTrack: (MusicTrack) -> Unit,
    onPlaylist: (String) -> Unit
) {
    val rows = (tracks.size + playlists.size).coerceIn(1, 2)
    Column {
        MusicHomeHeading("Acceso rápido", colors)
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = ((maxWidth - 48.dp) / 2f).coerceIn(120.dp, 204.dp)
            LazyHorizontalGrid(
                rows = GridCells.Fixed(rows),
                modifier = Modifier.fillMaxWidth().height(68.dp * rows + 8.dp * (rows - 1)),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tracks, key = { "track_${it.id}" }) { track ->
                    MusicHomeShortcut(
                        track.name, track.homeByline(), track.thumbnailUrl, colors,
                        modifier = Modifier.width(cardWidth), active = track.id == currentTrackId,
                        onClick = { onTrack(track) }
                    )
                }
                items(playlists, key = { "playlist_${it.id}" }) { playlist ->
                    MusicHomeShortcut(
                        playlist.name, "Lista de reproducción", playlist.coverUrl, colors,
                        modifier = Modifier.width(cardWidth), playlist = true,
                        onClick = { onPlaylist(playlist.id) }
                    )
                }
            }
        }
    }
}

@Composable
internal fun MusicHomeSongShelf(
    title: String,
    tracks: List<MusicTrack>,
    currentTrackId: String?,
    colors: MusicHomeColors,
    onTrack: (MusicTrack) -> Unit,
    onNext: (MusicTrack) -> Unit,
    onEnd: (MusicTrack) -> Unit,
    onAdd: (MusicTrack) -> Unit,
    mix: MusicHomeMix? = null,
    onRetry: () -> Unit = {}
) {
    Column {
        MusicHomeHeading(title, colors, when {
            tracks.isNotEmpty() -> "Reproducir todo"
            mix?.failed == true -> "Reintentar"
            else -> null
        }) {
            val first = tracks.firstOrNull()
            if (first != null) onTrack(first) else onRetry()
        }
        if (mix != null) {
            Text(
                "Basado en ${mix.seed.name}", color = colors.secondary, fontFamily = BricolageGrotesque,
                fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, bottom = 10.dp)
            )
            when {
                mix.loading -> LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
                    color = colors.accent, trackColor = colors.surface
                )
                mix.failed -> MusicHomeMixMessage("No se pudo cargar el mix.", colors.secondary)
                tracks.isEmpty() -> MusicHomeMixMessage("No encontramos canciones relacionadas.", colors.secondary)
            }
        }
        if (tracks.isNotEmpty()) {
            val rows = tracks.size.coerceAtMost(4)
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val cardWidth = if (tracks.size <= rows) maxWidth - 32.dp
                    else (maxWidth * 0.84f).coerceAtMost(400.dp)
                LazyHorizontalGrid(
                    rows = GridCells.Fixed(rows),
                    modifier = Modifier.fillMaxWidth().height(64.dp * rows + 6.dp * (rows - 1)),
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(tracks, key = MusicTrack::id) { track ->
                        val shape = RoundedCornerShape(15.dp)
                        val active = track.id == currentTrackId
                        Row(
                            modifier = Modifier.width(cardWidth).clip(shape).background(colors.surface)
                                .border(1.dp, colors.accent.copy(alpha = if (active) 0.65f else 0.14f), shape),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button,
                                    onClickLabel = "Reproducir", onClick = { onTrack(track) })
                                    .padding(start = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MusicHomeCover(track.thumbnailUrl, colors, size = 44.dp)
                                MusicHomeLabels(track.name, track.homeByline(), colors, active)
                            }
                            MusicHomeSongMenu(track, colors, onNext, onEnd, onAdd)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MusicHomeHeading(
    title: String, colors: MusicHomeColors, actionLabel: String? = null, onAction: () -> Unit = {}
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 6.dp)
            .heightIn(min = 44.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = colors.text,
            fontFamily = BricolageGrotesque, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 25.sp)
        if (actionLabel != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = colors.accent, fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun MusicHomeShortcut(
    title: String, subtitle: String, url: String, colors: MusicHomeColors,
    modifier: Modifier, playlist: Boolean = false, active: Boolean = false, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.fillMaxHeight().clip(shape).background(colors.surface)
            .border(1.dp, colors.accent.copy(alpha = if (active) 0.65f else 0.16f), shape)
            .clickable(role = Role.Button, onClickLabel = if (playlist) "Abrir lista" else "Reproducir", onClick = onClick)
            .padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MusicHomeCover(url, colors, size = 40.dp, playlist = playlist)
        MusicHomeLabels(title, subtitle, colors, active)
    }
}

@Composable
internal fun MusicHomeLabels(title: String, subtitle: String, colors: MusicHomeColors, active: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = if (active) colors.accent else colors.text, fontFamily = BricolageGrotesque,
            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
        if (subtitle.isNotBlank()) Text(subtitle, color = colors.secondary, fontFamily = BricolageGrotesque,
            maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
    }
}

@Composable
internal fun MusicHomeCover(url: String, colors: MusicHomeColors, size: Dp, playlist: Boolean = false) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(colors.accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(if (playlist) Icons.Default.LibraryMusic else Icons.Default.MusicNote, null,
            tint = colors.accent, modifier = Modifier.size(20.dp))
        if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun MusicHomeSongMenu(
    track: MusicTrack, colors: MusicHomeColors, onNext: (MusicTrack) -> Unit,
    onEnd: (MusicTrack) -> Unit, onAdd: (MusicTrack) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Default.MoreVert, "Opciones de ${track.name}", tint = colors.secondary)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("Reproducir a continuación") }, onClick = { expanded = false; onNext(track) })
            DropdownMenuItem(text = { Text("Agregar al final de la cola") }, onClick = { expanded = false; onEnd(track) })
            DropdownMenuItem(text = { Text("Agregar a lista") }, onClick = { expanded = false; onAdd(track) })
        }
    }
}

@Composable
private fun MusicHomeMixMessage(message: String, color: Color) {
    Text(message, color = color, fontFamily = BricolageGrotesque, fontSize = 14.sp,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
}

private fun MusicTrack.homeByline(): String =
    artist.ifBlank { sourceChannel.takeIf(String::isNotBlank)?.let { "Canal: $it" }.orEmpty() }
