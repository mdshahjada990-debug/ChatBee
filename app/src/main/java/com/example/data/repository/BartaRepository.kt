package com.example.data.repository

import android.content.Context
import android.net.Uri
import android.os.Build
import com.example.R
import com.example.crypto.CryptoManager
import com.example.crypto.IdentityKeyPair
import com.example.data.local.LocalPreferences
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.CloudBackup
import com.example.data.model.Conversation
import com.example.data.model.DirectoryProfile
import com.example.data.model.IceCandidateRecord
import com.example.data.model.LinkedDevice
import com.example.data.model.MediaChunk
import com.example.data.model.UserAccount
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

class BartaRepository(
    private val db: FirebaseFirestore,
    private val localPreferences: LocalPreferences,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreProvider.getDatabase(context.applicationContext),
        localPreferences = LocalPreferences(context.applicationContext)
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        }
        return uid
    }

    private fun <T> Flow<T>.logFirestoreErrors(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val exceptionToLog = firestoreError ?: (error as? Exception)
            if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(exceptionToLog, op, path)
            }
            throw error
        }

    // --- Real-Time Streams ---

    fun observeDirectory(uid: String): Flow<List<DirectoryProfile>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "directory"
        emitAll(
            db.collection(path)
                .snapshots()
                .map { snap ->
                    snap.toObjects(DirectoryProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.displayName.lowercase() }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        if (uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(UserAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(OperationType.GET, path, uid)
        )
    }

    fun observeLinkedDevices(uid: String): Flow<List<LinkedDevice>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LinkedDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActiveAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeBackups(uid: String): Flow<List<CloudBackup>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "users/$uid/backups"
        emitAll(
            db.collection("users").document(uid).collection("backups")
                .snapshots()
                .map { snap ->
                    snap.toObjects(CloudBackup::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeConversations(uid: String): Flow<List<Conversation>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "conversations"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastMessageAt ?: it.updatedAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeMessages(chatId: String, uid: String): Flow<List<ChatMessage>> = flow {
        if (uid.isBlank() || chatId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "conversations/$chatId/messages"
        emitAll(
            db.collection("conversations").document(chatId).collection("messages")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(Long.MAX_VALUE / 2, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    fun observeCalls(uid: String): Flow<List<CallSession>> = flow {
        if (uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "calls"
        emitAll(
            db.collection(path)
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    // --- Provisioning & Multi-Device Key Sync ---

    suspend fun ensureUserProvisioned(): Result<Pair<String, IdentityKeyPair>> {
        return try {
            val user = auth.currentUser ?: error("User not authenticated")
            val uid = user.uid
            val deviceId = localPreferences.getOrCreateDeviceId()

            val userRef = db.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val dirRef = db.collection("directory").document(uid)
            val dirSnap = dirRef.get().await()

            var keyPair = localPreferences.getIdentityKeyPair(uid)
            val remoteBackup = userSnap.getString("encryptedKeyBackup")
            if (keyPair == null && !remoteBackup.isNullOrBlank()) {
                keyPair = CryptoManager.unwrapPrivateKeyFromMultiDeviceSync(remoteBackup, uid)
                if (keyPair != null) {
                    localPreferences.saveIdentityKeyPair(uid, keyPair)
                }
            }
            if (keyPair == null) {
                keyPair = CryptoManager.generateIdentityKeyPair()
                localPreferences.saveIdentityKeyPair(uid, keyPair)
            }

            val wrappedKeyBackup = CryptoManager.wrapPrivateKeyForMultiDeviceSync(keyPair, uid)

            if (!userSnap.exists()) {
                val userPayload = mapOf(
                    "userId" to uid,
                    "email" to (user.email ?: "").take(120),
                    "twoFactorEnabled" to false,
                    "notificationEnabled" to true,
                    "readReceiptsEnabled" to true,
                    "energySaverEnabled" to true,
                    "themeMode" to "amoled",
                    "languageCode" to "en",
                    "registrationComplete" to false,
                    "encryptedKeyBackup" to wrappedKeyBackup,
                    "backupMessageCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(userPayload).await()
            } else if (remoteBackup.isNullOrBlank()) {
                userRef.update(
                    mapOf(
                        "encryptedKeyBackup" to wrappedKeyBackup,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val rawName = (user.displayName?.takeIf { it.isNotBlank() } ?: user.email?.substringBefore("@") ?: "Barta User").take(60)
            val handle = rawName.lowercase().replace(Regex("[^a-z0-9_]"), "_").take(30).ifBlank { "user_${uid.take(6)}" }
            val photoUrl = (user.photoUrl?.toString() ?: "").take(150000)

            if (!dirSnap.exists()) {
                val dirPayload = mapOf(
                    "userId" to uid,
                    "displayName" to rawName,
                    "handle" to handle,
                    "bio" to "Encrypted on Barta",
                    "avatarData" to photoUrl,
                    "publicKey" to keyPair.publicKeyBase64,
                    "onlineStatus" to "online",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                dirRef.set(dirPayload).await()
            } else {
                dirRef.update(
                    mapOf(
                        "publicKey" to keyPair.publicKeyBase64,
                        "onlineStatus" to "online",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // Register / heartbeat current device
            val devRef = userRef.collection("devices").document(deviceId)
            val devSnap = devRef.get().await()
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80).ifBlank { "Android Device" }
            val platform = "Android ${Build.VERSION.RELEASE}".take(60)
            if (!devSnap.exists()) {
                devRef.set(
                    mapOf(
                        "deviceName" to deviceName,
                        "platform" to platform,
                        "activeStatus" to "active",
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                devRef.update(
                    mapOf(
                        "deviceName" to deviceName,
                        "platform" to platform,
                        "activeStatus" to "active",
                        "lastActiveAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(deviceId to keyPair)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    suspend fun updateOnlineStatus(online: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return try {
            db.collection("directory").document(uid).update(
                mapOf(
                    "onlineStatus" to if (online) "online" else "offline",
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateProfile(displayName: String, bio: String, avatarData: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name cannot be empty" }
            val cleanBio = bio.trim().take(160)
            val cleanAvatar = avatarData.take(150000)
            db.collection("directory").document(uid).update(
                mapOf(
                    "displayName" to cleanName,
                    "bio" to cleanBio,
                    "avatarData" to cleanAvatar,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "directory/$uid")
            Result.failure(e)
        }
    }

    suspend fun updateUserSettings(
        notificationEnabled: Boolean,
        readReceiptsEnabled: Boolean,
        energySaverEnabled: Boolean,
        themeMode: String,
        languageCode: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            localPreferences.saveThemeMode(themeMode)
            localPreferences.saveEnergySaver(energySaverEnabled)
            localPreferences.saveLanguageCode(languageCode)
            db.collection("users").document(uid).update(
                mapOf(
                    "notificationEnabled" to notificationEnabled,
                    "readReceiptsEnabled" to readReceiptsEnabled,
                    "energySaverEnabled" to energySaverEnabled,
                    "themeMode" to themeMode,
                    "languageCode" to languageCode,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun setTwoFactorPin(pin: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            require(pin.length in 4..6 && pin.all { it.isDigit() }) { "PIN must be 4 to 6 digits" }
            val hash = CryptoManager.hashTwoFactorPin(pin, uid)
            db.collection("users").document(uid).update(
                mapOf(
                    "twoFactorEnabled" to true,
                    "twoFactorPinHash" to hash,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun disableTwoFactor(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).update(
                mapOf(
                    "twoFactorEnabled" to false,
                    "twoFactorPinHash" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun revokeDevice(deviceId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).collection("devices").document(deviceId).update(
                mapOf(
                    "activeStatus" to "revoked",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/devices/$deviceId")
            Result.failure(e)
        }
    }

    // --- Conversations (1-on-1 & Group) ---

    suspend fun createOrGetDirectChat(
        myProfile: DirectoryProfile,
        peerProfile: DirectoryProfile
    ): Result<String> {
        return try {
            val uid = requireUserId()
            require(peerProfile.userId.isNotBlank() && peerProfile.userId != uid)
            val sortedUids = listOf(uid, peerProfile.userId).sorted()
            val chatId = "dm_${sortedUids[0].take(20)}_${sortedUids[1].take(20)}"
            val docRef = db.collection("conversations").document(chatId)
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val payload = mapOf(
                    "chatType" to "direct",
                    "title" to "",
                    "avatarData" to "",
                    "memberUids" to sortedUids,
                    "adminUids" to sortedUids,
                    "createdBy" to uid,
                    "lastMessageCipher" to "",
                    "lastMessageIv" to "",
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderKey" to myProfile.publicKey.take(512),
                    "lastMessageType" to "system",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "readByUids" to listOf(uid),
                    "typingUids" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    private suspend fun ensureConversationExists(
        conversation: Conversation,
        uid: String,
        myPublicKey: String
    ) {
        if (conversation.createdAt != null) return
        val docRef = db.collection("conversations").document(conversation.id)
        val snap = docRef.get().await()
        if (!snap.exists()) {
            val members = (conversation.memberUids + uid).distinct().take(50)
            val admins = if (conversation.chatType == "direct") members else listOf(uid)
            docRef.set(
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
                    "lastMessageSenderKey" to myPublicKey.take(512),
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

    suspend fun createGroupChat(
        title: String,
        myProfile: DirectoryProfile,
        myKeyPair: IdentityKeyPair,
        selectedMembers: List<DirectoryProfile>
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim().take(80)
            require(cleanTitle.isNotEmpty()) { "Group name required" }
            val allMembers = (listOf(myProfile) + selectedMembers).distinctBy { it.userId }.take(50)
            val memberUids = allMembers.map { it.userId }
            val groupAesKey = CryptoManager.generateSymmetricAesKeyBase64()
            val wrappedKeys = mutableMapOf<String, String>()
            for (member in allMembers) {
                if (member.publicKey.isNotBlank()) {
                    wrappedKeys[member.userId] = CryptoManager.wrapGroupKeyForMember(
                        groupKeyBase64 = groupAesKey,
                        senderPrivateKeyBase64 = myKeyPair.privateKeyBase64,
                        memberPublicKeyBase64 = member.publicKey
                    )
                }
            }

            val encryptedInit = CryptoManager.encryptGroupMessage("Group \"$cleanTitle\" created", groupAesKey)
            val docRef = db.collection("conversations").document()
            val payload = mapOf(
                "chatType" to "group",
                "title" to cleanTitle,
                "avatarData" to "",
                "memberUids" to memberUids,
                "adminUids" to listOf(uid),
                "createdBy" to uid,
                "lastMessageCipher" to encryptedInit.ciphertext,
                "lastMessageIv" to encryptedInit.iv,
                "lastMessageSenderId" to uid,
                "lastMessageSenderKey" to myKeyPair.publicKeyBase64,
                "lastMessageType" to "system",
                "lastMessageAt" to FieldValue.serverTimestamp(),
                "readByUids" to listOf(uid),
                "typingUids" to emptyList<String>(),
                "wrappedGroupKeys" to wrappedKeys,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "conversations")
            Result.failure(e)
        }
    }

    // --- Sending & Reading Encrypted Messages ---

    suspend fun sendMessage(
        conversation: Conversation,
        senderName: String,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        plaintext: String,
        messageType: String = "text",
        mediaData: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaSizeBytes: Long = 0L,
        replyToMessageId: String? = null
    ): Result<Unit> {
        val chatId = conversation.id
        var docPath = "conversations/$chatId/messages"
        return try {
            val uid = requireUserId()
            require(chatId.isNotBlank())
            ensureConversationExists(conversation, uid, myKeyPair.publicKeyBase64)
            val safeMemberUids = (conversation.memberUids + uid).distinct().take(50)
            val encrypted = if (conversation.chatType == "group" && !groupKeyBase64.isNullOrBlank()) {
                CryptoManager.encryptGroupMessage(plaintext, groupKeyBase64)
            } else if (!peerPublicKey.isNullOrBlank()) {
                CryptoManager.encryptDirectMessage(plaintext, myKeyPair.privateKeyBase64, peerPublicKey)
            } else {
                // Self-note or fallback using self public key
                CryptoManager.encryptDirectMessage(plaintext, myKeyPair.privateKeyBase64, myKeyPair.publicKeyBase64)
            }

            val msgRef = db.collection("conversations").document(chatId).collection("messages").document()
            docPath = msgRef.path
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to senderName.take(60).ifBlank { "User" },
                "memberUids" to safeMemberUids,
                "messageType" to messageType,
                "ciphertext" to encrypted.ciphertext.take(16000),
                "iv" to encrypted.iv.take(64),
                "encryptionAlgo" to encrypted.algorithm,
                "senderPublicKey" to myKeyPair.publicKeyBase64.take(512),
                "mediaData" to mediaData?.take(450000),
                "mediaName" to mediaName?.take(120),
                "mediaMime" to mediaMime?.take(80),
                "mediaSizeBytes" to mediaSizeBytes.coerceIn(0L, 2147483648L),
                "hasChunkedPayload" to false,
                "totalChunks" to 0,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "replyToMessageId" to replyToMessageId?.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            // Update conversation summary & read receipts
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
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendChunkedUriMessage(
        context: Context,
        conversation: Conversation,
        senderName: String,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        uri: Uri,
        messageType: String,
        previewText: String,
        thumbnailBase64: String?,
        fileName: String,
        mimeType: String,
        knownSizeBytes: Long,
        replyToMessageId: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val chatId = conversation.id
        var docPath = "conversations/$chatId/messages"
        return try {
            val uid = requireUserId()
            require(chatId.isNotBlank())
            ensureConversationExists(conversation, uid, myKeyPair.publicKeyBase64)
            val safeMemberUids = (conversation.memberUids + uid).distinct().take(50)
            val aesKey = CryptoManager.resolveConversationAesKey(
                isGroup = conversation.chatType == "group",
                myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
                myPublicKeyBase64 = myKeyPair.publicKeyBase64,
                peerPublicKeyBase64 = peerPublicKey,
                groupKeyBase64 = groupKeyBase64
            )
            val encryptedPreview = CryptoManager.encryptWithAesKey(
                previewText,
                aesKey,
                if (conversation.chatType == "group") "GROUP-AES256-GCM" else "ECDH-P256-AES256-GCM"
            )

            val msgRef = db.collection("conversations").document(chatId).collection("messages").document()
            docPath = msgRef.path
            val estimatedChunks = if (knownSizeBytes > 0L) {
                ((knownSizeBytes + CHUNK_RAW_BYTES - 1L) / CHUNK_RAW_BYTES).toInt().coerceIn(1, 20000)
            } else 1

            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to senderName.take(60).ifBlank { "User" },
                "memberUids" to safeMemberUids,
                "messageType" to messageType,
                "ciphertext" to encryptedPreview.ciphertext.take(16000),
                "iv" to encryptedPreview.iv.take(64),
                "encryptionAlgo" to encryptedPreview.algorithm,
                "senderPublicKey" to myKeyPair.publicKeyBase64.take(512),
                "mediaData" to thumbnailBase64?.take(450000),
                "mediaName" to fileName.take(120),
                "mediaMime" to mimeType.take(80),
                "mediaSizeBytes" to knownSizeBytes.coerceIn(0L, 2147483648L),
                "hasChunkedPayload" to true,
                "totalChunks" to estimatedChunks,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "replyToMessageId" to replyToMessageId?.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            msgRef.set(msgPayload).await()

            var uploadedChunks = 0
            var totalReadBytes = 0L
            withContext(Dispatchers.IO) {
                val stream = try {
                    context.contentResolver.openInputStream(uri)
                } catch (sec: SecurityException) {
                    throw IllegalStateException("File read permission denied. Please pick the file again.", sec)
                } ?: error("Could not read selected file stream")
                stream.use { input ->
                    val buffer = ByteArray(CHUNK_RAW_BYTES)
                    var index = 0
                    while (true) {
                        val bytesRead = readChunkFull(input, buffer)
                        if (bytesRead <= 0) break
                        totalReadBytes += bytesRead
                        val (cipherChunk, ivChunk) = CryptoManager.encryptBytesWithAesKey(
                            plainBytes = buffer,
                            length = bytesRead,
                            aesKey = aesKey
                        )
                        val chunkId = "chunk_%05d".format(index)
                        msgRef.collection("chunks").document(chunkId).set(
                            mapOf(
                                "senderId" to uid,
                                "memberUids" to safeMemberUids,
                                "chunkIndex" to index,
                                "totalChunks" to maxOf(estimatedChunks, index + 1),
                                "ciphertext" to cipherChunk,
                                "iv" to ivChunk,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        index++
                        uploadedChunks = index
                        val denom = if (knownSizeBytes > 0L) knownSizeBytes.toFloat() else (index * CHUNK_RAW_BYTES).toFloat()
                        onProgress((totalReadBytes.toFloat() / denom).coerceIn(0.05f, 0.98f))
                    }
                }
            }

            if (uploadedChunks != estimatedChunks && uploadedChunks > 0) {
                msgRef.update(
                    mapOf(
                        "totalChunks" to uploadedChunks,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("conversations").document(chatId).update(
                mapOf(
                    "lastMessageCipher" to encryptedPreview.ciphertext.take(4000),
                    "lastMessageIv" to encryptedPreview.iv.take(64),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderKey" to myKeyPair.publicKeyBase64,
                    "lastMessageType" to messageType,
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "readByUids" to listOf(uid),
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            onProgress(1f)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun sendChunkedLargeTextMessage(
        conversation: Conversation,
        senderName: String,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        plaintext: String,
        replyToMessageId: String? = null,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> {
        val chatId = conversation.id
        var docPath = "conversations/$chatId/messages"
        return try {
            val uid = requireUserId()
            require(chatId.isNotBlank())
            ensureConversationExists(conversation, uid, myKeyPair.publicKeyBase64)
            val safeMemberUids = (conversation.memberUids + uid).distinct().take(50)
            val aesKey = CryptoManager.resolveConversationAesKey(
                isGroup = conversation.chatType == "group",
                myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
                myPublicKeyBase64 = myKeyPair.publicKeyBase64,
                peerPublicKeyBase64 = peerPublicKey,
                groupKeyBase64 = groupKeyBase64
            )
            val allBytes = plaintext.toByteArray(Charsets.UTF_8)
            val previewSnippet = plaintext.take(280) + "…"
            val encryptedPreview = CryptoManager.encryptWithAesKey(
                previewSnippet,
                aesKey,
                if (conversation.chatType == "group") "GROUP-AES256-GCM" else "ECDH-P256-AES256-GCM"
            )
            val totalChunks = ((allBytes.size + CHUNK_RAW_BYTES - 1) / CHUNK_RAW_BYTES).coerceAtLeast(1)

            val msgRef = db.collection("conversations").document(chatId).collection("messages").document()
            docPath = msgRef.path
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to senderName.take(60).ifBlank { "User" },
                "memberUids" to safeMemberUids,
                "messageType" to "text",
                "ciphertext" to encryptedPreview.ciphertext.take(16000),
                "iv" to encryptedPreview.iv.take(64),
                "encryptionAlgo" to encryptedPreview.algorithm,
                "senderPublicKey" to myKeyPair.publicKeyBase64.take(512),
                "mediaName" to "long_message.txt",
                "mediaMime" to "text/plain",
                "mediaSizeBytes" to allBytes.size.toLong(),
                "hasChunkedPayload" to true,
                "totalChunks" to totalChunks,
                "deliveredToUids" to listOf(uid),
                "readByUids" to listOf(uid),
                "replyToMessageId" to replyToMessageId?.take(128),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            msgRef.set(msgPayload).await()

            var offset = 0
            var index = 0
            while (offset < allBytes.size) {
                val len = minOf(CHUNK_RAW_BYTES, allBytes.size - offset)
                val slice = allBytes.copyOfRange(offset, offset + len)
                val (cipherChunk, ivChunk) = CryptoManager.encryptBytesWithAesKey(slice, len, aesKey)
                val chunkId = "chunk_%05d".format(index)
                msgRef.collection("chunks").document(chunkId).set(
                    mapOf(
                        "senderId" to uid,
                        "memberUids" to safeMemberUids,
                        "chunkIndex" to index,
                        "totalChunks" to totalChunks,
                        "ciphertext" to cipherChunk,
                        "iv" to ivChunk,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                offset += len
                index++
                onProgress(index.toFloat() / totalChunks.toFloat())
            }

            db.collection("conversations").document(chatId).update(
                mapOf(
                    "lastMessageCipher" to encryptedPreview.ciphertext.take(4000),
                    "lastMessageIv" to encryptedPreview.iv.take(64),
                    "lastMessageSenderId" to uid,
                    "lastMessageSenderKey" to myKeyPair.publicKeyBase64,
                    "lastMessageType" to "text",
                    "lastMessageAt" to FieldValue.serverTimestamp(),
                    "readByUids" to listOf(uid),
                    "typingUids" to FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun downloadAndDecryptChunkedToFile(
        context: Context,
        conversation: Conversation,
        message: ChatMessage,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?,
        onProgress: (Float) -> Unit = {}
    ): Result<File> {
        val chatId = conversation.id
        val msgId = message.id
        return try {
            val uid = requireUserId()
            val safeName = (message.mediaName ?: "file_${msgId.take(6)}")
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val downloadsDir = File(context.cacheDir, "barta_downloads").apply { mkdirs() }
            val outFile = File(downloadsDir, "${msgId}_$safeName")
            if (outFile.exists() && outFile.length() > 0L &&
                (message.mediaSizeBytes <= 0L || outFile.length() >= message.mediaSizeBytes)
            ) {
                onProgress(1f)
                return Result.success(outFile)
            }

            val aesKey = CryptoManager.resolveConversationAesKey(
                isGroup = conversation.chatType == "group",
                myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
                myPublicKeyBase64 = myKeyPair.publicKeyBase64,
                peerPublicKeyBase64 = peerPublicKey,
                groupKeyBase64 = groupKeyBase64
            )
            val snap = db.collection("conversations").document(chatId)
                .collection("messages").document(msgId)
                .collection("chunks")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()

            val chunks = snap.toObjects(MediaChunk::class.java).sortedBy { it.chunkIndex }
            require(chunks.isNotEmpty()) { "Encrypted media chunks unavailable yet" }

            withContext(Dispatchers.IO) {
                val tmpFile = File(downloadsDir, "${msgId}_tmp")
                FileOutputStream(tmpFile).use { fos ->
                    chunks.forEachIndexed { idx, chunk ->
                        val plain = CryptoManager.decryptBytesWithAesKey(chunk.ciphertext, chunk.iv, aesKey)
                        fos.write(plain)
                        onProgress((idx + 1).toFloat() / chunks.size.toFloat())
                    }
                }
                if (outFile.exists()) outFile.delete()
                tmpFile.renameTo(outFile)
            }
            Result.success(outFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "conversations/$chatId/messages/$msgId/chunks")
            Result.failure(e)
        }
    }

    suspend fun downloadAndDecryptChunkedText(
        conversation: Conversation,
        message: ChatMessage,
        myKeyPair: IdentityKeyPair,
        peerPublicKey: String?,
        groupKeyBase64: String?
    ): Result<String> {
        val chatId = conversation.id
        val msgId = message.id
        return try {
            val uid = requireUserId()
            val aesKey = CryptoManager.resolveConversationAesKey(
                isGroup = conversation.chatType == "group",
                myPrivateKeyBase64 = myKeyPair.privateKeyBase64,
                myPublicKeyBase64 = myKeyPair.publicKeyBase64,
                peerPublicKeyBase64 = peerPublicKey,
                groupKeyBase64 = groupKeyBase64
            )
            val snap = db.collection("conversations").document(chatId)
                .collection("messages").document(msgId)
                .collection("chunks")
                .whereArrayContains("memberUids", uid)
                .get()
                .await()
            val chunks = snap.toObjects(MediaChunk::class.java).sortedBy { it.chunkIndex }
            require(chunks.isNotEmpty()) { "Text chunks unavailable" }
            val out = ByteArrayOutputStream()
            for (chunk in chunks) {
                out.write(CryptoManager.decryptBytesWithAesKey(chunk.ciphertext, chunk.iv, aesKey))
            }
            Result.success(String(out.toByteArray(), Charsets.UTF_8))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "conversations/$chatId/messages/$msgId/chunks")
            Result.failure(e)
        }
    }

    private fun readChunkFull(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = input.read(buffer, total, buffer.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    private companion object {
        const val CHUNK_RAW_BYTES = 240 * 1024
    }

    suspend fun markConversationRead(
        conversation: Conversation,
        messages: List<ChatMessage>,
        readReceiptsEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (conversation.id.isBlank() || conversation.createdAt == null) return Result.success(Unit)
        return try {
            if (uid !in conversation.readByUids) {
                db.collection("conversations").document(conversation.id).update(
                    mapOf(
                        "readByUids" to FieldValue.arrayUnion(uid),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val unreadMsgs = messages.filter {
                it.id.isNotBlank() && it.senderId != uid &&
                    (uid !in it.deliveredToUids || (readReceiptsEnabled && uid !in it.readByUids))
            }
            for (msg in unreadMsgs.takeLast(25)) {
                val updates = mutableMapOf<String, Any>(
                    "deliveredToUids" to FieldValue.arrayUnion(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (readReceiptsEnabled) {
                    updates["readByUids"] = FieldValue.arrayUnion(uid)
                }
                db.collection("conversations").document(conversation.id)
                    .collection("messages").document(msg.id)
                    .update(updates)
                    .await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.NOT_FOUND) {
                handleFirestoreError(e, OperationType.UPDATE, "conversations/${conversation.id}")
            }
            Result.failure(e)
        }
    }

    suspend fun setTypingStatus(chatId: String, isTyping: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        if (chatId.isBlank()) return Result.success(Unit)
        return try {
            db.collection("conversations").document(chatId).update(
                mapOf(
                    "typingUids" to if (isTyping) FieldValue.arrayUnion(uid) else FieldValue.arrayRemove(uid),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if ((e as? FirebaseFirestoreException)?.code != FirebaseFirestoreException.Code.NOT_FOUND) {
                handleFirestoreError(e, OperationType.UPDATE, "conversations/$chatId")
            }
            Result.failure(e)
        }
    }

    // --- Cloud Backup & Restore ---

    suspend fun createCloudBackup(
        conversations: List<Conversation>,
        totalMessagesCount: Long
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(80).ifBlank { "Android Device" }
            val arr = JSONArray()
            for (conv in conversations.take(100)) {
                arr.put(
                    JSONObject().apply {
                        put("id", conv.id)
                        put("chatType", conv.chatType)
                        put("title", conv.title)
                        put("lastMessageType", conv.lastMessageType)
                    }
                )
            }
            val summaryJson = JSONObject().apply {
                put("chatCount", conversations.size)
                put("messageCount", totalMessagesCount)
                put("chats", arr)
                put("createdAtMs", System.currentTimeMillis())
            }.toString()

            val encryptedBlob = CryptoManager.encryptBackupPayload(summaryJson, uid).take(500000)
            val backupRef = db.collection("users").document(uid).collection("backups").document()
            backupRef.set(
                mapOf(
                    "deviceName" to deviceName,
                    "chatCount" to conversations.size.toLong(),
                    "messageCount" to totalMessagesCount,
                    "encryptedPayload" to encryptedBlob,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "lastBackupAt" to FieldValue.serverTimestamp(),
                    "backupMessageCount" to totalMessagesCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/${auth.currentUser?.uid}/backups")
            Result.failure(e)
        }
    }

    // --- Voice & Video Call Signaling ---

    suspend fun startCall(
        chatId: String,
        callerProfile: DirectoryProfile,
        calleeProfile: DirectoryProfile,
        callType: String
    ): Result<String> {
        return try {
            val uid = requireUserId()
            val callRef = db.collection("calls").document()
            val payload = mapOf(
                "chatId" to chatId.take(128),
                "callerId" to uid,
                "callerName" to callerProfile.displayName.take(60).ifBlank { "Caller" },
                "callerAvatar" to callerProfile.avatarData.take(150000),
                "calleeId" to calleeProfile.userId.take(128),
                "calleeName" to calleeProfile.displayName.take(60).ifBlank { "Contact" },
                "memberUids" to listOf(uid, calleeProfile.userId).distinct(),
                "callType" to if (callType == "video") "video" else "voice",
                "status" to "ringing",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            callRef.set(payload).await()
            Result.success(callRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls")
            Result.failure(e)
        }
    }

    suspend fun updateCallStatus(callId: String, status: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "status" to status,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    fun observeCallSession(callId: String, uid: String): Flow<CallSession?> = flow {
        if (callId.isBlank() || uid.isBlank()) {
            emit(null)
            return@flow
        }
        val path = "calls/$callId"
        emitAll(
            db.collection("calls").document(callId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(CallSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(OperationType.GET, path, uid)
        )
    }

    fun observeIceCandidates(callId: String, uid: String): Flow<List<IceCandidateRecord>> = flow {
        if (callId.isBlank() || uid.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val path = "calls/$callId/candidates"
        emitAll(
            db.collection("calls").document(callId).collection("candidates")
                .whereArrayContains("memberUids", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(IceCandidateRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(OperationType.LIST, path, uid)
        )
    }

    suspend fun publishOfferSdp(callId: String, offerSdp: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("calls").document(callId).update(
                mapOf(
                    "offerSdp" to offerSdp.take(16384),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun publishAnswerSdp(
        callId: String,
        answerSdp: String,
        markConnected: Boolean = true
    ): Result<Unit> {
        return try {
            requireUserId()
            val updates = mutableMapOf<String, Any>(
                "answerSdp" to answerSdp.take(16384),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (markConnected) {
                updates["status"] = "connected"
            }
            db.collection("calls").document(callId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "calls/$callId")
            Result.failure(e)
        }
    }

    suspend fun sendIceCandidate(
        callId: String,
        memberUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val ref = db.collection("calls").document(callId).collection("candidates").document()
            ref.set(
                mapOf(
                    "senderId" to uid,
                    "memberUids" to memberUids.take(50),
                    "sdpMid" to sdpMid.take(64),
                    "sdpMLineIndex" to sdpMLineIndex.coerceIn(0, 32),
                    "candidate" to candidate.take(2048),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "calls/$callId/candidates")
            Result.failure(e)
        }
    }

    // --- Unique Phone Number & Unique Barta ID Registration & Dialer Lookup ---

    fun normalizePhone(countryCode: String, localNumber: String): Pair<String, String> {
        val ccDigits = countryCode.filter { it.isDigit() }
        var numDigits = localNumber.filter { it.isDigit() }
        if (ccDigits == "880" && numDigits.startsWith("0")) {
            numDigits = numDigits.drop(1)
        } else if (numDigits.startsWith("0") && ccDigits.isNotEmpty()) {
            numDigits = numDigits.drop(1)
        }
        val key = (ccDigits + numDigits).take(20)
        return "+$key" to key
    }

    fun normalizeUniqueId(raw: String): String {
        return raw.trim()
            .removePrefix("@")
            .lowercase()
            .replace(Regex("[^a-z0-9_]"), "_")
            .take(30)
    }

    suspend fun checkPhoneAndIdAvailability(
        countryCode: String,
        localNumber: String,
        uniqueIdRaw: String
    ): Result<Pair<Boolean, Boolean>> {
        return try {
            val uid = requireUserId()
            val (_, phoneKey) = normalizePhone(countryCode, localNumber)
            val handleKey = normalizeUniqueId(uniqueIdRaw)
            val phoneAvailable = if (phoneKey.length >= 8) {
                val snap = db.collection("phone_registry").document(phoneKey).get().await()
                !snap.exists() || snap.getString("userId") == uid
            } else false
            val idAvailable = if (handleKey.length >= 3) {
                val snap = db.collection("handle_registry").document(handleKey).get().await()
                !snap.exists() || snap.getString("userId") == uid
            } else false
            Result.success(phoneAvailable to idAvailable)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "phone_registry")
            Result.failure(e)
        }
    }

    suspend fun registerPhoneAndUniqueId(
        displayName: String,
        countryCode: String,
        localNumber: String,
        uniqueIdRaw: String
    ): Result<Unit> {
        return try {
            val uid = requireUserId()
            val cleanName = displayName.trim().take(60)
            require(cleanName.isNotEmpty()) { "Display name is required" }

            val (e164Phone, phoneKey) = normalizePhone(countryCode, localNumber)
            require(phoneKey.length in 8..18) { "Enter a valid phone number" }

            val handleKey = normalizeUniqueId(uniqueIdRaw)
            require(handleKey.length in 3..30) { "Unique ID must be 3-30 characters (a-z, 0-9, _)" }

            val phoneRef = db.collection("phone_registry").document(phoneKey)
            val handleRef = db.collection("handle_registry").document(handleKey)
            val phoneSnap = phoneRef.get().await()
            if (phoneSnap.exists() && phoneSnap.getString("userId") != uid) {
                error("This phone number is already registered to another account.")
            }
            val handleSnap = handleRef.get().await()
            if (handleSnap.exists() && handleSnap.getString("userId") != uid) {
                error("This Unique ID (@$handleKey) is already taken.")
            }

            val batch = db.batch()
            if (!phoneSnap.exists()) {
                batch.set(
                    phoneRef,
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "uniqueId" to handleKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    phoneRef,
                    mapOf(
                        "displayName" to cleanName,
                        "uniqueId" to handleKey,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            if (!handleSnap.exists()) {
                batch.set(
                    handleRef,
                    mapOf(
                        "userId" to uid,
                        "handle" to handleKey,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "phoneNumber" to e164Phone,
                    "uniqueId" to handleKey,
                    "registrationComplete" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("directory").document(uid),
                mapOf(
                    "displayName" to cleanName,
                    "handle" to handleKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "phone_registry")
            Result.failure(e)
        }
    }

    suspend fun lookupContactByPhoneOrId(rawInput: String): Result<DirectoryProfile> {
        return try {
            val uid = requireUserId()
            val trimmed = rawInput.trim()
            require(trimmed.isNotEmpty()) { "Enter a phone number or Unique ID" }

            val hasLetters = trimmed.any { it.isLetter() } || trimmed.startsWith("@")
            var targetUid: String? = null

            if (hasLetters) {
                val handleKey = normalizeUniqueId(trimmed)
                if (handleKey.length >= 3) {
                    val snap = db.collection("handle_registry").document(handleKey).get().await()
                    if (snap.exists()) {
                        targetUid = snap.getString("userId")
                    }
                }
            } else {
                val digits = trimmed.filter { it.isDigit() }
                val candidates = buildList {
                    if (digits.isNotEmpty()) add(digits)
                    // Support dialing local 01XXXXXXXXX Bangladesh format seamlessly
                    if (digits.startsWith("01") && digits.length == 11) {
                        add("88$digits")
                    }
                    if (!digits.startsWith("880") && digits.length == 10 && digits.startsWith("1")) {
                        add("880$digits")
                    }
                }.distinct()

                for (key in candidates) {
                    val snap = db.collection("phone_registry").document(key).get().await()
                    if (snap.exists()) {
                        targetUid = snap.getString("userId")
                        break
                    }
                }
            }

            val resolvedUid = targetUid ?: error("No registered user found for \"$trimmed\".")
            if (resolvedUid == uid) {
                error("You cannot call or chat with your own number.")
            }

            val dirSnap = db.collection("directory").document(resolvedUid).get().await()
            val profile = dirSnap.toObject(
                DirectoryProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: error("User profile unavailable.")

            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "phone_registry")
            Result.failure(e)
        }
    }
}
