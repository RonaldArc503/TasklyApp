package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerState
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque

internal val MusicHomeBackground = Color(0xFF0B1726)
internal val MusicHomeSurface = Color(0xFF13283C)
internal val MusicHomeAccent = Color(0xFF8CD6B5)
internal val MusicHomeAccentLight = Color(0xFF28634F)
internal val MusicHomeOutline = Color(0xFF24415A)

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
