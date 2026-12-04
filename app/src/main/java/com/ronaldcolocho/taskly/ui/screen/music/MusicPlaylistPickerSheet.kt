package com.ronaldcolocho.taskly.ui.screen.music

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.MusicPlaylistCoverColor
import com.ronaldcolocho.taskly.domain.model.MUSIC_PLAYLIST_NAME_LIMIT
import com.ronaldcolocho.taskly.domain.model.MusicTrack
import com.ronaldcolocho.taskly.ui.theme.BricolageGrotesque
import com.ronaldcolocho.taskly.ui.theme.MareaBackgroundLight
import com.ronaldcolocho.taskly.ui.theme.MareaOnSurfaceLight
import com.ronaldcolocho.taskly.ui.theme.MareaSecondaryLight
import com.ronaldcolocho.taskly.ui.theme.MareaSurfaceLight

private val PickerGreen = Color(0xFF9ED958)
private val PickerInk = Color(0xFF182707)
private val CoverColorLabels = listOf("Verde", "Lavanda", "Azul", "Rosa", "Turquesa", "Ámbar")

private val MusicPlaylistCoverColor.stops: List<Color>
    get() = when (this) {
        MusicPlaylistCoverColor.GREEN -> listOf(PickerGreen, Color(0xFF365E1A))
        MusicPlaylistCoverColor.LAVENDER -> listOf(Color(0xFFE9A58F), Color(0xFFA996DA))
        MusicPlaylistCoverColor.BLUE -> listOf(Color(0xFF5C8BF6), Color(0xFF243B80))
        MusicPlaylistCoverColor.PINK -> listOf(Color(0xFFEB70A8), Color(0xFF7A295A))
        MusicPlaylistCoverColor.TEAL -> listOf(Color(0xFF2ACAB4), Color(0xFF136762))
        MusicPlaylistCoverColor.AMBER -> listOf(Color(0xFFF8BA25), Color(0xFFA45A14))
    }

internal fun MusicPlaylistCoverColor.gradient(): Brush = Brush.linearGradient(stops)

