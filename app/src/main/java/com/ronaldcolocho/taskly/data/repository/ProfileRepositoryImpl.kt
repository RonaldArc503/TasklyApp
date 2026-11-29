package com.ronaldcolocho.taskly.data.repository

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.ronaldcolocho.taskly.data.mapper.toDomain
import com.ronaldcolocho.taskly.data.mapper.toDto
import com.ronaldcolocho.taskly.data.model.MemberSnapshotDto
import com.ronaldcolocho.taskly.data.model.UserProfileDto
import com.ronaldcolocho.taskly.domain.model.UserProfile
import com.ronaldcolocho.taskly.domain.repository.IProfileRepository
import com.ronaldcolocho.taskly.domain.util.ProfileField
import com.ronaldcolocho.taskly.domain.util.ProfileFieldException
import com.ronaldcolocho.taskly.domain.util.isValidUsername
import com.ronaldcolocho.taskly.domain.util.normalizePhone
import com.ronaldcolocho.taskly.domain.util.normalizeUsername
import com.ronaldcolocho.taskly.domain.util.phoneTakenError
import com.ronaldcolocho.taskly.domain.util.validateProfileName
import com.ronaldcolocho.taskly.domain.util.validateProfilePhone
import com.ronaldcolocho.taskly.domain.util.validateProfileUsername
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

