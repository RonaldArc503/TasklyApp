package com.ronaldcolocho.taskly.data.repository

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicPlaylistCoverColor
import com.ronaldcolocho.taskly.domain.model.MUSIC_PLAYLIST_COLLAGE_SIZE
import com.ronaldcolocho.taskly.domain.model.MUSIC_PLAYLIST_NAME_LIMIT
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.domain.model.YOUTUBE_PLAYLIST_COPY_PREFIX
import com.ronaldcolocho.taskly.domain.repository.IMusicRepository
import com.ronaldcolocho.taskly.domain.repository.IMediaCacheRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(ExperimentalCoroutinesApi::class)
@Singleton
class MusicRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val firestore: FirebaseFirestore,
    private val mediaCache: IMediaCacheRepository
) : IMusicRepository {
    private val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val collagePreferences by lazy {
        context.getSharedPreferences(PLAYLIST_COLLAGE_PREFERENCES, Context.MODE_PRIVATE)
    }
    private val history = MutableStateFlow(loadHistory())
    private val historyMutex = Mutex()
    private val legacyMigrationMutex = Mutex()
    private val migratedLegacyPlaylists = mutableSetOf<String>()

    override fun observeFavorites(userId: String): Flow<List<MusicTrack>> = callbackFlow {
        val listener = firestore.collection("users").document(userId).collection("musicFavorites")
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error)
                else trySend(snapshot?.documents.orEmpty().map { it.toMusicTrack() }
                    .sortedByDescending { it.addedAt })
            }
        awaitClose { listener.remove() }
    }

    override suspend fun setFavorite(userId: String, track: MusicTrack, favorite: Boolean): Result<Unit> = runCatching {
        require(userId.isNotBlank() && track.id.isNotBlank()) { "Canción no válida." }
        val document = firestore.collection("users").document(userId).collection("musicFavorites")
            .document(trackDocumentId(track.id))
        if (favorite) document.set(track.toMap(System.currentTimeMillis(), track.position)).await()
        else document.delete().await()
        Unit
    }

    override fun observeMostPlayed(): Flow<List<MusicTrack>> = history.map { tracks ->
        tracks.sortedWith(compareByDescending<MusicTrack> { it.playCount }.thenByDescending { it.lastPlayedAt })
            .take(MAX_HISTORY_TRACKS)
    }

    override suspend fun recordPlayback(track: MusicTrack) {
        if (track.id.isBlank() || track.url.isBlank()) return
        withContext(Dispatchers.IO) {
            historyMutex.withLock {
                val now = System.currentTimeMillis()
                val updated = history.value.toMutableList()
                val index = updated.indexOfFirst { it.id == track.id }
                if (index >= 0) {
                    val existing = updated[index]
                    // Resuming the same audio repeatedly is not a new listen.
                    if (now - existing.lastPlayedAt < PLAY_DEDUPLICATION_MS) return@withLock
                    updated[index] = track.copy(
                        playCount = existing.playCount + 1,
                        lastPlayedAt = now,
                        addedAt = existing.addedAt
                    )
                } else {
                    updated += track.copy(playCount = 1, lastPlayedAt = now, addedAt = now)
                }
                val bounded = updated.sortedByDescending { it.lastPlayedAt }.take(MAX_HISTORY_TRACKS)
                persistHistory(bounded)
                history.value = bounded
            }
        }
    }

    override fun observePlaylists(userId: String): Flow<List<MusicPlaylist>> = callbackFlow {
        val listener = playlists(userId).orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                } else {
                    trySend(snapshot?.documents.orEmpty().filterNot { document ->
                        document.id.startsWith(YOUTUBE_PLAYLIST_COPY_PREFIX) && document.getBoolean("copyInProgress") == true
                    }.map { it.toMusicPlaylist() })
                }
            }
        awaitClose { listener.remove() }
    }.flatMapLatest { lists ->
        if (lists.isEmpty()) flowOf(emptyList())
        else combine(lists.map { list ->
            if (list.editable) flowOf(list) else observeSharedMetadata(list).onStart { emit(list) }.catch { emit(list) }
        }) { it.toList() }
    }

    private fun observeSharedMetadata(list: MusicPlaylist): Flow<MusicPlaylist> = callbackFlow {
        val listener = playlists(list.sharedOwnerId).document(list.sharedPlaylistId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error)
            else trySend(snapshot?.takeIf { it.exists() }?.toMusicPlaylist()?.let { source ->
                list.copy(name = source.name, coverUrl = source.coverUrl, coverColor = source.coverColor, songCount = source.songCount,
                    updatedAt = maxOf(list.updatedAt, source.updatedAt), sharedSourceUpdatedAt = source.updatedAt)
            } ?: list)
        }
        awaitClose { listener.remove() }
    }

    override suspend fun loadPlaylistCollage(userId: String, playlist: MusicPlaylist): List<String> =
        withContext(Dispatchers.IO) {
            if (playlist.isFavorites || playlist.coverUrl.isNotBlank()) return@withContext emptyList()
            val owner = playlist.sharedOwnerId.ifBlank { userId }
            val sourceId = playlist.sharedPlaylistId.ifBlank { playlist.id }
            val updatedAt = if (playlist.sharedOwnerId.isBlank()) playlist.updatedAt
                else playlist.sharedSourceUpdatedAt ?: return@withContext emptyList()
            val key = "$userId/${playlist.id}"
            val source = "$owner/$sourceId/${playlist.createdAt}"
            val revision = "$updatedAt/${playlist.songCount}"
            val saved = collagePreferences.getString(key, null)?.let { raw ->
                runCatching { JSONObject(raw) }.getOrNull()
            }?.takeIf { it.optString("source") == source }
            val savedCovers = saved?.optJSONArray("covers")
            val slots = List(MUSIC_PLAYLIST_COLLAGE_SIZE) { savedCovers?.optString(it).orEmpty() }

            val covers = if (saved?.optString("revision") == revision && savedCovers?.length() == slots.size) {
                slots
            } else {
                val refreshed = refreshPlaylistCollage(owner, sourceId, slots)
                val entry = JSONObject().put("source", source).put("revision", revision)
                    .put("covers", JSONArray(refreshed))
                collagePreferences.edit().putString(key, entry.toString()).apply()
                refreshed
            }
            covers.map(String::trim).takeIf { urls ->
                urls.all(String::isNotEmpty) && urls.toSet().size == MUSIC_PLAYLIST_COLLAGE_SIZE
            }.orEmpty()
        }

    private suspend fun refreshPlaylistCollage(owner: String, playlistId: String, slots: List<String>): List<String> {
        val tracks = playlists(owner).document(playlistId).collection("tracks")
        val validSlots = coroutineScope {
            slots.map { url ->
                async {
                    if (url.isEmpty()) return@async ""
                    val matches = tracks.whereEqualTo("thumbnailUrl", url).limit(1).get(Source.SERVER).await()
                    if (matches.isEmpty) "" else url
                }
            }.awaitAll()
        }
        val selected = validSlots.filter(String::isNotEmpty).mapTo(mutableSetOf(), String::trim)
        val replacements = mutableListOf<String>()
        val thumbnails = tracks.orderBy("thumbnailUrl")
        var previousUrl = ""
        while (selected.size < slots.size) {
            // A value cursor skips other tracks that have the same artwork.
            val document = thumbnails.startAfter(previousUrl).limit(1).get(Source.SERVER).await()
                .documents.firstOrNull()
            val url = document?.get("thumbnailUrl") as? String ?: break
            previousUrl = url
            if (url.isNotBlank() && selected.add(url.trim())) replacements.add(url)
        }
        val additions = replacements.iterator()
        return validSlots.map { url -> url.ifEmpty { if (additions.hasNext()) additions.next() else "" } }
    }

    override fun observePlaylistTracks(userId: String, playlistId: String): Flow<List<MusicTrack>> = callbackFlow {
        val listener = playlists(userId).document(playlistId).addSnapshotListener { snapshot, error ->
            if (error != null) close(error) else trySend(snapshot?.toMusicPlaylist())
        }
        awaitClose { listener.remove() }
    }.map { list ->
        (list?.sharedOwnerId?.ifBlank { userId } ?: userId) to
            (list?.sharedPlaylistId?.ifBlank { playlistId } ?: playlistId)
    }.distinctUntilChanged().flatMapLatest { (owner, id) -> observeTrackDocuments(owner, id) }

    private fun observeTrackDocuments(userId: String, playlistId: String): Flow<List<MusicTrack>> = callbackFlow {
        val listener = playlists(userId).document(playlistId).collection("tracks")
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Unable to read users/$userId/playlists/$playlistId/tracks", error)
                    close(error)
                } else {
                    val tracks = snapshot?.documents.orEmpty()
                        .map { document -> document.toMusicTrack() }
                        .sortedWith(compareBy<MusicTrack> { it.position }.thenByDescending { it.addedAt })
                    Log.d(TAG, "Loaded ${tracks.size} tracks for playlist=$playlistId")
                    trySend(tracks)
                }
            }
        awaitClose { listener.remove() }
    }

    override fun observePlaylistContainsTrack(userId: String, playlistId: String, trackId: String): Flow<Boolean> =
        callbackFlow {
            val listener = playlists(userId).document(playlistId).collection("tracks")
                .whereEqualTo("mediaId", trackId).limit(1)
                .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                    if (error != null) close(error)
                    else if (snapshot != null && (!snapshot.isEmpty || !snapshot.metadata.isFromCache)) {
                        trySend(!snapshot.isEmpty)
                    }
                }
            awaitClose { listener.remove() }
        }.distinctUntilChanged()

    override suspend fun downloadedAudioTracks(): List<MusicTrack> = mediaCache.downloadedAudioReferences().map {
        MusicTrack(
            id = it.mediaId, url = it.url, name = it.name,
            sourceMessageId = it.sourceMessageId, durationSeconds = it.durationSeconds,
            addedAt = it.downloadedAt, artist = it.artist, thumbnailUrl = it.thumbnailUrl, sourceChannel = it.sourceChannel
        )
    }

    override suspend fun createPlaylist(
        userId: String, name: String, coverColor: MusicPlaylistCoverColor?, track: MusicTrack?
    ): Result<String> = runCatching {
        require(name.isNotBlank()) { "Escribe un nombre para la lista." }
        require(coverColor == null || name.trim().length <= MUSIC_PLAYLIST_NAME_LIMIT) {
            "El nombre debe tener hasta $MUSIC_PLAYLIST_NAME_LIMIT caracteres."
        }
        require(track == null || (track.id.isNotBlank() && track.url.isNotBlank())) { "Audio no válido." }
        val now = System.currentTimeMillis()
        val document = playlists(userId).document()
        val metadata = buildMap {
            putAll(mapOf(
                "userId" to userId,
                "name" to name.trim(),
                "createdAt" to now,
                "updatedAt" to now,
                "coverUrl" to "",
                "songCount" to if (track == null) 0 else 1
            ))
            coverColor?.let { put("coverColor", it.name) }
        }
        if (track == null) document.set(metadata).await()
        else firestore.batch()
            .set(document, metadata)
            .set(document.collection("tracks").document(trackDocumentId(track.id)), track.toMap(now, now))
            .commit().await()
        document.id
    }

    override suspend fun renamePlaylist(userId: String, playlistId: String, name: String): Result<Unit> = runCatching {
        require(name.isNotBlank()) { "Escribe un nombre para la lista." }
        playlists(userId).document(playlistId).update("name", name.trim(), "updatedAt", System.currentTimeMillis()).await()
    }

    override suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> = runCatching {
        val playlist = playlists(userId).document(playlistId)
        // Firestore no borra subcolecciones: se eliminan en lotes acotados antes del padre.
        var snapshot = playlist.collection("tracks").limit(MAX_BATCH_WRITES.toLong()).get().await()
        while (!snapshot.isEmpty) {
            val batch = firestore.batch()
            snapshot.documents.forEach { document -> batch.delete(document.reference) }
            batch.commit().await()
            snapshot = playlist.collection("tracks").limit(MAX_BATCH_WRITES.toLong()).get().await()
        }
        playlist.delete().await()
        collagePreferences.edit().remove("$userId/$playlistId").apply()
    }

    override suspend fun addTrackToPlaylist(userId: String, playlistId: String, track: MusicTrack): Result<Unit> {
        val trackDocumentId = trackDocumentId(track.id)
        val targetPath = "users/$userId/playlists/$playlistId/tracks/$trackDocumentId"
        Log.d(TAG, "Playlist track write started: $targetPath")
        return runCatching {
            require(userId.isNotBlank() && playlistId.isNotBlank()) { "Lista no valida." }
            require(track.id.isNotBlank() && track.url.isNotBlank()) { "Audio no valido." }
            val playlist = playlists(userId).document(playlistId)
            val tracks = playlist.collection("tracks")
            val trackDocument = tracks.document(trackDocumentId)
            // Older track documents can carry the same mediaId under a different key.
            val existingTrack = tracks.whereEqualTo("mediaId", track.id).limit(1)
                .get(Source.SERVER).await().documents.firstOrNull()?.reference
            val now = System.currentTimeMillis()

            // A transaction protects the canonical track document and the playlist count.
            firestore.runTransaction { transaction ->
                val list = transaction.get(playlist)
                check(list.exists()) { "La lista ya no está disponible." }
                check(list.getString("sharedOwnerId").isNullOrBlank()) { "Esta lista compartida es de solo lectura." }
                val alreadyAdded = transaction.get(trackDocument).exists() ||
                    (existingTrack != null && existingTrack != trackDocument &&
                        transaction.get(existingTrack).getString("mediaId") == track.id)
                if (alreadyAdded) return@runTransaction
                transaction.set(trackDocument, track.toMap(now, now))
                transaction.update(
                    playlist,
                    mapOf(
                        "updatedAt" to now,
                        "songCount" to FieldValue.increment(1)
                    )
                )
            }.await()
            Unit
        }.onSuccess {
            Log.d(TAG, "Playlist track write succeeded: $targetPath")
        }.onFailure { error ->
            Log.e(TAG, "Playlist track write failed: $targetPath", error)
        }
    }

    override suspend fun removeTrackFromPlaylist(userId: String, playlistId: String, trackId: String): Result<Unit> = runCatching {
        val playlist = playlists(userId).document(playlistId)
        val track = playlist.collection("tracks").document(trackDocumentId(trackId))
        firestore.runTransaction { transaction ->
            if (transaction.get(track).exists()) {
                transaction.delete(track)
                transaction.update(playlist, "songCount", FieldValue.increment(-1), "updatedAt", System.currentTimeMillis())
            }
        }.await()
    }

    override suspend fun reorderTracks(userId: String, playlistId: String, orderedTrackIds: List<String>): Result<Unit> = runCatching {
        orderedTrackIds.distinct().chunked(MAX_BATCH_WRITES).forEachIndexed { batchIndex, chunk ->
            val batch = firestore.batch()
            chunk.forEachIndexed { index, id ->
                batch.update(playlists(userId).document(playlistId).collection("tracks").document(trackDocumentId(id)), "position", (batchIndex * MAX_BATCH_WRITES + index).toLong(), "updatedAt", System.currentTimeMillis())
            }
            batch.commit().await()
        }
        playlists(userId).document(playlistId).update("updatedAt", System.currentTimeMillis()).await()
    }

    override suspend fun syncPlaylistSongCount(userId: String, playlistId: String, actualCount: Int) {
        val playlist = playlists(userId).document(playlistId)
        if (!playlist.get().await().getString("sharedOwnerId").isNullOrBlank()) return
        val migratedTracks = migrateLegacyTracks(userId, playlistId)
        val resolvedCount = if (migratedTracks > 0) {
            playlist.collection("tracks").get().await().size()
        } else {
            actualCount
        }
        val snapshot = playlist.get().await()
        val storedCount = (snapshot.getLong("songCount") ?: 0L).toInt()
        if (storedCount != resolvedCount) {
            playlist.update(mapOf("songCount" to resolvedCount, "updatedAt" to System.currentTimeMillis())).await()
            Log.w(TAG, "Reconciled songCount=$storedCount to actualCount=$resolvedCount for playlist=$playlistId")
        }
    }

    private fun playlists(userId: String) = firestore.collection("users").document(userId).collection("playlists")

    private fun com.google.firebase.firestore.DocumentSnapshot.toMusicTrack() = MusicTrack(
        id = getString("mediaId").orEmpty().ifBlank { id },
        url = getString("url").orEmpty(),
        name = getString("name").orEmpty(),
        sourceMessageId = getString("sourceMessageId").orEmpty(),
        durationSeconds = (getLong("durationSeconds") ?: 0L).toInt(),
        thumbnailUrl = getString("thumbnailUrl").orEmpty(),
        addedAt = getLong("addedAt") ?: 0L,
        position = getLong("position") ?: (getLong("addedAt") ?: 0L),
        artist = getString("artist").orEmpty(), sourceChannel = getString("sourceChannel").orEmpty()
    )

    /** Copies, but never deletes, tracks written by older builds under tracks/taskly/{uid}. */
    private suspend fun migrateLegacyTracks(userId: String, playlistId: String): Int = legacyMigrationMutex.withLock {
        val migrationKey = "$userId/$playlistId"
        if (!migratedLegacyPlaylists.add(migrationKey)) return@withLock 0

        try {
            val tracks = playlists(userId).document(playlistId).collection("tracks")
            val legacyDocuments = tracks.document(LEGACY_TRACK_ROOT).collection(userId).get().await().documents
            if (legacyDocuments.isEmpty()) return@withLock 0

            var migrated = 0
            legacyDocuments.chunked(MAX_BATCH_WRITES).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { document ->
                    val mediaId = document.getString("mediaId").orEmpty()
                        .ifBlank { "$LEGACY_TRACK_ROOT/$userId/${document.id}" }
                    val data = document.data.orEmpty().toMutableMap().apply { put("mediaId", mediaId) }
                    batch.set(tracks.document(trackDocumentId(mediaId)), data)
                    migrated++
                }
                batch.commit().await()
            }
            Log.w(TAG, "Migrated $migrated legacy tracks for playlist=$playlistId without deleting originals")
            migrated
        } catch (error: Throwable) {
            migratedLegacyPlaylists.remove(migrationKey)
            Log.e(TAG, "Unable to migrate legacy tracks for playlist=$playlistId", error)
            throw error
        }
    }

    private fun loadHistory(): List<MusicTrack> = runCatching {
        val array = JSONArray(preferences.getString(KEY_HISTORY, "[]"))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    MusicTrack(
                        id = item.optString("id"),
                        url = item.optString("url"),
                        name = item.optString("name"),
                        sourceMessageId = item.optString("sourceMessageId"),
                        durationSeconds = item.optInt("durationSeconds"),
                        thumbnailUrl = item.optString("thumbnailUrl"),
                        playCount = item.optInt("playCount"),
                        lastPlayedAt = item.optLong("lastPlayedAt"),
                        addedAt = item.optLong("addedAt"),
                        artist = item.optString("artist"), sourceChannel = item.optString("sourceChannel")
                    )
                )
            }
        }.filter { it.id.isNotBlank() && it.url.isNotBlank() }
    }.getOrDefault(emptyList())

    private fun persistHistory(tracks: List<MusicTrack>) {
        val array = JSONArray()
        tracks.forEach { track ->
            array.put(JSONObject().apply {
                put("id", track.id)
                put("url", track.url)
                put("name", track.name)
                put("sourceMessageId", track.sourceMessageId)
                put("durationSeconds", track.durationSeconds)
                put("thumbnailUrl", track.thumbnailUrl)
                put("artist", track.artist)
                put("sourceChannel", track.sourceChannel)
                put("playCount", track.playCount)
                put("lastPlayedAt", track.lastPlayedAt)
                put("addedAt", track.addedAt)
            })
        }
        preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    private companion object {
        const val TAG = "MusicRepository"
        const val PREFERENCES_NAME = "music_history"
        const val PLAYLIST_COLLAGE_PREFERENCES = "music_playlist_collages"
        const val KEY_HISTORY = "tracks"
        const val MAX_HISTORY_TRACKS = 100
        const val PLAY_DEDUPLICATION_MS = 30_000L
        const val LEGACY_TRACK_ROOT = "taskly"
        const val MAX_BATCH_WRITES = 400
    }
}
