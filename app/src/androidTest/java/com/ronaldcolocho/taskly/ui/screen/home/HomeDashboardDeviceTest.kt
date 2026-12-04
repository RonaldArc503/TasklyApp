package com.ronaldcolocho.taskly.ui.screen.home

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.model.reminder.Reminder
import com.ronaldcolocho.taskly.ui.navigation.MainBottomBar
import com.ronaldcolocho.taskly.ui.navigation.Route
import com.ronaldcolocho.taskly.ui.state.HomeUiState
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class HomeDashboardDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun dashboardShowsLiveFieldsAndOpensTheSelectedItem() {
        val calls = mutableListOf<String>()
        val day = LocalDate.of(2026, 12, 2)
        val zone = ZoneId.systemDefault()
        fun date(offset: Long, hour: Int = 0) =
            day.plusDays(offset).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
        val state = HomeUiState.Success(
            currentUserId = "user",
            user = UserProfile("user", "Alex Rivera", phone = ""),
            pendingTasksCount = 0,
            recentConversation = ChatConversation(
                "group", listOf("user", "friend"), emptyMap(), 0, "Ya está listo",
                date(-3), date(-5), true, "Equipo"
            ),
            activeReminders = listOf(
                Reminder("insurance", "Renovar seguro", date(171)),
                Reminder("bag", "Preparar la mochila", date(1)),
                Reminder("calendar", "Revisar el calendario", date(6))
            )
        )

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        Scaffold(bottomBar = {
                            MainBottomBar(Route.Home, DarkHomeColors) { calls += "tab:${it.navigationRoute}" }
                        }) { insets ->
                            Box(Modifier.fillMaxSize().padding(insets)) {
                                HomeContent(state, date(0, 21), DarkHomeColors,
                                    onOpenTasks = { calls += "tasks" },
                                    onNewTask = { calls += "new-task" },
                                    onOpenChatList = { calls += "chats" },
                                    onOpenChat = { calls += "chat:$it" },
                                    onOpenReminders = { calls += "reminders" },
                                    onOpenReminder = { calls += "reminder:$it" },
                                    onNewReminder = { calls += "new-reminder" },
                                    onOpenMusic = { calls += "music" },
                                    onOpenProfile = { calls += "profile" }
                                )
                            }
                        }
                    }
                }
            }

            compose.onNodeWithText("Buenas noches").assertIsDisplayed()
            compose.onNodeWithText("Alex").assertIsDisplayed()
            val device = InstrumentationRegistry.getInstrumentation()
            val screenshot = compose.onRoot().captureToImage().asAndroidBitmap()
            File(device.targetContext.cacheDir, "home-dashboard.png").outputStream().use {
                screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            screenshot.recycle()
            compose.onNodeWithContentDescription("Avisos, 3 recordatorios activos").performClick()
            compose.onNodeWithContentDescription("Abrir perfil").performClick()
            compose.onNodeWithText("Ver recordatorio").performClick()
            compose.onNodeWithText("0 pendientes").performClick()
            compose.onNodeWithText("Nueva tarea").performClick()
            compose.onNodeWithText("Recordatorio").performClick()
            compose.onNodeWithText("Música").performClick()

            val list = compose.onNode(hasScrollAction())
            list.performScrollToNode(hasText("Ver chat"))
            compose.onNodeWithText("Ver chat").performClick()
            list.performScrollToNode(hasText("Equipo"))
            compose.onNodeWithText("Ya está listo").assertIsDisplayed()
            compose.onNodeWithText("29/11").assertIsDisplayed()
            compose.onNodeWithText("Equipo").performClick()

            list.performScrollToNode(hasText("Ver todos"))
            compose.onNodeWithText("Ver todos").performClick()
            list.performScrollToNode(hasText("6 días"))
            compose.onNodeWithText("6 días").performClick()
            compose.onNodeWithContentDescription("Perfil").performClick()

            compose.runOnIdle {
                assertEquals(listOf("reminders", "profile", "reminder:bag", "tasks", "new-task", "new-reminder",
                    "music", "chats", "chat:group", "reminders", "reminder:calendar", "tab:profile"), calls)
            }
        }
    }
}
