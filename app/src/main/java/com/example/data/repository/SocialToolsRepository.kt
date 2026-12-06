package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.crypto.CryptoManager
import com.example.data.model.BroadcastChannel
import com.example.data.model.ChannelPost
import com.example.data.model.Community
import com.example.data.model.CommunityTopic
import com.example.data.model.DirectoryProfile
import com.example.data.model.PayLedgerEntry
import com.example.data.model.ScheduledMessage
import com.example.data.model.StatusComment
import com.example.data.model.StatusStory
import com.example.data.model.VaultChunk
import com.example.data.model.VaultItem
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
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Date

class SocialToolsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirestoreProvider.getDatabase(context.applicationContext)
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) throw IllegalStateException("Google Sign-In required.")
        return uid
    }

    private fun <T> Flow<T>.logErrors(op: OperationType, path: String, uid: String): Flow<T> =
        this.catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val ex = firestoreError ?: (error as? Exception)
            if (ex != null && auth.currentUser?.uid == uid) {
                handleFirestoreError(ex, op, path)
            }
            throw error
        }

    // --- 24h Statuses / Stories ---

    fun observeStatuses(uid: String): Flow<List<StatusStory>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("statuses").snapshots().map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(StatusStory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { (it.expiresAt?.toDate()?.time ?: (nowMs + 1000L)) > nowMs }
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "statuses", uid)
        )
    }

    fun observeStatusComments(statusId: String, uid: String): Flow<List<StatusComment>> = flow {
        if (statusId.isBlank() || uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("statuses").document(statusId).collection("comments")
                .snapshots().map { snap ->
                    snap.toObjects(StatusComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }.logErrors(OperationType.LIST, "statuses/$statusId/comments", uid)
        )
    }

    suspend fun postStatus(
        author: DirectoryProfile,
        statusType: String,
        textContent: String,
        bgColorHex: String,
        mediaData: String?,
        mediaName: String?,
        privacyMode: String,
        allowedUids: List<String>,
        excludedUids: List<String>
    ): Result<Unit> = try {
        val uid = requireUserId()
        val expiresAt = Timestamp(Date(System.currentTimeMillis() + 24L * 60L * 60L * 1000L))
        val payload = mapOf(
            "userId" to uid,
            "authorName" to author.displayName.take(60).ifBlank { "ChatBee User" },
            "authorAvatar" to author.avatarData.take(150000),
            "statusType" to statusType,
            "textContent" to textContent.take(500),
            "bgColorHex" to bgColorHex.take(16),
            "mediaData" to mediaData?.take(450000),
            "mediaName" to mediaName?.take(120),
            "privacyMode" to privacyMode,
            "allowedUids" to allowedUids.take(100),
            "excludedUids" to excludedUids.take(100),
            "likedByUids" to emptyList<String>(),
            "expiresAt" to expiresAt,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("statuses").document().set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        handleFirestoreError(e, OperationType.CREATE, "statuses")
        Result.failure(e)
    }

    suspend fun toggleStatusLike(status: StatusStory): Result<Unit> = try {
        val uid = requireUserId()
        val liked = uid in status.likedByUids
        db.collection("statuses").document(status.id).update(
            mapOf(
                "likedByUids" to if (liked) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun addStatusComment(statusId: String, authorName: String, text: String): Result<Unit> = try {
        val uid = requireUserId()
        val clean = text.trim().take(300)
        require(clean.isNotEmpty()) { "Comment cannot be empty" }
        db.collection("statuses").document(statusId).collection("comments").document().set(
            mapOf(
                "userId" to uid,
                "authorName" to authorName.take(60).ifBlank { "User" },
                "text" to clean,
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteStatus(statusId: String): Result<Unit> = try {
        requireUserId()
        db.collection("statuses").document(statusId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Public Broadcast Channels ---

    fun observeChannels(uid: String): Flow<List<BroadcastChannel>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("channels").snapshots().map { snap ->
                snap.toObjects(BroadcastChannel::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "channels", uid)
        )
    }

    fun observeChannelPosts(channelId: String, uid: String): Flow<List<ChannelPost>> = flow {
        if (channelId.isBlank() || uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("channels").document(channelId).collection("posts").snapshots().map { snap ->
                snap.toObjects(ChannelPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "channels/$channelId/posts", uid)
        )
    }

    suspend fun createChannel(owner: DirectoryProfile, name: String, description: String): Result<String> = try {
        val uid = requireUserId()
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Channel name required" }
        val ref = db.collection("channels").document()
        ref.set(
            mapOf(
                "name" to cleanName,
                "description" to description.trim().take(240),
                "avatarData" to "",
                "ownerId" to uid,
                "ownerName" to owner.displayName.take(60).ifBlank { "Creator" },
                "followerUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleFollowChannel(channel: BroadcastChannel): Result<Unit> = try {
        val uid = requireUserId()
        val following = uid in channel.followerUids
        db.collection("channels").document(channel.id).update(
            mapOf(
                "followerUids" to if (following) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun publishChannelPost(channelId: String, text: String, mediaData: String? = null): Result<Unit> = try {
        val uid = requireUserId()
        val clean = text.trim().take(2000)
        require(clean.isNotEmpty()) { "Post text cannot be empty" }
        val payload = mapOf(
            "channelId" to channelId,
            "authorId" to uid,
            "text" to clean,
            "mediaData" to mediaData?.take(450000),
            "reactions" to emptyMap<String, String>(),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        ).filterValues { it != null }
        db.collection("channels").document(channelId).collection("posts").document().set(payload).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun reactChannelPost(channelId: String, post: ChannelPost, emoji: String): Result<Unit> = try {
        val uid = requireUserId()
        val updated = post.reactions.toMutableMap()
        if (updated[uid] == emoji) updated.remove(uid) else updated[uid] = emoji
        db.collection("channels").document(channelId).collection("posts").document(post.id).update(
            mapOf(
                "reactions" to updated,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Communities & Topics ---

    fun observeCommunities(uid: String): Flow<List<Community>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("communities").snapshots().map { snap ->
                snap.toObjects(Community::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "communities", uid)
        )
    }

    fun observeCommunityTopics(communityId: String, uid: String): Flow<List<CommunityTopic>> = flow {
        if (communityId.isBlank() || uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("communities").document(communityId).collection("topics").snapshots().map { snap ->
                snap.toObjects(CommunityTopic::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "communities/$communityId/topics", uid)
        )
    }

    suspend fun createCommunity(owner: DirectoryProfile, name: String, description: String, category: String): Result<String> = try {
        val uid = requireUserId()
        val cleanName = name.trim().take(80)
        require(cleanName.isNotEmpty()) { "Community name required" }
        val ref = db.collection("communities").document()
        ref.set(
            mapOf(
                "name" to cleanName,
                "description" to description.trim().take(240),
                "category" to category.trim().take(40).ifBlank { "General" },
                "ownerId" to uid,
                "ownerName" to owner.displayName.take(60).ifBlank { "Admin" },
                "memberUids" to listOf(uid),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(ref.id)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun toggleJoinCommunity(community: Community): Result<Unit> = try {
        val uid = requireUserId()
        val joined = uid in community.memberUids
        db.collection("communities").document(community.id).update(
            mapOf(
                "memberUids" to if (joined) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun postCommunityTopic(communityId: String, authorName: String, title: String, body: String): Result<Unit> = try {
        val uid = requireUserId()
        require(title.isNotBlank() && body.isNotBlank())
        db.collection("communities").document(communityId).collection("topics").document().set(
            mapOf(
                "communityId" to communityId,
                "authorId" to uid,
                "authorName" to authorName.take(60).ifBlank { "Member" },
                "title" to title.trim().take(100),
                "body" to body.trim().take(1500),
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Personal E2EE File Vault ---

    fun observeVaultItems(uid: String): Flow<List<VaultItem>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("vault").snapshots().map { snap ->
                snap.toObjects(VaultItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "users/$uid/vault", uid)
        )
    }

    suspend fun saveVaultNote(title: String, noteBody: String): Result<Unit> = try {
        val uid = requireUserId()
        val encrypted = CryptoManager.encryptPersonalText(noteBody, uid, "vault")
        db.collection("users").document(uid).collection("vault").document().set(
            mapOf(
                "title" to title.trim().take(140).ifBlank { "Encrypted Note" },
                "itemType" to "note",
                "mimeType" to "text/plain",
                "sizeBytes" to noteBody.toByteArray(Charsets.UTF_8).size.toLong(),
                "ciphertext" to encrypted.ciphertext.take(450000),
                "iv" to encrypted.iv.take(64),
                "hasChunkedPayload" to false,
                "totalChunks" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun saveVaultUriFile(
        context: Context,
        uri: Uri,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        onProgress: (Float) -> Unit = {}
    ): Result<Unit> = try {
        val uid = requireUserId()
        val aesKey = CryptoManager.derivePersonalVaultAesKey(uid)
        val itemType = when {
            mimeType.startsWith("image/") -> "image"
            mimeType.startsWith("video/") -> "video"
            else -> "file"
        }
        val preview = CryptoManager.encryptWithAesKey(fileName, aesKey, "VAULT-AES256-GCM")
        val itemRef = db.collection("users").document(uid).collection("vault").document()
        val chunkRaw = 240 * 1024
        val estChunks = if (sizeBytes > 0L) ((sizeBytes + chunkRaw - 1L) / chunkRaw).toInt().coerceIn(1, 20000) else 1
        itemRef.set(
            mapOf(
                "title" to fileName.take(140).ifBlank { "vault_file" },
                "itemType" to itemType,
                "mimeType" to mimeType.take(80),
                "sizeBytes" to sizeBytes.coerceIn(0L, 2147483648L),
                "ciphertext" to preview.ciphertext.take(450000),
                "iv" to preview.iv.take(64),
                "hasChunkedPayload" to true,
                "totalChunks" to estChunks,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()

        var uploaded = 0
        var totalRead = 0L
        withContext(Dispatchers.IO) {
            val stream = context.contentResolver.openInputStream(uri) ?: error("Cannot read file stream")
            stream.use { input ->
                val buffer = ByteArray(chunkRaw)
                var index = 0
                while (true) {
                    val read = readFull(input, buffer)
                    if (read <= 0) break
                    totalRead += read
                    val (cipher, iv) = CryptoManager.encryptBytesWithAesKey(buffer, read, aesKey)
                    itemRef.collection("chunks").document("chunk_%05d".format(index)).set(
                        mapOf(
                            "chunkIndex" to index,
                            "totalChunks" to maxOf(estChunks, index + 1),
                            "ciphertext" to cipher,
                            "iv" to iv,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    index++
                    uploaded = index
                    val denom = if (sizeBytes > 0L) sizeBytes.toFloat() else (index * chunkRaw).toFloat()
                    onProgress((totalRead.toFloat() / denom).coerceIn(0.05f, 0.98f))
                }
            }
        }
        if (uploaded > 0 && uploaded != estChunks) {
            itemRef.update(mapOf("totalChunks" to uploaded, "updatedAt" to FieldValue.serverTimestamp())).await()
        }
        onProgress(1f)
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun downloadVaultFile(context: Context, item: VaultItem): Result<File> = try {
        val uid = requireUserId()
        val aesKey = CryptoManager.derivePersonalVaultAesKey(uid)
        val dir = File(context.cacheDir, "chatbee_vault").apply { mkdirs() }
        val safeName = item.title.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(dir, "${item.id}_$safeName")
        val snap = db.collection("users").document(uid).collection("vault").document(item.id)
            .collection("chunks").get().await()
        val chunks = snap.toObjects(VaultChunk::class.java).sortedBy { it.chunkIndex }
        require(chunks.isNotEmpty()) { "Vault chunks unavailable" }
        withContext(Dispatchers.IO) {
            FileOutputStream(outFile).use { fos ->
                for (c in chunks) {
                    fos.write(CryptoManager.decryptBytesWithAesKey(c.ciphertext, c.iv, aesKey))
                }
            }
        }
        Result.success(outFile)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteVaultItem(itemId: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("users").document(uid).collection("vault").document(itemId).delete().await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- Scheduled Messages ---

    fun observeScheduledMessages(uid: String): Flow<List<ScheduledMessage>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("scheduled_messages").snapshots().map { snap ->
                snap.toObjects(ScheduledMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.scheduledFor ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "users/$uid/scheduled_messages", uid)
        )
    }

    suspend fun scheduleMessage(chatId: String, recipientName: String, plaintext: String, scheduledForMillis: Long): Result<Unit> = try {
        val uid = requireUserId()
        val enc = CryptoManager.encryptPersonalText(plaintext, uid, "scheduler")
        db.collection("users").document(uid).collection("scheduled_messages").document().set(
            mapOf(
                "chatId" to chatId.take(128),
                "recipientName" to recipientName.take(80).ifBlank { "Chat" },
                "encryptedPayload" to enc.ciphertext.take(16000),
                "iv" to enc.iv.take(64),
                "scheduledFor" to Timestamp(Date(scheduledForMillis)),
                "status" to "pending",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updateScheduledStatus(schedId: String, status: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("users").document(uid).collection("scheduled_messages").document(schedId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    // --- ChatBee Pay Ledger (Compliance-aware Payment Requests & Expense Splits) ---

    fun observePayLedger(uid: String): Flow<List<PayLedgerEntry>> = flow {
        if (uid.isBlank()) {
            emit(emptyList()); return@flow
        }
        emitAll(
            db.collection("users").document(uid).collection("pay_ledger").snapshots().map { snap ->
                snap.toObjects(PayLedgerEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }.logErrors(OperationType.LIST, "users/$uid/pay_ledger", uid)
        )
    }

    suspend fun addPayLedgerEntry(
        counterpartyUid: String,
        counterpartyName: String,
        amountBdt: Double,
        direction: String,
        note: String
    ): Result<Unit> = try {
        val uid = requireUserId()
        require(amountBdt > 0.0) { "Amount must be greater than zero" }
        db.collection("users").document(uid).collection("pay_ledger").document().set(
            mapOf(
                "counterpartyUid" to counterpartyUid.take(128),
                "counterpartyName" to counterpartyName.trim().take(80).ifBlank { "Contact" },
                "amountBdt" to amountBdt,
                "direction" to direction,
                "status" to "pending",
                "note" to note.trim().take(160),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun updatePayLedgerStatus(entryId: String, status: String): Result<Unit> = try {
        val uid = requireUserId()
        db.collection("users").document(uid).collection("pay_ledger").document(entryId).update(
            mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) { throw e } catch (e: Exception) {
        Result.failure(e)
    }

    private fun readFull(input: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val r = input.read(buffer, total, buffer.size - total)
            if (r == -1) break
            total += r
        }
        return total
    }
}