private data class PickerColors(
    val background: Color, val card: Color, val text: Color, val secondary: Color,
    val outline: Color, val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicPlaylistPickerSheet(
    track: MusicTrack?,
    actions: MusicTrackActionsViewModel,
    dismissOnAdd: Boolean = false,
    onDismiss: () -> Unit
) {
    track ?: return
    val pickerFlow = remember(actions, track.id) { actions.observePicker(track.id) }
    val picker by pickerFlow.collectAsStateWithLifecycle(initialValue = MusicPlaylistPicker())
    val saving by actions.busy.collectAsStateWithLifecycle()
    var closing by remember(track.id) { mutableStateOf(false) }
    val busy = saving || closing
    val dark = isSystemInDarkTheme()
    val colors = if (dark) PickerColors(
        Color(0xFF101E30), Color(0xFF14283D), Color(0xFFF4F7FB), Color(0xFFA2B4C6),
        Color(0xFF39536A), PickerGreen
    ) else PickerColors(
        MareaBackgroundLight, MareaSurfaceLight, MareaOnSurfaceLight, MareaSecondaryLight,
        MareaSecondaryLight.copy(alpha = 0.55f), Color(0xFF486E25)
    )
    var creating by remember(track.id) { mutableStateOf(false) }
    var name by remember(track.id) { mutableStateOf("") }
    var cover by remember(track.id) { mutableStateOf(MusicPlaylistCoverColor.GREEN) }
    var includeTrack by remember(track.id) { mutableStateOf(true) }
    var selected by remember(track.id) { mutableStateOf(emptySet<String>()) }
    var justSaved by remember(track.id) { mutableStateOf(emptySet<String>()) }
    var error by remember(track.id) { mutableStateOf<String?>(null) }
    val latestChoices by rememberUpdatedState(picker.choices)
    LaunchedEffect(picker.choices) {
        val alreadyAdded = picker.choices.filter { it.membership == PlaylistTrackMembership.ADDED }
            .mapTo(hashSetOf()) { it.playlist.id }
        justSaved = justSaved - alreadyAdded
        selected = selected - alreadyAdded
    }
    val targets = picker.choices.filter {
        it.playlist.id in selected && it.playlist.id !in justSaved && it.membership == PlaylistTrackMembership.AVAILABLE
    }
    val currentSaving by rememberUpdatedState(saving)
    val dismiss by rememberUpdatedState(onDismiss)
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true,
        confirmValueChange = { it != SheetValue.Hidden || !currentSaving })
    LaunchedEffect(closing, saving) {
        if (closing && !saving) {
            try {
                sheetState.hide()
                if (!sheetState.isVisible) dismiss()
            } finally {
                closing = false
            }
        }
    }
    val song = track.name + track.artist.ifBlank { track.sourceChannel }.takeIf { it.isNotBlank() }
        ?.let { " · $it" }.orEmpty()

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 27.dp, topEnd = 27.dp),
        containerColor = colors.background,
        contentColor = colors.text,
        scrimColor = Color.Black.copy(alpha = 0.63f),
        dragHandle = { BottomSheetDefaults.DragHandle(color = colors.outline, width = 42.dp, height = 5.dp) }
    ) {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val finishEditing: () -> Unit = { keyboard?.hide(); focus.clearFocus() }
        val backToLists: () -> Unit = {
            finishEditing()
            error = null
            creating = false
        }
        Column(Modifier.fillMaxWidth().fillMaxHeight(if (creating) 0.72f else 0.80f)) {
            Row(Modifier.fillMaxWidth().padding(start = if (creating) 8.dp else 20.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (creating) IconButton(onClick = backToLists, enabled = !busy) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = colors.text)
                }
                PickerText(if (creating) "Nueva lista" else "Agregar a lista", colors.text, 25,
                    FontWeight.ExtraBold, Modifier.weight(1f))
                if (!creating) IconButton(onClick = onDismiss, enabled = !busy) {
                    Icon(Icons.Default.Close, "Cerrar", tint = colors.secondary)
                }
            }

            if (creating) {
                LazyColumn(Modifier.weight(1f).testTag("playlist_picker_form"), contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(17.dp)) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            PlaylistPickerCover(cover, "", Modifier.size(73.dp))
                            Column {
                                PickerText(name.trim().ifBlank { "Nueva lista" }, colors.text, 23, FontWeight.ExtraBold, maxLines = 2)
                                if (name.isNotBlank()) PickerText(
                                    if (includeTrack) "1 canción · Nueva lista" else "0 canciones · Nueva lista",
                                    colors.secondary, 14
                                )
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            PickerText("NOMBRE DE LA LISTA", colors.secondary, 12, FontWeight.Bold)
                            OutlinedTextField(
                                value = name, onValueChange = { name = it.take(MUSIC_PLAYLIST_NAME_LIMIT) },
                                modifier = Modifier.fillMaxWidth().testTag("playlist_picker_name"),
                                enabled = !busy, singleLine = true, shape = RoundedCornerShape(17.dp),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = { finishEditing() }),
                                textStyle = TextStyle(fontFamily = BricolageGrotesque, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
                                placeholder = { PickerText("Nombre de la lista", colors.secondary, 16) },
                                trailingIcon = { PickerText("${name.length}/$MUSIC_PLAYLIST_NAME_LIMIT", colors.secondary, 12,
                                    FontWeight.Bold, Modifier.padding(end = 12.dp)) },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = colors.card, unfocusedContainerColor = colors.card,
                                    focusedBorderColor = colors.accent, unfocusedBorderColor = colors.outline,
                                    focusedTextColor = colors.text, unfocusedTextColor = colors.text, cursorColor = colors.accent
                                )
                            )
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            PickerText("COLOR DE LA PORTADA", colors.secondary, 12, FontWeight.Bold)
                            Row(Modifier.fillMaxWidth().selectableGroup()) {
                                MusicPlaylistCoverColor.entries.forEachIndexed { index, color ->
                                    val label = CoverColorLabels[index]
                                    Box(Modifier.weight(1f).height(49.dp).clip(CircleShape)
                                        .selectable(color == cover, enabled = !busy, role = Role.RadioButton) { cover = color }
                                        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
                                        Box(Modifier.size(46.dp).then(if (color == cover) {
                                            Modifier.border(2.dp, colors.accent, CircleShape)
                                        } else Modifier).padding(4.dp).background(color.gradient(), CircleShape))
                                    }
                                }
                            }
                        }
                    }
                    item {
                        PickerSongCard(track, song, colors, withSwitch = true, checked = includeTrack,
                            enabled = !busy, onToggle = { includeTrack = it })
                    }
                }
            } else {
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    item {
                        PickerSongCard(track, song, colors,
                            modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp))
                    }
                    item {
                        NewPlaylistEntry(colors, enabled = picker.canCreate && !busy) {
                            error = null
                            creating = true
                        }
                    }
                    items(picker.choices, key = { it.playlist.id }) { choice ->
                        val id = choice.playlist.id
                        val added = choice.membership == PlaylistTrackMembership.ADDED || id in justSaved
                        val checked = id in selected && !added
                        PickerPlaylistRow(choice, colors, added, checked,
                            enabled = !busy && !added && choice.membership == PlaylistTrackMembership.AVAILABLE) { select ->
                            error = null
                            selected = if (select) selected + id else selected - id
                        }
                    }
                }
            }

            val warning = error ?: picker.error?.takeUnless { creating } ?: "No se pudieron comprobar todas las listas."
                .takeIf { !creating && picker.choices.any { it.membership == PlaylistTrackMembership.UNAVAILABLE } }
            warning?.let { PickerText(it, colors.secondary, 13, modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp), maxLines = 2) }
            if (busy || (!creating && (picker.loading || picker.choices.any { it.membership == PlaylistTrackMembership.CHECKING }))) {
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = colors.accent, trackColor = colors.card)
            }
            HorizontalDivider(color = colors.outline.copy(alpha = 0.45f))
            val count = targets.size
            val submit = if (creating) {
                if (includeTrack) "Crear lista y agregar" else "Crear lista"
            } else when (count) {
                0 -> "Agregar"
                1 -> "Agregar a 1 lista"
                else -> "Agregar a $count listas"
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedButton(onClick = onDismiss, enabled = !busy,
                    modifier = Modifier.weight(0.34f).heightIn(min = 50.dp),
                    border = BorderStroke(1.dp, colors.outline), contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)) {
                    PickerText("Cancelar", colors.text, 15, FontWeight.Bold)
                }
                Button(
                    onClick = {
                        error = null
                        if (creating) {
                            finishEditing()
                            val initialTrack = track.takeIf { includeTrack }
                            actions.create(name, cover, initialTrack) { id ->
                                if (id == null) error = "No se pudo crear la lista. Inténtalo de nuevo."
                                else {
                                    if (initialTrack != null && latestChoices.none {
                                            it.playlist.id == id && it.membership == PlaylistTrackMembership.ADDED
                                        }) justSaved = justSaved + id
                                    name = ""
                                    cover = MusicPlaylistCoverColor.GREEN
                                    includeTrack = true
                                    creating = false
                                }
                            }
                        } else actions.add(track, targets) { saved ->
                            justSaved = justSaved + saved.filter { id -> latestChoices.none {
                                it.playlist.id == id && it.membership == PlaylistTrackMembership.ADDED
                            } }
                            selected = selected - saved
                            if (saved.size < count) error = "No se pudo completar el guardado. Inténtalo de nuevo."
                            else if (dismissOnAdd) closing = true
                        }
                    },
                    enabled = !busy && if (creating) picker.canCreate && name.isNotBlank() else count > 0,
                    modifier = Modifier.weight(0.66f).heightIn(min = 50.dp).testTag("playlist_picker_submit"),
                    colors = ButtonDefaults.buttonColors(containerColor = PickerGreen, contentColor = PickerInk,
                        disabledContainerColor = colors.card, disabledContentColor = colors.secondary),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 9.dp)
                ) { Text(submit, fontFamily = BricolageGrotesque, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp) }
            }
        }
    }
}

