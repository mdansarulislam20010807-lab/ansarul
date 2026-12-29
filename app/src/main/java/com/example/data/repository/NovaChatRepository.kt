package com.example.data.repository

import com.example.data.local.ChatMessageDao
import com.example.data.local.ChatMessageEntity
import com.example.data.local.ChatSessionDao
import com.example.data.local.ChatSessionEntity
import com.example.data.local.SavedMessageDao
import com.example.data.local.SavedMessageEntity
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.MessageRole
import com.example.data.model.SavedMessage
import com.example.data.model.WebSource
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

class NovaChatRepository(
    private val sessionDao: ChatSessionDao,
    private val messageDao: ChatMessageDao,
    private val savedDao: SavedMessageDao,
) {
    fun observeSessions(): Flow<List<ChatSession>> = combine(
        sessionDao.observeSessions(),
        messageDao.observeAllMessages(),
    ) { sessions, messages ->
        val grouped = messages.groupBy { it.sessionId }
        sessions.map { session ->
            val sessionMsgs = grouped[session.id].orEmpty()
            val last = sessionMsgs.lastOrNull()
            ChatSession(
                id = session.id,
                title = session.title,
                createdAt = session.createdAt,
                updatedAt = session.updatedAt,
                webSearchEnabled = session.webSearchEnabled,
                messageCount = sessionMsgs.size,
                lastMessagePreview = last?.content?.replace("\n", " ")?.take(90).orEmpty(),
            )
        }
    }

    fun observeMessages(sessionId: Long): Flow<List<ChatMessage>> =
        messageDao.observeMessagesForSession(sessionId).map { list ->
            list.map { it.toDomain() }
        }

    fun observeSavedMessages(): Flow<List<SavedMessage>> =
        savedDao.observeSavedMessages().map { list ->
            list.map {
                SavedMessage(
                    id = it.id,
                    sourceMessageId = it.sourceMessageId,
                    sessionId = it.sessionId,
                    title = it.title,
                    content = it.content,
                    role = MessageRole.entries.firstOrNull { r -> r.name == it.role } ?: MessageRole.ASSISTANT,
                    savedAt = it.savedAt,
                    isPlaceholder = it.isPlaceholder,
                )
            }
        }

    suspend fun createSession(title: String, webSearchEnabled: Boolean): Long {
        val now = System.currentTimeMillis()
        return sessionDao.insertSession(
            ChatSessionEntity(
                title = title,
                createdAt = now,
                updatedAt = now,
                webSearchEnabled = webSearchEnabled,
            )
        )
    }

    suspend fun updateSessionTitle(sessionId: Long, title: String) {
        sessionDao.updateTitle(sessionId, title.take(60), System.currentTimeMillis())
    }

    suspend fun updateSessionWebSearch(sessionId: Long, enabled: Boolean) {
        sessionDao.updateWebSearch(sessionId, enabled)
    }

    suspend fun addMessage(
        sessionId: Long,
        role: MessageRole,
        content: String,
        attachmentType: AttachmentType = AttachmentType.NONE,
        attachmentName: String = "",
        attachmentUri: String = "",
        sources: List<WebSource> = emptyList(),
        isPlaceholder: Boolean = false,
        isDeviceAction: Boolean = false,
    ): Long {
        val now = System.currentTimeMillis()
        val id = messageDao.insertMessage(
            ChatMessageEntity(
                sessionId = sessionId,
                role = role.name,
                content = content,
                timestamp = now,
                attachmentType = attachmentType.name,
                attachmentName = attachmentName,
                attachmentUri = attachmentUri,
                sourcesSerialized = serializeSources(sources),
                isSaved = false,
                isPlaceholder = isPlaceholder,
                isDeviceAction = isDeviceAction,
            )
        )
        sessionDao.touchSession(sessionId, now)
        return id
    }

    suspend fun updateMessage(
        messageId: Long,
        content: String,
        sources: List<WebSource> = emptyList(),
        isPlaceholder: Boolean = false,
    ) {
        messageDao.updateMessageContent(
            id = messageId,
            content = content,
            isPlaceholder = isPlaceholder,
            sourcesSerialized = serializeSources(sources),
        )
    }

    suspend fun deleteMessagesAfter(sessionId: Long, afterMessageId: Long) {
        messageDao.deleteMessagesAfter(sessionId, afterMessageId)
    }

    suspend fun toggleSaveMessage(message: ChatMessage): Boolean {
        val existing = savedDao.findBySourceMessageId(message.id)
        return if (existing != null) {
            savedDao.deleteSavedById(existing.id)
            messageDao.updateSavedFlag(message.id, false)
            false
        } else {
            val title = message.content.lineSequence().firstOrNull { it.isNotBlank() }?.take(48)
                ?: if (message.role == MessageRole.ASSISTANT) "Nova Reply" else "User Message"
            savedDao.insertSaved(
                SavedMessageEntity(
                    sourceMessageId = message.id,
                    sessionId = message.sessionId,
                    title = title,
                    content = message.content,
                    role = message.role.name,
                    savedAt = System.currentTimeMillis(),
                    isPlaceholder = message.isPlaceholder,
                )
            )
            messageDao.updateSavedFlag(message.id, true)
            true
        }
    }

    suspend fun removeSavedMessage(saved: SavedMessage) {
        savedDao.deleteSavedById(saved.id)
        messageDao.updateSavedFlag(saved.sourceMessageId, false)
    }

    suspend fun deleteSession(sessionId: Long) {
        sessionDao.deleteSession(sessionId)
    }

    suspend fun clearAllHistory() {
        sessionDao.deleteAllSessions()
    }

    suspend fun clearAllSaved() {
        savedDao.deleteAllSaved()
    }

    private fun ChatMessageEntity.toDomain(): ChatMessage = ChatMessage(
        id = id,
        sessionId = sessionId,
        role = MessageRole.entries.firstOrNull { it.name == role } ?: MessageRole.USER,
        content = content,
        timestamp = timestamp,
        attachmentType = AttachmentType.entries.firstOrNull { it.name == attachmentType } ?: AttachmentType.NONE,
        attachmentName = attachmentName,
        attachmentUri = attachmentUri,
        sources = deserializeSources(sourcesSerialized),
        isSaved = isSaved,
        isPlaceholder = isPlaceholder,
        isDeviceAction = isDeviceAction,
    )

    private fun serializeSources(sources: List<WebSource>): String {
        if (sources.isEmpty()) return ""
        return sources.joinToString("\n") { s ->
            listOf(s.title, s.url, s.snippet).joinToString("||") { it.replace("||", " ").replace("\n", " ") }
        }
    }

    private fun deserializeSources(raw: String): List<WebSource> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val parts = line.split("||")
                if (parts.size >= 2) {
                    WebSource(
                        title = parts[0],
                        url = parts[1],
                        snippet = parts.getOrElse(2) { "" },
                    )
                } else null
            }
            .toList()
    }
}
