package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.data.music.searchCategory
import com.ronaldcolocho.taskly.domain.model.MusicMoodCollection
import com.ronaldcolocho.taskly.domain.model.MusicPlaylist
import com.ronaldcolocho.taskly.domain.model.MusicSearchCategory
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.ChatFont

internal val DiscoverAccent = Color(0xFF86D3B0)
internal val DiscoverMuted = Color(0xFF9EAFBE)
private val DiscoverSurface = Color(0xFF14293F)
private val DiscoverOutline = Color(0xFF23415B)
private val DiscoverOnAccent = Color(0xFF092D24)
private val DiscoverBackground = listOf(Color(0xFF183240), Color(0xFF0B192A), Color(0xFF0A1524))
private val SearchCategories = listOf(
    MusicSearchCategory.ALL to 72.dp,
    MusicSearchCategory.SONGS to 108.dp,
    MusicSearchCategory.VIDEOS to 77.dp,
    MusicSearchCategory.ARTISTS to 91.dp,
    MusicSearchCategory.ALBUMS to 94.dp,
    MusicSearchCategory.PLAYLISTS to 76.dp
)
private val GenreColors = listOf(
    0xFFE9540D to 0xFFB6243B, 0xFFCC3D99 to 0xFF713CCC, 0xFF383F4E to 0xFF131722,
    0xFF0D9273 to 0xFF096368, 0xFF367CF4 to 0xFF2047BC, 0xFFE58326 to 0xFFAA4922,
    0xFFD84B69 to 0xFF902F51, 0xFF4C5368 to 0xFF222B3D, 0xFFB46E88 to 0xFF693B73
)
private val TrendColors = listOf(GenreColors[0], GenreColors[4], GenreColors[3], GenreColors[5], GenreColors[1])
private val CoverColors = listOf(
    0xFFE83A24 to 0xFF831D11, 0xFFD1CDC5 to 0xFF88847D, 0xFF283340 to 0xFF131820,
    0xFFAB7A4B to 0xFF402B1A, 0xFFBE9871 to 0xFF664225
)

internal fun discoverCoverBrush(trackId: String): Brush =
    gradient(CoverColors[trackId.hashCode().mod(CoverColors.size)])

private fun gradient(colors: Pair<Long, Long>) = Brush.linearGradient(listOf(Color(colors.first), Color(colors.second)))

