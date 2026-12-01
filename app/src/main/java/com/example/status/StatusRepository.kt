package com.example.status

import android.net.Uri
import com.example.contacts.ContactsRepository
import com.example.firebase.FirebaseModule
import com.example.firebase.MessageType
import com.example.firebase.OperationType
import com.example.firebase.StatusPrivacy
import com.example.firebase.StatusType
import com.example.firebase.StatusUpdate
import com.example.firebase.UserProfile
import com.example.firebase.handleFirestoreError
import com.example.notifications.NotificationsRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class StatusRepository(
    private val db: FirebaseFirestore = FirebaseModule.firestore,
    private val storage: FirebaseStorage = FirebaseModule.storage,
    private val notificationsRepository: NotificationsRepository = NotificationsRepository(db),
    private val contactsRepository: ContactsRepository = ContactsRepository(db, notificationsRepository)
) {
    private val auth = FirebaseModule.auth

    fun observeActiveStatuses(uid: String): Flow<List<StatusUpdate>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("statuses")
                .whereArrayContains("visibleToUids", uid)
                .snapshots()
                .map { snap ->
                    val now = System.currentTimeMillis()
                    snap.toObjects(StatusUpdate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { !it.isExpired(now) }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "statuses")
                    }
                    throw error
                }
        )
    }

    suspend fun postTextStatus(
        author: UserProfile,
        text: String,
        backgroundHex: String,
        privacy: StatusPrivacy,
        contactUids: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (text.isBlank()) return Result.failure(IllegalArgumentException("Status text cannot be empty"))

        val visibleTo = resolveVisibleUids(uid, privacy, contactUids)
        val docRef = db.collection("statuses").document()
        return try {
            val payload = mapOf(
                "userId" to uid,
                "authorName" to author.displayName.ifBlank { "THE98 User" },
                "authorPhotoUrl" to author.photoUrl,
                "statusType" to StatusType.TEXT.name,
                "textContent" to text.trim().take(700),
                "backgroundHex" to backgroundHex,
                "privacy" to privacy.name,
                "visibleToUids" to visibleTo,
                "viewerUids" to emptyList<String>(),
                "expiresAtEpochMillis" to (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(24)),
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun postMediaStatus(
        author: UserProfile,
        uri: Uri,
        statusType: StatusType,
        caption: String,
        privacy: StatusPrivacy,
        contactUids: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ext = if (statusType == StatusType.VIDEO) "mp4" else "jpg"
        val storageRef = storage.reference.child("statuses/$uid/${System.currentTimeMillis()}.$ext")
        val docRef = db.collection("statuses").document()
        return try {
            storageRef.putFile(uri).await()
            val mediaUrl = storageRef.downloadUrl.await().toString()
            val visibleTo = resolveVisibleUids(uid, privacy, contactUids)
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "authorName" to author.displayName.ifBlank { "THE98 User" },
                "authorPhotoUrl" to author.photoUrl,
                "statusType" to statusType.name,
                "textContent" to caption.trim().take(700).takeIf { it.isNotBlank() },
                "mediaUrl" to mediaUrl,
                "privacy" to privacy.name,
                "visibleToUids" to visibleTo,
                "viewerUids" to emptyList<String>(),
                "expiresAtEpochMillis" to (System.currentTimeMillis() + TimeUnit.HOURS.toMillis(24)),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            docRef.set(payload as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun markViewed(status: StatusUpdate) {
        val uid = auth.currentUser?.uid ?: return
        if (uid in status.viewerUids || status.userId == uid) return
        try {
            db.collection("statuses").document(status.id)
                .update("viewerUids", FieldValue.arrayUnion(uid))
                .await()
        } catch (_: Exception) {
        }
    }

    suspend fun replyToStatus(
        currentUser: UserProfile,
        status: StatusUpdate,
        replyText: String
    ): Result<Unit> {
        val clean = replyText.trim()
        if (clean.isBlank()) return Result.failure(IllegalArgumentException("Reply cannot be empty"))
        val authorProfile = contactsRepository.findUserById(status.userId)
            ?: UserProfile(userId = status.userId, displayName = status.authorName, photoUrl = status.authorPhotoUrl)
        val chatResult = contactsRepository.getOrCreateDirectChat(currentUser, authorProfile)
        return chatResult.fold(
            onSuccess = { chatId ->
                val pair = listOf(currentUser.userId, status.userId).sorted()
                val msgRef = db.collection("messages").document()
                try {
                    msgRef.set(
                        mapOf(
                            "chatId" to chatId,
                            "senderId" to currentUser.userId,
                            "senderName" to currentUser.displayName.ifBlank { "THE98 User" },
                            "memberUids" to pair,
                            "messageType" to MessageType.STATUS_REPLY.name,
                            "text" to clean.take(4096),
                            "replyToPreview" to "Status: ${status.textContent.ifBlank { status.statusType }}".take(180),
                            "deliveryStatus" to "SENT",
                            "deliveredToUids" to listOf(currentUser.userId),
                            "readByUids" to listOf(currentUser.userId),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    db.collection("chats").document(chatId).update(
                        mapOf(
                            "lastMessageText" to "Replied to status: $clean".take(500),
                            "lastMessageSenderId" to currentUser.userId,
                            "lastMessageAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    notificationsRepository.createNotification(
                        recipientUid = status.userId,
                        senderName = currentUser.displayName,
                        type = "STATUS_REPLY",
                        title = "Status Reply from ${currentUser.displayName}",
                        body = clean,
                        targetId = chatId
                    )
                    Result.success(Unit)
                } catch (e: Exception) {
                    handleFirestoreError(e, OperationType.CREATE, msgRef.path)
                    Result.failure(e)
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    private fun resolveVisibleUids(
        uid: String,
        privacy: StatusPrivacy,
        contactUids: List<String>
    ): List<String> {
        return when (privacy) {
            StatusPrivacy.ONLY_ME -> listOf(uid)
            StatusPrivacy.CONTACTS -> (contactUids + uid).distinct().take(100)
            StatusPrivacy.EVERYONE -> (contactUids + uid).distinct().take(100)
        }
    }
}
