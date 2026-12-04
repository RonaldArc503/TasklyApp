package com.ronaldcolocho.taskly.ui.navigation

import android.app.Activity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ronaldcolocho.taskly.domain.model.MediaKind
import com.ronaldcolocho.taskly.domain.model.TaskStatus
import com.ronaldcolocho.taskly.ui.screen.auth.AuthScreen
import com.ronaldcolocho.taskly.ui.screen.auth.AuthViewModel
import com.ronaldcolocho.taskly.ui.screen.chat.AudioPlayerBar
import com.ronaldcolocho.taskly.ui.screen.chat.ChatListScreen
import com.ronaldcolocho.taskly.ui.screen.chat.NewChatScreen
import com.ronaldcolocho.taskly.ui.screen.chat.ChatScreen
import com.ronaldcolocho.taskly.ui.screen.chat.rememberAudioPlayerController
import com.ronaldcolocho.taskly.ui.screen.chat.rememberMediaDownloadManager
import com.ronaldcolocho.taskly.ui.screen.home.HomeScreen
import com.ronaldcolocho.taskly.ui.screen.home.HomeViewModel
import com.ronaldcolocho.taskly.ui.screen.home.DarkHomeColors
import com.ronaldcolocho.taskly.ui.screen.home.LightHomeColors
import com.ronaldcolocho.taskly.ui.screen.home.NetworkViewModel
import com.ronaldcolocho.taskly.ui.screen.home.PresenceViewModel
import com.ronaldcolocho.taskly.ui.screen.profile.AdjustProfilePhotoScreen
import com.ronaldcolocho.taskly.ui.screen.profile.EditProfileScreen
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileScreen
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileViewModel
import com.ronaldcolocho.taskly.ui.screen.reminders.ReminderEditorScreen
import com.ronaldcolocho.taskly.ui.screen.reminders.RemindersScreen
import com.ronaldcolocho.taskly.ui.screen.reminders.RemindersViewModel
import com.ronaldcolocho.taskly.ui.screen.tasks.TasksScreen
import com.ronaldcolocho.taskly.ui.state.AuthState
import com.ronaldcolocho.taskly.ui.theme.ChatColorScheme
import com.ronaldcolocho.taskly.ui.theme.ChatTypography
import com.ronaldcolocho.taskly.ui.theme.ProfileDarkColors
import com.ronaldcolocho.taskly.ui.screen.music.MusicNavigationChrome
import com.ronaldcolocho.taskly.ui.screen.music.MusicSection
import kotlinx.coroutines.flow.MutableStateFlow

sealed class Route(val route: String, val navigationRoute: String = route) {
    object Auth : Route("auth")
    object Home : Route("home")
    object Tasks : Route("tasks?tab={tab}&newTask={newTask}", navigationRoute = "tasks") {
        fun createRoute(status: TaskStatus, newTask: Boolean = false) =
            "tasks?tab=${status.name}&newTask=$newTask"
    }
    object ChatList : Route("chat_list")
    object ChatDetail : Route("chat/{convId}?messageId={messageId}&focusSaved={focusSaved}") {
        fun createRoute(convId: String, messageId: String? = null, focusSaved: Boolean = false): String {
            val query = buildList {
                messageId?.let { add("messageId=${android.net.Uri.encode(it)}") }
                if (focusSaved) add("focusSaved=true")
            }.joinToString("&")
            return "chat/$convId" + query.takeIf(String::isNotBlank)?.let { "?$it" }.orEmpty()
        }
    }
    object ChatThread : Route("chat_thread/{convId}/{threadRootId}") {
        fun createRoute(convId: String, threadRootId: String) =
            "chat_thread/${android.net.Uri.encode(convId)}/${android.net.Uri.encode(threadRootId)}"
    }
    object GlobalChatSearch : Route("chat_search")
    object NewChat : Route("chat_new?groupId={groupId}") {
        fun createRoute(groupId: String? = null) =
            "chat_new" + groupId?.let { "?groupId=${android.net.Uri.encode(it)}" }.orEmpty()
    }
    object ChatInfo : Route("chat_info/{convId}?media={media}") {
        fun createRoute(convId: String, media: Boolean = false) = "chat_info/${android.net.Uri.encode(convId)}?media=$media"
    }
    object Reminders : Route("reminders?reminderId={reminderId}", navigationRoute = "reminders") {
        fun createRoute(id: String) = "reminders?reminderId=${android.net.Uri.encode(id)}"
    }
    object ReminderEditor : Route("reminders/editor?reminderId={reminderId}") {
        fun createRoute(id: String? = null) =
            "reminders/editor" + id?.let { "?reminderId=${android.net.Uri.encode(it)}" }.orEmpty()
    }
    object Saved : Route("saved")
    object Profile : Route("profile")
    object EditProfile : Route("profile/edit")
    object AdjustProfilePhoto : Route("profile/photo/{uri}") {
        fun createRoute(uri: android.net.Uri) = "profile/photo/${android.net.Uri.encode(uri.toString())}"
    }
    object Settings : Route("settings")
    object Converter : Route("converter")
    object ClipboardShelf : Route("clipboard_shelf")
    object Music : Route("music")
    object MusicPlaylist : Route("music/playlist/{playlistId}") {
        fun createRoute(playlistId: String) = "music/playlist/$playlistId"
    }
    /** Full-screen "Marea" player. Accepts an optional playlistName query param. */
    object MusicPlayer : Route("music/player?playlistName={playlistName}") {
        fun createRoute(playlistName: String = "") =
            "music/player?playlistName=${android.net.Uri.encode(playlistName)}"
    }
}