@Composable
private fun PickerSongCard(
    track: MusicTrack, song: String, colors: PickerColors, modifier: Modifier = Modifier, withSwitch: Boolean = false,
    checked: Boolean = false, enabled: Boolean = true, onToggle: (Boolean) -> Unit = {}
) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).background(colors.card)
        .then(if (withSwitch) Modifier.toggleable(checked, enabled = enabled, role = Role.Switch, onValueChange = onToggle)
            .testTag("playlist_picker_include") else Modifier.testTag("playlist_picker_song")).padding(9.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF728F89), Color(0xFF2B4946)))),
            contentAlignment = Alignment.Center) {
            if (track.thumbnailUrl.isNotBlank()) AsyncImage(track.thumbnailUrl, null, Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop)
            else Icon(Icons.Default.MusicNote, null, tint = Color.White.copy(alpha = 0.82f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (withSwitch) {
                PickerText("Agregar esta canción", colors.text, 16, FontWeight.Bold)
                PickerText(song, colors.secondary, 13)
            } else {
                PickerText("CANCIÓN", colors.secondary, 11, FontWeight.SemiBold)
                PickerText(song, colors.text, 17, FontWeight.Bold, maxLines = 2)
            }
        }
        if (withSwitch) Switch(checked = checked, onCheckedChange = null, enabled = enabled,
            colors = SwitchDefaults.colors(checkedThumbColor = PickerInk, checkedTrackColor = PickerGreen))
    }
}

