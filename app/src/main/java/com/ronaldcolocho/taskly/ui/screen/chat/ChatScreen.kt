package com.ronaldcolocho.taskly.ui.screen.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.audio.AudioPlayerController
import com.ronaldcolocho.taskly.audio.AudioTrack
import com.ronaldcolocho.taskly.domain.model.AttachmentKind
import com.ronaldcolocho.taskly.domain.model.ChatAttachment
import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.ChatMessage
import com.ronaldcolocho.taskly.domain.util.extractMentions
import com.ronaldcolocho.taskly.domain.util.formatDayLabel
import com.ronaldcolocho.taskly.domain.util.formatLastSeen
import com.ronaldcolocho.taskly.domain.util.sameDay
import com.ronaldcolocho.taskly.domain.util.messagesInChatScope
import com.ronaldcolocho.taskly.ui.state.ChatUiState
import com.ronaldcolocho.taskly.ui.util.chatConversationBackground
import com.ronaldcolocho.taskly.ui.util.initialsOf
import com.ronaldcolocho.taskly.ui.theme.ChatAccent
import com.ronaldcolocho.taskly.ui.theme.ChatAccentContainer
import com.ronaldcolocho.taskly.ui.theme.ChatActionGradient
import com.ronaldcolocho.taskly.ui.theme.ChatAvatarGradient
import com.ronaldcolocho.taskly.ui.theme.ChatBarBorder
import com.ronaldcolocho.taskly.ui.theme.ChatBarSurface
import com.ronaldcolocho.taskly.ui.theme.ChatFont
import com.ronaldcolocho.taskly.ui.theme.ChatDivider
import com.ronaldcolocho.taskly.ui.theme.ChatError
import com.ronaldcolocho.taskly.ui.theme.ChatGreen
import com.ronaldcolocho.taskly.ui.theme.ChatMuted
import com.ronaldcolocho.taskly.ui.theme.ChatSurfaceRaised
import com.ronaldcolocho.taskly.ui.theme.ChatText
import com.ronaldcolocho.taskly.util.AttachmentActions
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Date
import java.io.File
import java.util.UUID

