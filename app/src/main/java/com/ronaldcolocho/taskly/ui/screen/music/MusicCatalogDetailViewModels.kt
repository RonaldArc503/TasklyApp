package com.ronaldcolocho.taskly.ui.screen.music

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.data.music.musicPlaylistBrowseId
import com.ronaldcolocho.taskly.data.repository.YoutubeMusicPlaylistCopyRepository
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.domain.model.MusicMoodShelf
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class MusicMoodPageViewModel @Inject constructor(
    savedState: SavedStateHandle, private val music: OnlineMusicRepository
) : ViewModel() {
    internal val title = savedState.get<String>("title").orEmpty()
    private val params = savedState.get<String>("params")
    internal val artist = savedState.get<String>("artistId")?.let { id ->
        MusicMoodCollection(id, title, "", savedState.get<String>("cover").orEmpty())
    }
    private val _shelves = MutableStateFlow<Result<List<MusicMoodShelf>>?>(null)
    internal val shelves = _shelves.asStateFlow()

    init { load() }

    internal fun retry() { if (_shelves.value?.isFailure == true) load() }

    private fun load() {
        _shelves.value = null
        viewModelScope.launch {
            _shelves.value = catalogResult {
                withContext(Dispatchers.IO) {
                    if (artist != null) music.artist(artist)
                    else music.moodShelves(MusicMoodOption(title, checkNotNull(params)))
                }
            }
        }
    }
}

@HiltViewModel
class MusicCatalogDetailViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val music: OnlineMusicRepository,
    private val copies: YoutubeMusicPlaylistCopyRepository,
    getUserId: GetCurrentUserIdUseCase
) : ViewModel() {
    internal val original = MusicMoodCollection(browseId = checkNotNull(savedState["browseId"]),
        title = savedState.get<String>("title").orEmpty(), byline = savedState.get<String>("byline").orEmpty(),
        thumbnailUrl = savedState.get<String>("cover").orEmpty(), albumArtist = savedState.get<String>("artist").orEmpty())
    internal val isPlaylist = musicPlaylistBrowseId.matches(original.browseId)
    private val user = getUserId()
    private val _tracks = MutableStateFlow<Result<List<MusicTrack>>?>(null)
    internal val tracks = _tracks.asStateFlow()
    private val _saving = MutableStateFlow(false)
    internal val saving = _saving.asStateFlow()
    private val _saveError = MutableStateFlow<String?>(null)
    internal val saveError = _saveError.asStateFlow()
    private val _openCopy = MutableStateFlow<String?>(null)
    internal val openCopy = _openCopy.asStateFlow()
    internal val copyId = user?.takeIf { isPlaylist }?.let { uid ->
        copies.observeCopy(uid, original.browseId).catch { emit(null) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    } ?: MutableStateFlow<String?>(null)

    init { load() }

    internal fun retry() { if (_tracks.value?.isFailure == true) load() }

    private fun load() {
        _tracks.value = null
        viewModelScope.launch {
            _tracks.value = catalogResult {
                withContext(Dispatchers.IO) {
                    if (isPlaylist) music.fullPlaylistTracks(original.browseId, original.thumbnailUrl)
                    else music.moodCollectionTracks(original)
                }
            }
        }
    }

    internal fun saveOrOpenCopy() {
        if (!isPlaylist || _saving.value) return
        val uid = user ?: run { _saveError.value = "Inicia sesión para guardar la lista."; return }
        copyId.value?.let { _openCopy.value = it; return }
        val loaded = _tracks.value?.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        _saveError.value = null
        _saving.value = true
        viewModelScope.launch {
            try {
                _openCopy.value = withContext(Dispatchers.IO) { copies.save(uid, original, loaded) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _saveError.value = "No se pudo guardar la copia. Vuelve a intentarlo."
            } finally {
                _saving.value = false
            }
        }
    }

    internal fun clearSaveError() { _saveError.value = null }
    internal fun consumeOpenCopy() { _openCopy.value = null }
}

private suspend fun <T> catalogResult(load: suspend () -> T): Result<T> = try {
    Result.success(load())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}
