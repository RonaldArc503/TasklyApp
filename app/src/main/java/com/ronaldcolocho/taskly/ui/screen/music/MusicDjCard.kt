package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.MicNone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ronaldcolocho.taskly.audio.DjCardState
import com.ronaldcolocho.taskly.audio.DjStatus
import com.ronaldcolocho.taskly.audio.DjTheme
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque
import com.ronaldcolocho.taskly.ui.theme.ChatFont
import com.ronaldcolocho.taskly.ui.theme.MareaBackgroundLight
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceLight
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryLight
import com.ronaldcolocho.taskly.ui.theme.MareaSurfaceLight
import kotlin.math.sin

private val DjControl = Color(0xFF21444B)
private val DjLabel = Color(0xFFADC1CB)
private val DjSourceLime = Color(0xFF9EDA58)
private val DjSourceOnLime = Color(0xFF182707)

private data class DjSourceColors(
    val background: Color,
    val tile: Color,
    val text: Color,
    val secondary: Color,
    val handle: Color,
    val tileBorder: Color,
    val songBorder: Color,
    val playTile: Color,
    val highlightedTile: Color,
    val tileAccent: Color,
)

private val DjSourceDarkColors = DjSourceColors(
    background = Color(0xFF111E30),
    tile = Color(0xFF14283C),
    text = Color(0xFFF2F7FB),
    secondary = Color(0xFFA4B4C5),
    handle = Color(0xFF5A697B),
    tileBorder = Color(0xFF3B5167),
    songBorder = Color(0xFF547360),
    playTile = Color(0xFF27413F),
    highlightedTile = Color(0xFF243C36),
    tileAccent = DjSourceLime,
)

private val DjSourceLightColors = DjSourceColors(
    background = MareaBackgroundLight,
    tile = MareaSurfaceLight,
    text = MareaOnSurfaceLight,
    secondary = MareaSecondaryLight,
    handle = MareaSecondaryLight,
    tileBorder = Color(0xFFB4C4D1),
    songBorder = Color(0xFF799A59),
    playTile = Color(0xFFE2F0D5),
    highlightedTile = Color(0xFFEDF7E0),
    tileAccent = Color(0xFF486E25),
)

private data class DjStation(val label: String, val query: String, val opening: List<Int>)

private val djStations = listOf(
    DjStation("Corridos", "corridos regional mexicano", listOf(59, 61)),
    DjStation("Reguetón", "reguetón", listOf(67, 69, 72)),
    DjStation("Cumbia", "cumbia", listOf(77, 79, 80)),
    DjStation("Fiesta", "música para fiesta", listOf(49, 50, 56)),
    DjStation("Despecho", "canciones de despecho", listOf(99, 102, 104)),
    DjStation("Rock", "rock en español", listOf(82, 86, 88)),
    DjStation("Calma", "música tranquila", listOf(114, 118, 120)),
    DjStation("Entrenamiento", "música para entrenar", listOf(129, 132, 133))
)

internal fun djStationOpening(query: String) = djStations.firstOrNull { it.query == query }?.opening.orEmpty()

internal fun djStationTheme(query: String) = djStations.firstOrNull { it.query == query }
    ?.let { DjTheme.fromPlaylist(it.label)?.name }

