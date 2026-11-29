package com.ronaldcolocho.taskly.ui.screen.reminders

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ronaldcolocho.taskly.domain.model.reminder.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private val RemindersPagePadding = 16.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RemindersScreen(
    onNewReminder: () -> Unit,
    onEditReminder: (String) -> Unit,
    highlightReminderId: String? = null,
    viewModel: RemindersViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val data = state as? RemindersUiState.Success
    val active = data?.items.orEmpty()
    val completed = data?.completedItems.orEmpty()
    var showCompleted by rememberSaveable { mutableStateOf(false) }
    var showDiagnostics by rememberSaveable { mutableStateOf(false) }
    var pendingDeletion by rememberSaveable { mutableStateOf<String?>(null) }
    var receiptReminderId by rememberSaveable { mutableStateOf<String?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val activeListState = rememberLazyListState()
    val completedListState = rememberLazyListState()
    val listState = if (showCompleted) completedListState else activeListState
    val colors = MaterialTheme.colorScheme
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val visible = if (showCompleted) completed else active
    val sections = remember(visible, showCompleted, today, now, zone) {
        if (showCompleted) listOf(null to visible)
        else {
            val grouped = visible.groupBy { reminderSection(it, today, zone, now) }
            ReminderSection.entries.mapNotNull { group -> grouped[group]?.let { group to it } }
        }
    }

    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                delay(60_000 - now % 60_000)
            }
        }
    }

    LaunchedEffect(data?.error) {
        data?.error?.let {
            snackbar.showSnackbar(it)
            viewModel.clearError()
        }
    }
    val target = highlightReminderId?.let { id -> (active + completed).firstOrNull { it.id == id } }
    var revealed by rememberSaveable(highlightReminderId) { mutableStateOf(false) }
    LaunchedEffect(target?.id, showCompleted, sections) {
        if (target != null && !revealed) {
            if (showCompleted != target.isCompleted) {
                showCompleted = target.isCompleted
                return@LaunchedEffect
            }
            val preceding = sections.takeWhile { (_, items) -> items.none { it.id == target.id } }
            val section = sections.getOrNull(preceding.size) ?: return@LaunchedEffect
            val offset = preceding.sumOf { (heading, items) -> items.size + if (heading == null) 0 else 1 }
            listState.scrollToItem(offset + (if (section.first == null) 0 else 1) + section.second.indexOfFirst { it.id == target.id })
            revealed = true
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = RemindersPagePadding).padding(top = 8.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Recordatorios", Modifier.weight(1f).padding(start = 4.dp),
                    style = MaterialTheme.typography.headlineLarge,
                    fontSize = 24.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold)
                IconButton(onClick = { showDiagnostics = true }) {
                    Icon(Icons.Outlined.Info, "Diagnóstico de recordatorios", tint = colors.onSurfaceVariant)
                }
            }
            ReminderTabs(active.size, completed.size, showCompleted) { showCompleted = it }

            when {
                data == null || data.isRefreshing -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                visible.isEmpty() -> EmptyReminderList(showCompleted)
                else -> {
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f), state = listState,
                        contentPadding = PaddingValues(top = 18.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        sections.forEachIndexed { index, (section, reminders) ->
                            if (section != null) {
                                item(key = section) {
                                    Text(section.label,
                                        Modifier.padding(start = 4.dp, top = if (index == 0) 0.dp else 8.dp)
                                            .semantics { heading() },
                                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                        color = colors.onSurfaceVariant)
                                }
                            }
                            items(reminders, key = Reminder::id) { reminder ->
                                ReminderCard(
                                    reminder = reminder, highlighted = reminder.id == highlightReminderId,
                                    now = now, today = today, zone = zone,
                                    onEdit = { onEditReminder(reminder.id) },
                                    onSnooze = { viewModel.snoozeReminder(reminder.id, it) },
                                    onAddReceipt = { viewModel.uploadReceipt(reminder.id, it) },
                                    onShowReceipts = { receiptReminderId = reminder.id },
                                    onDelete = { pendingDeletion = reminder.id },
                                    onComplete = { viewModel.completeReminder(reminder) },
                                    onRestore = { viewModel.restoreReminder(reminder) }
                                )
                            }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = {
                showCompleted = false
                onNewReminder()
            },
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = RemindersPagePadding, bottom = 22.dp),
            shape = RoundedCornerShape(20.dp),
            containerColor = colors.primary,
            contentColor = colors.onPrimary,
            icon = { Icon(Icons.Default.Add, "Nuevo recordatorio", Modifier.size(24.dp)) },
            text = { Text("Nuevo", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp))
    }

    if (showDiagnostics) {
        ModalBottomSheet(onDismissRequest = { showDiagnostics = false }, containerColor = colors.background) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = RemindersPagePadding)) {
                ReminderPermissionsCard(onRefresh = viewModel::refreshAlarms)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    receiptReminderId?.let { id ->
        val reminder = (active + completed).firstOrNull { it.id == id }
        if (reminder != null) {
            ReminderAttachmentsSheet(
                reminder.receipts,
                onDismiss = { receiptReminderId = null },
                onRemove = { viewModel.removeReceipt(id, it) }
            )
        }
    }
    pendingDeletion?.let { id ->
        AlertDialog(
            onDismissRequest = { pendingDeletion = null },
            title = { Text("Eliminar recordatorio") },
            text = { Text("Esta acción eliminará el recordatorio y cancelará su alarma.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteReminder(id)
                    pendingDeletion = null
                }) { Text("Eliminar") }
            },
            dismissButton = { TextButton(onClick = { pendingDeletion = null }) { Text("Cancelar") } }
        )
    }
}

