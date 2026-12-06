package com.example.data.repository

import android.content.Context
import com.example.crypto.CryptoManager
import com.example.crypto.IdentityKeyPair
import com.example.data.local.LocalPreferences
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.DirectoryProfile
import com.example.data.model.GroupCallSignal
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Date

class ChatActionsRepository(
    private val db: FirebaseFirestore,
    private val localPreferences: LocalPreferences,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreProvider.getDatabase(context.applicationContext),
        localPreferences = LocalPreferences(context.applicationContext)
    )

    private fun requireUid(): String =
        auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Google Sign-In required.")

    // --- Message Edit, Delete, React, Forward, Location, Disappearing ---

    suspend fun editMessage(
        conversation: Conversation,
        message: ChatMessage,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        newPlaintext: String
    ): Result<Unit> = try {
        val uid = requireUid()
        require(message.senderId == uid) { "Only sender can edit message" }
        val clean = newPlaintext.trim()
        require(clean.isNotEmpty())
        val aesKey = CryptoManager.resolveConversationAesKey(
            isGroup = conversation.chatType == "group",
            myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
            myPublicKeyBase64 = myKeyPair.publicKeyBase64,
            peerPublicKeyBase64 = peerPublicKey,
            groupKeyBase64 = groupKeyBase64
        )
        val enc = CryptoManager.encryptWithAesKey(clean, aesKey, message.encryptionAlgo)
        db.collection("conversations").document(conversation.id)
            .collection("messages").document(message.id).update(
                mapOf(
                    "ciphertext" to enc.ciphertext.take(16000),
                    "iv" to enc.iv.take(64),
                    "hasChunkedPayload" to false,
                    "totalChunks" to 0,
                    "isEdited" to true,
                    "editedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteMessageForEveryone(
        conversation: Conversation,
        message: ChatMessage,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?
    ): Result<Unit> = try {
        val uid = requireUid()
        require(message.senderId == uid) { "Only sender can delete message" }
        val aesKey = CryptoManager.resolveConversationAesKey(
            isGroup = conversation.chatType == "group",
            myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
            myPublicKeyBase64 = myKeyPair.publicKeyBase64,
            peerPublicKeyBase64 = peerPublicKey,
            groupKeyBase64 = groupKeyBase64
        )
        val enc = CryptoManager.encryptWithAesKey("This message was deleted", aesKey, message.encryptionAlgo)
        db.collection("conversations").document(conversation.id)
            .collection("messages").document(message.id).update(
                mapOf(
                    "ciphertext" to enc.ciphertext.take(16000),
                    "iv" to enc.iv.take(64),
                    "isDeleted" to true,
                    "deletedAt" to FieldValue.serverTimestamp(),
                    "mediaData" to "",
                    "hasChunkedPayload" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleMessageReaction(chatId: String, message: ChatMessage, emoji: String): Result<Unit> = try {
        val uid = requireUid()
        val updated = message.reactions.toMutableMap()
        if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
        db.collection("conversations").document(chatId)
            .collection("messages").document(message.id).update(
                mapOf("reactions" to updated, "updatedAt" to FieldValue.serverTimestamp())
            ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun sendEnhancedMessage(
        conversation: Conversation,
        senderName: String,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        plaintext: String,
        messageType: String = "text",
        forwardedFrom: String? = null,
        locationLat: Double? = null,
        locationLng: Double? = null,
        locationLabel: String? = null,
        disappearingSeconds: Long = 0L
    ): Result<Unit> = try {
        val uid = requireUid()
        val chatId = conversation.id
        if (conversation.createdAt == null) {
            val convRef = db.collection("conversations").document(chatId)
            if (!convRef.get().await().exists()) {
                val members = (conversation.memberUids + uid).distinct().take(50)
                val admins = if (conversation.chatType == "direct") members else listOf(uid)
                convRef.set(
                    mapOf(
                        "chatType" to if (conversation.chatType == "group") "group" else "direct",
                        "title" to conversation.title.take(80),
                        "avatarData" to conversation.avatarData.take(150000),
                        "memberUids" to members,
                        "adminUids" to admins,
                        "createdBy" to uid,
                        "lastMessageCipher" to "",
                        "lastMessageIv" to "",
                        "lastMessageSenderId" to uid,
                        "lastMessageSenderKey" to myKeyPair.publicKeyBase64.take(512),
                        "lastMessageType" to "system",
                        "lastMessageAt" to FieldValue.serverTimestamp(),
                        "readByUids" to listOf(uid),
                        "typingUids" to emptyList<String>(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
        val safeMemberUids = (conversation.memberUids + uid).distinct().take(50)
        val aesKey = CryptoManager.resolveConversationAesKey(
            isGroup = conversation.chatType == "group",
            myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
            myPublicKeyBase64 = myKeyPair.publicKeyBase64,
            peerPublicKeyBase64 = peerPublicKey,
            groupKeyBase64 = groupKeyBase64
        )
        val algo = if (conversation.chatType == "group") "GROUP-AES256-GCM" else "ECDH-P256-AES256-GCM"
        val encrypted = CryptoManager.encryptWithAesKey(plaintext, aesKey, algo)
        val msgRef = db.collection("conversations").document(chatId).collection("messages").document()
        val expiresAt = if (disappearingSeconds > 0L) {
            Timestamp(Date(System.currentTimeMillis() + disappearingSeconds * 1000L))
        } else null

        val payload = mapOf(
            "chatId" to chatId,
            "senderId" to uid,
            "senderName" to senderName.take(60).ifBlank { "User" },
            "memberUids" to safeMemberUids,
            "messageType" to messageType,
            "ciphertext" to encrypted.ciphertext.take(16000),
            "iv" to encrypted.iv.take(64),
            "encryptionAlgo" to encrypted.algorithm,
            "senderPublicKey" to myKeyPair.publicKeyBase64.take(512),
            "mediaSizeBytes" to 0L,
            "hasChunkedPayload" to false,
            "totalChunks" to 0,
            "deliveredToUids" to listOf(uid),
            "readByUids" to listOf(uid),
            "forwardedFrom" to forwardedFrom?.take(60),
            "expiresAt" to expiresAt,
            "locationLat" to locationLat,
            "locationLng" to locationLng,
            "locationLabel" to locationLabel?.take(160),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }

        msgRef.set(payload).await()
        db.collection("conversations").document(chatId).update(
            mapOf(
                "lastMessageCipher" to encrypted.ciphertext.take(4000),
                "lastMessageIv" to encrypted.iv.take(64),
                "lastMessageSenderId" to uid,
                "lastMessageSenderKey" to myKeyPair.publicKeyBase64,
                "lastMessageType" to messageType,
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "readByUids" to listOf(uid),
                "typingUids" to FieldValue.arrayRemove(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun setDisappearingTimer(chatId: String, seconds: Long): Result<Unit> = try {
        requireUid()
        db.collection("conversations").document(chatId).update(
            mapOf(
                "disappearingSeconds" to seconds.coerceIn(0L, 2592000L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Call History Delete, Group Calls, & Screen Sharing ---

    suspend fun deleteCallFromHistory(callId: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("calls").document(callId).update(
            mapOf(
                "deletedByUids" to FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun clearAllCallHistory(callIds: List<String>): Result<Unit> = try {
        val uid = requireUid()
        for (id in callIds) {
            if (id.isBlank()) continue
            db.collection("calls").document(id).update(
                mapOf(
                    "deletedByUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun startGroupCall(
        chatId: String,
        callerProfile: DirectoryProfile,
        memberUids: List<String>,
        groupTitle: String,
        callType: String
    ): Result<String> = try {
        val uid = requireUid()
        val ref = db.collection("calls").document()
        val allMembers = (listOf(uid) + memberUids).distinct().take(50)
        val firstCallee = allMembers.firstOrNull { it != uid } ?: uid
        ref.set(
            mapOf(
                "chatId" to chatId.take(128),
                "callerId" to uid,
                "callerName" to callerProfile.displayName.take(60).ifBlank { "Host" },
                "callerAvatar" to callerProfile.avatarData.take(150000),
                "calleeId" to firstCallee,
                "calleeName" to groupTitle.take(60).ifBlank { "Group Call" },
                "memberUids" to allMembers,
                "callType" to if (callType == "video") "video" else "voice",
                "status" to "ringing",
                "isGroupCall" to true,
                "participantUids" to listOf(uid),
                "isScreenSharing" to false,
                "screenSharingUid" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun joinGroupCall(callId: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("calls").document(callId).update(
            mapOf(
                "participantUids" to FieldValue.arrayUnion(uid),
                "status" to "connected",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateScreenShareState(callId: String, sharing: Boolean): Result<Unit> = try {
        val uid = requireUid()
        db.collection("calls").document(callId).update(
            mapOf(
                "isScreenSharing" to sharing,
                "screenSharingUid" to if (sharing) uid else "",
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    fun observeGroupSignals(callId: String, uid: String): Flow<List<GroupCallSignal>> = flow {
        if (callId.isBlank() || uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("calls").document(callId).collection("signals")
                .whereArrayContains("memberUids", uid)
                .snapshots().map { snap ->
                    snap.toObjects(GroupCallSignal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
        )
    }

    suspend fun sendGroupSignal(
        callId: String,
        toUid: String,
        memberUids: List<String>,
        signalType: String,
        payload: String,
        sdpMid: String? = null,
        sdpMLineIndex: Int? = null
    ): Result<Unit> = try {
        val uid = requireUid()
        val doc = mapOf(
            "fromUid" to uid,
            "toUid" to toUid.take(128),
            "memberUids" to memberUids.take(50),
            "signalType" to signalType,
            "payload" to payload.take(16384),
            "sdpMid" to sdpMid?.take(64),
            "sdpMLineIndex" to sdpMLineIndex,
            "createdAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("calls").document(callId).collection("signals").document().set(doc).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Profile Cover, Social Follow, Privacy & Safety ---

    suspend fun updateCoverPhoto(coverData: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("directory").document(uid).update(
            mapOf("coverPhotoData" to coverData.take(180000), "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleFollowUser(targetUid: String, currentlyFollowing: Boolean): Result<Unit> = try {
        val uid = requireUid()
        db.collection("directory").document(uid).update(
            mapOf(
                "followingUids" to if (currentlyFollowing) FieldValue.arrayRemove(targetUid) else FieldValue.arrayUnion(targetUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleHideLastSeenFrom(targetUid: String, currentlyHidden: Boolean): Result<Unit> = try {
        val uid = requireUid()
        db.collection("directory").document(uid).update(
            mapOf(
                "lastSeenHiddenFromUids" to if (currentlyHidden) FieldValue.arrayRemove(targetUid) else FieldValue.arrayUnion(targetUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleBlockUser(targetUid: String, currentlyBlocked: Boolean): Result<Unit> = try {
        val uid = requireUid()
        db.collection("users").document(uid).update(
            mapOf(
                "blockedUids" to if (currentlyBlocked) FieldValue.arrayRemove(targetUid) else FieldValue.arrayUnion(targetUid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun submitReport(targetUserId: String, reason: String, details: String): Result<Unit> = try {
        val uid = requireUid()
        db.collection("reports").document().set(
            mapOf(
                "reporterId" to uid,
                "targetUserId" to targetUserId.take(128),
                "reason" to reason.trim().take(80).ifBlank { "Abuse / Spam" },
                "details" to details.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateBiometricLock(enabled: Boolean): Result<Unit> = try {
        val uid = requireUid()
        localPreferences.saveBiometricLock(enabled)
        db.collection("users").document(uid).update(
            mapOf("biometricLockEnabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateScreenshotProtection(enabled: Boolean): Result<Unit> = try {
        val uid = requireUid()
        localPreferences.saveScreenshotProtection(enabled)
        db.collection("users").document(uid).update(
            mapOf("screenshotProtectionEnabled" to enabled, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }
}
