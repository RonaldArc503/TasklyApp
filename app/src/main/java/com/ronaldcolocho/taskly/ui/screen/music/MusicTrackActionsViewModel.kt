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
    fun inspect(track: MusicTrack) { downloads.resolveLocalFile(track.id, MediaKind.AUDIO) }
    private val account = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser?.uid) }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    internal fun observePicker(trackId: String): Flow<MusicPlaylistPicker> = account.flatMapLatest { uid ->
        if (uid == null) flowOf(MusicPlaylistPicker(loading = false))
        else music.observePlaylists(uid)
            .map { lists -> lists.filter { it.editable && it.userId == uid } }
            .distinctUntilChangedBy { lists -> lists.associate { it.id to it.name } }
            .flatMapLatest { lists ->
                if (lists.isEmpty()) flowOf(MusicPlaylistPicker(loading = false))
                else combine(lists.map { playlist ->
                    music.observePlaylistContainsTrack(uid, playlist.id, trackId)
                        .map { if (it) PlaylistTrackMembership.ADDED else PlaylistTrackMembership.AVAILABLE }
                        .onStart { emit(PlaylistTrackMembership.CHECKING) }
                        .catch { emit(PlaylistTrackMembership.UNAVAILABLE) }
                        .map { MusicPlaylistChoice(playlist, it) }
                }) { choices -> MusicPlaylistPicker(choices.toList(), loading = false) }
            }
            .onStart { emit(MusicPlaylistPicker()) }
            .catch { emit(MusicPlaylistPicker(loading = false, error = "No se pudieron cargar tus listas.")) }
    }

    internal fun add(track: MusicTrack, choice: MusicPlaylistChoice, onResult: (Boolean) -> Unit) {
        val uid = auth.currentUser?.uid ?: return
        val playlist = choice.playlist
        if (choice.membership != PlaylistTrackMembership.AVAILABLE || _busy.value ||
            !playlist.editable || playlist.userId != uid) return
        _busy.value = true
        viewModelScope.launch {
            try {
                val result = music.addTrackToPlaylist(uid, playlist.id, track)
                if (auth.currentUser?.uid == uid) onResult(result.isSuccess)
            } finally { _busy.value = false }
        }
    }
    fun download(track: MusicTrack) = downloadAll(listOf(track))
    fun downloadAll(tracks: List<MusicTrack>) {
        downloads.downloadTracks(tracks)
    }
}
