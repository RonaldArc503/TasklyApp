package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.ui.theme.*

enum class MusicSection(val label: String) {
    HOME("Inicio"), DISCOVER("Descubrir"), PLAYLISTS("Mis listas"), LIBRARY("Mi biblioteca")
}

/** Shared by the music sections and playlist details. */
@Composable
fun MusicNavigationChrome(
    controller: AudioPlayerController, selected: MusicSection,
    onSelect: (MusicSection) -> Unit, onOpenPlayer: () -> Unit,
    playlistDetail: Boolean = false
) {
    val dark = isSystemInDarkTheme()
    val isHome = selected == MusicSection.HOME && !playlistDetail
    val background = when {
        !dark -> MareaBackgroundLight
        playlistDetail -> PlaylistDetailBackground
        isHome -> MusicHomeBackground
        else -> MareaBackgroundDark
    }
    Column(Modifier.fillMaxWidth().background(background).navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!isHome) MusicNavigationPlayer(controller, onOpenPlayer, playlistDetail)
        MusicSectionMenu(selected, onSelect, playlistDetail, isHome)
    }
}

@Composable
private fun MusicNavigationPlayer(
    controller: AudioPlayerController,
    onOpenPlayer: () -> Unit,
    playlistDetail: Boolean
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val colors by controller.colorState.collectAsStateWithLifecycle()
    val palette = remember(track.id, colors) { getTrackPalette(track, colors) }
    val dark = isSystemInDarkTheme()
    val accent = if (playlistDetail) PlaylistDetailAccent else palette.primary
    val duration = state.durationMs.takeIf { it > 0 } ?: (track.durationSeconds * 1000L)
    MareaFloatingMiniPlayer(
        track = track, isPlaying = state.playing,
        progress = if (duration > 0) (state.currentTimeMs.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        surface = if (dark) MareaSurfaceDark else MareaSurfaceLight,
        onSurface = if (dark) MareaOnSurfaceDark else MareaOnSurfaceLight,
        secondary = if (dark) MareaSecondaryDark else MareaSecondaryLight,
        lilac = accent, peach = if (playlistDetail) accent else palette.tertiary,
        onAccent = if (playlistDetail) Color(0xFF351B10)
            else if (accent.luminance() > 0.4f) Color(0xFF0F2233) else Color.White,
        darkTheme = dark, playlistDetail = playlistDetail,
        onPlayPause = controller::toggleCurrent, onClick = onOpenPlayer,
        onSwipeLeft = { controller.prev(forceTrackChange = true) }, onSwipeRight = controller::next
    )
}

@Composable
private fun MusicSectionMenu(
    selected: MusicSection,
    onSelect: (MusicSection) -> Unit,
    playlistDetail: Boolean,
    isHome: Boolean
) {
    val dark = isSystemInDarkTheme()
    val compact = playlistDetail || isHome
    val surface = when {
        !dark -> MareaSurfaceLight
        playlistDetail -> PlaylistDetailSurface
        isHome -> MusicHomeSurface
        else -> MareaSurfaceDark
    }
    val text = if (dark) MareaOnSurfaceDark else MareaOnSurfaceLight
    val secondary = if (dark) MareaSecondaryDark else MareaSecondaryLight
    val accent = when {
        playlistDetail -> if (dark) PlaylistDetailAccent else PlaylistDetailAccentLight
        isHome -> if (dark) MusicHomeAccent else MusicHomeAccentLight
        else -> Color(0xFF70A896)
    }
    val outline = when {
        playlistDetail && dark -> PlaylistDetailBorder
        isHome && dark -> MusicHomeOutline
        else -> secondary.copy(alpha = 0.2f)
    }
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(26.dp)
    Surface(color = surface, shape = shape, shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().border(1.dp, outline, shape)) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
            MusicSection.entries.forEach { section ->
                val active = section == selected
                val tint by animateColorAsState(if (active) accent else if (isHome) secondary else text.copy(alpha = 0.6f), label = "musicTabTint")
                val fill by animateColorAsState(if (active) accent.copy(alpha = if (isHome) 0.19f else 0.14f) else Color.Transparent,
                    label = "musicTabBackground")
                Column(Modifier.weight(1f).height(if (compact) 52.dp else 62.dp).clip(RoundedCornerShape(20.dp)).background(fill)
                    .selectable(selected = active, role = Role.Tab, onClick = {
                        focusManager.clearFocus()
                        onSelect(section)
                    })
                    .padding(horizontal = 2.dp, vertical = if (compact) 3.dp else 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    Icon(when (section) {
                        MusicSection.HOME -> if (compact) Icons.Outlined.Home else Icons.Default.Home
                        MusicSection.DISCOVER -> if (compact) Icons.Outlined.Search else Icons.Default.Search
                        MusicSection.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                        MusicSection.LIBRARY -> if (compact) Icons.Outlined.LibraryMusic else Icons.Default.LibraryMusic
                    }, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(section.label, color = tint, fontFamily = BricolageGrotesque,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (compact) 10.sp else 11.sp,
                        lineHeight = if (compact) 14.sp else TextUnit.Unspecified,
                        letterSpacing = if (compact) 0.sp else TextUnit.Unspecified,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