@Composable
internal fun MusicDiscoverTab(
    state: MusicDiscoverState,
    playlists: List<MusicPlaylist>,
    selectingDjSong: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onCategory: (MusicSearchCategory) -> Unit,
    onClearRecents: () -> Unit,
    onRemoveRecent: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenCatalog: (MusicMoodCollection) -> Unit,
    onPlayTrend: (TrendingMusicCard) -> Unit,
    renderTrack: @Composable (MusicTrack, Modifier) -> Unit
) {
    val showingResults = state.query.isNotEmpty()
    val searchStart by animateDpAsState(if (showingResults) 8.dp else 16.dp, tween(180), label = "searchStart")
    val searchEnd by animateDpAsState(if (showingResults) 12.dp else 16.dp, tween(180), label = "searchEnd")
    val searchTop by animateDpAsState(if (showingResults) 14.dp else 0.dp, tween(180), label = "searchTop")
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    var expandedRecents by rememberSaveable { mutableStateOf(false) }
    var expandedTrends by rememberSaveable { mutableStateOf(false) }
    val homeScroll = rememberLazyListState()
    val closeResults = {
        focus.clearFocus()
        keyboard?.hide()
        if (selectingDjSong) onBack() else onQueryChange("")
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, containerColor = Color.Transparent) { padding ->
        Column(
            Modifier.fillMaxSize()
                .background(Brush.verticalGradient(0f to DiscoverBackground[0], 0.72f to DiscoverBackground[1], 1f to DiscoverBackground[2]))
                .padding(padding)
                .consumeWindowInsets(padding)
                .statusBarsPadding()
        ) {
            AnimatedVisibility(
                visible = !showingResults,
                enter = expandVertically(tween(180)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(120))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.size(48.dp).background(DiscoverSurface, RoundedCornerShape(16.dp))
                    ) { DiscoverBackIcon("Volver") }
                    Text("Descubrir", color = Color.White, fontFamily = ChatFont,
                        fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.4).sp, fontWeight = FontWeight.Bold)
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(start = searchStart, end = searchEnd, top = searchTop),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AnimatedVisibility(
                    visible = showingResults,
                    enter = expandHorizontally(tween(180)) + fadeIn(tween(160)),
                    exit = shrinkHorizontally(tween(180)) + fadeOut(tween(120))
                ) {
                    IconButton(onClick = closeResults, modifier = Modifier.padding(end = 2.dp).size(48.dp)) {
                        DiscoverBackIcon(if (selectingDjSong) "Volver a Inicio de Música" else "Volver a Descubrir")
                    }
                }
                val placeholder = if (selectingDjSong) "Canciones, artistas..." else "Canciones, artistas, álbumes..."
                DiscoverTabSearchBar(state.query, placeholder, onQueryChange, onVoiceSearch,
                    {
                        focus.clearFocus()
                        keyboard?.hide()
                        if (state.query.isNotBlank()) onSearch(state.query)
                    }, Modifier.weight(1f))
            }

            Crossfade(showingResults, modifier = Modifier.weight(1f), animationSpec = tween(180), label = "discoverContent") { results ->
                if (results) {
                    DiscoverResults(state, playlists, selectingDjSong, onCategory, onLoadMore, onRetry,
                        onOpenPlaylist = {
                            focus.clearFocus()
                            keyboard?.hide()
                            onOpenPlaylist(it)
                        },
                        onOpenCatalog = {
                            focus.clearFocus()
                            keyboard?.hide()
                            onOpenCatalog(it)
                        }, renderTrack = renderTrack)
                } else {
                    LazyColumn(state = homeScroll, contentPadding = PaddingValues(top = 21.dp, bottom = 20.dp)) {
                        item("genres") { DiscoverGenres(onSearch) }
                        if (state.recentSearches.isNotEmpty()) {
                            item("recents") {
                                DiscoverRecents(
                                    state.recentSearches, expandedRecents, onSearch, onRemoveRecent,
                                    onClear = { expandedRecents = false; onClearRecents() },
                                    onExpand = { expandedRecents = !expandedRecents }
                                )
                            }
                        }
                        item("trends") {
                            DiscoverTrends(expandedTrends, { expandedTrends = !expandedTrends }, onSearch, onPlayTrend)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiscoverBackIcon(label: String) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(20.dp).semantics { contentDescription = label }) {
        val tip = Offset(size.width * if (rtl) 0.65f else 0.35f, size.height * 0.5f)
        val ends = size.width - tip.x
        drawLine(Color.White, Offset(ends, size.height * 0.15f), tip, 1.7.dp.toPx(), StrokeCap.Round)
        drawLine(Color.White, tip, Offset(ends, size.height * 0.85f), 1.7.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun DiscoverTabSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onVoiceSearch: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val height by animateDpAsState(if (query.isEmpty()) 56.dp else 52.dp, tween(180), label = "searchHeight")
    Row(
        modifier.height(height)
            .clip(CircleShape).background(DiscoverSurface).border(1.dp, DiscoverOutline, CircleShape)
            .padding(start = 18.dp, end = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.Search, null, tint = DiscoverAccent, modifier = Modifier.size(22.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).semantics { contentDescription = "Buscar música" },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontFamily = ChatFont, fontSize = 16.sp, letterSpacing = (-0.2).sp,
                fontWeight = if (query.isEmpty()) FontWeight.Medium else FontWeight.SemiBold),
            cursorBrush = SolidColor(DiscoverAccent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(placeholder, color = DiscoverMuted, fontFamily = ChatFont,
                            fontSize = 16.sp, lineHeight = 20.sp, letterSpacing = (-0.25).sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
            }
        )
        Box(
            modifier = Modifier.size(if (query.isEmpty()) 42.dp else 40.dp).clip(CircleShape)
                .background(if (query.isEmpty()) Color(0xFF274451) else Color(0xFF24405C))
                .clickable(role = Role.Button, onClick = { if (query.isEmpty()) onVoiceSearch() else onQueryChange("") }),
            contentAlignment = Alignment.Center
        ) {
            if (query.isEmpty()) Icon(Icons.Default.MicNone, "Búsqueda por voz", tint = DiscoverAccent, modifier = Modifier.size(21.dp))
            else Icon(Icons.Default.Close, "Borrar búsqueda", tint = Color(0xFFDFEAF4), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun DiscoverSectionHeader(title: String, action: String? = null, minHeight: Dp = 36.dp, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = minHeight)
        .padding(start = 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = Color.White, fontFamily = ChatFont,
            fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.35).sp, fontWeight = FontWeight.Bold)
        if (action != null) {
            Box(Modifier.heightIn(min = 36.dp).clip(CircleShape).clickable(onClick = onAction).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center) {
                Text(action, color = DiscoverAccent, fontFamily = ChatFont,
                    fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DiscoverGenres(onSearch: (String) -> Unit) {
    DiscoverSectionHeader("Explora por género", minHeight = 24.dp)
    Spacer(Modifier.height(12.dp))
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(ExploreGenres.size, key = { ExploreGenres[it] }) { index ->
            val genre = ExploreGenres[index]
            Box(Modifier.size(112.dp, 72.dp).clip(RoundedCornerShape(20.dp)).background(gradient(GenreColors[index]))
                .clickable { onSearch(genre) }) {
                DiscoverNoteMark(Modifier.align(Alignment.TopEnd).offset(x = 5.dp, y = (-9).dp).size(38.dp))
                Text(genre, Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 4.dp, bottom = 14.dp),
                    fontFamily = ChatFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, lineHeight = 18.sp,
                    letterSpacing = (-0.2).sp, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun DiscoverRecents(
    searches: List<String>, expanded: Boolean, onSearch: (String) -> Unit,
    onRemove: (String) -> Unit, onClear: () -> Unit, onExpand: () -> Unit
) {
    Spacer(Modifier.height(20.dp))
    DiscoverSectionHeader("Búsquedas recientes", "Borrar todo", onAction = onClear)
    Spacer(Modifier.height(9.dp))
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), maxItemsInEachRow = 3,
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (query in if (expanded) searches else searches.take(6)) {
            Row(
                Modifier.widthIn(max = 208.dp).heightIn(min = 40.dp).clip(CircleShape).background(DiscoverSurface)
                    .border(1.dp, DiscoverOutline, CircleShape)
                    .combinedClickable(role = Role.Button, onClick = { onSearch(query) },
                        onLongClickLabel = "Eliminar de recientes", onLongClick = { onRemove(query) })
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Schedule, null, tint = DiscoverMuted, modifier = Modifier.size(14.dp))
                Text(query, color = Color(0xFFE2ECF5), fontFamily = ChatFont, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (searches.size > 6) {
            Box(Modifier.heightIn(min = 40.dp).clip(CircleShape).clickable(onClick = onExpand), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    drawRoundRect(DiscoverAccent.copy(alpha = 0.56f), topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
                        size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
                        cornerRadius = CornerRadius(size.height / 2),
                        style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
                }
                Text(if (expanded) "Ver menos" else "+${searches.size - 6} más", Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    color = DiscoverAccent, fontFamily = ChatFont, fontSize = 14.sp, lineHeight = 18.sp,
                    letterSpacing = 0.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiscoverTrends(expanded: Boolean, onExpand: () -> Unit, onSearch: (String) -> Unit, onPlay: (TrendingMusicCard) -> Unit) {
    Spacer(Modifier.height(20.dp))
    DiscoverSectionHeader("Tendencias", if (expanded) "Ver menos" else "Ver todo", onAction = onExpand)
    Spacer(Modifier.height(10.dp))
    if (expanded) {
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp), maxItemsInEachRow = 2,
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            TrendingCatalog.forEachIndexed { index, card -> DiscoverTrendCard(card, index, onSearch, onPlay) }
        }
    } else {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(TrendingCatalog.size, key = { TrendingCatalog[it].searchQuery }) { index ->
                DiscoverTrendCard(TrendingCatalog[index], index, onSearch, onPlay)
            }
        }
    }
}

@Composable
private fun DiscoverTrendCard(card: TrendingMusicCard, index: Int, onSearch: (String) -> Unit, onPlay: (TrendingMusicCard) -> Unit) {
    Column(Modifier.width(148.dp).clip(RoundedCornerShape(20.dp)).clickable { onSearch(card.searchQuery) }) {
        Box(Modifier.size(148.dp).clip(RoundedCornerShape(22.dp)).background(gradient(TrendColors[index]))) {
            DiscoverNoteMark(Modifier.align(Alignment.TopEnd).offset(x = 2.dp, y = (-2).dp).size(68.dp))
            Text("#${index + 1}", Modifier.align(Alignment.TopStart).padding(10.dp).background(Color.Black.copy(alpha = 0.58f), CircleShape)
                .padding(horizontal = 11.dp, vertical = 3.dp), color = Color.White, fontFamily = ChatFont,
                fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
            IconButton(onClick = { onPlay(card) }, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp).size(44.dp)) {
                Box(Modifier.size(40.dp).background(Brush.verticalGradient(listOf(DiscoverAccent, Color(0xFF73B498))), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, "Reproducir ${card.title}", tint = DiscoverOnAccent, modifier = Modifier.size(22.dp))
                }
            }
        }
        Text(card.title, Modifier.padding(top = 8.dp), color = Color.White, fontFamily = ChatFont,
            fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(card.artist, color = DiscoverMuted, fontFamily = ChatFont, fontSize = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DiscoverNoteMark(modifier: Modifier) {
    Canvas(modifier) {
        val tint = Color.White.copy(alpha = 0.22f)
        val line = size.width * 0.075f
        val radius = size.width * 0.125f
        val left = Offset(size.width * 0.21f, size.height * 0.80f)
        val right = Offset(size.width * 0.78f, size.height * 0.70f)
        val beamStart = Offset(left.x + radius, size.height * 0.18f)
        val beamEnd = Offset(right.x + radius, size.height * 0.08f)
        drawLine(tint, beamStart, beamEnd, line, StrokeCap.Round)
        drawLine(tint, beamStart, Offset(beamStart.x, left.y), line, StrokeCap.Round)
        drawLine(tint, beamEnd, Offset(beamEnd.x, right.y), line, StrokeCap.Round)
        drawCircle(tint, radius, left, style = Stroke(line))
        drawCircle(tint, radius, right, style = Stroke(line))
    }
}

@Composable
private fun DiscoverResults(
    state: MusicDiscoverState,
    playlists: List<MusicPlaylist>,
    selectingDjSong: Boolean,
    onCategory: (MusicSearchCategory) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onOpenPlaylist: (String) -> Unit,
    onOpenCatalog: (MusicMoodCollection) -> Unit,
    renderTrack: @Composable (MusicTrack, Modifier) -> Unit
) {
    val category = state.selectedCategory
    val overview = category == MusicSearchCategory.ALL
    val showingPlaylists = category == MusicSearchCategory.PLAYLISTS
    val matchingLists = remember(playlists, state.query) {
        playlists.filter { it.name.contains(state.query.trim(), ignoreCase = true) }
    }
    val entriesByCategory = remember(state.catalogEntries) {
        state.catalogEntries.groupBy { it.searchCategory() }
    }
    val visibleTracks = if (overview) state.tracks.take(5) else state.tracks
    val visibleVideos = when {
        selectingDjSong -> emptyList()
        overview -> state.videos.take(3)
        else -> state.videos
    }
    val showLocal = showingPlaylists || overview && matchingLists.isNotEmpty()
    val remoteEmpty = visibleTracks.isEmpty() && visibleVideos.isEmpty() && state.catalogEntries.isEmpty()
    val listState = rememberLazyListState()
    val scrollKey = "${category.name}:${state.query.trim()}"
    var previousScrollKey by rememberSaveable { mutableStateOf(scrollKey) }
    LaunchedEffect(scrollKey) {
        if (scrollKey != previousScrollKey) {
            listState.scrollToItem(0)
            previousScrollKey = scrollKey
        }
    }
    Column(Modifier.fillMaxSize()) {
        if (selectingDjSong) {
            Text("Elige la primera canción del DJ", color = DiscoverAccent, fontFamily = ChatFont,
                fontSize = 14.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp))
        }
        DiscoverCategoryChips(category, songsOnly = selectingDjSong, onCategory = onCategory)
        LazyColumn(state = listState, modifier = Modifier.fillMaxWidth().weight(1f).testTag("music_discover_results"),
            contentPadding = PaddingValues(top = 13.dp, bottom = 20.dp)) {
            if (showLocal) {
                item("saved_lists_heading") {
                    DiscoverSectionHeader("Mis listas", if (overview) "Ver todo" else null) {
                        onCategory(MusicSearchCategory.PLAYLISTS)
                    }
                }
                if (matchingLists.isEmpty()) item("saved_lists_empty") {
                    DiscoverSearchMessage("No hay listas guardadas que coincidan.")
                }
                items(if (overview) matchingLists.take(3) else matchingLists, key = { "saved:${it.id}" }) { playlist ->
                    DiscoverEntity(playlist.name, "${playlist.songCount} canciones", playlist.coverUrl.orEmpty(),
                        MusicSearchCategory.PLAYLISTS, Modifier.animateItem()) { onOpenPlaylist(playlist.id) }
                }
            }
            if (showingPlaylists) item("catalog_heading") { DiscoverSectionHeader("Del catálogo") }
            if (visibleTracks.isNotEmpty()) {
                item("songs_heading") {
                    DiscoverSectionHeader("Canciones", if (overview) "Ver todo" else null) {
                        onCategory(MusicSearchCategory.SONGS)
                    }
                }
                items(visibleTracks, key = MusicTrack::id) { track -> renderTrack(track, Modifier.animateItem()) }
            }
            if (visibleVideos.isNotEmpty()) {
                item("videos_heading") {
                    DiscoverSectionHeader("Videos", if (overview) "Ver todo" else null) {
                        onCategory(MusicSearchCategory.VIDEOS)
                    }
                }
                items(visibleVideos, key = { "video:${it.id}" }) { track -> renderTrack(track, Modifier.animateItem()) }
            }
            entriesByCategory.forEach { (resultCategory, entries) ->
                if (!showingPlaylists) item("heading:${resultCategory.name}") {
                    DiscoverSectionHeader(resultCategory.label, if (overview) "Ver todo" else null) {
                        onCategory(resultCategory)
                    }
                }
                items(if (overview) entries.take(3) else entries, key = MusicMoodCollection::browseId) { entry ->
                    DiscoverEntity(entry.title, entry.byline, entry.thumbnailUrl, resultCategory,
                        Modifier.animateItem()) { onOpenCatalog(entry) }
                }
            }
            if (state.loading) {
                item("loading") {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(2.dp).clip(CircleShape),
                        color = DiscoverAccent, trackColor = DiscoverOutline)
                }
            }
            if (state.error != null) {
                item("error") { DiscoverSearchMessage(state.error, "Reintentar", onRetry) }
            } else if (remoteEmpty && !state.loading && state.query.isNotBlank() &&
                (showingPlaylists || !showLocal)) {
                item("empty") {
                    val message = when (category) {
                        MusicSearchCategory.PLAYLISTS -> "No encontramos listas en el catálogo."
                        MusicSearchCategory.VIDEOS -> "No encontramos videos musicales."
                        else -> "No encontramos resultados."
                    }
                    DiscoverSearchMessage(message)
                }
            }
            if (!overview && state.hasMore && !state.loading &&
                state.error == null && state.query.trim() == state.searchedQuery) {
                item("more") { DiscoverSearchMessage("", "Cargar más ${category.label.lowercase()}", onLoadMore) }
            }
        }
    }
}

@Composable
private fun DiscoverCategoryChips(
    selected: MusicSearchCategory,
    songsOnly: Boolean,
    onCategory: (MusicSearchCategory) -> Unit
) {
    val categories = if (songsOnly) SearchCategories.take(2) else SearchCategories
    val listState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = categories.indexOfFirst { it.first == selected }
        val layout = listState.layoutInfo
        val visible = layout.visibleItemsInfo.any {
            it.index == index && it.offset >= layout.viewportStartOffset && it.offset + it.size <= layout.viewportEndOffset
        }
        if (index >= 0 && !visible) listState.scrollToItem(index)
    }
    LazyRow(Modifier.fillMaxWidth().selectableGroup().padding(top = 13.dp).testTag("music_discover_categories"), state = listState,
        contentPadding = PaddingValues(start = 16.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(categories, key = { it.first.name }) { (category, width) ->
            val active = category == selected
            Box(
                Modifier.widthIn(min = width).heightIn(min = 41.dp).clip(CircleShape)
                    .background(if (active) DiscoverAccent else DiscoverSurface)
                    .border(1.dp, if (active) DiscoverAccent else DiscoverOutline, CircleShape)
                    .selectable(active, role = Role.Tab) { onCategory(category) }.padding(horizontal = 10.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(category.label, fontFamily = ChatFont, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (active) DiscoverOnAccent else Color(0xFFBECAD9), maxLines = 1)
            }
        }
    }
}

@Composable
private fun DiscoverEntity(
    title: String, subtitle: String, cover: String, category: MusicSearchCategory, modifier: Modifier, onClick: () -> Unit
) {
    val shape = if (category == MusicSearchCategory.ARTISTS) CircleShape else RoundedCornerShape(14.dp)
    val icon = when (category) {
        MusicSearchCategory.ARTISTS -> Icons.Outlined.Person
        MusicSearchCategory.ALBUMS -> Icons.Default.Album
        else -> Icons.AutoMirrored.Filled.QueueMusic
    }
    Row(modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(52.dp).clip(shape).background(DiscoverSurface),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = DiscoverAccent, modifier = Modifier.size(24.dp))
            if (cover.isNotBlank()) AsyncImage(cover, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        }
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = Color.White, fontFamily = ChatFont, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = DiscoverMuted, fontFamily = ChatFont,
                fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DiscoverSearchMessage(message: String, action: String? = null, onAction: () -> Unit = {}) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (message.isNotEmpty()) Text(message, color = DiscoverMuted, fontFamily = ChatFont, fontSize = 14.sp)
        if (action != null) TextButton(onClick = onAction) {
            Text(action, color = DiscoverAccent, fontFamily = ChatFont, fontWeight = FontWeight.Bold)
        }
    }
}
