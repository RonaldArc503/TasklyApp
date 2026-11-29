package com.ronaldcolocho.taskly.ui.screen.chatinfo

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.util.formatLastSeen
import com.ronaldcolocho.taskly.ui.theme.*
import com.ronaldcolocho.taskly.ui.util.avatarColor
import com.ronaldcolocho.taskly.ui.util.initialsOf

@Composable
internal fun GroupInfoContent(
    state: ChatInfoUiState.Success,
    viewModel: ChatInfoViewModel,
    onMessage: () -> Unit,
    onSearch: () -> Unit,
    onAddMembers: () -> Unit,
    onOpenFiles: () -> Unit,
    onEditGroup: (Boolean) -> Unit
) {
    val group = state.conversation
    val adminId = group.participantIds.firstOrNull()
    val admin = adminId == state.currentUserId
    val presence by viewModel.groupPresence.collectAsStateWithLifecycle()
    val saving by viewModel.savingGroup.collectAsStateWithLifecycle()
    val savingFavorite by viewModel.savingFavorite.collectAsStateWithLifecycle()
    val name = group.name.orEmpty().ifBlank { "Grupo" }
    var memberToRemove by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmLeave by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            GroupProfileAvatar(name, group.photoURL, Modifier.padding(top = 6.dp), size = 96,
                onChangePhoto = if (admin) ({ onEditGroup(true) }) else null, enabled = !saving)
            Row(
                Modifier.padding(top = 13.dp)
                    .then(if (admin) Modifier.padding(end = 44.dp).offset(x = 22.dp) else Modifier),
                verticalAlignment = Alignment.CenterVertically
            ) {
                GroupLabel(name, 28, Modifier.weight(1f, fill = false), weight = FontWeight.Bold)
                if (admin) IconButton(onClick = { onEditGroup(false) }, enabled = !saving, modifier = Modifier.size(44.dp)) {
                    Box(Modifier.size(38.dp).background(Color(0xFF1F2733), CircleShape), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.Edit, "Editar nombre del grupo", tint = ChatAccent, modifier = Modifier.size(18.dp))
                    }
                }
            }
            GroupLabel("Grupo · ${groupMemberCount(group.participantIds.size)}", 14, color = ChatMuted)
            if (saving) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp), color = ChatAccent)
            Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GroupQuickAction("Mensaje", Icons.Outlined.ChatBubbleOutline, Modifier.weight(1f), true, onMessage)
                GroupQuickAction("Buscar", Icons.Outlined.Search, Modifier.weight(1f), true, onSearch)
                GroupQuickAction("Favorito", if (group.isPinned) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    Modifier.weight(1f), !savingFavorite, viewModel::toggleFavorite)
            }
            Surface(onClick = onOpenFiles, shape = GroupCardShape, color = GroupPanel, border = GroupCardBorder) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    GroupActionIcon(Icons.Outlined.Photo, ChatAccent)
                    BoxWithConstraints(Modifier.weight(1f).padding(start = 14.dp, end = 6.dp)) {
                        val measurer = rememberTextMeasurer()
                        val width = with(LocalDensity.current) { maxWidth.roundToPx() }
                        val title = "Multimedia, archivos y enlaces"
                        val subtitle = "Fotos, documentos, enlaces y audios"
                        fun fit(text: String, maximum: Int, minimum: Int, weight: FontWeight): Int {
                            return (maximum downTo minimum).firstOrNull { size ->
                                measurer.measure(text, style = groupLabelStyle(size, weight), softWrap = false, maxLines = 1)
                                    .size.width <= width
                            } ?: minimum
                        }
                        val titleSize = fit(title, 15, 12, FontWeight.Bold)
                        val subtitleSize = fit(subtitle, 13, 11, FontWeight.Normal)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            GroupLabel(title, titleSize, weight = FontWeight.Bold)
                            GroupLabel(subtitle, subtitleSize, color = ChatMuted)
                        }
                    }
                    Icon(Icons.Outlined.ChevronRight, null, tint = ChatMuted, modifier = Modifier.size(18.dp))
                }
            }
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 17.dp, bottom = 6.dp).heightIn(min = 44.dp),
                verticalAlignment = Alignment.CenterVertically) {
                GroupLabel("MIEMBROS", 12, color = ChatMuted, weight = FontWeight.Bold)
                GroupBadge(group.participantIds.size.toString(), Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                if (admin) TextButton(onClick = onAddMembers, enabled = !saving, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(Icons.Outlined.PersonAdd, null, tint = ChatAccent, modifier = Modifier.size(18.dp))
                    GroupLabel("Añadir", 14, Modifier.padding(start = 6.dp), color = ChatAccent, weight = FontWeight.Bold)
                }
            }
            Surface(shape = GroupCardShape, color = GroupPanel, border = GroupCardBorder) {
                Column(Modifier.fillMaxWidth()) {
                    group.participantIds.forEachIndexed { index, uid ->
                        val member = group.members[uid]
                        val mine = uid == state.currentUserId
                        val title = if (mine) "Tú" else member?.displayName?.ifBlank { "Usuario" } ?: "Usuario"
                        val status = presence[uid]
                        if (index > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = ChatDivider)
                        Row(Modifier.fillMaxWidth().heightIn(min = 67.dp).padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            GroupAvatar(if (mine) "TÚ" else initialsOf(title), member?.photoURL.orEmpty(),
                                if (mine) Color(0xFF218CE5) else avatarColor(uid), Modifier.size(44.dp), 17)
                            Column(Modifier.weight(1f).padding(start = 12.dp, end = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                GroupLabel(title, 16, weight = FontWeight.Bold)
                                val subtitle = when {
                                    uid == adminId -> "Admin. del grupo"
                                    status?.isOnlineNow() == true -> "En línea"
                                    status != null -> formatLastSeen(status.lastSeen)
                                        .replaceFirst("última vez", "Últ. vez").replace(" a las ", " ")
                                    else -> "Miembro"
                                }
                                GroupLabel(subtitle, 13, color = ChatMuted)
                            }
                            if (uid == adminId) GroupBadge("Admin")
                            else if (admin) IconButton(onClick = { memberToRemove = uid }, enabled = !saving,
                                modifier = Modifier.size(44.dp)) {
                                Box(Modifier.size(40.dp).background(ChatError.copy(alpha = .12f), CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    Icon(Icons.Outlined.PersonRemove, "Quitar a $title", tint = ChatError, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
            Surface(Modifier.padding(top = 16.dp), shape = GroupCardShape, color = GroupPanel,
                border = androidx.compose.foundation.BorderStroke(1.dp, ChatError.copy(alpha = .35f))) {
                Column {
                    GroupDangerRow("Salir del grupo", Icons.AutoMirrored.Filled.ExitToApp, enabled = !saving) { confirmLeave = true }
                    if (admin) {
                        HorizontalDivider(Modifier.padding(start = 67.dp), color = ChatError.copy(alpha = .2f))
                        GroupDangerRow("Eliminar grupo", Icons.Default.Delete, "Se elimina del chat de todos", !saving) {
                            confirmDelete = true
                        }
                    }
                }
            }
        }
    }

    memberToRemove?.let { uid ->
        GroupConfirmation("¿Quitar integrante?", "Esta persona perderá acceso al grupo.",
            "Quitar", { memberToRemove = null }) { viewModel.removeGroupMember(uid) }
    }
    if (confirmLeave) GroupConfirmation(
        "¿Salir del grupo?",
        if (admin && group.participantIds.size > 1) "El siguiente integrante quedará como administrador."
        else "Perderás el acceso a la conversación y sus archivos.",
        "Salir", { confirmLeave = false }, viewModel::leaveGroup
    )
    if (confirmDelete) GroupConfirmation(
        "¿Eliminar el grupo?", "Todos los integrantes perderán acceso al grupo y a sus archivos.",
        "Eliminar", { confirmDelete = false }, viewModel::deleteGroup
    )
}

internal fun groupMemberCount(count: Int) = if (count == 1) "1 miembro" else "$count miembros"

private val GroupCardShape = RoundedCornerShape(20.dp)
private val GroupPanel = Color(0xFF171D28)
private val GroupCardBorder = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF2B3342))

@Composable
private fun GroupLabel(
    text: String, size: Int, modifier: Modifier = Modifier, color: Color = ChatText,
    weight: FontWeight = FontWeight.Normal
) {
    Text(text, modifier, color = color, style = groupLabelStyle(size, weight),
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

private fun groupLabelStyle(size: Int, weight: FontWeight) = TextStyle(
    fontFamily = ChatFont, fontWeight = weight, fontSize = size.sp, lineHeight = (size + 3).sp, letterSpacing = 0.sp
)

@Composable
internal fun GroupProfileAvatar(
    name: String, photo: String, modifier: Modifier, size: Int, onChangePhoto: (() -> Unit)?,
    enabled: Boolean, editor: Boolean = false
) {
    val ring = Brush.linearGradient(if (editor) listOf(ChatAccent, ChatAccent) else listOf(ChatAccent, Color(0xFF7964FF)))
    Box(modifier) {
        Box(Modifier.size(size.dp).border(3.dp, ring, CircleShape).padding(5.dp)) {
            GroupAvatar(name.take(1).uppercase(), photo, Color(0xFF754C30), Modifier.fillMaxSize(),
                if (editor) 44 else 34)
        }
        if (onChangePhoto != null) IconButton(
            enabled = enabled, onClick = onChangePhoto,
            modifier = Modifier.align(Alignment.BottomEnd).offset(x = 5.dp, y = 5.dp).size(44.dp)
        ) {
            Box(Modifier.size(if (editor) 44.dp else 38.dp).background(ChatBackground, CircleShape).padding(2.5.dp)
                .clip(CircleShape).background(if (editor) ring else ChatActionGradient), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.PhotoCamera, "Cambiar foto del grupo", tint = ChatColorScheme.onPrimary, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun GroupAvatar(initials: String, photo: String, color: Color, modifier: Modifier, textSize: Int) {
    Box(modifier.clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        GroupLabel(initials, textSize, color = Color.White, weight = FontWeight.Bold)
        if (photo.isNotBlank()) AsyncImage(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun GroupQuickAction(label: String, icon: ImageVector, modifier: Modifier, enabled: Boolean, onClick: () -> Unit) {
    Surface(onClick, modifier, enabled, shape = RoundedCornerShape(18.dp), color = GroupPanel, border = GroupCardBorder) {
        Column(Modifier.heightIn(min = 68.dp).padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
            Icon(icon, null, tint = ChatAccent, modifier = Modifier.size(20.dp))
            GroupLabel(label, 12, color = Color(0xFFD1D8E5), weight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun GroupBadge(label: String, modifier: Modifier = Modifier) {
    GroupLabel(label, 12, modifier.background(Color(0xFF1C3540), CircleShape).padding(horizontal = 9.dp, vertical = 3.dp),
        color = ChatAccent, weight = FontWeight.Bold)
}

@Composable
private fun GroupActionIcon(icon: ImageVector, tint: Color) {
    Box(Modifier.size(40.dp).background(tint.copy(alpha = .12f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(21.dp))
    }
}

@Composable
private fun GroupDangerRow(label: String, icon: ImageVector, subtitle: String? = null, enabled: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = if (subtitle == null) 58.dp else 67.dp)
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        GroupActionIcon(icon, ChatError)
        Column(Modifier.padding(start = 14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            GroupLabel(label, 15, color = ChatError, weight = FontWeight.Bold)
            subtitle?.let { GroupLabel(it, 12, color = ChatMuted) }
        }
    }
}

@Composable
private fun GroupConfirmation(title: String, detail: String, action: String, close: () -> Unit, confirm: () -> Unit) {
    AlertDialog(onDismissRequest = close, title = { Text(title) }, text = { Text(detail) },
        confirmButton = { TextButton(onClick = { close(); confirm() }) { Text(action, color = ChatError) } },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } })
}
