package com.ronaldcolocho.taskly.ui.screen.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Unarchive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.MessageStatus
import com.ronaldcolocho.taskly.domain.util.formatDuration
import com.ronaldcolocho.taskly.ui.theme.*
import kotlinx.coroutines.flow.distinctUntilChanged

private enum class ChatListFilter(val label: String) {
    ALL("Todos"), PERSONAL("Personales"), GROUPS("Grupos"), UNREAD("No leídos");

    fun includes(chat: ChatConversation) = when (this) {
        ALL -> true
        PERSONAL -> !chat.isGroup
        GROUPS -> chat.isGroup
        UNREAD -> chat.unreadCount > 0
    }
}

@Composable
fun ChatListScreen(
    viewModel: ChatListViewModel = hiltViewModel(),
    onNavigateToChat: (String) -> Unit,
    onNavigateToGlobalSearch: () -> Unit = {},
    onNewChat: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val showingArchived by viewModel.isShowingArchived.collectAsStateWithLifecycle()
    val archivedCount by viewModel.archivedCount.collectAsStateWithLifecycle()
    val savedChat by viewModel.savedChat.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var filter by rememberSaveable { mutableStateOf(ChatListFilter.ALL) }
    val loaded = (uiState as? ChatListUiState.Success)?.takeIf { it.showingArchived == showingArchived }
    val conversations = loaded?.conversations.orEmpty()
    val activeFilter = if (showingArchived) ChatListFilter.ALL else filter
    val visible = remember(conversations, activeFilter) { conversations.filter(activeFilter::includes) }
    val listState = key(activeFilter, showingArchived) { rememberLazyListState() }
    val listOffset = if (showingArchived) 0 else 1
    val shouldLoadMore by remember(listState, visible.size, listOffset) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            lastVisible >= visible.lastIndex + listOffset - 4
        }
    }
    val currentUserId = viewModel.currentUserId
    val conversationsById = remember(visible) { visible.associateBy(ChatConversation::id) }

    LaunchedEffect(savedChat) {
        savedChat?.let {
            viewModel.consumeSavedChat()
            onNavigateToChat(it)
        }
    }
    LaunchedEffect(actionError) {
        actionError?.let {
            snackbar.showSnackbar(it)
            viewModel.clearActionError()
        }
    }
    LaunchedEffect(shouldLoadMore, loaded?.hasMore, loaded?.isLoadingMore, visible.size, showingArchived) {
        if (shouldLoadMore && loaded?.hasMore == true && !loaded.isLoadingMore) viewModel.loadMore()
    }
    LaunchedEffect(listState, conversationsById, currentUserId) {
        snapshotFlow {
            listState.layoutInfo.visibleItemsInfo.mapNotNull { item ->
                conversationsById[item.key as? String]?.takeUnless(ChatConversation::isGroup)
                    ?.participantIds?.firstOrNull { it != currentUserId }
            }.toSet()
        }.distinctUntilChanged().collect(viewModel::setVisiblePresenceUserIds)
    }
    DisposableEffect(listState) {
        onDispose { viewModel.setVisiblePresenceUserIds(emptySet()) }
    }
    BackHandler(showingArchived) { viewModel.showArchived(false) }

    Box(Modifier.fillMaxSize().chatDirectoryBackground()) {
        Column(Modifier.fillMaxSize()) {
            ChatListHeader(
                showingArchived = showingArchived,
                onBack = { viewModel.showArchived(false) },
                onSearch = onNavigateToGlobalSearch,
                onArchived = { viewModel.showArchived(true) },
                onSaved = viewModel::openSavedChat
            )
            if (!showingArchived) {
                ChatListTabs(
                    selected = filter,
                    unread = conversations.count { it.unreadCount > 0 && !it.isMuted },
                    groups = conversations.count(ChatConversation::isGroup),
                    onSelect = { filter = it }
                )
            }
            LazyColumn(
                state = listState, modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(bottom = if (showingArchived) 16.dp else 104.dp)
            ) {
                if (!showingArchived) item("archive-entry") {
                    ArchivedConversationRow(archivedCount) { viewModel.showArchived(true) }
                }
                items(visible, key = ChatConversation::id) { conversation ->
                    val details by key(conversation.lastMessageAt, conversation.lastMessage, conversation.historyCutoff) {
                        produceState<ChatRowDetails?>(null) {
                            viewModel.observeRowDetails(conversation).collect { value = it }
                        }
                    }
                    val other = conversation.participantIds.firstOrNull { it != currentUserId }
                    ConversationItem(
                        conv = conversation,
                        currentUserId = currentUserId,
                        isOnline = other != null && loaded?.presenceByUserId?.get(other)?.isOnlineNow() == true,
                        details = details,
                        onClick = { onNavigateToChat(conversation.id) },
                        onTogglePinned = { viewModel.togglePinned(conversation) },
                        onToggleArchived = { viewModel.toggleArchived(conversation) }
                    )
                }
                when {
                    uiState == ChatListUiState.Loading || loaded?.isLoadingMore == true || visible.isEmpty() && loaded?.hasMore == true ->
                        item("loading") { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ChatAccent)
                        } }
                    visible.isEmpty() -> item("empty") {
                        val message = when {
                            uiState is ChatListUiState.Error -> (uiState as ChatListUiState.Error).message
                            showingArchived -> "Sin conversaciones archivadas"
                            uiState == ChatListUiState.OfflineEmpty -> "No hay conversaciones"
                            loaded?.searchQuery?.isNotBlank() == true -> "Sin resultados"
                            activeFilter != ChatListFilter.ALL -> "Sin chats en este filtro"
                            else -> "Sin conversaciones"
                        }
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(message, color = ChatMuted, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        if (!showingArchived) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 23.dp)
                    .size(58.dp).shadow(15.dp, CircleShape, ambientColor = ChatAccent, spotColor = ChatAccent)
                    .background(ChatActionGradient)
                    .clickable(role = Role.Button, onClick = onNewChat),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Outlined.Edit, "Nuevo chat", tint = ChatColorScheme.onPrimary, modifier = Modifier.size(27.dp))
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }
}

