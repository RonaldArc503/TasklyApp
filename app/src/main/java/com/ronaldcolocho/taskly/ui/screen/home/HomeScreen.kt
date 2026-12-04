package com.ronaldcolocho.taskly.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.model.reminder.Urgency
import com.ronaldcolocho.taskly.ui.state.HomeUiState
import com.ronaldcolocho.taskly.ui.theme.ChatFont
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun HomeScreen(
    onOpenTasks: () -> Unit,
    onNewTask: () -> Unit,
    onOpenChatList: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenReminders: () -> Unit,
    onOpenReminder: (String) -> Unit,
    onNewReminder: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenProfile: () -> Unit,
    colors: HomeColors,
    viewModel: HomeViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(60_000 - now % 60_000)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.Center) {
        when (val data = state) {
            HomeUiState.Loading -> CircularProgressIndicator(color = colors.link)
            is HomeUiState.Error -> Text(data.message, Modifier.padding(24.dp), color = colors.text)
            is HomeUiState.Success -> HomeContent(
                data, now, colors, onOpenTasks, onNewTask, onOpenChatList, onOpenChat,
                onOpenReminders, onOpenReminder, onNewReminder, onOpenMusic, onOpenProfile
            )
        }
    }
}

@Composable
internal fun HomeContent(
    state: HomeUiState.Success,
    now: Long,
    colors: HomeColors,
    onOpenTasks: () -> Unit,
    onNewTask: () -> Unit,
    onOpenChatList: () -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenReminders: () -> Unit,
    onOpenReminder: (String) -> Unit,
    onNewReminder: () -> Unit,
    onOpenMusic: () -> Unit,
    onOpenProfile: () -> Unit
) {
    val firstName = state.user?.displayName.orEmpty().trim().takeWhile { !it.isWhitespace() }
    val localTime = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault())
    val agenda = remember(state.activeReminders, now) { homeAgenda(state.activeReminders, now) }

    CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = ChatFont, letterSpacing = 0.sp)) {
        LazyColumn(
            Modifier.fillMaxSize().background(colors.background).drawBehind {
                val top = Offset(size.width, 0f)
                val side = Offset(0f, size.height * 0.48f)
                drawRect(Brush.radialGradient(listOf(colors.topGlow, Color.Transparent), top, size.width * 0.74f))
                drawRect(Brush.radialGradient(listOf(colors.sideGlow, Color.Transparent), side, size.width * 0.61f))
            },
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp)
        ) {
            item {
                HomeHeader(firstName, state.user?.photoURL.orEmpty(), localTime.hour,
                    state.activeReminders.size, colors, onOpenProfile, onOpenReminders)
                Spacer(Modifier.height(16.dp))
                HomeHero(agenda.firstOrNull(), state.pendingTasksCount, onOpenTasks, onOpenReminder, onNewReminder)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeShortcut("Nueva tarea", Icons.Outlined.AddCircleOutline, colors.mint, colors,
                        Modifier.weight(1f), onNewTask)
                    HomeShortcut("Recordatorio", Icons.Outlined.Alarm, colors.pink, colors,
                        Modifier.weight(1f), onNewReminder)
                    HomeShortcut("Música", Icons.Outlined.MusicNote, colors.link, colors,
                        Modifier.weight(1f), onOpenMusic)
                }
            }
            item {
                Spacer(Modifier.height(14.dp))
                HomeSectionHeader("Mensajes recientes", "Ver chat", colors, onOpenChatList)
                val chat = state.recentConversation
                if (chat == null) {
                    HomeEmpty("Sin conversaciones recientes", colors)
                } else {
                    HomeConversationItem(chat, state.currentUserId, now, colors) { onOpenChat(chat.id) }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                HomeSectionHeader("Próximos recordatorios", "Ver todos", colors, onOpenReminders)
                if (agenda.isEmpty()) {
                    HomeEmpty("Sin recordatorios próximos", colors)
                } else {
                    HomeTimeline(agenda, colors, onOpenReminder)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    name: String,
    photo: String,
    hour: Int,
    activeReminders: Int,
    colors: HomeColors,
    onOpenProfile: () -> Unit,
    onOpenReminders: () -> Unit
) {
    val greeting = when (hour) {
        in 5..11 -> "Buenos días"
        in 12..18 -> "Buenas tardes"
        else -> "Buenas noches"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(Brush.linearGradient(listOf(Color(0xFF8C6CFB), Color(0xFFDA88C5))))
                .semantics { contentDescription = "Abrir perfil" }
                .clickable(role = Role.Button, onClick = onOpenProfile),
            contentAlignment = Alignment.Center
        ) {
            Text(name.firstOrNull()?.uppercase() ?: "T", color = Color.White,
                fontSize = 19.sp, fontWeight = FontWeight.Bold)
            if (photo.isNotBlank()) {
                AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(greeting, color = colors.muted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(name.ifBlank { "Taskly" }, color = colors.text, fontSize = 22.sp,
                lineHeight = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(48.dp).background(colors.bell, CircleShape)
                .semantics {
                    contentDescription = when (activeReminders) {
                        0 -> "Avisos"
                        1 -> "Avisos, 1 recordatorio activo"
                        else -> "Avisos, $activeReminders recordatorios activos"
                    }
                }
                .clickable(role = Role.Button, onClick = onOpenReminders),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Notifications, null, Modifier.size(24.dp), tint = colors.pink)
            if (activeReminders > 0) {
                Text(if (activeReminders > 99) "99+" else activeReminders.toString(),
                    modifier = Modifier.align(Alignment.TopEnd).padding(1.dp).clip(CircleShape)
                        .background(HomeBadgePink).sizeIn(minWidth = 19.dp)
                        .padding(horizontal = 3.dp, vertical = 2.dp).clearAndSetSemantics {},
                    color = Color(0xFF441825), fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeHero(
    next: HomeReminder?,
    pending: Int,
    onOpenTasks: () -> Unit,
    onOpenReminder: (String) -> Unit,
    onNewReminder: () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().shadow(14.dp, shape, ambientColor = HomeViolet, spotColor = HomeViolet)
            .clip(shape).background(HomeHeroGradient)
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.13f), 65.dp.toPx(), Offset(size.width - 31.dp.toPx(), 25.dp.toPx()))
                drawCircle(Color.White.copy(alpha = 0.11f), 28.dp.toPx(), Offset(size.width - 56.dp.toPx(), 86.dp.toPx()))
            }
            .padding(18.dp)
    ) {
        Text("LO SIGUIENTE", color = Color(0xFFF4E9FF), fontSize = 12.sp,
            fontWeight = FontWeight.Bold, letterSpacing = 0.45.sp)
        Spacer(Modifier.height(5.dp))
        Text(next?.title ?: if (pending == 0) "Todo al día" else "Tareas por hacer",
            color = Color.White, fontSize = 24.sp, lineHeight = 27.sp,
            fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
        if (next != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                "${next.dueLabel} · Confía en ti, puedes con lo que sigue.",
                color = Color(0xFFF9F2FF), fontSize = 14.sp, lineHeight = 17.sp
            )
        }
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            HomePill(if (next == null) "Crear recordatorio" else "Ver recordatorio",
                Color.White, Color(0xFF2C246D)) {
                if (next == null) onNewReminder() else onOpenReminder(next.id)
            }
            HomePill("$pending ${if (pending == 1) "pendiente" else "pendientes"}",
                Color.White.copy(alpha = 0.19f), Color.White, onOpenTasks)
        }
    }
}

@Composable
private fun HomePill(label: String, background: Color, textColor: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .sizeIn(minHeight = 48.dp).padding(vertical = 4.dp).background(background, CircleShape)
            .padding(horizontal = 15.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HomeShortcut(
    label: String,
    icon: ImageVector,
    tint: Color,
    colors: HomeColors,
    modifier: Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier.homeCard(colors).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp).padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, null, Modifier.size(22.dp), tint = tint)
        Text(label, color = colors.text, fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
private fun HomeSectionHeader(title: String, action: String, colors: HomeColors, onAction: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f).semantics { heading() }, color = colors.text,
            fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
        Box(Modifier.clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onAction)
            .heightIn(min = 48.dp), contentAlignment = Alignment.CenterEnd) {
            Text(action, color = colors.link, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun HomeConversationItem(chat: ChatConversation, userId: String, now: Long, colors: HomeColors, onClick: () -> Unit) {
    val otherId = chat.participantIds.firstOrNull { it != userId }
    val name = when {
        chat.isGroup -> chat.name?.takeIf(String::isNotBlank) ?: "Grupo"
        otherId == null && chat.participantIds.isNotEmpty() -> "Mensajes guardados"
        else -> otherId?.let(chat.members::get)?.displayName?.takeIf(String::isNotBlank) ?: "Usuario"
    }
    val zone = ZoneId.systemDefault()
    val time = Instant.ofEpochMilli(chat.lastMessageAt).atZone(zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val timeLabel = (if (time.toLocalDate() == today) HomeChatTime else HomeChatDate).format(time)

    Row(
        Modifier.fillMaxWidth().homeCard(colors).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Box(Modifier.size(46.dp).background(colors.avatar, CircleShape), contentAlignment = Alignment.Center) {
            Icon(if (chat.isGroup) Icons.Filled.Group else Icons.Filled.Person, null,
                Modifier.size(21.dp), tint = colors.muted)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(name, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(chat.lastMessage.ifBlank { "Nuevo chat" }, color = colors.muted, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(timeLabel, color = colors.muted, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            if (chat.unreadCount > 0) {
                Text(if (chat.unreadCount > 99) "99+" else chat.unreadCount.toString(),
                    Modifier.background(colors.violetBadge, CircleShape).padding(horizontal = 6.dp, vertical = 2.dp),
                    color = colors.violetText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun HomeTimeline(reminders: List<HomeReminder>, colors: HomeColors, onOpenReminder: (String) -> Unit) {
    Column {
        reminders.forEachIndexed { index, reminder ->
            val (marker, badge, label) = when (reminder.urgency) {
                Urgency.RED -> Triple(colors.pink, colors.pinkBadge, colors.pinkText)
                Urgency.ORANGE -> Triple(colors.link, colors.violetBadge, colors.violetText)
                else -> Triple(colors.mint, colors.mintBadge, colors.mintText)
            }
            val gap = if (index == reminders.lastIndex) 0.dp else 8.dp
            Row(
                Modifier.fillMaxWidth().drawBehind {
                    val center = Offset(9.dp.toPx(), (size.height - gap.toPx()) / 2f)
                    if (reminders.size > 1) {
                        drawLine(colors.border,
                            Offset(center.x, if (index == 0) center.y else 0f),
                            Offset(center.x, if (index == reminders.lastIndex) center.y else size.height),
                            strokeWidth = 2.dp.toPx())
                    }
                    if (index == 0) {
                        drawCircle(Brush.radialGradient(listOf(marker.copy(alpha = 0.42f), Color.Transparent),
                            center, 17.dp.toPx()), 17.dp.toPx(), center)
                        drawCircle(marker, 8.dp.toPx(), center)
                    } else {
                        drawCircle(colors.background, 7.dp.toPx(), center)
                        drawCircle(marker, 7.dp.toPx(), center, style = Stroke(2.5.dp.toPx()))
                    }
                }.padding(start = 28.dp, bottom = gap)
            ) {
                Row(
                    Modifier.fillMaxWidth().homeCard(colors).clickable(role = Role.Button) { onOpenReminder(reminder.id) }
                        .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(reminder.title, Modifier.weight(1f), color = colors.text,
                        fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(reminder.shortLabel, Modifier.background(badge, CircleShape)
                        .padding(horizontal = 9.dp, vertical = 4.dp), color = label,
                        fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun HomeEmpty(message: String, colors: HomeColors) {
    Text(message, Modifier.fillMaxWidth().homeCard(colors).padding(14.dp), color = colors.muted, fontSize = 13.sp)
}

private fun Modifier.homeCard(colors: HomeColors): Modifier {
    val shape = RoundedCornerShape(18.dp)
    return clip(shape).background(Brush.verticalGradient(listOf(colors.cardTop, colors.cardBottom)))
        .border(1.dp, colors.border, shape)
}

private val HomeChatTime = DateTimeFormatter.ofPattern("HH:mm")
private val HomeChatDate = DateTimeFormatter.ofPattern("dd/MM")
