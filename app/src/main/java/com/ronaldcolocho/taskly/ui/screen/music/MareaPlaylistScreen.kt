package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.audio.AudioRepeatMode
import com.ronaldcolocho.taskly.audio.AudioTrack
import com.ronaldcolocho.taskly.audio.QueueResult
import com.ronaldcolocho.taskly.domain.model.MediaDownloadState
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.normalizeMusicQuery
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque
import com.ronaldcolocho.taskly.ui.theme.MareaBackgroundLight
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceDark
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceLight
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryDark
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryLight
import com.ronaldcolocho.taskly.ui.theme.MareaSurfaceLight
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// ─────────────────────────────────────────────────────────────────────────────
//  MareaPlaylistScreen — Pantalla de Playlist con diseño "Marea"
// ─────────────────────────────────────────────────────────────────────────────

internal val PlaylistDetailAccent = Color(0xFFE9A78A)
internal val PlaylistDetailAccentLight = Color(0xFF8B482D)
internal val PlaylistDetailBackground = Color(0xFF0C1928)
internal val PlaylistDetailSurface = Color(0xFF13283C)
internal val PlaylistDetailBorder = Color(0xFF25435E)

internal enum class MareaSortOption(val label: String) {
    ORIGINAL("Como las agregaste"),
    MOST_PLAYED("Más intensas primero"),
    SHORTEST("Más cortas primero"),
    LONGEST("Más largas primero")
}

@Composable
fun MareaPlaylistScreen(
    audioController: AudioPlayerController,
    onNavigateBack: () -> Unit,
    onOpenPlayer: (String) -> Unit = {},
    viewModel: PlaylistDetailViewModel,
    libraryViewModel: MusicLibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    trackActions: MusicTrackActionsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    playlistActions: MusicPlaylistActionsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val playlist by viewModel.selectedPlaylist.collectAsStateWithLifecycle()
    val saved by viewModel.saved.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val savedNotice by viewModel.notice.collectAsStateWithLifecycle()
    MareaPlaylistContent(audioController, onNavigateBack, onOpenPlayer,
        playlistId = viewModel.selectedPlaylistId, playlist = playlist, tracks = tracks, error = error,
        onClearError = viewModel::clearError, downloadedTracks = downloadedTracks,
        savedNotice = savedNotice, clearNotice = viewModel::clearNotice,
        onLoadDownloaded = viewModel::loadDownloadedTracks, onAddTrack = viewModel::addTrack,
        onRemoveTrack = viewModel::removeTrack,
        shareAction = if (playlist?.sharedOwnerId?.isNotBlank() == true && !saved) {
            MareaPlaylistAction(if (saving) "Guardando…" else "Guardar en mi biblioteca", !saving, viewModel::saveShared)
        } else null,
        libraryViewModel = libraryViewModel, trackActions = trackActions, playlistActions = playlistActions)
}

internal data class MareaPlaylistAction(val label: String, val enabled: Boolean, val onClick: () -> Unit)

