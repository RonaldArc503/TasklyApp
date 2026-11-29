package com.ronaldcolocho.taskly.ui.screen.profile

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ronaldcolocho.taskly.domain.usecase.profile.GetCurrentUserIdUseCase
import com.ronaldcolocho.taskly.domain.usecase.profile.GetProfileUseCase
import com.ronaldcolocho.taskly.domain.usecase.profile.GetProfileUsernameUseCase
import com.ronaldcolocho.taskly.domain.usecase.profile.LogoutUseCase
import com.ronaldcolocho.taskly.domain.usecase.profile.UpdateProfilePhotoUseCase
import com.ronaldcolocho.taskly.domain.usecase.profile.UpdateProfileUseCase
import com.ronaldcolocho.taskly.ui.state.ProfileUiState
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    getCurrentUserId: GetCurrentUserIdUseCase,
    getProfile: GetProfileUseCase,
    getUsername: GetProfileUsernameUseCase,
    private val logoutUseCase: LogoutUseCase,
    private val updateProfile: UpdateProfileUseCase,
    private val updatePhoto: UpdateProfilePhotoUseCase,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val uid = getCurrentUserId()

    val uiState = if (uid == null) {
        flowOf<ProfileUiState>(ProfileUiState.Error("No hay sesión activa."))
    } else {
        combine(getProfile(uid), getUsername(uid)) { profile, username ->
            if (profile == null) ProfileUiState.Error("Perfil no encontrado.")
            else ProfileUiState.Success(profile.copy(username = username))
        }.catch { emit(ProfileUiState.Error("No se pudo cargar el perfil.")) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileUiState.Loading)

    private val _isSaving = MutableStateFlow(false)
    val isSaving = _isSaving.asStateFlow()

    fun saveDetails(name: String, username: String, phone: String, onResult: (Result<Unit>) -> Unit) {
        save(onResult) { uid -> updateProfile(uid, name, username, phone).getOrThrow() }
    }

    fun savePhoto(
        image: Bitmap,
        zoom: Float,
        offsetX: Float,
        offsetY: Float,
        onResult: (Result<Unit>) -> Unit
    ) {
        save(onResult) { uid ->
            var file: File? = null
            try {
                val cropped = withContext(Dispatchers.IO) {
                    File.createTempFile("profile-crop-", ".jpg", context.cacheDir).also {
                        file = it
                        writeProfileCrop(image, zoom, offsetX, offsetY, it)
                    }
                }
                updatePhoto(uid, cropped, "image/jpeg").getOrThrow()
            } finally {
                file?.delete()
            }
        }
    }

    fun logout(onSuccess: () -> Unit) {
        viewModelScope.launch { logoutUseCase().onSuccess { onSuccess() } }
    }

    private fun save(onResult: (Result<Unit>) -> Unit, operation: suspend (String) -> Unit) {
        val currentUid = uid ?: return
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            val result = try {
                operation(currentUid)
                Result.success(Unit)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Result.failure(error)
            } finally {
                _isSaving.value = false
            }
            onResult(result)
        }
    }
}
