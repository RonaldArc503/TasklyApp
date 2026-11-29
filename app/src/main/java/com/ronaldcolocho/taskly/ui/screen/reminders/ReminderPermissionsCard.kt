package com.ronaldcolocho.taskly.ui.screen.reminders

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

@Composable
fun ReminderPermissionsCard(compact: Boolean = false, onRefresh: () -> Unit = {}) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    var revision by remember { mutableIntStateOf(0) }
    val refresh by rememberUpdatedState(onRefresh)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                revision++
                refresh()
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    val rows = remember(context, revision) { readPermissionStatuses(context) }
    val recheck = {
        revision++
        refresh()
    }
    if (compact) {
        PermissionSummary(rows, recheck, onAdjust = { openPermissionSettings(context, it) })
        return
    }

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Diagnóstico de recordatorios", style = MaterialTheme.typography.titleMedium)
            Text("Estado actual del sistema. Android controla estos permisos y puede revocarlos tras una actualizaciÃ³n o cambio del sistema.", style = MaterialTheme.typography.bodySmall)
            rows.forEach { (title, status, action) ->
                Row(Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(title)
                        Text(status, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { openPermissionSettings(context, action) }) { Text("Ajustar") }
                }
            }
            Text("Con fecha y hora futuras se programa la alarma; los avisos sin hora no activan la pantalla. Si tu teléfono tiene permisos de inicio automático o ventanas en segundo plano, revísalos también en la información de Taskly.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = recheck) { Text("Volver a comprobar") }
        }
    }
}

private const val ReminderChannel = "reminders_alarm_channel"

private data class PermissionStatus(
    val title: String,
    val detail: String,
    val action: String,
    val ready: Boolean
)

private fun readPermissionStatuses(context: Context): List<PermissionStatus> {
    val notifications = context.getSystemService(NotificationManager::class.java)
    val alarms = context.getSystemService(AlarmManager::class.java)
    val battery = context.getSystemService(PowerManager::class.java)
    val channel = notifications.getNotificationChannel(ReminderChannel)
    val notificationsReady = notifications.areNotificationsEnabled()
    val exactAlarmsReady = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
    val fullScreenReady = Build.VERSION.SDK_INT < 34 || notifications.canUseFullScreenIntent()
    val overlaysReady = Settings.canDrawOverlays(context)
    val batteryReady = battery.isIgnoringBatteryOptimizations(context.packageName)

    fun status(ready: Boolean) = if (ready) "Habilitado" else "Deshabilitado"

    return listOf(
        PermissionStatus("Notificaciones", status(notificationsReady), Settings.ACTION_APP_NOTIFICATION_SETTINGS, notificationsReady),
        PermissionStatus(
            "Canal de recordatorios",
            when {
                channel == null -> "Se crea con el primer aviso"
                channel.importance >= NotificationManager.IMPORTANCE_HIGH -> "Habilitado: prioridad alta"
                else -> "Bloqueado o con prioridad baja"
            },
            Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS,
            channel == null || channel.importance >= NotificationManager.IMPORTANCE_HIGH
        ),
        PermissionStatus(
            "Alarmas exactas",
            if (exactAlarmsReady) "Habilitado" else "Deshabilitado: no se pueden programar alarmas",
            if (Build.VERSION.SDK_INT >= 31) Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM else Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            exactAlarmsReady
        ),
        PermissionStatus(
            "Pantalla completa", status(fullScreenReady),
            if (Build.VERSION.SDK_INT >= 34) Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT else Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            fullScreenReady
        ),
        PermissionStatus("Mostrar sobre otras apps", status(overlaysReady), Settings.ACTION_MANAGE_OVERLAY_PERMISSION, overlaysReady),
        PermissionStatus(
            "Batería (recomendado)", if (batteryReady) "Sin optimización" else "Optimización activa",
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS, batteryReady
        )
    )
}

private fun openPermissionSettings(context: Context, action: String) {
    val intent = Intent(action).apply {
        when (action) {
            Settings.ACTION_APP_NOTIFICATION_SETTINGS, Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS -> {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                putExtra(Settings.EXTRA_CHANNEL_ID, ReminderChannel)
            }
            Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS -> Unit
            else -> data = Uri.parse("package:${context.packageName}")
        }
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "No se pudo abrir este ajuste. Busca Taskly en los ajustes de Android.", Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun PermissionSummary(rows: List<PermissionStatus>, onRefresh: () -> Unit, onAdjust: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val (ready, pending) = rows.partition(PermissionStatus::ready)
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val success = if (dark) Color(0xFF2BD6A2) else Color(0xFF067654)
    val warning = if (dark) Color(0xFFFFC422) else Color(0xFF855500)
    val statusColor = if (pending.isEmpty()) success else warning
    val buttonText = MaterialTheme.typography.bodyLarge.copy(lineHeight = 18.sp, letterSpacing = 0.sp)

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surface)
            .padding(horizontal = 18.dp)
    ) {
        Column(Modifier.padding(top = 16.dp, bottom = 14.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Permisos de avisos", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.widthIn(max = 128.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(Modifier.size(8.dp).background(statusColor, CircleShape))
                    Text(if (pending.isEmpty()) "Todo listo" else "${pending.size} por revisar",
                        color = statusColor, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("${ready.size} de ${rows.size} listos. Android puede revocarlos tras una actualización.",
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 16.sp))
        }
        if (pending.isNotEmpty()) {
            HorizontalDivider()
            pending.forEach { PermissionSummaryRow(it, success, onAdjust) }
        }
        if (expanded && ready.isNotEmpty()) {
            HorizontalDivider()
            ready.forEach { PermissionSummaryRow(it, success, onAdjust) }
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { expanded = !expanded }, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text(if (expanded) "Ocultar permisos" else "Ver todos los permisos",
                    color = colors.onSurfaceVariant, style = buttonText, textAlign = TextAlign.Center)
            }
            TextButton(onClick = onRefresh, modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp)) {
                Text("Volver a comprobar", style = buttonText, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun PermissionSummaryRow(permission: PermissionStatus, success: Color, onAdjust: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val battery = permission.action == Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS
    Row(
        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(if (battery) "Batería" else permission.title,
                style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp), fontWeight = FontWeight.Medium)
            Text(if (battery && !permission.ready) "La optimización puede retrasar tus avisos" else permission.detail,
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 16.sp), color = colors.onSurfaceVariant)
        }
        if (permission.ready) {
            Icon(Icons.Default.Check, contentDescription = "Listo", tint = success, modifier = Modifier.size(20.dp))
        } else {
            OutlinedButton(
                onClick = { onAdjust(permission.action) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text("Ajustar", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
