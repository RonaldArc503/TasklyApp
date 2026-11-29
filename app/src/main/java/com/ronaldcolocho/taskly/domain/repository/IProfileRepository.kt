package com.ronaldcolocho.taskly.domain.repository

import com.ronaldcolocho.taskly.domain.model.UserProfile

import kotlinx.coroutines.flow.Flow

interface IProfileRepository {
    fun getCurrentUserId(): String?
    fun getProfile(uid: String): Flow<UserProfile?>
    fun getUsername(uid: String): Flow<String>

    /**
     * Crea el perfil si no existe o completa campos faltantes (paridad con ensureProfile de la web).
     */
    suspend fun ensureProfile(
        uid: String,
        email: String,
        displayName: String?,
        phone: String?,
        photoURL: String
    ): Result<UserProfile>

    suspend fun updateProfile(uid: String, name: String, username: String, phone: String): Result<Unit>
    suspend fun updateProfilePhoto(uid: String, photoUrl: String): Result<Unit>
    suspend fun getDirectoryPage(after: UserProfile?, limit: Long): List<UserProfile>
    suspend fun searchProfiles(term: String): Result<List<UserProfile>>
    suspend fun logout(): Result<Unit>
}