private val Indigo600 = ChatAccent
private val Indigo100 = ChatAccentContainer
private val Slate200 = ChatDivider
private val Slate400 = ChatMuted
private val Slate500 = ChatMuted
private val Slate800 = ChatText
private val Emerald500 = ChatGreen
private val Amber400 = Color(0xFFFBBF24)
private val Red50 = Color(0xFF3B2023)
private val Red600 = ChatError

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onNavigateToInfo: (String) -> Unit = {},
    onNavigateToMedia: (String) -> Unit = onNavigateToInfo,
    onNavigateToThread: (String, String) -> Unit = { _, _ -> },
    threadRootMessageId: String? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val drafts by viewModel.drafts.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val automaticDownloadsEnabled by viewModel.automaticDownloadsEnabled.collectAsStateWithLifecycle()
    val playlistAddState by viewModel.playlistAddState.collectAsStateWithLifecycle()
    val messageNavigation by viewModel.messageNavigation.collectAsStateWithLifecycle()
    val savedFocusMessageId by viewModel.savedFocusMessageId.collectAsStateWithLifecycle()
    val messageSearch by viewModel.messageSearch.collectAsStateWithLifecycle()
    val voiceSendState by viewModel.voiceNoteSendState.collectAsStateWithLifecycle()
    val profileAction by viewModel.profileAction.collectAsStateWithLifecycle()
    val deletingChat by viewModel.deletingChat.collectAsStateWithLifecycle()
    val deleteChatError by viewModel.deleteChatError.collectAsStateWithLifecycle()
    val chatDeleted by viewModel.chatDeleted.collectAsStateWithLifecycle()
    val audioController = rememberAudioPlayerController()
    val mediaManager = rememberMediaDownloadManager()

    var inputValue by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue("")) }
    var selectedMessageForActions by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var messageToDeleteForEveryone by remember { mutableStateOf<ChatMessage?>(null) }
    var messageToDeleteForMe by remember { mutableStateOf<ChatMessage?>(null) }
    var lightboxItems by remember { mutableStateOf<List<LightboxItem>?>(null) }
    var lightboxIndex by remember { mutableStateOf(0) }
    var playingVideo by remember { mutableStateOf<LightboxItem?>(null) }
    var mediaToDelete by remember { mutableStateOf<LightboxItem?>(null) }
    var pinnedIndex by remember { mutableStateOf(0) }
    var highlightedId by remember { mutableStateOf<String?>(null) }
    var showMessageSearch by rememberSaveable { mutableStateOf(false) }
    var deleteConversationForEveryone by rememberSaveable { mutableStateOf<Boolean?>(null) }
    var confirmLeaveGroup by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(profileAction) {
        when (profileAction) {
            "search" -> showMessageSearch = true
            "deleteForMe" -> deleteConversationForEveryone = false
            "deleteForEveryone" -> deleteConversationForEveryone = true
            else -> return@LaunchedEffect
        }
        viewModel.consumeProfileAction()
    }
    LaunchedEffect(chatDeleted) { if (chatDeleted) onNavigateBack() }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val voiceRecorder = remember(context) { VoiceNoteRecorder(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var showAttachmentSheet by rememberSaveable { mutableStateOf(false) }
    var shareChoices by remember { mutableStateOf<List<AttachmentDraft>>(emptyList()) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }

    fun startVoiceRecording(): Boolean {
        return voiceRecorder.start().onSuccess {
            recordingSeconds = 0
            isRecordingVoice = true
        }.onFailure { viewModel.reportVoiceError(it.message ?: "No se pudo iniciar la grabación.") }.isSuccess
    }

    fun stopVoiceRecording() {
        if (!isRecordingVoice) return
        voiceRecorder.stop()
            .onSuccess { viewModel.sendVoiceNote(it.file, it.durationSeconds) }
            .onFailure { viewModel.reportVoiceError("La nota de voz fue demasiado corta o no pudo guardarse.") }
        isRecordingVoice = false
        recordingSeconds = 0
    }

    fun cancelVoiceRecording() {
        voiceRecorder.cancel()
        isRecordingVoice = false
        recordingSeconds = 0
    }

    val microphonePermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoiceRecording()
        else viewModel.reportVoiceError("Se necesita permiso de micrófono para grabar notas de voz.")
    }
    val shareMicrophonePermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) viewModel.reportVoiceError("Se necesita permiso de micrófono para grabar notas de voz.")
    }

    DisposableEffect(voiceRecorder) {
        onDispose { voiceRecorder.cancel() }
    }
    DisposableEffect(viewModel) {
        onDispose {
            viewModel.clearTyping()
            if (threadRootMessageId != null) viewModel.exitThread()
        }
    }
    LaunchedEffect(isRecordingVoice) {
        while (isRecordingVoice) {
            kotlinx.coroutines.delay(1000)
            recordingSeconds++
            if (recordingSeconds >= 600) {
                stopVoiceRecording()
            }
        }
    }
    LaunchedEffect(showAttachmentSheet, drafts) {
        shareChoices = if (showAttachmentSheet) (drafts + shareChoices).distinctBy { it.uri } else emptyList()
    }

    val mediaPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(30)
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addDrafts(uris)
    }
    val filePickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.addDrafts(uris)
    }
    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicture()
    ) { captured ->
        pendingCameraUri?.let { uri ->
            if (captured) viewModel.addDrafts(listOf(uri))
        }
        pendingCameraUri = null
    }
    val cameraPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) pendingCameraUri?.let(cameraLauncher::launch)
        else viewModel.reportVoiceError("Se necesita permiso de camara para tomar una foto.")
    }

    fun openCamera() {
        pendingCameraUri = createChatCameraUri(context)
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraLauncher.launch(pendingCameraUri!!)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val scope = rememberCoroutineScope()

    LaunchedEffect(playlistAddState) {
        if (playlistAddState is PlaylistAddState.Success) {
            selectedMessageForActions = null
            viewModel.clearPlaylistAddState()
        }
    }

    fun jumpToMessage(msgId: String) {
        viewModel.navigateToMessage(msgId)
    }

    when (val state = uiState) {
        is ChatUiState.Loading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is ChatUiState.Error -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(text = state.message, color = MaterialTheme.colorScheme.error)
            }
        }
        is ChatUiState.Success -> {
            LaunchedEffect(state.messages) {
                viewModel.indexAvailableChatAudio(state.messages)
            }
            val messagesById = remember(state.messages) { state.messages.associateBy { it.id } }
            val isMessageJumpPending by rememberUpdatedState(messageNavigation != null)
            LaunchedEffect(listState, messagesById, automaticDownloadsEnabled) {
                if (!automaticDownloadsEnabled) {
                    viewModel.updateAutomaticDownloads(emptyList())
                }
                snapshotFlow {
                    listState.layoutInfo.visibleItemsInfo
                        .mapNotNull { it.key as? String }
                        .toSet()
                }.distinctUntilChanged().collect { visibleIds ->
                    if (automaticDownloadsEnabled) {
                        val attachments = visibleIds.flatMap { messagesById[it]?.attachments.orEmpty() }
                        viewModel.updateAutomaticDownloads(attachments)
                    }
                    if (!isMessageJumpPending) viewModel.loadNewerHistoryWhenVisible(visibleIds)
                }
            }
            val currentReadState by rememberUpdatedState(state)
            LaunchedEffect(listState, lifecycle, isOnline) {
                if (!isOnline) return@LaunchedEffect
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    snapshotFlow {
                        listState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }.toSet() to currentReadState
                    }.collect { (visibleIds, _) -> viewModel.markVisibleMessages(visibleIds) }
                }
            }
            val isGroup = state.conversation.isGroup
            val peerId = state.conversation.participantIds.firstOrNull { it != state.currentUserId }
            val peerName = state.otherParticipant?.displayName
                ?: state.conversation.members[peerId]?.displayName
                ?: state.conversation.name
                ?: "Chat"
            val peerPhoto = state.otherParticipant?.photoURL
                ?: state.conversation.members[peerId]?.photoURL
            val isSelf = !isGroup && (state.conversation.participantIds.size == 1 ||
                    (state.conversation.participantIds.size == 2 && state.conversation.participantIds.all { it == state.currentUserId }))
            val threadRoot = remember(state.messages, threadRootMessageId) {
                threadRootMessageId?.let { rootId -> state.messages.firstOrNull { it.id == rootId } }
            }
            val displayedMessages = remember(state.messages, threadRootMessageId, threadRoot) {
                messagesInChatScope(state.messages, threadRootMessageId)
            }
            val latestDisplayedMessages by rememberUpdatedState(displayedMessages)
            val latestMessages by rememberUpdatedState(state.messages)
            LaunchedEffect(messageNavigation?.requestId) {
                val request = messageNavigation ?: return@LaunchedEffect
                // Wait for a fetched history window without restarting on receipts or other updates.
                snapshotFlow { latestMessages.any { it.id == request.messageId } }.first { it }
                val index = latestDisplayedMessages.indexOfFirst { it.id == request.messageId }
                if (index < 0) {
                    viewModel.consumeMessageNavigation(request.requestId)
                    return@LaunchedEffect
                }
                listState.scrollToItem(index)
                val item = snapshotFlow {
                    listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == request.messageId }
                }.filterNotNull().first()
                val layout = listState.layoutInfo
                val viewportSize = layout.viewportEndOffset - layout.viewportStartOffset -
                    layout.beforeContentPadding - layout.afterContentPadding
                // A negative offset centers the item in either layout direction, without a long animation.
                listState.scrollToItem(item.index, -((viewportSize - item.size) / 2).coerceAtLeast(0))
                if (!request.keepSavedFocus) highlightedId = request.messageId
                viewModel.consumeMessageNavigation(request.requestId)
            }
            LaunchedEffect(highlightedId) {
                val messageId = highlightedId ?: return@LaunchedEffect
                kotlinx.coroutines.delay(2500)
                if (highlightedId == messageId) highlightedId = null
            }
            LaunchedEffect(showMessageSearch, messageSearch.query) {
                highlightedId = null
            }
            val visibleReplyCounts = remember(state.messages) {
                state.messages.mapNotNull { it.threadRootId?.let { rootId -> rootId to it.id } }
                    .groupBy({ it.first }, { it.second })
                    .mapValues { it.value.distinct().size }
            }
            val lastVisibleReplies = remember(state.messages) {
                state.messages.filter { it.threadRootId != null }
                    .groupBy { it.threadRootId }
                    .mapValues { (_, replies) -> replies.maxByOrNull(ChatMessage::createdAt) }
            }
            val threadReplyCount = threadRoot?.let { root ->
                maxOf(root.replyCount, visibleReplyCounts[root.id] ?: 0)
            } ?: 0
            LaunchedEffect(threadRoot?.id) {
                threadRoot?.let(viewModel::enterThread)
            }

            val pinnedList = state.conversation.pinnedMessages
            val pinnedIds = remember(pinnedList) { pinnedList.map { it.id }.toSet() }
            val safePinnedIndex = if (pinnedList.isEmpty()) 0 else pinnedIndex.coerceIn(0, pinnedList.size - 1)

            val isAtTop by remember {
                derivedStateOf {
                    val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()
                    lastVisible != null && lastVisible.index >= listState.layoutInfo.totalItemsCount - 5
                }
            }

            val isAtBottom by remember {
                derivedStateOf { listState.firstVisibleItemIndex <= 1 }
            }

            LaunchedEffect(isAtTop) {
                if (threadRootMessageId == null && isAtTop && !state.isFetchingOlder && !isMessageJumpPending) {
                    viewModel.loadMore()
                }
            }

            val firstMessageId = displayedMessages.firstOrNull()?.id
            LaunchedEffect(firstMessageId) {
                if (firstMessageId != null && !showMessageSearch && messageNavigation == null) {
                    val msg = displayedMessages.first()
                    if (isAtBottom || msg.senderId == state.currentUserId) {
                        try {
                            listState.animateScrollToItem(0)
                        } catch (e: Exception) {
                            // ignore
                        }
                    }
                }
            }

            // Playlist de audio global (orden cronológico: más antiguo → más reciente)
            LaunchedEffect(state.messages) {
                val tracks = state.messages.sortedBy { it.createdAt }.flatMap { m ->
                    m.attachments.filter { it.kind == AttachmentKind.AUDIO }.map {
                        AudioTrack(it.publicId, it.url, it.name, m.id)
                    }
                }
                audioController.updatePlaylist(tracks)
            }

            val text = inputValue.text
            val cursor = inputValue.selection.start
            val before = text.take(cursor)
            val atIndex = before.lastIndexOf('@')
            val mentionQuery = if (atIndex != -1 && !before.substring(atIndex).contains('\n')) before.substring(atIndex + 1) else null
            val mentionCandidates = if (mentionQuery != null && isGroup) {
                state.conversation.members.values
                    .filter { it.displayName.isNotBlank() }
                    .map { it.displayName }
                    .filter { it.lowercase().contains(mentionQuery.lowercase()) }
            } else emptyList()
            val mentionOpen = mentionCandidates.isNotEmpty()

            fun closeViewer() {
                lightboxItems = null
                playingVideo = null
            }
            val viewerActions = MediaViewerActions(
                reply = if (threadRootMessageId == null) { item ->
                    item.message?.let {
                        closeViewer()
                        onNavigateToThread(state.conversation.id, it.id)
                    }
                } else null,
                forward = { item ->
                    item.message?.let {
                        closeViewer()
                        forwardMessage = it.copy(attachments = listOf(item.attachment))
                    }
                },
                saveMessage = { item ->
                    item.message?.let {
                        viewModel.saveMessage(it) {
                            android.widget.Toast.makeText(context, "Mensaje guardado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                delete = { item ->
                    closeViewer()
                    mediaToDelete = item
                },
                jumpToMessage = { item ->
                    closeViewer()
                    item.message?.let { jumpToMessage(it.id) }
                }
            )
            lightboxItems?.let { items ->
                AttachmentLightbox(items, lightboxIndex, mediaManager, viewerActions, ::closeViewer)
            }
            playingVideo?.let { item ->
                ChatVideoDialog(item, mediaManager, viewerActions, ::closeViewer)
            }
            mediaToDelete?.let { item ->
                val message = item.message
                if (message != null) AlertDialog(
                    onDismissRequest = { mediaToDelete = null },
                    title = { Text("¿Eliminar este archivo?") },
                    text = { Text(item.attachment.name) },
                    confirmButton = {
                        Column(horizontalAlignment = Alignment.End) {
                            TextButton(onClick = {
                                viewModel.deleteMedia(message, item.attachment, false)
                                mediaToDelete = null
                            }) { Text("Eliminar para mí", color = MaterialTheme.colorScheme.error) }
                            TextButton(onClick = {
                                viewModel.deleteMedia(message, item.attachment, true)
                                mediaToDelete = null
                            }) { Text("Eliminar para todos", color = MaterialTheme.colorScheme.error) }
                        }
                    },
                    dismissButton = { TextButton(onClick = { mediaToDelete = null }) { Text("Cancelar") } }
                )
            }

            if (showAttachmentSheet) {
                ChatAttachmentSheet(
                    choices = shareChoices,
                    drafts = drafts,
                    onDismiss = {
                        if (isRecordingVoice) cancelVoiceRecording()
                        showAttachmentSheet = false
                    },
                    onCamera = ::openCamera,
                    onGallery = {
                        mediaPickerLauncher.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo
                            )
                        )
                    },
                    onFiles = { filePickerLauncher.launch(arrayOf("application/*", "text/*")) },
                    onAudio = { filePickerLauncher.launch(arrayOf("audio/*")) },
                    onToggle = { draft ->
                        val selected = drafts.firstOrNull { it.uri == draft.uri }
                        if (selected != null) viewModel.removeDraft(selected.id)
                        else viewModel.addDrafts(listOf(draft.uri))
                    },
                    onSend = {
                        viewModel.sendWithDrafts(inputValue.text)
                        inputValue = androidx.compose.ui.text.input.TextFieldValue("")
                        showAttachmentSheet = false
                    },
                    recording = isRecordingVoice,
                    recordingSeconds = recordingSeconds,
                    voiceEnabled = !voiceSendState.isUploading,
                    onVoiceStart = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                            startVoiceRecording()
                        } else {
                            shareMicrophonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            false
                        }
                    },
                    onVoiceFinish = ::stopVoiceRecording,
                    onVoiceCancel = ::cancelVoiceRecording
                )
            }

            selectedMessageForActions?.let { msg ->
                val musicPlaylists by viewModel.musicPlaylists.collectAsStateWithLifecycle()
                MessageActionsSheet(
                    message = msg,
                    currentUserId = state.currentUserId,
                    isPinned = pinnedIds.contains(msg.id),
                    onDismiss = {
                        selectedMessageForActions = null
                        viewModel.clearPlaylistAddState()
                    },
                    onReact = { emoji -> viewModel.reactToMessage(msg, emoji) },
                    showReply = threadRootMessageId == null,
                    onReply = { onNavigateToThread(state.conversation.id, msg.id) },
                    onForward = { forwardMessage = msg },
                    onSave = { viewModel.saveMessage(msg) },
                    onPin = { viewModel.togglePin(msg) },
                    onCopy = {
                        if (msg.text.isNotBlank()) {
                            AttachmentActions.copyText(context, msg.text)
                        } else {
                            msg.attachments.firstOrNull()?.url?.let { AttachmentActions.copyText(context, it) }
                        }
                    },
                    onDownload = {
                        msg.attachments.forEach { AttachmentActions.download(context, it.url, it.name) }
                    },
                    playlists = musicPlaylists,
                    isAddingToPlaylist = playlistAddState is PlaylistAddState.Saving,
                    playlistAddError = (playlistAddState as? PlaylistAddState.Error)?.message,
                    onAddAudioToPlaylist = { playlistId -> viewModel.addAudioMessageToPlaylist(msg, playlistId) },
                    onEdit = { viewModel.startEditing(msg) },
                    onDelete = { messageToDeleteForEveryone = msg },
                    onDeleteForMe = { messageToDeleteForMe = msg }
                )
            }

            messageToDeleteForEveryone?.let { msg ->
                AlertDialog(
                    onDismissRequest = { messageToDeleteForEveryone = null },
                    title = { Text("¿Eliminar para todos?") },
                    text = { Text("Este mensaje se eliminará para todos los miembros de este chat.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.deleteMessage(msg)
                                messageToDeleteForEveryone = null
                            }
                        ) {
                            Text("Eliminar para todos", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { messageToDeleteForEveryone = null }) {
                            Text("Cancelar")
                        }
                    }
                )
            }

            messageToDeleteForMe?.let { msg ->
                AlertDialog(
                    onDismissRequest = { messageToDeleteForMe = null },
                    title = { Text("¿Eliminar para mí?") },
                    text = { Text("Este mensaje solo se eliminará para ti en este dispositivo.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                viewModel.deleteMessageForMe(msg)
                                messageToDeleteForMe = null
                            }
                        ) {
                            Text("Eliminar para mí", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { messageToDeleteForMe = null }) {
                            Text("Cancelar")
                        }
                    }
                )
            }

            deleteConversationForEveryone?.let { forEveryone ->
                fun dismiss() {
                    deleteConversationForEveryone = null
                    viewModel.clearDeleteChatError()
                }
                AlertDialog(
                    onDismissRequest = { if (!deletingChat) dismiss() },
                    title = { Text(if (forEveryone) "¿Vaciar para todos?" else "¿Vaciar para mí?") },
                    text = {
                        if (deletingChat) {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                                Text("Vaciando chat…")
                            }
                        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                if (forEveryone) "Se borrará todo el historial del chat para todos sus participantes."
                                else "Se borrará todo el historial de tu vista. Los demás participantes conservarán sus mensajes."
                            )
                            deleteChatError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                        }
                    },
                    confirmButton = {
                        TextButton(enabled = !deletingChat, onClick = { viewModel.deleteConversation(forEveryone) }) {
                            Text(if (forEveryone) "Vaciar para todos" else "Vaciar para mí", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(enabled = !deletingChat, onClick = ::dismiss) { Text("Cancelar") }
                    }
                )
            }

            if (confirmLeaveGroup) {
                fun dismiss() {
                    confirmLeaveGroup = false
                    viewModel.clearDeleteChatError()
                }
                AlertDialog(
                    onDismissRequest = { if (!deletingChat) dismiss() },
                    title = { Text("¿Salir del grupo?") },
                    text = { Text(deleteChatError ?: if (deletingChat) "Saliendo del grupo…" else
                        "Dejarás de recibir mensajes de este grupo. Los demás miembros conservarán su historial.") },
                    confirmButton = {
                        TextButton(enabled = !deletingChat, onClick = viewModel::leaveGroup) {
                            Text("Salir del grupo", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = { TextButton(enabled = !deletingChat, onClick = ::dismiss) { Text("Cancelar") } }
                )
            }

            forwardMessage?.let { msg ->
                ForwardSheet(
                    conversations = conversations,
                    currentUserId = state.currentUserId,
                    currentConvId = state.conversation.id,
                    previewText = msg.text,
                    attachmentCount = msg.attachments.size,
                    onDismiss = { forwardMessage = null },
                    onSend = { targetIds ->
                        viewModel.forwardMessage(msg, targetIds)
                        forwardMessage = null
                    }
                )
            }

            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // HEADER (colecciona typing/presencia por separado: solo el header recompone)
                if (threadRootMessageId != null) {
                    ThreadHeader(
                        subtitle = if (isGroup) state.conversation.name ?: "Grupo" else "Mensaje directo",
                        onNavigateBack = onNavigateBack
                    )
                } else ChatHeader(
                    conversation = state.conversation,
                    currentUserId = state.currentUserId,
                    isGroup = isGroup,
                    isSelf = isSelf,
                    peerId = peerId,
                    peerName = peerName,
                    peerPhoto = peerPhoto,
                    onNavigateBack = onNavigateBack,
                    onNavigateToInfo = { onNavigateToInfo(state.conversation.id) },
                    onSearch = { showMessageSearch = true },
                    onDeleteChat = { deleteConversationForEveryone = it },
                    onMute = viewModel::toggleConversationMuted,
                    onPin = viewModel::toggleConversationPinned,
                    onMedia = { onNavigateToMedia(state.conversation.id) },
                    onLeave = { confirmLeaveGroup = true },
                    isMessageSearchActive = showMessageSearch,
                    messageSearch = messageSearch,
                    onMessageSearchQueryChange = { viewModel.onMessageSearchQueryChange(it, threadRootMessageId) },
                    onPreviousSearchResult = { viewModel.moveMessageSearchResult(-1) },
                    onNextSearchResult = { viewModel.moveMessageSearchResult(1) },
                    onCloseMessageSearch = {
                        showMessageSearch = false
                        viewModel.clearMessageSearch()
                    },
                    ephemeralState = viewModel.ephemeralState
                )

                // PINNED BAR
                if (threadRootMessageId == null && pinnedList.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Indigo100.copy(alpha = 0.6f))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Indigo100),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.PushPin, contentDescription = null, tint = Indigo600, modifier = Modifier.size(16.dp))
                        }
                        if (pinnedList.size > 1) {
                            IconButton(onClick = { pinnedIndex = (safePinnedIndex - 1 + pinnedList.size) % pinnedList.size }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.KeyboardArrowLeft, contentDescription = "Fijado anterior", tint = Indigo600, modifier = Modifier.size(16.dp))
                            }
                            IconButton(onClick = { pinnedIndex = (safePinnedIndex + 1) % pinnedList.size }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Filled.KeyboardArrowRight, contentDescription = "Fijado siguiente", tint = Indigo600, modifier = Modifier.size(16.dp))
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f).clickable { jumpToMessage(pinnedList[safePinnedIndex].id) }
                        ) {
                            val senderName = if (pinnedList[safePinnedIndex].senderId == state.currentUserId) "Tú"
                            else if (isGroup) state.conversation.members[pinnedList[safePinnedIndex].senderId]?.displayName ?: "Miembro"
                            else peerName
                            Text(
                                text = "Mensaje fijado · $senderName",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = ChatAccent,
                                maxLines = 1
                            )
                            Text(
                                text = pinnedList[safePinnedIndex].text.ifBlank { "Adjunto" },
                                fontSize = 12.sp,
                                color = ChatText.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (pinnedList.size > 1) {
                            Text(
                                text = "${safePinnedIndex + 1}/${pinnedList.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Indigo600,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            )
                        }
                        IconButton(
                            onClick = { viewModel.unpinMessage(pinnedList[safePinnedIndex].id) },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Desfijar mensaje", tint = Indigo600, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                state.unreadBoundaryMessageId?.takeIf { threadRootMessageId == null }?.let {
                    Surface(
                        modifier = Modifier.fillMaxWidth().clickable(onClick = viewModel::jumpToUnreadBoundary),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ) {
                        Text(
                            "Mensajes no leídos - tocar para ir al primero",
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // MESSAGES
                BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth().chatConversationBackground()) {
                    val maxBubbleWidth = (maxWidth * 0.85f).coerceAtMost(480.dp)
                    // Pre-computar lista de imágenes para el lightbox una sola vez (no en cada burbuja)
                    val allMediaItems = remember(displayedMessages, state.conversation.members, state.currentUserId, peerName) {
                        displayedMessages.asReversed().flatMap { m ->
                            val author = if (m.senderId == state.currentUserId) "Tú"
                                else state.conversation.members[m.senderId]?.displayName?.takeIf(String::isNotBlank)
                                    ?: if (isGroup) "Miembro del grupo" else peerName
                            m.attachments.filter { it.kind == AttachmentKind.IMAGE || it.kind == AttachmentKind.VIDEO }
                                .map { LightboxItem(it, m.text, author, m) }
                        }
                    }
                    val allLightboxItems = remember(allMediaItems) { allMediaItems.filter { it.attachment.kind == AttachmentKind.IMAGE } }
                    
                    val handleMediaClick = remember(allMediaItems, allLightboxItems) {
                        { att: ChatAttachment ->
                            if (att.kind == AttachmentKind.VIDEO) {
                                playingVideo = allMediaItems.firstOrNull { it.attachment === att } ?: LightboxItem(att)
                            } else {
                                val idx = allLightboxItems.indexOfFirst { it.attachment === att }
                                lightboxIndex = if (idx >= 0) idx else 0
                                lightboxItems = allLightboxItems
                            }
                        }
                    }
                    
                    val handleLongPress: (ChatMessage) -> Unit = remember(viewModel) { { msg ->
                        viewModel.clearSavedFocus(msg.id)
                        selectedMessageForActions = msg
                    } }
                    val handleRetry: (ChatMessage) -> Unit = remember(viewModel) { { msg -> viewModel.retryMessage(msg) } }
                    val handleReact: (ChatMessage, String) -> Unit = remember(viewModel) { { msg, emoji -> viewModel.reactToMessage(msg, emoji) } }
                    val handleOpenFile: (ChatAttachment, File) -> Unit = remember(context) { { att, file -> AttachmentActions.openLocalFile(context, file, att.mimeType) } }
                    val handleReplyClick: (String) -> Unit = remember { { msgId -> jumpToMessage(msgId) } }
                    val handleLinkClick: (String) -> Unit = remember(context) { { url -> AttachmentActions.openExternal(context, url) } }
                    val memberDirectory = remember(state.conversation.members) { com.ronaldcolocho.taskly.domain.model.MemberDirectory(state.conversation.members) }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        reverseLayout = true,
                        verticalArrangement = Arrangement.Top,
                        contentPadding = PaddingValues(vertical = 16.dp)
                    ) {
                        if (displayedMessages.isEmpty()) {
                            item(key = "empty") {
                                Column(
                                    modifier = Modifier.fillParentMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (threadRootMessageId != null) {
                                        if (state.sendError == null) {
                                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                            Text("Cargando hilo…", fontSize = 12.sp, color = Slate400)
                                        } else {
                                            Text("No se pudo abrir este hilo.", fontSize = 14.sp, color = Slate500)
                                            TextButton(onClick = { viewModel.navigateToMessage(threadRootMessageId) }) {
                                                Text("Reintentar")
                                            }
                                        }
                                    } else {
                                        Text("Esta es tu conversación con $peerName.", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Slate500)
                                        Text("Escribe el primer mensaje.", fontSize = 12.sp, color = Slate400)
                                    }
                                }
                            }
                        } else {
                            itemsIndexed(
                                displayedMessages,
                                key = { _, it -> it.id },
                                contentType = { index, _ ->
                                    val next = displayedMessages.getOrNull(index + 1)
                                    if (next == null || !sameDay(displayedMessages[index].createdAt, next.createdAt)) {
                                        "day"
                                    } else {
                                        "message"
                                    }
                                }
                            ) { index, message ->
                                val next = displayedMessages.getOrNull(index + 1)
                                val showDay = next == null || !sameDay(message.createdAt, next.createdAt)

                                MessageBubble(
                                    message = message,
                                    isMe = message.senderId == state.currentUserId,
                                    currentUserId = state.currentUserId,
                                    members = memberDirectory,
                                    maxBubbleWidth = maxBubbleWidth,
                                    showAuthor = isGroup && message.senderId != state.currentUserId &&
                                        (showDay || next?.senderId != message.senderId),
                                    authorName = state.conversation.members[message.senderId]?.displayName,
                                    isPinned = message.id in pinnedIds,
                                    highlighted = highlightedId == message.id || (showMessageSearch &&
                                        messageSearch.results.getOrNull(messageSearch.currentIndex)?.id == message.id),
                                    savedFocused = savedFocusMessageId == message.id,
                                    menuSelected = selectedMessageForActions?.id == message.id,
                                    audioController = audioController,
                                    mediaManager = mediaManager,
                                    onLongPress = handleLongPress,
                                    onRetry = handleRetry,
                                    onReact = handleReact,
                                    onOpenFile = handleOpenFile,
                                    onMediaClick = handleMediaClick,
                                    onReplyClick = handleReplyClick,
                                    onLinkClick = handleLinkClick,
                                    threadMode = threadRootMessageId != null || maxOf(message.replyCount, visibleReplyCounts[message.id] ?: 0) > 0,
                                    replyCount = if (threadRootMessageId == null) maxOf(message.replyCount, visibleReplyCounts[message.id] ?: 0) else 0,
                                    lastReplySenderId = lastVisibleReplies[message.id]?.senderId,
                                    onOpenThread = { onNavigateToThread(state.conversation.id, it) }
                                )

                                if (threadRootMessageId != null && message.id == threadRootMessageId) {
                                    HorizontalDivider(modifier = Modifier.padding(top = 8.dp), color = Slate200)
                                    Text(
                                        "$threadReplyCount ${if (threadReplyCount == 1) "respuesta" else "respuestas"}",
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
                                        color = Slate500,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                if (threadRootMessageId == null && message.id == state.unreadBoundaryMessageId) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(shape = RoundedCornerShape(14.dp), color = Indigo600) {
                                            Text(
                                                "Mensajes no leídos",
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }

                                if (threadRootMessageId == null && showDay) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.06f)) {
                                            Text(
                                                text = formatDayLabel(message.createdAt),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Slate500,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Append the older-history indicator so message indices never shift while loading.
                        if (state.isFetchingOlder) {
                            item(key = "loading") {
                                Box(modifier = Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                }
                            }
                        }

                        if (threadRootMessageId == null) item(key = "typing") {
                            TypingIndicatorItem(
                                ephemeralState = viewModel.ephemeralState,
                                isGroup = isGroup,
                                peerId = peerId,
                                currentUserId = state.currentUserId
                            )
                        }
                    }

                    if (!isAtBottom && state.messages.isNotEmpty()) {
                        Button(
                            onClick = { scope.launch { listState.animateScrollToItem(0) } },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 12.dp)
                                .height(36.dp),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Indigo600)
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Último mensaje", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // REPLY / EDIT BAR
                if (threadRootMessageId == null) state.replyTo?.let { reply ->
                    PinnedActionBar(
                        color = Indigo100.copy(alpha = 0.7f),
                        labelColor = ChatAccent,
                        icon = { Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, tint = ChatAccent, modifier = Modifier.size(14.dp)) },
                        title = "Respondiendo a ${if (isGroup) (state.conversation.name ?: "Grupo") else peerName}",
                        preview = reply.text,
                        onClose = { viewModel.clearReplyTo() }
                    )
                }

                state.editing?.let { editing ->
                    PinnedActionBar(
                        color = Amber400.copy(alpha = 0.25f),
                        labelColor = Color(0xFFFCD34D),
                        icon = { Icon(Icons.Filled.Check, contentDescription = null, tint = Color(0xFFFCD34D), modifier = Modifier.size(14.dp)) },
                        title = "Editando mensaje",
                        preview = editing.text,
                        onClose = { viewModel.cancelEditing() }
                    )
                }

                LaunchedEffect(state.editing?.id) {
                    if (state.editing != null) {
                        inputValue = androidx.compose.ui.text.input.TextFieldValue(state.editing!!.text)
                    }
                }

                // DRAFTS
                if (drafts.isNotEmpty() && state.editing == null) {
                    DraftsRow(drafts = drafts, onRemove = { viewModel.removeDraft(it) })
                }

                // MENTION SUGGESTIONS
                if (mentionOpen) {
                    Surface(shadowElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            mentionCandidates.take(6).forEach { name ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val newText = text.substring(0, atIndex) + "@$name " + text.substring(cursor)
                                            inputValue = androidx.compose.ui.text.input.TextFieldValue(newText, androidx.compose.ui.text.TextRange(atIndex + name.length + 2))
                                        }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("@$name", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                                }
                                HorizontalDivider(color = Slate200.copy(alpha = 0.5f))
                            }
                        }
                    }
                }

                // INPUT
                val inputBg = ChatSurfaceRaised
                val inputBorder = ChatDivider
                val inputTextColor = ChatText
                val inputPlaceholderColor = ChatMuted
                val hasComposedContent = inputValue.text.isNotBlank() || drafts.isNotEmpty()
                val isEditing = state.editing != null

                if (threadRootMessageId == null || threadRoot != null) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ChatBarSurface)
                        .chatBarDivider(atTop = true)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconButton(
                        onClick = {
                            if (isRecordingVoice) {
                                cancelVoiceRecording()
                            } else showAttachmentSheet = true
                        },
                        enabled = state.editing == null,
                        modifier = Modifier.size(44.dp).background(Color(0xFF1F2733), CircleShape)
                    ) {
                        Icon(
                            if (isRecordingVoice) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = if (isRecordingVoice) "Cancelar grabación" else "Adjuntar",
                            tint = if (isEditing) Slate500 else Indigo600
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(inputBg)
                            .border(1.dp, inputBorder, RoundedCornerShape(22.dp))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (isRecordingVoice) {
                            Text(
                                "Grabando ${recordingSeconds / 60}:${(recordingSeconds % 60).toString().padStart(2, '0')}",
                                color = Red600,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else BasicTextField(
                            value = inputValue,
                            onValueChange = { newValue ->
                                inputValue = newValue
                                viewModel.onTextChanged(newValue.text)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 20.dp, max = 128.dp),
                            textStyle = TextStyle(fontFamily = ChatFont, fontSize = 15.sp, color = inputTextColor),
                            cursorBrush = SolidColor(ChatAccent),
                            minLines = 1,
                            maxLines = 6,
                            decorationBox = { innerTextField ->
                                if (inputValue.text.isEmpty()) {
                                    Text(
                                        text = if (state.editing != null) "Editar mensaje…" else if (threadRootMessageId != null) "Agregar una respuesta…" else "Escribe un mensaje…",
                                        color = inputPlaceholderColor,
                                        fontSize = 15.sp
                                    )
                                }
                                innerTextField()
                            }
                        )
                    }

                    // Botón de Enviar (FUERA del contenedor de texto)
                    IconButton(
                        onClick = {
                            if (isRecordingVoice) {
                                stopVoiceRecording()
                            } else if (hasComposedContent) {
                                when {
                                    isEditing -> {
                                        viewModel.saveEdit(inputValue.text)
                                        inputValue = androidx.compose.ui.text.input.TextFieldValue("")
                                    }
                                    drafts.isNotEmpty() -> {
                                        viewModel.sendWithDrafts(inputValue.text)
                                        inputValue = androidx.compose.ui.text.input.TextFieldValue("")
                                    }
                                    else -> {
                                        viewModel.sendText(inputValue.text)
                                        inputValue = androidx.compose.ui.text.input.TextFieldValue("")
                                    }
                                }
                            } else if (ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                            ) {
                                startVoiceRecording()
                            } else {
                                microphonePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = ((!voiceSendState.isUploading && state.editing == null) || hasComposedContent) &&
                            drafts.none { it.status == DraftStatus.UPLOADING },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(ChatActionGradient)
                    ) {
                        Icon(
                            imageVector = when {
                                isRecordingVoice -> Icons.Filled.Stop
                                isEditing -> Icons.Filled.Check
                                hasComposedContent -> Icons.AutoMirrored.Filled.Send
                                else -> Icons.Outlined.Mic
                            },
                            contentDescription = when {
                                isRecordingVoice -> "Detener y enviar nota de voz"
                                isEditing -> "Guardar edicion"
                                hasComposedContent -> "Enviar mensaje"
                                else -> "Grabar nota de voz"
                            },
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                state.sendError?.let { error ->
                    Text(
                        text = error,
                        fontSize = 12.sp,
                        color = Color(0xFFFCA5A5),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Red50)
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

private fun createChatCameraUri(context: Context): Uri {
    val directory = File(context.cacheDir, "chat_camera").apply { mkdirs() }
    val image = File(directory, "chat_${UUID.randomUUID()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", image)
}

@Composable
private fun PinnedActionBar(
    color: Color,
    labelColor: Color,
    icon: @Composable () -> Unit,
    title: String,
    preview: String,
    onClose: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            icon()
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = labelColor, maxLines = 1)
                Text(preview, fontSize = 12.sp, color = labelColor.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Cancelar", tint = labelColor, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun DraftsRow(
    drafts: List<AttachmentDraft>,
    onRemove: (String) -> Unit
) {
    val uploading = drafts.any { it.status == DraftStatus.UPLOADING }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        drafts.forEach { draft ->
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, Slate200, RoundedCornerShape(12.dp))
            ) {
                if (draft.previewUri != null) {
                    AsyncImage(
                        model = draft.previewUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (draft.kind == AttachmentKind.PDF) "PDF"
                            else draft.fileName.substringAfterLast('.', "F").take(3).uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (draft.kind == AttachmentKind.PDF) Color(0xFFFCA5A5) else Indigo600
                        )
                    }
                }

                when (draft.status) {
                    DraftStatus.UPLOADING -> {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            Text("${draft.progress}%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    DraftStatus.ERROR -> {
                        Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                            Text("!", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    DraftStatus.DONE -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Emerald500),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }
                    DraftStatus.READY -> {}
                }

                IconButton(
                    onClick = { onRemove(draft.id) },
                    enabled = !uploading,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(18.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Quitar ${draft.fileName}", tint = Color.White, modifier = Modifier.size(11.dp))
                }
            }
        }
    }
}

@Composable
private fun animateTypingDot(delayMs: Int): State<Float> {
    val transition = rememberInfiniteTransition(label = "dot$delayMs")
    return transition.animateFloat(
        initialValue = 0.3f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, delayMillis = delayMs),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha$delayMs"
    )
}

@Composable
private fun ThreadHeader(subtitle: String, onNavigateBack: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onNavigateBack, modifier = Modifier.size(40.dp)) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver al chat")
            }
            Column(modifier = Modifier.padding(start = 4.dp)) {
                Text("Hilo", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text(subtitle, color = Slate500, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ChatHeader(
    conversation: ChatConversation,
    currentUserId: String,
    isGroup: Boolean,
    isSelf: Boolean,
    peerId: String?,
    peerName: String,
    peerPhoto: String?,
    onNavigateBack: () -> Unit,
    onNavigateToInfo: () -> Unit,
    onSearch: () -> Unit,
    onDeleteChat: (Boolean) -> Unit,
    onMute: () -> Unit,
    onPin: () -> Unit,
    onMedia: () -> Unit,
    onLeave: () -> Unit,
    isMessageSearchActive: Boolean,
    messageSearch: MessageSearchUiState,
    onMessageSearchQueryChange: (String) -> Unit,
    onPreviousSearchResult: () -> Unit,
    onNextSearchResult: () -> Unit,
    onCloseMessageSearch: () -> Unit,
    ephemeralState: StateFlow<ChatEphemeralState>
) {
    val ephemeral by ephemeralState.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val typingMap = ephemeral.typingMap
    val presence = ephemeral.peerPresence

    val peerTyping = peerId != null && !isSelf && (typingMap[peerId]?.let { now - it < 3500 } == true)
    val typingUids = typingMap.entries
        .filter { it.key != currentUserId && now - it.value < 3500 }
        .map { it.key }
    val groupTypingText = if (isGroup && typingUids.isNotEmpty()) {
        val names = typingUids.take(2).map { conversation.members[it]?.displayName ?: "Alguien" }
        when (typingUids.size) {
            1 -> "${names[0]} está escribiendo…"
            2 -> "${names[0]} y ${names[1]} están escribiendo…"
            else -> "${names[0]} y ${typingUids.size - 1} más están escribiendo…"
        }
    } else null

    Surface(modifier = Modifier.fillMaxWidth().chatBarDivider(), color = ChatBarSurface) {
        if (isMessageSearchActive) {
            MessageSearchHeader(
                state = messageSearch,
                onQueryChange = onMessageSearchQueryChange,
                onPrevious = onPreviousSearchResult,
                onNext = onNextSearchResult,
                onClose = onCloseMessageSearch
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onNavigateToInfo)
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onNavigateBack, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Volver", tint = ChatText)
                }

                Box(modifier = Modifier.size(42.dp)) {
                    val photo = if (isGroup) conversation.photoURL else peerPhoto
                    if (!photo.isNullOrBlank()) {
                        AsyncImage(
                            model = photo,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier.fillMaxSize().background(ChatAvatarGradient, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (isGroup) (conversation.name ?: "G").trim().take(1).uppercase() else initialsOf(peerName),
                                color = Color(0xFF0E1217),
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (!isSelf && !isGroup && presence?.isOnlineNow() == true) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .align(Alignment.BottomEnd)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .clip(CircleShape)
                                .background(Emerald500)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isSelf) "Mensajes guardados"
                        else if (isGroup) (conversation.name ?: "Grupo")
                        else peerName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isGroup -> groupTypingText ?: "${conversation.members.size} miembros"
                            isSelf -> "Escribirte a ti mismo"
                            peerTyping -> "escribiendo…"
                            presence?.isOnlineNow() == true -> "En línea"
                            presence != null -> formatLastSeen(presence.lastSeen)
                            else -> "Desconectado"
                        },
                        fontSize = 12.sp,
                        color = when {
                            isGroup -> Slate500
                            isSelf -> Slate500
                            peerTyping || presence?.isOnlineNow() == true -> Indigo600
                            else -> Slate500
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onSearch, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Default.Search, contentDescription = "Buscar mensajes", tint = ChatText)
                }
                ChatOptionsMenu(conversation, onSearch, onMute, onPin, onNavigateToInfo, onMedia, onDeleteChat, onLeave)
            }
        }
    }
}

private fun Modifier.chatBarDivider(atTop: Boolean = false): Modifier = drawWithContent {
    drawContent()
    val stroke = 1.dp.toPx()
    val y = if (atTop) stroke / 2 else size.height - stroke / 2
    drawLine(ChatBarBorder, Offset(0f, y), Offset(size.width, y), stroke)
}

@Composable
private fun MessageSearchHeader(
    state: MessageSearchUiState,
    onQueryChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit
) {
    val searchFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { searchFocusRequester.requestFocus() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Cerrar busqueda", tint = Slate500)
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).focusRequester(searchFocusRequester),
            singleLine = true,
            placeholder = { Text("Buscar mensajes") },
            supportingText = if (state.query.trim().length >= 2) {
                {
                    Text(
                        when {
                            state.isSearching -> "Buscando…"
                            state.error != null -> "No se pudo completar la búsqueda"
                            state.results.isEmpty() -> "Sin coincidencias"
                            else -> "${state.currentIndex + 1} de ${state.results.size}"
                        }
                    )
                }
            } else null,
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) }
        )
        if (state.query.isNotBlank()) {
            if (state.isSearching) {
                CircularProgressIndicator(Modifier.padding(horizontal = 8.dp).size(20.dp), strokeWidth = 2.dp)
            }
            IconButton(onClick = onPrevious, enabled = !state.isSearching && state.results.size > 1) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Resultado anterior")
            }
            IconButton(onClick = onNext, enabled = !state.isSearching && state.results.size > 1) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Resultado siguiente")
            }
        }
    }
}

@Composable
private fun TypingIndicatorItem(
    ephemeralState: StateFlow<ChatEphemeralState>,
    isGroup: Boolean,
    peerId: String?,
    currentUserId: String
) {
    val ephemeral by ephemeralState.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val typingMap = ephemeral.typingMap
    val peerTyping = peerId != null && !isGroup && (typingMap[peerId]?.let { now - it < 3500 } == true)

    if (!peerTyping) return

    Row(modifier = Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.Start) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, Slate200, RoundedCornerShape(topStart = 4.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(0, 150, 300).forEach { delayMs ->
                    val alpha by animateTypingDot(delayMs)
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Slate400.copy(alpha = alpha))
                    )
                }
            }
        }
    }
}
