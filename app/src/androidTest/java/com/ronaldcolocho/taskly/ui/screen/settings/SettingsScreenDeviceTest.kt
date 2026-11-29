package com.ronaldcolocho.taskly.ui.screen.settings

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.audio.LyricsAnimationMode
import com.ronaldcolocho.taskly.ui.theme.ProfileDarkColors
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsScreenDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun expandsPermissionDetailsAndChangesPreferences() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var viewModel: SettingsViewModel
            scenario.onActivity { activity ->
                viewModel = ViewModelProvider(activity)[SettingsViewModel::class.java]
                activity.setContent {
                    val settings by viewModel.settings.collectAsStateWithLifecycle()
                    TasklyTheme(darkTheme = settings.darkTheme) {
                        MaterialTheme(colorScheme = if (settings.darkTheme) ProfileDarkColors else MaterialTheme.colorScheme) {
                            Scaffold { insets ->
                                Box(Modifier.fillMaxSize().padding(insets)) {
                                    SettingsScreen(onNavigateBack = {}, viewModel = viewModel)
                                }
                            }
                        }
                    }
                }
            }
            compose.onNodeWithText("Configuración").assertIsDisplayed()
            val original = viewModel.settings.value
            val originalAnimation = viewModel.lyricsAnimation.value
            try {
                compose.onNodeWithText("Ver todos los permisos").performScrollTo().performClick()
                compose.onNodeWithText("Canal de recordatorios").performScrollTo().assertIsDisplayed()
                compose.onNodeWithText("Volver a comprobar").performScrollTo().performClick()
                compose.onNodeWithText("Ocultar permisos").performScrollTo().performClick()
                compose.onNodeWithText("Ver todos los permisos").performScrollTo().assertIsDisplayed()

                val theme = if (original.darkTheme) "Claro" else "Oscuro"
                compose.onNodeWithText(theme).performScrollTo().performClick()
                compose.waitUntil(5_000) { viewModel.settings.value.darkTheme != original.darkTheme }
                compose.onNodeWithText(theme).assertIsSelected()

                compose.onNodeWithText("Descargas automáticas").performScrollTo().performClick()
                compose.waitUntil(5_000) {
                    viewModel.settings.value.automaticDownloadsEnabled != original.automaticDownloadsEnabled
                }

                val mode = LyricsAnimationMode.entries.first { it != originalAnimation }
                compose.onNodeWithText("Animación de letra").performScrollTo().performClick()
                compose.onNodeWithText(mode.title).performScrollTo().performClick()
                compose.waitUntil(5_000) { viewModel.lyricsAnimation.value == mode }
                compose.onNodeWithText(mode.title).assertIsDisplayed()
            } finally {
                compose.runOnIdle {
                    viewModel.setDarkTheme(original.darkTheme)
                    viewModel.setAutomaticDownloadsEnabled(original.automaticDownloadsEnabled)
                    viewModel.setLyricsAnimation(originalAnimation)
                }
                compose.waitUntil(5_000) { viewModel.settings.value == original }
            }
        }
    }
}
