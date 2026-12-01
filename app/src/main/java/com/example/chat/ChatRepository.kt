package com.example.chat

import android.content.Context
import android.net.Uri
import com.example.database.CachedChatEntity
import com.example.database.CachedMessageEntity
import com.example.database.ScheduledMessageEntity
import com.example.database.The98Database
import com.example.firebase.Chat
import com.example.firebase.ChatFolder
import com.example.firebase.ChatMessage
import com.example.firebase.DeliveryStatus
import com.example.firebase.FirebaseModule
import com.example.firebase.MessageType
import com.example.firebase.OperationType
import com.example.firebase.UserSettings
import com.example.firebase.handleFirestoreError
import com.example.utils.ScheduledMessageWorker
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

class ChatRepository(
    private val context: Context,
    private val db: FirebaseFirestore = FirebaseModule.firestore,
    private val storage: FirebaseStorage = FirebaseModule.storage
) {
    private val auth = FirebaseModule.auth
    private val localDb = The98Database.getInstance(context.applicationContext)

    fun observeChats(uid: String): Flow<List<Chat>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("chats")
                .whereArrayContains("participantUids", uid)
                .snapshots()
                .map { snap ->
                    val chats = snap.toObjects(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
                    CoroutineScope(Dispatchers.IO).launch {
                        localDb.chatCacheDao().upsertChats(
                            chats.map { c ->
                                CachedChatEntity(
                                    chatId = c.id,
                                    title = c.resolvedTitle(uid),
                                    chatType = c.chatType,
                                    lastMessageText = c.lastMessageText,
                                    lastMessageEpochMillis = (c.lastMessageAt?.seconds ?: 0L) * 1000L,
                                    participantCsv = c.participantUids.joinToString(",")
                                )
                            }
                        )
                    }
                    chats
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "chats")
                    }
                    throw error
                }
        )
    }

    fun observeChat(chatId: String): Flow<Chat?> = flow {
        if (chatId.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("chats").document(chatId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(Chat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        if (chatId.isBlank() || uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("messages")
                .whereEqualTo("chatId", chatId)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    val messages = snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.disappearAtEpochMillis == 0L || it.disappearAtEpochMillis > now }
                        .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    CoroutineScope(Dispatchers.IO).launch {
                        localDb.chatCacheDao().upsertMessages(
                            messages.map { m ->
                                CachedMessageEntity(
                                    messageId = m.id,
                                    chatId = m.chatId,
                                    senderId = m.senderId,
                                    senderName = m.senderName,
                                    messageType = m.messageType,
                                    text = m.text,
                                    mediaUrl = m.mediaUrl,
                                    createdAtEpochMillis = m.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                                )
                            }
                        )
                    }
                    messages
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "messages")
                    }
                    throw error
                }
        )
    }

    fun observeUserMediaMessages(uid: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.mediaUrl.isNotBlank() && !it.deletedForEveryone }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )
    }

    fun observeStarredMessages(uid: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { uid in it.starredByUids && !it.deletedForEveryone }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )
    }

    fun observeUserSettings(uid: String): Flow<UserSettings?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        emitAll(
            db.collection("user_settings").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    fun observeFolders(uid: String): Flow<List<ChatFolder>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("folders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatFolder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )
    }

    fun observeScheduledMessages(chatId: String): Flow<List<ScheduledMessageEntity>> =
        localDb.scheduledMessageDao().observePendingForChat(chatId)

    suspend fun sendTextMessage(
        chat: Chat,
        senderName: String,
        text: String,
        replyTo: ChatMessage? = null,
        forwardedFrom: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val clean = text.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty"))

        val disappearAt = if (chat.disappearAfterSeconds > 0L) {
            System.currentTimeMillis() + (chat.disappearAfterSeconds * 1000L)
        } else 0L

        val msgRef = db.collection("messages").document()
        return try {
            val payload = mutableMapOf<String, Any?>(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "THE98 User" },
                "memberUids" to chat.participantUids,
                "messageType" to MessageType.TEXT.name,
                "text" to clean.take(4096),
                "replyToMessageId" to replyTo?.id?.takeIf { it.isNotBlank() },
                "replyToPreview" to replyTo?.text?.take(180)?.takeIf { it.isNotBlank() },
                "forwardedFrom" to forwardedFrom?.take(80)?.takeIf { it.isNotBlank() },
                "deliveryStatus" to DeliveryStatus.SENT.name,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "pinned" to false,
                "edited" to false,
                "deletedForEveryone" to false,
                "disappearAtEpochMillis" to if (disappearAt > 0L) disappearAt else null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            msgRef.set(payload as Map<String, Any>).await()
            updateChatSummary(chat.id, uid, clean)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun uploadAndSendMediaMessage(
        chat: Chat,
        senderName: String,
        uri: Uri,
        messageType: MessageType,
        fileName: String,
        caption: String = "",
        durationSeconds: Long = 0L
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(120)
        val storageRef = storage.reference.child("chat_media/${chat.id}/${System.currentTimeMillis()}_$safeName")
        val msgRef = db.collection("messages").document()
        return try {
            storageRef.putFile(uri).await()
            val downloadUrl = storageRef.downloadUrl.await().toString()
            val summaryText = caption.ifBlank {
                when (messageType) {
                    MessageType.IMAGE -> "Photo"
                    MessageType.VIDEO -> "Video"
                    MessageType.DOCUMENT -> safeName
                    MessageType.VOICE -> "Voice note (${durationSeconds}s)"
                    else -> "Attachment"
                }
            }
            val payload = mutableMapOf<String, Any?>(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "THE98 User" },
                "memberUids" to chat.participantUids,
                "messageType" to messageType.name,
                "text" to summaryText.take(4096),
                "mediaUrl" to downloadUrl,
                "mediaName" to safeName,
                "durationSeconds" to if (durationSeconds > 0L) durationSeconds else null,
                "deliveryStatus" to DeliveryStatus.SENT.name,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "pinned" to false,
                "edited" to false,
                "deletedForEveryone" to false,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            msgRef.set(payload as Map<String, Any>).await()
            updateChatSummary(chat.id, uid, summaryText)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendPollMessage(
        chat: Chat,
        senderName: String,
        question: String,
        options: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanOpts = options.map { it.trim() }.filter { it.isNotBlank() }.take(10)
        if (question.isBlank() || cleanOpts.size < 2) {
            return Result.failure(IllegalArgumentException("Provide a question and at least 2 options"))
        }
        val msgRef = db.collection("messages").document()
        return try {
            val payload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "THE98 User" },
                "memberUids" to chat.participantUids,
                "messageType" to MessageType.POLL.name,
                "text" to "Poll: ${question.trim()}",
                "pollQuestion" to question.trim().take(300),
                "pollOptions" to cleanOpts,
                "pollVotes" to emptyMap<String, String>(),
                "deliveryStatus" to DeliveryStatus.SENT.name,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).await()
            updateChatSummary(chat.id, uid, "Poll: ${question.trim()}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun sendEventMessage(
        chat: Chat,
        senderName: String,
        title: String,
        location: String,
        eventEpochMillis: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (title.isBlank()) return Result.failure(IllegalArgumentException("Event title required"))
        val msgRef = db.collection("messages").document()
        return try {
            val payload = mapOf(
                "chatId" to chat.id,
                "senderId" to uid,
                "senderName" to senderName.ifBlank { "THE98 User" },
                "memberUids" to chat.participantUids,
                "messageType" to MessageType.EVENT.name,
                "text" to "Event: ${title.trim()}",
                "eventTitle" to title.trim().take(160),
                "eventLocation" to location.trim().take(200),
                "eventEpochMillis" to eventEpochMillis.coerceAtLeast(System.currentTimeMillis()),
                "deliveryStatus" to DeliveryStatus.SENT.name,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(payload).await()
            updateChatSummary(chat.id, uid, "Event: ${title.trim()}")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun votePoll(messageId: String, option: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("messages").document(messageId)
        return try {
            docRef.update(
                mapOf(
                    "pollVotes.$uid" to option,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun scheduleMessage(
        chat: Chat,
        senderName: String,
        text: String,
        delayMinutes: Long
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (text.isBlank()) return Result.failure(IllegalArgumentException("Message cannot be empty"))
        val delayMillis = (delayMinutes.coerceAtLeast(1L)) * 60_000L
        val scheduleId = "sched_${UUID.randomUUID().toString().take(10)}"
        val entity = ScheduledMessageEntity(
            scheduleId = scheduleId,
            chatId = chat.id,
            chatTitle = chat.resolvedTitle(uid),
            senderId = uid,
            senderName = senderName.ifBlank { "THE98 User" },
            memberUidsCsv = chat.participantUids.joinToString(","),
            text = text.trim(),
            scheduledForEpochMillis = System.currentTimeMillis() + delayMillis
        )
        localDb.scheduledMessageDao().upsert(entity)
        ScheduledMessageWorker.enqueue(context, scheduleId, delayMillis)
        return Result.success(Unit)
    }

    suspend fun cancelScheduledMessage(scheduleId: String) {
        localDb.scheduledMessageDao().deleteById(scheduleId)
    }

    suspend fun markMessagesAsRead(chat: Chat, messages: List<ChatMessage>) {
        val uid = auth.currentUser?.uid ?: return
        val unread = messages.filter { it.senderId != uid && uid !in it.readByUids }
        unread.forEach { msg ->
            try {
                db.collection("messages").document(msg.id).update(
                    mapOf(
                        "deliveryStatus" to DeliveryStatus.READ.name,
                        "readByUids" to FieldValue.arrayUnion(uid),
                        "deliveredToUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } catch (_: Exception) {
            }
        }
    }

    suspend fun setTypingStatus(chatId: String, typing: Boolean) {
        val uid = auth.currentUser?.uid ?: return
        try {
            val op = if (typing) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid)
            db.collection("chats").document(chatId).update(
                mapOf(
                    "typingUids" to op,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }

    suspend fun editMessage(messageId: String, newText: String): Result<Unit> {
        val clean = newText.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Text cannot be empty"))
        val docRef = db.collection("messages").document(messageId)
        return try {
            docRef.update(
                mapOf(
                    "text" to clean.take(4096),
                    "edited" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMessageForEveryone(messageId: String): Result<Unit> {
        val docRef = db.collection("messages").document(messageId)
        return try {
            docRef.update(
                mapOf(
                    "text" to "This message was deleted",
                    "deletedForEveryone" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleReaction(message: ChatMessage, emoji: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("messages").document(message.id)
        return try {
            val updated = message.reactions.toMutableMap()
            if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
            docRef.update(
                mapOf(
                    "reactions" to updated,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleStarMessage(message: ChatMessage): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("messages").document(message.id)
        val starred = uid in message.starredByUids
        return try {
            val op = if (starred) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            docRef.update(
                mapOf(
                    "starredByUids" to op,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun togglePinMessage(chatId: String, message: ChatMessage): Result<Unit> {
        val msgRef = db.collection("messages").document(message.id)
        val newPinned = !message.pinned
        return try {
            msgRef.update(
                mapOf(
                    "pinned" to newPinned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("chats").document(chatId).update(
                mapOf(
                    "pinnedMessageId" to if (newPinned) message.id else "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, msgRef.path)
            Result.failure(e)
        }
    }

    suspend fun setDisappearingTimer(chatId: String, seconds: Long): Result<Unit> {
        val docRef = db.collection("chats").document(chatId)
        return try {
            docRef.update(
                mapOf(
                    "disappearAfterSeconds" to seconds.coerceIn(0L, 7776000L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleArchiveChat(uid: String, chatId: String, archived: Boolean): Result<Unit> {
        val docRef = db.collection("user_settings").document(uid)
        return try {
            val op = if (archived) FieldValue.arrayRemove(chatId) else FieldValue.arrayUnion(chatId)
            docRef.update(
                mapOf(
                    "archivedChatIds" to op,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun createFolder(uid: String, name: String, chatIds: List<String>): Result<Unit> {
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Folder name required"))
        val docRef = db.collection("users").document(uid).collection("folders").document()
        return try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(40),
                    "chatIds" to chatIds.take(200),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun exportBackupJson(uid: String): Result<String> {
        return try {
            val chats = db.collection("chats").whereArrayContains("participantUids", uid).get().await()
            val messages = db.collection("messages").whereArrayContains("memberUids", uid).get().await()
            val root = JSONObject().apply {
                put("app", "THE98 CHAT")
                put("uid", uid)
                put("exportedAtMillis", System.currentTimeMillis())
                put("chatCount", chats.size())
                put("messageCount", messages.size())
                put("messages", JSONArray(messages.documents.map { d ->
                    JSONObject().apply {
                        put("id", d.id)
                        put("chatId", d.getString("chatId"))
                        put("senderName", d.getString("senderName"))
                        put("text", d.getString("text"))
                        put("messageType", d.getString("messageType"))
                    }
                }))
            }
            Result.success(root.toString(2))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun updateChatSummary(chatId: String, senderId: String, lastText: String) {
        try {
            db.collection("chats").document(chatId).update(
                mapOf(
                    "lastMessageText" to lastText.take(500),
                    "lastMessageSenderId" to senderId,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (_: Exception) {
        }
    }
}
