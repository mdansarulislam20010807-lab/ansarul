package com.example.data.repository

import androidx.annotation.Keep
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.MessageRole
import com.example.data.model.SavedMessage
import com.example.data.model.WebSource
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class FirestoreSessionDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val webSearchEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreMessageDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sessionId: String = "",
    val role: String = "USER",
    val content: String = "",
    val attachmentType: String = "NONE",
    val attachmentName: String? = null,
    val attachmentUri: String? = null,
    val sources: List<Map<String, String>> = emptyList(),
    val saved: Boolean = false,
    val deviceAction: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class FirestoreSavedDto(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceMessageId: String = "",
    val sessionId: String = "",
    val title: String = "",
    val content: String = "",
    val role: String = "ASSISTANT",
    @ServerTimestamp val createdAt: Timestamp? = null,
)

class FirestoreChatRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    private fun sessionsRef(uid: String) =
        db.collection("users").document(uid).collection("sessions")

    private fun messagesRef(uid: String, sessionId: String) =
        sessionsRef(uid).document(sessionId).collection("messages")

    private fun savedRef(uid: String) =
        db.collection("users").document(uid).collection("saved")

    fun observeSessions(uid: String): Flow<List<ChatSession>> =
        sessionsRef(uid)
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreSessionDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).map { dto ->
                    ChatSession(
                        id = dto.id.hashCode().toLong(),
                        remoteId = dto.id,
                        title = dto.title,
                        createdAt = dto.createdAt?.toDate()?.time ?: 0L,
                        updatedAt = dto.updatedAt?.toDate()?.time ?: 0L,
                        webSearchEnabled = dto.webSearchEnabled,
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, "users/$uid/sessions")
                }
                throw error
            }

    fun observeMessages(uid: String, sessionId: String): Flow<List<ChatMessage>> =
        messagesRef(uid, sessionId)
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreMessageDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).map { dto ->
                    ChatMessage(
                        id = dto.id.hashCode().toLong(),
                        remoteId = dto.id,
                        sessionId = sessionId.hashCode().toLong(),
                        remoteSessionId = sessionId,
                        role = MessageRole.entries.firstOrNull { it.name == dto.role } ?: MessageRole.USER,
                        content = dto.content,
                        timestamp = dto.createdAt?.toDate()?.time ?: 0L,
                        attachmentType = AttachmentType.entries.firstOrNull { it.name == dto.attachmentType }
                            ?: AttachmentType.NONE,
                        attachmentName = dto.attachmentName.orEmpty(),
                        attachmentUri = dto.attachmentUri.orEmpty(),
                        sources = dto.sources.mapNotNull { m ->
                            val t = m["title"] ?: return@mapNotNull null
                            val u = m["url"] ?: return@mapNotNull null
                            WebSource(t, u, m["snippet"].orEmpty())
                        },
                        isSaved = dto.saved,
                        isPlaceholder = false,
                        isDeviceAction = dto.deviceAction,
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, "users/$uid/sessions/$sessionId/messages")
                }
                throw error
            }

    fun observeSavedMessages(uid: String): Flow<List<SavedMessage>> =
        savedRef(uid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreSavedDto::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                ).map { dto ->
                    SavedMessage(
                        id = dto.id.hashCode().toLong(),
                        remoteId = dto.id,
                        sourceMessageId = dto.sourceMessageId.hashCode().toLong(),
                        remoteSourceMessageId = dto.sourceMessageId,
                        sessionId = dto.sessionId.hashCode().toLong(),
                        remoteSessionId = dto.sessionId,
                        title = dto.title,
                        content = dto.content,
                        role = MessageRole.entries.firstOrNull { it.name == dto.role } ?: MessageRole.ASSISTANT,
                        savedAt = dto.createdAt?.toDate()?.time ?: 0L,
                        isPlaceholder = false,
                    )
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, "users/$uid/saved")
                }
                throw error
            }

    suspend fun createSession(title: String, webSearchEnabled: Boolean): Result<String> {
        var path = "users/unknown/sessions"
        return try {
            val uid = requireUserId()
            val docRef = sessionsRef(uid).document()
            path = docRef.path
            val safeTitle = title.trim().ifBlank { "Nova AI" }.take(120)
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "webSearchEnabled" to webSearchEnabled,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSessionWebSearch(sessionId: String, enabled: Boolean): Result<Unit> {
        var path = "users/unknown/sessions/$sessionId"
        return try {
            val uid = requireUserId()
            val docRef = sessionsRef(uid).document(sessionId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "webSearchEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addMessage(
        sessionId: String,
        role: MessageRole,
        content: String,
        attachmentType: AttachmentType = AttachmentType.NONE,
        attachmentName: String = "",
        attachmentUri: String = "",
        sources: List<WebSource> = emptyList(),
        isDeviceAction: Boolean = false,
    ): Result<String> {
        var path = "users/unknown/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            val docRef = messagesRef(uid, sessionId).document()
            path = docRef.path
            val safeContent = content.take(39_900)
            val sourceMaps = sources.take(10).map { s ->
                mapOf("title" to s.title, "url" to s.url, "snippet" to s.snippet)
            }
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "sessionId" to sessionId,
                "role" to role.name,
                "content" to safeContent,
                "attachmentType" to attachmentType.name,
                "saved" to false,
                "deviceAction" to isDeviceAction,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (attachmentName.isNotBlank()) payload["attachmentName"] = attachmentName.take(260)
            if (attachmentUri.isNotBlank()) payload["attachmentUri"] = attachmentUri.take(2000)
            if (sourceMaps.isNotEmpty()) payload["sources"] = sourceMaps

            @Suppress("UNCHECKED_CAST")
            val nonNullPayload = payload.filterValues { it != null } as Map<String, Any>
            docRef.set(nonNullPayload).await()
            sessionsRef(uid).document(sessionId)
                .update("updatedAt", FieldValue.serverTimestamp())
                .await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateMessageContent(
        sessionId: String,
        messageId: String,
        content: String,
        sources: List<WebSource> = emptyList(),
    ): Result<Unit> {
        var path = "users/unknown/sessions/$sessionId/messages/$messageId"
        return try {
            val uid = requireUserId()
            val docRef = messagesRef(uid, sessionId).document(messageId)
            path = docRef.path
            val updateMap = mutableMapOf<String, Any>(
                "content" to content.take(39_900),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (sources.isNotEmpty()) {
                updateMap["sources"] = sources.take(10).map { s ->
                    mapOf("title" to s.title, "url" to s.url, "snippet" to s.snippet)
                }
            }
            docRef.update(updateMap).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessagesAfter(sessionId: String, afterCreatedAtMillis: Long, afterDocId: String): Result<Unit> {
        var path = "users/unknown/sessions/$sessionId/messages"
        return try {
            val uid = requireUserId()
            val snapshot = messagesRef(uid, sessionId)
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .get()
                .await()
            val docs = snapshot.documents
            val idx = docs.indexOfFirst { it.id == afterDocId }
            if (idx >= 0) {
                for (doc in docs.drop(idx + 1)) {
                    doc.reference.delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSaveMessage(message: ChatMessage): Result<Boolean> {
        val msgId = message.remoteId.ifBlank { return Result.failure(IllegalArgumentException("Missing remote message ID")) }
        val sessId = message.remoteSessionId.ifBlank { return Result.failure(IllegalArgumentException("Missing remote session ID")) }
        var path = "users/unknown/saved"
        return try {
            val uid = requireUserId()
            val existing = savedRef(uid)
                .whereEqualTo("sourceMessageId", msgId)
                .get()
                .await()
            if (!existing.isEmpty) {
                for (doc in existing.documents) {
                    doc.reference.delete().await()
                }
                messagesRef(uid, sessId).document(msgId)
                    .update(mapOf("saved" to false, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
                Result.success(false)
            } else {
                val docRef = savedRef(uid).document()
                path = docRef.path
                val title = message.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(120) ?: "Nova AI"
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "sourceMessageId" to msgId,
                        "sessionId" to sessId,
                        "title" to title,
                        "content" to message.content.take(39_900).ifBlank { " " },
                        "role" to message.role.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
                messagesRef(uid, sessId).document(msgId)
                    .update(mapOf("saved" to true, "updatedAt" to FieldValue.serverTimestamp()))
                    .await()
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSavedMessage(saved: SavedMessage): Result<Unit> {
        val savedDocId = saved.remoteId.ifBlank { return Result.success(Unit) }
        var path = "users/unknown/saved/$savedDocId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/saved/$savedDocId"
            savedRef(uid).document(savedDocId).delete().await()
            if (saved.remoteSessionId.isNotBlank() && saved.remoteSourceMessageId.isNotBlank()) {
                runCatching {
                    messagesRef(uid, saved.remoteSessionId).document(saved.remoteSourceMessageId)
                        .update(mapOf("saved" to false, "updatedAt" to FieldValue.serverTimestamp()))
                        .await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSession(sessionId: String): Result<Unit> {
        var path = "users/unknown/sessions/$sessionId"
        return try {
            val uid = requireUserId()
            path = "users/$uid/sessions/$sessionId"
            val msgs = messagesRef(uid, sessionId).get().await()
            for (m in msgs.documents) {
                m.reference.delete().await()
            }
            sessionsRef(uid).document(sessionId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearAllHistory(): Result<Unit> {
        var path = "users/unknown/sessions"
        return try {
            val uid = requireUserId()
            path = "users/$uid/sessions"
            val allSessions = sessionsRef(uid).get().await()
            for (s in allSessions.documents) {
                val msgs = s.reference.collection("messages").get().await()
                for (m in msgs.documents) m.reference.delete().await()
                s.reference.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
