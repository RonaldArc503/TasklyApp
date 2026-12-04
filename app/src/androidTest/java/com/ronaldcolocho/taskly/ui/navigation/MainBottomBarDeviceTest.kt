package com.ronaldcolocho.taskly.ui.navigation

import android.graphics.Bitmap
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.ronaldcolocho.taskly.MainActivity
import com.ronaldcolocho.taskly.ui.screen.home.DarkHomeColors
import com.ronaldcolocho.taskly.ui.theme.TasklyTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MainBottomBarDeviceTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun followsAllFiveRoutesAndKeepsTheAvisosBadge() {
        val count = mutableIntStateOf(3)
        val compactWithLargeText = mutableStateOf(false)
        lateinit var nav: NavHostController
        val badge = "Avisos, 3 recordatorios activos"
        val tabs = listOf("Inicio", "Tareas", "Chat", badge, "Perfil")
        val bar = compose.onNodeWithTag("main-bottom-bar")

        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    TasklyTheme {
                        val controller = rememberNavController()
                        nav = controller
                        val entry by controller.currentBackStackEntryAsState()
                        val selected = mainTabFor(entry?.destination?.route)
                        Scaffold(
                            containerColor = DarkHomeColors.background,
                            bottomBar = {
                                if (selected != null) {
                                    val density = LocalDensity.current
                                    val compact = compactWithLargeText.value
                                    val testDensity = if (compact) Density(density.density, 1.75f) else density
                                    val width = if (compact) Modifier.widthIn(max = 320.dp) else Modifier
                                    CompositionLocalProvider(LocalDensity provides testDensity) {
                                        Box(width.testTag("main-bottom-bar")) {
                                            MainBottomBar(selected, DarkHomeColors, count.intValue) { tab ->
                                                controller.navigate(tab.navigationRoute) {
                                                    popUpTo(controller.graph.findStartDestination().id) { saveState = true }
                                                    restoreState = true
                                                    launchSingleTop = true
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        ) { padding ->
                            NavHost(controller, Route.Home.route, Modifier.fillMaxSize().padding(padding)) {
                                composable(Route.Home.route) {}
                                composable(Route.Tasks.route, arguments = listOf(
                                    navArgument("tab") { nullable = true; defaultValue = null },
                                    navArgument("newTask") { type = NavType.BoolType; defaultValue = false }
                                )) {}
                                composable(Route.ChatList.route) {}
                                composable(Route.Reminders.route, arguments = listOf(
                                    navArgument("reminderId") { nullable = true; defaultValue = null }
                                )) {}
                                composable(Route.Profile.route) {}
                                composable(Route.Music.route) {}
                            }
                        }
                    }
                }
            }

            val graphId = compose.runOnIdle { nav.getBackStackEntry(nav.graph.id).id }
            val standardBounds = bar.getUnclippedBoundsInRoot()
            tabs.forEachIndexed { index, name ->
                compose.onNodeWithContentDescription(name).performClick().assertIsSelected()
                assertEquals("Standard menu bounds after selecting $name", standardBounds, bar.getUnclippedBoundsInRoot())
                tabs.filterNot { it == name }.forEach { other ->
                    compose.onNodeWithContentDescription(other).assertIsNotSelected()
                }
                compose.onNodeWithContentDescription(badge).assertIsDisplayed()
                if (InstrumentationRegistry.getArguments().getString("captureMenu") == "true") {
                    val context = InstrumentationRegistry.getInstrumentation().targetContext
                    val bitmap = compose.onNodeWithTag("main-bottom-bar").captureToImage().asAndroidBitmap()
                    File(context.cacheDir, "main-menu-$index.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    bitmap.recycle()
                }
            }

            compose.runOnIdle { compactWithLargeText.value = true }
            val compactBounds = bar.getUnclippedBoundsInRoot()
            tabs.forEach { name ->
                compose.onNodeWithContentDescription(name).performClick().assertIsSelected()
                assertEquals("Compact menu bounds after selecting $name", compactBounds, bar.getUnclippedBoundsInRoot())
            }

            compose.runOnIdle {
                assertEquals(graphId, nav.getBackStackEntry(nav.graph.id).id)
                count.intValue = 0
            }
            compose.onNodeWithContentDescription(badge).assertDoesNotExist()
            compose.onNodeWithContentDescription("Avisos").assertIsDisplayed()
            compose.runOnIdle { nav.navigate(Route.Music.route) }
            compose.onNodeWithTag("main-bottom-bar").assertDoesNotExist()
        }
    }
}
