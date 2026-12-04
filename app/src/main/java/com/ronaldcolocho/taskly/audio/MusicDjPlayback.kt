package com.ronaldcolocho.taskly.audio

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.google.firebase.auth.FirebaseAuth
import com.google.gson.Gson
import com.ronaldcolocho.taskly.domain.repository.IMusicRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDateTime
import kotlin.random.Random
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val MINUTE_MS = 60_000L
private const val DAY_MS = 24 * 60 * MINUTE_MS
private const val MUSIC_PRELOAD_MS = 20_000L
private const val DJ_CLOSING_WINDOW_MS = 4_000L

private fun randomVoiceDelay() = Random.nextLong(55_000L, 105_001L)

/** Runs on the same main looper as the MediaSession and its ExoPlayer. */
@Singleton
class MusicDjPlayback @Inject constructor(
    @ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val music: IMusicRepository
) : Player.Listener {
    private val preferences = context.getSharedPreferences("music_dj", Context.MODE_PRIVATE)
    private val gson = Gson()
    private val catalog by lazy {
        runCatching {
            val files = context.assets.list("dj").orEmpty().toSet()
            context.assets.open("dj/catalog.tsv").bufferedReader().useLines { lines ->
                lines.mapNotNull { line ->
                    val fields = line.split('\t')
                    if (fields.size != 4 || fields[2] !in files) return@mapNotNull null
                    val phrase = fields[0].toIntOrNull()?.takeIf { it in 1..212 } ?: return@mapNotNull null
                    val voice = fields[1].takeIf { it == "h" || it == "m" } ?: return@mapNotNull null
                    val durationMs = fields[3].toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                    DjClip(phrase, voice, fields[2], durationMs)
                }.distinctBy { it.phrase to it.voice }.toList()
            }
        }.getOrDefault(emptyList())
    }

    private data class Listen(val count: Int, val lastAt: Long)
    private data class Profile(
        val alternate: Boolean = false,
        val lastMorning: String = "",
        val lastPhrases: Map<Int, Long> = emptyMap(),
        val history: Map<String, Listen> = emptyMap()
    )
    private data class Interlude(
        val clip: DjClip, val item: MediaItem, val fromId: String?, val targetId: String?,
        val opening: Boolean, val restAtMinute: Int, val sleepDeadline: Long?,
        val queuedAt: Long = SystemClock.elapsedRealtime(), var started: Boolean = false
    )
    private data class TrackChange(val from: AudioTrack, val to: AudioTrack)

    private class Session(
        val key: String, val voice: String, var profile: Profile, var awaitingSelection: Boolean, val requestedOpening: List<Int>,
        val requestedTheme: String?, val requestedSourceChange: Boolean, val requestedThemeChange: Boolean
    ) {
        val used = mutableSetOf<Int>()
        val rests = mutableSetOf<Int>()
        var favorites = emptySet<String>()
        var pending: Interlude? = null
        var overlay: Interlude? = null
        var trackChange: TrackChange? = null
        var opened = false
        var followedUp = false
        var attachedToMusic = false
        var nextVoiceAt = randomVoiceDelay()
        var spokeMidSong = false
        var earlySkips = 0
        var lastSkip = 0L
        var activeMs = 0L
        var heardMs = 0L
        var recorded = false
        var lastVoice = 0L
        var sampledAt = SystemClock.elapsedRealtime()
        var musicPlaying = false
        var pausedAt = 0L
        var returning = false
    }

    private val ui = MutableStateFlow(DjCardState())
    val state = ui.asStateFlow()
    private var session: Session? = null
    private var player: ExoPlayer? = null
    private var mix: DjAudioMix? = null
    private var scope: CoroutineScope? = null
    private var allowCrossfade: () -> Boolean = { true }
    private var ticker: Job? = null
    private var favoriteJob: Job? = null
    private var sleepEndAt: Long? = null

    internal fun handoffPlayback(trackId: String?): DjHandoffPlayback? = mix?.handoffPlayback(trackId)

    internal fun attach(
        player: ExoPlayer,
        scope: CoroutineScope,
        allowCrossfade: () -> Boolean = { true },
        onPlayerChanged: (ExoPlayer) -> Unit,
        createAuxiliaryPlayer: () -> ExoPlayer = { ExoPlayer.Builder(context).build() }
    ) {
        this.player = player
        this.scope = scope
        this.allowCrossfade = allowCrossfade
        mix = DjAudioMix(player, createAuxiliaryPlayer) { outgoing, incoming, from ->
            outgoing.removeListener(this)
            this.player = incoming
            incoming.addListener(this)
            if (outgoing.currentMediaItem == from) {
                trackChanged(from, incoming.currentMediaItem, natural = true, overlapped = true)
            }
            onPlayerChanged(incoming)
            publish()
        }
        player.addListener(this)
        observeSession()
        startTicker()
    }

    internal fun detach() {
        player?.removeListener(this)
        ticker?.cancel()
        ticker = null
        mix?.release()
        mix = null
        player = null
        scope = null
        allowCrossfade = { true }
        stop()
    }

    internal fun start(
        awaitingSelection: Boolean, requestedOpening: List<Int> = emptyList(), requestedTheme: String? = null,
        requestedSourceChange: Boolean = false, requestedThemeChange: Boolean = false
    ) {
        if (session != null) return
        val key = auth.currentUser?.uid ?: "local"
        val profile = runCatching { gson.fromJson(preferences.getString(key, null), Profile::class.java) }
            .getOrNull() ?: Profile()
        session = Session(key, if (profile.alternate) "m" else "h", profile.copy(alternate = !profile.alternate),
            awaitingSelection, requestedOpening, requestedTheme, requestedSourceChange, requestedThemeChange)
            .also { started ->
                started.attachedToMusic = !awaitingSelection && musicTrack(player?.currentMediaItem) != null
                started.musicPlaying = started.attachedToMusic && player?.isPlaying == true
                save(started)
            }
        publish()
        observeSession()
        startTicker()
    }

    internal fun startSelection(previous: AudioTrack?, selected: AudioTrack, opening: List<Int>, stationTheme: String?) {
        val oldSession = session
        val oldTheme = previous?.djThemeKey?.ifBlank { null } ?: oldSession?.requestedTheme
        val nextTheme = stationTheme ?: selected.djThemeKey.ifBlank { null }
            ?: oldSession?.requestedTheme?.takeIf { previous?.id == selected.id }
        val differentTheme = oldSession != null && oldTheme != null && nextTheme != null && oldTheme != nextTheme
        val differentSong = oldSession != null && previous != null && previous.id != selected.id
        stop()
        start(awaitingSelection = true, requestedOpening = opening, requestedTheme = nextTheme,
            requestedSourceChange = differentSong, requestedThemeChange = differentTheme)
    }

    internal fun stop() {
        val wasActive = session != null
        favoriteJob?.cancel()
        favoriteJob = null
        session = null
        mix?.releaseSpeech()
        player?.takeIf { wasActive }?.let { current ->
            val wasVoice = current.currentMediaItem?.isDjVoice == true
            current.removeDjVoices()
            if (wasVoice && current.playbackState == Player.STATE_IDLE && current.mediaItemCount > 0) current.prepare()
        }
        publish()
    }

    internal fun setSleepDeadline(endAt: Long?) {
        if (sleepEndAt == endAt) return
        sleepEndAt = endAt
        session?.takeIf { it.pending?.started == false }?.let {
            it.pending = null
            player?.removeDjVoices()
        }
        session?.overlay?.takeIf { it.sleepDeadline != null && !it.started }?.let {
            mix?.cancelSpeech()
            session?.overlay = null
        }
    }

    internal fun sleepExpired() {
        mix?.cancel()
        player?.takeIf { session != null }?.let { current ->
            current.pause()
            current.removeDjVoices()
        }
        session?.pending = null
        session?.overlay = null
        sleepEndAt = null
        publish()
    }

    /** A newly picked first song can be loaded together with its opening voice in one queue update. */
    internal fun introFor(track: AudioTrack, canInterleave: Boolean): MediaItem? {
        val s = session ?: return null
        if (!s.awaitingSelection || s.opened || !track.musicContent) return null
        s.awaitingSelection = false
        if (!canInterleave) return null
        val available = sleepEndAt?.minus(System.currentTimeMillis())?.minus(250L) ?: Long.MAX_VALUE
        val clip = choose(s, opening(track, s), available) ?: return null
        return interlude(s, clip, null, track.id, opening = true).item
    }

    /** A deliberate skip goes directly to a song unless a short reaction is eligible. */
    internal fun advance(play: Boolean): Boolean {
        val s = session ?: return false
        val p = player ?: return false
        val from = p.currentMediaItem ?: return false
        val fromSong = musicTrack(from)
        if (s.awaitingSelection || (fromSong == null && !from.isDjVoice)) return false
        if (p.shuffleModeEnabled || p.repeatMode != Player.REPEAT_MODE_OFF) return false
        val next = p.songIndex(p.currentMediaItemIndex, forward = true, repeat = Player.REPEAT_MODE_OFF)
        if (next < 0) {
            if (from.isDjVoice) {
                p.pause()
                stop()
            }
            mix?.cancelSpeech()
            return true
        }
        val nextItem = p.getMediaItemAt(next)
        val target = musicTrack(nextItem) ?: return false
        val wasSpeaking = s.overlay?.started == true
        val nextPosition = mix?.upcomingPosition(nextItem) ?: 0L
        mix?.cancel()
        s.overlay = null
        val seek = {
            p.removeDjVoices()
            val index = (0 until p.mediaItemCount).first { p.getMediaItemAt(it).mediaId == target.id }
            p.seekTo(index, nextPosition)
            if (play) p.play()
        }
        val now = SystemClock.elapsedRealtime()
        if (wasSpeaking || nextPosition > 0L || fromSong == null ||
            (!play && !p.playWhenReady) || p.currentPosition >= 20_000L) {
            s.earlySkips = 0
            seek()
            return true
        }
        s.earlySkips = if (now - s.lastSkip <= 20_000L) s.earlySkips + 1 else 1
        s.lastSkip = now
        val available = sleepEndAt?.minus(System.currentTimeMillis())?.minus(250L) ?: Long.MAX_VALUE
        val sinceVoice = now - s.lastVoice
        val canReact = sinceVoice >= 30_000L || (s.earlySkips >= 2 && sinceVoice >= 8_000L)
        val clip = if (s.opened && canReact) {
            val theme = DjTheme.fromKey(target.djThemeKey)
            val previousTheme = DjTheme.fromKey(fromSong.djThemeKey)
            choose(s, DjTransition(earlySkips = true, theme = theme,
                themeChanged = theme != null && previousTheme != null && theme != previousTheme), available)
        } else null
        if (clip == null) seek() else {
            p.removeDjVoices()
            val targetIndex = (0 until p.mediaItemCount).first { p.getMediaItemAt(it).mediaId == target.id }
            val voice = interlude(s, clip, from.mediaId, target.id, opening = false)
            p.addMediaItem(targetIndex, voice.item)
            p.seekToDefaultPosition(targetIndex)
            if (play) p.play()
        }
        return true
    }

    private fun observeSession() {
        val s = session ?: return
        val runScope = scope ?: return
        if (favoriteJob?.isActive == true) return
        auth.currentUser?.uid?.let { uid ->
            favoriteJob = runScope.launch {
                music.observeFavorites(uid).catch { emit(emptyList()) }.collect { tracks ->
                    s.favorites = tracks.mapTo(mutableSetOf()) { it.id }
                }
            }
        }
    }

    private fun startTicker() {
        val p = player ?: return
        val mixer = mix ?: return
        if (ticker?.isActive == true || !needsTick(p, mixer)) return
        ticker = scope?.launch(start = CoroutineStart.LAZY) {
            while (isActive) {
                val active = player ?: break
                if (!needsTick(active, mixer)) break
                val elapsed = SystemClock.elapsedRealtime()
                mixer.discardUnmatchedUpcoming(crossfadeTarget(active))
                mixer.tick(elapsed)
                val current = player ?: break
                val s = session?.takeUnless { it.awaitingSelection }
                val beganCrossfade = prepareCrossfade(current, mixer, crossfadeTarget(current))
                if (s != null) update(current, s, mixer, beganCrossfade)
                delay(if (mixer.isCrossfading) 20L else 50L)
            }
        }
        ticker?.start()
    }

    private fun needsTick(p: ExoPlayer, mixer: DjAudioMix) = session != null ||
        (p.playWhenReady && p.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
            (mixer.isHandingOff || (p.currentMediaItem?.isMusic == true &&
                (p.isPlaying || p.playbackState == Player.STATE_BUFFERING))))

    private fun crossfadeTarget(player: Player): MediaItem? {
        if (player.currentMediaItem?.isMusic != true || player.repeatMode == Player.REPEAT_MODE_ONE ||
            !allowCrossfade()) return null
        val index = player.nextMediaItemIndex
        return if (index in 0 until player.mediaItemCount && index != player.currentMediaItemIndex) {
            player.getMediaItemAt(index).takeIf { it.isMusic }
        } else null
    }

    private fun prepareCrossfade(player: ExoPlayer, mixer: DjAudioMix, nextItem: MediaItem?): Boolean {
        val item = player.currentMediaItem ?: return false
        if (nextItem == null || !player.playWhenReady || !player.isCurrentMediaItemSeekable) return false
        val remaining = player.duration.takeIf { it > 0L }?.minus(player.currentPosition) ?: return false
        val playbackMs = (remaining / player.playbackParameters.speed).toLong()
        if (playbackMs !in 1L..MUSIC_PRELOAD_MS) return false
        mixer.preload(item, nextItem)
        return mixer.begin(remaining, playbackMs)
    }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_REPEAT_MODE_CHANGED,
                Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED)) {
            mix?.discardUnmatchedUpcoming(crossfadeTarget(player))
        }
        if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) mix?.cancel()
        else mix?.syncTransport()
        startTicker()
        val s = session ?: return
        if (s.awaitingSelection) return
        sample(s)
        s.musicPlaying = player.isPlaying && musicTrack(player.currentMediaItem) != null
        val item = player.currentMediaItem
        if (s.musicPlaying) s.attachedToMusic = true
        if (item?.isDjVoice == true && player.isPlaying) {
            s.pending?.takeIf { it.item.mediaId == item.mediaId && !it.started }?.let { started(s, it) }
        }
        publish()
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        val s = session ?: return
        if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
        val current = player?.currentMediaItem
        if (current?.isDjVoice == true) return
        if (!playWhenReady && musicTrack(current) != null) s.pausedAt = SystemClock.elapsedRealtime()
        if (playWhenReady && s.pausedAt != 0L) {
            s.returning = SystemClock.elapsedRealtime() - s.pausedAt >= 30_000L
            s.pausedAt = 0L
        }
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        val overlapped = mix?.positionChanged(oldPosition, newPosition, reason) == true
        trackChanged(oldPosition.mediaItem, newPosition.mediaItem,
            natural = reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION, overlapped = overlapped)
    }

    private fun trackChanged(old: MediaItem?, new: MediaItem?, natural: Boolean, overlapped: Boolean) {
        val s = session ?: return
        if (s.awaitingSelection || old?.mediaId == new?.mediaId) return
        sample(s)
        val from = musicTrack(old)
        val to = musicTrack(new)
        if (s.trackChange?.to?.id != to?.id) s.trackChange = null
        if (from != null && (overlapped || natural)) {
            if (!s.recorded && s.heardMs > 0L) record(s, from.id)
            if (!overlapped && to != null) s.trackChange = TrackChange(from, to)
        }
        s.spokeMidSong = false
        s.heardMs = 0L
        s.recorded = false
    }

    override fun onPlayerError(error: PlaybackException) {
        mix?.cancel()
        val current = player ?: return
        val voice = current.currentMediaItem?.takeIf { it.isDjVoice } ?: return
        scope?.launch {
            if (current.currentMediaItem?.mediaId == voice.mediaId) {
                current.removeDjVoices()
                if (current.mediaItemCount > 0) current.prepare()
                publish()
            }
        }
    }

    private fun update(player: ExoPlayer, s: Session, mixer: DjAudioMix, beganCrossfade: Boolean) {
        s.overlay?.let { voice ->
            if (!mixer.hasVoice) s.overlay = null
            else if (!voice.started && mixer.isSpeaking) started(s, voice)
        }
        publish()
        sample(s)
        val item = player.currentMediaItem
        val current = musicTrack(item)
        val pending = s.pending
        if (pending != null) {
            val voiceIndex = (0 until player.mediaItemCount).firstOrNull { player.getMediaItemAt(it).mediaId == pending.item.mediaId }
            if (voiceIndex == null && pending.fromId == null && !pending.started &&
                SystemClock.elapsedRealtime() - pending.queuedAt < 2_000L) return
            if (voiceIndex != null) {
                val followingId = (voiceIndex + 1).takeIf { it < player.mediaItemCount }?.let { player.getMediaItemAt(it).mediaId }
                val playingVoice = item?.mediaId == pending.item.mediaId
                if (playingVoice && pending.targetId == null && player.playbackState == Player.STATE_ENDED) {
                    player.pause()
                    stop()
                    return
                }
                val canceledSleep = !pending.started && pending.sleepDeadline != null && sleepEndAt != pending.sleepDeadline
                val safe = !player.shuffleModeEnabled && player.repeatMode != Player.REPEAT_MODE_ONE &&
                    !canceledSleep && followingId == pending.targetId && (playingVoice ||
                    (player.playWhenReady && item?.mediaId == pending.fromId && voiceIndex == player.currentMediaItemIndex + 1))
                if (safe) return
                player.removeMediaItem(voiceIndex)
            }
            s.pending = null
        }
        if (current == null) {
            if (s.attachedToMusic && item?.isDjVoice != true) stop()
            else publish()
            return
        }
        if (player.playbackState == Player.STATE_ENDED && (!current.relatedAutoplay ||
                player.playlistMetadata.extras?.getString("tasklyRadioError") != null)) {
            player.pause()
            stop()
            return
        }
        if (!s.recorded && s.heardMs >= 20_000L) record(s, current.id)
        if (player.shuffleModeEnabled || player.repeatMode == Player.REPEAT_MODE_ONE) {
            if (mixer.hasVoice) mixer.cancelSpeech()
            return
        }
        val nextIndex = player.nextMediaItemIndex
        val nextItem = nextIndex.takeIf { it in 0 until player.mediaItemCount && it != player.currentMediaItemIndex }
            ?.let(player::getMediaItemAt)
        val upcoming = musicTrack(nextItem)
        if (!player.isPlaying) return
        val remaining = player.duration.takeIf { it > 0L }?.minus(player.currentPosition)?.coerceAtLeast(0L) ?: return
        val remainingPlaybackMs = (remaining / player.playbackParameters.speed).toLong()
        val allowed = sleepEndAt?.minus(System.currentTimeMillis())?.minus(250L) ?: Long.MAX_VALUE
        val finiteEnd = current.playlistId != null && player.repeatMode == Player.REPEAT_MODE_OFF
        val closing = nextIndex == -1 && finiteEnd
        val beforeEnd = finiteEnd && nextIndex == player.mediaItemCount - 1
        s.trackChange?.let { change ->
            s.trackChange = null
            if (change.to.id == current.id && !mixer.hasVoice) {
                planInterlude(s, change.from, current, minOf(allowed, remainingPlaybackMs - 350L, 3_650L),
                    closing = false, beforeEnd = finiteEnd && nextIndex == -1)
                    ?.let { speak(s, mixer, it) }
            }
        }
        if (beganCrossfade && upcoming != null && !mixer.hasVoice) {
            planInterlude(s, current, upcoming, minOf(allowed, remainingPlaybackMs - 350L), closing = false, beforeEnd)
                ?.let { speak(s, mixer, it, duringCrossfade = true) }
        }
        if (mixer.hasVoice) return
        if (closing && remainingPlaybackMs in 500L..DJ_CLOSING_WINDOW_MS) {
            planInterlude(s, current, null, minOf(allowed, remainingPlaybackMs - 350L), closing = true, beforeEnd = false)
                ?.let { speak(s, mixer, it) }
            return
        }
        if (s.spokeMidSong || s.activeMs < s.nextVoiceAt || player.currentPosition < 25_000L || remainingPlaybackMs < 12_000L) return
        s.spokeMidSong = true
        val theme = DjTheme.fromKey(current.djThemeKey) ?: s.requestedTheme?.let(DjTheme::fromKey)
        val clip = choose(s, DjTransition(midSong = true, theme = theme, favorite = current.id in s.favorites,
            restAtMinute = restDue(s)),
            minOf(allowed, 4_000L)) ?: return
        speak(s, mixer, overlay(clip, current, null))
    }

    internal fun onLateRadioContinuation(current: AudioTrack, upcoming: AudioTrack) {
        if (current.musicContent && upcoming.musicContent) session?.trackChange = TrackChange(current, upcoming)
    }

    private fun speak(s: Session, mixer: DjAudioMix, voice: Interlude, duringCrossfade: Boolean = false) {
        s.overlay = voice
        mixer.speak(voice.item, voice.clip.durationMs, duringCrossfade)
    }

    private fun planInterlude(
        s: Session, current: AudioTrack, upcoming: AudioTrack?, available: Long, closing: Boolean, beforeEnd: Boolean
    ): Interlude? {
        val now = System.currentTimeMillis()
        val afterLastVoice = SystemClock.elapsedRealtime() - s.lastVoice
        if (available <= 0L) return null
        val sleepSoon = sleepEndAt?.let { it - now <= 2 * MINUTE_MS } == true && s.used.none { it in 177..184 }
        val prior = upcoming?.id?.let { s.profile.history[it] }
        val theme = upcoming?.djThemeKey?.let(DjTheme::fromKey)
        val previousTheme = DjTheme.fromKey(current.djThemeKey)
        val opening = !s.opened && upcoming != null
        val cue = if (!s.opened && upcoming != null) opening(upcoming, s) else DjTransition(
            returning = s.returning && afterLastVoice >= 90_000L && !closing,
            sleepSoon = sleepSoon && !closing,
            beforeEnd = beforeEnd && afterLastVoice >= 90_000L,
            afterEnd = closing && afterLastVoice >= 90_000L,
            restAtMinute = if (afterLastVoice >= 90_000L && !closing) restDue(s) else 0,
            theme = if (closing) previousTheme else theme,
            themeChanged = theme != null && previousTheme != null && theme != previousTheme,
            longAgo = prior != null && now - prior.lastAt >= 45 * DAY_MS,
            likedCurrent = current.id in s.favorites,
            favorite = upcoming?.id in s.favorites,
            frequent = (prior?.count ?: 0) >= 3,
            recommended = upcoming?.relatedAutoplay == true && current.relatedAutoplay,
            periodic = !closing && (!s.followedUp || (s.activeMs >= s.nextVoiceAt && Random.nextInt(100) < 45))
        )
        if (closing && !cue.afterEnd) return null
        val clip = choose(s, cue, available) ?: return null
        return overlay(clip, current, upcoming, opening)
    }

    private fun restDue(s: Session): Int =
        listOf(60, 120).firstOrNull { it !in s.rests && s.activeMs >= it * MINUTE_MS } ?: 0

    private fun overlay(clip: DjClip, current: AudioTrack, upcoming: AudioTrack?, opening: Boolean = false): Interlude {
        val restCue = when (clip.phrase) { in 169..172 -> 60; in 173..176 -> 120; else -> 0 }
        return Interlude(clip, clip.toMediaItem(), current.id, upcoming?.id, opening, restCue,
            sleepEndAt.takeIf { clip.phrase in 177..184 })
    }

    private fun opening(track: AudioTrack, s: Session): DjTransition {
        val local = LocalDateTime.now()
        return DjTransition(opening = true, requestedOpening = s.requestedOpening,
            requestedSourceChange = s.requestedSourceChange, themeChanged = s.requestedThemeChange,
            morning = local.hour in 6..11 && s.profile.lastMorning != local.toLocalDate().toString(),
            theme = DjTheme.fromKey(track.djThemeKey))
    }

    private fun choose(s: Session, cue: DjTransition, allowedMs: Long = Long.MAX_VALUE) =
        chooseDjClip(catalog, cue, s.voice, s.used, s.profile.lastPhrases, allowedMs)

    private fun interlude(s: Session, clip: DjClip, fromId: String?, targetId: String?, opening: Boolean, rest: Int = 0) =
        Interlude(clip, clip.toMediaItem(), fromId, targetId, opening, rest,
            sleepEndAt.takeIf { clip.phrase in 177..184 }).also { s.pending = it }

    private fun started(s: Session, voice: Interlude) {
        voice.started = true
        s.opened = true
        if (!voice.opening) s.followedUp = true
        s.attachedToMusic = true
        s.lastVoice = SystemClock.elapsedRealtime()
        s.nextVoiceAt = s.activeMs + randomVoiceDelay()
        s.earlySkips = 0
        s.returning = false
        s.used.add(voice.clip.phrase)
        if (voice.restAtMinute != 0) s.rests.add(voice.restAtMinute)
        s.profile = s.profile.copy(
            lastPhrases = s.profile.lastPhrases + (voice.clip.phrase to System.currentTimeMillis()),
            lastMorning = if (voice.opening) LocalDateTime.now().toLocalDate().toString() else s.profile.lastMorning
        )
        save(s)
    }

    private fun sample(s: Session) {
        val now = SystemClock.elapsedRealtime()
        if (s.musicPlaying) {
            val delta = (now - s.sampledAt).coerceAtLeast(0)
            s.activeMs += delta
            s.heardMs += delta
        }
        s.sampledAt = now
    }

    private fun record(s: Session, id: String) {
        s.recorded = true
        val previous = s.profile.history[id]
        val updated = s.profile.history + (id to Listen((previous?.count ?: 0) + 1, System.currentTimeMillis()))
        s.profile = s.profile.copy(history = updated.entries.sortedByDescending { it.value.lastAt }.take(100).associate { it.toPair() })
        save(s)
    }

    private fun save(s: Session) {
        preferences.edit().putString(s.key, gson.toJson(s.profile)).apply()
    }

    private val MediaItem.isMusic: Boolean
        get() = !isDjVoice && mediaMetadata.extras?.getBoolean("musicContent") == true

    private fun musicTrack(item: MediaItem?): AudioTrack? = item?.takeIf { it.isMusic }?.toAudioTrack()

    private fun publish() {
        val p = player
        val s = session
        val item = p?.currentMediaItem
        val voice = item?.isDjVoice == true || mix?.isSpeaking == true
        val status = when {
            s == null -> DjStatus.AVAILABLE
            s.awaitingSelection || p == null || (!voice && musicTrack(item) == null) -> DjStatus.PREPARING
            !p.playWhenReady || p.playbackState == Player.STATE_ENDED -> DjStatus.PAUSED
            voice -> DjStatus.SPEAKING
            !s.attachedToMusic && p.playbackState == Player.STATE_BUFFERING -> DjStatus.PREPARING
            else -> DjStatus.MUSIC
        }
        ui.value = DjCardState(status, voice && (p?.isPlaying == true || mix?.isSpeaking == true))
    }
}

internal fun Player.removeDjVoices() {
    for (index in mediaItemCount - 1 downTo 0) {
        if (getMediaItemAt(index).isDjVoice) removeMediaItem(index)
    }
}
