package com.ronaldcolocho.taskly.ui.screen.music

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.AudioTrack
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import java.io.File
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicMiniPlayerDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun controlsHandleTheirOwnTapsAndKeepBothSwipeActions() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (android.os.Build.VERSION.SDK_INT >= 33) instrumentation.uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS)
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW")) {
            instrumentation.uiAutomation.executeShellCommand("appops set ${context.packageName} $op allow").close()
        }
        val track = AudioTrack("mini-player-fixture", "", "Noviembre Sin Ti", "", durationSeconds = 180)
        val song = MusicTrack(track.id, track.url, track.name)
        val repository = PlayerFavoritesTestRepository()
        val account = MutableStateFlow<String?>("mini-player-test")
        lateinit var favorites: MusicPlayerFavoritesViewModel
        var playing by mutableStateOf(false)
        val events = mutableListOf<String>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                favorites = MusicPlayerFavoritesViewModel(repository, account, account.value)
                activity.setContent {
                    TasklyTheme(darkTheme = true) {
                        val actions: MusicTrackActionsViewModel = hiltViewModel()
                        val favoriteState by favorites.favorites.collectAsStateWithLifecycle()
                        val saving by favorites.saving.collectAsStateWithLifecycle()
                        Scaffold(bottomBar = {
                            Box(Modifier.navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                MareaFloatingMiniPlayer(
                                    track = track, isPlaying = playing, progress = 0.62f,
                                    onSurface = Color.White, secondary = Color.LightGray,
                                    lilac = Color.Magenta, peach = Color.Cyan, darkTheme = true,
                                    favorite = track.id in favoriteState.ids,
                                    favoriteEnabled = favoriteState.ready && saving == null,
                                    onToggleFavorite = { favorites.toggle(track) },
                                    playlistButton = { MusicPlayerAddToPlaylist(song, actions, Color.White) },
                                    onPlayPause = { playing = !playing },
                                    onClick = { events += "open" },
                                    onPreviousTrack = { events += "previous" },
                                    onNextTrack = { events += "next" }
                                )
                            }
                        }) { padding -> Box(Modifier.fillMaxSize().padding(padding)) }
                    }
                }
            }
            try {
                compose.onNodeWithText(track.name).assertIsDisplayed()
                if (InstrumentationRegistry.getArguments().getString("captureMiniPlayer") == "1") {
                    val screenshot = compose.onNodeWithText(track.name).captureToImage().asAndroidBitmap()
                    File(context.getExternalFilesDir(null), "mini-player.png").outputStream().use {
                        screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    screenshot.recycle()
                }
                compose.onNodeWithContentDescription("Reproducir").performTouchInput { click() }
                compose.onNodeWithContentDescription("Pausar").assertIsDisplayed()
                compose.onNodeWithContentDescription("Agregar a lista").performTouchInput { click() }
                compose.onNodeWithTag("playlist_picker_submit").assertExists()
                compose.onNodeWithContentDescription("Cerrar").performClick()
                compose.onNodeWithContentDescription("Guardar en favoritas").performTouchInput { click() }
                compose.waitUntil(5_000) { repository.liked.value.any { it.id == track.id } }
                compose.onNodeWithContentDescription("Quitar de favoritas").assertExists()
                compose.runOnIdle { assertEquals(emptyList<String>(), events) }
                val player = compose.onNodeWithText(track.name)
                player.performTouchInput { click() }
                player.performTouchInput { swipeLeft() }
                player.performTouchInput { swipeRight() }
                compose.runOnIdle { assertEquals(listOf("open", "next", "previous"), events) }
            } finally {
                scenario.onActivity { favorites.viewModelScope.cancel() }
            }
        }
    }
}
