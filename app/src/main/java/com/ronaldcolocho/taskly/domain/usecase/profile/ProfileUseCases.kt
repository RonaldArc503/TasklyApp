package com.ronaldcolocho.taskly.domain.usecase.profile

import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.repository.ICloudinaryRepository
import com.ronaldcolocho.taskly.domain.repository.IProfileRepository
import kotlinx.coroutines.flow.Flow
import java.io.File
import javax.inject.Inject

class GetCurrentUserIdUseCase @Inject constructor(
    private val repository: IProfileRepository
) {
    operator fun invoke(): String? = repository.getCurrentUserId()
}

class GetProfileUseCase @Inject constructor(
    private val repository: IProfileRepository
) {
    operator fun invoke(uid: String): Flow<UserProfile?> = repository.getProfile(uid)
}

class GetProfileUsernameUseCase @Inject constructor(private val repository: IProfileRepository) {
    operator fun invoke(uid: String): Flow<String> = repository.getUsername(uid)
}

class UpdateProfileUseCase @Inject constructor(private val repository: IProfileRepository) {
    suspend operator fun invoke(uid: String, name: String, username: String, phone: String) =
        repository.updateProfile(uid, name, username, phone)
}

class LogoutUseCase @Inject constructor(
    private val repository: IProfileRepository
) {
    suspend operator fun invoke(): Result<Unit> = repository.logout()
}

class UpdateProfilePhotoUseCase @Inject constructor(
    private val profileRepository: IProfileRepository,
    private val cloudinaryRepository: ICloudinaryRepository
) {
    suspend operator fun invoke(
        uid: String,
        file: File,
        mimeType: String
    ): Result<String> = runCatching {
        val attachment = cloudinaryRepository.uploadFile(file, mimeType, uid).getOrThrow()
        profileRepository.updateProfilePhoto(uid, attachment.url).getOrThrow()
        attachment.url
    }
}
