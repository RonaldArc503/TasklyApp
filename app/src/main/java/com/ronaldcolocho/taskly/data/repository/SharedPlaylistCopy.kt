package com.ronaldcolocho.taskly.data.repository

import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Publishes only a complete copy; a newer attempt can safely resume an interrupted import. */
internal suspend fun copySharedPlaylist(
    firestore: FirebaseFirestore, target: DocumentReference, source: DocumentReference, uid: String, shareId: String
) {
    if (target.get(Source.SERVER).await().isCompletePlaylistCopy()) return
    val original = source.get(Source.SERVER).await()
    check(original.exists() && original.getString("shareId") == shareId) { "La lista ya no está disponible." }
    val songs = source.collection("tracks").get(Source.SERVER).await().documents.associate { document ->
        val data = document.data.orEmpty().toMutableMap()
        val id = document.getString("mediaId").orEmpty().ifBlank { document.id }
        data["mediaId"] = id
        trackDocumentId(id) to data
    }
    val metadata = mapOf("userId" to uid, "name" to original.getString("name").orEmpty(),
        "coverUrl" to original.getString("coverUrl").orEmpty(), "songCount" to songs.size,
        "createdAt" to System.currentTimeMillis(), "updatedAt" to System.currentTimeMillis(),
        "copiedFromShareId" to shareId) +
        ((original.get("coverColor") as? String)?.let { mapOf("coverColor" to it) } ?: emptyMap())
    copyPlaylistSnapshot(firestore, target, metadata, songs,
        draftFields = mapOf("sharedOwnerId" to source.parent.parent!!.id, "sharedPlaylistId" to source.id))
}

internal fun DocumentSnapshot.isCompletePlaylistCopy() = exists() &&
    getBoolean("copyInProgress") != true && getString("sharedOwnerId").isNullOrBlank()

internal suspend fun copyPlaylistSnapshot(
    firestore: FirebaseFirestore,
    target: DocumentReference,
    metadata: Map<String, Any>,
    songs: Map<String, Map<String, Any?>>,
    draftFields: Map<String, Any> = emptyMap()
) {
    val attempt = UUID.randomUUID().toString()
    val claimed = firestore.runTransaction { tx ->
        val existing = tx.get(target)
        if (existing.isCompletePlaylistCopy()) false else {
            tx.set(target, metadata + draftFields + mapOf("copyInProgress" to true, "copyAttempt" to attempt,
                "createdAt" to (existing.getLong("createdAt") ?: metadata.getValue("createdAt"))))
            true
        }
    }.await()
    if (!claimed) return

    suspend fun write(action: (Transaction) -> Unit): Boolean = firestore.runTransaction { tx ->
        if (tx.get(target).getString("copyAttempt") != attempt) false
        else { action(tx); true }
    }.await()

    suspend fun awaitOtherCopy() {
        val completed = withTimeoutOrNull(30_000) {
            callbackFlow {
                val listener = target.addSnapshotListener { snapshot, error ->
                    if (error != null) close(error)
                    else if (snapshot?.exists() == false) close(IllegalStateException("La copia fue eliminada."))
                    else if (snapshot?.isCompletePlaylistCopy() == true) trySend(true)
                }
                awaitClose { listener.remove() }
            }.first()
        }
        check(completed == true) { "La copia se está preparando en otro dispositivo. Vuelve a intentarlo." }
    }

    // Only incomplete imports reach this cleanup; existing editable lists are never overwritten.
    val pending = target.collection("tracks").get(Source.SERVER).await().documents
    for (chunk in pending.chunked(400)) {
        if (!write { tx -> chunk.forEach { tx.delete(it.reference) } }) { awaitOtherCopy(); return }
    }
    for (chunk in songs.entries.chunked(400)) {
        if (!write { tx -> chunk.forEach { tx.set(target.collection("tracks").document(it.key), it.value) } }) {
            awaitOtherCopy(); return
        }
    }
    if (!write { tx -> tx.set(target, metadata) }) awaitOtherCopy()
}
