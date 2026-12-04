package com.ronaldcolocho.taskly.audio

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.data.music.OnlineMusicRepository
import com.ronaldcolocho.taskly.data.repository.DownloadHistoryRepositoryImpl
import com.ronaldcolocho.taskly.data.repository.ProfileRepositoryImpl
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.ui.screen.music.PlaylistDetailViewModel
import com.ronaldcolocho.taskly.ui.screen.music.MusicDiscoverScreen
import com.ronaldcolocho.taskly.ui.screen.music.MusicDiscoverViewModel
import com.ronaldcolocho.taskly.ui.screen.music.MareaPlaylistScreen
import com.ronaldcolocho.taskly.ui.screen.music.MusicLibraryViewModel
import com.ronaldcolocho.taskly.ui.screen.music.MusicPlaylistActionsViewModel
import com.ronaldcolocho.taskly.ui.screen.music.MusicScreen
import com.ronaldcolocho.taskly.ui.screen.music.MusicSection
import com.ronaldcolocho.taskly.ui.screen.music.MusicViewModel
import com.ronaldcolocho.taskly.ui.screen.music.MusicPlayerAddToPlaylist
import com.ronaldcolocho.taskly.ui.screen.music.MusicTrackActionsViewModel
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import com.ronaldcolocho.taskly.data.repository.MusicRepositoryImpl
import com.ronaldcolocho.taskly.data.repository.SharedMusicPlaylistRepository
import com.ronaldcolocho.taskly.data.repository.YoutubeMusicPlaylistCopyRepository
import com.ronaldcolocho.taskly.data.repository.trackDocumentId
import com.ronaldcolocho.taskly.domain.model.MusicPlaylistLink
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicPlaylistCoverColor
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.media.MediaDownloadManager
import com.ronaldcolocho.taskly.media.MusicDownloadStore
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import okhttp3.OkHttpClient
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Requires only local Auth (9098) and Firestore (8088) emulators, project demo-taskly-music. */
@RunWith(AndroidJUnit4::class)
class MusicPlaylistRepositoryDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun collageKeepsItsCoversOfflineAndReplacesOnlyMissingArtwork() = runBlocking {
        withTimeout(60_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val host = InstrumentationRegistry.getArguments().getString("musicEmulatorHost") ?: "10.0.2.2"
            require(host in setOf("10.0.2.2", "127.0.0.1"))
            val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setProjectId("demo-taskly-music").setApplicationId("1:123:android:music-test")
                .setApiKey("fake-api-key").build(), "collage-${System.nanoTime()}")
            val viewModels = ViewModelStore()
            try {
                val auth = FirebaseAuth.getInstance(app).apply { useEmulator(host, 9098) }
                val uid = auth.signInAnonymously().await().user!!.uid
                val db = FirebaseFirestore.getInstance(app).apply { useEmulator(host, 8088) }
                val cache = MusicPlaylistDownloadsTest.FakeCache(context)
                val repository = MusicRepositoryImpl(context, db, cache)
                val id = repository.createPlaylist(uid, "Collage de prueba").getOrThrow()
                val viewModel = withContext(Dispatchers.Main.immediate) {
                    MusicViewModel(repository, GetCurrentUserIdUseCase(ProfileRepositoryImpl(auth, db)))
                        .also { viewModels.put("collage", it) }
                }
                val covers = (1..4).map { "https://example.invalid/cover-$it.png" }
                val thumbnails = listOf("", covers[0], covers[0], covers[1], covers[2], covers[3])
                val tracks = thumbnails.mapIndexed { index, cover ->
                    MusicTrack("collage-$index", "https://example.invalid/track-$index", "Tema $index", thumbnailUrl = cover)
                }
                for (track in tracks.dropLast(1)) repository.addTrackToPlaylist(uid, id, track).getOrThrow()
                suspend fun playlistWithTrackCount(count: Int) = repository.observePlaylists(uid).first { lists ->
                    lists.any { it.id == id && it.songCount == count }
                }.single { it.id == id }
                suspend fun collageWithTrackCount(count: Int): List<String> {
                    val playlist = playlistWithTrackCount(count)
                    return withContext(Dispatchers.Main.immediate) { viewModel.playlistCollage(playlist).first() }
                }
                assertTrue(collageWithTrackCount(5).isEmpty())
                repository.addTrackToPlaylist(uid, id, tracks.last()).getOrThrow()
                assertEquals(covers, collageWithTrackCount(6))

                val cachedPlaylist = playlistWithTrackCount(6)
                db.disableNetwork().await()
                try {
                    val reopenedRepository = MusicRepositoryImpl(context, db, cache)
                    assertEquals(covers, reopenedRepository.loadPlaylistCollage(uid, cachedPlaylist))
                } finally {
                    db.enableNetwork().await()
                }

                val newCover = "https://example.invalid/cover-0.png"
                val extra = tracks.last().copy(id = "collage-extra", thumbnailUrl = newCover)
                repository.addTrackToPlaylist(uid, id, extra).getOrThrow()
                assertEquals(covers, collageWithTrackCount(7))
                repository.removeTrackFromPlaylist(uid, id, tracks.last().id).getOrThrow()
                assertEquals(covers.take(3) + newCover, collageWithTrackCount(6))
                repository.removeTrackFromPlaylist(uid, id, extra.id).getOrThrow()
                assertTrue(collageWithTrackCount(5).isEmpty())
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) { viewModels.clear() }
                app.delete()
            }
        }
    }

    @Test fun youtubeCopyPreservesCoverAndOrderAndReopensTheEditedCopy() = runBlocking {
        withTimeout(60_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val host = InstrumentationRegistry.getArguments().getString("musicEmulatorHost") ?: "10.0.2.2"
            require(host in setOf("10.0.2.2", "127.0.0.1"))
            val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                .setProjectId("demo-taskly-music").setApplicationId("1:123:android:music-test")
                .setApiKey("fake-api-key").build(), "youtube-copy-${System.nanoTime()}")
            try {
                val auth = FirebaseAuth.getInstance(app).apply { useEmulator(host, 9098) }
                val uid = auth.createUserWithEmailAndPassword("copy-${System.nanoTime()}@example.test", "test-password")
                    .await().user!!.uid
                val db = FirebaseFirestore.getInstance(app).apply { useEmulator(host, 8088) }
                val music = MusicRepositoryImpl(context, db, MusicPlaylistDownloadsTest.FakeCache(context))
                val copies = YoutubeMusicPlaylistCopyRepository(db)
                val original = MusicMoodCollection("VLPL_test_copy", "Lista de YouTube Music", "YouTube Music",
                    "https://example.invalid/poster.jpg")
                val tracks = listOf(MusicTrack("youtube:4jA-_g_iSY0", "https://www.youtube.com/watch?v=4jA-_g_iSY0", "Primera"),
                    MusicTrack("youtube:LsTTClOD8AE", "https://www.youtube.com/watch?v=LsTTClOD8AE", "Segunda"))
                val id = copies.save(uid, original, tracks)
                assertEquals(id, copies.observeCopy(uid, original.browseId).first { it != null })
                val saved = music.observePlaylists(uid).first { it.isNotEmpty() }.single()
                assertTrue(saved.editable && saved.isYoutubeCopy)
                assertEquals(original.thumbnailUrl, saved.coverUrl)
                assertEquals(tracks.map { it.id }, music.observePlaylistTracks(uid, id).first { it.size == 2 }.map { it.id })
                val added = MusicTrack("youtube:DXiXPhvYuNU", "https://www.youtube.com/watch?v=DXiXPhvYuNU", "Agregada")
                music.addTrackToPlaylist(uid, id, added).getOrThrow()
                assertEquals(id, copies.save(uid, original, tracks))
                assertEquals((tracks + added).map { it.id }, music.observePlaylistTracks(uid, id).first { it.size == 3 }.map { it.id })
            } finally {
                app.delete()
            }
        }
    }

    @Test fun shareSaveAndLiveChangesNeverMutateTheOriginalOrDuplicateTracks() = runBlocking {
        withTimeout(90_000) {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val host = InstrumentationRegistry.getArguments().getString("musicEmulatorHost") ?: "10.0.2.2"
            require(host in setOf("10.0.2.2", "127.0.0.1"))
            val viewModels = ViewModelStore()
            val clients = (1..2).map { index ->
                val app = FirebaseApp.initializeApp(context, FirebaseOptions.Builder()
                    .setProjectId("demo-taskly-music").setApplicationId("1:123:android:music-test")
                    .setApiKey("fake-api-key").build(), "music-$index-${System.nanoTime()}")
                val auth = FirebaseAuth.getInstance(app).apply { useEmulator(host, 9098) }
                val uid = auth.createUserWithEmailAndPassword("music-${System.nanoTime()}@example.test", "test-password").await().user!!.uid
                val db = FirebaseFirestore.getInstance(app).apply {
                    firestoreSettings = FirebaseFirestoreSettings.Builder().setPersistenceEnabled(false).build()
                    useEmulator(host, 8088)
                }
                Triple(app, uid, db)
            }
            try {
                val (aliceApp, alice, aliceDb) = clients[0]
                val (_, bob, bobDb) = clients[1]
                val cache = MusicPlaylistDownloadsTest.FakeCache(context)
                val owner = MusicRepositoryImpl(context, aliceDb, cache)
                val reader = MusicRepositoryImpl(context, bobDb, cache)
                val id = owner.createPlaylist(alice, "Compartida").getOrThrow()
                val song = MusicTrack("song/with/slashes", "https://example.invalid/audio", "Canción")
                assertFalse(owner.observePlaylistContainsTrack(alice, id, song.id).first())
                coroutineScope {
                    List(2) { async { owner.addTrackToPlaylist(alice, id, song).getOrThrow() } }.awaitAll()
                }
                assertTrue(owner.observePlaylistContainsTrack(alice, id, song.id).first { it })
                val first = owner.observePlaylistTracks(alice, id).first { it.size == 1 }.single()
                owner.addTrackToPlaylist(alice, id, song.copy(name = "Duplicate", position = 900)).getOrThrow()
                val unchanged = owner.observePlaylistTracks(alice, id).first { it.size == 1 }.single()
                assertEquals(first, unchanged)
                val list = owner.observePlaylists(alice).first { it.isNotEmpty() }.single()
                assertEquals(1, list.songCount)
                val otherList = owner.createPlaylist(alice, "Para después").getOrThrow()
                val thirdList = owner.createPlaylist(alice, "En el camino").getOrThrow()
                val auth = FirebaseAuth.getInstance(aliceApp)
                val history = DownloadHistoryRepositoryImpl(context)
                val downloads = MediaDownloadManager(cache, MusicDownloadStore(context), history, context)
                val actions = withContext(Dispatchers.Main.immediate) {
                    MusicTrackActionsViewModel(auth, owner, downloads)
                        .also { viewModels.put("track-actions", it) }
                }
                checkPickerFromPlayerButton(song, actions)
                checkPinnedFavorites(owner, auth, aliceDb, cache, downloads, history, actions, viewModels, song)
                if (InstrumentationRegistry.getArguments().getString("playlistDiscoverLive") == "1") {
                    val controller = AudioPlayerController(context, owner, history, auth, cache, PlayerColorsController(context))
                    val discover = withContext(Dispatchers.Main.immediate) {
                        MusicDiscoverViewModel(SavedStateHandle(), OnlineMusicRepository(OkHttpClient()),
                            owner, auth, downloads, cache, context).also { viewModels.put("discover", it) }
                    }
                    try {
                        val savedTrack = checkPickerFromDiscover(controller, discover, actions)
                        assertTrue(owner.observePlaylistContainsTrack(alice, otherList, savedTrack).first { it })
                        owner.removeTrackFromPlaylist(alice, otherList, savedTrack).getOrThrow()
                    }
                    finally { withContext(NonCancellable + Dispatchers.Main.immediate) { controller.release() } }
                }
                val created = owner.observePlaylists(alice).first { it.size == 5 }.associateBy { it.name }
                val withSong = created.getValue("Para correr")
                val empty = created.getValue("Sin canción")
                assertEquals(MusicPlaylistCoverColor.TEAL, withSong.coverColor)
                assertEquals(MusicPlaylistCoverColor.AMBER, empty.coverColor)
                assertEquals(1, withSong.songCount)
                assertEquals(0, empty.songCount)
                for (playlistId in listOf(otherList, thirdList, withSong.id)) {
                    assertEquals(song.id, owner.observePlaylistTracks(alice, playlistId).first { it.isNotEmpty() }.single().id)
                    owner.deletePlaylist(alice, playlistId).getOrThrow()
                }
                assertFalse(owner.observePlaylistContainsTrack(alice, empty.id, song.id).first())
                owner.deletePlaylist(alice, empty.id).getOrThrow()
                val sharing = SharedMusicPlaylistRepository(aliceDb)
                val links = coroutineScope { listOf(async { sharing.share(alice, list) }, async { sharing.share(alice, list) }).awaitAll() }
                assertEquals(links[0], links[1])
                val token = MusicPlaylistLink.parse(links[0])!!
                val receiving = SharedMusicPlaylistRepository(bobDb)
                val preview = receiving.observe(token).first { it != null }!!
                val savedIds = coroutineScope { listOf(async { receiving.save(bob, preview) }, async { receiving.save(bob, preview) }).awaitAll() }
                assertEquals(savedIds[0], savedIds[1])
                assertEquals(1, reader.observePlaylists(bob).first { it.isNotEmpty() }.size)
                assertEquals(song.id, reader.observePlaylistTracks(bob, savedIds[0]).first { it.isNotEmpty() }.single().id)
                assertTrue(reader.observePlaylists(bob).first { it.isNotEmpty() }.single().editable)
                reader.addTrackToPlaylist(bob, savedIds[0], song).getOrThrow()
                assertEquals(1, reader.observePlaylistTracks(bob, savedIds[0]).first { it.isNotEmpty() }.size)
                reader.addTrackToPlaylist(bob, savedIds[0], song.copy(id = "my-song")).getOrThrow()
                reader.renamePlaylist(bob, savedIds[0], "Mi copia").getOrThrow()
                receiving.save(bob, preview)
                assertEquals(2, reader.observePlaylistTracks(bob, savedIds[0]).first { it.size == 2 }.size)
                assertTrue(reader.addTrackToPlaylist(alice, id, song.copy(id = "attack")).isFailure)
                owner.addTrackToPlaylist(alice, id, song.copy(id = "second")).getOrThrow()
                assertEquals(2, reader.observePlaylistTracks(bob, savedIds[0]).first { it.size == 2 }.size)
                owner.renamePlaylist(alice, id, "Nuevo nombre").getOrThrow()
                assertEquals(2, reader.observePlaylists(bob).first { it.singleOrNull()?.name == "Mi copia" }.single().songCount)
                assertEquals(setOf(song.id, "my-song"), reader.observePlaylistTracks(bob, savedIds[0]).first { it.size == 2 }.map { it.id }.toSet())
                reader.deletePlaylist(bob, savedIds[0]).getOrThrow()
                assertEquals(2, owner.observePlaylistTracks(alice, id).first { it.size == 2 }.size)
                val source = aliceDb.collection("users").document(alice).collection("playlists").document(id)
                (0 until 501).chunked(250).forEach { chunk ->
                    val batch = aliceDb.batch()
                    chunk.forEach { index -> batch.set(source.collection("tracks").document(trackDocumentId("large/$index")),
                        mapOf("mediaId" to "large/$index", "url" to "https://example.invalid/$index", "name" to "Track $index", "position" to index)) }
                    batch.commit().await()
                }
                val target = bobDb.collection("users").document(bob).collection("playlists").document(savedIds[0])
                target.set(mapOf("userId" to bob, "name" to "Referencia antigua", "shareId" to token,
                    "sharedOwnerId" to alice, "sharedPlaylistId" to id, "createdAt" to System.currentTimeMillis(),
                    "updatedAt" to System.currentTimeMillis(), "copyInProgress" to true, "copyAttempt" to "interrupted")).await()
                target.collection("tracks").document(trackDocumentId("stale")).set(mapOf("mediaId" to "stale")).await()
                assertEquals("Named reader authentication must remain available", bob, FirebaseAuth.getInstance(clients[1].first).currentUser?.uid)
                assertEquals(1, bobDb.collection("users").document(bob).collection("playlists")
                    .orderBy("updatedAt").get(com.google.firebase.firestore.Source.SERVER).await().size())
                assertTrue(bobDb.document(source.path).get(com.google.firebase.firestore.Source.SERVER).await().exists())
                assertEquals(1, withTimeout(5_000) { reader.observePlaylists(bob).first { it.isNotEmpty() }.size })
                val detail = withContext(Dispatchers.Main.immediate) {
                    PlaylistDetailViewModel(SavedStateHandle(mapOf("playlistId" to savedIds[0])), reader, receiving,
                        GetCurrentUserIdUseCase(ProfileRepositoryImpl(FirebaseAuth.getInstance(clients[1].first), bobDb)))
                        .also { viewModels.put("legacy-copy", it) }
                }
                // Opening an old saved reference repairs it in the same library slot.
                try { withTimeout(15_000) { detail.selectedPlaylist.first { it?.editable == true } } }
                catch (error: TimeoutCancellationException) {
                    throw AssertionError("Migration did not finish: playlists=${detail.playlists.value}, saving=${detail.saving.value}, error=${detail.error.value}", error)
                }
                assertEquals(savedIds[0], detail.selectedPlaylistId)
                val largeCopy = reader.observePlaylistTracks(bob, savedIds[0]).first { it.size == 503 }
                assertEquals(503, largeCopy.map { it.id }.distinct().size)
                assertFalse(largeCopy.any { it.id == "stale" })
                assertTrue(reader.observePlaylists(bob).first { it.isNotEmpty() }.single().editable)
                source.delete().await()
                receiving.save(bob, preview)
                assertEquals(503, detail.tracks.first { it.size == 503 }.size)
                withContext(Dispatchers.Main.immediate) { detail.addTrack(song.copy(id = "copy-only-after-source-deleted")) }
                assertEquals(504, detail.tracks.first { it.size == 504 }.size)
                assertEquals(1, reader.observePlaylists(bob).first { it.singleOrNull()?.songCount == 504 }.size)
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) { viewModels.clear() }
                clients.forEach { (app, _, db) -> db.terminate().await(); app.delete() }
            }
        }
    }

    private fun checkPickerFromPlayerButton(song: MusicTrack, actions: MusicTrackActionsViewModel) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW")) {
            instrumentation.uiAutomation.executeShellCommand("appops set ${context.packageName} $op allow").close()
        }
        val added = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ya contiene la canción")
        val existing = hasText("Compartida") and added
        val available = hasText("Para después")
        val third = hasText("En el camino")
        val submit = compose.onNodeWithTag("playlist_picker_submit")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                TasklyTheme { MusicPlayerAddToPlaylist(song, actions, Color.White) }
            } }
            fun openPicker() {
                compose.onNodeWithContentDescription("Agregar a lista").performClick()
                submit.assertExists()
            }
            openPicker()
            compose.waitUntil(10_000) {
                compose.onAllNodes(existing).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodes(available and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(existing).assertIsNotEnabled()
            submit.assertIsNotEnabled()
            compose.onNode(available).performClick().assertIsOn()
            compose.onNode(third).performClick().assertIsOn()
            submit.assert(hasText("Agregar a 2 listas"))
            capturePicker("playlist-picker-existing.png")
            val submitTop = submit.getUnclippedBoundsInRoot().top
            compose.mainClock.autoAdvance = false
            try {
                submit.performClick()
                compose.waitUntil(10_000) {
                    compose.mainClock.advanceTimeByFrame()
                    compose.onAllNodesWithTag("playlist_picker_submit").fetchSemanticsNodes().isNotEmpty() &&
                        submit.getUnclippedBoundsInRoot().top > submitTop
                }
            } finally {
                compose.mainClock.autoAdvance = true
            }
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("playlist_picker_submit").fetchSemanticsNodes().isEmpty()
            }
            openPicker()
            compose.waitUntil(10_000) {
                compose.onAllNodes(available and added).fetchSemanticsNodes().isNotEmpty() &&
                    compose.onAllNodes(third and added).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(available and added).assertIsNotEnabled()
            compose.onNode(third and added).assertIsNotEnabled()
            fun enterNewPlaylist(name: String, color: String) {
                compose.onNodeWithText("Nueva lista").performClick()
                submit.assertIsNotEnabled()
                val form = compose.onNodeWithTag("playlist_picker_form")
                form.performScrollToNode(hasContentDescription(color))
                compose.onNodeWithContentDescription(color).performClick()
                compose.onNodeWithContentDescription(color).assertIsSelected()
                form.performScrollToNode(hasTestTag("playlist_picker_name"))
                val field = compose.onNodeWithTag("playlist_picker_name")
                field.performTextInput(name)
                compose.onNodeWithText("${name.length}/40").assertExists()
                field.performImeAction()
            }
            enterNewPlaylist("Para correr", "Turquesa")
            compose.onNodeWithTag("playlist_picker_include").assertIsOn()
            submit.assert(hasText("Crear lista y agregar"))
            capturePicker("playlist-picker-new.png")
            submit.performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Para correr") and added).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(hasText("Para correr") and added).assertIsNotEnabled()
            enterNewPlaylist("Sin canción", "Ámbar")
            compose.onNodeWithTag("playlist_picker_include").performClick().assertIsOff()
            submit.assert(hasText("Crear lista")).performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodes(hasText("Sin canción") and isEnabled()).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }

    private fun capturePicker(name: String) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (InstrumentationRegistry.getArguments().getString("capturePlaylistPicker") != "1") return
        val directory = instrumentation.targetContext.getExternalFilesDir(null)
        val screenshot = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(directory, name).outputStream().use { screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        screenshot.recycle()
    }

    private suspend fun checkPinnedFavorites(
        music: MusicRepositoryImpl, auth: FirebaseAuth, db: FirebaseFirestore,
        cache: MusicPlaylistDownloadsTest.FakeCache, downloads: MediaDownloadManager,
        history: DownloadHistoryRepositoryImpl, trackActions: MusicTrackActionsViewModel,
        viewModels: ViewModelStore, unrelated: MusicTrack
    ) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        fun shell(command: String): String = android.os.ParcelFileDescriptor.AutoCloseInputStream(
            instrumentation.uiAutomation.executeShellCommand(command)
        ).bufferedReader().use { it.readText().trim() }
        val uid = requireNotNull(auth.currentUser?.uid)
        val shared = SharedMusicPlaylistRepository(db)
        val userId = GetCurrentUserIdUseCase(ProfileRepositoryImpl(auth, db))
        val id = MusicPlaylist.FAVORITES_ID
        val wav = File(context.cacheDir, "playlist-favorites-fixture.wav")
        val audioBytes = 8_000 * 2 * 20
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(36 + audioBytes).put("WAVEfmt ".toByteArray())
            .putInt(16).putShort(1).putShort(1).putInt(8_000).putInt(16_000)
            .putShort(2).putShort(16).put("data".toByteArray()).putInt(audioBytes)
        wav.outputStream().use { it.write(header.array()); it.write(ByteArray(audioBytes)) }
        val first = MusicTrack("favorite-one", android.net.Uri.fromFile(wav).toString(), "Favorita uno", durationSeconds = 20)
        val second = first.copy(id = "favorite-two", name = "Favorita dos")
        music.setFavorite(uid, first, true).getOrThrow()
        music.setFavorite(uid, second, true).getOrThrow()
        val controller = withContext(Dispatchers.Main.immediate) {
            AudioPlayerController(context, music, history, auth, cache, PlayerColorsController(context))
        }
        val animationScale = shell("settings get global animator_duration_scale")
        shell("settings put global animator_duration_scale 0")
        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    val browsing = MusicViewModel(music, userId).also { viewModels.put("favorites-browse", it) }
                    val detail = PlaylistDetailViewModel(SavedStateHandle(mapOf("playlistId" to id)),
                        music, shared, userId).also { viewModels.put("favorites-detail", it) }
                    val library = MusicLibraryViewModel(context, auth, music, cache, history, downloads)
                        .also { viewModels.put("favorites-library", it) }
                    val playlistActions = MusicPlaylistActionsViewModel(auth, music, shared, downloads)
                        .also { viewModels.put("favorites-actions", it) }
                    activity.setContent {
                        var open by remember { mutableStateOf(false) }
                        TasklyTheme {
                            if (open) MareaPlaylistScreen(controller, { open = false }, viewModel = detail,
                                libraryViewModel = library, trackActions = trackActions, playlistActions = playlistActions)
                            else MusicScreen(controller, MusicSection.PLAYLISTS, {}, {},
                                onOpenPlaylist = { assertEquals(id, it); open = true },
                                viewModel = browsing, libraryViewModel = library,
                                trackActions = trackActions, playlistActions = playlistActions)
                        }
                    }
                }
                val favorites = compose.onNodeWithText("Favoritos")
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithText("Para después").fetchSemanticsNodes().isNotEmpty() &&
                        compose.onAllNodes(hasText("Favoritos") and hasText("2 temas")).fetchSemanticsNodes().isNotEmpty()
                }
                compose.onNodeWithText("Z-A").performClick()
                compose.onNodeWithContentDescription("Lista fija").assertExists()
                val pinnedBounds = favorites.getUnclippedBoundsInRoot()
                val personalBounds = compose.onNodeWithText("Para después").getUnclippedBoundsInRoot()
                assertTrue(pinnedBounds.top < personalBounds.top || pinnedBounds.left < personalBounds.left)
                favorites.performClick()
                compose.waitUntil(10_000) { compose.onAllNodesWithText(first.name).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText(second.name).assertExists()
                compose.onNodeWithText(unrelated.name).assertDoesNotExist()
                compose.onNodeWithText("Agregar canciones").assertDoesNotExist()
                compose.onNodeWithContentDescription("Opciones de lista").assertDoesNotExist()
                compose.onNodeWithText("Reproducir").performClick()
                compose.waitUntil(10_000) { controller.state.value.playing && controller.state.value.currentTimeMs > 0 }
                assertEquals(setOf(first.id, second.id), controller.state.value.tracks.map { it.id }.toSet())
                assertTrue(controller.state.value.tracks.all { it.playlistId == id && !it.relatedAutoplay })
                val firstOptions = "Opciones de ${first.name}"
                compose.onNodeWithContentDescription(firstOptions).performClick()
                compose.onNodeWithText("Quitar de favoritas").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithContentDescription(firstOptions).fetchSemanticsNodes().isEmpty()
                }
                compose.onNodeWithText(second.name).assertExists()
                compose.onNodeWithContentDescription("Volver").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodes(hasText("Favoritos") and hasText("1 tema")).fetchSemanticsNodes().isNotEmpty()
                }
            }
        } finally {
            withContext(NonCancellable + Dispatchers.Main.immediate) { controller.stop(); controller.release() }
            if (animationScale.toFloatOrNull() != null) shell("settings put global animator_duration_scale $animationScale")
            else shell("settings delete global animator_duration_scale")
            wav.delete()
        }
    }

    private fun checkPickerFromDiscover(
        controller: AudioPlayerController, discover: MusicDiscoverViewModel, actions: MusicTrackActionsViewModel
    ): String {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme { MusicDiscoverScreen(controller, {}, viewModel = discover, trackActions = actions) }
                }
                discover.searchDirect("Carefree Kevin MacLeod")
            }
            compose.waitUntil(20_000) { discover.state.value.tracks.isNotEmpty() || discover.state.value.error != null }
            val state = discover.state.value
            assertTrue(state.error ?: "La búsqueda no encontró canciones", state.tracks.isNotEmpty())
            val track = state.tracks.first()
            compose.onAllNodesWithContentDescription("Opciones de ${track.name}").onFirst().performClick()
            val actionsSheet = compose.onNodeWithTag("playlist_track_actions")
            actionsSheet.assertIsDisplayed()
            compose.onNodeWithText("Reproducir después").assertIsDisplayed()
            compose.onNodeWithText("Quitar de la lista").assertDoesNotExist()
            capturePicker("track-actions-discover.png")
            compose.onNodeWithText("Guardar en una lista").performClick()
            actionsSheet.assertDoesNotExist()
            compose.onNodeWithText("Agregar a lista").assertIsDisplayed()
            compose.onNode(hasText(track.name, substring = true) and hasAnyAncestor(hasTestTag("playlist_picker_song")))
                .assertExists()
            compose.onNodeWithTag("playlist_picker_submit").assertIsNotEnabled()
            compose.onNodeWithText("Nueva lista").assertIsDisplayed()
            val target = hasText("Para después")
            compose.waitUntil(10_000) { compose.onAllNodes(target and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(target).performClick()
            capturePicker("playlist-picker-discover.png")
            compose.onNodeWithTag("playlist_picker_submit").assert(hasText("Agregar a 1 lista")).performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("playlist_picker_submit").fetchSemanticsNodes().isEmpty()
            }
            return track.id
        }
    }
}
