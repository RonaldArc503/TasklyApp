package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicMoodGroup
import com.ronaldcolocho.taskly.domain.model.MusicMoodOption
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque
import com.ronaldcolocho.taskly.ui.theme.MareaBackgroundLight
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceDark
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceLight
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryDark
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryLight
import com.ronaldcolocho.taskly.ui.theme.MareaSurfaceLight

@Composable
internal fun MusicMoodsBlock(
    result: Result<List<MusicMoodGroup>>?, colors: MusicHomeColors,
    onRetry: () -> Unit, onOption: (MusicMoodOption) -> Unit
) {
    val groups = result?.getOrNull().orEmpty()
    Column {
        MusicHomeHeading("Estado de ánimo y géneros", colors, "Reintentar".takeIf { result?.isFailure == true }, onRetry)
        when {
            result == null -> MusicCatalogProgress(colors)
            result.isFailure -> MusicCatalogMessage("No se pudieron cargar las categorías.", colors)
            groups.isEmpty() -> MusicCatalogMessage("No hay categorías disponibles en este momento.", colors)
            else -> groups.forEach { group ->
                Text(group.title, color = colors.secondary, fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    modifier = Modifier.padding(start = 18.dp, top = 6.dp, bottom = 8.dp))
                LazyRow(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(group.options, key = MusicMoodOption::params) { option ->
                        val shape = RoundedCornerShape(15.dp)
                        Text(option.title, color = colors.text, fontFamily = BricolageGrotesque,
                            fontWeight = FontWeight.Bold, fontSize = 14.sp,
                            modifier = Modifier.clip(shape).background(colors.surface)
                                .border(1.dp, colors.accent.copy(alpha = 0.24f), shape)
                                .clickable(role = Role.Button, onClickLabel = "Abrir categoría", onClick = { onOption(option) })
                                .heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 14.dp))
                    }
                }
            }
        }
    }
}

@Composable
internal fun MusicMoodScreen(
    controller: AudioPlayerController, onBack: () -> Unit,
    onOpenCollection: (MusicMoodCollection) -> Unit, onOpenPlayer: (String) -> Unit,
    viewModel: MusicMoodPageViewModel = hiltViewModel(), trackActions: MusicTrackActionsViewModel = hiltViewModel()
) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) MusicHomeColors(MusicHomeSurface, MareaOnSurfaceDark, MareaSecondaryDark, MusicHomeAccent)
        else MusicHomeColors(MareaSurfaceLight, MareaOnSurfaceLight, MareaSecondaryLight, MusicHomeAccentLight)
    val player by controller.state.collectAsStateWithLifecycle()
    val result by viewModel.shelves.collectAsStateWithLifecycle()
    val shelves = result?.getOrNull().orEmpty()
    var selectedTrack by remember { mutableStateOf<MusicTrack?>(null) }
    MusicPlaylistPickerSheet(selectedTrack, trackActions) { selectedTrack = null }
    Column(
        Modifier.fillMaxSize().background(if (dark) MusicHomeBackground else MareaBackgroundLight)
    ) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = colors.text) }
            MusicHomeHeading(viewModel.title, colors, "Reintentar".takeIf { result?.isFailure == true }, viewModel::retry)
        }
        LazyColumn(state = rememberLazyListState(), contentPadding = PaddingValues(bottom = 20.dp),
            modifier = Modifier.testTag("music_catalog_collection")) {
            val portrait = viewModel.artist?.thumbnailUrl.orEmpty()
            if (portrait.isNotBlank()) item("artist_portrait") {
                AsyncImage(portrait, null, Modifier.padding(start = 18.dp, top = 8.dp, bottom = 12.dp)
                    .size(104.dp).clip(CircleShape), contentScale = ContentScale.Crop)
            }
            if (shelves.isEmpty()) item("category_status") {
                when {
                    result == null -> MusicCatalogProgress(colors)
                    result?.isFailure == true -> MusicCatalogMessage(
                        if (viewModel.artist != null) "No se pudo cargar el artista." else "No se pudo cargar la colección.", colors)
                    else -> MusicCatalogMessage("No hay contenido disponible.", colors)
                }
            }
            shelves.forEachIndexed { index, shelf ->
                if (shelf.tracks.isNotEmpty()) item("songs_$index") {
                    MusicHomeSongShelf(shelf.title, shelf.tracks, player.currentTrack?.id, colors,
                        onTrack = { song ->
                            playTracks(controller, shelf.tracks, song, allowRelatedAutoplay = false)
                            onOpenPlayer(viewModel.title)
                        }, onNext = { controller.addToQueueNext(it.toAudioTrack()) },
                        onEnd = { controller.addToQueueEnd(it.toAudioTrack()) }, onAdd = { selectedTrack = it })
                }
                if (shelf.collections.isNotEmpty()) item("collections_$index") {
                    if (shelf.tracks.isEmpty()) MusicHomeHeading(shelf.title, colors)
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(shelf.collections, key = MusicMoodCollection::browseId) { entry ->
                            MusicCatalogCard(entry.title, entry.byline, entry.thumbnailUrl, colors, "Abrir lista o álbum") {
                                onOpenCollection(entry)
                            }
                        }
                    }
                }
            }
        }
    }
}
