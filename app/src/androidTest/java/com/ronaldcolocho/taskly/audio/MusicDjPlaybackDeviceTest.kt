package com.ronaldcolocho.taskly.audio

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.screen.music.PlayerFavoritesTestRepository
import com.ronaldcolocho.taskly.ui.screen.music.playTracks
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicDjPlaybackDeviceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun main(action: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(action)

    private fun await(player: ExoPlayer, message: String, timeoutMs: Long = 10_000L, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        var state = ""
        while (SystemClock.elapsedRealtime() < deadline) {
            var done = false
            main {
                done = condition()
                state = "state=${player.playbackState}, item=${player.currentMediaItem?.mediaId}, error=${player.playerError}"
            }
            if (done) return
            SystemClock.sleep(35)
        }
        fail("$message ($state)")
    }

    private fun fixture(id: String, reference: String) = AudioTrack(
        id, "asset:///dj/$reference", id, "", playlistId = "dj-test", musicContent = true, djThemeKey = "CORRIDOS"
    )

    private fun tone(seconds: Int, frequency: Double): File {
        val sampleRate = 8_000
        val samples = sampleRate * seconds
        val pcm = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(sampleRate).putInt(sampleRate * 2).putShort(2)
            .putShort(16).put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { pcm.putShort((4_000 * sin(2 * PI * frequency * it / sampleRate)).toInt().toShort()) }
        return File.createTempFile("dj-test-tone-", ".wav", context.cacheDir).also { it.writeBytes(pcm.array()) }
    }

    @Test fun introPausesResumesAndSystemNextGoesStraightToTheAnnouncedSong() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        lateinit var player: ExoPlayer
        val first = fixture("first", "dj_001_h.mp3")
        val second = fixture("second", "dj_025_m.mp3")
        lateinit var introId: String
        main {
            assertEquals(280, context.assets.list("dj").orEmpty().count { it.endsWith(".mp3") })
            player = ExoPlayer.Builder(context).build()
            player.volume = 0f
            dj.attach(player, scope, onPlayerChanged = { player = it })
            dj.start(awaitingSelection = true)
            assertEquals(DjStatus.PREPARING, dj.state.value.status)
            val intro = checkNotNull(dj.introFor(first, canInterleave = true))
            assertTrue(intro.isDjVoice)
            introId = intro.mediaId
            player.setMediaItems(listOf(intro, first.toPlaybackMediaItem(), second.toPlaybackMediaItem()))
            player.prepare()
            player.play()
        }
        try {
            await(player, "DJ did not speak before the first song") { dj.state.value.speaking }
            main { player.pause() }
            await(player, "Pausing did not freeze the voice") { dj.state.value.status == DjStatus.PAUSED && !dj.state.value.speaking }
            main { player.play() }
            await(player, "Continuing did not resume the voice") { dj.state.value.speaking }
            main { DjMediaControls(player).seekToNext() }
            await(player, "Next did not jump from the intro to its song") {
                player.currentMediaItem?.mediaId == first.id && player.isPlaying &&
                    (0 until player.mediaItemCount).none { player.getMediaItemAt(it).mediaId == introId }
            }
            main { assertEquals(DjStatus.MUSIC, dj.state.value.status) }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
        }
    }

    @Test fun activationDuringAPlayingSongSpeaksNearTheEndAndStopKeepsMusicPlaying() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        lateinit var player: ExoPlayer
        val first = fixture("first", "dj_025_m.mp3")
        val second = fixture("second", "dj_025_h.mp3")
        main {
            player = ExoPlayer.Builder(context).build()
            player.volume = 0f
            dj.attach(player, scope, onPlayerChanged = { player = it })
            player.setMediaItems(listOf(first.toPlaybackMediaItem(), second.toPlaybackMediaItem()))
            player.prepare()
            player.play()
        }
        try {
            await(player, "First song did not start") { player.isPlaying }
            main {
                dj.start(awaitingSelection = false)
                assertEquals(first.id, player.currentMediaItem?.mediaId)
                assertEquals(DjStatus.MUSIC, dj.state.value.status)
            }
            await(player, "DJ did not speak at the natural transition") { dj.state.value.speaking }
            main { dj.stop() }
            await(player, "Stopping DJ stopped or changed the music") {
                player.currentMediaItem?.mediaId == second.id && player.isPlaying && player.mediaItemCount == 2
            }
            main { assertEquals(DjStatus.AVAILABLE, dj.state.value.status) }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
        }
    }

    @Test fun aCurrentSongStartsWithVoiceDespiteInheritedShuffleAndRepeatAndSpeaksAtItsEnding() {
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val localSong = File(context.cacheDir, "dj-service-source.mp3")
        context.assets.open("dj/dj_025_h.mp3").use { source -> localSong.outputStream().use(source::copyTo) }
        val first = MusicTrack("dj-service-first", "https://example.invalid/first.mp3", "First", durationSeconds = 5)
        val second = MusicTrack("dj-service-second", "https://example.invalid/second.mp3", "Second", durationSeconds = 5)
        fun waitFor(message: String, predicate: () -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 12_000L
            while (SystemClock.elapsedRealtime() < deadline && !predicate()) SystemClock.sleep(25)
            assertTrue("$message: ${controller.djState.value} / ${controller.state.value}", predicate())
        }
        try {
            main {
                controller.stop()
                controller.setTrackResolver { localSong }
                controller.setShuffleMode(true)
                controller.setRepeatMode(AudioRepeatMode.ONE)
                playTracks(controller, listOf(first, second), first, "dj-service-playlist", "Corridos")
            }
            waitFor("Original music must start with its own preferences") {
                controller.state.value.playing && controller.state.value.currentTrack?.id == first.id &&
                    controller.state.value.shuffleModeEnabled && controller.state.value.repeatMode == AudioRepeatMode.ONE
            }
            main { controller.playDjFromCurrent() }
            waitFor("Service must play the local introduction") { controller.djState.value.speaking }
            main {
                assertEquals(listOf(first.id, second.id), controller.state.value.tracks.map { it.id })
                assertEquals(first.id, controller.state.value.currentTrack?.id)
                controller.next()
            }
            waitFor("Normal Next must play the announced song") {
                controller.djState.value.status == DjStatus.MUSIC && controller.state.value.currentTrack?.id == first.id
            }
            waitFor("The first natural transition must have a voice without waiting four songs") {
                controller.djState.value.speaking && controller.state.value.currentTrack?.id == first.id
            }
            waitFor("The announced song must take over") {
                controller.state.value.currentTrack?.id == second.id && controller.state.value.playing
            }
            main { controller.stopDj() }
            waitFor("The original playback options must return") {
                controller.state.value.shuffleModeEnabled && controller.state.value.repeatMode == AudioRepeatMode.ONE &&
                    controller.state.value.currentTrack?.id == second.id
            }
        } finally {
            main {
                controller.stop(); controller.setTrackResolver { null }
                controller.setShuffleMode(false); controller.setRepeatMode(AudioRepeatMode.OFF)
            }
        }
    }

    @Test fun twoQuickSkipsCanSpeakWithoutTheFourSongIntervalAndNextDismissesTheReaction() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        lateinit var player: ExoPlayer
        val tracks = (1..3).map { fixture("song-$it", "dj_025_h.mp3") }
        main {
            player = ExoPlayer.Builder(context).build()
            player.volume = 0f
            dj.attach(player, scope, onPlayerChanged = { player = it })
            dj.start(awaitingSelection = true)
            player.setMediaItems(listOf(checkNotNull(dj.introFor(tracks.first(), true))) + tracks.map { it.toPlaybackMediaItem() })
            player.prepare(); player.play()
        }
        try {
            await(player, "Intro must start") { dj.state.value.speaking }
            main { dj.advance(play = true); player.setPlaybackSpeed(0.25f) }
            await(player, "First music must play") { player.currentMediaItem?.mediaId == tracks[0].id && player.isPlaying }
            SystemClock.sleep(8_100L)
            main { assertTrue(dj.advance(play = true)) }
            await(player, "First skip must play the second song") { player.currentMediaItem?.mediaId == tracks[1].id && player.isPlaying }
            main { assertTrue(dj.advance(play = true)); player.setPlaybackSpeed(1f) }
            await(player, "The second quick skip must introduce the selected song") {
                dj.state.value.speaking && player.currentMediaItem?.mediaId?.matches(Regex("taskly-dj:dj_(19[3-9]|200)_[hm]\\.mp3")) == true
            }
            main { assertTrue(dj.advance(play = true)) }
            await(player, "Next during a reaction must play its target") { player.currentMediaItem?.mediaId == tracks[2].id && player.isPlaying }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
        }
    }

    @Test fun changingStationAndPickingAnUnlabelledSongHaveDifferentIntroductions() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        lateinit var player: ExoPlayer
        val songs = (1..3).map { fixture("choice-$it", "dj_025_h.mp3").copy(djThemeKey = "") }
        val themeChange = Regex("taskly-dj:dj_20[1-7]_[hm]\\.mp3")
        val sourceChange = Regex("taskly-dj:dj_(20[89]|21[0-2])_[hm]\\.mp3")
        main {
            player = ExoPlayer.Builder(context).build()
            player.volume = 0f
            dj.attach(player, scope, onPlayerChanged = { player = it })
        }
        try {
            main {
                dj.startSelection(null, songs[0], listOf(49), "PARTY")
                val first = checkNotNull(dj.introFor(songs[0], true))
                assertTrue(first.mediaId.matches(Regex("taskly-dj:dj_049_[hm]\\.mp3")))
                dj.startSelection(songs[0], songs[1], listOf(114), "CALM")
                assertTrue(checkNotNull(dj.introFor(songs[1], true)).mediaId.matches(themeChange))
                dj.startSelection(songs[1], songs[2], emptyList(), null)
                assertTrue(checkNotNull(dj.introFor(songs[2], true)).mediaId.matches(sourceChange))
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
        }
    }

    @Test fun aLateRadioRecommendationPlaysUnderItsVoiceRatherThanWaitingForIt() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        lateinit var player: ExoPlayer
        val seed = AudioTrack("youtube:aaaaaaaaaaa", "https://www.youtube.com/watch?v=aaaaaaaaaaa", "First", "",
            relatedAutoplay = true, musicContent = true)
        val target = seed.copy(id = "youtube:bbbbbbbbbbb", url = "https://www.youtube.com/watch?v=bbbbbbbbbbb", name = "Next")
        val file = android.net.Uri.parse("asset:///dj/dj_049_h.mp3")
        val nextSource = tone(8, 440.0)
        main {
            player = ExoPlayer.Builder(context).build()
            player.volume = 0f
            val related = RelatedPlaybackQueue(player, scope, load = {
                if (it.id == seed.id) { delay(8_000L); listOf(target) } else emptyList()
            }, mediaItem = { it.toPlaybackMediaItem(android.net.Uri.fromFile(nextSource)) }, onLateContinuation = dj::onLateRadioContinuation)
            player.addListener(related)
            dj.attach(player, scope, onPlayerChanged = { player = it; related.replacePlayer(it) })
            dj.start(awaitingSelection = true)
            player.setMediaItems(listOf(checkNotNull(dj.introFor(seed, true)), seed.toPlaybackMediaItem(file)))
            player.prepare(); player.play()
        }
        try {
            await(player, "The seed must end while radio is still loading") {
                player.currentMediaItem?.mediaId == seed.id && player.playbackState == androidx.media3.common.Player.STATE_ENDED
            }
            await(player, "An arriving recommendation must have its follow-up") {
                dj.state.value.speaking && player.isPlaying && player.currentMediaItem?.mediaId == target.id
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
            nextSource.delete()
        }
    }

    @Test fun musicCrossfadesWithDjAndPreservesItsVoice() = verifyCrossfade(djEnabled = true)

    @Test fun musicCrossfadesWithoutDjAndFollowsTheShuffledQueue() = verifyCrossfade(djEnabled = false)

    private fun verifyCrossfade(djEnabled: Boolean) {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val sources = listOf(tone(9, 220.0), tone(12, 440.0))
        val songs = sources.mapIndexed { index, file ->
            AudioTrack("mix-$index", android.net.Uri.fromFile(file).toString(), "Mix $index", "",
                playlistId = "dj-mix", musicContent = true)
        }
        lateinit var player: ExoPlayer
        lateinit var outgoing: ExoPlayer
        val decks = mutableListOf<ExoPlayer>()
        val baseVolume = if (djEnabled) 0.73f else 1f
        main {
            player = ExoPlayer.Builder(context).build()
            outgoing = player
            player.volume = baseVolume
            dj.attach(player, scope, onPlayerChanged = { player = it }) {
                ExoPlayer.Builder(context).build().also(decks::add)
            }
            val queue = if (djEnabled) songs else listOf(songs[0], songs[0].copy(id = "shuffled-last"), songs[1])
            player.setMediaItems(queue.map { it.toPlaybackMediaItem() }, 0, 0L)
            if (!djEnabled) {
                player.setShuffleOrder(DefaultShuffleOrder(intArrayOf(0, 2, 1), 0L))
                player.shuffleModeEnabled = true
            }
            player.prepare()
            if (djEnabled) dj.start(awaitingSelection = false)
            player.play()
        }
        try {
            lateinit var next: ExoPlayer
            await(player, "The next song was not buffered in advance") {
                val prepared = decks.firstOrNull {
                    it.currentMediaItem?.mediaId == songs[1].id && it.playbackState == Player.STATE_READY
                }
                if (prepared != null) {
                    assertFalse(prepared.playWhenReady)
                    assertEquals(0f, prepared.volume, 0f)
                    assertTrue(player.duration - player.currentPosition > MUSIC_CROSSFADE_MS)
                    next = prepared
                }
                prepared != null
            }
            await(player, "The overlap did not start with 5–5.5 seconds left") {
                if (next.isPlaying && next.volume > 0f) {
                    assertEquals(songs[0].id, player.currentMediaItem?.mediaId)
                    assertTrue(player.isPlaying)
                    assertTrue(player.duration - player.currentPosition in 5_000L..MUSIC_CROSSFADE_MS)
                    true
                } else false
            }
            if (djEnabled) {
                await(player, "The voice did not play during the overlap") {
                    if (dj.state.value.speaking) {
                        assertEquals(songs[0].id, player.currentMediaItem?.mediaId)
                        assertTrue(player.isPlaying && next.isPlaying && next.volume > 0f)
                        assertTrue("Music must be ducked during speech", player.volume + next.volume < 0.2f)
                        assertTrue(decks.any { it.isPlaying && it.currentMediaItem?.isDjVoice == true })
                    }
                    dj.state.value.speaking
                }
            }
            main { player.pause() }
            await(player, "Pausing must stop both music players and the voice") {
                !player.isPlaying && decks.none { it.isPlaying }
            }
            val pausedPosition = player.currentPositionOnMain()
            val pausedIncoming = next.currentPositionOnMain()
            SystemClock.sleep(250L)
            assertTrue(abs(pausedPosition - player.currentPositionOnMain()) <= 50L)
            assertTrue(abs(pausedIncoming - next.currentPositionOnMain()) <= 50L)
            main { player.play() }
            await(player, "The overlap did not resume") { player.isPlaying && next.isPlaying }
            await(player, "The transition did not reach its midpoint") {
                if (next.currentPosition in 2_500L..2_750L) {
                    assertTrue(player.isPlaying && next.isPlaying)
                    val angle = atan2(next.volume, player.volume)
                    assertEquals(PI.toFloat() / 4f, angle, 0.16f)
                    assertTrue("Coincident peaks can clip", player.volume + next.volume <= 1.0001f)
                    assertEquals(djEnabled, decks.any { it.currentMediaItem?.isDjVoice == true } || dj.state.value.status != DjStatus.AVAILABLE)
                    true
                } else false
            }
            var interrupted = false
            var repositioned = false
            val monitor = object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (!isPlaying) interrupted = true
                }

                override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
                    if (old.mediaItem?.mediaId == songs[1].id && old.positionMs != new.positionMs) repositioned = true
                }
            }
            main { next.addListener(monitor) }
            await(player, "The preloaded decoder must take over without a second start") {
                assertTrue("Both music tracks were inaudible during the handoff",
                    (next.isPlaying && next.volume > 0f) || (player.isPlaying && player.volume > 0f))
                player === next && player.currentMediaItem?.mediaId == songs[1].id && player.isPlaying &&
                    player.currentPosition >= 5_800L && player.volume == baseVolume
            }
            main {
                next.removeListener(monitor)
                assertFalse("The incoming decoder stopped during promotion", interrupted)
                assertFalse("The incoming decoder changed position during promotion", repositioned)
                assertFalse("The outgoing player kept playing after promotion", outgoing.isPlaying)
                assertEquals(if (djEnabled) 2 else 3, player.mediaItemCount)
                assertEquals(0, player.previousMediaItemIndex)
                assertEquals(if (djEnabled) -1 else 1, player.nextMediaItemIndex)
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
            sources.forEach { it.delete() }
        }
    }

    private fun ExoPlayer.currentPositionOnMain(): Long {
        var position = 0L
        main { position = currentPosition }
        return position
    }

    @Test fun musicCrossfadesThroughTheMediaSessionWithDjOff() {
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val sources = listOf(tone(8, 220.0), tone(14, 440.0))
        val songs = sources.mapIndexed { index, file ->
            MusicTrack("session-crossfade-$index", file.toURI().toString(), "Crossfade $index")
        }
        fun waitFor(message: String, predicate: () -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 12_000L
            while (SystemClock.elapsedRealtime() < deadline && !predicate()) SystemClock.sleep(25)
            assertTrue("$message: ${controller.state.value}", predicate())
        }
        try {
            main {
                controller.stop()
                controller.setRepeatMode(AudioRepeatMode.OFF)
                controller.setShuffleMode(false)
                controller.setTrackResolver { track -> sources.getOrNull(songs.indexOfFirst { it.id == track.id }) }
                playTracks(controller, songs, songs.first(), "crossfade-service")
            }
            waitFor("The session must start the first song") {
                controller.state.value.let { it.currentTrack?.id == songs[0].id && it.playing }
            }
            waitFor("The session must continue the incoming song past its mixed intro") {
                controller.state.value.currentTrack?.id == songs[1].id
            }
            assertTrue(controller.state.value.currentTimeMs >= 5_000L)
            assertTrue(controller.state.value.playing)
            assertEquals(DjStatus.AVAILABLE, controller.djState.value.status)
            main { controller.toggleCurrent() }
            waitFor("The usual player button must pause music") { !controller.state.value.playing }
            main { controller.seek(1_000L); controller.toggleCurrent() }
            waitFor("Seeking and resuming must retain the selected song") {
                controller.state.value.let { it.currentTrack?.id == songs[1].id && it.playing && it.currentTimeMs in 1_000L..3_000L }
            }
        } finally {
            main { controller.stop(); controller.setTrackResolver { null } }
            sources.forEach { it.delete() }
        }
    }

    @Test fun seekingAndManualTrackChangesCancelTheActiveFade() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val source = tone(12, 440.0)
        val tracks = (1..3).map { number ->
            AudioTrack("manual-$number", source.toURI().toString(), "Song $number", "", musicContent = true)
        }
        lateinit var player: ExoPlayer
        val decks = mutableListOf<ExoPlayer>()
        main {
            player = ExoPlayer.Builder(context).build()
            dj.attach(player, scope, onPlayerChanged = { player = it }) {
                ExoPlayer.Builder(context).build().also(decks::add)
            }
            player.setMediaItems(tracks.map { it.toPlaybackMediaItem() }, 0, 3_000L)
            player.prepare()
            player.play()
        }
        try {
            await(player, "The initial overlap must start") { decks.any { it.isPlaying && it.volume > 0f } }
            main { player.seekTo(2_000L) }
            await(player, "Seeking must stop the incoming player and restore the outgoing gain") {
                player.isPlaying && player.currentMediaItem?.mediaId == tracks[0].id &&
                    player.currentPosition in 2_000L..3_000L && player.volume == 1f && decks.none { it.isPlaying }
            }
            main { player.seekTo(4_000L) }
            await(player, "The overlap must be available again after seeking") { decks.any { it.isPlaying && it.volume > 0f } }
            main { DjMediaControls(player, dj).seekToNextMediaItem() }
            await(player, "Manual Next must select the next song once") {
                player.isPlaying && player.currentMediaItem?.mediaId == tracks[1].id &&
                    player.currentPosition < 1_000L && player.volume == 1f && decks.none { it.isPlaying }
            }
            main { player.seekTo(4_000L) }
            await(player, "The next overlap must start") { decks.any { it.isPlaying && it.volume > 0f } }
            main { DjMediaControls(player, dj).seekToPreviousMediaItem() }
            await(player, "Manual Previous must select the previous song once") {
                player.isPlaying && player.currentMediaItem?.mediaId == tracks[0].id &&
                    player.currentPosition < 1_000L && player.volume == 1f && decks.none { it.isPlaying }
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
            source.delete()
        }
    }

    @Test fun anUnavailableNextSongLeavesTheOutgoingSongAtFullVolumeUntilItsEnd() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val source = tone(8, 220.0)
        val first = AudioTrack("valid", source.toURI().toString(), "Valid", "", musicContent = true)
        val missing = first.copy(id = "missing", url = "${first.url}.missing")
        lateinit var player: ExoPlayer
        val decks = mutableListOf<ExoPlayer>()
        main {
            player = ExoPlayer.Builder(context).build()
            dj.attach(player, scope, onPlayerChanged = { player = it }) {
                ExoPlayer.Builder(context).build().also(decks::add)
            }
            player.setMediaItems(listOf(first.toPlaybackMediaItem(), missing.toPlaybackMediaItem()))
            player.prepare()
            player.play()
        }
        try {
            await(player, "An unavailable next song interrupted or faded the current song") {
                if (player.currentMediaItem?.mediaId == first.id) {
                    assertEquals(1f, player.volume, 0f)
                    assertTrue(decks.none { it.isPlaying })
                    player.isPlaying && player.currentPosition >= 7_800L
                } else false
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
            source.delete()
        }
    }

    @Test fun aMidSongAnnouncementKeepsTheCurrentSongPlayingAndRestoresItsVolume() {
        val dj = MusicDjPlayback(context, FirebaseAuth.getInstance(), PlayerFavoritesTestRepository())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        val source = tone(135, 220.0)
        val song = AudioTrack("long-song", android.net.Uri.fromFile(source).toString(), "Long song", "", musicContent = true)
        lateinit var player: ExoPlayer
        main {
            player = ExoPlayer.Builder(context).build()
            dj.attach(player, scope, onPlayerChanged = { player = it })
            player.setMediaItem(song.toPlaybackMediaItem())
            player.prepare()
            dj.start(awaitingSelection = false)
            player.play()
        }
        try {
            var before = 0L
            await(player, "DJ did not speak over the middle of a song", timeoutMs = 112_000L) {
                if (!dj.state.value.speaking) false else {
                    assertTrue(player.isPlaying)
                    assertEquals(song.id, player.currentMediaItem?.mediaId)
                    assertTrue(player.currentPosition in 54_000L..107_000L)
                    assertTrue(player.volume < 0.2f)
                    before = player.currentPosition
                    true
                }
            }
            await(player, "The same song must continue at full volume") {
                player.currentMediaItem?.mediaId == song.id && player.currentPosition > before &&
                    player.isPlaying && player.volume == 1f && !dj.state.value.speaking
            }
        } finally {
            main { dj.detach(); scope.cancel(); player.release() }
            source.delete()
        }
    }
}
