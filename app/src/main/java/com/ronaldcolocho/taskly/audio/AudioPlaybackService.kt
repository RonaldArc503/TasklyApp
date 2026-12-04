package com.ronaldcolocho.taskly.audio

import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import javax.inject.Inject
import javax.inject.Provider
import android.app.PendingIntent
import android.content.Intent
import com.ronaldcolocho.taskly.MainActivity
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*

@AndroidEntryPoint
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
class AudioPlaybackService : MediaSessionService() {

    @Inject lateinit var onlineMusic: OnlineMusicRepository
    @Inject lateinit var dj: MusicDjPlayback
    @Inject lateinit var audioController: Provider<AudioPlayerController>
    private var mediaSession: MediaSession? = null
    private var streamCache: SimpleCache? = null
    private val radioScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        val cache = SimpleCache(java.io.File(cacheDir, "music_streams"),
            LeastRecentlyUsedCacheEvictor(256L * 1024 * 1024), StandaloneDatabaseProvider(this))
        streamCache = cache
        val upstream = DefaultHttpDataSource.Factory().setConnectTimeoutMs(15_000).setReadTimeoutMs(30_000)
        val resolving = DataSource.Factory { MusicStreamDataSource(upstream.createDataSource(), onlineMusic) }
        val cached = CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(resolving)
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        val sourceFactory = DefaultMediaSourceFactory(DefaultDataSource.Factory(this, cached))
        val attributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(sourceFactory)
            .setHandleAudioBecomingNoisy(true)
            .setAudioAttributes(attributes, true)
            .build()

        val related = RelatedPlaybackQueue(player, radioScope, load = { seed ->
            withContext(Dispatchers.IO) {
                onlineMusic.related(seed.url).map { track ->
                    AudioTrack(track.id, track.url, track.name, track.sourceMessageId, track.durationSeconds,
                        track.thumbnailUrl, artist = track.artist, relatedAutoplay = true, sourceChannel = track.sourceChannel,
                        musicContent = seed.musicContent)
                }
            }
        }, onLateContinuation = dj::onLateRadioContinuation)
        player.addListener(related)
        dj.attach(player, radioScope, allowCrossfade = {
            audioController.get().state.value.mode != AudioMode.INDIVIDUAL
        }, onPlayerChanged = { next ->
            next.setAudioAttributes(attributes, true)
            next.setHandleAudioBecomingNoisy(true)
            mediaSession?.setPlayer(DjMediaControls(next, dj))
            related.replacePlayer(next)
        }) {
            ExoPlayer.Builder(this)
                .setMediaSourceFactory(sourceFactory)
                .setAudioAttributes(attributes, false)
                .build()
        }
        
        val openCurrentAudio = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_CURRENT_AUDIO
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        mediaSession = MediaSession.Builder(this, DjMediaControls(player, dj))
            .setSessionActivity(openCurrentAudio)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        dj.detach()
        radioScope.cancel()
        mediaSession?.let { session ->
            val player = session.player
            session.release()
            player.release()
        }
        mediaSession = null
        streamCache?.release()
        streamCache = null
        super.onDestroy()
    }
}

/** The media notification and headset controls navigate songs even when a voice is queued. */
@androidx.annotation.OptIn(markerClass = [androidx.media3.common.util.UnstableApi::class])
internal class DjMediaControls(private val delegate: Player, private val dj: MusicDjPlayback? = null) : ForwardingPlayer(delegate) {
    override fun seekToNext() { if (dj?.advance(play = false) != true && !skipDj(true)) super.seekToNext() }
    override fun seekToNextMediaItem() { if (dj?.advance(play = false) != true && !skipDj(true)) super.seekToNextMediaItem() }
    override fun seekToPrevious() { if (!skipDj(false)) super.seekToPrevious() }
    override fun seekToPreviousMediaItem() { if (!skipDj(false)) super.seekToPreviousMediaItem() }

    private fun skipDj(forward: Boolean): Boolean {
        val index = if (forward) delegate.nextMediaItemIndex else delegate.previousMediaItemIndex
        val acrossVoice = delegate.currentMediaItem?.isDjVoice == true ||
            (index in 0 until delegate.mediaItemCount && delegate.getMediaItemAt(index).isDjVoice)
        if (!acrossVoice) return false
        val repeat = delegate.repeatMode.takeUnless { it == Player.REPEAT_MODE_ONE } ?: Player.REPEAT_MODE_OFF
        val song = delegate.songIndex(delegate.currentMediaItemIndex, forward, repeat)
        if (song >= 0) delegate.seekToDefaultPosition(song)
        else if (forward && repeat == Player.REPEAT_MODE_OFF) {
            if (delegate.currentMediaItem?.isDjVoice == true) delegate.pause()
            delegate.removeDjVoices()
        }
        return true
    }
}