class ProfileRepositoryImpl @Inject constructor(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore
) : IProfileRepository {

    override fun getCurrentUserId(): String? = auth.currentUser?.uid

    override fun getProfile(uid: String): Flow<UserProfile?> = callbackFlow {
        val listener = firestore.collection("profiles").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null && snapshot.exists()) {
                    val profile = snapshot.toObject(UserProfileDto::class.java)?.copy(uid = snapshot.id)?.toDomain()
                    trySend(profile)
                } else {
                    trySend(null)
                }
            }
        awaitClose { listener.remove() }
    }

    override fun getUsername(uid: String): Flow<String> = callbackFlow {
        val listener = firestore.collection("profileUsernames").document(uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) close(error)
                else trySend(snapshot?.getString("username").orEmpty())
            }
        awaitClose { listener.remove() }
    }

    override suspend fun ensureProfile(
        uid: String,
        email: String,
        displayName: String?,
        phone: String?,
        photoURL: String
    ): Result<UserProfile> = runCatching {
        val ref = firestore.collection("profiles").document(uid)
        val snap = ref.get().await()
        val normalized = normalizePhone(phone.orEmpty())

        if (snap.exists()) {
            val data = snap.toObject(UserProfileDto::class.java) ?: UserProfileDto(uid = uid)
            val patch = mutableMapOf<String, Any>()

            if (normalized.isNotEmpty() && data.phone.isEmpty()) {
                claimPhone(normalized, uid)
                patch["phone"] = normalized
            }
            val cleanName = displayName?.trim()
            if (!cleanName.isNullOrEmpty() && data.displayName.isEmpty()) {
                patch["displayName"] = cleanName
            }

            if (patch.isNotEmpty()) ref.set(patch, com.google.firebase.firestore.SetOptions.merge()).await()

            (data.copy(
                uid = uid,
                displayName = patch["displayName"] as? String ?: data.displayName,
                phone = patch["phone"] as? String ?: data.phone
            )).toDomain()
        } else {
            val fallbackName = displayName?.trim()
                ?: email.substringBefore("@").ifEmpty { "Usuario" }
            val profile = UserProfile(
                uid = uid,
                displayName = fallbackName,
                email = email,
                emailLower = email.lowercase(),
                phone = normalized,
                photoURL = photoURL,
                createdAt = System.currentTimeMillis()
            )
            if (profile.phone.isNotEmpty()) claimPhone(profile.phone, uid)
            ref.set(profile.toDto()).await()
            profile
        }
    }

    override suspend fun updateProfile(
        uid: String,
        name: String,
        username: String,
        phone: String
    ): Result<Unit> = runCatching {
        val cleanName = name.trim()
        val cleanUsername = normalizeUsername(username)
        validateProfileName(cleanName)
        validateProfileUsername(cleanUsername)

        val profile = firestore.collection("profiles").document(uid)
        val identity = firestore.collection("profileUsernames").document(uid)
        val usernames = firestore.collection("usernameIndex")
        val phones = firestore.collection("phoneIndex")
        firestore.runTransaction { tx ->
            val current = tx.get(profile)
            check(current.exists()) { "Perfil no encontrado." }
            val oldUsername = tx.get(identity).getString("username").orEmpty()
            val oldPhone = current.getString("phone").orEmpty()
            val newPhone = if (phone == oldPhone) oldPhone else validateProfilePhone(phone)
            val usernameChanged = cleanUsername != oldUsername
            val phoneChanged = newPhone != oldPhone

            val usernameRef = usernames.document(cleanUsername)
            if (usernameChanged && tx.get(usernameRef).exists()) {
                throw ProfileFieldException(ProfileField.USERNAME, "Ese nombre de usuario ya está en uso.")
            }
            val newPhoneRef = newPhone.takeIf { phoneChanged && it.isNotEmpty() }?.let(phones::document)
            val oldPhoneRef = oldPhone.takeIf { phoneChanged && it.isNotEmpty() }?.let(phones::document)
            val newPhoneOwner = newPhoneRef?.let { tx.get(it).getString("uid") }
            if (newPhoneOwner != null && newPhoneOwner != uid) {
                throw ProfileFieldException(ProfileField.PHONE, "El teléfono ya está registrado por otro usuario.")
            }
            val oldPhoneOwner = oldPhoneRef?.let { tx.get(it).getString("uid") }
            if (newPhoneRef != null) tx.set(newPhoneRef, mapOf("uid" to uid))
            if (oldPhoneRef != null && oldPhoneOwner == uid) tx.delete(oldPhoneRef)

            if (usernameChanged) {
                tx.set(usernameRef, mapOf("uid" to uid))
                tx.set(identity, mapOf("username" to cleanUsername))
                if (oldUsername.isNotEmpty()) tx.delete(usernames.document(oldUsername))
            }
            val contactChanged = cleanName != current.getString("displayName") || phoneChanged
            if (contactChanged) {
                tx.update(profile, mapOf("displayName" to cleanName, "phone" to newPhone))
            }
            contactChanged
        }.await().let { contactChanged ->
            if (contactChanged) syncProfileInConversations(uid)
        }
    }

    override suspend fun updateProfilePhoto(uid: String, photoUrl: String): Result<Unit> = runCatching {
        firestore.collection("profiles").document(uid).update("photoURL", photoUrl).await()
        syncProfileInConversations(uid)
    }

    override suspend fun getDirectoryPage(after: UserProfile?, limit: Long): List<UserProfile> {
        val ordered = firestore.collection("profiles").orderBy("displayName").orderBy(FieldPath.documentId())
        val page = if (after == null) ordered else ordered.startAfter(after.displayName, after.uid)
        return page.limit(limit).get().await().documents.mapNotNull { doc ->
            doc.toObject(UserProfileDto::class.java)?.copy(uid = doc.id)?.toDomain()
        }
    }

    override suspend fun searchProfiles(term: String): Result<List<UserProfile>> = runCatching {
        val t = term.trim()
        if (t.length < 2) return@runCatching emptyList()

        val results = mutableMapOf<String, UserProfile>()
        val col = firestore.collection("profiles")
        val typed = normalizePhone(t)

        if (typed.length >= 4 && phoneSearchPattern.matches(t)) {
            val query = if (typed.length >= 8) {
                col.whereEqualTo("phone", typed)
            } else {
                col.whereGreaterThanOrEqualTo("phone", typed)
                    .whereLessThanOrEqualTo("phone", typed + "\uf8ff")
            }
            query.get().await().documents.forEach { d ->
                d.toObject(UserProfileDto::class.java)?.copy(uid = d.id)?.toDomain()?.let { results[it.uid] = it }
            }
        }

        if ('@' in t && !t.startsWith("@")) {
            col.whereEqualTo("emailLower", t.lowercase()).get().await().documents.forEach { d ->
                d.toObject(UserProfileDto::class.java)?.copy(uid = d.id)?.toDomain()?.let { results[it.uid] = it }
            }
        }

        val username = normalizeUsername(t)
        if (isValidUsername(username)) {
            val uid = firestore.collection("usernameIndex").document(username)
                .get(Source.SERVER).await().getString("uid")
            if (uid != null) {
                val profile = col.document(uid).get().await().toObject(UserProfileDto::class.java)
                if (profile != null) results[uid] = profile.copy(uid = uid).toDomain().copy(username = username)
            }
        }

        results.values.toList()
    }

    override suspend fun logout(): Result<Unit> = runCatching {
        auth.signOut()
    }

    private suspend fun claimPhone(phone: String, uid: String) {
        if (phone.isEmpty()) return
        val ref = firestore.collection("phoneIndex").document(phone)
        firestore.runTransaction { tx ->
            val snap = tx.get(ref)
            if (snap.exists()) {
                val existingUid = snap.get("uid") as? String
                if (existingUid != uid) throw phoneTakenError()
            }
            tx.set(ref, mapOf("uid" to uid))
        }.await()
    }

    private suspend fun syncProfileInConversations(uid: String) {
        try {
            val profile = firestore.collection("profiles").document(uid)
            val conversations = firestore.collection("conversations")
                .whereArrayContains("participantIds", uid).get().await()
            for (chunk in conversations.documents.chunked(15)) {
                firestore.runTransaction { tx ->
                    val data = tx.get(profile).toObject(UserProfileDto::class.java)
                        ?: return@runTransaction
                    val member = MemberSnapshotDto(displayName = data.displayName, photoURL = data.photoURL, phone = data.phone)
                    chunk.forEach { tx.update(it.reference, mapOf("members.$uid" to member)) }
                }.await()
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Log.w("ProfileRepository", "Profile saved, conversation sync failed", error)
        }
    }

    private companion object {
        val phoneSearchPattern = Regex("\\+?[0-9 ()-]+")
    }
}
