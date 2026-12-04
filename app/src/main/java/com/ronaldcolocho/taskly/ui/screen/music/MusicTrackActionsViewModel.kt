package com.ronaldcolocho.taskly.ui.screen.music

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.taskly.domain.model.*
import com.ronaldcolocho.taskly.domain.repository.IMusicRepository
import com.ronaldcolocho.taskly.media.MediaDownloadManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

internal enum class PlaylistTrackMembership { CHECKING, AVAILABLE, ADDED, UNAVAILABLE }

internal data class MusicPlaylistChoice(
    val playlist: MusicPlaylist,
    val membership: PlaylistTrackMembership
)

internal data class MusicPlaylistPicker(
    val choices: List<MusicPlaylistChoice> = emptyList(),
    val loading: Boolean = true,
    val canCreate: Boolean = false,
    val error: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class MusicTrackActionsViewModel @Inject constructor(
    private val auth: FirebaseAuth, private val music: IMusicRepository,
    private val downloads: MediaDownloadManager
) : ViewModel() {
    private val _busy = MutableStateFlow(false)
    val busy = _busy.asStateFlow()
    val downloadStates = downloads.states
    fun downloadState(id: String) = downloads.currentState(id)
    private val account = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    internal fun observePicker(trackId: String): Flow<MusicPlaylistPicker> = account.flatMapLatest { uid ->
        if (uid == null) flowOf(MusicPlaylistPicker(loading = false, error = "Inicia sesión para guardar canciones."))
        else channelFlow {
            val playlists = music.observePlaylists(uid)
                .map { lists -> lists.filter { it.editable && it.userId == uid } }
                .shareIn(this, SharingStarted.Lazily, replay = 1)
            val memberships = playlists.map { lists -> lists.mapTo(linkedSetOf()) { it.id } }
                .distinctUntilChanged().flatMapLatest { ids ->
                    if (ids.isEmpty()) flowOf(emptyMap())
                    else combine(ids.map { id -> music.observePlaylistContainsTrack(uid, id, trackId)
                        .map { if (it) PlaylistTrackMembership.ADDED else PlaylistTrackMembership.AVAILABLE }
                        .onStart { emit(PlaylistTrackMembership.CHECKING) }
                        .catch { emit(PlaylistTrackMembership.UNAVAILABLE) }
                        .map { id to it }
                    }) { it.toMap() }
                }
            combine(playlists, memberships) { lists, statuses ->
                val choices = lists.map { MusicPlaylistChoice(it, statuses[it.id] ?: PlaylistTrackMembership.CHECKING) }
                MusicPlaylistPicker(choices, loading = false, canCreate = true)
            }.collect { send(it) }
        }.onStart { emit(MusicPlaylistPicker(canCreate = true)) }
            .catch { emit(MusicPlaylistPicker(loading = false, canCreate = true, error = "No se pudieron cargar tus listas.")) }
    }

    internal fun add(track: MusicTrack, choices: List<MusicPlaylistChoice>, onResult: (Set<String>) -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        val targets = choices.filter {
            it.membership == PlaylistTrackMembership.AVAILABLE && it.playlist.editable && it.playlist.userId == uid
        }.distinctBy { it.playlist.id }
        if (_busy.value || targets.isEmpty()) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val saved = mutableSetOf<String>()
                for (choice in targets) {
                    if (auth.currentUser?.uid != uid) return@launch
                    val id = choice.playlist.id
                    if (music.addTrackToPlaylist(uid, id, track).isSuccess) saved += id
                }
                if (auth.currentUser?.uid == uid) onResult(saved)
            } finally { _busy.value = false }
        }
    }

    internal fun create(name: String, color: MusicPlaylistCoverColor, track: MusicTrack?, onResult: (String?) -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        if (_busy.value || name.isBlank() || name.trim().length > MUSIC_PLAYLIST_NAME_LIMIT) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val id = music.createPlaylist(uid, name, color, track).getOrNull()
                if (auth.currentUser?.uid == uid) onResult(id)
            } finally { _busy.value = false }
        }
    }
    fun download(track: MusicTrack) = downloadAll(listOf(track))
    fun downloadAll(tracks: List<MusicTrack>) {
        downloads.downloadTracks(tracks)
    }
}
