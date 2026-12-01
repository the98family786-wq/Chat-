package com.example.firebase

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val username: String = "",
    val displayName: String = "",
    val the98Code: String = "",
    val photoUrl: String = "",
    val about: String = "Hey there! I am using THE98 CHAT.",
    val onlineStatus: String = "ONLINE",
    @ServerTimestamp val lastSeen: Timestamp? = null,
    val showOnlineStatus: Boolean = true,
    val showLastSeen: Boolean = true,
    val fcmToken: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to userId,
            "username" to username,
            "displayName" to displayName,
            "the98Code" to the98Code,
            "photoUrl" to photoUrl,
            "about" to about,
            "onlineStatus" to onlineStatus,
            "lastSeen" to FieldValue.serverTimestamp(),
            "showOnlineStatus" to showOnlineStatus,
            "showLastSeen" to showLastSeen,
            "fcmToken" to fcmToken.ifBlank { null },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class DeviceSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val deviceName: String = "",
    val platform: String = "Android",
    val active: Boolean = true,
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatFolder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val chatIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class ChatType { DIRECT, GROUP, ANNOUNCEMENT }

@Keep
@IgnoreExtraProperties
data class Chat(
    @DocumentId val id: String = "",
    val chatType: String = ChatType.DIRECT.name,
    val title: String = "",
    val photoUrl: String = "",
    val participantUids: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val groupId: String = "",
    val lastMessageText: String = "",
    val lastMessageSenderId: String = "",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val typingUids: List<String> = emptyList(),
    val pinnedMessageId: String = "",
    val disappearAfterSeconds: Long = 0L,
    val unreadCounts: Map<String, Long> = emptyMap(),
    val createdBy: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedTitle(currentUid: String): String {
        if (chatType != ChatType.DIRECT.name && title.isNotBlank()) return title
        val peerEntry = participantNames.entries.firstOrNull { it.key != currentUid }
        return peerEntry?.value?.takeIf { it.isNotBlank() } ?: title.ifBlank { "THE98 Chat" }
    }

    fun peerUid(currentUid: String): String? =
        participantUids.firstOrNull { it != currentUid }
}

enum class MessageType {
    TEXT, IMAGE, VIDEO, DOCUMENT, VOICE, POLL, EVENT, STATUS_REPLY
}

enum class DeliveryStatus {
    SENT, DELIVERED, READ
}

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = MessageType.TEXT.name,
    val text: String = "",
    val mediaUrl: String = "",
    val mediaName: String = "",
    val mediaSizeBytes: Long = 0L,
    val durationSeconds: Long = 0L,
    val replyToMessageId: String = "",
    val replyToPreview: String = "",
    val forwardedFrom: String = "",
    val deliveryStatus: String = DeliveryStatus.SENT.name,
    val deliveredToUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val reactions: Map<String, String> = emptyMap(),
    val starredByUids: List<String> = emptyList(),
    val pinned: Boolean = false,
    val edited: Boolean = false,
    val deletedForEveryone: Boolean = false,
    val pollQuestion: String = "",
    val pollOptions: List<String> = emptyList(),
    val pollVotes: Map<String, String> = emptyMap(),
    val eventTitle: String = "",
    val eventLocation: String = "",
    val eventEpochMillis: Long = 0L,
    val disappearAtEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeType(): MessageType =
        enumValues<MessageType>().firstOrNull { it.name == messageType } ?: MessageType.TEXT

    fun safeDeliveryStatus(): DeliveryStatus =
        enumValues<DeliveryStatus>().firstOrNull { it.name == deliveryStatus } ?: DeliveryStatus.SENT
}

@Keep
@IgnoreExtraProperties
data class Group(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoUrl: String = "",
    val creatorId: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val communityId: String = "",
    val announcementOnly: Boolean = false,
    val chatId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Community(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val photoUrl: String = "",
    val creatorId: String = "",
    val adminUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList(),
    val groupIds: List<String> = emptyList(),
    val announcementChatId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class StatusType { TEXT, IMAGE, VIDEO }
enum class StatusPrivacy { EVERYONE, CONTACTS, ONLY_ME }

@Keep
@IgnoreExtraProperties
data class StatusUpdate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorPhotoUrl: String = "",
    val statusType: String = StatusType.TEXT.name,
    val textContent: String = "",
    val backgroundHex: String = "#0B6E4F",
    val mediaUrl: String = "",
    val privacy: String = StatusPrivacy.EVERYONE.name,
    val visibleToUids: List<String> = emptyList(),
    val viewerUids: List<String> = emptyList(),
    val expiresAtEpochMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMillis in 1..nowMillis
}

enum class CallType { AUDIO, VIDEO }
enum class CallStatus { RINGING, ACTIVE, ENDED, DECLINED, MISSED }

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerPhotoUrl: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val calleePhotoUrl: String = "",
    val participantUids: List<String> = emptyList(),
    val callType: String = CallType.AUDIO.name,
    val status: String = CallStatus.RINGING.name,
    val offerSdp: String = "",
    val answerSdp: String = "",
    val durationSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val participantUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Long = 0L,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class FriendRequestStatus { PENDING, ACCEPTED, DECLINED }

@Keep
@IgnoreExtraProperties
data class FriendRequest(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val fromUsername: String = "",
    val fromPhotoUrl: String = "",
    val toUid: String = "",
    val toName: String = "",
    val toUsername: String = "",
    val participantUids: List<String> = emptyList(),
    val status: String = FriendRequestStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class AppNotificationType {
    PRIVATE_MESSAGE,
    GROUP_MESSAGE,
    INCOMING_CALL,
    MISSED_CALL,
    FRIEND_REQUEST,
    GROUP_INVITE,
    STATUS_REPLY
}

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val recipientUid: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val notificationType: String = AppNotificationType.PRIVATE_MESSAGE.name,
    val title: String = "",
    val body: String = "",
    val targetId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BlockedUser(
    @DocumentId val id: String = "",
    val blockerUid: String = "",
    val blockedUid: String = "",
    val blockedName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val themeMode: String = "SYSTEM",
    val chatWallpaperId: String = "classic_sand",
    val notificationTone: String = "the98_chime",
    val dataSaverEnabled: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = false,
    val defaultDisappearingSeconds: Long = 0L,
    val translationTargetLang: String = "es",
    val favouriteUids: List<String> = emptyList(),
    val archivedChatIds: List<String> = emptyList(),
    val mutedChatIds: List<String> = emptyList(),
    @ServerTimestamp val updatedAt: Timestamp? = null
)
