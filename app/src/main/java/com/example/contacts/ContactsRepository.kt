package com.example.contacts

import com.example.firebase.BlockedUser
import com.example.firebase.Chat
import com.example.firebase.ChatType
import com.example.firebase.FirebaseModule
import com.example.firebase.FriendRequest
import com.example.firebase.FriendRequestStatus
import com.example.firebase.OperationType
import com.example.firebase.UserProfile
import com.example.firebase.handleFirestoreError
import com.example.notifications.NotificationsRepository
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class ContactsRepository(
    private val db: FirebaseFirestore = FirebaseModule.firestore,
    private val notificationsRepository: NotificationsRepository = NotificationsRepository(db)
) {
    private val auth = FirebaseModule.auth

    fun observeDirectoryUsers(currentUid: String): Flow<List<UserProfile>> = flow {
        if (currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users")
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.userId != currentUid }
                        .sortedBy { it.displayName.lowercase(Locale.US) }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "users")
                    }
                    throw error
                }
        )
    }

    fun observeFriendRequests(currentUid: String): Flow<List<FriendRequest>> = flow {
        if (currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("friend_requests")
                .whereArrayContains("participantUids", currentUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(FriendRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "friend_requests")
                    }
                    throw error
                }
        )
    }

    fun observeBlockedUsers(currentUid: String): Flow<List<BlockedUser>> = flow {
        if (currentUid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("blocked_users")
                .whereEqualTo("blockerUid", currentUid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BlockedUser::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == currentUid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "blocked_users")
                    }
                    throw error
                }
        )
    }

    suspend fun searchUsers(query: String, currentUid: String): Result<List<UserProfile>> {
        val clean = query.trim().lowercase(Locale.US).removePrefix("@")
        if (clean.isBlank()) return Result.success(emptyList())
        return try {
            val snap = db.collection("users").limit(100).get().await()
            val matches = snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .filter {
                    it.userId != currentUid && (
                        it.username.lowercase(Locale.US).contains(clean) ||
                            it.displayName.lowercase(Locale.US).contains(clean) ||
                            it.the98Code.lowercase(Locale.US).contains(clean)
                        )
                }
            Result.success(matches)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "users")
            Result.failure(e)
        }
    }

    suspend fun findUserById(uid: String): UserProfile? {
        if (uid.isBlank()) return null
        return try {
            db.collection("users").document(uid).get().await()
                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun findUserByIdOrCode(uidOrCode: String): UserProfile? {
        val clean = uidOrCode.trim()
        if (clean.isBlank()) return null
        if (clean.startsWith("T98-", ignoreCase = true)) {
            return try {
                db.collection("users")
                    .whereEqualTo("the98Code", clean.uppercase(Locale.US))
                    .limit(1)
                    .get()
                    .await()
                    .documents
                    .firstOrNull()
                    ?.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } catch (_: Exception) {
                null
            }
        }
        return findUserById(clean)
    }

    suspend fun sendFriendRequest(fromUser: UserProfile, toUser: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (toUser.userId == uid) return Result.failure(IllegalArgumentException("Cannot add yourself"))
        val requestId = "${uid}_${toUser.userId}"
        val docRef = db.collection("friend_requests").document(requestId)
        return try {
            val payload = mapOf(
                "fromUid" to uid,
                "fromName" to fromUser.displayName.ifBlank { "THE98 User" },
                "fromUsername" to fromUser.username,
                "fromPhotoUrl" to fromUser.photoUrl,
                "toUid" to toUser.userId,
                "toName" to toUser.displayName,
                "toUsername" to toUser.username,
                "participantUids" to listOf(uid, toUser.userId),
                "status" to FriendRequestStatus.PENDING.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            notificationsRepository.createNotification(
                recipientUid = toUser.userId,
                senderName = fromUser.displayName,
                type = "FRIEND_REQUEST",
                title = "Friend Request",
                body = "${fromUser.displayName} (@${fromUser.username}) sent a friend request",
                targetId = requestId
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun respondToFriendRequest(requestId: String, accept: Boolean): Result<Unit> {
        val docRef = db.collection("friend_requests").document(requestId)
        return try {
            val newStatus = if (accept) FriendRequestStatus.ACCEPTED.name else FriendRequestStatus.DECLINED.name
            docRef.update(
                mapOf(
                    "status" to newStatus,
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

    suspend fun blockUser(target: UserProfile): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val blockId = "${uid}_${target.userId}"
        val docRef = db.collection("blocked_users").document(blockId)
        return try {
            docRef.set(
                mapOf(
                    "blockerUid" to uid,
                    "blockedUid" to target.userId,
                    "blockedName" to target.displayName.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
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

    suspend fun unblockUser(blockedUid: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val blockId = "${uid}_${blockedUid}"
        val docRef = db.collection("blocked_users").document(blockId)
        return try {
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleFavourite(currentUid: String, targetUid: String, isCurrentlyFav: Boolean): Result<Unit> {
        val docRef = db.collection("user_settings").document(currentUid)
        return try {
            val op = if (isCurrentlyFav) FieldValue.arrayRemove(targetUid) else FieldValue.arrayUnion(targetUid)
            docRef.update(
                mapOf(
                    "favouriteUids" to op,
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

    suspend fun getOrCreateDirectChat(currentUser: UserProfile, peer: UserProfile): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val pair = listOf(uid, peer.userId).sorted()
        val chatId = "dm_${pair[0]}_${pair[1]}"
        val docRef = db.collection("chats").document(chatId)
        return try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "chatType" to ChatType.DIRECT.name,
                    "title" to peer.displayName.take(100),
                    "photoUrl" to peer.photoUrl,
                    "participantUids" to pair,
                    "participantNames" to mapOf(
                        uid to currentUser.displayName.ifBlank { "THE98 User" },
                        peer.userId to peer.displayName.ifBlank { "THE98 User" }
                    ),
                    "lastMessageText" to "",
                    "typingUids" to emptyList<String>(),
                    "disappearAfterSeconds" to 0L,
                    "unreadCounts" to mapOf(uid to 0L, peer.userId to 0L),
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }
}
