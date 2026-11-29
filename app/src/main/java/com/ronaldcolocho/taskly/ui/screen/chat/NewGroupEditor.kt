package com.ronaldcolocho.taskly.ui.screen.chat

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.util.GroupNamePolicy
import com.ronaldcolocho.taskly.ui.theme.*
import com.ronaldcolocho.taskly.ui.util.avatarColor
import com.ronaldcolocho.taskly.ui.util.initialsOf

@Composable
internal fun NewGroupEditor(
    state: NewChatState,
    onBack: () -> Unit,
    onName: (String) -> Unit,
    onPhoto: (Uri?) -> Unit,
    onRemove: (UserProfile) -> Unit,
    onAdd: () -> Unit,
    onCreate: () -> Unit
) {
    var photoMenu by remember { mutableStateOf(false) }
    var emojiMenu by remember { mutableStateOf(false) }
    var information by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { result ->
        if (result != null) onPhoto(result)
    }
    val pickPhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val canCreate = state.groupName.isNotBlank() && !state.saving
    val compact = LocalConfiguration.current.screenWidthDp < 360
    Column(Modifier.fillMaxSize().chatDirectoryBackground()) {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, enabled = !state.saving, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver", tint = ChatText)
            }
            Text("Nuevo grupo", color = ChatText, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        HorizontalDivider(color = ChatDivider.copy(alpha = 0.6f))
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(top = if (compact) 14.dp else 22.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 20.dp)
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally)) {
                Box(
                    Modifier.size(if (compact) 86.dp else 106.dp).clip(CircleShape).background(ChatSurfaceRaised)
                        .dashedCircle(ChatMuted.copy(alpha = 0.45f))
                        .clickable(enabled = !state.saving, role = Role.Button, onClickLabel = "Foto del grupo") {
                            if (state.groupPhoto == null) pickPhoto() else photoMenu = true
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (state.groupPhoto == null) Icon(Icons.Outlined.PhotoCamera, "Elegir foto del grupo", Modifier.size(30.dp), tint = ChatAccent)
                    else AsyncImage(state.groupPhoto, "Foto del grupo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Box(
                    Modifier.align(Alignment.BottomEnd).size(36.dp).clip(CircleShape)
                        .background(ChatActionGradient).border(3.dp, ChatBackground, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Icon(Icons.Default.Add, null, Modifier.size(20.dp), tint = ChatColorScheme.onPrimary) }
                DropdownMenu(photoMenu, onDismissRequest = { photoMenu = false }) {
                    DropdownMenuItem(text = { Text("Elegir otra foto") }, onClick = {
                        photoMenu = false
                        pickPhoto()
                    })
                    DropdownMenuItem(text = { Text("Quitar foto") }, onClick = {
                        photoMenu = false
                        onPhoto(null)
                    })
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                OutlinedTextField(
                    value = state.groupName, onValueChange = onName, singleLine = true, enabled = !state.saving,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                    placeholder = { Text("Nombre del grupo", color = ChatMuted) },
                    textStyle = MaterialTheme.typography.titleMedium,
                    trailingIcon = {
                        Box {
                            IconButton(onClick = { emojiMenu = true }, enabled = !state.saving) {
                                Icon(Icons.Outlined.EmojiEmotions, "Agregar emoji al nombre", tint = ChatMuted)
                            }
                            DropdownMenu(emojiMenu, onDismissRequest = { emojiMenu = false }) {
                                listOf("🙂", "❤️", "⭐", "🎉", "💬", "👥").chunked(3).forEach { emojis ->
                                    Row {
                                        emojis.forEach { emoji ->
                                            TextButton(onClick = {
                                                onName(state.groupName + emoji)
                                                emojiMenu = false
                                            }, modifier = Modifier.width(48.dp)) { Text(emoji, fontSize = 18.sp) }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = ChatSurface, unfocusedContainerColor = ChatSurface,
                        focusedBorderColor = ChatAccent, unfocusedBorderColor = ChatDivider
                    )
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 5.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Todos los miembros verán este nombre", Modifier.weight(1f),
                        color = ChatMuted, style = MaterialTheme.typography.bodySmall)
                    Text("${GroupNamePolicy.length(state.groupName)}/${GroupNamePolicy.MAX_LENGTH}",
                        color = ChatMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
            val optionShape = RoundedCornerShape(22.dp)
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(optionShape)
                .background(ChatSurface).border(1.dp, ChatDivider, optionShape)) {
                GroupOption(Icons.Outlined.Timer, "Mensajes temporales", "Desactivados", !state.saving, compact) {
                    information = "Mensajes temporales"
                }
                HorizontalDivider(Modifier.padding(start = 68.dp), color = ChatDivider)
                GroupOption(Icons.Outlined.AdminPanelSettings, "Permisos del grupo", "Predeterminados", !state.saving, compact) {
                    information = "Permisos del grupo"
                }
            }
            Column {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("MIEMBROS", color = ChatMuted, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text(state.selected.size.toString(), color = ChatAccent, fontWeight = FontWeight.Bold,
                        modifier = Modifier.background(ChatAccentContainer, CircleShape).padding(horizontal = 8.dp, vertical = 2.dp))
                }
                LazyRow(
                    Modifier.fillMaxWidth().padding(top = 9.dp), contentPadding = PaddingValues(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(state.selected, key = UserProfile::uid) { profile ->
                        GroupMemberChip(profile, !state.saving) { onRemove(profile) }
                    }
                    item("add") {
                        Column(Modifier.width(62.dp).clickable(enabled = !state.saving, role = Role.Button, onClick = onAdd),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(60.dp).clip(CircleShape).background(ChatAccentContainer.copy(alpha = 0.45f))
                                .dashedCircle(ChatAccent), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.PersonAddAlt, null, Modifier.size(26.dp), tint = ChatAccent)
                            }
                            Text("Añadir", color = ChatAccent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            state.actionError?.let {
                Text(it, Modifier.padding(horizontal = 20.dp), color = ChatError, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Button(
            onClick = onCreate, enabled = canCreate, shape = CircleShape,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp).heightIn(min = 54.dp)
                .clip(CircleShape).then(if (canCreate) Modifier.background(ChatActionGradient) else Modifier),
            colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = ChatColorScheme.onPrimary,
                disabledContainerColor = ChatSurfaceRaised, disabledContentColor = ChatMuted)
        ) {
            if (state.saving) CircularProgressIndicator(Modifier.size(18.dp), color = ChatMuted, strokeWidth = 2.dp)
            else Icon(Icons.Default.Check, null, Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Text(if (state.saving) "Creando grupo…" else "Crear grupo", fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleMedium)
        }
    }
    information?.let { title ->
        AlertDialog(
            onDismissRequest = { information = null },
            title = { Text(title) },
            text = {
                Text(if (title == "Mensajes temporales") "Los mensajes del grupo se conservan hasta que se eliminen."
                    else "Los miembros del grupo pueden enviar mensajes y añadir participantes.")
            },
            confirmButton = { TextButton(onClick = { information = null }) { Text("Cerrar") } }
        )
    }
}

private fun Modifier.dashedCircle(color: Color): Modifier = drawBehind {
    val width = 1.dp.toPx()
    drawCircle(color, radius = size.minDimension / 2 - width / 2,
        style = Stroke(width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
}

@Composable
private fun GroupOption(icon: ImageVector, title: String, detail: String, enabled: Boolean, compact: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp)) {
        Box(Modifier.size(if (compact) 38.dp else 42.dp).clip(RoundedCornerShape(14.dp)).background(ChatAccentContainer),
            contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = ChatAccent)
        }
        Column(Modifier.weight(1f)) {
            Text(title, color = ChatText, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(detail, color = ChatMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = ChatMuted)
    }
}

@Composable
private fun GroupMemberChip(profile: UserProfile, enabled: Boolean, onRemove: () -> Unit) {
    Column(Modifier.width(62.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(62.dp)) {
            Box(Modifier.align(Alignment.Center).size(60.dp).clip(CircleShape).background(avatarColor(profile.uid)),
                contentAlignment = Alignment.Center) {
                Text(initialsOf(profile.contactName), color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (profile.photoURL.isNotBlank()) AsyncImage(profile.photoURL, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            IconButton(onClick = onRemove, enabled = enabled, modifier = Modifier.align(Alignment.TopEnd).size(23.dp)
                .background(ChatSurfaceRaised, CircleShape).border(2.dp, ChatBackground, CircleShape)) {
                Icon(Icons.Outlined.Close, "Quitar a ${profile.contactName}", Modifier.size(13.dp), tint = ChatText)
            }
        }
        Text(profile.contactName, color = ChatMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.labelLarge)
    }
}