@Composable
private fun NewPlaylistEntry(colors: PickerColors, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(19.dp)).drawBehind {
        val stroke = 1.dp.toPx()
        drawRoundRect(colors.accent.copy(alpha = 0.55f), Offset(stroke / 2f, stroke / 2f),
            Size(size.width - stroke, size.height - stroke), CornerRadius(19.dp.toPx()),
            style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))))
    }.clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 9.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(44.dp).background(colors.accent.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center) { Icon(Icons.Default.Add, null, tint = colors.accent) }
        Column {
            PickerText("Nueva lista", colors.accent, 17, FontWeight.ExtraBold)
            PickerText("Crear y agregar esta canción", colors.secondary, 13)
        }
    }
}

@Composable
private fun PickerPlaylistRow(
    choice: MusicPlaylistChoice, colors: PickerColors, added: Boolean, checked: Boolean,
    enabled: Boolean, onToggle: (Boolean) -> Unit
) {
    val playlist = choice.playlist
    val cover = playlist.coverColor ?: MusicPlaylistCoverColor.entries[playlist.id.hashCode().mod(MusicPlaylistCoverColor.entries.size)]
    val shape = RoundedCornerShape(18.dp)
    Row(Modifier.fillMaxWidth().clip(shape)
        .then(if (checked) Modifier.background(colors.accent.copy(alpha = 0.11f))
            .border(1.dp, colors.accent.copy(alpha = 0.54f), shape) else Modifier)
        .toggleable(checked || added, enabled = enabled, role = Role.Checkbox, onValueChange = onToggle)
        .semantics { if (added) stateDescription = "Ya contiene la canción" }
        .padding(horizontal = 9.dp, vertical = 6.dp).heightIn(min = 49.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp), verticalAlignment = Alignment.CenterVertically) {
        PlaylistPickerCover(cover, playlist.coverUrl, Modifier.size(47.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            PickerText(playlist.name, colors.text, 17, FontWeight.ExtraBold)
            val count = if (playlist.songCount == 1) "1 canción" else "${playlist.songCount} canciones"
            if (added) PickerText("Ya está en esta lista", colors.accent, 13, FontWeight.SemiBold)
            else if (checked) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PickerText("$count ·", colors.secondary, 13)
                    PickerText("Se agregará", colors.accent, 13, FontWeight.Bold)
                }
            } else PickerText(count, colors.secondary, 13)
        }
        Box(Modifier.padding(end = 3.dp).size(28.dp).then(when {
            checked -> Modifier.background(PickerGreen, CircleShape)
            added -> Modifier.background(colors.accent.copy(alpha = 0.20f), CircleShape)
            else -> Modifier.border(1.5.dp, colors.outline, CircleShape)
        }), contentAlignment = Alignment.Center) {
            if (checked || added) Icon(Icons.Default.Check, null, Modifier.size(17.dp),
                tint = if (checked) PickerInk else colors.accent)
        }
    }
}

@Composable
private fun PlaylistPickerCover(color: MusicPlaylistCoverColor, url: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(26)).background(color.gradient()), contentAlignment = Alignment.Center) {
        if (url.isNotBlank()) {
            AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Icon(
                Icons.Default.LibraryMusic,
                contentDescription = null,
                modifier = Modifier.fillMaxWidth(0.5f).aspectRatio(1f),
                tint = Color.White.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
private fun PickerText(
    text: String, color: Color, size: Int, weight: FontWeight = FontWeight.Medium,
    modifier: Modifier = Modifier, maxLines: Int = 1
) {
    Text(text, modifier, color, fontSize = size.sp, fontFamily = BricolageGrotesque,
        fontWeight = weight, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
