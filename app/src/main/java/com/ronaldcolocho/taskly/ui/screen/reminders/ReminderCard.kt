package com.ronaldcolocho.taskly.ui.screen.reminders

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.reminder.*
import com.ronaldcolocho.taskly.util.AttachmentActions
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

private val reminderLocale = Locale.forLanguageTag("es")
private val reminderMonth = DateTimeFormatter.ofPattern("MMM", reminderLocale)
private val reminderDate = DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(reminderLocale)
private val reminderHour = DateTimeFormatter.ofPattern("h:mm a", reminderLocale)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReminderCard(
    reminder: Reminder,
    highlighted: Boolean,
    now: Long,
    today: LocalDate,
    zone: ZoneId,
    onEdit: () -> Unit,
    onSnooze: (Long) -> Unit,
    onAddReceipt: (Uri) -> Unit,
    onShowReceipts: () -> Unit,
    onDelete: () -> Unit,
    onComplete: () -> Unit,
    onRestore: () -> Unit
) {
    var showActions by remember { mutableStateOf(false) }
    var showSnooze by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(onAddReceipt) }
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val due = reminder.dueDate.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(zone) }
    val day = due?.toLocalDate()
    val days = day?.let { ChronoUnit.DAYS.between(today, it) }
    val overdue = days != null && (days < 0 || reminder.hasTime && reminder.dueDate < now)
    val amber = if (dark) Color(0xFFFFC22A) else Color(0xFF825000)
    val green = if (dark) Color(0xFF54D8AA) else Color(0xFF09744F)
    val tileTint = when {
        reminder.isCompleted -> colors.onSecondaryContainer
        overdue -> colors.error
        days == 0L || days == 1L -> amber
        else -> colors.onSecondaryContainer
    }
    val shape = RoundedCornerShape(24.dp)

    Column(
        Modifier.fillMaxWidth().clip(shape).background(colors.surface)
            .border(if (highlighted) 2.dp else 1.dp, if (highlighted) colors.primary else colors.outlineVariant, shape)
            .combinedClickable(onClick = onEdit, onLongClick = onEdit, onLongClickLabel = "Editar recordatorio")
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ReminderDateTile(day, tileTint, today.year)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(reminder.title, style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp, lineHeight = 21.sp),
                    fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (due != null) {
                        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Icon(Icons.Outlined.AccessTime, null, Modifier.size(15.dp), tint = colors.onSurfaceVariant)
                            Text(if (reminder.hasTime) due.format(reminderHour) else "Sin hora",
                                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (!reminder.isCompleted) {
                        val label = when {
                            days == null -> "Sin fecha"
                            overdue -> urgencyLabel(reminder.dueDate, reminder.hasTime, now)
                            days == 0L -> "Hoy"
                            days == 1L -> "Mañana"
                            else -> "En $days días"
                        }
                        val color = when {
                            overdue -> colors.error
                            days == null -> colors.onSurfaceVariant
                            days <= 7 -> amber
                            else -> green
                        }
                        ReminderBadge(label, color)
                    } else if (day == null) {
                        Text("Sin fecha", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (reminder.repeatType != ReminderRepeatType.NONE) ReminderBadge(reminder.repeatType.label, colors.onSecondaryContainer)
                    if (!reminder.isCompleted && reminder.snoozedUntil > now) ReminderBadge("Pospuesto", amber)
                }
            }
            Box {
                IconButton(onClick = { showActions = true }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Outlined.MoreVert, "Opciones del recordatorio", tint = colors.onSurfaceVariant)
                }
                DropdownMenu(showActions, onDismissRequest = { showActions = false }) {
                    DropdownMenuItem(text = { Text("Editar") }, onClick = {
                        showActions = false
                        onEdit()
                    })
                    DropdownMenuItem(text = { Text("Adjuntar comprobante") }, onClick = {
                        showActions = false
                        picker.launch(arrayOf("image/*", "application/pdf"))
                    })
                    DropdownMenuItem(text = { Text("Eliminar", color = colors.error) }, onClick = {
                        showActions = false
                        onDelete()
                    })
                }
            }
        }
        if (reminder.receipts.isNotEmpty()) ReminderAttachmentsRow(reminder.receipts, onShowReceipts)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = if (reminder.isCompleted) onRestore else onComplete,
                modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colors.secondaryContainer, contentColor = colors.onSecondaryContainer
                )
            ) {
                Icon(if (reminder.isCompleted) Icons.Outlined.Restore else Icons.Outlined.CheckCircle, null, Modifier.size(18.dp))
                Spacer(Modifier.width(7.dp))
                Text(if (reminder.isCompleted) "Restaurar" else "Completar")
            }
            if (!reminder.isCompleted) {
                Box(Modifier.weight(1f)) {
                    OutlinedButton(
                        onClick = { showSnooze = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.onSecondaryContainer)
                    ) {
                        Icon(Icons.Outlined.Alarm, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("Posponer")
                    }
                    DropdownMenu(showSnooze, onDismissRequest = { showSnooze = false }) {
                        DropdownMenuItem(text = { Text("15 minutos") }, onClick = {
                            showSnooze = false
                            onSnooze(System.currentTimeMillis() + 15 * 60_000L)
                        })
                        DropdownMenuItem(text = { Text("1 hora") }, onClick = {
                            showSnooze = false
                            onSnooze(System.currentTimeMillis() + 60 * 60_000L)
                        })
                        DropdownMenuItem(text = { Text("Mañana a las 9:00 a. m.") }, onClick = {
                            showSnooze = false
                            onSnooze(LocalDate.now(zone).plusDays(1).atTime(9, 0).atZone(zone).toInstant().toEpochMilli())
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun ReminderDateTile(day: LocalDate?, tint: Color, currentYear: Int) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.widthIn(min = 56.dp).heightIn(min = 60.dp).clip(RoundedCornerShape(16.dp))
            .background(tint.copy(alpha = 0.12f))
            .clearAndSetSemantics { contentDescription = day?.format(reminderDate) ?: "Sin fecha" }
            .padding(horizontal = 6.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (day == null) {
            Icon(Icons.Outlined.Event, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
        } else {
            Text(day.format(reminderMonth).trimEnd('.').uppercase(reminderLocale), color = tint,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 24.sp),
                fontWeight = FontWeight.ExtraBold)
            if (day.year != currentYear) {
                Text(day.year.toString(), color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowScope.ReminderBadge(label: String, tint: Color) {
    Text(label, Modifier.align(Alignment.CenterVertically).clip(CircleShape)
        .background(tint.copy(alpha = 0.13f)).padding(horizontal = 9.dp, vertical = 3.dp),
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = tint)
}

@Composable
private fun ReminderAttachmentsRow(receipts: List<Receipt>, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val image = receipts.firstOrNull { it.kind == "image" }
    val label = when {
        receipts.size == 1 && image != null -> "1 imagen adjunta"
        receipts.size == 1 -> "1 archivo adjunto"
        receipts.all { it.kind == "image" } -> "${receipts.size} imágenes adjuntas"
        else -> "${receipts.size} archivos adjuntos"
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.secondaryContainer.copy(alpha = 0.4f))
            .clickable(role = Role.Button, onClick = onClick).padding(7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(colors.secondaryContainer),
            contentAlignment = Alignment.Center) {
            if (image != null) {
                AsyncImage(image.url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else Icon(Icons.Outlined.Description, null, tint = colors.onSurfaceVariant)
        }
        Text(label, Modifier.weight(1f), color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.padding(end = 4.dp), tint = colors.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReminderAttachmentsSheet(receipts: List<Receipt>, onDismiss: () -> Unit, onRemove: (Receipt) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = colors.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Adjuntos del recordatorio", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onDismiss) { Text("Cerrar") }
        }
        if (receipts.isEmpty()) {
            Text("No hay adjuntos.", Modifier.padding(16.dp), color = colors.onSurfaceVariant)
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(receipts) { receipt ->
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.surface).padding(12.dp)) {
                    Text(receipt.name.ifBlank { if (receipt.kind == "image") "Imagen" else "PDF" },
                        style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (receipt.kind == "image") {
                        var unavailable by remember(receipt.url) { mutableStateOf(false) }
                        Box(Modifier.fillMaxWidth().heightIn(max = 280.dp).aspectRatio(1.4f), contentAlignment = Alignment.Center) {
                            AsyncImage(receipt.url, "Vista previa del adjunto", Modifier.fillMaxSize(), contentScale = ContentScale.Fit,
                                onError = { unavailable = true }, onSuccess = { unavailable = false })
                            if (unavailable) Text("No se pudo cargar la imagen.", color = colors.onSurfaceVariant)
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (receipt.kind != "image") {
                            TextButton(onClick = {
                                val uri = Uri.parse(receipt.url)
                                if (uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
                                    AttachmentActions.openExternal(context, receipt.url)
                                } else {
                                    Toast.makeText(context, "El enlace del PDF no está disponible.", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Abrir PDF") }
                        }
                        TextButton(onClick = { onRemove(receipt) }) { Text("Quitar adjunto", color = colors.error) }
                    }
                }
            }
        }
    }
}
