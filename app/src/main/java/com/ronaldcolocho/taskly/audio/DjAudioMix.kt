package com.ronaldcolocho.taskly.audio

import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val MUSIC_CROSSFADE_MS = 5_500L
private const val HANDOFF_MARGIN_MS = 60L
private const val MUSIC_UNDER_VOICE = 0.18f

internal data class DjHandoffPlayback(val positionMs: Long, val playing: Boolean)

/** The session player owns the queue. Auxiliary players cover the overlap without adding queue items. */
@OptIn(markerClass = [UnstableApi::class])
internal class DjAudioMix(
    private var main: ExoPlayer,
    private val createPlayer: () -> ExoPlayer,
    private val onPromotion: (ExoPlayer, ExoPlayer, MediaItem) -> Unit
) {
    private class Crossfade(val from: MediaItem, val to: MediaItem) {
        var startMs: Long? = null
        var lengthMs = 0L
        var arrived = false
        var failed = false
    }

    private class Voice(val lengthMs: Long, val duringCrossfade: Boolean) {
        var started = false
    }

    private var incoming: ExoPlayer? = null
    private var narration: ExoPlayer? = null
    private var crossfade: Crossfade? = null
    private var voice: Voice? = null
    private var initialVolume: Float? = null
    private var duck = 1f
    private var lastTick = 0L

    val hasVoice get() = voice != null
    val isSpeaking get() = voice != null && narration?.isPlaying == true
    val isCrossfading get() = crossfade?.let { it.startMs != null && !it.failed } == true
    val isHandingOff get() = crossfade?.let { it.arrived && !it.failed } == true
    private val canPlay get() = main.playWhenReady &&
        main.playbackState != Player.STATE_IDLE && main.playbackState != Player.STATE_ENDED &&
        main.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE

    fun preload(from: MediaItem, to: MediaItem) {
        if (crossfade?.arrived == true) return
        if (crossfade?.let { it.from == from && it.to == to } == true) return
        releaseIncoming()
        crossfade = Crossfade(from, to)
        val deck = createPlayer().also { incoming = it }
        deck.volume = 0f
        deck.playbackParameters = main.playbackParameters
        deck.setMediaItem(to)
        deck.prepare()
    }

    /** Starts only after the next track is buffered. The current track remains free to finish normally. */
    fun begin(remainingMs: Long, remainingPlaybackMs: Long): Boolean {
        val fade = crossfade ?: return false
        val deck = incoming ?: return false
        if (fade.startMs != null || fade.failed || deck.playbackState != Player.STATE_READY ||
            !deck.isCurrentMediaItemSeekable || !main.isPlaying) return false
        val speed = main.playbackParameters.speed
        val incomingLength = (deck.duration / speed).toLong()
        // Short tracks need room for startup and for the incoming track to finish after the handoff.
        val duration = minOf(MUSIC_CROSSFADE_MS, (main.duration / speed).toLong() - 250L, incomingLength - 750L)
        val window = (duration - 500L).coerceAtLeast(500L)..duration
        if (remainingPlaybackMs !in window || deck.totalBufferedDuration < remainingMs) return false
        fade.startMs = main.currentPosition
        fade.lengthMs = remainingMs
        rememberVolume()
        deck.play()
        return true
    }

    fun upcomingPosition(target: MediaItem): Long {
        val fade = crossfade ?: return 0L
        return incoming?.currentPosition?.takeIf { fade.to == target && fade.startMs != null && !fade.failed } ?: 0L
    }

    fun handoffPlayback(trackId: String?): DjHandoffPlayback? {
        val fade = crossfade?.takeIf { it.arrived && !it.failed && it.to.mediaId == trackId } ?: return null
        val deck = incoming ?: return null
        if (main.currentMediaItem != fade.to) return null
        return DjHandoffPlayback(deck.currentPosition, deck.isPlaying)
    }

    fun positionChanged(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int): Boolean {
        val fade = crossfade
        if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && fade?.startMs != null &&
            !fade.failed && incoming?.isPlaying == true && old.mediaItem == fade.from && new.mediaItem == fade.to) {
            fade.arrived = true
            main.volume = 0f
            return true
        }
        if (reason == Player.DISCONTINUITY_REASON_SEEK || old.windowUid != new.windowUid || old.mediaItem != new.mediaItem) {
            cancel()
        }
        return false
    }

    fun discardUnmatchedUpcoming(item: MediaItem?) {
        val fade = crossfade ?: return
        if (!fade.arrived && fade.to != item) {
            if (voice?.duringCrossfade == true) cancelSpeech()
            releaseIncoming()
            initialVolume?.let { main.volume = it * duck }
        }
    }

    fun speak(item: MediaItem, durationMs: Long, duringCrossfade: Boolean) {
        val deck = narration ?: createPlayer().also { narration = it }
        voice = Voice(durationMs, duringCrossfade)
        deck.pause()
        deck.volume = 0f
        deck.setMediaItem(item)
        deck.prepare()
    }

    fun syncTransport() {
        incoming?.takeIf { isCrossfading }?.let {
            if (it.playbackParameters != main.playbackParameters) it.playbackParameters = main.playbackParameters
            it.playWhenReady = if (isHandingOff) canPlay else main.isPlaying
        }
        narration?.takeIf { voice?.started == true }?.let { it.playWhenReady = musicPlaying() }
    }

    fun tick(now: Long) {
        syncTransport()
        var firstGain = 1f
        var secondGain = 0f
        val fade = crossfade
        val next = incoming
        if (fade != null && next != null && !fade.failed) {
            if (next.playerError != null || (fade.startMs != null &&
                    (next.playbackState == Player.STATE_ENDED ||
                        (next.playbackState == Player.STATE_BUFFERING && main.isPlaying)))) {
                fade.failed = true
                releaseIncomingDeck()
                if (voice?.duringCrossfade == true) cancelSpeech()
            } else {
                fade.startMs?.let {
                    val played = main.currentPosition - it
                    val target = if (fade.arrived) main.currentMediaItemIndex else main.nextMediaItemIndex
                    if (next.isPlaying && (fade.arrived ||
                            played >= fade.lengthMs - HANDOFF_MARGIN_MS * main.playbackParameters.speed) &&
                        target in 0 until main.mediaItemCount && main.getMediaItemAt(target) == fade.to) {
                        promote(fade, next, target)
                    } else if (fade.arrived) {
                        firstGain = 0f
                        secondGain = 1f
                    } else {
                        val angle = (played.toDouble() / fade.lengthMs).coerceIn(0.0, 1.0) * PI / 2
                        firstGain = cos(angle).toFloat()
                        secondGain = sin(angle).toFloat()
                    }
                }
            }
        }

        val line = voice
        val speech = narration
        val elapsed = (now - lastTick).coerceIn(0L, 100L)
        lastTick = now
        if (line != null && speech != null) {
            val timeLeft = (main.duration - main.currentPosition) / main.playbackParameters.speed
            if (speech.playerError != null || speech.playbackState == Player.STATE_ENDED ||
                (!line.started && timeLeft < line.lengthMs + 120L)) {
                cancelSpeech()
            } else if (!line.started && speech.playbackState == Player.STATE_READY && musicPlaying()) {
                rememberVolume()
                duck = MUSIC_UNDER_VOICE
                line.started = true
                val level = initialVolume ?: 1f
                speech.volume = minOf(level * 0.92f, 1f - level * MUSIC_UNDER_VOICE)
            }
        }
        if (voice?.started != true) duck = (duck + elapsed / 240f).coerceAtMost(1f)
        val original = initialVolume ?: return
        val musicLevel = original * duck
        // Preserve the equal-power balance while reserving headroom for coincident peaks.
        val safeLevel = musicLevel.coerceAtMost(1f / (firstGain + secondGain))
        main.volume = safeLevel * firstGain
        incoming?.volume = safeLevel * secondGain
        if (voice?.started == true) speech?.playWhenReady = musicPlaying()
        if (duck == 1f && !isCrossfading) initialVolume = null
    }

    fun cancel() {
        cancelSpeech()
        releaseIncoming()
        initialVolume?.let { main.volume = it }
        initialVolume = null
        duck = 1f
    }

    fun release() {
        cancel()
        narration?.release()
        narration = null
    }

    fun releaseSpeech() {
        cancelSpeech()
        narration?.release()
        narration = null
    }

    private fun promote(fade: Crossfade, next: ExoPlayer, index: Int) {
        val previous = main
        val queue = List(previous.mediaItemCount, previous::getMediaItemAt)
        val timeline = previous.currentTimeline
        // Keep the existing source and decoder for the media item already playing.
        if (index > 0) next.addMediaItems(0, queue.subList(0, index))
        if (index + 1 < queue.size) next.addMediaItems(queue.subList(index + 1, queue.size))
        val shuffle = previous.shuffleModeEnabled
        if (shuffle) {
            var window = timeline.getFirstWindowIndex(true)
            val order = IntArray(queue.size) {
                window.also { window = timeline.getNextWindowIndex(it, Player.REPEAT_MODE_OFF, true) }
            }
            next.setShuffleOrder(DefaultShuffleOrder(order, 0L))
        }
        next.shuffleModeEnabled = shuffle
        next.repeatMode = previous.repeatMode
        next.playlistMetadata = previous.playlistMetadata
        if (voice?.let { it.duringCrossfade && !it.started } == true) cancelSpeech()
        previous.volume = 0f
        next.volume = (initialVolume ?: 1f) * duck
        incoming = null
        crossfade = null
        main = next
        try {
            onPromotion(previous, next, fade.from)
        } finally {
            previous.release()
        }
    }

    private fun musicPlaying(): Boolean = canPlay && (main.isPlaying ||
        (isCrossfading && incoming?.isPlaying == true))

    private fun rememberVolume() {
        if (initialVolume == null) initialVolume = main.volume
    }

    private fun releaseIncoming() {
        crossfade = null
        releaseIncomingDeck()
    }

    private fun releaseIncomingDeck() {
        incoming?.release()
        incoming = null
    }

    fun cancelSpeech() {
        voice = null
        narration?.let { it.stop(); it.clearMediaItems() }
    }
}