@Composable
internal fun MusicDjCard(
    state: DjCardState, animationsEnabled: Boolean,
    onStart: () -> Unit, onNext: () -> Unit, onStop: () -> Unit,
    onOpenPlayer: () -> Unit, onResume: () -> Unit, onChangeMusic: () -> Unit = {}
) {
    val shape = RoundedCornerShape(24.dp)
    val compact = LocalConfiguration.current.screenWidthDp < 360
    val statusText = when (state.status) {
        DjStatus.AVAILABLE -> "Con Antonio y Anita"
        DjStatus.PREPARING -> "Preparando DJ"
        DjStatus.SPEAKING -> "DJ hablando"
        DjStatus.MUSIC -> "DJ activo"
        DjStatus.PAUSED -> "DJ en pausa"
    }
    Box(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).clip(shape).testTag("music_dj_card")
            .background(Brush.horizontalGradient(listOf(Color(0xFF133538), Color(0xFF122B3A))))
            .border(1.dp, Color(0xFF34645F), shape)
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = if (compact) 92.dp else 84.dp)
                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 10.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            DjIndicator(state, animationsEnabled, compact)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("DJ de Taskly", color = Color.White, fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.Bold, fontSize = if (compact) 16.sp else 17.sp,
                    lineHeight = if (compact) 17.sp else 20.sp, maxLines = if (compact) 2 else 1,
                    overflow = TextOverflow.Ellipsis)
                Text(statusText,
                    color = if (state.status == DjStatus.SPEAKING || state.status == DjStatus.PREPARING) MusicHomeAccent else DjLabel,
                    fontFamily = BricolageGrotesque, fontSize = if (compact) 12.sp else 13.sp,
                    lineHeight = if (compact) 14.sp else 16.sp, maxLines = if (compact) 2 else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
            Box(Modifier.width(if (compact) 102.dp else 116.dp), contentAlignment = Alignment.CenterEnd) {
                when (state.status) {
                    DjStatus.AVAILABLE -> Button(
                        onClick = onStart, modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 13.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MusicHomeAccent, contentColor = Color(0xFF102E27))
                    ) { Text("Iniciar DJ", fontWeight = FontWeight.Bold, fontSize = if (compact) 12.sp else 14.sp, maxLines = 1) }
                    DjStatus.SPEAKING -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DjIconButton(Icons.Default.SkipNext, "Siguiente", onNext)
                        DjIconButton(Icons.Default.Stop, "Detener DJ", onStop)
                    }
                    DjStatus.MUSIC -> Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DjIconButton(Icons.Default.Tune, "Cambiar música del DJ", onChangeMusic)
                        DjIconButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Abrir reproductor", onOpenPlayer)
                    }
                    DjStatus.PAUSED -> Button(
                        onClick = onResume, modifier = Modifier.heightIn(min = 48.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DjControl, contentColor = MusicHomeAccent)
                    ) {
                        Icon(Icons.Default.PlayArrow, null, modifier = Modifier.size(17.dp))
                        Text("Continuar", Modifier.padding(start = 5.dp), fontWeight = FontWeight.Bold,
                            fontSize = if (compact) 12.sp else 14.sp, maxLines = 1)
                    }
                    DjStatus.PREPARING -> Unit
                }
            }
        }
        if (state.status == DjStatus.PREPARING) {
            val line = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
            if (animationsEnabled) LinearProgressIndicator(modifier = line, color = MusicHomeAccent, trackColor = DjControl)
            else Box(line.background(MusicHomeAccent))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicDjSourceSheet(currentSong: String?, onDismiss: () -> Unit, onCurrent: () -> Unit, onSearch: (String) -> Unit) {
    val colors = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DjSourceDarkColors else DjSourceLightColors
    val configuration = LocalConfiguration.current
    val compact = configuration.screenWidthDp < 360
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.heightIn(min = (configuration.screenHeightDp * 0.71f).dp),
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        containerColor = colors.background,
        contentColor = colors.text,
        scrimColor = Color.Black.copy(alpha = 0.62f),
        dragHandle = {
            Box(Modifier.padding(top = 12.dp, bottom = 20.dp).size(width = 40.dp, height = 4.dp)
                .background(colors.handle, CircleShape))
        },
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        ) {
            Text("¿Con qué arrancamos?", color = colors.text, fontFamily = BricolageGrotesque,
                fontSize = 24.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(15.dp))
            if (!currentSong.isNullOrBlank()) {
                DjSourceCurrentSong(currentSong, colors, onCurrent)
                Spacer(Modifier.height(16.dp))
            }
            Button(
                onClick = { onSearch("") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(containerColor = DjSourceLime, contentColor = DjSourceOnLime),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(21.dp))
                Spacer(Modifier.width(9.dp))
                Text("Buscar canción o artista", fontFamily = BricolageGrotesque,
                    fontWeight = FontWeight.ExtraBold, fontSize = if (compact) 15.sp else 16.sp, lineHeight = 20.sp)
            }
            Spacer(Modifier.height(20.dp))
            Text("Elegir un ambiente", color = colors.secondary, fontFamily = ChatFont, fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(15.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                djStations.chunked(2).forEach { stations ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        stations.forEach { station ->
                            DjSourceStation(station.label, colors, compact, Modifier.weight(1f).fillMaxHeight()) {
                                onSearch(station.query)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DjSourceCurrentSong(song: String, colors: DjSourceColors, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 70.dp).clip(shape).background(colors.tile)
            .border(1.dp, colors.songBorder, shape).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 15.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(colors.playTile, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.tileAccent, modifier = Modifier.size(21.dp))
        }
        Column {
            Text("Empezar con", color = colors.secondary, fontFamily = ChatFont, fontSize = 13.sp, lineHeight = 17.sp)
            Text(song, color = colors.text, fontFamily = ChatFont, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                lineHeight = 20.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun DjSourceStation(label: String, colors: DjSourceColors, compact: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val focused by interactionSource.collectIsFocusedAsState()
    val highlighted = pressed || focused
    Box(
        modifier.heightIn(min = 49.dp).clip(shape)
            .background(if (highlighted) colors.highlightedTile else colors.tile)
            .border(1.dp, if (highlighted) colors.tileAccent else colors.tileBorder, shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = if (compact) 12.dp else 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(label, color = if (highlighted) colors.tileAccent else colors.text, fontFamily = ChatFont,
            fontSize = if (compact) 14.sp else 16.sp, lineHeight = 20.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Normal)
    }
}

@Composable
private fun DjIconButton(icon: ImageVector, label: String, action: () -> Unit) {
    FilledIconButton(onClick = action, modifier = Modifier.size(48.dp),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = DjControl, contentColor = MusicHomeAccent)) {
        Icon(icon, label, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun DjIndicator(state: DjCardState, animationsEnabled: Boolean, compact: Boolean) {
    val phase = remember { Animatable(0f) }
    LaunchedEffect(state.speaking, animationsEnabled) {
        if (state.speaking && animationsEnabled) {
            phase.snapTo(0f)
            phase.animateTo(1f, infiniteRepeatable(tween(860, easing = LinearEasing)))
        }
    }
    Box(Modifier.size(if (compact) 44.dp else 50.dp).background(DjControl, RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center) {
        if (state.status == DjStatus.AVAILABLE || state.status == DjStatus.PREPARING) {
            Icon(Icons.Default.MicNone, null, tint = MusicHomeAccent, modifier = Modifier.size(25.dp))
        } else {
            Canvas(Modifier.size(34.dp, 25.dp)) {
                val step = size.width / 5f
                val width = step * 0.56f
                val alpha = if (state.status == DjStatus.PAUSED) 0.52f else 1f
                val time = if (animationsEnabled && state.status != DjStatus.MUSIC) phase.value else 0f
                val heights = listOf(0.38f, 0.61f, 0.92f, 0.62f, 0.40f)
                heights.forEachIndexed { i, base ->
                    val height = size.height * (base + 0.16f * sin(time * 6.283185f + i * 1.4f)).coerceIn(0.18f, 1f)
                    drawRoundRect(MusicHomeAccent.copy(alpha = alpha),
                        topLeft = Offset(step * i + (step - width) / 2, (size.height - height) / 2),
                        size = Size(width, height), cornerRadius = CornerRadius(width * 0.44f))
                }
            }
        }
    }
}
