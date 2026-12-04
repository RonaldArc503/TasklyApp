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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.domain.model.MusicTrack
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
    val background = when {
        !dark -> MareaBackgroundLight
        playlistDetail -> PlaylistDetailBackground
        else -> MusicHomeBackground
    }
    Column(Modifier.fillMaxWidth().background(background).navigationBarsPadding()
        .padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MusicNavigationPlayer(controller, onOpenPlayer)
        MusicSectionMenu(selected, onSelect, playlistDetail)
    }
}

@Composable
private fun MusicNavigationPlayer(
    controller: AudioPlayerController,
    onOpenPlayer: () -> Unit
) {
    val state by controller.state.collectAsStateWithLifecycle()
    val track = state.currentTrack ?: return
    val favorites: MusicPlayerFavoritesViewModel = hiltViewModel()
    val trackActions: MusicTrackActionsViewModel = hiltViewModel()
    val colors by controller.colorState.collectAsStateWithLifecycle()
    val palette = remember(track.id, colors) { getTrackPalette(track, colors) }
    val dark = isSystemInDarkTheme()
    val favoriteState by favorites.favorites.collectAsStateWithLifecycle()
    val savingFavorite by favorites.saving.collectAsStateWithLifecycle()
    val notice by favorites.notice.collectAsStateWithLifecycle()
    val song = remember(track) {
        MusicTrack(track.id, track.url, track.name, track.msgId, track.durationSeconds, track.thumbnailUrl,
            artist = track.artist, sourceChannel = track.sourceChannel)
    }
    val onSurface = if (dark) MareaOnSurfaceDark else MareaOnSurfaceLight
    val duration = state.durationMs.takeIf { it > 0 } ?: (track.durationSeconds * 1000L)
    MareaFloatingMiniPlayer(
        track = track, isPlaying = state.playing,
        progress = if (duration > 0) (state.currentTimeMs.toFloat() / duration).coerceIn(0f, 1f) else 0f,
        onSurface = onSurface,
        secondary = if (dark) MareaSecondaryDark else MareaSecondaryLight,
        lilac = palette.primary, peach = palette.tertiary,
        darkTheme = dark,
        favorite = track.id in favoriteState.ids,
        favoriteEnabled = favoriteState.ready && savingFavorite == null,
        onToggleFavorite = { favorites.toggle(track) },
        playlistButton = { MusicPlayerAddToPlaylist(song, trackActions, onSurface) },
        onPlayPause = controller::toggleCurrent, onClick = onOpenPlayer,
        onPreviousTrack = { controller.prev(forceTrackChange = true) },
        onNextTrack = controller::next
    )
    MusicActionNotice(notice?.takeIf { it.favorite == null }?.message, favorites::clearNotice)
}

@Composable
private fun MusicSectionMenu(
    selected: MusicSection,
    onSelect: (MusicSection) -> Unit,
    playlistDetail: Boolean
) {
    val dark = isSystemInDarkTheme()
    val surface = when {
        !dark -> MareaSurfaceLight
        playlistDetail -> PlaylistDetailSurface
        else -> MusicHomeSurface
    }
    val text = if (dark) MareaOnSurfaceDark else MareaOnSurfaceLight
    val secondary = if (dark) MareaSecondaryDark else MareaSecondaryLight
    val accent = when {
        playlistDetail -> if (dark) PlaylistDetailAccent else PlaylistDetailAccentLight
        else -> if (dark) MusicHomeAccent else MusicHomeAccentLight
    }
    val outline = when {
        playlistDetail && dark -> PlaylistDetailBorder
        dark -> MusicHomeOutline
        else -> secondary.copy(alpha = 0.2f)
    }
    val inactiveTint = if (playlistDetail) text.copy(alpha = 0.6f) else secondary
    val activeFill = accent.copy(alpha = if (playlistDetail) 0.14f else 0.19f)
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(26.dp)
    Surface(color = surface, shape = shape, shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth().border(1.dp, outline, shape)) {
        Row(Modifier.fillMaxWidth().selectableGroup().padding(6.dp)) {
            MusicSection.entries.forEach { section ->
                val active = section == selected
                val tint by animateColorAsState(if (active) accent else inactiveTint, label = "musicTabTint")
                val fill by animateColorAsState(if (active) activeFill else Color.Transparent,
                    label = "musicTabBackground")
                Column(Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(20.dp)).background(fill)
                    .selectable(selected = active, role = Role.Tab, onClick = {
                        focusManager.clearFocus()
                        onSelect(section)
                    })
                    .padding(horizontal = 2.dp, vertical = 3.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)) {
                    Icon(when (section) {
                        MusicSection.HOME -> Icons.Outlined.Home
                        MusicSection.DISCOVER -> Icons.Outlined.Search
                        MusicSection.PLAYLISTS -> Icons.AutoMirrored.Filled.QueueMusic
                        MusicSection.LIBRARY -> Icons.Outlined.LibraryMusic
                    }, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
                    Text(section.label, color = tint, fontFamily = BricolageGrotesque,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        letterSpacing = 0.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
