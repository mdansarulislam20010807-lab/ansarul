package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "chat_sessions")
data class ChatSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val webSearchEnabled: Boolean = false,
)

@Entity(
    tableName = "chat_messages",
    foreignKeys = [
        ForeignKey(
            entity = ChatSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("sessionId")],
)
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val role: String,
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val attachmentType: String = "NONE",
    val attachmentName: String = "",
    val attachmentUri: String = "",
    val sourcesSerialized: String = "",
    val isSaved: Boolean = false,
    val isPlaceholder: Boolean = false,
    val isDeviceAction: Boolean = false,
)

@Entity(tableName = "saved_messages")
data class SavedMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sourceMessageId: Long,
    val sessionId: Long,
    val title: String,
    val content: String,
    val role: String,
    val savedAt: Long = System.currentTimeMillis(),
    val isPlaceholder: Boolean = false,
)

@Dao
interface ChatSessionDao {
    @Query("SELECT * FROM chat_sessions ORDER BY updatedAt DESC")
    fun observeSessions(): Flow<List<ChatSessionEntity>>

    @Query("SELECT * FROM chat_sessions WHERE id = :id LIMIT 1")
    suspend fun getSessionById(id: Long): ChatSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ChatSessionEntity): Long

    @Query("UPDATE chat_sessions SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateTitle(id: Long, title: String, updatedAt: Long)

    @Query("UPDATE chat_sessions SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchSession(id: Long, updatedAt: Long)

    @Query("UPDATE chat_sessions SET webSearchEnabled = :enabled WHERE id = :id")
    suspend fun updateWebSearch(id: Long, enabled: Boolean)

    @Query("DELETE FROM chat_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("DELETE FROM chat_sessions")
    suspend fun deleteAllSessions()
}

@Dao
interface ChatMessageDao {
    @Query("SELECT * FROM chat_messages WHERE sessionId = :sessionId ORDER BY timestamp ASC, id ASC")
    fun observeMessagesForSession(sessionId: Long): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC, id ASC")
    fun observeAllMessages(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("UPDATE chat_messages SET content = :content, isPlaceholder = :isPlaceholder, sourcesSerialized = :sourcesSerialized WHERE id = :id")
    suspend fun updateMessageContent(
        id: Long,
        content: String,
        isPlaceholder: Boolean,
        sourcesSerialized: String,
    )

    @Query("UPDATE chat_messages SET isSaved = :saved WHERE id = :id")
    suspend fun updateSavedFlag(id: Long, saved: Boolean)

    @Query("DELETE FROM chat_messages WHERE sessionId = :sessionId AND id > :afterMessageId")
    suspend fun deleteMessagesAfter(sessionId: Long, afterMessageId: Long)

    @Query("DELETE FROM chat_messages WHERE id = :id")
    suspend fun deleteMessage(id: Long)
}

@Dao
interface SavedMessageDao {
    @Query("SELECT * FROM saved_messages ORDER BY savedAt DESC")
    fun observeSavedMessages(): Flow<List<SavedMessageEntity>>

    @Query("SELECT * FROM saved_messages WHERE sourceMessageId = :messageId LIMIT 1")
    suspend fun findBySourceMessageId(messageId: Long): SavedMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaved(entity: SavedMessageEntity): Long

    @Query("DELETE FROM saved_messages WHERE id = :id")
    suspend fun deleteSavedById(id: Long)

    @Query("DELETE FROM saved_messages WHERE sourceMessageId = :messageId")
    suspend fun deleteBySourceMessageId(messageId: Long)

    @Query("DELETE FROM saved_messages")
    suspend fun deleteAllSaved()
}

@Database(
    entities = [
        ChatSessionEntity::class,
        ChatMessageEntity::class,
        SavedMessageEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class NovaDatabase : RoomDatabase() {
    abstract fun sessionDao(): ChatSessionDao
    abstract fun messageDao(): ChatMessageDao
    abstract fun savedDao(): SavedMessageDao

    companion object {
        @Volatile
        private var INSTANCE: NovaDatabase? = null

        fun getInstance(context: Context): NovaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    NovaDatabase::class.java,
                    "nova_ai_local.db",
                ).build().also { INSTANCE = it }
            }
        }
    }
}