@Composable
fun AppNavigation(
    sharedUrl: String? = null,
    onSharedUrlHandled: (String) -> Unit = {},
    openPlaylistId: String? = null,
    onPlaylistOpened: () -> Unit = {}
) {
    val authViewModel: AuthViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsStateWithLifecycle()

    when (authState) {
        AuthState.Uninitialized -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        AuthState.LoggedOut -> {
            AuthScreen()
        }
        AuthState.LoggedIn -> {
            MainScaffold(sharedUrl, onSharedUrlHandled, openPlaylistId, onPlaylistOpened)
        }
    }
}

@Composable
private fun MainScaffold(
    sharedUrl: String?,
    onSharedUrlHandled: (String) -> Unit,
    openPlaylistId: String?,
    onPlaylistOpened: () -> Unit
) {
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val audioController = rememberAudioPlayerController()
    val mediaManager = rememberMediaDownloadManager()
    val presenceViewModel: PresenceViewModel = hiltViewModel()
    val lifecycleOwner = LocalLifecycleOwner.current
    val networkViewModel: NetworkViewModel = hiltViewModel()
    val isOnline by networkViewModel.isOnline.collectAsStateWithLifecycle()

    LaunchedEffect(sharedUrl) {
        sharedUrl ?: return@LaunchedEffect
        navController.navigate(Route.Converter.route) {
            launchSingleTop = true
        }
        navController.getBackStackEntry(Route.Converter.route)
            .savedStateHandle[SHARED_URL_KEY] = sharedUrl
        onSharedUrlHandled(sharedUrl)
    }

    LaunchedEffect(openPlaylistId) {
        openPlaylistId ?: return@LaunchedEffect
        navController.navigate(Route.MusicPlaylist.createRoute(openPlaylistId))
        onPlaylistOpened()
    }

    LaunchedEffect(Unit) {
        audioController.setTrackResolver { track -> mediaManager.fileFor(track.id, MediaKind.AUDIO) }
        audioController.setEnsureTrack { track ->
            mediaManager.awaitLocalFile(track.id, track.url, MediaKind.AUDIO)
        }
    }

    DisposableEffect(lifecycleOwner, presenceViewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> presenceViewModel.start()
                Lifecycle.Event.ON_STOP -> presenceViewModel.stop()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            presenceViewModel.start()
        }
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            presenceViewModel.stop()
        }
    }

    val mainTab = mainTabFor(currentDestination?.route)
    val isMusicBrowseRoute = currentDestination?.route in listOf(Route.Music.route, Route.MusicPlaylist.route,
        MusicCatalogNavigation.mood, MusicCatalogNavigation.detail)
    val musicRootEntry = when (currentDestination?.route) {
        Route.Music.route -> navBackStackEntry
        Route.MusicPlaylist.route, MusicCatalogNavigation.mood, MusicCatalogNavigation.detail ->
            runCatching { navController.getBackStackEntry(Route.Music.route) }.getOrNull()
        else -> null
    }
    val musicSectionFlow = remember(musicRootEntry) {
        musicRootEntry?.savedStateHandle?.getStateFlow("music_section", MusicSection.HOME.name)
            ?: MutableStateFlow(MusicSection.HOME.name)
    }
    val musicSectionName by musicSectionFlow.collectAsStateWithLifecycle()
    val musicSection = MusicSection.entries.firstOrNull { it.name == musicSectionName } ?: MusicSection.HOME
    val selectMusicSection: (MusicSection) -> Unit = { section ->
        if (currentDestination?.route != Route.Music.route) {
            navController.navigate(Route.Music.route) {
                if (musicRootEntry != null) popUpTo(Route.Music.route)
                else popUpTo(Route.MusicPlaylist.route) { inclusive = true }
                launchSingleTop = true
            }
        }
        navController.getBackStackEntry(Route.Music.route).savedStateHandle["music_section"] = section.name
    }

    val navigateToTopLevel: (Route) -> Unit = { route ->
        navController.navigate(route.navigationRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }
    val openPendingTasks: (Boolean) -> Unit = { newTask ->
        navController.navigate(Route.Tasks.createRoute(TaskStatus.TODO, newTask)) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
        }
    }

    val isHome = mainTab == Route.Home
    val isChatRoute = currentDestination?.route?.startsWith("chat") == true
    val usesProfileColors = currentDestination?.route in listOf(
        Route.Profile.route, Route.EditProfile.route, Route.AdjustProfilePhoto.route, Route.Settings.route,
        Route.Reminders.route, Route.ReminderEditor.route
    )
    val baseColors = MaterialTheme.colorScheme
    val homeColors = if (baseColors.background.luminance() < 0.5f) DarkHomeColors else LightHomeColors
    val activeColorScheme = when {
        isHome -> baseColors.copy(background = homeColors.background)
        isChatRoute -> ChatColorScheme
        usesProfileColors && baseColors.background.luminance() < 0.5f -> ProfileDarkColors
        else -> baseColors
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = activeColorScheme.background.toArgb()
        window.navigationBarColor = activeColorScheme.background.toArgb()
        val darkIcons = activeColorScheme.background.luminance() > 0.5f
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = darkIcons
            isAppearanceLightNavigationBars = darkIcons
        }
    }
    val isChatList = currentDestination?.route == Route.ChatList.route
    val isNewChat = currentDestination?.route == Route.NewChat.route
    val useChatTypography = isChatList || currentDestination?.route == Route.GlobalChatSearch.route ||
        currentDestination?.route == Route.ChatDetail.route || currentDestination?.route == Route.ChatThread.route || isNewChat
    MaterialTheme(
        colorScheme = activeColorScheme,
        typography = if (useChatTypography) ChatTypography else MaterialTheme.typography
    ) {
    Scaffold(
        bottomBar = {
            if (isMusicBrowseRoute) {
                MusicNavigationChrome(
                    controller = audioController,
                    selected = if (currentDestination?.route == Route.MusicPlaylist.route) MusicSection.PLAYLISTS else musicSection,
                    onSelect = selectMusicSection,
                    onOpenPlayer = { navController.navigate(Route.MusicPlayer.createRoute("Música")) },
                    playlistDetail = currentDestination?.route == Route.MusicPlaylist.route
                )
            } else if (mainTab != null) {
                val graphEntry = remember(navController, navBackStackEntry) {
                    navController.getBackStackEntry(navController.graph.id)
                }
                val homeViewModel: HomeViewModel = hiltViewModel(graphEntry)
                val activeReminders by homeViewModel.activeReminderCount.collectAsStateWithLifecycle(initialValue = 0)
                MainBottomBar(mainTab, homeColors, activeReminders, navigateToTopLevel)
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
        ) {
            val isChatScreen = isChatRoute
            if (!isOnline) {
                OfflineBanner()
            }
            if (isChatScreen && !isNewChat) {
                AudioPlayerBar(
                    controller = audioController,
                    onOpenPlayer = {
                        val currentTrack = audioController.state.value.currentTrack
                        val title = currentTrack?.name ?: "Música"
                        navController.navigate(Route.MusicPlayer.createRoute(title))
                    }
                )
            }
            NavHost(
                navController = navController,
                startDestination = Route.Home.route,
                modifier = Modifier.weight(1f)
            ) {
                composable(Route.Home.route) { entry ->
                    val graphEntry = remember(navController, entry) {
                        navController.getBackStackEntry(navController.graph.id)
                    }
                    HomeScreen(
                        onOpenTasks = { openPendingTasks(false) },
                        onNewTask = { openPendingTasks(true) },
                        onOpenProfile = { navigateToTopLevel(Route.Profile) },
                        onOpenChatList = { navigateToTopLevel(Route.ChatList) },
                        onOpenChat = { convId -> navController.navigate(Route.ChatDetail.createRoute(convId)) },
                        onOpenReminders = { navigateToTopLevel(Route.Reminders) },
                        onOpenReminder = { id -> navController.navigate(Route.Reminders.createRoute(id)) },
                        onNewReminder = {
                            navigateToTopLevel(Route.Reminders)
                            navController.navigate(Route.ReminderEditor.createRoute())
                        },
                        onOpenMusic = { navController.navigate(Route.Music.route) { launchSingleTop = true } },
                        colors = homeColors,
                        viewModel = hiltViewModel(graphEntry)
                    )
                }
                composable(
                    route = Route.Tasks.route,
                    arguments = listOf(
                        navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("newTask") { type = NavType.BoolType; defaultValue = false }
                    )
                ) { entry ->
                    TasksScreen(
                        initialTab = entry.arguments?.getString("tab"),
                        focusNewTask = entry.arguments?.getBoolean("newTask") == true
                    )
                }
                composable(Route.ChatList.route) {
                    ChatListScreen(
                        onNavigateToChat = { convId -> navController.navigate(Route.ChatDetail.createRoute(convId)) },
                        onNavigateToGlobalSearch = { navController.navigate(Route.GlobalChatSearch.route) },
                        onNewChat = { navController.navigate(Route.NewChat.createRoute()) }
                    )
                }
                composable(Route.NewChat.route,
                    arguments = listOf(navArgument("groupId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    NewChatScreen(
                        groupId = entry.arguments?.getString("groupId"),
                        onBack = { navController.popBackStack() },
                        onOpenChat = { conversationId ->
                            navController.navigate(Route.ChatDetail.createRoute(conversationId)) {
                                popUpTo(entry.destination.id) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                    )
                }
                composable(Route.GlobalChatSearch.route) {
                    com.ronaldcolocho.taskly.ui.screen.chat.GlobalChatSearchScreen(
                        onBack = { navController.popBackStack() },
                        onOpenResult = { conversationId, messageId ->
                            navController.navigate(Route.ChatDetail.createRoute(conversationId, messageId))
                        }
                    )
                }
                composable(
                    route = Route.ChatDetail.route,
                    arguments = listOf(
                        navArgument("convId") { type = NavType.StringType },
                        navArgument("messageId") { type = NavType.StringType; nullable = true; defaultValue = null },
                        navArgument("focusSaved") { type = NavType.BoolType; defaultValue = false }
                    ),
                    enterTransition = {
                        androidx.compose.animation.slideInHorizontally(
                            initialOffsetX = { fullWidth -> fullWidth },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 220,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    },
                    exitTransition = {
                        androidx.compose.animation.slideOutHorizontally(
                            targetOffsetX = { fullWidth -> fullWidth },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 220,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    }
                ) {
                    ChatScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToInfo = { convId -> navController.navigate(Route.ChatInfo.createRoute(convId)) },
                        onNavigateToMedia = { convId -> navController.navigate(Route.ChatInfo.createRoute(convId, media = true)) },
                        onNavigateToThread = { convId, rootId ->
                            navController.navigate(Route.ChatThread.createRoute(convId, rootId))
                        }
                    )
                }
                composable(
                    route = Route.ChatThread.route,
                    arguments = listOf(
                        navArgument("convId") { type = NavType.StringType },
                        navArgument("threadRootId") { type = NavType.StringType }
                    )
                ) { entry ->
                    ChatScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToInfo = { convId -> navController.navigate(Route.ChatInfo.createRoute(convId)) },
                        threadRootMessageId = entry.arguments?.getString("threadRootId")
                    )
                }
                composable(
                    route = Route.ChatInfo.route,
                    arguments = listOf(
                        navArgument("convId") { type = NavType.StringType },
                        navArgument("media") { type = NavType.BoolType; defaultValue = false }
                    ),
                    enterTransition = {
                        androidx.compose.animation.slideInVertically(
                            initialOffsetY = { fullHeight -> -fullHeight },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 220,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    },
                    exitTransition = {
                        androidx.compose.animation.slideOutVertically(
                            targetOffsetY = { fullHeight -> -fullHeight },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 220,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    }
                ) {
                    com.ronaldcolocho.taskly.ui.screen.chatinfo.ChatInfoScreen(
                        openMedia = it.arguments?.getBoolean("media") == true,
                        onNavigateBack = { navController.popBackStack() },
                        onAddMembers = { conversationId -> navController.navigate(Route.NewChat.createRoute(conversationId)) },
                        onOpenGroupFiles = { conversationId -> navController.navigate(Route.ChatInfo.createRoute(conversationId, media = true)) },
                        onGroupClosed = {
                            if (!navController.popBackStack(Route.ChatList.route, inclusive = false)) {
                                navigateToTopLevel(Route.ChatList)
                            }
                        },
                        onChatAction = { action ->
                            navController.previousBackStackEntry?.savedStateHandle?.set("chatProfileAction", action)
                            navController.popBackStack()
                        },
                        audioController = audioController,
                        mediaManager = mediaManager
                    )
                }
                composable(
                    route = Route.Reminders.route,
                    arguments = listOf(androidx.navigation.navArgument("reminderId") { nullable = true; defaultValue = null }),
                    deepLinks = listOf(androidx.navigation.navDeepLink { uriPattern = "taskly://reminders?reminderId={reminderId}" })
                ) { entry ->
                    RemindersScreen(
                        onNewReminder = { navController.navigate(Route.ReminderEditor.createRoute()) },
                        onEditReminder = { navController.navigate(Route.ReminderEditor.createRoute(it)) },
                        highlightReminderId = entry.arguments?.getString("reminderId")
                    )
                }
                composable(
                    route = Route.ReminderEditor.route,
                    arguments = listOf(navArgument("reminderId") { type = NavType.StringType; nullable = true; defaultValue = null })
                ) { entry ->
                    val listEntry = remember(entry) { navController.getBackStackEntry(Route.Reminders.route) }
                    val remindersViewModel: RemindersViewModel = hiltViewModel(listEntry)
                    ReminderEditorScreen(
                        reminderId = entry.arguments?.getString("reminderId"),
                        viewModel = remindersViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Route.Saved.route) {
                    com.ronaldcolocho.taskly.ui.screen.saved.SavedScreen(
                        onNavigateBack = { navController.popBackStack() },
                        onNavigateToChat = { convId, messageId ->
                            navController.navigate(Route.ChatDetail.createRoute(convId, messageId, focusSaved = messageId != null))
                        }
                    )
                }
                composable(Route.Converter.route) { entry ->
                    val sharedUrl = remember(entry) {
                        entry.savedStateHandle.remove<String>(SHARED_URL_KEY)
                    }
                    com.ronaldcolocho.taskly.ui.screen.converter.ConverterScreen(
                        sharedUrl = sharedUrl,
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
                composable(Route.Profile.route) {
                    ProfileScreen(
                        onLogout = { },
                        onEdit = { navController.navigate(Route.EditProfile.route) },
                        onNavigateToSaved = { navController.navigate(Route.Saved.route) },
                        onNavigateToConverter = { navController.navigate(Route.Converter.route) },
                        onNavigateToSettings = { navController.navigate(Route.Settings.route) },
                        onNavigateToMusic = { navController.navigate(Route.Music.route) },
                        onNavigateToClipboard = { navController.navigate(Route.ClipboardShelf.route) }
                    )
                }
                composable(Route.EditProfile.route) { entry ->
                    val profileEntry = remember(entry) { navController.getBackStackEntry(Route.Profile.route) }
                    val profileViewModel: ProfileViewModel = hiltViewModel(profileEntry)
                    EditProfileScreen(
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() },
                        onAdjustPhoto = { navController.navigate(Route.AdjustProfilePhoto.createRoute(it)) }
                    )
                }
                composable(
                    route = Route.AdjustProfilePhoto.route,
                    arguments = listOf(navArgument("uri") { type = NavType.StringType })
                ) { entry ->
                    val profileEntry = remember(entry) { navController.getBackStackEntry(Route.Profile.route) }
                    val profileViewModel: ProfileViewModel = hiltViewModel(profileEntry)
                    AdjustProfilePhotoScreen(
                        initialPhoto = android.net.Uri.parse(entry.arguments?.getString("uri").orEmpty()),
                        viewModel = profileViewModel,
                        onBack = { navController.popBackStack() }
                    )
                }
                composable(Route.ClipboardShelf.route) {
                    com.ronaldcolocho.taskly.ui.screen.clipboard.ClipboardShelfScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
                composable(Route.Settings.route) {
                    com.ronaldcolocho.taskly.ui.screen.settings.SettingsScreen(
                        onNavigateBack = { navController.popBackStack() }
                    )
                }
                composable(Route.Music.route) { musicEntry ->
                    val sectionFlow = remember(musicEntry) {
                        musicEntry.savedStateHandle.getStateFlow("music_section", MusicSection.HOME.name)
                    }
                    val sectionName by sectionFlow.collectAsStateWithLifecycle()
                    com.ronaldcolocho.taskly.ui.screen.music.MusicScreen(
                        audioController = audioController,
                        selectedSection = MusicSection.entries.firstOrNull { it.name == sectionName } ?: MusicSection.HOME,
                        onSectionSelected = selectMusicSection,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenPlaylist = { id -> navController.navigate(Route.MusicPlaylist.createRoute(id)) },
                        onOpenMood = { navController.navigate(MusicCatalogNavigation.moodRoute(it)) },
                        onOpenCatalog = { navController.navigate(MusicCatalogNavigation.detailRoute(it)) },
                        onOpenConverter = { navController.navigate(Route.Converter.route) },
                        onOpenPlayer = { name -> navController.navigate(Route.MusicPlayer.createRoute(name)) }
                    )
                }
                musicCatalogDestinations(navController, audioController,
                    onOpenPlayer = { name -> navController.navigate(Route.MusicPlayer.createRoute(name)) },
                    onOpenCopy = { id -> navController.navigate(Route.MusicPlaylist.createRoute(id)) })
                composable(
                    Route.MusicPlaylist.route,
                    arguments = listOf(navArgument("playlistId") { type = NavType.StringType })
                ) {
                    com.ronaldcolocho.taskly.ui.screen.music.PlaylistDetailScreen(
                        audioController = audioController,
                        onNavigateBack = { navController.popBackStack() },
                        onOpenPlayer = { name -> navController.navigate(Route.MusicPlayer.createRoute(name)) }
                    )
                }
                composable(
                    route = Route.MusicPlayer.route,
                    arguments = listOf(
                        navArgument("playlistName") {
                            type         = NavType.StringType
                            nullable     = true
                            defaultValue = null
                        }
                    ),
                    enterTransition = {
                        androidx.compose.animation.slideInVertically(
                            initialOffsetY = { fullHeight -> fullHeight },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 280,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    },
                    exitTransition = {
                        androidx.compose.animation.slideOutVertically(
                            targetOffsetY = { fullHeight -> fullHeight },
                            animationSpec = androidx.compose.animation.core.tween(
                                durationMillis = 250,
                                easing = androidx.compose.animation.core.FastOutSlowInEasing
                            )
                        )
                    }
                ) { entry ->
                    val playlistName = entry.arguments
                        ?.getString("playlistName")
                        ?.let { android.net.Uri.decode(it) }
                        ?: "Mi lista"
                    com.ronaldcolocho.taskly.ui.screen.music.MusicPlayerScreen(
                        audioController = audioController,
                        playlistName    = playlistName,
                        darkTheme       = androidx.compose.foundation.isSystemInDarkTheme(),
                        onNavigateBack  = { navController.popBackStack() }
                    )
                }
            }
        }
    }
    }
}

private const val SHARED_URL_KEY = "shared_url"

@Composable
private fun OfflineBanner() {
    var isVisible by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    
    androidx.compose.runtime.LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(2000)
        isVisible = false
    }

    if (isVisible) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.15f)
        ) {
            Text(
                text = "Sin conexión. Los cambios se sincronizarán cuando vuelvas a estar en línea.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }
    }
}
