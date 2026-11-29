package com.ronaldcolocho.taskly.ui.screen.profile

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.ui.theme.ProfileDarkColors
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class ProfileEditorDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun editorRejectsInvalidUsernameThenSavesValidDetails() {
        val user = UserProfile("alice", "Ana", email = "ana@example.test", phone = "")
        var saved = ""
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.show {
                EditProfileForm(user, isSaving = false, onChangePhoto = {},
                    onSave = { name, username, phone, result ->
                        saved = "$name|$username|$phone"
                        result(Result.success(Unit))
                    },
                    onSaved = {})
            }
            compose.onNodeWithText(user.email).assertIsDisplayed()
            compose.onNodeWithContentDescription("Nombre de usuario").performTextReplacement("a b")
            compose.onNodeWithText("Guardar cambios").performClick()
            compose.onNodeWithText("Usa de 3 a 24 letras, números o guiones bajos. Empieza con una letra o un número.")
                .assertExists()
            assertEquals("", saved)
            compose.onNodeWithContentDescription("Nombre de usuario").performTextReplacement("Ana_503")
            compose.onNodeWithText("Guardar cambios").performClick()
            assertEquals("Ana|Ana_503|", saved)
        }
    }

    @Test fun photoEditorResetsZoomAndSavesTheDraggedCrop() {
        val bitmap = Bitmap.createBitmap(160, 80, Bitmap.Config.ARGB_8888)
        for (x in 0 until 160) {
            for (y in 0 until 80) bitmap.setPixel(x, y, if (x < 80) Color.RED else Color.BLUE)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File.createTempFile("profile-crop-test", ".jpg", context.cacheDir)
        try {
            var zoom = 0f
            var offset = 0f
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.show {
                    AdjustProfilePhotoContent(Result.success(bitmap), isSaving = false, onPick = {},
                        onSave = { image, scale, x, y, result ->
                            zoom = scale
                            offset = x
                            writeProfileCrop(image, scale, x, y, file)
                            result(Result.success(Unit))
                        }, onSaved = {})
                }
                compose.onNodeWithContentDescription("Zoom de la foto")
                    .performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
                compose.onNodeWithText("Restablecer").performClick()
                compose.onNodeWithContentDescription("Vista previa del recorte circular").performTouchInput { swipeRight() }
                compose.onNodeWithText("Guardar foto").performClick()
                assertEquals(1f, zoom)
                assertTrue(offset > 0f)
                val result = BitmapFactory.decodeFile(file.path)
                assertEquals(768, result.width)
                assertEquals(768, result.height)
                val center = result.getPixel(384, 384)
                assertTrue(Color.red(center) > Color.blue(center))
                result.recycle()
            }
        } finally {
            file.delete()
            bitmap.recycle()
        }
    }

    private fun ActivityScenario<MainActivity>.show(content: @Composable () -> Unit) {
        onActivity { activity ->
            activity.setContent {
                TasklyTheme {
                    MaterialTheme(colorScheme = ProfileDarkColors) {
                        Box(Modifier.fillMaxSize().padding(24.dp)) { content() }
                    }
                }
            }
        }
    }
}