@Composable
private fun ChatListHeader(
    showingArchived: Boolean, onBack: () -> Unit, onSearch: () -> Unit,
    onArchived: () -> Unit, onSaved: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 7.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showingArchived) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver a chats", tint = ChatText) }
        } else {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.Menu, "Menú de chats", tint = ChatText) }
                DropdownMenu(menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Mensajes guardados") },
                        leadingIcon = { Icon(Icons.Outlined.BookmarkBorder, null) },
                        onClick = { menu = false; onSaved() }
                    )
                    DropdownMenuItem(
                        text = { Text("Archivados") },
                        leadingIcon = { Icon(Icons.Outlined.Archive, null) },
                        onClick = { menu = false; onArchived() }
                    )
                }
            }
        }
        Text(if (showingArchived) "Archivados" else "Chats", Modifier.weight(1f).padding(start = 2.dp),
            color = ChatText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        if (!showingArchived) {
            IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, "Búsqueda global", tint = ChatText, modifier = Modifier.size(26.dp)) }
        }
    }
}

@Composable
private fun ChatListTabs(selected: ChatListFilter, unread: Int, groups: Int, onSelect: (ChatListFilter) -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            ChatListFilter.entries.forEach { filter ->
                val active = filter == selected
                val count = when (filter) {
                    ChatListFilter.ALL -> unread
                    ChatListFilter.GROUPS -> groups
                    else -> 0
                }
                Column(
                    Modifier.width(IntrinsicSize.Max).selectable(active, role = Role.Tab, onClick = { onSelect(filter) }),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        Modifier.heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(filter.label, color = if (active) ChatText else ChatMuted, fontSize = 14.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1)
                        if (count > 0) ChatCountBadge(count, active)
                    }
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (active) ChatAccent else Color.Transparent,
                        RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)))
                }
            }
        }
        HorizontalDivider(color = ChatDivider.copy(alpha = 0.55f))
    }
}

