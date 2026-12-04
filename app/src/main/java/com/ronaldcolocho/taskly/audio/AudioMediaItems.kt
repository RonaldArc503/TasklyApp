package com.ronaldcolocho.taskly.audio

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.ronaldcolocho.taskly.domain.model.OnlineMusicSource

@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
internal fun AudioTrack.toPlaybackMediaItem(uri: Uri = Uri.parse(url)): MediaItem = MediaItem.Builder()
    .setMediaId(id).setUri(uri).setCustomCacheKey(OnlineMusicSource.cacheKey(url))
    .setMediaMetadata(MediaMetadata.Builder().setTitle(name).setArtist(artist)
        .setArtworkUri(thumbnailUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
        .setExtras(Bundle().apply {
            putString("messageId", msgId); putString("playlistId", playlistId); putString("originalUrl", url)
            putInt("durationSeconds", durationSeconds)
            putString("sourceChannel", sourceChannel)
            putBoolean("relatedAutoplay", relatedAutoplay && playlistId == null)
            putBoolean("musicContent", musicContent)
            putString("djThemeKey", djThemeKey)
        }).build()).build()

internal fun MediaItem.toAudioTrack(known: AudioTrack? = null): AudioTrack {
    val metadata = mediaMetadata
    val extras = metadata.extras
    val ownMetadata = extras?.containsKey("originalUrl") == true
    return AudioTrack(mediaId,
        extras?.getString("originalUrl") ?: known?.url ?: localConfiguration?.uri?.toString().orEmpty(),
        metadata.title?.toString() ?: known?.name.orEmpty(), extras?.getString("messageId") ?: known?.msgId.orEmpty(),
        extras?.getInt("durationSeconds", known?.durationSeconds ?: 0) ?: known?.durationSeconds ?: 0,
        if (ownMetadata) metadata.artworkUri?.toString().orEmpty() else metadata.artworkUri?.toString() ?: known?.thumbnailUrl.orEmpty(),
        if (ownMetadata) extras?.getString("playlistId") else known?.playlistId,
        metadata.artist?.toString() ?: known?.artist.orEmpty(),
        extras?.getBoolean("relatedAutoplay", known?.relatedAutoplay ?: false) ?: known?.relatedAutoplay ?: false,
        extras?.getString("sourceChannel") ?: known?.sourceChannel.orEmpty(),
        extras?.getBoolean("musicContent", known?.musicContent ?: false) ?: known?.musicContent ?: false,
        extras?.getString("djThemeKey") ?: known?.djThemeKey.orEmpty())
}

private const val DJ_VOICE_PREFIX = "taskly-dj:"

internal val MediaItem.isDjVoice: Boolean get() = mediaId.startsWith(DJ_VOICE_PREFIX)

internal fun DjClip.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId("$DJ_VOICE_PREFIX$file")
    .setUri("asset:///dj/$file")
    .setMediaMetadata(MediaMetadata.Builder().setTitle("DJ de Taskly").build())
    .build()

internal fun androidx.media3.common.Player.songIndex(
    from: Int, forward: Boolean, repeat: Int = repeatMode
): Int {
    val timeline = currentTimeline
    if (timeline.isEmpty || from !in 0 until mediaItemCount) return -1
    var index = from
    repeat(mediaItemCount) {
        index = if (forward) timeline.getNextWindowIndex(index, repeat, shuffleModeEnabled)
        else timeline.getPreviousWindowIndex(index, repeat, shuffleModeEnabled)
        if (index !in 0 until mediaItemCount) return -1
        if (!getMediaItemAt(index).isDjVoice) return index
    }
    return -1
}
