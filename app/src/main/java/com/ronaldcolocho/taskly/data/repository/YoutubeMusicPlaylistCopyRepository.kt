package com.ronaldcolocho.taskly.data.repository

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.data.music.musicPlaylistBrowseId
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.YOUTUBE_PLAYLIST_COPY_PREFIX
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class YoutubeMusicPlaylistCopyRepository @Inject constructor(private val firestore: FirebaseFirestore) {
    private fun copyDocument(userId: String, browseId: String) = firestore.collection("users").document(userId)
        .collection("playlists").document(YOUTUBE_PLAYLIST_COPY_PREFIX + trackDocumentId(browseId))

    internal fun observeCopy(userId: String, browseId: String) = callbackFlow<String?> {
        val listener = copyDocument(userId, browseId).addSnapshotListener(MetadataChanges.INCLUDE) { document, error ->
            if (error != null) close(error)
            else trySend(document?.takeIf { it.isCompletePlaylistCopy() && !it.metadata.hasPendingWrites() }?.id)
        }
        awaitClose { listener.remove() }
    }

    internal suspend fun save(userId: String, original: MusicMoodCollection, tracks: List<MusicTrack>): String {
        require(userId.isNotBlank() && musicPlaylistBrowseId.matches(original.browseId) && tracks.isNotEmpty())
        val target = copyDocument(userId, original.browseId)
        if (target.get(Source.SERVER).await().isCompletePlaylistCopy()) return target.id
        val now = System.currentTimeMillis()
        val songs = tracks.distinctBy(MusicTrack::id).mapIndexed { index, track ->
            trackDocumentId(track.id) to track.toMap(now, index.toLong())
        }.toMap()
        val metadata = mapOf("userId" to userId, "name" to original.title, "coverUrl" to original.thumbnailUrl,
            "songCount" to songs.size, "createdAt" to now, "updatedAt" to now)
        copyPlaylistSnapshot(firestore, target, metadata, songs)
        return target.id
    }
}
