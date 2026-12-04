package com.ronaldcolocho.taskly.ui.screen.music

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.domain.model.MediaDownloadState
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicDownloadBadgeDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun downloadsWithoutPlayingAndDisappearsAfterCompletion() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW")) {
            instrumentation.uiAutomation.executeShellCommand("appops set ${context.packageName} $op allow").close()
        }
        var state by mutableStateOf<MediaDownloadState?>(null)
        var offline by mutableStateOf(false)
        var downloads = 0
        var playback = 0
        val track = MusicTrack("demo", "https://example.invalid/demo", "Demo")
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity -> activity.setContent {
                TasklyTheme {
                    Column {
                        val downloadStates = buildMap {
                            put("otra-lista", MediaDownloadState.Downloaded)
                            state?.let { put(track.id, it) }
                        }
                        PlaylistOrderAndSearch(
                            selected = MareaSortOption.ORIGINAL,
                            searchOpen = false,
                            textColor = Color.White,
                            downloadedCount = countPlaylistDownloads(
                                listOf(track), if (offline) setOf(track.id) else emptySet(), downloadStates
                            ),
                            accent = PlaylistDetailAccent,
                            onAccent = Color.Black,
                            onSelect = {},
                            onToggleSearch = {}
                        )
                        MareaTrackRowItem(
                            track = track,
                            isActive = true,
                            isPlaying = true,
                            isFavorite = false,
                            onSurface = Color.White,
                            secondary = Color.LightGray,
                            peach = PlaylistDetailAccent,
                            mint = Color.Green,
                            animationsEnabled = false,
                            onClick = { playback++ },
                            onSwipeFavorite = {},
                            onSwipeQueue = {},
                            onQueueEnd = {},
                            onRemove = {},
                            canRemove = true,
                            offline = offline,
                            download = state,
                            onAddToPlaylist = {},
                            onDownload = { downloads++ }
                        )
                    }
                }
            } }
            compose.onNodeWithContentDescription("0 canciones descargadas").assertIsDisplayed()
            compose.onNodeWithContentDescription("Descargar Demo").performTouchInput { click() }
            compose.runOnIdle { assertEquals(1, downloads); assertEquals(0, playback); state = MediaDownloadState.Queued }
            compose.onNodeWithContentDescription("Descarga de Demo en cola").assertIsNotEnabled().performTouchInput { click() }
            compose.onNodeWithText("En cola de descarga").assertIsDisplayed()
            compose.runOnIdle { state = MediaDownloadState.Downloading(0.5f) }
            compose.onNodeWithContentDescription("Descargando Demo: 50 %").assertExists().performTouchInput { click() }
            compose.onNodeWithText("Descargando 50 %").assertIsDisplayed()
            compose.onNodeWithContentDescription("0 canciones descargadas").assertIsDisplayed()
            compose.runOnIdle { state = MediaDownloadState.Error("Sin red") }
            compose.onNodeWithText("Descarga fallida · Reintentar").assertIsDisplayed()
            compose.onNodeWithContentDescription("Reintentar descarga de Demo: Sin red").performTouchInput { click() }
            compose.runOnIdle { assertEquals(2, downloads); assertEquals(0, playback); state = MediaDownloadState.Downloaded }
            compose.onNodeWithContentDescription("1 canción descargada").assertIsDisplayed()
            compose.onNodeWithText("Descarga fallida · Reintentar").assertDoesNotExist()
            compose.onNodeWithContentDescription("Descargar Demo").assertDoesNotExist()
            compose.onNodeWithContentDescription("Reintentar descarga de Demo: Sin red").assertDoesNotExist()
            compose.onNodeWithText("Demo").performTouchInput { click() }
            compose.runOnIdle { assertEquals(1, playback) }
            compose.runOnIdle { offline = true }
            compose.onNodeWithContentDescription("1 canción descargada").assertIsDisplayed()
            compose.runOnIdle { state = null }
            compose.onNodeWithContentDescription("1 canción descargada").assertIsDisplayed()
            compose.onNodeWithContentDescription("Descargar Demo").assertDoesNotExist()
            val options = compose.onNodeWithContentDescription("Opciones de Demo")
            val sheet = compose.onNodeWithTag("playlist_track_actions")
            options.performClick()
            sheet.assertIsDisplayed()
            compose.onNodeWithText("Reproducir a continuación").assertIsDisplayed()
            compose.onNodeWithText("Descargada").assertIsNotEnabled()
            compose.onNodeWithText("Disponible sin conexión").assertIsDisplayed()
            compose.onNodeWithText("Quitar de la lista").assertExists()
            instrumentation.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
            sheet.assertDoesNotExist()
            compose.runOnIdle { offline = false }
            options.performClick()
            compose.onNodeWithText("Descargar esta música").performClick()
            sheet.assertDoesNotExist()
            compose.runOnIdle { assertEquals(3, downloads); assertEquals(1, playback) }
        }
    }
}
