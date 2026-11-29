package com.ronaldcolocho.taskly.ui.screen.chatinfo

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.domain.model.ChatConversation
import com.ronaldcolocho.taskly.domain.util.GroupNamePolicy
import com.ronaldcolocho.taskly.ui.screen.profile.AdjustPhotoScreen
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileControlShape
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileHeader
import com.ronaldcolocho.taskly.ui.screen.profile.ProfilePagePadding
import com.ronaldcolocho.taskly.ui.screen.profile.ProfileSaveButton
import com.ronaldcolocho.taskly.ui.screen.profile.writeProfileCrop
import com.ronaldcolocho.taskly.ui.theme.*
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val GroupEditorBackground = Color(0xFF0F1219)
private val GroupEditorColors = ChatColorScheme.copy(
    primary = Color(0xFF34CFE8),
    background = GroupEditorBackground,
    surface = Color(0xFF151A24),
    outline = Color(0xFF2D3440),
    onSurfaceVariant = Color(0xFF96A4B8)
)

@Composable
internal fun EditGroupScreen(
    group: ChatConversation,
    startWithPhotoPicker: Boolean,
    viewModel: ChatInfoViewModel,
    onBack: () -> Unit
) {
    val saving by viewModel.savingGroup.collectAsStateWithLifecycle()
    val saved by viewModel.groupEditSaved.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(group.name.orEmpty()) }
    var autoPick by rememberSaveable { mutableStateOf(startWithPhotoPicker) }
    var sourcePhoto by rememberSaveable { mutableStateOf<String?>(null) }
    var croppedPath by rememberSaveable { mutableStateOf<String?>(null) }
    var preparingPhoto by remember { mutableStateOf(false) }
    val cropped = croppedPath?.let(::File)?.takeIf(File::isFile)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { sourcePhoto = it.toString() }
    }
    fun pickPhoto() {
        focus.clearFocus()
        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    fun close() {
        if (saving) return
        cropped?.delete()
        onBack()
    }
    LaunchedEffect(autoPick) {
        if (autoPick) {
            autoPick = false
            pickPhoto()
        }
    }
    LaunchedEffect(saved) {
        if (saved) {
            viewModel.consumeGroupEditSaved()
            onBack()
        }
    }
    BackHandler(enabled = sourcePhoto == null) { close() }

    MaterialTheme(colorScheme = GroupEditorColors, typography = ChatTypography) {
        Box(Modifier.fillMaxSize().background(GroupEditorBackground).imePadding(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 520.dp).fillMaxSize()) {
                val source = sourcePhoto
                if (source != null) {
                    AdjustPhotoScreen(
                        initialPhoto = Uri.parse(source), title = "Foto del grupo",
                        isSaving = preparingPhoto, bottomPadding = 28.dp, topPadding = 24.dp, previewTopPadding = 20.dp,
                        onSave = { bitmap, zoom, x, y, done ->
                            preparingPhoto = true
                            scope.launch {
                                try {
                                    val file = withContext(Dispatchers.IO) {
                                        val draft = File.createTempFile("group-avatar-", ".jpg", context.cacheDir)
                                        try {
                                            writeProfileCrop(bitmap, zoom, x, y, draft)
                                            draft
                                        } catch (error: Exception) {
                                            draft.delete()
                                            throw error
                                        }
                                    }
                                    cropped?.delete()
                                    croppedPath = file.absolutePath
                                    done(Result.success(Unit))
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (error: Exception) {
                                    done(Result.failure(error))
                                } finally {
                                    preparingPhoto = false
                                }
                            }
                        },
                        onBack = { sourcePhoto = null }
                    )
                } else {
                    Column(Modifier.fillMaxSize().padding(horizontal = ProfilePagePadding).padding(top = 24.dp, bottom = 28.dp)) {
                        ProfileHeader("Editar grupo", Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver al perfil del grupo", !saving, ::close)
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            GroupProfileAvatar(
                                name.ifBlank { group.name.orEmpty() },
                                cropped?.let { Uri.fromFile(it).toString() } ?: group.photoURL,
                                Modifier, size = 116, onChangePhoto = ::pickPhoto, enabled = !saving, editor = true
                            )
                            Row(
                                Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, top = 32.dp, bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Nombre del grupo", color = GroupEditorColors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                                Text("${GroupNamePolicy.length(name)}/${GroupNamePolicy.MAX_LENGTH}",
                                    color = GroupEditorColors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                            }
                            OutlinedTextField(
                                value = name, onValueChange = { name = GroupNamePolicy.limit(it) }, enabled = !saving,
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Nombre del grupo" },
                                singleLine = true, shape = ProfileControlShape,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = GroupEditorColors.surface,
                                    unfocusedContainerColor = GroupEditorColors.surface
                                )
                            )
                            Text("Es lo que verán todos los miembros.", Modifier.fillMaxWidth().padding(start = 2.dp, top = 8.dp),
                                color = GroupEditorColors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        }
                        ProfileSaveButton(
                            "Guardar cambios", saving,
                            enabled = name.isNotBlank() && (name.trim() != group.name.orEmpty() || cropped != null)
                        ) { viewModel.saveGroupDetails(name.trim(), cropped) }
                    }
                }
            }
        }
    }
}
