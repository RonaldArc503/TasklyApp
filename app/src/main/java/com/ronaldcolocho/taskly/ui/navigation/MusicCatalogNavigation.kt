package com.ronaldcolocho.taskly.ui.navigation

import android.net.Uri
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.ui.screen.music.MusicCatalogDetailScreen
import com.ronaldcolocho.taskly.ui.screen.music.MusicMoodScreen

internal object MusicCatalogNavigation {
    const val mood = "music/catalog/mood/{params}?title={title}"
    const val detail = "music/catalog/detail/{browseId}?title={title}&byline={byline}&cover={cover}&artist={artist}"

    fun moodRoute(option: MusicMoodOption): String =
        "music/catalog/mood/${Uri.encode(option.params)}?title=${Uri.encode(option.title)}"

    fun detailRoute(entry: MusicMoodCollection): String =
        "music/catalog/detail/${Uri.encode(entry.browseId)}?title=${Uri.encode(entry.title)}" +
            "&byline=${Uri.encode(entry.byline)}&cover=${Uri.encode(entry.thumbnailUrl)}&artist=${Uri.encode(entry.albumArtist)}"
}

internal fun NavGraphBuilder.musicCatalogDestinations(
    navigation: NavController, controller: AudioPlayerController,
    onOpenPlayer: (String) -> Unit, onOpenCopy: (String) -> Unit
) {
    composable(MusicCatalogNavigation.mood, arguments = listOf(navArgument("params") { type = NavType.StringType },
        navArgument("title") { defaultValue = "" })) {
        MusicMoodScreen(controller, onBack = { navigation.popBackStack() },
            onOpenCollection = { navigation.navigate(MusicCatalogNavigation.detailRoute(it)) }, onOpenPlayer = onOpenPlayer)
    }
    composable(MusicCatalogNavigation.detail, arguments = listOf(navArgument("browseId") { type = NavType.StringType }) +
        listOf("title", "byline", "cover", "artist").map { name -> navArgument(name) { defaultValue = "" } }) {
        MusicCatalogDetailScreen(controller, onBack = { navigation.popBackStack() }, onOpenPlayer, onOpenCopy)
    }
}
