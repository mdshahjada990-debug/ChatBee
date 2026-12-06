package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class DirectoryProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val handle: String = "",
    val bio: String = "",
    val avatarData: String = "",
    val coverPhotoData: String = "",
    val followingUids: List<String> = emptyList(),
    val lastSeenHiddenFromUids: List<String> = emptyList(),
    val publicKey: String = "",
    val onlineStatus: String = "offline",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val twoFactorEnabled: Boolean = false,
    val twoFactorPinHash: String? = null,
    val biometricLockEnabled: Boolean = false,
    val screenshotProtectionEnabled: Boolean = false,
    val blockedUids: List<String> = emptyList(),
    val defaultDisappearingSeconds: Long = 0L,
    val notificationEnabled: Boolean = true,
    val readReceiptsEnabled: Boolean = true,
    val energySaverEnabled: Boolean = true,
    val themeMode: String = "amoled",
    val languageCode: String = "en",
    val phoneNumber: String? = null,
    val uniqueId: String? = null,
    val registrationComplete: Boolean = false,
    val encryptedKeyBackup: String? = null,
    @ServerTimestamp val lastBackupAt: Timestamp? = null,
    val backupMessageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PhoneRegistration(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val uniqueId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HandleRegistration(
    @DocumentId val id: String = "",
    val userId: String = "",
    val handle: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LinkedDevice(
    @DocumentId val id: String = "",
    val deviceName: String = "",
    val platform: String = "",
    val activeStatus: String = "active",
    @ServerTimestamp val lastActiveAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudBackup(
    @DocumentId val id: String = "",
    val deviceName: String = "",
    val chatCount: Long = 0L,
    val messageCount: Long = 0L,
    val encryptedPayload: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val chatType: String = "direct",
    val title: String = "",
    val avatarData: String = "",
    val memberUids: List<String> = emptyList(),
    val adminUids: List<String> = emptyList(),
    val createdBy: String = "",
    val lastMessageCipher: String = "",
    val lastMessageIv: String = "",
    val lastMessageSenderId: String = "",
    val lastMessageSenderKey: String = "",
    val lastMessageType: String = "text",
    @ServerTimestamp val lastMessageAt: Timestamp? = null,
    val readByUids: List<String> = emptyList(),
    val typingUids: List<String> = emptyList(),
    val wrappedGroupKeys: Map<String, String>? = null,
    val disappearingSeconds: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val memberUids: List<String> = emptyList(),
    val messageType: String = "text",
    val ciphertext: String = "",
    val iv: String = "",
    val encryptionAlgo: String = "ECDH-P256-AES256-GCM",
    val senderPublicKey: String = "",
    val mediaData: String? = null,
    val mediaName: String? = null,
    val mediaMime: String? = null,
    val mediaSizeBytes: Long = 0L,
    val hasChunkedPayload: Boolean = false,
    val totalChunks: Int = 0,
    val deliveredToUids: List<String> = emptyList(),
    val readByUids: List<String> = emptyList(),
    val replyToMessageId: String? = null,
    val forwardedFrom: String? = null,
    val isEdited: Boolean = false,
    val editedAt: Timestamp? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Timestamp? = null,
    val reactions: Map<String, String> = emptyMap(),
    val expiresAt: Timestamp? = null,
    val locationLat: Double? = null,
    val locationLng: Double? = null,
    val locationLabel: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaChunk(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val ciphertext: String = "",
    val iv: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatar: String = "",
    val calleeId: String = "",
    val calleeName: String = "",
    val memberUids: List<String> = emptyList(),
    val callType: String = "voice",
    val status: String = "ringing",
    val offerSdp: String? = null,
    val answerSdp: String? = null,
    val deletedByUids: List<String> = emptyList(),
    val isGroupCall: Boolean = false,
    val participantUids: List<String> = emptyList(),
    val isScreenSharing: Boolean = false,
    val screenSharingUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class IceCandidateRecord(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val memberUids: List<String> = emptyList(),
    val sdpMid: String = "",
    val sdpMLineIndex: Int = 0,
    val candidate: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GroupCallSignal(
    @DocumentId val id: String = "",
    val fromUid: String = "",
    val toUid: String = "",
    val memberUids: List<String> = emptyList(),
    val signalType: String = "offer",
    val payload: String = "",
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusStory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val authorAvatar: String = "",
    val statusType: String = "text",
    val textContent: String = "",
    val bgColorHex: String = "#1D4ED8",
    val mediaData: String? = null,
    val mediaName: String? = null,
    val privacyMode: String = "all",
    val allowedUids: List<String> = emptyList(),
    val excludedUids: List<String> = emptyList(),
    val likedByUids: List<String> = emptyList(),
    val expiresAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StatusComment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BroadcastChannel(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val avatarData: String = "",
    val ownerId: String = "",
    val ownerName: String = "",
    val followerUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelPost(
    @DocumentId val id: String = "",
    val channelId: String = "",
    val authorId: String = "",
    val text: String = "",
    val mediaData: String? = null,
    val reactions: Map<String, String> = emptyMap(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Community(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String = "",
    val category: String = "General",
    val ownerId: String = "",
    val ownerName: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CommunityTopic(
    @DocumentId val id: String = "",
    val communityId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val title: String = "",
    val body: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultItem(
    @DocumentId val id: String = "",
    val title: String = "",
    val itemType: String = "file",
    val mimeType: String = "application/octet-stream",
    val sizeBytes: Long = 0L,
    val ciphertext: String = "",
    val iv: String = "",
    val hasChunkedPayload: Boolean = false,
    val totalChunks: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultChunk(
    @DocumentId val id: String = "",
    val chunkIndex: Int = 0,
    val totalChunks: Int = 0,
    val ciphertext: String = "",
    val iv: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ScheduledMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val recipientName: String = "",
    val encryptedPayload: String = "",
    val iv: String = "",
    val scheduledFor: Timestamp? = null,
    val status: String = "pending",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PayLedgerEntry(
    @DocumentId val id: String = "",
    val counterpartyUid: String = "",
    val counterpartyName: String = "",
    val amountBdt: Double = 0.0,
    val direction: String = "request_out",
    val status: String = "pending",
    val note: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SafetyReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetUserId: String = "",
    val reason: String = "",
    val details: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
