package com.ronaldcolocho.taskly.ui.screen.music

import android.Manifest
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import coil.ImageLoader
import coil.decode.DataSource
import coil.disk.DiskCache
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.google.firebase.auth.FirebaseAuth
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.di.CoilModule
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.navigation.MusicCatalogNavigation
import com.ronaldcolocho.taskly.ui.navigation.musicCatalogDestinations
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceDark
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryDark
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import dagger.hilt.android.EntryPointAccessors
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MusicHomeBlocksDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun playlistArtworkUsesDiskWhenTheImageWouldNormallyBeRevalidated() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.cacheDir, "playlist-artwork-${System.nanoTime()}")
        val image = ByteArrayOutputStream().use { output ->
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)
            bitmap.recycle()
            output.toByteArray()
        }
        val requests = AtomicInteger()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            requests.incrementAndGet()
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(200).message("OK").header("Cache-Control", "no-cache")
                .body(image.toResponseBody("image/png".toMediaType())).build()
        }.build()
        val diskCache = DiskCache.Builder().directory(directory).build()
        val baseLoader = ImageLoader.Builder(context).okHttpClient(client).diskCache(diskCache).build()
        val artworkLoader = CoilModule.providePlaylistArtworkImageLoader(baseLoader)
        val request = ImageRequest.Builder(context).data("https://example.invalid/playlist.png")
            .size(16).memoryCachePolicy(CachePolicy.DISABLED).build()
        try {
            assertEquals(DataSource.NETWORK, (artworkLoader.execute(request) as SuccessResult).dataSource)
            assertEquals(DataSource.DISK, (artworkLoader.execute(request) as SuccessResult).dataSource)
            assertEquals(1, requests.get())
        } finally {
            artworkLoader.shutdown()
            baseLoader.shutdown()
            diskCache.clear()
            directory.deleteRecursively()
        }
    }

    @Composable
    private fun CatalogHome(controller: AudioPlayerController, onOpenPlayer: (String) -> Unit = {}) {
        val navigation = rememberNavController()
        NavHost(navigation, startDestination = "fixture/music") {
            composable("fixture/music") {
                MusicScreen(controller, MusicSection.HOME, {}, {}, {}, onOpenPlayer = onOpenPlayer,
                    onOpenMood = { navigation.navigate(MusicCatalogNavigation.moodRoute(it)) },
                    onOpenCatalog = { navigation.navigate(MusicCatalogNavigation.detailRoute(it)) })
            }
            musicCatalogDestinations(navigation, controller, onOpenPlayer, onOpenCopy = {})
        }
    }

    private fun allowActivityPermissions() {
        val device = InstrumentationRegistry.getInstrumentation()
        val packageName = device.targetContext.packageName
        if (Build.VERSION.SDK_INT >= 33) {
            device.uiAutomation.grantRuntimePermission(packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        for (permission in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW")) {
            ParcelFileDescriptor.AutoCloseInputStream(
                device.uiAutomation.executeShellCommand("appops set $packageName $permission allow")
            ).use { it.readBytes() }
        }
    }

    @Test fun playlistArtworkRendersFourTilesAndPreservesTheImportedCover() {
        allowActivityPermissions()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val colors = listOf(0xFFE42929, 0xFF23A445, 0xFF205CDC, 0xFFDA9920, 0xFF8E43C6).map(Long::toInt)
        val files = colors.map { color ->
            File.createTempFile("playlist-cover-", ".png", context.cacheDir).apply {
                val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(color)
                outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                bitmap.recycle()
            }
        }
        try {
            val urls = files.map { Uri.fromFile(it).toString() }
            val playlist = MusicPlaylist("collage", "fixture", "Mi lista", 0, 0)
            val displayed = mutableStateOf(playlist)
            val collage = mutableStateOf(urls.take(4))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        TasklyTheme {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                PlaylistGridArtwork(displayed.value, collage.value,
                                    Modifier.size(120.dp).background(Color(0xFF275844)).testTag("playlist-artwork"))
                            }
                        }
                    }
                }
                val artwork = compose.onNodeWithTag("playlist-artwork")
                fun quadrantColors(): List<Int> {
                    val bitmap = artwork.captureToImage().asAndroidBitmap()
                    val quarter = bitmap.width / 4
                    return listOf(quarter, 3 * quarter).flatMap { y ->
                        listOf(quarter, 3 * quarter).map { x -> bitmap.getPixel(x, y) }
                    }.also { bitmap.recycle() }
                }
                fun waitForColors(expected: List<Int>) {
                    try {
                        compose.waitUntil(10_000) { quadrantColors() == expected }
                    } catch (timeout: ComposeTimeoutException) {
                        assertEquals(expected.map { it.toUInt().toString(16) },
                            quadrantColors().map { it.toUInt().toString(16) })
                        throw timeout
                    }
                }
                waitForColors(colors.take(4))
                compose.runOnIdle { displayed.value = playlist.copy(coverUrl = urls.last()) }
                waitForColors(List(4) { colors.last() })
                compose.runOnIdle { displayed.value = playlist; collage.value = urls.take(3) }
                val fallback = artwork.captureToImage().asAndroidBitmap()
                val center = fallback.width / 2
                val hasLightIcon = (center - 20..center + 20).any { y ->
                    (center - 20..center + 20).any { x -> android.graphics.Color.red(fallback.getPixel(x, y)) > 200 }
                }
                fallback.recycle()
                assertTrue("Expected the music icon with three distinct covers", hasLightIcon)
                assertEquals(List(4) { 0xFF275844.toInt() }, quadrantColors())
            }
        } finally {
            files.forEach { it.delete() }
        }
    }

    @Test fun shortcutsAndSongSectionsRouteTheirActionsAndTheMixCanRetry() {
        allowActivityPermissions()
        val shortcut = MusicTrack("shortcut", "", "Escucha reciente")
        val playlist = MusicPlaylist("playlist", "fixture", "Mi lista", 0, 0)
        val picks = (1..6).map { MusicTrack("pick-$it", "", "Selección $it") }
        val related = MusicTrack("related", "", "Canción relacionada")
        val mix = mutableStateOf(MusicHomeMix(shortcut, loading = false, failed = true))
        val actions = mutableListOf<String>()
        val colors = MusicHomeColors(MusicHomeSurface, MareaOnSurfaceDark, MareaSecondaryDark, MusicHomeAccent)

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        LazyColumn(Modifier.fillMaxSize().background(MusicHomeBackground).testTag("home-fixture")) {
                            item {
                                MusicQuickAccess(listOf(shortcut), listOf(playlist), null, colors,
                                    onTrack = { actions += it.id }, onPlaylist = { actions += it })
                            }
                            item {
                                MusicHomeSongShelf("Selecciones rápidas", picks, null, colors,
                                    onTrack = { actions += it.id }, onNext = { actions += "next-${it.id}" },
                                    onEnd = {}, onAdd = {})
                            }
                            item {
                                MusicHomeSongShelf("Mix de canciones", mix.value.tracks, null, colors,
                                    onTrack = { actions += it.id }, onNext = {}, onEnd = {}, onAdd = {},
                                    mix = mix.value, onRetry = {
                                        mix.value = MusicHomeMix(shortcut, listOf(related), loading = false)
                                    })
                            }
                        }
                    }
                }
            }

            compose.onNodeWithText("Acceso rápido").assertIsDisplayed()
            compose.onNodeWithText(shortcut.name).performClick()
            compose.onNodeWithText(playlist.name).performClick()
            compose.onNodeWithText("Selecciones rápidas").assertIsDisplayed()
            compose.onNodeWithText("Reproducir todo").performClick()
            compose.onNodeWithContentDescription("Opciones de ${picks.first().name}").performClick()
            compose.onNodeWithText("Reproducir a continuación").performClick()
            compose.onNodeWithTag("home-fixture").performScrollToNode(hasText("Reintentar"))
            compose.onNodeWithText("Basado en ${shortcut.name}").assertIsDisplayed()
            compose.onNodeWithText("Reintentar").performClick()
            compose.onNodeWithTag("home-fixture").performScrollToNode(hasText(related.name))
            compose.onNodeWithText(related.name).performClick()
            compose.runOnIdle { assertEquals(listOf(shortcut.id, playlist.id, "pick-1", "next-pick-1", related.id), actions) }
        }
    }

    @Test fun internationalReleaseOpensAndPlaysFromTheRealHomeScreen() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMusicReleases") == "true")
        assumeTrue("Se necesita un emulador de pruebas sin una cuenta activa", FirebaseAuth.getInstance().currentUser == null)
        allowActivityPermissions()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val releaseCard = SemanticsMatcher("release card") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == "Abrir lanzamiento"
        }
        val play = hasText("Reproducir", substring = false) and isEnabled()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    controller.stop()
                    activity.setContent {
                        TasklyTheme {
                            CatalogHome(controller)
                        }
                    }
                }
                compose.waitUntil(20_000) { compose.onAllNodes(releaseCard).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("Últimos lanzamientos").assertIsDisplayed()
                compose.onAllNodes(releaseCard)[0].performClick()
                compose.waitUntil(20_000) { compose.onAllNodes(play).fetchSemanticsNodes().isNotEmpty() }
                compose.onNodeWithText("ÁLBUM").assertIsDisplayed()
                compose.onNodeWithContentDescription("Portada cuadrada").assertIsDisplayed()
                compose.onNode(play).assertIsDisplayed().performClick()
                compose.waitUntil(25_000) {
                    val player = controller.state.value
                    player.playing && player.currentTimeMs > 0
                }
                compose.runOnIdle {
                    assertTrue(controller.state.value.currentTrack?.id.orEmpty().startsWith("youtube:"))
                }
            } finally {
                scenario.onActivity { controller.stop() }
            }
        }
    }

    @Test fun moodsAndGenresOpenDifferentRealCollectionsInHome() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMusicMoods") == "true")
        assumeTrue("Se necesita un emulador de pruebas sin una cuenta activa", FirebaseAuth.getInstance().currentUser == null)
        allowActivityPermissions()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val collectionCard = SemanticsMatcher("collection card") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == "Abrir lista o álbum"
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    controller.stop()
                    activity.setContent {
                        TasklyTheme {
                            CatalogHome(controller)
                        }
                    }
                }
                val home = compose.onNodeWithTag("music_home")
                home.performScrollToNode(hasText("Estado de ánimo y géneros"))
                compose.waitUntil(20_000) { compose.onAllNodes(hasText("Calma")).fetchSemanticsNodes().isNotEmpty() }
                home.performScrollToNode(hasText("Calma"))
                val homeScroll = home.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
                compose.onNodeWithText("Calma").assertIsDisplayed().performClick()
                compose.waitUntil(20_000) { compose.onAllNodes(collectionCard).fetchSemanticsNodes().isNotEmpty() }
                val collection = compose.onNodeWithTag("music_catalog_collection")
                collection.performScrollToIndex(3)
                val collectionScroll = collection.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
                val cards = compose.onAllNodes(collectionCard)
                (0 until cards.fetchSemanticsNodes().size).map { cards[it] }.first { it.isDisplayed() }.performClick()
                compose.waitUntil(20_000) { compose.onAllNodes(hasText("Guardar copia en Mis listas")).fetchSemanticsNodes().isNotEmpty() }
                val poster = compose.onNodeWithContentDescription("Portada cuadrada").getUnclippedBoundsInRoot()
                assertEquals((poster.bottom - poster.top).value, (poster.right - poster.left).value, 0.1f)
                compose.onNodeWithText("Guardar copia en Mis listas").assertIsDisplayed()
                compose.onNodeWithContentDescription("Volver").performClick()
                assertEquals(collectionScroll, collection.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0.01f)
                compose.onNodeWithContentDescription("Volver").performClick()
                assertEquals(homeScroll, home.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value(), 0.01f)
                home.performScrollToNode(hasText("Bachata"))
                compose.onNodeWithText("Bachata").assertIsDisplayed().performClick()
                val genreSongs = hasText("Canciones") and hasAnyAncestor(hasTestTag("music_catalog_collection"))
                compose.waitUntil(20_000) { compose.onAllNodes(genreSongs).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(genreSongs).assertIsDisplayed()
            } finally {
                scenario.onActivity { controller.stop() }
            }
        }
    }

    @Test fun versionsAndRemixesPlaysTheCompleteVisibleQueue() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveMusicRemixes") == "true")
        assumeTrue("Se necesita un emulador de pruebas sin una cuenta activa", FirebaseAuth.getInstance().currentUser == null)
        allowActivityPermissions()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val controller = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        val opened = mutableListOf<String>()
        val title = "Versiones y remixes"
        val playAll = hasText("Reproducir todo") and hasAnyAncestor(hasTestTag("music_versions_remixes"))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            try {
                scenario.onActivity { activity ->
                    controller.stop()
                    activity.setContent {
                        TasklyTheme {
                            MusicScreen(controller, MusicSection.HOME, {}, {}, {}, onOpenPlayer = { opened += it })
                        }
                    }
                }
                compose.onNodeWithTag("music_home").performScrollToNode(hasText(title))
                compose.waitUntil(20_000) { compose.onAllNodes(playAll).fetchSemanticsNodes().isNotEmpty() }
                compose.onNode(playAll).assertIsDisplayed().performClick()
                compose.waitUntil(25_000) {
                    val player = controller.state.value
                    player.playing && player.currentTimeMs > 0
                }
                compose.runOnIdle {
                    val player = controller.state.value
                    assertEquals(listOf(title), opened)
                    assertEquals(12, player.tracks.size)
                    assertTrue(player.tracks.all { it.id.startsWith("youtube:") && !it.relatedAutoplay })
                    assertEquals(player.tracks.first().id, player.currentTrack?.id)
                }
            } finally {
                scenario.onActivity { controller.stop() }
            }
        }
    }
}
