package com.ronaldcolocho.taskly.ui.screen.reminders

import android.app.Activity
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.Button
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModelStore
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.matcher.ViewMatchers.isAssignableFrom
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.RootMatchers.isDialog
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.data.alarm.ReminderAlarmManager
import com.ronaldcolocho.taskly.data.alarm.ReminderScheduleStore
import com.ronaldcolocho.taskly.data.repository.ProfileRepositoryImpl
import com.ronaldcolocho.taskly.data.repository.ReminderRepositoryImpl
import com.ronaldcolocho.taskly.domain.model.AttachmentKind
import com.ronaldcolocho.taskly.domain.model.ChatAttachment
import com.ronaldcolocho.taskly.domain.model.reminder.ReminderRepeatType
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.reminder.*
import com.ronaldcolocho.taskly.ui.navigation.MainBottomBar
import com.ronaldcolocho.taskly.ui.screen.home.DarkHomeColors
import com.ronaldcolocho.taskly.ui.navigation.Route
import com.ronaldcolocho.taskly.ui.theme.ProfileDarkColors
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.hamcrest.Matcher
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Requires local Firebase Auth (9098) and Firestore (8088) for demo-taskly-reminders. */
@RunWith(AndroidJUnit4::class)
class RemindersDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun createsWithImageThenEditsSnoozesCompletesRestoresAndDeletes() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val run = System.nanoTime()
        val firebase = FirebaseApp.initializeApp(context, FirebaseOptions.Builder().setProjectId("demo-taskly-reminders")
            .setApplicationId("1:123:android:reminder-test").setApiKey("fake-api-key").build(), "reminder-test-$run")
        val auth = FirebaseAuth.getInstance(firebase).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 9098) }
        val db = FirebaseFirestore.getInstance(firebase).apply { useEmulator(InstrumentationRegistry.getArguments().getString("emulatorHost") ?: "10.0.2.2", 8088) }
        val uid = runBlocking {
            withTimeout(10_000) {
                auth.createUserWithEmailAndPassword("reminders-$run@example.test", "test-password").await().user!!.uid
            }
        }
        val repo = ReminderRepositoryImpl(db)
        val schedule = ReminderScheduleStore(object : ContextWrapper(context) {
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
                super.getSharedPreferences("$name-test-$run", mode)
        })
        val alarms = ReminderAlarmManager(context, schedule)
        val photoFile = File(File(context.cacheDir, "chat_camera").apply { mkdirs() }, "recibo-$run.png")
        val bitmap = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        photoFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
        val photoUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
        val picker = ReminderPhotoPicker(photoUri)
        val cloud = object : ICloudinaryRepository {
            private var attempts = 0
            override suspend fun uploadFile(file: File, mimeType: String, uid: String, onProgress: ((Int) -> Unit)?): Result<ChatAttachment> {
                if (attempts++ == 0) return Result.failure(IllegalStateException("test upload failure"))
                assertEquals("image/png", mimeType)
                assertArrayEquals(photoFile.readBytes(), file.readBytes())
                return Result.success(ChatAttachment(AttachmentKind.IMAGE, "image",
                    photoUri.toString(), "reminder-photo", "recibo.png", file.length(), mimeType))
            }
        }
        val model = RemindersViewModel(
            GetRemindersUseCase(repo), GetCompletedRemindersUseCase(repo), CreateReminderUseCase(repo),
            UpdateReminderUseCase(repo), DeleteReminderUseCase(repo), AddReceiptUseCase(repo),
            RemoveReceiptUseCase(repo), GetCurrentUserIdUseCase(ProfileRepositoryImpl(auth, db)), cloud, alarms, context
        )
        val store = ViewModelStore().apply { put("reminders-test", model) }
        val reminders = db.collection("users").document(uid).collection("reminders")
        val zone = ZoneId.systemDefault()
        val tomorrow = LocalDate.now(zone).plusDays(1)

        try {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                scenario.onActivity { activity ->
                    activity.setContent {
                        TasklyTheme {
                            MaterialTheme(colorScheme = ProfileDarkColors) {
                                CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                                    val nav = rememberNavController()
                                    val current by nav.currentBackStackEntryAsState()
                                    Scaffold(bottomBar = {
                                        if (current?.destination?.route == "list") MainBottomBar(Route.Reminders, DarkHomeColors) {}
                                    }) { insets ->
                                        Box(Modifier.fillMaxSize().padding(insets)) {
                                            NavHost(nav, startDestination = "list") {
                                                composable("list") {
                                                    RemindersScreen({ nav.navigate("new") }, { nav.navigate("edit/$it") }, viewModel = model)
                                                }
                                                composable("new") { ReminderEditorScreen(null, model) { nav.popBackStack() } }
                                                composable("edit/{id}") { entry ->
                                                    ReminderEditorScreen(entry.arguments?.getString("id"), model) { nav.popBackStack() }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                compose.waitUntil(10_000) { (model.uiState.value as? RemindersUiState.Success)?.isRefreshing == false }
                compose.onNodeWithText("No tienes recordatorios").assertIsDisplayed()
                compose.onNodeWithContentDescription("Nuevo recordatorio").performClick()
                compose.onNodeWithText("Guardar recordatorio").assertIsNotEnabled()
                compose.onNodeWithText("Agregar hora").performScrollTo().performClick()
                // Use the button action so the native window animation cannot move the tap target.
                onView(withId(android.R.id.button1)).inRoot(isDialog()).perform(object : ViewAction {
                    override fun getConstraints(): Matcher<View> = isAssignableFrom(Button::class.java)
                    override fun getDescription() = "Confirm the native time picker"
                    override fun perform(controller: UiController, view: View) {
                        assertTrue(view.performClick())
                        controller.loopMainThreadUntilIdle()
                    }
                })
                compose.onNodeWithText("Agregar hora").assertIsOn()
                compose.onNodeWithText("Elige una fecha para continuar.").assertIsDisplayed()
                compose.onNode(hasSetTextAction()).performTextReplacement("Pagar recibo")
                compose.onNodeWithText("Mañana").performScrollTo().performClick().assertIsSelected()
                compose.onNodeWithText("Agregar hora").assertIsOn()
                compose.onNodeWithText("Mensual").performScrollTo().performClick().assertIsSelected()
                compose.onNodeWithText("Adjuntar imagen").performScrollTo().performClick()
                compose.onNodeWithText("Cambiar imagen").assertIsDisplayed()
                compose.onNodeWithText("Agregar hora").assertIsOn()
                compose.onNodeWithText("Guardar recordatorio").performClick()
                compose.waitUntil(10_000) {
                    compose.onAllNodesWithText("No se pudo subir el archivo. Inténtalo de nuevo.").fetchSemanticsNodes().isNotEmpty()
                }
                assertTrue(runBlocking { withTimeout(10_000) { reminders.get(Source.SERVER).await().isEmpty } })
                compose.onNodeWithText("Guardar recordatorio").performClick()
                compose.waitUntil(10_000) { compose.onNode(hasText("Activos") and hasText("1")).isDisplayed() }
                val created = (model.uiState.value as RemindersUiState.Success).items.single()
                assertEquals(tomorrow, Instant.ofEpochMilli(created.dueDate).atZone(zone).toLocalDate())
                assertTrue(created.hasTime)
                assertEquals(ReminderRepeatType.MONTHLY, created.repeatType)
                assertEquals(photoFile.name, created.receipts.single().name)
                assertTrue(schedule.read().any { it.id == created.id && it.dueDate == created.dueDate })
                compose.onNodeWithText("MAÑANA").assertIsDisplayed()
                compose.onNodeWithText("1 imagen adjunta").performScrollTo().performClick()
                compose.onNodeWithText("Adjuntos del recordatorio").assertIsDisplayed()
                compose.onNodeWithContentDescription("Vista previa del adjunto").assertIsDisplayed()
                compose.onNodeWithText("Cerrar").performClick()

                val later = created.copy(id = "future-$run", title = "Consulta abuela", receipts = emptyList(),
                    dueDate = tomorrow.plusDays(30).atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
                runBlocking { withTimeout(10_000) { repo.addReminder(uid, later) } }
                compose.waitUntil(10_000) { compose.onNode(hasText("Activos") and hasText("2")).isDisplayed() }
                compose.onNode(hasScrollAction()).performScrollToNode(hasText("MÁS ADELANTE"))
                compose.onNodeWithText("MÁS ADELANTE").assertIsDisplayed()
                runBlocking { withTimeout(10_000) { repo.deleteReminder(uid, later.id) } }
                compose.waitUntil(10_000) { compose.onNode(hasText("Activos") and hasText("1")).isDisplayed() }
                compose.onNode(hasScrollAction()).performScrollToNode(hasText("Pagar recibo"))

                compose.onNodeWithContentDescription("Opciones del recordatorio").performScrollTo().performClick()
                compose.onNodeWithText("Editar").performClick()
                compose.waitUntil(10_000) { compose.onNodeWithText("Editar recordatorio").isDisplayed() }
                compose.onNodeWithText("Nunca").performScrollTo().performClick()
                compose.onNodeWithText("Guardar cambios").performClick()
                compose.waitUntil(10_000) {
                    (model.uiState.value as? RemindersUiState.Success)?.items?.singleOrNull()?.repeatType == ReminderRepeatType.NONE &&
                        compose.onNodeWithText("Posponer").isDisplayed()
                }
                compose.onNodeWithText("Posponer").performScrollTo().performClick()
                compose.onNodeWithText("Mañana a las 9:00 a. m.").performClick()
                val expected = tomorrow.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
                compose.waitUntil(10_000) {
                    (model.uiState.value as? RemindersUiState.Success)?.items?.singleOrNull()?.snoozedUntil == expected
                }

                compose.onNodeWithText("Completar").performScrollTo().performClick()
                compose.waitUntil(10_000) { (model.uiState.value as? RemindersUiState.Success)?.completedItems?.size == 1 }
                compose.onNode(hasText("Completados") and hasText("1")).performClick()
                compose.onNodeWithText("Restaurar").performScrollTo().performClick()
                compose.waitUntil(10_000) { (model.uiState.value as? RemindersUiState.Success)?.items?.size == 1 }
                compose.onNode(hasText("Activos") and hasText("1")).performClick()
                compose.onNodeWithContentDescription("Opciones del recordatorio").performScrollTo().performClick()
                compose.onNodeWithText("Eliminar").performClick()
                compose.onNodeWithText("Eliminar").performClick()
                compose.waitUntil(10_000) { (model.uiState.value as? RemindersUiState.Success)?.items?.isEmpty() == true }
                assertTrue(runBlocking { withTimeout(10_000) { reminders.get(Source.SERVER).await().isEmpty } })
            }
        } finally {
            compose.runOnIdle { store.clear() }
            schedule.read().forEach { alarms.cancel(it.id) }
            photoFile.delete()
            firebase.delete()
        }
    }
}

private class ReminderPhotoPicker(private val uri: Uri) : ActivityResultRegistryOwner {
    override val activityResultRegistry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?
        ) {
            Handler(Looper.getMainLooper()).post {
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(uri))
            }
        }
    }
}