@Composable
private fun ArchivedConversationRow(count: Int, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Archive, null, tint = ChatMuted, modifier = Modifier.size(23.dp))
            }
            Text("Archivados", Modifier.weight(1f), color = ChatMuted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (count > 0) Text(count.toString(), color = ChatMuted, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        HorizontalDivider(Modifier.padding(start = 86.dp), color = ChatDivider.copy(alpha = 0.65f))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ConversationItem(
    conv: ChatConversation, currentUserId: String, isOnline: Boolean, details: ChatRowDetails?,
    onClick: () -> Unit, onTogglePinned: () -> Unit, onToggleArchived: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val unread = conv.unreadCount > 0 && !conv.isMuted
    val legacyAttachment = conv.lastMessage.takeIf { it.startsWith("📎 ") }?.removePrefix("📎 ")
    val attachment = details?.message?.attachments?.firstOrNull()?.takeIf { details.message.text.isBlank() }
    val attachmentName = attachment?.name ?: legacyAttachment.takeIf { details == null }
    val voice = attachmentName?.startsWith("voice_", ignoreCase = true) == true
    val author = if (conv.isGroup) details?.message?.senderId?.let { sender ->
        if (sender == currentUserId) "Tú"
        else conv.members[sender]?.displayName?.trim()?.takeIf(String::isNotBlank)?.substringBefore(' ')
    } else null
    val preview = when {
        voice -> "Nota de voz" + (attachment?.duration?.takeIf { it > 0 }?.let { " · ${formatDuration(it * 1000L)}" }.orEmpty())
        attachmentName != null -> attachmentName
        details != null && legacyAttachment != null && details.message.text.isBlank() -> "Adjunto oculto"
        conv.lastMessage.isNotBlank() -> conv.lastMessage
        conv.isGroup -> if (conv.participantIds.size == 1) "1 miembro" else "${conv.participantIds.size} miembros"
        conv.isSelfChat(currentUserId) -> "Escríbete a ti mismo"
        else -> ""
    }
    Box {
        Column {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 72.dp)
                    .combinedClickable(role = Role.Button, onClick = onClick, onLongClickLabel = "Acciones del chat", onLongClick = { showMenu = true })
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                ChatDirectoryAvatar(conv, currentUserId, 56.dp, online = isOnline)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(conv.chatTitle(currentUserId), Modifier.weight(1f, fill = false), color = ChatText,
                                fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (conv.isMuted) Icon(Icons.AutoMirrored.Outlined.VolumeOff, "Chat silenciado", Modifier.size(14.dp), tint = ChatMuted)
                        }
                        ChatListTimestamp(chatDirectoryTime(conv.lastMessageAt), details?.delivery, unread)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            if (attachmentName != null) {
                                Icon(if (voice) Icons.Outlined.Mic else Icons.Outlined.AttachFile, null, Modifier.size(16.dp), tint = ChatMuted)
                            }
                            if (preview.isNotBlank()) {
                                Text(buildAnnotatedString {
                                    if (author != null) withStyle(SpanStyle(color = if (conv.isMuted) ChatMuted else ChatAccent,
                                        fontWeight = FontWeight.SemiBold)) { append("$author: ") }
                                    append(preview)
                                }, color = ChatMuted, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (conv.isPinned) Icon(Icons.Outlined.PushPin, "Chat fijado", Modifier.size(15.dp), tint = ChatMuted)
                        if (conv.unreadCount > 0) ChatCountBadge(conv.unreadCount, unread, muted = conv.isMuted)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(start = 86.dp), color = ChatDivider.copy(alpha = 0.65f))
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            if (!conv.isArchived) {
                DropdownMenuItem(text = { Text(if (conv.isPinned) "Desfijar" else "Fijar") }, onClick = {
                    showMenu = false
                    onTogglePinned()
                })
            }
            DropdownMenuItem(
                text = { Text(if (conv.isArchived) "Desarchivar" else "Archivar") },
                leadingIcon = { Icon(if (conv.isArchived) Icons.Outlined.Unarchive else Icons.Outlined.Archive, null) },
                onClick = { showMenu = false; onToggleArchived() }
            )
        }
    }
}

@Composable
private fun ChatListTimestamp(time: String, delivery: MessageStatus?, unread: Boolean) {
    if (time.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        when (delivery) {
            MessageStatus.READ -> Icon(Icons.Default.DoneAll, "Leído", Modifier.size(16.dp), tint = ChatAccent)
            MessageStatus.DELIVERED -> Icon(Icons.Default.DoneAll, "Entregado", Modifier.size(16.dp), tint = ChatMuted)
            MessageStatus.SENT -> Icon(Icons.Default.Check, "Enviado", Modifier.size(16.dp), tint = ChatMuted)
            else -> Unit
        }
        Text(time, color = if (unread) ChatAccent else ChatMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun ChatCountBadge(count: Int, active: Boolean, muted: Boolean = false) {
    val background = when {
        muted -> Color(0xFF4A566B)
        active -> ChatAccent
        else -> ChatDivider
    }
    Box(Modifier.defaultMinSize(minWidth = 21.dp, minHeight = 21.dp)
        .background(background, CircleShape).padding(horizontal = 5.dp), contentAlignment = Alignment.Center) {
        Text(if (count > 99) "99+" else count.toString(),
            color = if (active) ChatColorScheme.onPrimary else ChatText, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}
