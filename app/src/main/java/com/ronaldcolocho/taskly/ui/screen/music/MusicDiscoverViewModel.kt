package com.ronaldcolocho.taskly.ui.screen.music

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.taskly.data.music.MusicCatalogCursor
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.domain.model.CachedAudioReference
import com.ronaldcolocho.taskly.domain.model.MediaDownloadState
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.repository.IMediaCacheRepository
import com.ronaldcolocho.taskly.domain.repository.IMusicRepository
import com.ronaldcolocho.taskly.media.MediaDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Page
import java.io.IOException
import javax.inject.Inject

internal data class MusicDiscoverState(
    val query: String = "",
    val searchedQuery: String = "",
    val tracks: List<MusicTrack> = emptyList(),
    val videos: List<MusicTrack> = emptyList(),
    val catalogEntries: List<MusicMoodCollection> = emptyList(),
    val loading: Boolean = false,
    val hasMore: Boolean = false,
    val error: String? = null,
    val feedback: String? = null,
    val savingIds: Set<String> = emptySet(),
    val downloadedIds: Set<String> = emptySet(),
    val recentSearches: List<String> = emptyList(),
    val selectedCategory: MusicSearchCategory = MusicSearchCategory.ALL
)

private data class DiscoverPage(
    val tracks: List<MusicTrack> = emptyList(),
    val videos: List<MusicTrack> = emptyList(),
    val entries: List<MusicMoodCollection> = emptyList(),
    val nextTracks: Page? = null,
    val nextCatalog: MusicCatalogCursor? = null
) {
    val hasMore: Boolean get() = nextTracks != null || nextCatalog != null
}

