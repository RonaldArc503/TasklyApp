package com.ronaldcolocho.taskly.ui.screen.reminders

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.data.alarm.ReminderAlarmManager
import com.ronaldcolocho.taskly.domain.model.reminder.Receipt
import com.ronaldcolocho.taskly.domain.model.reminder.Reminder
import com.ronaldcolocho.taskly.domain.model.reminder.ReminderRepeatType
import com.ronaldcolocho.taskly.domain.model.reminder.nextReminderOccurrenceAfter
import com.ronaldcolocho.taskly.domain.model.reminder.reminderTriggerTime
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.reminder.*
import com.ronaldcolocho.taskly.util.FileUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

sealed interface RemindersUiState {
    object Loading : RemindersUiState
    data class Success(
        val items: List<Reminder>,
        val completedItems: List<Reminder> = emptyList(),
        val error: String? = null,
        val isRefreshing: Boolean = false
    ) : RemindersUiState
}

@HiltViewModel
class RemindersViewModel @Inject constructor(
    private val getRemindersUseCase: GetRemindersUseCase,
    private val getCompletedRemindersUseCase: GetCompletedRemindersUseCase,
    private val createReminderUseCase: CreateReminderUseCase,
    private val updateReminderUseCase: UpdateReminderUseCase,
    private val deleteReminderUseCase: DeleteReminderUseCase,
    private val addReceiptUseCase: AddReceiptUseCase,
    private val removeReceiptUseCase: RemoveReceiptUseCase,
    private val getCurrentUserIdUseCase: GetCurrentUserIdUseCase,
    private val cloudinaryRepository: ICloudinaryRepository,
    private val alarmManager: ReminderAlarmManager,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<RemindersUiState>(
        RemindersUiState.Success(emptyList(), isRefreshing = true)
    )
    val uiState: StateFlow<RemindersUiState> = _uiState.asStateFlow()
    private val _saving = MutableStateFlow(false)
    val saving = _saving.asStateFlow()

    private val currentUserId = getCurrentUserIdUseCase()
    private val activeReminders = MutableStateFlow<List<Reminder>>(emptyList())
    private val completedReminders = MutableStateFlow<List<Reminder>>(emptyList())

    init {
        loadReminders()
    }

    private fun loadReminders() {
        if (currentUserId == null) {
            _uiState.value = RemindersUiState.Success(emptyList(), error = "No hay una sesión activa.")
            return
        }
        viewModelScope.launch {
            getCompletedRemindersUseCase(currentUserId)
                .catch { showError("No se pudieron cargar los recordatorios completados.") }
                .collect { completed ->
                    completedReminders.value = completed
                    val state = _uiState.value as? RemindersUiState.Success ?: return@collect
                    _uiState.value = state.copy(completedItems = completed)
                }
        }
        viewModelScope.launch {
            var lastAlarmSignature: List<Triple<String, Long, String>>? = null
            getRemindersUseCase(currentUserId)
                .catch {
                    val state = _uiState.value as? RemindersUiState.Success ?: return@catch
                    _uiState.value = state.copy(error = "No se pudieron cargar los recordatorios.", isRefreshing = false)
                }
                .collect { list ->
                activeReminders.value = list
                val alarmSignature = list.map { Triple(it.id, it.snoozedUntil.takeIf { t -> t > 0L } ?: it.dueDate, "${it.title}:${it.hasTime}") }.sortedBy { it.first }
                if (alarmSignature != lastAlarmSignature) {
                    lastAlarmSignature = alarmSignature
                    withContext(Dispatchers.Default) { alarmManager.scheduleAlarms(list) }
                }

                // Sort by urgency, then dueDate, then createdAt
                val sorted = list.sortedWith { a, b ->
                    val ua = a.urgency.ordinal
                    val ub = b.urgency.ordinal
                    if (ua != ub) return@sortedWith ua.compareTo(ub)
                    if (a.dueDate > 0 && b.dueDate > 0) return@sortedWith a.dueDate.compareTo(b.dueDate)
                    b.createdAt.compareTo(a.createdAt)
                }
                val error = (_uiState.value as? RemindersUiState.Success)?.error
                _uiState.value = RemindersUiState.Success(sorted, completedReminders.value, error)
            }
        }
    }

    fun refreshAlarms() {
        alarmManager.scheduleAlarms(activeReminders.value)
    }

    fun saveReminder(
        previous: Reminder?,
        title: String,
        dueDate: Long,
        hasTime: Boolean,
        repeatType: ReminderRepeatType,
        image: Uri?,
        onResult: (String?) -> Unit
    ) {
        if (_saving.value) return
        val uid = currentUserId
        val invalid = when {
            uid == null -> "No hay una sesión activa."
            title.isBlank() -> "Escribe el detalle del aviso."
            dueDate <= 0L -> "Selecciona una fecha para el recordatorio."
            else -> null
        }
        if (invalid != null || uid == null) {
            onResult(invalid)
            return
        }
        _saving.value = true
        viewModelScope.launch {
            val error = try {
                val scheduleChanged = previous == null || previous.dueDate != dueDate ||
                    previous.hasTime != hasTime || previous.repeatType != repeatType
                val anchor = if (previous != null && previous.dueDate == dueDate) previous.effectiveAnchorDay
                else Instant.ofEpochMilli(dueDate).atZone(ZoneId.systemDefault()).dayOfMonth
                val triggerAt = reminderTriggerTime(dueDate, hasTime)
                val now = System.currentTimeMillis()
                val savedDate = if (scheduleChanged && repeatType != ReminderRepeatType.NONE && triggerAt <= now) {
                    nextReminderOccurrenceAfter(triggerAt, repeatType, anchor, now)
                } else dueDate
                val saved = if (previous == null) {
                    val receipt = image?.let { uploadReceiptFile(it, uid, allowPdf = false) }
                    createReminderUseCase(uid, title.trim(), savedDate, hasTime, repeatType, anchor, listOfNotNull(receipt))
                } else {
                    val updated = previous.copy(
                        title = title.trim(), dueDate = savedDate, hasTime = hasTime,
                        repeatType = repeatType, anchorDay = anchor, snoozedUntil = if (scheduleChanged) 0L else previous.snoozedUntil
                    )
                    updateReminderUseCase(uid, previous.id, mapOf(
                        "title" to updated.title, "dueDate" to updated.dueDate, "hasTime" to updated.hasTime,
                        "repeatType" to updated.repeatType.name, "anchorDay" to anchor, "snoozedUntil" to updated.snoozedUntil
                    ))
                    updated
                }
                runCatching { alarmManager.scheduleReminder(saved) }.onFailure {
                    showError("Se guardó el recordatorio, pero no se pudo programar la alarma.")
                }
                null
            } catch (error: CancellationException) {
                throw error
            } catch (error: ReceiptUploadException) {
                error.message
            } catch (_: Exception) {
                "No se pudo guardar el recordatorio. Inténtalo de nuevo."
            } finally {
                _saving.value = false
            }
            onResult(error)
        }
    }

    fun deleteReminder(id: String) {
        if (currentUserId == null) return
        viewModelScope.launch {
            try {
                deleteReminderUseCase(currentUserId, id)
                alarmManager.cancel(id)
            } catch (e: Exception) {
                showError("Error al eliminar.")
            }
        }
    }

    fun completeReminder(reminder: Reminder) {
        if (currentUserId == null) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            if (reminder.repeatType == com.ronaldcolocho.taskly.domain.model.reminder.ReminderRepeatType.NONE) {
                alarmManager.cancel(reminder.id)
                val patch = mapOf(
                    "isCompleted" to true,
                    "completedAt" to now,
                    "snoozedUntil" to 0L
                )
                runCatching { updateReminderUseCase(currentUserId, reminder.id, patch) }
                    .onFailure { showError("No se pudo completar el recordatorio.") }
            } else {
                // 1. Archive current period instance into completed history
                val archiveId = "rem-hist-${now.toString(36)}-${java.util.UUID.randomUUID().toString().take(6)}"
                val periodLabel = com.ronaldcolocho.taskly.domain.model.reminder.reminderTimeLabel(reminder.dueDate, false)
                val archiveRecord = reminder.copy(
                    id = archiveId,
                    title = "${reminder.title} ($periodLabel)",
                    isCompleted = true,
                    completedAt = now,
                    repeatType = com.ronaldcolocho.taskly.domain.model.reminder.ReminderRepeatType.NONE,
                    snoozedUntil = 0L
                )
                runCatching {
                    createReminderUseCase.repo.addReminder(currentUserId, archiveRecord)
                }

                // 2. Advance active recurring reminder to next cycle and clear receipts
                val nextDue = com.ronaldcolocho.taskly.domain.model.reminder.nextReminderOccurrence(
                    dueDate = reminder.dueDate,
                    repeatType = reminder.repeatType,
                    anchorDay = reminder.effectiveAnchorDay,
                    completedAt = now
                )
                val patch = mapOf(
                    "dueDate" to nextDue,
                    "completedAt" to now,
                    "receipts" to emptyList<Map<String, Any>>(),
                    "snoozedUntil" to 0L
                )
                runCatching { updateReminderUseCase(currentUserId, reminder.id, patch) }
                    .onSuccess {
                        val advanced = reminder.copy(
                            dueDate = nextDue,
                            receipts = emptyList(),
                            snoozedUntil = 0L
                        )
                        alarmManager.scheduleReminder(advanced)
                    }
                    .onFailure { showError("No se pudo completar el recordatorio.") }
            }
        }
    }

    fun restoreReminder(reminder: Reminder) {
        if (currentUserId == null) return
        viewModelScope.launch {
            runCatching { updateReminderUseCase(currentUserId, reminder.id, mapOf("isCompleted" to false, "completedAt" to 0L)) }
                .onFailure { showError("No se pudo restaurar el recordatorio.") }
        }
    }

    fun snoozeReminder(id: String, until: Long) {
        if (currentUserId == null) return
        viewModelScope.launch {
            runCatching {
                updateReminderUseCase(currentUserId, id, mapOf("snoozedUntil" to until))
                activeReminders.value.firstOrNull { it.id == id }?.let { reminder ->
                    alarmManager.scheduleReminder(reminder.copy(snoozedUntil = until))
                }
            }.onFailure { showError("No se pudo posponer el recordatorio.") }
        }
    }

    fun uploadReceipt(reminderId: String, uri: Uri) {
        if (currentUserId == null) return
        viewModelScope.launch {
            try {
                val receipt = uploadReceiptFile(uri, currentUserId, allowPdf = true)
                addReceiptUseCase(currentUserId, reminderId, receipt)
            } catch (error: CancellationException) {
                throw error
            } catch (error: ReceiptUploadException) {
                showError(error.message.orEmpty())
            } catch (_: Exception) {
                showError("No se pudo guardar el comprobante.")
            }
        }
    }

    private suspend fun uploadReceiptFile(uri: Uri, uid: String, allowPdf: Boolean): Receipt =
        withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            val kind = when {
                mimeType.startsWith("image/") -> "image"
                mimeType == "application/pdf" && allowPdf -> "pdf"
                else -> throw ReceiptUploadException(if (allowPdf) "Selecciona una imagen o un PDF." else "Selecciona una imagen válida.")
            }
            val name = FileUtil.getDisplayName(context, uri)?.take(200) ?: if (kind == "image") "Imagen" else "Comprobante.pdf"
            val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            val file = File.createTempFile("reminder-receipt-", extension?.let { ".$it" } ?: ".tmp", context.cacheDir)
            try {
                val input = resolver.openInputStream(uri) ?: throw ReceiptUploadException("No se pudo abrir el archivo.")
                input.use { source ->
                    file.outputStream().use { target ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var copied = 0L
                        var count = source.read(buffer)
                        while (count != -1) {
                            copied += count
                            if (FileUtil.isTooBig(copied)) throw ReceiptUploadException("El archivo supera los 20 MB.")
                            target.write(buffer, 0, count)
                            count = source.read(buffer)
                        }
                        if (copied == 0L) throw ReceiptUploadException("El archivo está vacío.")
                    }
                }
                val attachment = cloudinaryRepository.uploadFile(file, mimeType, uid).getOrElse {
                    if (it is CancellationException) throw it
                    throw ReceiptUploadException("No se pudo subir el archivo. Inténtalo de nuevo.")
                }
                Receipt(attachment.publicId, attachment.url, name, attachment.size, kind)
            } finally {
                file.delete()
            }
        }

    private class ReceiptUploadException(message: String) : Exception(message)

    fun removeReceipt(reminderId: String, receipt: Receipt) {
        if (currentUserId == null) return
        viewModelScope.launch {
            try {
                removeReceiptUseCase(currentUserId, reminderId, receipt)
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    private fun showError(msg: String) {
        val curr = _uiState.value
        if (curr is RemindersUiState.Success) {
            _uiState.value = curr.copy(error = msg)
        }
    }

    fun clearError() {
        val curr = _uiState.value
        if (curr is RemindersUiState.Success) {
            _uiState.value = curr.copy(error = null)
        }
    }
}
