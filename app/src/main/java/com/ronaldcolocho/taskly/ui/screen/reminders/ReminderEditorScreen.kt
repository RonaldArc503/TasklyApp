package com.ronaldcolocho.taskly.ui.screen.reminders

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.reminder.Reminder
import com.ronaldcolocho.taskly.domain.model.reminder.ReminderRepeatType
import com.ronaldcolocho.taskly.domain.model.reminder.reminderTriggerTime
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileControlShape
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileHeader
import com.ronaldcolocho.taskly.ui.screen.profile.ProfilePagePadding
import com.ronaldcolocho.taskly.util.FileUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ReminderEditorScreen(reminderId: String?, viewModel: RemindersViewModel, onBack: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val busy by viewModel.saving.collectAsStateWithLifecycle()
    val data = state as? RemindersUiState.Success
    val reminder = reminderId?.let { id -> data?.let { (it.items + it.completedItems).firstOrNull { item -> item.id == id } } }

    BackHandler(enabled = busy) {}
    Column(Modifier.fillMaxSize().padding(horizontal = ProfilePagePadding).padding(top = 12.dp, bottom = 16.dp)) {
        ProfileHeader(
            if (reminderId == null) "Nuevo recordatorio" else "Editar recordatorio",
            Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver", !busy, onBack
        )
        if (reminderId == null || reminder != null) {
            ReminderForm(reminder, busy, onSaved = onBack, onSave = { title, due, timed, repeat, photo, result ->
                viewModel.saveReminder(reminder, title, due, timed, repeat, photo, result)
            })
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (data == null || data.isRefreshing) CircularProgressIndicator()
                else Text("Recordatorio no encontrado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReminderForm(
    reminder: Reminder?,
    busy: Boolean,
    onSaved: () -> Unit,
    onSave: (String, Long, Boolean, ReminderRepeatType, Uri?, (String?) -> Unit) -> Unit
) {
    val zone = ZoneId.systemDefault()
    val initial = remember(reminder?.id) {
        reminder?.dueDate?.takeIf { it > 0 }?.let { Instant.ofEpochMilli(it).atZone(zone) }
    }
    var title by rememberSaveable { mutableStateOf(reminder?.title.orEmpty()) }
    var day by rememberSaveable { mutableStateOf(initial?.toLocalDate()?.toEpochDay()) }
    var minute by rememberSaveable {
        mutableStateOf(initial?.takeIf { reminder?.hasTime == true }?.toLocalTime()?.let { it.hour * 60 + it.minute })
    }
    var repeat by rememberSaveable { mutableStateOf(reminder?.repeatType ?: ReminderRepeatType.NONE) }
    var imageUri by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val image = imageUri?.let(Uri::parse)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { selected ->
        if (selected != null) {
            imageUri = selected.toString()
            error = null
        }
    }
    val selectedDate = day?.let(LocalDate::ofEpochDay)
    val today = LocalDate.now(zone)
    val tomorrow = today.plusDays(1)
    val time = minute?.let { LocalTime.of(it / 60, it % 60) }
    val timed = time != null
    val unchangedDay = selectedDate == initial?.toLocalDate()
    val due = when {
        selectedDate == null -> 0L
        reminder != null && unchangedDay && !timed && !reminder.hasTime -> reminder.dueDate
        else -> selectedDate.atTime(time ?: LocalTime.of(9, 0)).atZone(zone).toInstant().toEpochMilli()
    }
    val colors = MaterialTheme.colorScheme
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT) }
    fun updateDate(date: LocalDate) {
        day = date.toEpochDay()
        error = null
    }
    val pickTime = {
        focus.clearFocus()
        TimePickerDialog(context, { _, hour, pickedMinute ->
            minute = hour * 60 + pickedMinute
            error = null
        }, time?.hour ?: 9, time?.minute ?: 0, android.text.format.DateFormat.is24HourFormat(context)).show()
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(19.dp)
        ) {
            ReminderField("Qué quieres recordar") {
                OutlinedTextField(
                    title, onValueChange = {
                        title = it
                        error = null
                    },
                    enabled = !busy, modifier = Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text("Escribe aquí", style = MaterialTheme.typography.bodyLarge) },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface, unfocusedContainerColor = colors.surface,
                        unfocusedBorderColor = colors.outlineVariant, unfocusedPlaceholderColor = colors.onSurfaceVariant
                    ),
                    shape = ProfileControlShape
                )
            }
            ReminderField("Fecha (obligatoria)") {
                val custom = selectedDate != null && selectedDate != today && selectedDate != tomorrow
                FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderOption("Hoy", selectedDate == today, !busy) { updateDate(today) }
                    ReminderOption("Mañana", selectedDate == tomorrow, !busy) { updateDate(tomorrow) }
                    ReminderOption(if (custom) selectedDate.format(dateFormatter) else "Otra fecha", custom, !busy) {
                        focus.clearFocus()
                        val date = selectedDate ?: today
                        DatePickerDialog(context, { _, year, month, dayOfMonth ->
                            updateDate(LocalDate.of(year, month + 1, dayOfMonth))
                        }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                    }
                }
            }
            ReminderField("Hora (opcional)") {
                val toggleTime = { checked: Boolean ->
                    if (checked) pickTime() else {
                        minute = null
                        error = null
                    }
                }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).background(colors.surface)
                        .toggleable(timed, enabled = !busy, role = Role.Switch, onValueChange = toggleTime)
                        .padding(horizontal = 18.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Agregar hora", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    Switch(timed, onCheckedChange = null, enabled = !busy, colors = SwitchDefaults.colors(
                        uncheckedThumbColor = colors.onSurfaceVariant, uncheckedTrackColor = colors.secondaryContainer,
                        uncheckedBorderColor = colors.secondaryContainer
                    ))
                }
                if (time != null) {
                    OutlinedButton(onClick = { pickTime() }, enabled = !busy, shape = ProfileControlShape) {
                        Text(time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
                    }
                }
            }
            ReminderField("Repetir") {
                BoxWithConstraints {
                    val columns = if (maxWidth >= 328.dp && LocalDensity.current.fontScale <= 1.2f) 4 else 2
                    FlowRow(
                        Modifier.fillMaxWidth().selectableGroup(), maxItemsInEachRow = columns,
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ReminderRepeatType.entries.forEach { type ->
                            ReminderOption(type.label, repeat == type, !busy, Modifier.weight(1f), compact = true) {
                                repeat = type
                                error = null
                            }
                        }
                    }
                }
            }
            if (reminder == null) {
                ReminderField("Adjuntar archivo (opcional)") {
                    ReminderImageOption(image, !busy, onPick = {
                        focus.clearFocus()
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }, onRemove = { imageUri = null; error = null })
                }
            }
        }

        val past = due > 0 && reminderTriggerTime(due, timed) <= System.currentTimeMillis()
        val hint = when {
            due <= 0L -> "Elige una fecha para continuar."
            past && repeat == ReminderRepeatType.NONE -> "La hora del aviso ya pasó. Se guardará sin una alarma nueva."
            past && (reminder == null || due != reminder.dueDate || timed != reminder.hasTime || repeat != reminder.repeatType) ->
                "El primer aviso se programará en la próxima fecha de repetición."
            else -> null
        }
        (error ?: hint)?.let {
            Text(it, Modifier.padding(start = 2.dp, bottom = 12.dp),
                color = if (error == null) colors.onSurfaceVariant else colors.error, style = MaterialTheme.typography.bodyMedium)
        }
        Button(
            onClick = {
                focus.clearFocus()
                error = null
                onSave(title, due, timed, repeat, image) { failure ->
                    if (failure == null) onSaved() else error = failure
                }
            },
            enabled = !busy && title.isNotBlank() && due > 0,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = ProfileControlShape,
            colors = ButtonDefaults.buttonColors(disabledContainerColor = colors.secondaryContainer,
                disabledContentColor = colors.onSurfaceVariant)
        ) {
            Text(when {
                busy -> "Guardando…"
                reminder != null -> "Guardar cambios"
                else -> "Guardar recordatorio"
            }, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun ReminderField(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(title, Modifier.padding(start = 2.dp), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

@Composable
private fun ReminderOption(
    text: String,
    selected: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onSelect: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.heightIn(min = 44.dp).clip(shape)
            .then(if (selected) Modifier.background(colors.primary) else Modifier.border(1.dp, colors.outlineVariant, shape))
            .selectable(selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(horizontal = if (compact) 4.dp else 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (selected) colors.onPrimary else colors.onSurface,
            style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ReminderImageOption(uri: Uri?, enabled: Boolean, onPick: () -> Unit, onRemove: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val filename by produceState<String?>(null, uri) {
        value = withContext(Dispatchers.IO) { uri?.let { FileUtil.getDisplayName(context, it) } }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
            .drawBehind {
                val stroke = 1.dp.toPx()
                drawRoundRect(
                    colors.onSurfaceVariant.copy(alpha = 0.45f), topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke), cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())))
                )
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onPick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (uri == null) Icon(Icons.Outlined.AttachFile, null, Modifier.size(24.dp), tint = colors.onSurfaceVariant)
        else AsyncImage(uri, null, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
        Column(Modifier.weight(1f)) {
            Text(if (uri == null) "Adjuntar imagen" else "Cambiar imagen",
                style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(if (uri == null) "Factura, recibo o cita" else filename ?: "Imagen seleccionada",
                style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (uri != null) {
            IconButton(onClick = onRemove, enabled = enabled) { Icon(Icons.Outlined.Close, "Quitar imagen") }
        }
    }
}
