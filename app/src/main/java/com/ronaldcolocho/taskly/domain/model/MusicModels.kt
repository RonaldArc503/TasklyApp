package com.ronaldcolocho.taskly.domain.model

data class MusicTrack(
    val id: String,
    val url: String,
    val name: String,
    val sourceMessageId: String = "",
    val durationSeconds: Int = 0,
    val thumbnailUrl: String = "",
    val playCount: Int = 0,
    val lastPlayedAt: Long = 0L,
    val addedAt: Long = 0L
    , val position: Long = 0L,
    val artist: String = "",
    val sourceChannel: String = ""
)

data class MusicPlaylist(
    val id: String,
    val userId: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val coverUrl: String = "",
    val songCount: Int = 0,
    val sharedOwnerId: String = "",
    val sharedPlaylistId: String = "",
    val shareId: String = "",
    val coverColor: MusicPlaylistCoverColor? = null,
    val sharedSourceUpdatedAt: Long? = null
) {
    val isFavorites: Boolean get() = id == FAVORITES_ID
    val editable: Boolean get() = !isFavorites && sharedOwnerId.isBlank()
    internal val isYoutubeCopy: Boolean get() = id.startsWith(YOUTUBE_PLAYLIST_COPY_PREFIX)

    companion object {
        const val FAVORITES_ID = "__taskly_favorites__"

        fun favorites(userId: String, songCount: Int = 0) = MusicPlaylist(
            id = FAVORITES_ID, userId = userId, name = "Favoritos", createdAt = 0, updatedAt = 0,
            songCount = songCount, coverColor = MusicPlaylistCoverColor.PINK
        )
    }
}

internal const val YOUTUBE_PLAYLIST_COPY_PREFIX = "youtube_playlist_"
internal const val MUSIC_PLAYLIST_COLLAGE_SIZE = 4

enum class MusicPlaylistCoverColor { GREEN, LAVENDER, BLUE, PINK, TEAL, AMBER }
const val MUSIC_PLAYLIST_NAME_LIMIT = 40

data class CachedAudioReference(
    val mediaId: String,
    val url: String,
    val name: String,
    val sourceMessageId: String,
    val durationSeconds: Int,
    val downloadedAt: Long,
    val artist: String = "",
    val thumbnailUrl: String = "",
    val sourceChannel: String = ""
)

fun selectMusicPlaylist(
    owned: List<MusicPlaylist>, shared: MusicPlaylist?, userId: String?, requestedId: String
): MusicPlaylist? = owned.firstOrNull { it.id == requestedId && it.editable }
    ?: owned.firstOrNull { shared != null && shared.sharedOwnerId == userId && it.id == shared.sharedPlaylistId }
    ?: shared ?: owned.firstOrNull { it.id == requestedId }
