package com.ronaldcolocho.taskly.ui.screen.profile

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.util.ProfileField
import com.ronaldcolocho.taskly.domain.util.ProfileFieldException
import com.ronaldcolocho.taskly.domain.util.normalizeUsername
import com.ronaldcolocho.taskly.domain.util.validateProfileName
import com.ronaldcolocho.taskly.domain.util.validateProfilePhone
import com.ronaldcolocho.taskly.domain.util.validateProfileUsername
import com.ronaldcolocho.taskly.ui.state.ProfileUiState

@Composable
fun EditProfileScreen(viewModel: ProfileViewModel, onBack: () -> Unit, onAdjustPhoto: (Uri) -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { onAdjustPhoto(it) }
    }

    BackHandler(enabled = isSaving) { }
    Column(Modifier.fillMaxSize().padding(horizontal = ProfilePagePadding).padding(top = 14.dp, bottom = 16.dp)) {
        ProfileHeader("Editar perfil", Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Volver", !isSaving, onBack)
        when (val state = uiState) {
            is ProfileUiState.Success -> EditProfileForm(
                user = state.user,
                isSaving = isSaving,
                onChangePhoto = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onSave = viewModel::saveDetails,
                onSaved = onBack
            )
            else -> ProfileStatus(state, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun EditProfileForm(
    user: UserProfile,
    isSaving: Boolean,
    onChangePhoto: () -> Unit,
    onSave: (String, String, String, (Result<Unit>) -> Unit) -> Unit,
    onSaved: () -> Unit
) {
    var name by rememberSaveable(user.uid) { mutableStateOf(user.displayName) }
    var username by rememberSaveable(user.uid) { mutableStateOf(user.username) }
    var phone by rememberSaveable(user.uid) { mutableStateOf(user.phone) }
    var field by rememberSaveable(user.uid) { mutableStateOf<ProfileField?>(null) }
    var error by rememberSaveable(user.uid) { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val colors = MaterialTheme.colorScheme
    fun clearError(changedField: ProfileField) {
        if (field == changedField || field == null) error = null
    }
    fun handleFailure(cause: Throwable) {
        val invalidField = cause as? ProfileFieldException
        field = invalidField?.field
        error = invalidField?.message ?: "No se pudieron guardar los cambios. Inténtalo de nuevo."
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(15.dp)
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                ProfileAvatar(user, Modifier.size(96.dp))
                Spacer(Modifier.height(6.dp))
                TextButton(enabled = !isSaving, onClick = onChangePhoto) {
                    Text("Cambiar foto", style = MaterialTheme.typography.bodyLarge)
                }
            }
            ProfileTextField("Nombre", name, "Tu nombre completo", !isSaving,
                if (field == ProfileField.NAME) error else null,
                KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                {
                    name = it
                    clearError(ProfileField.NAME)
                })
            ProfileTextField("Nombre de usuario", username, "Tu nombre de usuario", !isSaving,
                if (field == ProfileField.USERNAME) error else null,
                KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Next),
                {
                    username = it
                    clearError(ProfileField.USERNAME)
                })
            ProfileTextField("Teléfono", phone, "Tu número de teléfono", !isSaving,
                if (field == ProfileField.PHONE) error else null,
                KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Done),
                {
                    phone = it
                    clearError(ProfileField.PHONE)
                })
            ProfileTextField("Correo", user.email, "", enabled = true, error = null,
                keyboardOptions = KeyboardOptions.Default, onChange = {}, readOnly = true)
            Text("El correo no se puede cambiar.", Modifier.padding(start = 2.dp),
                color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        if (field == null) {
            error?.let { Text(it, Modifier.padding(bottom = 8.dp), color = colors.error) }
        }
        ProfileSaveButton("Guardar cambios", isSaving) {
            field = null
            error = null
            try {
                validateProfileName(name.trim())
                validateProfileUsername(normalizeUsername(username))
                if (phone != user.phone) validateProfilePhone(phone)
            } catch (invalid: ProfileFieldException) {
                handleFailure(invalid)
                return@ProfileSaveButton
            }
            focusManager.clearFocus()
            onSave(name, username, phone) { result -> result.onSuccess { onSaved() }.onFailure(::handleFailure) }
        }
    }
}

@Composable
private fun ProfileTextField(
    label: String,
    value: String,
    placeholder: String,
    enabled: Boolean,
    error: String?,
    keyboardOptions: KeyboardOptions,
    onChange: (String) -> Unit,
    readOnly: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, Modifier.padding(start = 2.dp),
            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            enabled = enabled,
            readOnly = readOnly,
            isError = error != null,
            singleLine = true,
            keyboardOptions = keyboardOptions,
            shape = ProfileControlShape,
            placeholder = { Text(placeholder, style = MaterialTheme.typography.bodyLarge) },
            trailingIcon = if (readOnly) { { Icon(Icons.Outlined.Lock, null) } } else null,
            supportingText = if (error != null) { { Text(error) } } else null,
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = if (readOnly) colors.background else colors.surface,
                focusedContainerColor = if (readOnly) colors.background else colors.surface,
                unfocusedBorderColor = colors.outlineVariant,
                unfocusedTextColor = if (readOnly) colors.onSurfaceVariant else colors.onSurface,
                unfocusedPlaceholderColor = colors.onSurfaceVariant
            )
        )
    }
}
