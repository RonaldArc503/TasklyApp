package com.ronaldcolocho.taskly.ui.screen.music

import android.graphics.Bitmap
import android.Manifest
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.AudioPlayerState
import com.ronaldcolocho.taskly.audio.AudioTrack
import com.ronaldcolocho.taskly.audio.DjCardState
import com.ronaldcolocho.taskly.audio.DjStatus
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MusicDjCardDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    private fun allowActivityPermissions() {
        val device = InstrumentationRegistry.getInstrumentation()
        val packageName = device.targetContext.packageName
        if (Build.VERSION.SDK_INT >= 33) {
            device.uiAutomation.grantRuntimePermission(packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        for (op in listOf("SCHEDULE_EXACT_ALARM", "USE_FULL_SCREEN_INTENT", "SYSTEM_ALERT_WINDOW")) {
            device.uiAutomation.executeShellCommand("appops set $packageName $op allow").use { pipe ->
                ParcelFileDescriptor.AutoCloseInputStream(pipe).use { it.readBytes() }
            }
        }
    }

    @Test fun oneCardKeepsItsBoundsAcrossAllFiveStatesAndRoutesItsControls() {
        allowActivityPermissions()
        val state = mutableStateOf(DjCardState())
        val invoked = mutableListOf<String>()
        lateinit var capture: File
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                capture = File(activity.cacheDir, "music-dj-speaking.png")
                activity.setContent {
                    TasklyTheme {
                        Column(Modifier.fillMaxSize().background(MusicHomeBackground).statusBarsPadding()) {
                            MusicResumeCard(AudioPlayerState(currentTrack = AudioTrack("one", "", "Dime", "",
                                durationSeconds = 240), currentTimeMs = 41_000L), {}, {})
                            MusicDjCard(state.value, animationsEnabled = false,
                                onStart = { invoked += "start" }, onNext = { invoked += "next" }, onStop = { invoked += "stop" },
                                onOpenPlayer = { invoked += "open" }, onResume = { invoked += "resume" })
                        }
                    }
                }
            }
            val card = compose.onNodeWithTag("music_dj_card")
            val original = card.getUnclippedBoundsInRoot()
            fun fits(text: String, status: DjStatus) {
                compose.onNodeWithText(text).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { read ->
                    val layout = mutableListOf<TextLayoutResult>()
                    assertTrue(read(layout))
                    val textLayout = layout.single()
                    val lastLine = textLayout.lineCount - 1
                    assertFalse("Ellipsized DJ label in $status: $text", textLayout.isLineEllipsized(lastLine))
                    assertEquals("Incomplete DJ label in $status: $text", text.length, textLayout.getLineEnd(lastLine, visibleEnd = true))
                }
            }
            fun show(status: DjStatus, label: String) {
                compose.runOnIdle { state.value = DjCardState(status, status == DjStatus.SPEAKING) }
                compose.onNodeWithText(label).assertIsDisplayed()
                assertEquals(original, card.getUnclippedBoundsInRoot())
                compose.onAllNodesWithText("DJ de Taskly").assertCountEquals(1)
                fits("DJ de Taskly", status)
                fits(label, status)
            }
            show(DjStatus.AVAILABLE, "Con Antonio y Anita")
            compose.onNodeWithText("Iniciar DJ").performClick()
            show(DjStatus.PREPARING, "Preparando DJ")
            show(DjStatus.SPEAKING, "DJ hablando")
            card.captureToImage().asAndroidBitmap().let { image ->
                capture.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
            compose.onNodeWithContentDescription("Siguiente").performClick()
            compose.onNodeWithContentDescription("Detener DJ").performClick()
            show(DjStatus.MUSIC, "DJ activo")
            compose.onNode(hasContentDescription("Abrir reproductor") and hasAnyAncestor(hasTestTag("music_dj_card"))).performClick()
            show(DjStatus.PAUSED, "DJ en pausa")
            compose.onNodeWithText("Continuar").performClick()
            compose.runOnIdle { assertEquals(listOf("start", "next", "stop", "open", "resume"), invoked) }
        }
    }

    @Test fun aDjSessionCanStartFromTheCurrentSongAStationOrASearch() {
        allowActivityPermissions()
        val chosen = mutableListOf<String>()
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val controller = EntryPointAccessors.fromApplication(
                    activity.applicationContext, MediaEntryPoint::class.java
                ).audioPlayerController()
                activity.setContent {
                    TasklyTheme {
                        val show = remember { mutableStateOf(false) }
                        val searching = remember { mutableStateOf(false) }
                        val currentSong = remember { mutableStateOf<String?>("Dime") }
                        if (searching.value) {
                            MusicDiscoverScreen(controller, onBack = { searching.value = false },
                                djQuery = "", onDjSong = { _, _ -> })
                        } else {
                            MusicDjCard(DjCardState(), animationsEnabled = false, onStart = { show.value = true },
                                onNext = {}, onStop = {}, onOpenPlayer = {}, onResume = {})
                            if (show.value) MusicDjSourceSheet(currentSong.value, onDismiss = { show.value = false }, onCurrent = {
                                chosen += "current"
                                currentSong.value = null
                                show.value = false
                            }, onSearch = { query ->
                                chosen += query
                                show.value = false
                                searching.value = query.isEmpty()
                            })
                        }
                    }
                }
            }
            compose.onNodeWithText("Iniciar DJ").performClick()
            compose.onNodeWithText("¿Con qué arrancamos?").assertIsDisplayed()
            compose.onNode(hasText("Empezar con") and hasText("Dime") and hasClickAction()).performClick()
            compose.onNodeWithText("Iniciar DJ").performClick()
            compose.onNodeWithText("Empezar con").assertDoesNotExist()
            val corridos = compose.onNodeWithText("Corridos")
            val regueton = compose.onNodeWithText("Reguetón")
            val leftTile = corridos.getUnclippedBoundsInRoot()
            val rightTile = regueton.getUnclippedBoundsInRoot()
            assertEquals(leftTile.top, rightTile.top)
            assertTrue(leftTile.right < rightTile.left)
            corridos.performClick()
            compose.onNodeWithText("Iniciar DJ").performClick()
            compose.onNodeWithText("Buscar canción o artista").performClick()
            compose.onNodeWithText("Descubrir").assertIsDisplayed()
            compose.onNodeWithText("Reggaetón").assertIsDisplayed()
            compose.onNodeWithContentDescription("Buscar música").assertIsDisplayed()
            compose.onNodeWithContentDescription("Volver").performClick()
            compose.onNodeWithText("Iniciar DJ").assertIsDisplayed()
            compose.runOnIdle { assertEquals(listOf("current", "corridos regional mexicano", ""), chosen) }
        }
    }
}
