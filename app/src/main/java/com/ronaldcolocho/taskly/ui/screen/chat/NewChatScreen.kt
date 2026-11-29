package com.ronaldcolocho.taskly.ui.screen.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.Presence
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.ui.theme.*
import com.ronaldcolocho.taskly.ui.util.avatarColor
import com.ronaldcolocho.taskly.ui.util.initialsOf
import kotlinx.coroutines.delay
import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ContactLocale = Locale.forLanguageTag("es")
private val ContactHour = DateTimeFormatter.ofPattern("HH:mm")
private val ContactDay = DateTimeFormatter.ofPattern("d MMM, HH:mm", ContactLocale)
private val ContactOnline = Color(0xFF43D887)
private val CombiningMarks = Regex("\\p{M}+")

@Composable
fun NewChatScreen(
    onBack: () -> Unit,
    onOpenChat: (String) -> Unit,
    groupId: String? = null,
    viewModel: NewChatViewModel = hiltViewModel()
) {
    val state = viewModel.uiState.collectAsStateWithLifecycle().value
    val presence by viewModel.presence.collectAsStateWithLifecycle()
    val editingGroup = groupId != null
    val selecting = state.groupMode || editingGroup
    var pickingParticipants by rememberSaveable { mutableStateOf(false) }
    val showGroupEditor = state.groupMode && !editingGroup && !pickingParticipants
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    val contacts = remember(state.query, state.directory, state.remoteMatches, state.existingMembers) {
        val collator = Collator.getInstance(ContactLocale)
        state.visibleContacts().sortedWith { a, b -> collator.compare(a.contactName, b.contactName) }
    }
    val letters = remember(contacts) {
        contacts.groupBy {
            val initial = it.contactName.first().uppercase(ContactLocale)
            if (initial == "Ñ") initial else Normalizer.normalize(initial, Normalizer.Form.NFD).replace(CombiningMarks, "")
        }
    }
    val nearEnd by remember {
        derivedStateOf {
            val info = list.layoutInfo
            (info.visibleItemsInfo.lastOrNull()?.index ?: -1) >= info.totalItemsCount - 4
        }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(groupId) { groupId?.let(viewModel::attachGroup) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(30_000)
        }
    }
    LaunchedEffect(list, showGroupEditor) {
        if (showGroupEditor) {
            viewModel.setVisibleContacts(emptySet())
            return@LaunchedEffect
        }
        snapshotFlow {
            list.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                (item.key as? String)?.takeIf { it.startsWith("profile/") }?.removePrefix("profile/")
            }.toSet()
        }.collect(viewModel::setVisibleContacts)
    }
    LaunchedEffect(state.query, state.groupMode) { list.scrollToItem(0) }
    LaunchedEffect(state.query, nearEnd, contacts.isEmpty(), state.loadingContacts, state.directoryError, state.searching, state.hasMore, showGroupEditor) {
        val term = state.query.trim()
        val needsPage = if (term.isEmpty()) nearEnd else term.length >= 2 && contacts.isEmpty() && !state.searching
        if (!showGroupEditor && state.includeDirectory && state.hasMore && !state.loadingContacts && state.directoryError == null && needsPage) {
            viewModel.loadMore()
        }
    }
    LaunchedEffect(state.openedChat) {
        state.openedChat?.let { id ->
            focus.clearFocus()
            if (editingGroup) onBack() else onOpenChat(id)
        }
    }
    val back = {
        focus.clearFocus()
        when {
            pickingParticipants -> {
                pickingParticipants = false
                viewModel.queryChanged("")
            }
            state.groupMode && !editingGroup -> viewModel.leaveGroupForm()
            else -> onBack()
        }
    }
    BackHandler(state.saving || (state.groupMode && !editingGroup)) {
        if (!state.saving) back()
    }
    if (showGroupEditor) {
        NewGroupEditor(
            state = state,
            onBack = back,
            onName = viewModel::groupNameChanged,
            onPhoto = viewModel::groupPhotoChanged,
            onRemove = viewModel::select,
            onAdd = {
                focus.clearFocus()
                pickingParticipants = true
            },
            onCreate = {
                focus.clearFocus()
                viewModel.saveGroup()
            }
        )
        return
    }

    Column(Modifier.fillMaxSize().chatDirectoryBackground()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = back, enabled = !state.saving, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver", tint = ChatText)
            }
            Column(Modifier.weight(1f)) {
                Text(when {
                    editingGroup -> "Agregar participantes"
                    state.groupMode -> "Elegir participantes"
                    else -> "Nuevo chat"
                }, color = ChatText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(if (state.groupMode && !editingGroup) "Participantes opcionales" else "Contactos de Taskly",
                    color = ChatMuted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        ContactSearchField(state.query, !state.saving, viewModel::queryChanged)
        if (!selecting && state.query.isBlank()) {
            NewGroupRow(enabled = !state.saving) {
                focus.clearFocus()
                viewModel.beginGroup()
            }
        } else if (state.selected.isNotEmpty()) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(state.selected, key = UserProfile::uid) { profile ->
                    InputChip(
                        selected = true, enabled = !state.saving, onClick = { viewModel.select(profile) },
                        label = { Text(profile.contactName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Icon(Icons.Outlined.Close, "Quitar selección", Modifier.size(16.dp)) }
                    )
                }
            }
        }
        state.actionError?.let {
            Text(it, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), color = ChatError,
                style = MaterialTheme.typography.bodyMedium)
        }

        LazyColumn(state = list, modifier = Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(top = 14.dp, bottom = 16.dp)) {
            item("contacts-heading") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (state.query.isBlank()) "CONTACTOS DE TASKLY" else "RESULTADOS",
                        Modifier.weight(1f).semantics { heading() }, color = ChatMuted,
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(contacts.size.toString(), color = ChatMuted, style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold)
                }
            }
            letters.forEach { (letter, profiles) ->
                item("letter/$letter") {
                    Text(letter, Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
                        color = ChatAccent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                items(profiles, key = { "profile/${it.uid}" }) { profile ->
                    NewChatContact(
                        profile, presence[profile.uid], now, selecting,
                        state.selected.any { it.uid == profile.uid },
                        enabled = !state.saving && (!editingGroup || state.existingMembers != null),
                        onClick = { viewModel.select(profile) }
                    )
                }
            }
            item("contacts-tail") {
                when {
                    state.loadingContacts || state.searching || state.saving -> Box(
                        Modifier.fillMaxWidth().padding(14.dp), contentAlignment = Alignment.Center
                    ) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp, color = ChatAccent) }
                    state.directoryError != null && state.includeDirectory -> Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Text(state.directoryError, color = ChatMuted)
                        TextButton(onClick = viewModel::loadMore) { Text("Reintentar") }
                    }
                    state.searchError != null -> Text(state.searchError, Modifier.padding(20.dp), color = ChatMuted)
                    state.includeDirectory && state.hasMore && state.query.isNotBlank() ->
                        TextButton(onClick = viewModel::loadMore, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Buscar en más contactos")
                        }
                    contacts.isEmpty() -> Text(if (state.query.isBlank()) "No hay contactos disponibles." else "No se encontraron contactos.",
                        Modifier.padding(20.dp), color = ChatMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (selecting) {
            Button(
                onClick = {
                    focus.clearFocus()
                    if (editingGroup) viewModel.saveGroup() else back()
                },
                enabled = !state.saving && (!editingGroup || state.existingMembers != null && state.selected.isNotEmpty()),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 8.dp, bottom = 16.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text(if (editingGroup) "Agregar participantes" else "Listo", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun ContactSearchField(query: String, enabled: Boolean, onQuery: (String) -> Unit) {
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = query, onValueChange = onQuery, enabled = enabled, singleLine = true,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        placeholder = { Text("Buscar nombre o usuario", color = ChatMuted) },
        leadingIcon = { Icon(Icons.Outlined.Search, null, tint = ChatMuted) },
        trailingIcon = if (query.isNotEmpty()) {
            { IconButton(onClick = { onQuery("") }, enabled = enabled) { Icon(Icons.Outlined.Close, "Limpiar búsqueda") } }
        } else null,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        shape = CircleShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = ChatSurfaceRaised, unfocusedContainerColor = ChatSurfaceRaised,
            unfocusedBorderColor = ChatDivider, focusedBorderColor = ChatAccent
        )
    )
}

@Composable
private fun NewGroupRow(enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Row(
        Modifier.padding(horizontal = 12.dp, vertical = 12.dp).fillMaxWidth().clip(shape).background(ChatSurface)
            .border(1.dp, ChatDivider, shape).clickable(enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(52.dp).clip(CircleShape).background(ChatActionGradient), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.PersonAddAlt, null, Modifier.size(26.dp), tint = ChatColorScheme.onPrimary)
        }
        Column(Modifier.weight(1f)) {
            Text("Nuevo grupo", color = ChatText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("Crea un chat con varios contactos", color = ChatMuted,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp))
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ChatMuted, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun NewChatContact(
    profile: UserProfile, presence: Presence?, now: Long, selecting: Boolean, selected: Boolean, enabled: Boolean, onClick: () -> Unit
) {
    val online = presence?.isOnlineNow(now) == true
    val lastSeen = presence?.lastSeen?.takeIf { it > 0L }?.let { contactLastSeen(it, now) }
    val subtitle = if (online) "En línea" else lastSeen
    val username = profile.username.takeIf(String::isNotBlank)?.let { "@$it" }
    val action = if (selecting) Modifier.toggleable(selected, enabled, Role.Checkbox, onValueChange = { onClick() })
    else Modifier.clickable(enabled, role = Role.Button, onClick = onClick)

    Row(
        Modifier.fillMaxWidth().then(action).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(Modifier.size(48.dp).clip(CircleShape).background(avatarColor(profile.uid)), contentAlignment = Alignment.Center) {
            Text(initialsOf(profile.contactName), fontWeight = FontWeight.Bold, color = Color.White, fontSize = 18.sp)
            if (profile.photoURL.isNotBlank()) AsyncImage(profile.photoURL, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Column(Modifier.weight(1f)) {
            Text(profile.contactName, color = ChatText, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (online) Box(Modifier.size(7.dp).background(ContactOnline, CircleShape))
                    Text(subtitle, color = if (online) ContactOnline else ChatMuted, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (username != null) Text(username, color = ChatMuted, style = MaterialTheme.typography.bodyMedium)
        }
        if (selecting) Checkbox(checked = selected, onCheckedChange = null, enabled = enabled)
    }
}

internal val UserProfile.contactName: String
    get() = displayName.trim().ifBlank { username.ifBlank { "Usuario" } }

private fun contactLastSeen(value: Long, now: Long): String {
    val zone = ZoneId.systemDefault()
    val seen = Instant.ofEpochMilli(value).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when (seen.toLocalDate()) {
        today -> "Últ. vez hoy ${seen.format(ContactHour)}"
        today.minusDays(1) -> "Últ. vez ayer"
        else -> "Últ. vez ${seen.format(ContactDay)}"
    }
}
