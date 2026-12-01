package com.example.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "cached_chats")
data class CachedChatEntity(
    @PrimaryKey val chatId: String,
    val title: String,
    val chatType: String,
    val lastMessageText: String,
    val lastMessageEpochMillis: Long,
    val participantCsv: String,
    val archived: Boolean = false
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val messageId: String,
    val chatId: String,
    val senderId: String,
    val senderName: String,
    val messageType: String,
    val text: String,
    val mediaUrl: String,
    val createdAtEpochMillis: Long
)

@Entity(tableName = "scheduled_messages")
data class ScheduledMessageEntity(
    @PrimaryKey val scheduleId: String,
    val chatId: String,
    val chatTitle: String,
    val senderId: String,
    val senderName: String,
    val memberUidsCsv: String,
    val text: String,
    val scheduledForEpochMillis: Long,
    val status: String = "PENDING"
)