@HiltViewModel
class MusicDiscoverViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val online: OnlineMusicRepository,
    private val music: IMusicRepository,
    private val auth: FirebaseAuth,
    private val downloads: MediaDownloadManager,
    private val cache: IMediaCacheRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val prefs by lazy { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    private val _state = MutableStateFlow(
        MusicDiscoverState(
            query = savedState["music_discover_query"] ?: "",
            recentSearches = loadRecentSearches()
        )
    )
    internal val state = _state.asStateFlow()
    val downloadStates = downloads.states
    private val uid = auth.currentUser?.uid
    val favorites = uid?.let { music.observeFavorites(it).map { tracks -> tracks.map { track -> track.id }.toSet() }
        .catch { _state.update { it.copy(feedback = "No se pudieron cargar las favoritas.") }; emit(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet()) } ?: MutableStateFlow(emptySet())
    val discoverPlaylists = uid?.let { user ->
        music.observePlaylists(user)
            .catch { emit(emptyList()) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    } ?: MutableStateFlow<List<MusicPlaylist>>(emptyList())
    private var searchJob: Job? = null
    private var generation = 0
    private var resultQuery = ""
    private var activeSearchCategory: MusicSearchCategory? = null
    private val pages = mutableMapOf<MusicSearchCategory, DiscoverPage>()

    init {
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) { cache.downloadedAudioReferences() }
            _state.update { it.copy(downloadedIds = it.downloadedIds + local.map { track -> track.mediaId }) }
        }
        viewModelScope.launch {
            downloadStates.collect { states ->
                val completed = states.filterValues { it is MediaDownloadState.Downloaded }.keys
                if (completed.isNotEmpty()) _state.update { it.copy(downloadedIds = it.downloadedIds + completed) }
            }
        }
    }

    private fun loadRecentSearches(): List<String> {
        val raw = prefs.getString(KEY_RECENT_SEARCHES, null)
        return if (raw == null) {
            listOf("cumbia", "baladas románticas", "música para estudiar")
        } else {
            raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }
        }
    }

    private fun persistRecentSearches(list: List<String>) {
        prefs.edit().putString(KEY_RECENT_SEARCHES, list.joinToString("\n")).apply()
    }

    fun addRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return
        val current = _state.value.recentSearches
        val updated = (listOf(trimmed) + current.filterNot { it.equals(trimmed, ignoreCase = true) }).take(10)
        persistRecentSearches(updated)
        _state.update { it.copy(recentSearches = updated) }
    }

    fun removeRecentSearch(query: String) {
        val updated = _state.value.recentSearches.filterNot { it.equals(query.trim(), ignoreCase = true) }
        persistRecentSearches(updated)
        _state.update { it.copy(recentSearches = updated) }
    }

    fun clearRecentSearches() {
        persistRecentSearches(emptyList())
        _state.update { it.copy(recentSearches = emptyList()) }
    }

    fun selectCategory(category: MusicSearchCategory, catalogSearch: Boolean = false) {
        if (_state.value.selectedCategory == category) return
        _state.update { it.copy(selectedCategory = category) }
        val query = _state.value.query.trim()
        if (catalogSearch && query.isNotEmpty()) {
            requestSearch(query, catalogSearch = true, reusePage = true)
        }
    }

    fun queryChanged(query: String) {
        savedState["music_discover_query"] = query
        generation++
        searchJob?.cancel()
        _state.update { it.copy(query = query, loading = false, error = null) }
    }

    fun clearSearch() {
        savedState["music_discover_query"] = ""
        generation++
        searchJob?.cancel()
        resultQuery = ""
        pages.clear()
        activeSearchCategory = null
        _state.update {
            it.copy(
                query = "",
                searchedQuery = "",
                tracks = emptyList(),
                videos = emptyList(),
                catalogEntries = emptyList(),
                loading = false,
                hasMore = false,
                error = null,
                selectedCategory = MusicSearchCategory.ALL
            )
        }
    }

    fun searchDirect(query: String) {
        queryChanged(query)
        search()
    }

    fun searchLive(
        query: String,
        immediately: Boolean = false,
        catalogSearch: Boolean = false,
        onTracks: ((List<MusicTrack>) -> Unit)? = null
    ) {
        if (query.isBlank()) {
            clearSearch()
            return
        }
        val previous = state.value
        savedState["music_discover_query"] = query
        _state.update { it.copy(query = query) }
        val trimmed = query.trim()
        val category = if (catalogSearch) previous.selectedCategory else MusicSearchCategory.SONGS
        if (!immediately && activeSearchCategory == category && trimmed == previous.query.trim() &&
            (previous.loading || previous.searchedQuery == trimmed && previous.error == null)) return

        requestSearch(trimmed, live = true, debounceMs = if (immediately) 0L else 320L,
            catalogSearch = catalogSearch, onTracks = onTracks)
    }

    fun search(more: Boolean = false, catalogSearch: Boolean = false) {
        val query = state.value.query.trim()
        if (query.isBlank()) return
        if (more && (state.value.loading || query != state.value.searchedQuery)) return
        if (!more) addRecentSearch(query)
        requestSearch(query, append = more, catalogSearch = catalogSearch)
    }

    private fun requestSearch(
        query: String,
        append: Boolean = false,
        live: Boolean = false,
        debounceMs: Long = 0L,
        catalogSearch: Boolean = false,
        reusePage: Boolean = false,
        onTracks: ((List<MusicTrack>) -> Unit)? = null
    ) {
        val category = if (catalogSearch) _state.value.selectedCategory else MusicSearchCategory.SONGS
        if (resultQuery != query) {
            resultQuery = query
            pages.clear()
        }
        val cached = pages[category]
        if (append && cached?.hasMore != true) return
        searchJob?.cancel()
        activeSearchCategory = category
        val request = ++generation
        if (reusePage && cached != null) {
            showPage(query, cached)
            return
        }
        _state.update {
            it.copy(
                loading = true, error = null, searchedQuery = if (live) it.searchedQuery else query,
                tracks = if (append) it.tracks else emptyList(),
                videos = if (append) it.videos else emptyList(),
                catalogEntries = if (append) it.catalogEntries else emptyList(),
                hasMore = append
            )
        }
        searchJob = viewModelScope.launch {
            try {
                if (debounceMs > 0) delay(debounceMs)
                val previous = cached.takeIf { append }
                val result = withContext(Dispatchers.IO) {
                    if (category == MusicSearchCategory.SONGS) {
                        val page = online.search(query, previous?.nextTracks)
                        DiscoverPage(tracks = page.tracks, nextTracks = page.nextPage)
                    } else {
                        val page = online.searchCatalog(query, category, previous?.nextCatalog)
                        DiscoverPage(tracks = page.tracks, videos = page.videos, entries = page.entries, nextCatalog = page.next)
                    }
                }
                if (request != generation) return@launch
                val page = if (previous == null) result else result.copy(
                    tracks = (previous.tracks + result.tracks).distinctBy(MusicTrack::id),
                    videos = (previous.videos + result.videos).distinctBy(MusicTrack::id),
                    entries = (previous.entries + result.entries).distinctBy(MusicMoodCollection::browseId)
                )
                pages[category] = page
                showPage(query, page)
                if (live) addRecentSearch(query)
                onTracks?.invoke(result.tracks)
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (request == generation) _state.update { it.copy(loading = false,
                    error = if (error is IOException) "No se pudo conectar. Revisa tu Internet y vuelve a buscar."
                    else "YouTube Music no pudo completar la búsqueda. Vuelve a intentarlo más tarde.") }
            }
        }
    }

    private fun showPage(query: String, page: DiscoverPage) {
        _state.update {
            it.copy(searchedQuery = query, tracks = page.tracks, videos = page.videos, catalogEntries = page.entries,
                loading = false, error = null, hasMore = page.hasMore)
        }
    }

    fun favorite(track: MusicTrack, favorite: Boolean) = save(track) { user ->
        music.setFavorite(user, track, favorite).getOrThrow()
        if (favorite) "Guardada en favoritas" else "Quitada de favoritas"
    }

    private fun save(track: MusicTrack, action: suspend (String) -> String) {
        val user = auth.currentUser?.uid ?: run { feedback("Inicia sesión para guardar canciones."); return }
        if (track.id in state.value.savingIds) return
        _state.update { it.copy(savingIds = it.savingIds + track.id) }
        viewModelScope.launch {
            try { feedback(action(user)) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { feedback("No se pudo guardar la canción. Vuelve a intentarlo.") }
            finally { _state.update { it.copy(savingIds = it.savingIds - track.id) } }
        }
    }

    fun download(track: MusicTrack) {
        if (auth.currentUser == null) { feedback("Inicia sesión para descargar canciones."); return }
        if (track.id in state.value.downloadedIds || downloadStates.value[track.id] is MediaDownloadState.Downloading ||
            downloadStates.value[track.id] is MediaDownloadState.Queued) return
        downloads.downloadAudio(CachedAudioReference(track.id, track.url, track.name, track.sourceMessageId,
            track.durationSeconds, System.currentTimeMillis(), track.artist, track.thumbnailUrl, track.sourceChannel))
        feedback("Descarga agregada. Podrás encontrarla en Mi biblioteca.")
    }

    fun feedback(message: String) { _state.update { it.copy(feedback = message) } }
    fun clearFeedback() { _state.update { it.copy(feedback = null) } }

    private companion object {
        const val PREFS_NAME = "taskly_music_discover"
        const val KEY_RECENT_SEARCHES = "recent_searches"
    }
}
