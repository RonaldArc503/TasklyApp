package com.ronaldcolocho.taskly.ui.screen.music

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.*
import com.ronaldcolocho.taskly.data.music.*
import com.ronaldcolocho.taskly.data.repository.*
import com.ronaldcolocho.taskly.domain.model.LyricsLookup
import com.ronaldcolocho.taskly.domain.model.MediaKind
import com.ronaldcolocho.taskly.domain.model.SongLyrics
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/** Uses local PCM audio and fictional lyrics; never writes to production Firestore. */
@RunWith(AndroidJUnit4::class)
class MusicLyricsDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private fun shell(command: String): String = instrumentation.uiAutomation.executeShellCommand(command).use {
        ParcelFileDescriptor.AutoCloseInputStream(it).use { input -> input.readBytes().toString(Charsets.UTF_8).trim() }
    }

    @Test fun translatedLinesAppearBelowTheOriginalAndFollowPlayback() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW"))
            shell("appops set ${context.packageName} $op allow")
        val position = mutableLongStateOf(0L)
        val english = listOf("Good morning, my friend", "We will meet again tomorrow")
        val spanish = listOf("Buenos días, amigo", "Nos veremos mañana")
        val lyrics = SongLyrics(syncedText = "[00:00]${english[0]}\n[00:10]${english[1]}")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        MusicLyricsPane(
                            lyrics = lyrics,
                            translation = MusicLyricsTranslation.Shown(spanish),
                            positionMs = position.longValue,
                            onSurface = Color.White,
                            secondary = Color.LightGray,
                            accent = Color.Cyan
                        )
                    }
                }
            }
            compose.onNodeWithText(english[0]).assertIsSelected()
            val original = compose.onNodeWithText(english[0]).getUnclippedBoundsInRoot()
            val translated = compose.onNodeWithText(spanish[0]).getUnclippedBoundsInRoot()
            assertTrue(translated.top >= original.bottom)
            compose.runOnIdle { position.longValue = 11_000L }
            compose.onNodeWithText(english[1]).assertIsSelected()
            compose.onNodeWithText(spanish[1]).assertIsDisplayed()
        }
    }

    @Test fun translatesSupportedLanguagesWithTheOnDeviceModel() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("lyricsTranslationLive") == "true")
        val translator = LyricsTranslator(ApplicationProvider.getApplicationContext())
        val lines = listOf("Good morning, my friend. How are you today?", "", "We will meet again tomorrow.")
        runBlocking {
            withTimeout(120_000) {
                assertEquals("en", translator.sourceLanguage(lines.joinToString("\n")))
                assertNull(translator.sourceLanguage("Buenos días, amigo. Espero que estés bien. Nos vemos mañana."))
                assertNull(translator.sourceLanguage("…"))
                val translated = translator.translate("en", lines)
                assertTrue(translated[0].contains("días", ignoreCase = true))
                assertTrue(translated[1].isEmpty())
                assertTrue(translated[2].contains("mañana", ignoreCase = true))
            }
            withTimeout(120_000) {
                val french = "Bonjour mon ami. Nous irons à la plage demain matin."
                assertEquals("fr", translator.sourceLanguage(french))
                assertTrue(translator.translate("fr", listOf(french)).single().contains("playa", ignoreCase = true))
            }
        }
    }

    @Test fun switchesBetweenAnimationAndLyricsAndFollowsSeekAndNextTrack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW"))
            shell("appops set ${context.packageName} $op allow")
        val scale = shell("settings get global animator_duration_scale")
        shell("settings put global animator_duration_scale 0")
        val prefs = context.getSharedPreferences("audio_prefs", Context.MODE_PRIVATE)
        val hadCoverPreference = prefs.contains("player_show_animation_cover")
        val originalCoverPreference = prefs.getBoolean("player_show_animation_cover", true)
        prefs.edit().putBoolean("player_show_animation_cover", true).commit()
        var controller: AudioPlayerController? = null
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                lateinit var lyrics: MusicLyricsViewModel
                lateinit var favorites: MusicPlayerFavoritesViewModel
                val favoriteRepository = PlayerFavoritesTestRepository()
                val favoriteAccount = kotlinx.coroutines.flow.MutableStateFlow<String?>("test-user")
                val showPlaylist = mutableStateOf(false)
                lateinit var media: MediaCacheRepositoryImpl
                val busyCalls = AtomicInteger()
                val persistentBusyCalls = AtomicInteger()
                val rejectedCalls = AtomicInteger()
                val firstCalls = AtomicInteger()
                val missingCalls = AtomicInteger()
                val firstLine = "Nobody told us it would end this way"
                val secondLine = "Walking home beneath the city lights"
                val spanishLine = "El viento lleva mi canción"
                val wav = createSilentWav(context)
                val cover = File(context.cacheDir, "player-cover-fixture.png")
                android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888).apply {
                    eraseColor(android.graphics.Color.rgb(90, 160, 135))
                    cover.outputStream().use { compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                    recycle()
                }
                val first = AudioTrack("lyrics-test-first", wav.toURI().toString(), "Test Song", "", 60,
                    thumbnailUrl = cover.toURI().toString(), artist = "Test Artist")
                val secondCover = File(context.cacheDir, "player-cover-second.png").also { cover.copyTo(it, overwrite = true) }
                val second = first.copy(id = "lyrics-test-second", name = "Second Song", thumbnailUrl = secondCover.toURI().toString())
                val previous = first.copy(id = "queue-test-previous", name = "Previous Song")
                val third = first.copy(id = "queue-test-third", name = "Third Song")
                val queue = listOf(previous, first, second, third)
                scenario.onActivity { activity ->
                    val http = OkHttpClient()
                    media = MediaCacheRepositoryImpl(context, http, OnlineMusicRepository(http))
                    runBlocking(Dispatchers.IO) {
                        queue.forEach { media.cacheLocalFile(it.id, wav, MediaKind.AUDIO) }
                    }
                    controller = AudioPlayerController(context, MusicRepositoryImpl(context, FirebaseFirestore.getInstance(), media),
                        DownloadHistoryRepositoryImpl(context), FirebaseAuth.getInstance(), media, PlayerColorsController(context))
                    val api = OkHttpClient.Builder().addInterceptor { chain ->
                        val title = chain.request().url.queryParameter("track_name").orEmpty()
                        if (title == "Test Song") firstCalls.incrementAndGet()
                        if (title == "Missing Song") {
                            missingCalls.incrementAndGet()
                            return@addInterceptor Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                                .code(404).message("Missing fixture").body("{}".toResponseBody()).build()
                        }
                        if (title == "Rejected Song") {
                            rejectedCalls.incrementAndGet()
                            return@addInterceptor Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                                .code(401).message("Rejected fixture")
                                .body("{}".toResponseBody("application/json".toMediaType())).build()
                        }
                        if ((title == "Busy Song" && busyCalls.incrementAndGet() == 1) ||
                            (title == "Always Busy" && persistentBusyCalls.incrementAndGet() > 0)) {
                            return@addInterceptor Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                                .code(503).message("Busy fixture").header("Retry-After", "1")
                                .body("{}".toResponseBody("application/json".toMediaType())).build()
                        }
                        val lines = when (title) {
                            "Test Song" -> "[00:00]$firstLine\\n[00:10]$secondLine\\n[00:20]Every street still knows your name\\n[00:30]We kept our promises in the rain\\n[00:40]The morning feels so far away\\n[00:50]I remember where we used to go"
                            "Second Song" -> "[00:00]$spanishLine\\n[00:10]Mañana volveremos a caminar junto al mar"
                            "French Song" -> "[00:00]Bonjour mon ami, nous marcherons au bord de la mer\\n[00:10]Je reviendrai demain matin pour te voir"
                            else -> "[00:00]Next song fixture\\n[00:10]Next song continuation"
                        }
                        val body = """{"id":${if (title == "Test Song") 1 else 2},"trackName":"$title","artistName":"Test Artist","duration":60,"syncedLyrics":"$lines","instrumental":${title == "Instrumental Song"}}"""
                        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(body.toResponseBody("application/json".toMediaType())).build()
                    }.build()
                    lyrics = MusicLyricsViewModel(SavedStateHandle(), controller!!,
                        LyricsRepository(api, File(context.cacheDir, "lyrics-ui-${System.nanoTime()}"),
                            sourceOrder = listOf(LyricsSource.LRCLIB)), LyricsTranslator(context))
                    activity.viewModelStore.put("lyrics-ui-test", lyrics)
                    favorites = MusicPlayerFavoritesViewModel(favoriteRepository, favoriteAccount, favoriteAccount.value)
                    activity.viewModelStore.put("favorites-ui-test", favorites)
                    val firestore = FirebaseFirestore.getInstance()
                    val playlist = PlaylistDetailViewModel(
                        SavedStateHandle(mapOf("playlistId" to "sleep-timer-test")),
                        favoriteRepository,
                        SharedMusicPlaylistRepository(firestore),
                        GetCurrentUserIdUseCase(ProfileRepositoryImpl(FirebaseAuth.getInstance(), firestore))
                    )
                    activity.viewModelStore.put("sleep-timer-playlist-test", playlist)
                    controller!!.updatePlaylist(queue)
                    controller!!.playWithQueue(first)
                    activity.setContent {
                        TasklyTheme {
                            if (showPlaylist.value) {
                                MareaPlaylistScreen(controller!!, { showPlaylist.value = false }, viewModel = playlist)
                            } else {
                                MusicPlayerScreen(controller!!, lyricsViewModel = lyrics, favoritesViewModel = favorites)
                            }
                        }
                    }
                }
                compose.waitUntil(15_000) { controller!!.state.value.currentTrack?.id == first.id }
                compose.onNodeWithTag("music_visual_stage").assertExists()
                compose.onNodeWithTag("music_lyrics_translation_toggle").assertDoesNotExist()
                compose.waitUntil(15_000) { controller!!.state.value.nextTrack?.id == second.id }
                compose.onNodeWithTag("music_up_next").assertIsDisplayed().performClick()
                compose.onNodeWithText("Cola de reproducción").assertIsDisplayed()
                compose.onNodeWithText("SONANDO AHORA").assertIsDisplayed()
                compose.onNodeWithText("Previous Song").assertDoesNotExist()
                compose.onNodeWithTag("music_queue_history").performClick()
                compose.onNodeWithText("Previous Song").assertIsDisplayed()
                compose.onNodeWithTag("music_queue_history").performClick()
                compose.runOnIdle { controller!!.seek(5_000) }
                compose.waitUntil(5000) { controller!!.state.value.currentTimeMs >= 5_000 }
                compose.onNodeWithTag("music_queue_shuffle").performClick()
                compose.waitUntil(5000) { controller!!.state.value.nextTrack?.id == third.id }
                val mixed = controller!!.state.value
                assertEquals(listOf(previous.id, first.id, third.id, second.id), mixed.tracks.map(AudioTrack::id))
                assertEquals(first.id, mixed.currentTrack?.id)
                assertTrue(mixed.playing && mixed.currentTimeMs >= 5_000)
                val thirdBounds = compose.onNodeWithText(third.name).getUnclippedBoundsInRoot()
                val secondBounds = compose.onNodeWithText(second.name).getUnclippedBoundsInRoot()
                assertTrue(thirdBounds.top < secondBounds.top)
                instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
                    File(context.getExternalFilesDir(null), "music-queue-layout-test.png").outputStream().use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                compose.onNodeWithTag("music_queue_shuffle").performClick()
                compose.waitUntil(5000) { controller!!.state.value.nextTrack?.id == second.id }
                compose.onNodeWithText("Añadir canciones").performClick()
                compose.onNodeWithText("Añadir canciones").assertIsDisplayed()
                compose.onNodeWithText("Cola de reproducción").assertDoesNotExist()
                compose.onNodeWithContentDescription("Volver").performClick()
                compose.onNodeWithText("Cola de reproducción").assertIsDisplayed()
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                val timer = compose.onNodeWithContentDescription("Temporizador")
                timer.assert(hasStateDescription("Apagado"))
                for ((minutes, label) in listOf(15L to "15 min", 30L to "30 min", 45L to "45 min",
                    60L to "1 h", 120L to "2 h")) {
                    val beforeTap = System.currentTimeMillis()
                    timer.performClick().assert(hasStateDescription(label))
                    val durationMs = minutes * 60_000L
                    assertEquals(durationMs, controller!!.state.value.sleepTimerDurationMs)
                    val deadline = requireNotNull(controller!!.state.value.sleepTimerEndAt)
                    assertTrue(deadline in (beforeTap + durationMs)..(System.currentTimeMillis() + durationMs))
                    compose.onNode(isDialog()).assertDoesNotExist()
                }
                timer.performClick().assert(hasStateDescription("Apagado"))
                assertNull(controller!!.state.value.sleepTimerEndAt)
                assertNull(controller!!.state.value.sleepTimerDurationMs)

                compose.runOnIdle { controller!!.startSleepTimer(29 * 60_000L + 3_000L) }
                timer.assert(hasStateDescription("30 min"))
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasStateDescription("29 min")).fetchSemanticsNodes().isNotEmpty()
                }
                compose.runOnIdle { showPlaylist.value = true }
                timer.assert(hasStateDescription("29 min")).assertIsDisplayed()
                compose.runOnIdle { controller!!.startSleepTimer(28 * 60_000L + 3_000L) }
                compose.waitUntil(5_000) {
                    compose.onAllNodes(hasStateDescription("28 min")).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithContentDescription("Volver").performClick()
                timer.assert(hasStateDescription("28 min")).assertIsDisplayed()
                assertTrue(controller!!.state.value.playing)
                compose.runOnIdle { controller!!.startSleepTimer(1_000L) }
                compose.waitUntil(5_000) {
                    val state = controller!!.state.value
                    state.sleepTimerEndAt == null && !state.playing
                }
                timer.assert(hasStateDescription("Apagado"))
                compose.runOnIdle { controller!!.toggleCurrent() }
                compose.waitUntil(5_000) { controller!!.state.value.playing }

                compose.waitUntil(15_000) { lyrics.state.value.result is LyricsLookup.Found }
                compose.runOnIdle { controller!!.seek(11_000) }
                compose.waitUntil(10_000) { controller!!.state.value.currentTimeMs in 11_000..14_000 }
                compose.onNodeWithTag("music_lyrics_preview").assert(hasText(secondLine)).assertIsDisplayed()
                compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
                    File(context.getExternalFilesDir(null), "music-listening-layout-test.png").outputStream().use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                compose.runOnIdle { controller!!.seek(0) }
                compose.onNodeWithContentDescription("Agregar a lista").performClick()
                compose.onNodeWithTag("playlist_picker_submit").assertExists()
                compose.onNodeWithText("Disponible sin conexión").assertDoesNotExist()
                compose.onNodeWithText("Descargar sin conexión").assertDoesNotExist()
                instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
                    File(context.getExternalFilesDir(null), "music-playlist-picker-test.png").outputStream().use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                compose.waitUntil(5000) { favorites.favorites.value.ready }
                compose.onNodeWithTag("music_favorite_toggle").assertIsOff()
                compose.onNodeWithTag("music_visual_stage").performTouchInput { doubleClick() }
                compose.waitUntil(5000) { favoriteRepository.liked.value.any { it.id == first.id } && favorites.saving.value == null }
                compose.onNodeWithTag("music_favorite_toggle").assertIsOn()
                compose.onNodeWithText("Guardada en favoritas", substring = true).assertExists()
                compose.onNodeWithTag("music_favorite_toggle").performClick()
                compose.waitUntil(5000) { favoriteRepository.liked.value.isEmpty() && favorites.saving.value == null }
                compose.onNodeWithTag("music_favorite_toggle").assertIsOff()
                compose.onNodeWithText("Quitada de favoritas", substring = true).assertExists()
                compose.runOnIdle { favoriteRepository.failNext = true }
                compose.onNodeWithTag("music_favorite_toggle").performClick()
                compose.waitUntil(5000) { favoriteRepository.writes == 3 && favorites.saving.value == null }
                compose.onNodeWithTag("music_favorite_toggle").assertIsOff()
                compose.onNodeWithText("No se pudo actualizar el favorito. Vuelve a intentarlo.").assertExists()
                compose.runOnIdle { favoriteAccount.value = null }
                compose.waitUntil(5000) { favorites.favorites.value.ready && favorites.favorites.value.userId == null }
                compose.onNodeWithTag("music_favorite_toggle").performClick()
                compose.onNodeWithText("Inicia sesión para guardar favoritas.").assertExists()
                org.junit.Assert.assertEquals(3, favoriteRepository.writes)
                compose.runOnIdle { favoriteAccount.value = "test-user" }
                compose.waitUntil(5000) { favorites.favorites.value.ready && favorites.favorites.value.userId == "test-user" }
                compose.onNodeWithTag("music_animation_cover").assertExists()
                compose.onNodeWithContentDescription("Efectos visuales del reproductor").performClick()
                compose.onNodeWithTag("music_animation_cover_toggle").performScrollTo().assertIsOn().performClick().assertIsOff()
                org.junit.Assert.assertFalse(prefs.getBoolean("player_show_animation_cover", true))
                compose.onNodeWithContentDescription("Cerrar").performScrollTo().performClick()
                compose.onNodeWithTag("music_animation_cover").assertDoesNotExist()
                compose.onNodeWithTag("music_visual_stage").assertExists()
                compose.onNodeWithContentDescription("Efectos visuales del reproductor").performClick()
                compose.onNodeWithTag("music_animation_cover_toggle").performScrollTo().assertIsOff()
                compose.onNodeWithContentDescription("Cerrar").performScrollTo().performClick()
                compose.onNodeWithTag("music_lyrics_preview").performClick()
                compose.waitUntil(15_000) { lyrics.state.value.result is LyricsLookup.Found }
                compose.onNodeWithTag("music_lyrics_pane").assertExists()
                compose.onNodeWithTag("music_visual_stage").assertDoesNotExist()
                compose.onNodeWithTag("music_lyrics_toggle").assertIsSelected()
                compose.onNodeWithText(firstLine).assertExists()
                val translatedFirstTrack = if (InstrumentationRegistry.getArguments().getString("lyricsTranslationLive") == "true") {
                    compose.waitUntil(10_000) { lyrics.state.value.translation == MusicLyricsTranslation.Available }
                    val translate = compose.onNodeWithTag("music_lyrics_translation_toggle")
                    val queue = compose.onNodeWithContentDescription("Ver cola de reproducción")
                    assertTrue(translate.getUnclippedBoundsInRoot().right <= queue.getUnclippedBoundsInRoot().left)
                    translate.performClick()
                    compose.waitUntil(15_000) { lyrics.state.value.translation is MusicLyricsTranslation.Shown }
                    (lyrics.state.value.translation as MusicLyricsTranslation.Shown).lines.also { lines ->
                        compose.onNodeWithText(lines.first()).assertExists()
                    }
                } else emptyList()
                compose.onNodeWithTag("synced_lyrics_list").performTouchInput { swipeUp() }
                compose.onNodeWithText("Seguir canción").assertExists().performClick()
                compose.runOnIdle { controller!!.seek(31_000) }
                compose.waitUntil(10_000) { controller!!.state.value.currentTimeMs in 31_000..34_000 }
                compose.onNodeWithText("We kept our promises in the rain").assertIsSelected()
                compose.onRoot().captureToImage().asAndroidBitmap().let { bitmap ->
                    File(context.getExternalFilesDir(null), "lyrics-ui-test.png").outputStream().use {
                        bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
                compose.runOnIdle { controller!!.seek(11_000) }
                compose.waitUntil(10_000) { controller!!.state.value.currentTimeMs in 11_000..14_000 }
                compose.onNodeWithText(secondLine).assertIsSelected()
                translatedFirstTrack.getOrNull(1)?.let { compose.onNodeWithText(it).assertIsDisplayed() }
                compose.runOnIdle {
                    // A catalog refresh must not replace the metadata of the real player queue.
                    controller!!.updatePlaylist(emptyList())
                    controller!!.seek(59_600)
                }
                compose.waitUntil(15_000) {
                    lyrics.state.value.trackId == second.id && lyrics.state.value.result is LyricsLookup.Found
                }
                compose.onNodeWithText(spanishLine).assertExists()
                compose.onNodeWithText("Second Song").assertExists()
                org.junit.Assert.assertEquals(second.thumbnailUrl, controller!!.state.value.currentTrack?.thumbnailUrl)
                compose.onNodeWithText(firstLine).assertDoesNotExist()
                translatedFirstTrack.firstOrNull()?.let { compose.onNodeWithText(it).assertDoesNotExist() }
                compose.onNodeWithTag("music_lyrics_translation_toggle").assertDoesNotExist()
                compose.onNodeWithTag("music_player_music_tab").performClick().assertIsSelected()
                compose.onNodeWithTag("music_visual_stage").assertExists()
                compose.onNodeWithTag("music_lyrics_pane").assertDoesNotExist()
                compose.onNodeWithTag("music_animation_cover").assertDoesNotExist()
                compose.onNodeWithContentDescription("Efectos visuales del reproductor").performClick()
                compose.onNodeWithTag("music_animation_cover_toggle").performScrollTo().performClick().assertIsOn()
                org.junit.Assert.assertTrue(prefs.getBoolean("player_show_animation_cover", false))
                compose.onNodeWithContentDescription("Cerrar").performScrollTo().performClick()
                compose.onNodeWithTag("music_animation_cover").assertExists()

                fun play(track: AudioTrack) = compose.runOnIdle {
                    controller!!.updatePlaylist(listOf(track))
                    controller!!.playWithQueue(track)
                }
                fun assertMusicModeWithoutLyrics() {
                    compose.onNodeWithTag("music_lyrics_toggle").assertIsNotEnabled().assertIsNotSelected()
                    compose.onNodeWithTag("music_player_music_tab").assertIsSelected()
                    compose.onNodeWithTag("music_lyrics_pane").assertDoesNotExist()
                    compose.onNodeWithTag("music_lyrics_preview").assertDoesNotExist()
                    compose.onNodeWithTag("music_visual_stage").assertExists()
                }
                val instrumental = first.copy(id = "lyrics-test-instrumental", name = "Instrumental Song")
                val missing = first.copy(id = "lyrics-test-missing", name = "Missing Song")
                val rejected = first.copy(id = "lyrics-test-rejected", name = "Rejected Song")
                val busy = first.copy(id = "lyrics-test-busy", name = "Busy Song")
                val persistent = first.copy(id = "lyrics-test-always-busy", name = "Always Busy")
                runBlocking(Dispatchers.IO) {
                    listOf(instrumental, missing, rejected, busy, persistent).forEach {
                        media.cacheLocalFile(it.id, wav, MediaKind.AUDIO)
                    }
                }
                compose.onNodeWithTag("music_lyrics_toggle").assertIsEnabled().performClick().assertIsSelected()
                play(instrumental)
                compose.waitUntil(10_000) {
                    lyrics.state.value.trackId == instrumental.id &&
                        (lyrics.state.value.result as? LyricsLookup.Found)?.lyrics?.instrumental == true
                }
                assertMusicModeWithoutLyrics()
                compose.onNodeWithTag("music_lyrics_toggle").performTouchInput { click() }
                compose.runOnIdle { lyrics.setShowing(true) }
                assertMusicModeWithoutLyrics()
                compose.onNodeWithText("Canción instrumental").assertDoesNotExist()

                play(first)
                compose.waitUntil(10_000) { lyrics.state.value.trackId == first.id && lyrics.state.value.readableLyrics != null }
                compose.onNodeWithTag("music_player_music_tab").assertIsSelected()
                compose.onNodeWithTag("music_lyrics_toggle").assertIsEnabled().performClick().assertIsSelected()
                assertEquals(1, firstCalls.get())
                play(missing)
                compose.waitUntil(10_000) { lyrics.state.value.trackId == missing.id && lyrics.state.value.result == LyricsLookup.NotFound }
                assertMusicModeWithoutLyrics()
                compose.onNodeWithText("Letra no disponible").assertDoesNotExist()
                assertEquals(2, missingCalls.get())

                play(rejected)
                compose.waitUntil(10_000) { lyrics.state.value.trackId == rejected.id && lyrics.state.value.result is LyricsLookup.Failed }
                assertMusicModeWithoutLyrics()
                assertEquals(1, rejectedCalls.get())
                play(busy)
                compose.waitUntil(10_000) { lyrics.state.value.trackId == busy.id && lyrics.state.value.result is LyricsLookup.Failed }
                assertMusicModeWithoutLyrics()
                assertEquals(1, busyCalls.get())
                compose.waitUntil(10_000) { lyrics.state.value.trackId == busy.id && lyrics.state.value.result is LyricsLookup.Found }
                compose.onNodeWithTag("music_lyrics_toggle").assertIsEnabled()
                compose.onNodeWithTag("music_player_music_tab").assertIsSelected()
                assertEquals(2, busyCalls.get())
                val channelOnly = first.copy(id = "channel-only-fixture", name = "Channel fixture", artist = "", sourceChannel = "LETRAS4K")
                runBlocking(Dispatchers.IO) { media.cacheLocalFile(channelOnly.id, wav, MediaKind.AUDIO) }
                compose.runOnIdle { controller!!.updatePlaylist(listOf(channelOnly)); controller!!.playWithQueue(channelOnly) }
                compose.waitUntil(10_000) { controller!!.state.value.currentTrack?.id == channelOnly.id }
                compose.onNodeWithText("Canal: LETRAS4K").assertExists()
                compose.onNodeWithTag("music_favorite_toggle").performClick()
                compose.waitUntil(5000) { favoriteRepository.liked.value.any { it.id == channelOnly.id } && favorites.saving.value == null }
                val stored = favoriteRepository.liked.value.single { it.id == channelOnly.id }
                org.junit.Assert.assertEquals("", stored.artist)
                org.junit.Assert.assertEquals("LETRAS4K", stored.sourceChannel)
                if (InstrumentationRegistry.getArguments().getString("lyricsTranslationLive") == "true") {
                    val french = first.copy(id = "lyrics-test-french", name = "French Song")
                    runBlocking(Dispatchers.IO) { media.cacheLocalFile(french.id, wav, MediaKind.AUDIO) }
                    compose.runOnIdle { controller!!.updatePlaylist(listOf(french)); controller!!.playWithQueue(french) }
                    compose.waitUntil(15_000) { lyrics.state.value.translationSource == "fr" }
                    compose.onNodeWithTag("music_lyrics_toggle").performClick()
                    compose.onNodeWithTag("music_lyrics_translation_toggle").assertIsDisplayed()
                }
                if (InstrumentationRegistry.getArguments().getString("musicRadioLive") == "1") {
                    if (lyrics.showing.value) compose.onNodeWithTag("music_player_music_tab").performClick()
                    val radioSeed = first.copy(id = "youtube:DXiXPhvYuNU", url = "https://www.youtube.com/watch?v=DXiXPhvYuNU",
                        name = "Necio", artist = "Romeo Santos", relatedAutoplay = true)
                    runBlocking(Dispatchers.IO) { media.cacheLocalFile(radioSeed.id, wav, MediaKind.AUDIO) }
                    compose.runOnIdle { controller!!.updatePlaylist(listOf(radioSeed)); controller!!.playWithQueue(radioSeed) }
                    compose.waitUntil(15_000) { controller!!.state.value.currentTrack?.id == radioSeed.id && controller!!.state.value.playing }
                    scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
                    val beforeBackground = controller!!.state.value.currentTimeMs
                    compose.waitUntil(30_000) {
                        controller!!.state.value.tracks.size > 1 && !controller!!.state.value.radioLoading &&
                            controller!!.state.value.currentTimeMs > beforeBackground + 400
                    }
                    val radio = controller!!.state.value
                    org.junit.Assert.assertEquals(radioSeed.id, radio.currentTrack?.id)
                    org.junit.Assert.assertTrue(radio.playing)
                    org.junit.Assert.assertTrue(radio.tracks.size in 2..6)
                    org.junit.Assert.assertEquals(radio.tracks.size, radio.tracks.map { it.id }.distinct().size)
                    org.junit.Assert.assertTrue(radio.tracks.all { it.relatedAutoplay && it.playlistId == null })
                    org.junit.Assert.assertTrue(radio.tracks.drop(1).any { it.artist.isNotBlank() })
                    org.junit.Assert.assertFalse(radio.radioLoading)
                    org.junit.Assert.assertNull(radio.radioError)
                    android.util.Log.i("MusicRadioTest", "Radio en servicio con pantalla detenida: ${radio.tracks.size - 1} recomendaciones; reproducción activa")
                    scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
                }
                play(persistent)
                compose.waitUntil(25_000) {
                    lyrics.state.value.trackId == persistent.id && lyrics.state.value.result is LyricsLookup.Failed &&
                        persistentBusyCalls.get() == 3
                }
                assertMusicModeWithoutLyrics()
                compose.runOnIdle { controller!!.stop() }
            }
        } finally {
            instrumentation.runOnMainSync { controller?.stop(); controller?.release() }
            prefs.edit().apply {
                if (hadCoverPreference) putBoolean("player_show_animation_cover", originalCoverPreference)
                else remove("player_show_animation_cover")
            }.commit()
            shell("settings put global animator_duration_scale ${scale.takeIf { it.toFloatOrNull() != null } ?: "1"}")
        }
    }

    @Test fun djHandoffFadesTheSongDetailsAndKeepsMareaAtTheSameSize() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW"))
            shell("appops set ${context.packageName} $op allow")
        val scale = shell("settings get global animator_duration_scale")
        shell("settings put global animator_duration_scale 1")
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val previousEffect = controller.visualEffect.value
        val previousCover = controller.showAnimationCover.value
        val wav = createSilentWav(context)
        val covers = listOf(android.graphics.Color.RED, android.graphics.Color.BLUE).map { color ->
            File.createTempFile("dj-marea-", ".png", context.cacheDir).also { cover ->
                val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                cover.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        val songs = listOf("Tema de entrada", "Tema de relevo").mapIndexed { index, title ->
            AudioTrack("marea-handoff-$index", "https://example.invalid/marea/$index.wav", title, "", 60,
                thumbnailUrl = android.net.Uri.fromFile(covers[index % covers.size]).toString(),
                playlistId = "dj-marea-test", artist = "Artista $index", musicContent = true)
        }
        val firstB = AtomicReference<AudioPlayerState?>()
        var collector: Job? = null
        lateinit var lyrics: MusicLyricsViewModel
        compose.mainClock.autoAdvance = false
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val lyricApi = OkHttpClient.Builder().addInterceptor { chain ->
                        val first = chain.request().url.queryParameter("track_name") == songs[0].name
                        val body = if (first) """{"id":1,"trackName":"Tema de entrada","artistName":"Artista 0","duration":60,"syncedLyrics":"[00:00]Primera línea de prueba\n[00:40]Última línea de prueba"}""" else "{}"
                        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                            .code(if (first) 200 else 404).message("Local fixture")
                            .body(body.toResponseBody("application/json".toMediaType())).build()
                    }.build()
                    lyrics = MusicLyricsViewModel(SavedStateHandle(), controller,
                        LyricsRepository(lyricApi, File(context.cacheDir, "dj-marea-lyrics-${System.nanoTime()}"),
                            sourceOrder = listOf(LyricsSource.LRCLIB)),
                        LyricsTranslator(context))
                    activity.viewModelStore.put("dj-marea-lyrics", lyrics)
                    controller.stop()
                    controller.setTrackResolver { wav }
                    controller.setVisualEffect(PlayerVisualEffect.MAREA)
                    controller.setShowAnimationCover(true)
                    collector = CoroutineScope(Dispatchers.Main.immediate).launch {
                        controller.state.collect { state ->
                            if (state.currentTrack?.id == songs[1].id) firstB.compareAndSet(null, state)
                        }
                    }
                    activity.setContent { TasklyTheme { MusicPlayerScreen(controller, lyricsViewModel = lyrics) } }
                    controller.playDj(songs, songs.first())
                }
                compose.waitUntil(10_000) { controller.djState.value.speaking }
                instrumentation.runOnMainSync { controller.next() }
                compose.waitUntil(10_000) {
                    controller.state.value.currentTrack?.id == songs[0].id && controller.state.value.playing &&
                        controller.djState.value.status == DjStatus.MUSIC
                }
                val stage = compose.onNodeWithTag("music_visual_stage")
                val title = hasAnyAncestor(hasTestTag("music_song_title"))
                compose.mainClock.advanceTimeBy(800)
                compose.waitUntil(10_000) { lyrics.state.value.readableLyrics != null }
                compose.mainClock.advanceTimeBy(400)
                compose.onNode(title and hasText(songs[0].name)).assertIsDisplayed()
                compose.onNodeWithTag("music_animation_cover").assertExists()
                compose.onNodeWithTag("music_lyrics_preview").assertExists()
                val stageBounds = stage.getUnclippedBoundsInRoot()
                instrumentation.runOnMainSync { controller.seek(53_000L) }
                compose.waitUntil(10_000) { controller.state.value.currentTimeMs in 57_000L..59_500L }
                compose.waitUntil(10_000) { firstB.get() != null }
                val handoff = requireNotNull(firstB.get())
                assertEquals(songs[1].artist, handoff.currentTrack?.artist)
                assertNull(handoff.nextTrack)
                assertTrue("First published position was ${handoff.currentTimeMs}", handoff.currentTimeMs >= 3_500L)
                assertTrue(handoff.playing && !handoff.buffering)

                compose.mainClock.advanceTimeBy(145)
                compose.onNode(title and hasText(songs[0].name)).assertExists()
                compose.onNode(title and hasText(songs[1].name)).assertExists()
                compose.onNodeWithText("Preparando audio", substring = true).assertDoesNotExist()
                assertEquals(stageBounds, stage.getUnclippedBoundsInRoot())
                compose.mainClock.advanceTimeBy(650)
                compose.onNodeWithTag("music_lyrics_preview").assertDoesNotExist()
                compose.onNode(title and hasText(songs[0].name)).assertDoesNotExist()
                compose.onNode(title and hasText(songs[1].name)).assertIsDisplayed()
                compose.onNodeWithText(songs[1].artist).assertIsDisplayed()
                compose.onNodeWithTag("music_animation_cover").assertExists()
                assertEquals(stageBounds, stage.getUnclippedBoundsInRoot())
            }
        } finally {
            compose.mainClock.autoAdvance = true
            collector?.cancel()
            instrumentation.runOnMainSync {
                controller.stop()
                controller.setTrackResolver { null }
                controller.setVisualEffect(previousEffect)
                controller.setShowAnimationCover(previousCover)
            }
            covers.forEach { it.delete() }
            wav.delete()
            if (scale == "null") shell("settings delete global animator_duration_scale")
            else shell("settings put global animator_duration_scale $scale")
        }
    }

    private fun createSilentWav(context: Context): File {
        val dataSize = 8000 * 2 * 60
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray()).putInt(36 + dataSize).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(8000).putInt(16000).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(dataSize)
        return File(context.cacheDir, "lyrics-ui-test.wav").apply {
            outputStream().use { it.write(header.array()); it.write(ByteArray(dataSize)) }
        }
    }
}