@Composable
internal fun MareaPlaylistContent(
    audioController: AudioPlayerController,
    onNavigateBack: () -> Unit,
    onOpenPlayer: (String) -> Unit,
    playlistId: String,
    playlist: MusicPlaylist?,
    tracks: List<MusicTrack>,
    error: String?,
    onClearError: () -> Unit,
    downloadedTracks: List<MusicTrack> = emptyList(),
    savedNotice: String? = null,
    clearNotice: () -> Unit = {},
    onLoadDownloaded: (() -> Unit)? = null,
    onAddTrack: (MusicTrack) -> Unit = {},
    onRemoveTrack: (MusicTrack) -> Unit = {},
    shareAction: MareaPlaylistAction? = null,
    copyAction: MareaPlaylistAction? = null,
    catalogOriginal: Boolean = false,
    album: Boolean = false,
    catalogByline: String = "",
    loading: Boolean = false,
    onRetry: (() -> Unit)? = null,
    libraryViewModel: MusicLibraryViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    trackActions: MusicTrackActionsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    playlistActions: MusicPlaylistActionsViewModel = androidx.hilt.navigation.compose.hiltViewModel()
) {
    val playerState by audioController.state.collectAsStateWithLifecycle()
    val library by libraryViewModel.library.collectAsStateWithLifecycle()
    val libraryError by libraryViewModel.error.collectAsStateWithLifecycle()
    val editable = !catalogOriginal && playlist?.editable == true
    val downloadStates by trackActions.downloadStates.collectAsStateWithLifecycle()
    val actionNotice by playlistActions.notice.collectAsStateWithLifecycle()
    var selectedTrack by remember { mutableStateOf<MusicTrack?>(null) }
    MusicPlaylistPickerSheet(selectedTrack, trackActions) { selectedTrack = null }
    MusicActionNotice(actionNotice, playlistActions::clearNotice)

    val isPlayingFromThisPlaylist = playerState.currentTrack?.let { current ->
        current.playlistId == playlistId && tracks.any { it.id == current.id }
    } == true

    // Detect system accessibility animation settings
    val context = LocalContext.current
    val animationsEnabled = remember(context) {
        try {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }

    // Theme tokens — Soft, muted, calm aesthetic colors (avoids harsh bright/neon tones)
    val darkTheme = isSystemInDarkTheme()
    val background = if (darkTheme) PlaylistDetailBackground else MareaBackgroundLight
    val surface = if (darkTheme) PlaylistDetailSurface else MareaSurfaceLight
    val outline = if (darkTheme) PlaylistDetailBorder else MareaSecondaryLight.copy(alpha = 0.25f)
    val onSurface  = if (darkTheme) MareaOnSurfaceDark  else MareaOnSurfaceLight
    val secondary  = if (darkTheme) MareaSecondaryDark  else MareaSecondaryLight
    val peach = if (darkTheme) PlaylistDetailAccent else PlaylistDetailAccentLight
    val mint       = Color(0xFF70A896)  // Soft muted sage/mint (replaces electric #8FF0CF)
    val onAccent = Color(0xFF351B10)

    var showAdd by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable(playlistId) { mutableStateOf(false) }
    var searchQuery by rememberSaveable(playlistId) { mutableStateOf("") }
    val searchFocus = remember { FocusRequester() }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackColor by remember { mutableStateOf(mint) }

    val favoriteTrackIds = remember(library.items) {
        library.items.filter { it.favorite }.mapTo(hashSetOf()) { it.track.id }
    }
    val offlineTrackIds = remember(library.items) {
        library.items.filter { it.availableOffline }.mapTo(hashSetOf()) { it.track.id }
    }
    val downloadedCount = remember(tracks, offlineTrackIds, downloadStates) {
        countPlaylistDownloads(tracks, offlineTrackIds, downloadStates)
    }

    // Sorting state
    var selectedSort by rememberSaveable(playlistId) { mutableStateOf(MareaSortOption.ORIGINAL) }
    val sortedTracks = remember(tracks, selectedSort) {
        when (selectedSort) {
            MareaSortOption.ORIGINAL    -> tracks
            MareaSortOption.MOST_PLAYED -> tracks.sortedByDescending { it.playCount }
            MareaSortOption.SHORTEST    -> tracks.sortedBy { it.durationSeconds }
            MareaSortOption.LONGEST     -> tracks.sortedByDescending { it.durationSeconds }
        }
    }

    val visibleTracks = remember(sortedTracks, searchQuery) {
        val terms = normalizeMusicQuery(searchQuery).split(' ').filter(String::isNotBlank)
        if (terms.isEmpty()) sortedTracks else sortedTracks.filter { track ->
            val text = normalizeMusicQuery("${track.name} ${track.artist} ${track.sourceChannel}")
            terms.all { it in text }
        }
    }
    val totalDurationMin = remember(tracks) { tracks.sumOf { it.durationSeconds.toLong() } / 60 }

    LaunchedEffect(showAdd) {
        if (showAdd) onLoadDownloaded?.invoke()
    }

    LaunchedEffect(savedNotice) {
        savedNotice?.let { feedbackMessage = it; feedbackColor = mint; clearNotice() }
    }

    // Floating feedback auto-dismiss
    LaunchedEffect(feedbackMessage) {
        if (feedbackMessage != null) {
            delay(2200)
            feedbackMessage = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(
                0f to if (darkTheme) Color(0xFF252E3B) else surface,
                0.72f to background
            ))
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start  = 16.dp,
                end    = 16.dp,
                top    = 12.dp,
                bottom = 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // ── Top Bar & Back Button ────────────────────────────
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MareaIconButton(
                        onClick = onNavigateBack,
                        contentDescription = "Volver",
                        surface = surface,
                        size = 48.dp
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = null,
                            tint = onSurface,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (!catalogOriginal && playlist?.isFavorites != true) MusicPlaylistMenu(playlist, playlistActions)
                }
            }

            // ── Error Banner ─────────────────────────────────────
            if (error != null) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = error.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onRetry ?: onClearError) {
                                Text(if (onRetry == null) "Cerrar" else "Reintentar", color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }
                }
            }

            // ── 1. Header (Marea viva cover + Título + Info) ──
            item {
                MareaPlaylistHeader(
                    playlist           = playlist,
                    trackCount         = tracks.size,
                    totalMinutes       = totalDurationMin,
                    centerColor        = surface,
                    onSurface          = onSurface,
                    secondary          = secondary,
                    accent             = peach,
                    animationsEnabled  = animationsEnabled,
                    squareCover        = catalogOriginal || playlist?.isYoutubeCopy == true,
                    album              = album,
                    byline             = catalogByline,
                    loading            = loading
                )
            }

            if (shareAction != null) item {
                TextButton(enabled = shareAction.enabled, onClick = shareAction.onClick) {
                    Text(shareAction.label)
                }
            }

            // ── 2. Fila de Acciones Principales ──────────────────
            item {
                Spacer(Modifier.height(10.dp))
                MareaPrimaryActionsRow(
                    isPlayingFromPlaylist = isPlayingFromThisPlaylist,
                    isPlaying             = playerState.playing,
                    repeatMode            = playerState.repeatMode,
                    shuffleActive         = playerState.shuffleModeEnabled && isPlayingFromThisPlaylist,
                    timerEndAt            = playerState.sleepTimerEndAt,
                    hasTracks             = tracks.isNotEmpty(),
                    accent                = peach,
                    surface               = surface,
                    outline               = outline,
                    onSurface             = onSurface,
                    onAccent              = onAccent,
                    onPlayPause = {
                        if (isPlayingFromThisPlaylist) {
                            audioController.toggleCurrent()
                        } else if (sortedTracks.isNotEmpty()) {
                            playTracks(audioController, sortedTracks, sortedTracks.first(), playlistId, playlist?.name)
                        }
                    },
                    onShuffle = {
                        if (tracks.isNotEmpty()) {
                            if (isPlayingFromThisPlaylist) {
                                audioController.toggleShuffle()
                            } else {
                                audioController.setShuffleMode(true)
                                playTracks(audioController, sortedTracks, sortedTracks.random(), playlistId, playlist?.name)
                            }
                        }
                    },
                    onRepeat = audioController::cycleRepeatMode,
                    onTimer = {
                        audioController.cycleSleepTimer()
                        if (audioController.state.value.sleepTimerDurationMs == null) {
                            feedbackMessage = "Temporizador apagado"
                            feedbackColor = peach
                        }
                    }
                )
            }

            item {
                Spacer(Modifier.height(10.dp))
                PlaylistOrderAndSearch(
                    selected = selectedSort,
                    searchOpen = searchOpen,
                    textColor = onSurface,
                    downloadedCount = downloadedCount,
                    accent = peach,
                    onAccent = onAccent,
                    onSelect = { selectedSort = it },
                    onToggleSearch = {
                        if (searchOpen) searchQuery = ""
                        searchOpen = !searchOpen
                    }
                )
                if (searchOpen) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Buscar en esta lista") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp).focusRequester(searchFocus),
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, "Borrar búsqueda")
                            }
                        }
                    )
                    LaunchedEffect(searchFocus) { searchFocus.requestFocus() }
                }
            }

            if (editable) {
                item { PlaylistAddSongs(peach) { showAdd = true } }
            }
            if (copyAction != null) item {
                PlaylistAddSongs(peach, label = copyAction.label, enabled = copyAction.enabled, onClick = copyAction.onClick)
            }

            if (loading) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = peach) }
            } else if (visibleTracks.isEmpty() && error == null) {
                item {
                    Text(
                        text = if (searchQuery.isNotBlank()) "No se encontraron canciones."
                            else if (playlist?.isFavorites == true) "Las canciones que marques con Me gusta aparecerán aquí."
                            else "Esta lista no tiene canciones.",
                        color = secondary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)
                    )
                }
            } else {
                items(visibleTracks, key = { it.id }) { track ->
                    val isActive = isPlayingFromThisPlaylist && playerState.currentTrack?.id == track.id
                    val isFavorite = playlist?.isFavorites == true || track.id in favoriteTrackIds

                    MareaTrackRowItem(
                        track              = track,
                        isActive           = isActive,
                        isPlaying          = isActive && playerState.playing,
                        isFavorite         = isFavorite,
                        onSurface          = onSurface,
                        secondary          = secondary,
                        peach              = peach,
                        mint               = mint,
                        animationsEnabled  = animationsEnabled,
                        onClick = {
                            playTracks(audioController, sortedTracks, track, playlistId, playlist?.name)
                            onOpenPlayer(playlist?.name ?: "Mi lista")
                        },
                        onSwipeFavorite = {
                            libraryViewModel.setFavorite(track, !isFavorite)
                        },
                        onSwipeQueue = {
                            val audioTrack = AudioTrack(
                                id              = track.id,
                                url             = track.url,
                                name            = track.name,
                                msgId           = track.sourceMessageId,
                                durationSeconds = track.durationSeconds,
                                thumbnailUrl    = track.thumbnailUrl,
                                playlistId      = playlistId,
                                artist          = track.artist
                            )
                            val allAudioTracks = sortedTracks.map {
                                AudioTrack(
                                    id              = it.id,
                                    url             = it.url,
                                    name            = it.name,
                                    msgId           = it.sourceMessageId,
                                    durationSeconds = it.durationSeconds,
                                    thumbnailUrl    = it.thumbnailUrl,
                                    playlistId      = playlistId,
                                    artist          = it.artist
                                )
                            }
                            when (audioController.addToQueueNext(audioTrack, playlistFallback = allAudioTracks)) {
                                QueueResult.ALREADY_PLAYING -> {
                                    feedbackMessage = "Ya se está reproduciendo: ${track.name}"
                                    feedbackColor = peach
                                }
                                QueueResult.PLAYING_NOW -> {
                                    feedbackMessage = "Reproduciendo ahora: ${track.name}"
                                    feedbackColor = mint
                                }
                                QueueResult.ADDED_AS_NEXT -> {
                                    feedbackMessage = "Se reproducirá a continuación: ${track.name}"
                                    feedbackColor = mint
                                }
                                QueueResult.ADDED_TO_QUEUE -> {
                                    feedbackMessage = "Agregada a la cola tras la anterior: ${track.name}"
                                    feedbackColor = peach
                                }
                            }
                        },
                        onQueueEnd = {
                            audioController.addToQueueEnd(track.toAudioTrack(playlistId,
                                com.ronaldcolocho.taskly.audio.DjTheme.fromPlaylist(playlist?.name)))
                            feedbackMessage = "Agregada al final: ${track.name}"
                            feedbackColor = mint
                        },
                        canRemove = editable,
                        offline = track.id in offlineTrackIds,
                        download = downloadStates[track.id] ?: trackActions.downloadState(track.id),
                        onAddToPlaylist = { selectedTrack = track },
                        onDownload = { trackActions.download(track) },
                        onRemove = { onRemoveTrack(track) }
                    )
                }
            }
        }

        // ── 7. Floating Toast / Snackbar de confirmación ───────────
        AnimatedVisibility(
            visible = feedbackMessage != null,
            enter   = slideInVertically { -it } + fadeIn(),
            exit    = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 16.dp, start = 22.dp, end = 22.dp)
                .zIndex(99f)
        ) {
            Box(
                modifier = Modifier
                    .shadow(12.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(surface)
                    .border(1.5.dp, feedbackColor.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(feedbackColor)
                    )
                    Text(
                        text     = feedbackMessage.orEmpty(),
                        style    = androidx.compose.ui.text.TextStyle(
                            fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.SemiBold,
                            fontSize   = 14.sp
                        ),
                        color    = onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    LaunchedEffect(libraryError) {
        libraryError?.let { feedbackMessage = it; feedbackColor = peach; libraryViewModel.clearError() }
    }

    if (showAdd) {
        DownloadedAudioDialog(
            tracks      = (library.items.filter { it.availableOffline }.map { it.track } + downloadedTracks).distinctBy { it.id },
            existingIds = tracks.mapTo(mutableSetOf()) { it.id },
            onAdd       = onAddTrack,
            onPreview   = { track -> previewTrack(audioController, track) }
        ) { showAdd = false }
    }
}

@Composable
private fun MareaPlaylistHeader(
    playlist: MusicPlaylist?,
    trackCount: Int,
    totalMinutes: Long,
    centerColor: Color,
    onSurface: Color,
    secondary: Color,
    accent: Color,
    animationsEnabled: Boolean,
    squareCover: Boolean,
    album: Boolean,
    byline: String,
    loading: Boolean
) {
    val mint = Color(0xFFA5D9BE)
    val lavender = Color(0xFFADA0DA)
    val apricot = Color(0xFFEAB098)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (squareCover) {
            Box(Modifier.size(114.dp).clip(RoundedCornerShape(16.dp)).background(centerColor),
                contentAlignment = Alignment.Center) {
                val coverUrl = playlist?.coverUrl.orEmpty()
                if (coverUrl.isNotBlank()) {
                    AsyncImage(coverUrl, "Portada cuadrada", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                } else {
                    Icon(Icons.Default.LibraryMusic, "Portada de la lista", tint = secondary)
                }
            }
        } else {
            val tilt by rememberInfiniteTransition(label = "playlistCover").animateFloat(
                initialValue = -6f,
                targetValue = 6f,
                animationSpec = infiniteRepeatable(tween(9000, easing = EaseInOutCubic), RepeatMode.Reverse),
                label = "tiltAngle"
            )
            Box(
                modifier = Modifier.size(114.dp)
                    .graphicsLayer { rotationZ = if (animationsEnabled) tilt else 0f }
                    .drawBehind {
                        val discRadius = size.minDimension * 0.43f
                        val customCover = playlist?.coverColor?.gradient()
                        drawCircle(lavender.copy(alpha = 0.38f))
                        drawCircle(
                            brush = customCover ?: Brush.sweepGradient(
                                listOf(lavender, apricot, mint, lavender),
                                center
                            ),
                            radius = discRadius
                        )
                        repeat(5) { groove ->
                            drawCircle(
                                color = centerColor.copy(alpha = 0.14f),
                                radius = discRadius * (0.46f + groove * 0.115f),
                                style = Stroke(1.dp.toPx())
                            )
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                val coverUrl = playlist?.coverUrl.orEmpty()
                if (coverUrl.isNotBlank()) {
                    AsyncImage(
                        model = coverUrl,
                        contentDescription = "Carátula de la lista",
                        modifier = Modifier.fillMaxSize(0.86f).clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                }
                if (playlist?.isFavorites == true) {
                    Icon(Icons.Default.Favorite, contentDescription = null, tint = Color.White, modifier = Modifier.size(37.dp))
                } else Box(
                    Modifier.size(38.dp).clip(CircleShape).background(centerColor)
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                when {
                    album -> "ÁLBUM"
                    playlist?.isFavorites == true -> "LISTA FIJA"
                    else -> "LISTA"
                },
                color = accent, fontFamily = BricolageGrotesque,
                fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp
            )
            Text(
                playlist?.name ?: "Mi lista", color = onSurface,
                fontFamily = BricolageGrotesque, fontWeight = FontWeight.ExtraBold,
                fontSize = 34.sp, lineHeight = 36.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            val duration = if (totalMinutes < 60) "$totalMinutes min"
                else "${totalMinutes / 60} h ${totalMinutes % 60} min"
            val count = if (trackCount == 1) "1 canción" else "$trackCount canciones"
            Text(
                if (loading) "Cargando canciones…" else "$count · $duration", color = secondary,
                fontFamily = BricolageGrotesque, fontSize = 13.sp, lineHeight = 17.sp
            )
            if (byline.isNotBlank()) Text(byline, color = secondary, fontFamily = BricolageGrotesque,
                fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MareaPrimaryActionsRow(
    isPlayingFromPlaylist: Boolean,
    isPlaying: Boolean,
    repeatMode: AudioRepeatMode,
    shuffleActive: Boolean,
    timerEndAt: Long?,
    hasTracks: Boolean,
    accent: Color,
    surface: Color,
    outline: Color,
    onSurface: Color,
    onAccent: Color,
    onPlayPause: () -> Unit,
    onShuffle: () -> Unit,
    onRepeat: () -> Unit,
    onTimer: () -> Unit
) {
    val showPause = isPlayingFromPlaylist && isPlaying
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val shape = RoundedCornerShape(18.dp)
        Box(
            modifier = Modifier.weight(1f).height(52.dp).clip(shape)
                .background(PlaylistDetailAccent.copy(alpha = if (hasTracks) 1f else 0.45f))
                .clickable(enabled = hasTracks, role = Role.Button, onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(if (showPause) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null, tint = onAccent, modifier = Modifier.size(22.dp))
                Text(
                    if (showPause) "Pausa" else "Reproducir",
                    color = onAccent, fontFamily = BricolageGrotesque, fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        val controls = Modifier.size(52.dp).border(1.dp, outline, shape)
        PlaylistActionIcon(
            controls, Icons.Default.Shuffle,
            if (shuffleActive) "Desactivar reproducción aleatoria" else "Reproducción aleatoria",
            shuffleActive, accent, surface, onSurface, onShuffle, enabled = hasTracks
        )
        val repeatLabel = when (repeatMode) {
            AudioRepeatMode.OFF -> "Repetir: desactivado"
            AudioRepeatMode.ALL -> "Repetir: toda la lista"
            AudioRepeatMode.ONE -> "Repetir: una canción"
        }
        PlaylistActionIcon(
            controls, if (repeatMode == AudioRepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
            repeatLabel, repeatMode != AudioRepeatMode.OFF, accent, surface, onSurface, onRepeat
        )
        MusicSleepTimerButton(
            timerEndAt, onSurface, accent, onTimer,
            modifier = Modifier.sizeIn(minWidth = 52.dp, minHeight = 52.dp)
                .border(1.dp, outline, shape).clip(shape).background(surface),
            icon = Icons.Outlined.Timer
        )
    }
}

@Composable
private fun PlaylistActionIcon(
    modifier: Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    surface: Color,
    onSurface: Color,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    val tint = if (active) accent else onSurface
    Box(
        modifier = modifier.clip(RoundedCornerShape(18.dp)).background(surface)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, label, tint = tint.copy(alpha = if (enabled) 1f else 0.4f), modifier = Modifier.size(22.dp))
        if (active) Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 5.dp)
                .size(4.dp).background(accent, CircleShape)
        )
    }
}

internal fun countPlaylistDownloads(
    tracks: List<MusicTrack>,
    offlineTrackIds: Set<String>,
    downloadStates: Map<String, MediaDownloadState>
): Int = tracks.count { it.id in offlineTrackIds || downloadStates[it.id] is MediaDownloadState.Downloaded }

@Composable
internal fun PlaylistOrderAndSearch(
    selected: MareaSortOption,
    searchOpen: Boolean,
    textColor: Color,
    downloadedCount: Int,
    accent: Color,
    onAccent: Color,
    onSelect: (MareaSortOption) -> Unit,
    onToggleSearch: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { expanded = true }
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(selected.label, color = textColor, fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Icon(Icons.Default.KeyboardArrowDown, null, tint = textColor, modifier = Modifier.size(19.dp))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                MareaSortOption.entries.forEach { option ->
                    DropdownMenuItem(text = {
                        Text(option.label, fontWeight = if (option == selected) FontWeight.Bold else FontWeight.Normal)
                    }, onClick = {
                        expanded = false
                        onSelect(option)
                    })
                }
            }
        }
        Box(Modifier.size(width = 56.dp, height = 48.dp), contentAlignment = Alignment.Center) {
            BadgedBox(
                modifier = Modifier.clearAndSetSemantics {
                    contentDescription = if (downloadedCount == 1) "1 canción descargada"
                        else "$downloadedCount canciones descargadas"
                },
                badge = {
                    Badge(containerColor = PlaylistDetailAccent, contentColor = onAccent) {
                        Text(downloadedCount.toString())
                    }
                }
            ) {
                Icon(Icons.Default.Download, contentDescription = null, tint = accent)
            }
        }
        IconButton(onClick = onToggleSearch) {
            Icon(if (searchOpen) Icons.Default.Close else Icons.Default.Search,
                if (searchOpen) "Cerrar búsqueda" else "Buscar en esta lista", tint = textColor)
        }
    }
}

@Composable
private fun PlaylistAddSongs(
    accent: Color, label: String = "Agregar canciones", enabled: Boolean = true, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(17.dp)
    Row(
        modifier = Modifier.fillMaxWidth().height(49.dp).clip(shape)
            .drawBehind {
                val width = 1.dp.toPx()
                drawRoundRect(
                    color = accent.copy(alpha = 0.52f),
                    topLeft = Offset(width / 2f, width / 2f),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(17.dp.toPx()),
                    style = Stroke(width, pathEffect = PathEffect.dashPathEffect(
                        floatArrayOf(3.dp.toPx(), 2.dp.toPx())
                    ))
                )
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        if (label == "Agregar canciones") Icon(Icons.Default.Add, null, tint = accent, modifier = Modifier.size(22.dp))
        Text(label, color = accent.copy(alpha = if (enabled) 1f else 0.55f), fontFamily = BricolageGrotesque,
            fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
internal fun MareaTrackRowItem(
    track             : MusicTrack,
    isActive          : Boolean,
    isPlaying         : Boolean,
    isFavorite        : Boolean,
    onSurface         : Color,
    secondary         : Color,
    peach             : Color,
    mint              : Color,
    animationsEnabled : Boolean,
    onClick           : () -> Unit,
    onSwipeFavorite   : () -> Unit,
    onSwipeQueue      : () -> Unit,
    onQueueEnd        : () -> Unit,
    onRemove          : () -> Unit,
    canRemove         : Boolean,
    offline           : Boolean,
    download          : MediaDownloadState?,
    onAddToPlaylist   : () -> Unit,
    onDownload        : () -> Unit
) {
    val offsetX = remember { Animatable(0f) }
    val scope   = rememberCoroutineScope()
    var showActions by remember { mutableStateOf(false) }
    val swipeFavorite by rememberUpdatedState(onSwipeFavorite)
    val swipeQueue by rememberUpdatedState(onSwipeQueue)
    val downloadStatus = if (offline) null else when (download) {
        MediaDownloadState.Queued -> "En cola de descarga"
        is MediaDownloadState.Downloading -> {
            val percent = (download.progress.coerceIn(0f, 1f) * 100).toInt()
            if (percent > 0) "Descargando $percent %" else "Descargando…"
        }
        is MediaDownloadState.Error -> "Descarga fallida · Reintentar"
        else -> null
    }

    // Swipe reveal colors & icons
    val currentOffset = offsetX.value
    val isSwipingRight = currentOffset > 20f
    val isSwipingLeft  = currentOffset < -20f

    val swipeRevealBg = when {
        isSwipingRight -> mint
        isSwipingLeft  -> peach
        else           -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(swipeRevealBg)
    ) {
        // Background swipe label & icon
        if (isSwipingRight) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector        = Icons.Default.Favorite,
                    contentDescription = null,
                    tint               = Color(0xFF10233A),
                    modifier           = Modifier.size(20.dp)
                )
                Text(
                    text       = "Guardar",
                    fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold,
                    fontSize   = 14.sp,
                    color      = Color(0xFF10233A)
                )
            }
        } else if (isSwipingLeft) {
            Row(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text       = "A la cola +",
                    fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold,
                    fontSize   = 14.sp,
                    color      = Color(0xFF10233A)
                )
                Icon(
                    imageVector        = Icons.Default.LibraryMusic,
                    contentDescription = null,
                    tint               = Color(0xFF10233A),
                    modifier           = Modifier.size(20.dp)
                )
            }
        }

        // Foreground content row (slides with gestures)
        Row(
            modifier = Modifier
                .offset { IntOffset(currentOffset.roundToInt(), 0) }
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .clickable(onClick = onClick)
                .pointerInput(track.id) {
                    var totalDrag = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDrag = 0f },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            totalDrag += dragAmount
                            scope.launch {
                                offsetX.snapTo(totalDrag.coerceIn(-130.dp.toPx(), 130.dp.toPx()))
                            }
                        },
                        onDragEnd = {
                            if (totalDrag > 70.dp.toPx()) {
                                swipeFavorite()
                            } else if (totalDrag < -70.dp.toPx()) {
                                swipeQueue()
                            }
                            scope.launch {
                                offsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f, tween(150)) }
                        }
                    )
                }
                .padding(start = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Track thumbnail (16/24/18/26dp corners)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                MareaTrackColor(track.id, 0),
                                MareaTrackColor(track.id, 1)
                            )
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (track.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model              = track.thumbnailUrl,
                        contentDescription = null,
                        modifier           = Modifier.fillMaxSize(),
                        contentScale       = ContentScale.Crop
                    )
                }

                MusicDownloadBadge(offline, download, track.name, onDownload)
            }

            // Title & Artist
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text     = track.name,
                    style    = androidx.compose.ui.text.TextStyle(
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        lineHeight = 17.sp
                    ),
                    color    = if (isActive) peach else onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment     = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text     = track.artist.ifBlank { track.sourceChannel.ifBlank { "Taskly" } },
                        modifier = Modifier.weight(1f, fill = false),
                        style    = androidx.compose.ui.text.TextStyle(
                            fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.Normal,
                            fontSize   = 13.sp
                        ),
                        color    = secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActive) {
                        MareaEqualizerBars(isPlaying, animationsEnabled, peach)
                    } else {
                        MareaMiniWaveform(track.id, secondary)
                    }
                    if (isFavorite) {
                        Icon(
                            imageVector        = Icons.Default.Favorite,
                            contentDescription = "Favorita",
                            tint               = peach,
                            modifier           = Modifier.size(13.dp)
                        )
                    }
                }
                if (downloadStatus != null) {
                    Text(
                        text = downloadStatus,
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        color = peach,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Mini 9-bar waveform (52x30dp)
            // Duration: fixed 34dp width, tabular figures, aligned end
            val durStr = if (track.durationSeconds > 0) {
                "%d:%02d".format(track.durationSeconds / 60, track.durationSeconds % 60)
            } else "--:--"

            Text(
                text      = durStr,
                style     = androidx.compose.ui.text.TextStyle(
                    fontFamily          = BricolageGrotesque,
                    fontWeight          = FontWeight.Normal,
                    fontSize            = 13.sp,
                    fontFeatureSettings = "\"tnum\" on"
                ),
                color     = secondary,
                modifier  = Modifier.width(38.dp),
                maxLines = 1,
                textAlign = TextAlign.End
            )

            IconButton(onClick = { showActions = true }, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.MoreVert, "Opciones de ${track.name}", tint = secondary, modifier = Modifier.size(18.dp))
            }
        }
    }
    if (showActions) {
        PlaylistTrackActionsSheet(track, isFavorite, offline, download,
            onNext = onSwipeQueue, onEnd = onQueueEnd, onFavorite = onSwipeFavorite,
            onAdd = onAddToPlaylist, onDownload = onDownload, onRemove = onRemove.takeIf { canRemove },
            onDismiss = { showActions = false })
    }
}

// ── 3 Barritas animadas tipo ecualizador ───────────────────────────────────────

@Composable
internal fun MareaEqualizerBars(
    isPlaying         : Boolean,
    animationsEnabled : Boolean,
    color             : Color = Color.White
) {
    if (!animationsEnabled || !isPlaying) {
        // Static peaceful bars when paused
        Row(
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment     = Alignment.Bottom,
            modifier              = Modifier.height(18.dp)
        ) {
            Box(Modifier.width(4.dp).height(10.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Box(Modifier.width(4.dp).height(16.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Box(Modifier.width(4.dp).height(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
        }
        return
    }

    val transition = rememberInfiniteTransition(label = "eqBars")

    val h1 by transition.animateFloat(
        initialValue  = 6f,
        targetValue   = 18f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "h1"
    )
    val h2 by transition.animateFloat(
        initialValue  = 16f,
        targetValue   = 6f,
        animationSpec = infiniteRepeatable(tween(560, easing = LinearEasing), RepeatMode.Reverse),
        label = "h2"
    )
    val h3 by transition.animateFloat(
        initialValue  = 8f,
        targetValue   = 17f,
        animationSpec = infiniteRepeatable(tween(480, easing = LinearEasing), RepeatMode.Reverse),
        label = "h3"
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment     = Alignment.Bottom,
        modifier              = Modifier.height(18.dp)
    ) {
        Box(Modifier.width(4.dp).height(h1.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Box(Modifier.width(4.dp).height(h2.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Box(Modifier.width(4.dp).height(h3.dp).clip(RoundedCornerShape(2.dp)).background(color))
    }
}

// ── Mini forma de onda de 52x30dp con 9 barras ────────────────────────────────

@Composable
private fun MareaMiniWaveform(trackId: String, secondary: Color) {
    val heights = remember(trackId) {
        val seed = trackId.hashCode().toLong()
        List(5) { index ->
            val variation = (seed + index * 214013L).mod(7L).toFloat()
            4f + variation + if (index in 1..3) 4f else 0f
        }
    }
    Row(
        modifier = Modifier.size(width = 22.dp, height = 15.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        heights.forEach { height ->
            Box(Modifier.weight(1f).height(height.dp)
                .background(secondary.copy(alpha = 0.55f), CircleShape))
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  6. Mini Reproductor Flotante Abajo (Píldora fija de superficie)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
internal fun MareaFloatingMiniPlayer(
    track        : AudioTrack,
    isPlaying    : Boolean,
    progress     : Float,
    onSurface    : Color,
    secondary    : Color,
    lilac        : Color,
    peach        : Color,
    darkTheme    : Boolean,
    favorite     : Boolean,
    favoriteEnabled : Boolean,
    onToggleFavorite : () -> Unit,
    playlistButton : @Composable () -> Unit,
    onPlayPause  : () -> Unit,
    onClick      : () -> Unit,
    onSwipeLeft  : () -> Unit = {},
    onSwipeRight : () -> Unit = {}
) {
    val containerBg = if (darkTheme) Color(0xFF203C53) else Color(0xFFEAF0F6)
    val containerBorder = if (darkTheme) Color(0xFF436078) else Color(0xFFCCD9E5)
    val progressColor = if (darkTheme) Color(0xFFECA6E5) else Color(0xFF9B4B95)
    val shape = RoundedCornerShape(percent = 50)

    val currentOnSwipeLeft by rememberUpdatedState(onSwipeLeft)
    val currentOnSwipeRight by rememberUpdatedState(onSwipeRight)
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    val density = LocalDensity.current
    val thresholdPx = with(density) { 50.dp.toPx() }
    val maxDragPx = with(density) { 100.dp.toPx() }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        // Indicador estático detrás de la píldora que se revela al deslizar
        val dragVal = dragOffsetX.value
        if (abs(dragVal) > 12f) {
            val isNext = dragVal > 0f
            val hintAlpha = ((abs(dragVal) - 12f) / (thresholdPx - 12f)).coerceIn(0f, 1f)
            val reached = abs(dragVal) >= thresholdPx

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .padding(horizontal = 18.dp),
                contentAlignment = if (isNext) Alignment.CenterStart else Alignment.CenterEnd
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .alpha(hintAlpha)
                        .graphicsLayer {
                            val scale = if (reached) 1.1f else 1f
                            scaleX = scale
                            scaleY = scale
                        }
                ) {
                    if (isNext) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = null,
                            tint = lilac,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Siguiente",
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = BricolageGrotesque,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = lilac
                        )
                    } else {
                        Text(
                            text = "Anterior",
                            style = androidx.compose.ui.text.TextStyle(
                                fontFamily = BricolageGrotesque,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = peach
                        )
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = null,
                            tint = peach,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Píldora deslizante principal
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    translationX = dragOffsetX.value
                    val dragRatio = (abs(dragOffsetX.value) / maxDragPx).coerceIn(0f, 1f)
                    alpha = 1f - dragRatio * 0.15f
                }
                .shadow(
                    elevation = 16.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.40f),
                    spotColor = Color.Black.copy(alpha = 0.50f)
                )
                .border(1.dp, containerBorder, shape)
                .clip(shape)
                .background(containerBg)
                .pointerInput(Unit) {
                    var totalX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalX = 0f },
                        onHorizontalDrag = { change, amount ->
                            change.consume()
                            totalX += amount
                            scope.launch {
                                dragOffsetX.snapTo(totalX.coerceIn(-maxDragPx, maxDragPx))
                            }
                        },
                        onDragEnd = {
                            val currentTotal = totalX
                            if (currentTotal < -thresholdPx) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnSwipeLeft()
                            } else if (currentTotal > thresholdPx) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnSwipeRight()
                            }
                            scope.launch {
                                dragOffsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetX.animateTo(0f, spring(Spring.DampingRatioMediumBouncy))
                            }
                        }
                    )
                }
                .clickable(onClickLabel = "Abrir reproductor", onClick = onClick)
        ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment     = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            MareaScaleButton(
                onClick = onPlayPause,
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                contentDescription = if (isPlaying) "Pausar" else "Reproducir"
            ) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(
                    listOf(Color(0xFF3F5966), Color(0xFF583B34))
                )))
                if (track.thumbnailUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.thumbnailUrl, contentDescription = null,
                        modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop
                    )
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))
                }
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    val inset = Offset(stroke / 2, stroke / 2)
                    val diameter = Size(size.width - stroke, size.height - stroke)
                    drawArc(containerBorder, -90f, 360f, false, inset, diameter, style = Stroke(stroke))
                    drawArc(progressColor, -90f, progress.coerceIn(0f, 1f) * 360f,
                        false, inset, diameter, style = Stroke(stroke))
                }
                Icon(
                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    null, tint = Color.White, modifier = Modifier.size(24.dp)
                )
            }

            Column(modifier = Modifier.weight(1f).padding(start = 6.dp)) {
                Text(
                    text     = track.name,
                    style    = androidx.compose.ui.text.TextStyle(
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.SemiBold,
                        fontSize   = 16.sp
                    ),
                    color    = onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text     = track.artist.ifBlank { track.sourceChannel }.ifBlank { "Taskly" },
                    style    = androidx.compose.ui.text.TextStyle(
                        fontFamily = BricolageGrotesque,
                        fontWeight = FontWeight.Normal,
                        fontSize   = 13.sp
                    ),
                    color    = secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            playlistButton()
            IconButton(onClick = onToggleFavorite, enabled = favoriteEnabled) {
                Icon(
                    if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    if (favorite) "Quitar de favoritas" else "Guardar en favoritas",
                    tint = if (!favoriteEnabled) onSurface.copy(alpha = 0.48f) else if (favorite) progressColor else onSurface
                )
            }
        }
    }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
//  State & Helper composables
// ─────────────────────────────────────────────────────────────────────────────

@Composable
internal fun MareaScaleButton(
    onClick            : () -> Unit,
    modifier           : Modifier = Modifier,
    shape              : androidx.compose.ui.graphics.Shape = RoundedCornerShape(20.dp),
    color              : Color = Color.Transparent,
    contentDescription : String? = null,
    content            : @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue   = if (isPressed) 0.94f else 1f,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label         = "btnScale"
    )

    val semModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else Modifier

    Box(
        modifier = modifier
            .scale(scale)
            .clip(shape)
            .background(color)
            .clickable(
                interactionSource = interactionSource,
                indication        = null,
                onClick           = onClick
            )
            .then(semModifier),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
internal fun MareaIconButton(
    onClick            : () -> Unit,
    contentDescription : String,
    surface            : Color,
    size               : androidx.compose.ui.unit.Dp = 48.dp,
    content            : @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue   = if (isPressed) 0.94f else 1f,
        animationSpec = tween(150),
        label         = "iconBtnScale"
    )

    Box(
        modifier = Modifier
            .size(size)
            .scale(scale)
            .clip(RoundedCornerShape(18.dp))
            .background(surface)
            .clickable(
                interactionSource = interactionSource,
                indication        = null,
                onClick           = onClick
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

internal fun MareaTrackColor(id: String, index: Int): Color {
    val dummyTrack = com.ronaldcolocho.taskly.audio.AudioTrack(id = id, url = "", name = id, msgId = "")
    val palette = getTrackPalette(dummyTrack)
    return when (index % 3) {
        0 -> palette.primary
        1 -> palette.secondary
        else -> palette.tertiary
    }
}

private fun lerp(start: Float, stop: Float, fraction: Float): Float =
    start + fraction * (stop - start)
