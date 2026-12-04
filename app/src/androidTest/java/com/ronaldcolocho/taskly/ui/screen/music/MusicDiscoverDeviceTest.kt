package com.ronaldcolocho.taskly.ui.screen.music

import androidx.activity.compose.setContent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.DjStatus
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.ui.navigation.MusicCatalogNavigation
import com.ronaldcolocho.taskly.ui.navigation.musicCatalogDestinations
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import dagger.hilt.android.EntryPointAccessors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicDiscoverDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun liveSearchSwitchesCategoriesAndOpensCatalogDetails() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("liveDiscover") == "true")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val player = EntryPointAccessors.fromApplication(context, MediaEntryPoint::class.java).audioPlayerController()
        var discover: MusicDiscoverViewModel? = null
        val query = "Metallica"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        val nav = rememberNavController()
                        NavHost(nav, startDestination = "discover") {
                            composable("discover") {
                                val viewModel: MusicDiscoverViewModel = hiltViewModel()
                                SideEffect { discover = viewModel }
                                MusicDiscoverScreen(player, {}, viewModel = viewModel,
                                    onOpenCatalog = { nav.navigate(MusicCatalogNavigation.detailRoute(it)) })
                            }
                            musicCatalogDestinations(nav, player, onOpenPlayer = {}, onOpenCopy = {})
                        }
                    }
                }
            }
            val search = compose.onNodeWithContentDescription("Buscar música")
            search.performTextInput(query)

            fun loaded(category: MusicSearchCategory, expectedQuery: String = query): MusicDiscoverState {
                compose.waitUntil(25_000) {
                    discover?.state?.value?.let {
                        it.selectedCategory == category && it.query == expectedQuery && !it.loading &&
                            (it.searchedQuery == expectedQuery || it.error != null)
                    } == true
                }
                return checkNotNull(discover).state.value.also { assertNull(it.error, it.error) }
            }

            fun select(category: MusicSearchCategory, expectedQuery: String = query): MusicDiscoverState {
                val chip = hasText(category.label) and hasAnyAncestor(hasTestTag("music_discover_categories"))
                compose.onNodeWithTag("music_discover_categories").performScrollToNode(hasText(category.label))
                compose.onNode(chip).performClick()
                return loaded(category, expectedQuery)
            }

            val results = compose.onNodeWithTag("music_discover_results")
            val overview = loaded(MusicSearchCategory.ALL)
            assertTrue(overview.tracks.isNotEmpty())
            assertTrue(overview.videos.isNotEmpty())
            search.performImeAction()
            loaded(MusicSearchCategory.ALL)
            results.performScrollToNode(hasText("Videos"))
            results.performScrollToNode(hasText("Artistas"))
            results.performScrollToNode(hasText("Álbumes"))
            results.performScrollToNode(hasText("Listas"))
            val videos = select(MusicSearchCategory.VIDEOS)
            assertTrue(videos.tracks.isEmpty() && videos.catalogEntries.isEmpty())
            val video = videos.videos.first { it.name.contains("Nothing Else Matters", ignoreCase = true) }
            results.performScrollToNode(hasText(video.name))
            compose.onAllNodes(hasText(video.name) and hasAnyAncestor(hasTestTag("music_discover_results")))
                .onFirst().performClick()
            try {
                compose.waitUntil(35_000) {
                    val playing = player.state.value
                    player.djState.value.status == DjStatus.AVAILABLE &&
                        playing.currentTrack?.id == video.id && playing.playing && playing.currentTimeMs > 0
                }
                scenario.onActivity { player.playDjFromCurrent() }
                compose.waitUntil(45_000) {
                    val playing = player.state.value
                    player.djState.value.status == DjStatus.MUSIC &&
                        playing.currentTrack?.id == video.id && playing.playing && playing.currentTimeMs > 0
                }
            } finally {
                scenario.onActivity { player.stop() }
            }
            val songs = select(MusicSearchCategory.SONGS)
            assertTrue(songs.tracks.isNotEmpty())
            assertTrue(songs.videos.isEmpty())
            val artist = select(MusicSearchCategory.ARTISTS).catalogEntries.first { it.title == query }
            compose.onNode(hasText(artist.title) and hasAnyAncestor(hasTestTag("music_discover_results"))).performClick()
            compose.waitUntil(25_000) {
                compose.onAllNodesWithText("Canciones más escuchadas").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("music_catalog_collection").performScrollToNode(hasText("Álbumes y sencillos"))
            compose.onNodeWithContentDescription("Volver").performClick()
            search.assertTextContains(query)

            val album = select(MusicSearchCategory.ALBUMS).catalogEntries.first()
            compose.onNodeWithText(album.title).performClick()
            compose.onNodeWithText("ÁLBUM").assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            val playlist = select(MusicSearchCategory.PLAYLISTS).catalogEntries.first()
            compose.onNodeWithText("Mis listas").assertIsDisplayed()
            compose.onNodeWithText("Del catálogo").assertIsDisplayed()
            compose.onNodeWithText(playlist.title).performClick()
            compose.onNodeWithText("LISTA", substring = false).assertIsDisplayed()
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }

            select(MusicSearchCategory.ARTISTS)
            search.performTextReplacement("Björk")
            search.performTextReplacement("Café Tacvba")
            val accented = loaded(MusicSearchCategory.ARTISTS, "Café Tacvba")
            assertTrue(accented.catalogEntries.any { it.title.contains("Tacvba", ignoreCase = true) })

            select(MusicSearchCategory.ALL, "Café Tacvba")
            val uploadQuery = "Mike Wazowski cantando en Portugués | Leandro & Leonardo, Continental - Pense em Mim (Letra)"
            search.performTextReplacement(uploadQuery)
            val uploadId = "youtube:7vtJAMGjKYk"
            val featuredUpload = loaded(MusicSearchCategory.ALL, uploadQuery).videos.take(3).first { it.id == uploadId }
            results.performScrollToNode(hasText(featuredUpload.name))
            val upload = select(MusicSearchCategory.VIDEOS, uploadQuery).videos.first { it.id == uploadId }
            results.performScrollToNode(hasText(upload.name))
            compose.onNodeWithText("Cereluv", substring = true).assertIsDisplayed()
            compose.onNode(hasText(upload.name) and hasAnyAncestor(hasTestTag("music_discover_results"))).performClick()
            try {
                compose.waitUntil(35_000) {
                    val playing = player.state.value
                    playing.currentTrack?.id == uploadId && playing.playing && playing.currentTimeMs > 0
                }
            } finally {
                scenario.onActivity { player.stop() }
            }
        }
    }

    @Test fun savedAndPublicPlaylistsRemainSeparateAndOpenTheirOwnDestinations() {
        val saved = MusicPlaylist("saved", "fixture", "Rock guardado", 0, 0)
        val public = MusicMoodCollection("VLPL_fixture", "Rock del catálogo", "YouTube Music", "")
        val opened = mutableListOf<String>()
        val state = MusicDiscoverState(query = "Rock", searchedQuery = "Rock",
            selectedCategory = MusicSearchCategory.PLAYLISTS, catalogEntries = listOf(public))
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        MusicDiscoverTab(state, listOf(saved), selectingDjSong = false, snackbar = remember { SnackbarHostState() },
                            onBack = {}, onQueryChange = {}, onSearch = {}, onVoiceSearch = {}, onCategory = {},
                            onClearRecents = {}, onRemoveRecent = {}, onLoadMore = {}, onRetry = {},
                            onOpenPlaylist = { opened += it }, onOpenCatalog = { opened += it.browseId },
                            onPlayTrend = {}, renderTrack = { _, _ -> })
                    }
                }
            }
            compose.onNodeWithText("Mis listas").assertIsDisplayed()
            compose.onNodeWithText(saved.name).performClick()
            compose.onNodeWithText("Del catálogo").assertIsDisplayed()
            compose.onNodeWithText(public.title).performClick()
            compose.runOnIdle { assertEquals(listOf(saved.id, public.browseId), opened) }
        }
    }
}
