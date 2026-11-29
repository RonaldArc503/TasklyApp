package com.ronaldcolocho.taskly.ui.screen.music

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.data.music.LyricsRepository
import com.ronaldcolocho.taskly.data.music.LyricsTranslator
import com.ronaldcolocho.taskly.domain.model.LyricsLookup
import com.ronaldcolocho.taskly.domain.model.LyricsQuery
import com.ronaldcolocho.taskly.domain.model.SongLyrics
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class MusicLyricsState(
    val trackId: String? = null, val result: LyricsLookup? = null,
    val translation: MusicLyricsTranslation? = null,
    val translationSource: String? = null
) {
    val readableLyrics: SongLyrics?
        get() = (result as? LyricsLookup.Found)?.lyrics?.takeIf { !it.instrumental && it.displayText.isNotBlank() }
}

sealed interface MusicLyricsTranslation {
    data object Available : MusicLyricsTranslation
    data object Loading : MusicLyricsTranslation
    data object Failed : MusicLyricsTranslation
    data class Shown(val lines: List<String>) : MusicLyricsTranslation
}

@HiltViewModel
class MusicLyricsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val controller: AudioPlayerController,
    private val repository: LyricsRepository,
    private val translator: LyricsTranslator
) : ViewModel() {
    val showing = savedState.getStateFlow("music_show_lyrics", false)
    private val _state = MutableStateFlow(MusicLyricsState())
    val state = _state.asStateFlow()
    private val screenActive = MutableStateFlow(false)
    private var translationJob: Job? = null

    init {
        val selection = controller.state.map { player ->
            player.currentTrack to (player.currentTrack?.durationSeconds?.takeIf { it > 0 }
                ?: (player.durationMs / 1000).toInt())
        }.distinctUntilChanged { (previous, previousDuration), (current, duration) ->
            previous?.id == current?.id && previous?.name == current?.name &&
                previous?.artist == current?.artist && previousDuration == duration
        }.map { (track, duration) ->
            track?.let { it.id to LyricsQuery.from(it.name, it.artist, duration) }
        }
        viewModelScope.launch {
            combine(screenActive, selection, ::Pair)
                .collectLatest { (visible, selection) ->
                    translationJob?.cancel()
                    if (selection == null) {
                        if (_state.value.trackId != null) setShowing(false)
                        _state.value = MusicLyricsState()
                        return@collectLatest
                    }
                    if (!visible) {
                        _state.update { it.copy(translation = null, translationSource = null) }
                        return@collectLatest
                    }
                    val (id, query) = selection
                    _state.value = MusicLyricsState(id)
                    if (query.artist.isBlank() && query.durationSeconds <= 0) return@collectLatest
                    repeat(3) { attempt ->
                        val result = repository.lookup(query)
                        val resolved = MusicLyricsState(id, result)
                        if (resolved.readableLyrics == null && showing.value) setShowing(false)
                        _state.value = resolved
                        resolved.readableLyrics?.let { lyrics ->
                            translationSource(lyrics.displayText)?.let { source ->
                                _state.update { it.copy(translation = MusicLyricsTranslation.Available, translationSource = source) }
                            }
                        }
                        val failure = result as? LyricsLookup.Failed ?: return@collectLatest
                        val deadline = failure.retryAtMs ?: return@collectLatest
                        if (!failure.autoRetry || attempt == 2) return@collectLatest
                        delay((deadline - System.currentTimeMillis()).coerceAtLeast(0))
                    }
                }
        }
    }

    fun setShowing(showLyrics: Boolean) {
        val current = _state.value
        if (showLyrics && (current.trackId != controller.state.value.currentTrack?.id || current.readableLyrics == null)) return
        savedState["music_show_lyrics"] = showLyrics
        if (!showLyrics) {
            translationJob?.cancel()
            _state.update { it.copy(translation = it.translationSource?.let { MusicLyricsTranslation.Available }) }
        }
    }
    fun setScreenActive(active: Boolean) { screenActive.value = active }

    fun toggleTranslation() {
        val current = _state.value
        if (!showing.value || !screenActive.value || current.trackId != controller.state.value.currentTrack?.id) return
        val lyrics = current.readableLyrics ?: return
        val source = current.translationSource ?: return
        when (current.translation) {
            null -> return
            MusicLyricsTranslation.Loading, is MusicLyricsTranslation.Shown -> {
                translationJob?.cancel()
                _state.value = current.copy(translation = MusicLyricsTranslation.Available)
            }
            MusicLyricsTranslation.Available, MusicLyricsTranslation.Failed -> {
                val loading = current.copy(translation = MusicLyricsTranslation.Loading)
                _state.value = loading
                translationJob = viewModelScope.launch {
                    val lines = try {
                        withTimeoutOrNull(120_000) { translator.translate(source, lyrics.translationLines()) }
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    }
                    if (_state.value === loading && controller.state.value.currentTrack?.id == loading.trackId) {
                        _state.value = loading.copy(translation = lines?.let { MusicLyricsTranslation.Shown(it) }
                            ?: MusicLyricsTranslation.Failed)
                    }
                }
            }
        }
    }

    private suspend fun translationSource(text: String): String? = try {
        withTimeoutOrNull(5_000) { translator.sourceLanguage(text) }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }
}
