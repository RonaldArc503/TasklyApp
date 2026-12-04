package com.ronaldcolocho.taskly.ui.navigation

import android.net.Uri
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.data.music.musicArtistBrowseId
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.ui.screen.music.MusicCatalogDetailScreen
import com.ronaldcolocho.taskly.ui.screen.music.MusicMoodScreen

internal object MusicCatalogNavigation {
    const val mood = "music/catalog/mood/{params}?title={title}"
    const val artist = "music/catalog/artist/{artistId}?title={title}&cover={cover}"
    const val detail = "music/catalog/detail/{browseId}?title={title}&byline={byline}&cover={cover}&artist={artist}"

    fun moodRoute(option: MusicMoodOption): String =
        "music/catalog/mood/${Uri.encode(option.params)}?title=${Uri.encode(option.title)}"

    fun detailRoute(entry: MusicMoodCollection): String {
        val id = Uri.encode(entry.browseId)
        val title = Uri.encode(entry.title)
        val cover = Uri.encode(entry.thumbnailUrl)
        if (musicArtistBrowseId.matches(entry.browseId)) {
            return "music/catalog/artist/$id?title=$title&cover=$cover"
        }
        return "music/catalog/detail/$id?title=$title&byline=${Uri.encode(entry.byline)}" +
            "&cover=$cover&artist=${Uri.encode(entry.albumArtist)}"
    }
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
    composable(MusicCatalogNavigation.artist, arguments = listOf(navArgument("artistId") { type = NavType.StringType },
        navArgument("title") { defaultValue = "" }, navArgument("cover") { defaultValue = "" })) {
        MusicMoodScreen(controller, onBack = { navigation.popBackStack() },
            onOpenCollection = { navigation.navigate(MusicCatalogNavigation.detailRoute(it)) }, onOpenPlayer = onOpenPlayer)
    }
    composable(MusicCatalogNavigation.detail, arguments = listOf(navArgument("browseId") { type = NavType.StringType }) +
        listOf("title", "byline", "cover", "artist").map { name -> navArgument(name) { defaultValue = "" } }) {
        MusicCatalogDetailScreen(controller, onBack = { navigation.popBackStack() }, onOpenPlayer, onOpenCopy)
    }
}