@Composable
private fun EmptyReminderList(completed: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 88.dp, bottom = 104.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Outlined.Notifications, null, Modifier.size(44.dp), tint = colors.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        Text(if (completed) "No tienes recordatorios completados" else "No tienes recordatorios",
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        if (!completed) {
            Spacer(Modifier.height(6.dp))
            Text("Toca + para crear el primero.", style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ReminderTabs(active: Int, completed: Int, showCompleted: Boolean, onSelect: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().clip(shape).background(colors.surface)
            .border(1.dp, colors.outlineVariant, shape).selectableGroup().padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        ReminderTab("Activos", active, !showCompleted) { onSelect(false) }
        ReminderTab("Completados", completed, showCompleted) { onSelect(true) }
    }
}

@Composable
private fun RowScope.ReminderTab(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val color = if (selected) colors.onPrimary else colors.onSurfaceVariant
    Row(
        Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp))
            .then(if (selected) Modifier.background(colors.primary) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold, color = color, textAlign = TextAlign.Center)
        Text(count.toString(),
            Modifier.clip(CircleShape).background(if (selected) color.copy(alpha = 0.16f) else colors.secondaryContainer)
                .widthIn(min = 24.dp).padding(horizontal = 6.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            color = color, textAlign = TextAlign.Center)
    }
}

private enum class ReminderSection(val label: String) {
    OVERDUE("VENCIDOS"), TODAY("HOY"), TOMORROW("MAÑANA"), LATER("MÁS ADELANTE"), UNDATED("SIN FECHA")
}

private fun reminderSection(reminder: Reminder, today: LocalDate, zone: ZoneId, now: Long): ReminderSection {
    if (reminder.dueDate <= 0L) return ReminderSection.UNDATED
    if (reminder.hasTime && reminder.dueDate < now) return ReminderSection.OVERDUE
    val dueDay = Instant.ofEpochMilli(reminder.dueDate).atZone(zone).toLocalDate()
    val days = ChronoUnit.DAYS.between(today, dueDay)
    return when {
        days < 0 -> ReminderSection.OVERDUE
        days == 0L -> ReminderSection.TODAY
        days == 1L -> ReminderSection.TOMORROW
        else -> ReminderSection.LATER
    }
}

internal val ReminderRepeatType.label: String
    get() = when (this) {
        ReminderRepeatType.NONE -> "Nunca"
        ReminderRepeatType.DAILY -> "Diario"
        ReminderRepeatType.WEEKLY -> "Semanal"
        ReminderRepeatType.MONTHLY -> "Mensual"
    }
