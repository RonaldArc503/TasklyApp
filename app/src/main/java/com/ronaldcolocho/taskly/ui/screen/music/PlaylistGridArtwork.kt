package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.di.MediaEntryPoint
import com.ronaldcolocho.taskly.domain.model.MUSIC_PLAYLIST_COLLAGE_SIZE
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import dagger.hilt.android.EntryPointAccessors

@Composable
internal fun PlaylistGridArtwork(playlist: MusicPlaylist, collage: List<String>, modifier: Modifier = Modifier) {
    val appContext = LocalContext.current.applicationContext
    val imageLoader = remember(appContext) {
        EntryPointAccessors.fromApplication(appContext, MediaEntryPoint::class.java).playlistArtworkImageLoader()
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            playlist.isFavorites -> Icon(Icons.Default.Favorite, null, Modifier.size(46.dp), tint = Color.White)
            playlist.coverUrl.isNotBlank() -> AsyncImage(
                model = playlist.coverUrl,
                contentDescription = playlist.name,
                imageLoader = imageLoader,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            else -> key(collage) {
                var loaded by remember { mutableStateOf(emptySet<String>()) }
                val complete = loaded.size == MUSIC_PLAYLIST_COLLAGE_SIZE
                if (!complete) {
                    Icon(Icons.Default.LibraryMusic, null, Modifier.size(38.dp), tint = Color.White.copy(alpha = 0.85f))
                }
                if (collage.size == MUSIC_PLAYLIST_COLLAGE_SIZE) {
                    Column(Modifier.fillMaxSize().alpha(if (complete) 1f else 0f)) {
                        collage.chunked(2).forEach { covers ->
                            Row(Modifier.fillMaxWidth().weight(1f)) {
                                covers.forEach { url ->
                                    AsyncImage(
                                        model = url,
                                        contentDescription = null,
                                        imageLoader = imageLoader,
                                        modifier = Modifier.weight(1f).fillMaxHeight(),
                                        contentScale = ContentScale.Crop,
                                        onLoading = { loaded = loaded - url },
                                        onSuccess = { loaded = loaded + url },
                                        onError = { loaded = loaded - url }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
