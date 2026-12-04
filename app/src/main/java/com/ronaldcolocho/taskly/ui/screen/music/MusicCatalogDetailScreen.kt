package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist

@Composable
internal fun MusicCatalogDetailScreen(
    controller: AudioPlayerController, onBack: () -> Unit, onOpenPlayer: (String) -> Unit,
    onOpenCopy: (String) -> Unit, viewModel: MusicCatalogDetailViewModel = hiltViewModel()
) {
    val result by viewModel.tracks.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val copyId by viewModel.copyId.collectAsStateWithLifecycle()
    val saveError by viewModel.saveError.collectAsStateWithLifecycle()
    val openCopy by viewModel.openCopy.collectAsStateWithLifecycle()
    val original = viewModel.original
    val tracks = result?.getOrNull().orEmpty()
    val playlist = remember(original) {
        MusicPlaylist(id = original.browseId, userId = "", name = original.title,
            createdAt = 0, updatedAt = 0, coverUrl = original.thumbnailUrl)
    }
    LaunchedEffect(openCopy) {
        val id = openCopy ?: return@LaunchedEffect
        viewModel.consumeOpenCopy()
        onOpenCopy(id)
    }
    MareaPlaylistContent(controller, onBack, onOpenPlayer,
        playlistId = original.browseId, playlist = playlist, tracks = tracks,
        error = if (result?.isFailure == true) "No se pudieron cargar las canciones de YouTube Music." else saveError,
        onClearError = viewModel::clearSaveError, onRetry = if (result?.isFailure == true) viewModel::retry else null,
        catalogOriginal = true, album = !viewModel.isPlaylist, catalogByline = original.byline,
        loading = result == null,
        copyAction = if (viewModel.isPlaylist) MareaPlaylistAction(
            label = when {
                saving -> "Guardando copia…"
                copyId != null -> "Abrir mi copia"
                else -> "Guardar copia en Mis listas"
            },
            enabled = !saving && (copyId != null || tracks.isNotEmpty()), onClick = viewModel::saveOrOpenCopy
        ) else null)
}
