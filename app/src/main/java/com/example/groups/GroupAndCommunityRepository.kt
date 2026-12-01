package com.example.groups

import com.example.firebase.ChatType
import com.example.firebase.Community
import com.example.firebase.FirebaseModule
import com.example.firebase.Group
import com.example.firebase.OperationType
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

class GroupAndCommunityRepository(
    private val db: FirebaseFirestore = FirebaseModule.firestore,
    private val notificationsRepository: NotificationsRepository = NotificationsRepository(db)
) {
    private val auth = FirebaseModule.auth

    fun observeGroups(uid: String): Flow<List<Group>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("groups")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Group::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "groups")
                    }
                    throw error
                }
        )
    }

    fun observeCommunities(uid: String): Flow<List<Community>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("communities")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, "communities")
                    }
                    throw error
                }
        )
    }

    suspend fun createGroup(
        name: String,
        description: String,
        memberUids: List<String>,
        creatorName: String,
        communityId: String = ""
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim().take(100)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Group name required"))

        val members = (memberUids + uid).distinct().take(100)
        val groupRef = db.collection("groups").document()
        val chatRef = db.collection("chats").document(groupRef.id)
        return try {
            val chatPayload = mutableMapOf<String, Any?>(
                "chatType" to ChatType.GROUP.name,
                "title" to cleanName,
                "participantUids" to members,
                "groupId" to groupRef.id,
                "lastMessageText" to "Group created by $creatorName",
                "typingUids" to emptyList<String>(),
                "disappearAfterSeconds" to 0L,
                "createdBy" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            chatRef.set(chatPayload as Map<String, Any>).await()

            val groupPayload = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "description" to description.trim().take(500),
                "creatorId" to uid,
                "adminUids" to listOf(uid),
                "memberUids" to members,
                "communityId" to communityId.takeIf { it.isNotBlank() },
                "announcementOnly" to false,
                "chatId" to chatRef.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            @Suppress("UNCHECKED_CAST")
            groupRef.set(groupPayload as Map<String, Any>).await()

            if (communityId.isNotBlank()) {
                db.collection("communities").document(communityId).update(
                    mapOf(
                        "groupIds" to FieldValue.arrayUnion(groupRef.id),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            members.filter { it != uid }.forEach { memberUid ->
                notificationsRepository.createNotification(
                    recipientUid = memberUid,
                    senderName = creatorName,
                    type = "GROUP_INVITE",
                    title = "Added to $cleanName",
                    body = "$creatorName added you to the group $cleanName",
                    targetId = chatRef.id
                )
            }
            Result.success(chatRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, groupRef.path)
            Result.failure(e)
        }
    }

    suspend fun createCommunity(
        name: String,
        description: String,
        creatorName: String,
        initialMemberUids: List<String> = emptyList()
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanName = name.trim().take(100)
        if (cleanName.isBlank()) return Result.failure(IllegalArgumentException("Community name required"))

        val members = (initialMemberUids + uid).distinct().take(100)
        val commRef = db.collection("communities").document()
        val announcementChatId = "ann_${commRef.id}"
        return try {
            db.collection("chats").document(announcementChatId).set(
                mapOf(
                    "chatType" to ChatType.ANNOUNCEMENT.name,
                    "title" to "$cleanName Announcements",
                    "participantUids" to members,
                    "lastMessageText" to "Welcome to $cleanName community announcements",
                    "typingUids" to emptyList<String>(),
                    "disappearAfterSeconds" to 0L,
                    "createdBy" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            commRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim().take(500),
                    "creatorId" to uid,
                    "adminUids" to listOf(uid),
                    "memberUids" to members,
                    "groupIds" to emptyList<String>(),
                    "announcementChatId" to announcementChatId,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(commRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, commRef.path)
            Result.failure(e)
        }
    }

    suspend fun addGroupToCommunity(communityId: String, group: Group): Result<Unit> {
        val commRef = db.collection("communities").document(communityId)
        return try {
            commRef.update(
                mapOf(
                    "groupIds" to FieldValue.arrayUnion(group.id),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            db.collection("groups").document(group.id).update(
                mapOf(
                    "communityId" to communityId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, commRef.path)
            Result.failure(e)
        }
    }

    suspend fun toggleGroupAdmin(group: Group, targetUid: String, makeAdmin: Boolean): Result<Unit> {
        val docRef = db.collection("groups").document(group.id)
        return try {
            val op = if (makeAdmin) FieldValue.arrayUnion(targetUid) else FieldValue.arrayRemove(targetUid)
            docRef.update(
                mapOf(
                    "adminUids" to op,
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

    suspend fun toggleAnnouncementOnly(group: Group): Result<Unit> {
        val docRef = db.collection("groups").document(group.id)
        return try {
            docRef.update(
                mapOf(
                    "announcementOnly" to !group.announcementOnly,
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
}
