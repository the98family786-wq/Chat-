package com.example.database

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import android.content.Context
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatCacheDao {
    @Query("SELECT * FROM cached_chats ORDER BY lastMessageEpochMillis DESC")
    fun observeCachedChats(): Flow<List<CachedChatEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChats(chats: List<CachedChatEntity>)

    @Query("SELECT * FROM cached_messages WHERE chatId = :chatId ORDER BY createdAtEpochMillis ASC")
    fun observeCachedMessages(chatId: String): Flow<List<CachedMessageEntity>>

    @Query("SELECT * FROM cached_messages ORDER BY createdAtEpochMillis DESC")
    suspend fun getAllCachedMessagesOnce(): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_chats")
    suspend fun clearChats()

    @Query("DELETE FROM cached_messages")
    suspend fun clearMessages()
}

@Dao
interface ScheduledMessageDao {
    @Query("SELECT * FROM scheduled_messages WHERE chatId = :chatId AND status = 'PENDING' ORDER BY scheduledForEpochMillis ASC")
    fun observePendingForChat(chatId: String): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE status = 'PENDING' ORDER BY scheduledForEpochMillis ASC")
    fun observeAllPending(): Flow<List<ScheduledMessageEntity>>

    @Query("SELECT * FROM scheduled_messages WHERE scheduleId = :scheduleId LIMIT 1")
    suspend fun getById(scheduleId: String): ScheduledMessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ScheduledMessageEntity)

    @Query("UPDATE scheduled_messages SET status = :status WHERE scheduleId = :scheduleId")
    suspend fun updateStatus(scheduleId: String, status: String)

    @Query("DELETE FROM scheduled_messages WHERE scheduleId = :scheduleId")
    suspend fun deleteById(scheduleId: String)
}

@Database(
    entities = [
        CachedChatEntity::class,
        CachedMessageEntity::class,
        ScheduledMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class The98Database : RoomDatabase() {
    abstract fun chatCacheDao(): ChatCacheDao
    abstract fun scheduledMessageDao(): ScheduledMessageDao

    companion object {
        @Volatile
        private var INSTANCE: The98Database? = null

        fun getInstance(context: Context): The98Database {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    The98Database::class.java,
                    "the98_chat_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
