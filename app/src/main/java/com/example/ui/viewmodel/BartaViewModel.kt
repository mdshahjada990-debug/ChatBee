package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.CryptoManager
import com.example.crypto.IdentityKeyPair
import com.example.data.local.LocalPreferences
import com.example.data.model.CallSession
import com.example.data.model.ChatMessage
import com.example.data.model.CloudBackup
import com.example.data.model.Conversation
import com.example.data.model.DirectoryProfile
import com.example.data.model.GroupCallSignal
import com.example.data.model.IceCandidateRecord
import com.example.data.model.LinkedDevice
import com.example.data.model.UiState
import com.example.data.model.UserAccount
import com.example.data.repository.BartaRepository
import com.example.data.repository.ChatActionsRepository
import com.example.service.CallForegroundService
import com.example.util.CallRingtoneHelper
import com.example.util.LocationHelper
import com.example.util.MediaUtils
import com.example.util.NotificationHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class ConversationDisplay(
    val conversation: Conversation,
    val title: String,
    val avatarData: String,
    val isOnline: Boolean,
    val lastPreview: String,
    val peerProfile: DirectoryProfile?,
    val safetyFingerprint: String?
)

data class AvailabilityResult(
    val phoneAvailable: Boolean,
    val idAvailable: Boolean,
    val normalizedPhone: String,
    val normalizedId: String
)

class BartaViewModel(
    private val repository: BartaRepository,
    private val chatActionsRepository: ChatActionsRepository,
    private val localPreferences: LocalPreferences,
    private val currentUserId: String,
    appContext: Context
) : ViewModel() {

    private val appCtx = appContext.applicationContext

    private val _optimisticConversations = MutableStateFlow<Map<String, Conversation>>(emptyMap())
    val optimisticConversations: StateFlow<Map<String, Conversation>> = _optimisticConversations.asStateFlow()

    private val _identityKeyPair = MutableStateFlow<IdentityKeyPair?>(null)
    val identityKeyPair: StateFlow<IdentityKeyPair?> = _identityKeyPair.asStateFlow()

    private val _currentDeviceId = MutableStateFlow("")
    val currentDeviceId: StateFlow<String> = _currentDeviceId.asStateFlow()

    private val _activeChatId = MutableStateFlow<String?>(null)
    val activeChatId: StateFlow<String?> = _activeChatId.asStateFlow()

    private val _activeCallId = MutableStateFlow<String?>(null)
    val activeCallId: StateFlow<String?> = _activeCallId.asStateFlow()

    private val _isTwoFactorUnlocked = MutableStateFlow<Boolean?>(null)
    val isTwoFactorUnlocked: StateFlow<Boolean?> = _isTwoFactorUnlocked.asStateFlow()

    private val _isProvisioningComplete = MutableStateFlow(false)
    val isProvisioningComplete: StateFlow<Boolean> = _isProvisioningComplete.asStateFlow()

    private val _isRegistrationSubmitting = MutableStateFlow(false)
    val isRegistrationSubmitting: StateFlow<Boolean> = _isRegistrationSubmitting.asStateFlow()

    private val _registrationError = MutableStateFlow<String?>(null)
    val registrationError: StateFlow<String?> = _registrationError.asStateFlow()

    private val _availabilityResult = MutableStateFlow<AvailabilityResult?>(null)
    val availabilityResult: StateFlow<AvailabilityResult?> = _availabilityResult.asStateFlow()

    private val _isDialingLookup = MutableStateFlow(false)
    val isDialingLookup: StateFlow<Boolean> = _isDialingLookup.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _uploadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val uploadProgress: StateFlow<Map<String, Float>> = _uploadProgress.asStateFlow()

    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    private val _downloadedFiles = MutableStateFlow<Map<String, File>>(emptyMap())
    val downloadedFiles: StateFlow<Map<String, File>> = _downloadedFiles.asStateFlow()

    private val _expandedLongTexts = MutableStateFlow<Map<String, String>>(emptyMap())
    val expandedLongTexts: StateFlow<Map<String, String>> = _expandedLongTexts.asStateFlow()

    val isOnline: StateFlow<Boolean> = MediaUtils.observeNetworkConnectivity(appCtx)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val themeMode: StateFlow<String> = localPreferences.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "amoled")

    val energySaverEnabled: StateFlow<Boolean> = localPreferences.energySaverFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), true)

    val languageCode: StateFlow<String> = localPreferences.languageCodeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), "en")

    val biometricLockEnabled: StateFlow<Boolean> = localPreferences.biometricLockFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    val screenshotProtectionEnabled: StateFlow<Boolean> = localPreferences.screenshotProtectionFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), false)

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tag", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val directoryState: StateFlow<UiState<List<DirectoryProfile>>> =
        repository.observeDirectory(currentUserId).toUiStateFlow("directory")

    val userAccountState: StateFlow<UiState<UserAccount?>> =
        repository.observeUserAccount(currentUserId).toUiStateFlow("account")

    val linkedDevicesState: StateFlow<UiState<List<LinkedDevice>>> =
        repository.observeLinkedDevices(currentUserId).toUiStateFlow("devices")

    val backupsState: StateFlow<UiState<List<CloudBackup>>> =
        repository.observeBackups(currentUserId).toUiStateFlow("backups")

    val conversationsState: StateFlow<UiState<List<Conversation>>> =
        repository.observeConversations(currentUserId).toUiStateFlow("conversations")

    val callsState: StateFlow<UiState<List<CallSession>>> =
        repository.observeCalls(currentUserId).toUiStateFlow("calls")

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessagesState: StateFlow<UiState<List<ChatMessage>>> =
        _activeChatId
            .flatMapLatest { chatId ->
                if (chatId.isNullOrBlank()) {
                    flowOf(UiState.Success(emptyList()))
                } else {
                    repository.observeMessages(chatId, currentUserId)
                        .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
                        .catch { error ->
                            val firestoreError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (firestoreError == null && error is CancellationException) throw error
                            val rootError = firestoreError ?: error
                            Log.w(TAG, "Error observing messages", rootError)
                            emit(UiState.Error(rootError.localizedMessage ?: "Failed to load messages"))
                        }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    private var notifiedCallIds = mutableSetOf<String>()
    private var lastNotifiedMessageKeys = mutableMapOf<String, String>()
    private var initialConversationsLoaded = false

    init {
        NotificationHelper.ensureChannels(appCtx)
        viewModelScope.launch {
            _identityKeyPair.value = localPreferences.getIdentityKeyPair(currentUserId)
            val result = repository.ensureUserProvisioned()
            result.onSuccess { (devId, keyPair) ->
                _currentDeviceId.value = devId
                _identityKeyPair.value = keyPair
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Sync error"
            }
            _isProvisioningComplete.value = true
        }

        // Sync 2FA lock status & local cached theme/language from Firestore UserAccount
        userAccountState
            .onEach { state ->
                if (state is UiState.Success) {
                    val account = state.data
                    if (account != null) {
                        if (_isTwoFactorUnlocked.value == null) {
                            _isTwoFactorUnlocked.value = !(account.twoFactorEnabled || account.biometricLockEnabled)
                        }
                        localPreferences.saveThemeMode(account.themeMode)
                        localPreferences.saveEnergySaver(account.energySaverEnabled)
                        localPreferences.saveLanguageCode(account.languageCode)
                        localPreferences.saveBiometricLock(account.biometricLockEnabled)
                        localPreferences.saveScreenshotProtection(account.screenshotProtectionEnabled)
                    } else {
                        if (_isTwoFactorUnlocked.value == null) _isTwoFactorUnlocked.value = true
                    }
                }
            }
            .launchIn(viewModelScope)

        // Fire real local push notifications for incoming ringing calls
        combine(callsState, userAccountState) { callsUi, accountUi -> callsUi to accountUi }
            .onEach { (callsUi, accountUi) ->
                val notificationsOn = (accountUi as? UiState.Success)?.data?.notificationEnabled ?: true
                if (callsUi is UiState.Success) {
                    callsUi.data.filter { it.status != "ringing" }.forEach { finished ->
                        NotificationHelper.cancelCallNotification(appCtx, finished.id)
                    }
                    if (notificationsOn) {
                        val ringing = callsUi.data.firstOrNull {
                            it.status == "ringing" && it.calleeId == currentUserId
                        }
                        if (ringing != null && ringing.id !in notifiedCallIds) {
                            notifiedCallIds.add(ringing.id)
                            NotificationHelper.notifyIncomingCall(
                                appCtx,
                                ringing.callerName,
                                ringing.callType,
                                ringing.id
                            )
                        }
                    }
                }
            }
            .launchIn(viewModelScope)

        // Fire real local notifications for new incoming messages when chat isn't open
        combine(conversationsState, directoryState, userAccountState) { convUi, dirUi, accUi ->
            Triple(convUi, dirUi, accUi)
        }.onEach { (convUi, dirUi, accUi) ->
            if (convUi !is UiState.Success) return@onEach
            val notificationsOn = (accUi as? UiState.Success)?.data?.notificationEnabled ?: true
            val directory = (dirUi as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
            val convs = convUi.data

            if (!initialConversationsLoaded) {
                convs.forEach { c ->
                    lastNotifiedMessageKeys[c.id] = "${c.lastMessageSenderId}_${c.lastMessageCipher}"
                }
                initialConversationsLoaded = true
                return@onEach
            }

            if (!notificationsOn) return@onEach
            for (conv in convs) {
                val key = "${conv.lastMessageSenderId}_${conv.lastMessageCipher}"
                val prevKey = lastNotifiedMessageKeys[conv.id]
                lastNotifiedMessageKeys[conv.id] = key
                if (prevKey != null &&
                    prevKey != key &&
                    conv.lastMessageSenderId.isNotBlank() &&
                    conv.lastMessageSenderId != currentUserId &&
                    _activeChatId.value != conv.id &&
                    currentUserId !in conv.readByUids
                ) {
                    val senderName = directory[conv.lastMessageSenderId]?.displayName
                        ?: conv.title.ifBlank { "New Message" }
                    val preview = decryptLastMessagePreview(conv, directory)
                    NotificationHelper.notifyNewMessage(appCtx, senderName, preview, conv.id)
                }
            }
        }.launchIn(viewModelScope)
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun openChat(chatId: String?) {
        _activeChatId.value = chatId
    }

    fun openCallScreen(callId: String?) {
        _activeCallId.value = callId
    }

    fun verifyTwoFactorPin(pin: String): Boolean {
        val account = (userAccountState.value as? UiState.Success)?.data ?: return false
        val ok = CryptoManager.verifyTwoFactorPin(pin, currentUserId, account.twoFactorPinHash)
        if (ok) _isTwoFactorUnlocked.value = true
        return ok
    }

    fun unlockWithBiometric() {
        _isTwoFactorUnlocked.value = true
    }

    fun lockAppManually() {
        val account = (userAccountState.value as? UiState.Success)?.data
        if (account?.twoFactorEnabled == true || account?.biometricLockEnabled == true) {
            _isTwoFactorUnlocked.value = false
        }
    }

    fun resolveConversation(chatId: String): Conversation? {
        val remote = (conversationsState.value as? UiState.Success)?.data?.firstOrNull { it.id == chatId }
        return remote ?: _optimisticConversations.value[chatId]
    }

    fun resolveGroupKey(conversation: Conversation, directory: Map<String, DirectoryProfile>): String? {
        val myKeys = _identityKeyPair.value ?: return null
        val wrapped = conversation.wrappedGroupKeys?.get(currentUserId) ?: return null
        val creatorPub = directory[conversation.createdBy]?.publicKey ?: return null
        return CryptoManager.unwrapGroupKey(wrapped, myKeys.privateKeyBase64, creatorPub)
    }

    fun decryptMessageText(
        msg: ChatMessage,
        conversation: Conversation,
        directory: Map<String, DirectoryProfile>
    ): String {
        val myKeys = _identityKeyPair.value ?: return "🔒 Encrypted message"
        if (msg.ciphertext.isBlank()) return ""
        if (msg.iv.isBlank()) return msg.ciphertext

        if (conversation.chatType == "group") {
            val groupKey = resolveGroupKey(conversation, directory)
            if (groupKey != null) {
                val plain = CryptoManager.decryptGroupMessage(msg.ciphertext, msg.iv, groupKey)
                if (plain != null) return plain
            }
        } else {
            val peerUid = conversation.memberUids.firstOrNull { it != currentUserId } ?: currentUserId
            val peerPub = directory[peerUid]?.publicKey
                ?: msg.senderPublicKey.takeIf { msg.senderId != currentUserId }
                ?: myKeys.publicKeyBase64
            val plain = CryptoManager.decryptDirectMessage(
                msg.ciphertext,
                msg.iv,
                myKeys.privateKeyBase64,
                peerPub
            )
            if (plain != null) return plain
        }
        return "🔒 Encrypted (${msg.encryptionAlgo})"
    }

    fun decryptLastMessagePreview(
        conversation: Conversation,
        directory: Map<String, DirectoryProfile>
    ): String {
        if (conversation.lastMessageCipher.isBlank()) return "Say hello with end-to-end encryption"
        val myKeys = _identityKeyPair.value ?: return "🔒 Encrypted message"
        if (conversation.lastMessageIv.isBlank()) return conversation.lastMessageCipher

        val decrypted = if (conversation.chatType == "group") {
            val gKey = resolveGroupKey(conversation, directory)
            if (gKey != null) CryptoManager.decryptGroupMessage(
                conversation.lastMessageCipher,
                conversation.lastMessageIv,
                gKey
            ) else null
        } else {
            val peerUid = conversation.memberUids.firstOrNull { it != currentUserId } ?: currentUserId
            val peerPub = directory[peerUid]?.publicKey
                ?: conversation.lastMessageSenderKey.takeIf { it.isNotBlank() && conversation.lastMessageSenderId != currentUserId }
                ?: myKeys.publicKeyBase64
            CryptoManager.decryptDirectMessage(
                conversation.lastMessageCipher,
                conversation.lastMessageIv,
                myKeys.privateKeyBase64,
                peerPub
            )
        }
        if (decrypted != null) return decrypted
        return when (conversation.lastMessageType) {
            "image" -> "📷 Photo"
            "video" -> "🎬 Video"
            "file" -> "📎 File"
            "voice" -> "🎤 Voice message"
            "call" -> "📞 Call"
            else -> "🔒 Encrypted message"
        }
    }

    fun toConversationDisplay(
        conversation: Conversation,
        directory: Map<String, DirectoryProfile>
    ): ConversationDisplay {
        val myKeys = _identityKeyPair.value
        val peerUid = if (conversation.chatType == "direct") {
            conversation.memberUids.firstOrNull { it != currentUserId } ?: currentUserId
        } else null
        val peer = peerUid?.let { directory[it] }
        val title = if (conversation.chatType == "group") {
            conversation.title.ifBlank { "Encrypted Group" }
        } else {
            peer?.displayName?.ifBlank { "ChatBee Contact" } ?: "ChatBee Contact"
        }
        val avatar = if (conversation.chatType == "group") conversation.avatarData else (peer?.avatarData ?: "")
        val isOnline = peer != null &&
            peer.onlineStatus == "online" &&
            currentUserId !in peer.lastSeenHiddenFromUids
        val preview = decryptLastMessagePreview(conversation, directory)
        val safety = if (myKeys != null && peer != null && peer.publicKey.isNotBlank()) {
            CryptoManager.computeSafetyFingerprint(myKeys.publicKeyBase64, peer.publicKey)
        } else null

        return ConversationDisplay(
            conversation = conversation,
            title = title,
            avatarData = avatar,
            isOnline = isOnline,
            lastPreview = preview,
            peerProfile = peer,
            safetyFingerprint = safety
        )
    }

    // --- Actions ---

    fun startDirectChat(peer: DirectoryProfile, onOpened: (String) -> Unit) {
        val myProfile = (directoryState.value as? UiState.Success)?.data
            ?.firstOrNull { it.userId == currentUserId }
            ?: DirectoryProfile(
                userId = currentUserId,
                publicKey = _identityKeyPair.value?.publicKeyBase64 ?: ""
            )
        val sortedUids = listOf(currentUserId, peer.userId).sorted()
        val optimisticId = "dm_${sortedUids[0].take(20)}_${sortedUids[1].take(20)}"
        val optimisticConv = Conversation(
            id = optimisticId,
            chatType = "direct",
            memberUids = sortedUids,
            adminUids = sortedUids,
            createdBy = currentUserId,
            lastMessageSenderId = currentUserId,
            lastMessageSenderKey = myProfile.publicKey,
            lastMessageType = "system",
            readByUids = listOf(currentUserId)
        )
        _optimisticConversations.update { it + (optimisticId to optimisticConv) }
        viewModelScope.launch {
            repository.createOrGetDirectChat(myProfile, peer)
                .onSuccess { chatId ->
                    _optimisticConversations.update { it + (chatId to optimisticConv.copy(id = chatId)) }
                    _activeChatId.value = chatId
                    onOpened(chatId)
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to open chat" }
        }
    }

    fun createGroupChat(title: String, members: List<DirectoryProfile>, onOpened: (String) -> Unit) {
        val myKeys = _identityKeyPair.value ?: return
        val myProfile = (directoryState.value as? UiState.Success)?.data
            ?.firstOrNull { it.userId == currentUserId }
            ?: DirectoryProfile(userId = currentUserId, publicKey = myKeys.publicKeyBase64)
        viewModelScope.launch {
            repository.createGroupChat(title, myProfile, myKeys, members)
                .onSuccess { chatId ->
                    val optimisticGroup = Conversation(
                        id = chatId,
                        chatType = "group",
                        title = title.trim().take(80),
                        memberUids = (listOf(currentUserId) + members.map { it.userId }).distinct(),
                        adminUids = listOf(currentUserId),
                        createdBy = currentUserId,
                        readByUids = listOf(currentUserId)
                    )
                    _optimisticConversations.update { it + (chatId to optimisticGroup) }
                    _activeChatId.value = chatId
                    onOpened(chatId)
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to create group" }
        }
    }

    private suspend fun resolveIdentityKeys(): IdentityKeyPair {
        _identityKeyPair.value?.let { return it }
        localPreferences.getIdentityKeyPair(currentUserId)?.let {
            _identityKeyPair.value = it
            return it
        }
        val provisioned = repository.ensureUserProvisioned().getOrNull()?.second
        if (provisioned != null) {
            _identityKeyPair.value = provisioned
            return provisioned
        }
        val generated = CryptoManager.generateIdentityKeyPair()
        localPreferences.saveIdentityKeyPair(currentUserId, generated)
        _identityKeyPair.value = generated
        return generated
    }

    fun sendMessage(
        conversation: Conversation,
        plaintext: String,
        messageType: String = "text",
        mediaData: String? = null,
        mediaName: String? = null,
        mediaMime: String? = null,
        mediaSizeBytes: Long = 0L,
        replyToMessageId: String? = null
    ) {
        viewModelScope.launch {
            val myKeys = resolveIdentityKeys()
            val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
            val senderName = directory[currentUserId]?.displayName ?: "Me"
            val peerUid = conversation.memberUids.firstOrNull { it != currentUserId }
            val peerPub = peerUid?.let { directory[it]?.publicKey }
            val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null

            if (messageType == "text" && plaintext.toByteArray(Charsets.UTF_8).size > 9000) {
                _uploadProgress.update { it + (conversation.id to 0.05f) }
                repository.sendChunkedLargeTextMessage(
                    conversation = conversation,
                    senderName = senderName,
                    myKeyPair = myKeys,
                    peerPublicKey = peerPub,
                    groupKeyBase64 = groupKey,
                    plaintext = plaintext,
                    replyToMessageId = replyToMessageId,
                    onProgress = { pct -> _uploadProgress.update { it + (conversation.id to pct) } }
                ).onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to send long message" }
                _uploadProgress.update { it - conversation.id }
            } else {
                repository.sendMessage(
                    conversation = conversation,
                    senderName = senderName,
                    myKeyPair = myKeys,
                    peerPublicKey = peerPub,
                    groupKeyBase64 = groupKey,
                    plaintext = plaintext,
                    messageType = messageType,
                    mediaData = mediaData,
                    mediaName = mediaName,
                    mediaMime = mediaMime,
                    mediaSizeBytes = mediaSizeBytes,
                    replyToMessageId = replyToMessageId
                ).onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to send message" }
            }
        }
    }

    fun sendMediaOrFileUri(
        conversation: Conversation,
        uri: Uri,
        caption: String = "",
        forceDocument: Boolean = false,
        replyToMessageId: String? = null
    ) {
        viewModelScope.launch {
            _uploadProgress.update { it + (conversation.id to 0.03f) }
            try {
                val myKeys = resolveIdentityKeys()
                val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
                val senderName = directory[currentUserId]?.displayName ?: "Me"
                val peerUid = conversation.memberUids.firstOrNull { it != currentUserId }
                val peerPub = peerUid?.let { directory[it]?.publicKey }
                val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null

                val meta = MediaUtils.inspectUriMetadata(appCtx, uri)
                val isVideo = !forceDocument && meta.mimeType.startsWith("video/")
                val isImage = !forceDocument && meta.mimeType.startsWith("image/")
                val messageType = when {
                    isVideo -> "video"
                    isImage -> "image"
                    else -> "file"
                }

                if (isImage && meta.sizeBytes in 1L..240_000L) {
                    val compact = MediaUtils.compressUriToBase64(appCtx, uri, maxDimension = 1080, quality = 82)
                    if (compact != null) {
                        repository.sendMessage(
                            conversation = conversation,
                            senderName = senderName,
                            myKeyPair = myKeys,
                            peerPublicKey = peerPub,
                            groupKeyBase64 = groupKey,
                            plaintext = caption.ifBlank { "📷 Photo" },
                            messageType = "image",
                            mediaData = compact,
                            mediaName = meta.fileName,
                            mediaMime = "image/jpeg",
                            mediaSizeBytes = meta.sizeBytes,
                            replyToMessageId = replyToMessageId
                        ).onFailure { _statusBanner.value = it.localizedMessage ?: "Photo upload failed" }
                        return@launch
                    }
                }

                val thumb = when {
                    isImage -> MediaUtils.compressUriToBase64(appCtx, uri, maxDimension = 520, quality = 68)
                    isVideo -> MediaUtils.extractVideoThumbnailBase64(appCtx, uri)
                    else -> null
                }
                val label = caption.ifBlank {
                    when (messageType) {
                        "image" -> "📷 ${meta.fileName}"
                        "video" -> "🎬 ${meta.fileName}"
                        else -> "📎 ${meta.fileName}"
                    }
                }

                repository.sendChunkedUriMessage(
                    context = appCtx,
                    conversation = conversation,
                    senderName = senderName,
                    myKeyPair = myKeys,
                    peerPublicKey = peerPub,
                    groupKeyBase64 = groupKey,
                    uri = uri,
                    messageType = messageType,
                    previewText = label,
                    thumbnailBase64 = thumb,
                    fileName = meta.fileName,
                    mimeType = meta.mimeType,
                    knownSizeBytes = meta.sizeBytes,
                    replyToMessageId = replyToMessageId,
                    onProgress = { pct -> _uploadProgress.update { it + (conversation.id to pct) } }
                ).onFailure { _statusBanner.value = it.localizedMessage ?: "Encrypted transfer failed" }
            } catch (e: CancellationException) {
                throw e
            } catch (sec: SecurityException) {
                Log.w(TAG, "File URI read permission error", sec)
                _statusBanner.value = "File access permission denied. Please choose the file again."
            } catch (e: Exception) {
                Log.w(TAG, "Media send failed", e)
                _statusBanner.value = e.localizedMessage ?: "Could not send attachment"
            } finally {
                _uploadProgress.update { it - conversation.id }
            }
        }
    }

    fun downloadAttachment(
        conversation: Conversation,
        msg: ChatMessage,
        onReady: (File) -> Unit
    ) {
        val existing = _downloadedFiles.value[msg.id]
        if (existing != null && existing.exists()) {
            onReady(existing)
            return
        }
        val myKeys = _identityKeyPair.value ?: return
        val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        val peerUid = conversation.memberUids.firstOrNull { it != currentUserId }
        val peerPub = peerUid?.let { directory[it]?.publicKey }
            ?: msg.senderPublicKey.takeIf { msg.senderId != currentUserId }
        val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null

        viewModelScope.launch {
            _downloadProgress.update { it + (msg.id to 0.05f) }
            repository.downloadAndDecryptChunkedToFile(
                context = appCtx,
                conversation = conversation,
                message = msg,
                myKeyPair = myKeys,
                peerPublicKey = peerPub,
                groupKeyBase64 = groupKey,
                onProgress = { pct -> _downloadProgress.update { it + (msg.id to pct) } }
            ).onSuccess { file ->
                _downloadedFiles.update { it + (msg.id to file) }
                onReady(file)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Failed to decrypt attachment"
            }
            _downloadProgress.update { it - msg.id }
        }
    }

    fun loadFullLongText(conversation: Conversation, msg: ChatMessage) {
        if (!msg.hasChunkedPayload || _expandedLongTexts.value.containsKey(msg.id)) return
        val myKeys = _identityKeyPair.value ?: return
        val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        val peerUid = conversation.memberUids.firstOrNull { it != currentUserId }
        val peerPub = peerUid?.let { directory[it]?.publicKey }
            ?: msg.senderPublicKey.takeIf { msg.senderId != currentUserId }
        val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null

        viewModelScope.launch {
            repository.downloadAndDecryptChunkedText(
                conversation = conversation,
                message = msg,
                myKeyPair = myKeys,
                peerPublicKey = peerPub,
                groupKeyBase64 = groupKey
            ).onSuccess { fullText ->
                _expandedLongTexts.update { it + (msg.id to fullText) }
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Could not load full text"
            }
        }
    }

    fun markActiveChatRead(conversation: Conversation, messages: List<ChatMessage>) {
        val readReceipts = (userAccountState.value as? UiState.Success)?.data?.readReceiptsEnabled ?: true
        viewModelScope.launch {
            repository.markConversationRead(conversation, messages, readReceipts)
        }
    }

    fun setTyping(chatId: String, typing: Boolean) {
        viewModelScope.launch {
            repository.setTypingStatus(chatId, typing)
        }
    }

    fun updateProfile(displayName: String, bio: String, avatarData: String) {
        viewModelScope.launch {
            repository.updateProfile(displayName, bio, avatarData)
                .onSuccess { _statusBanner.value = "Profile updated" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to update profile" }
        }
    }

    fun updateSettings(
        notificationEnabled: Boolean,
        readReceiptsEnabled: Boolean,
        energySaverEnabled: Boolean,
        themeMode: String,
        languageCode: String
    ) {
        viewModelScope.launch {
            repository.updateUserSettings(
                notificationEnabled,
                readReceiptsEnabled,
                energySaverEnabled,
                themeMode,
                languageCode
            ).onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to save settings" }
        }
    }

    fun enableTwoFactorPin(pin: String) {
        viewModelScope.launch {
            repository.setTwoFactorPin(pin)
                .onSuccess { _statusBanner.value = "2FA PIN Lock enabled" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to set PIN" }
        }
    }

    fun disableTwoFactorPin() {
        viewModelScope.launch {
            repository.disableTwoFactor()
                .onSuccess { _statusBanner.value = "2FA PIN Lock disabled" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to disable 2FA" }
        }
    }

    fun revokeDevice(deviceId: String) {
        viewModelScope.launch {
            repository.revokeDevice(deviceId)
                .onSuccess { _statusBanner.value = "Device session revoked" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Failed to revoke device" }
        }
    }

    fun triggerCloudBackup() {
        val convs = (conversationsState.value as? UiState.Success)?.data.orEmpty()
        val msgCount = (activeMessagesState.value as? UiState.Success)?.data?.size?.toLong() ?: 0L
        viewModelScope.launch {
            repository.createCloudBackup(convs, maxOf(msgCount, convs.size.toLong()))
                .onSuccess { _statusBanner.value = "Encrypted cloud backup completed" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Cloud backup failed" }
        }
    }

    fun startCall(chatId: String, callee: DirectoryProfile, callType: String, onStarted: (String) -> Unit) {
        val myProfile = (directoryState.value as? UiState.Success)?.data
            ?.firstOrNull { it.userId == currentUserId }
            ?: DirectoryProfile(userId = currentUserId, displayName = "Me")
        viewModelScope.launch {
            repository.startCall(chatId, myProfile, callee, callType)
                .onSuccess { callId ->
                    _activeCallId.value = callId
                    CallForegroundService.startForActiveCall(
                        context = appCtx,
                        callId = callId,
                        peerName = callee.displayName,
                        callType = callType
                    )
                    onStarted(callId)
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Call failed" }
        }
    }

    fun updateCallStatus(callId: String, status: String) {
        if (status != "ringing") {
            CallRingtoneHelper.stopAll()
            NotificationHelper.cancelCallNotification(appCtx, callId)
        }
        if (status == "ended" || status == "declined" || status == "missed") {
            CallForegroundService.endActiveCall(appCtx)
        } else if (status == "connected") {
            val active = (callsState.value as? UiState.Success)?.data?.firstOrNull { it.id == callId }
            if (active != null) {
                val peerName = if (active.callerId == currentUserId) active.calleeName else active.callerName
                CallForegroundService.startForActiveCall(appCtx, callId, peerName, active.callType)
            }
        }
        viewModelScope.launch {
            repository.updateCallStatus(callId, status)
        }
    }

    fun observeCallSession(callId: String): Flow<CallSession?> =
        repository.observeCallSession(callId, currentUserId)

    fun observeIceCandidates(callId: String): Flow<List<IceCandidateRecord>> =
        repository.observeIceCandidates(callId, currentUserId)

    fun publishOfferSdp(callId: String, offerSdp: String) {
        viewModelScope.launch {
            repository.publishOfferSdp(callId, offerSdp)
        }
    }

    fun publishAnswerSdp(callId: String, answerSdp: String, markConnected: Boolean = true) {
        CallRingtoneHelper.stopAll()
        NotificationHelper.cancelCallNotification(appCtx, callId)
        val active = (callsState.value as? UiState.Success)?.data?.firstOrNull { it.id == callId }
        if (active != null) {
            val peerName = if (active.callerId == currentUserId) active.calleeName else active.callerName
            CallForegroundService.startForActiveCall(appCtx, callId, peerName, active.callType)
        }
        viewModelScope.launch {
            repository.publishAnswerSdp(callId, answerSdp, markConnected)
        }
    }

    fun sendIceCandidate(
        callId: String,
        memberUids: List<String>,
        sdpMid: String,
        sdpMLineIndex: Int,
        candidate: String
    ) {
        viewModelScope.launch {
            repository.sendIceCandidate(callId, memberUids, sdpMid, sdpMLineIndex, candidate)
        }
    }

    fun setOnline(online: Boolean) {
        viewModelScope.launch {
            repository.updateOnlineStatus(online)
        }
    }

    fun clearRegistrationFeedback() {
        _registrationError.value = null
    }

    fun checkPhoneAndIdAvailability(
        countryCode: String,
        localNumber: String,
        uniqueIdRaw: String
    ) {
        val (e164Phone, phoneKey) = repository.normalizePhone(countryCode, localNumber)
        val handleKey = repository.normalizeUniqueId(uniqueIdRaw)
        if (phoneKey.length < 8 && handleKey.length < 3) {
            _availabilityResult.value = null
            return
        }
        viewModelScope.launch {
            repository.checkPhoneAndIdAvailability(countryCode, localNumber, uniqueIdRaw)
                .onSuccess { (phoneOk, idOk) ->
                    _availabilityResult.value = AvailabilityResult(
                        phoneAvailable = phoneOk,
                        idAvailable = idOk,
                        normalizedPhone = e164Phone,
                        normalizedId = handleKey
                    )
                }
        }
    }

    fun registerPhoneAndUniqueId(
        displayName: String,
        countryCode: String,
        localNumber: String,
        uniqueIdRaw: String
    ) {
        if (_isRegistrationSubmitting.value) return
        viewModelScope.launch {
            _isRegistrationSubmitting.value = true
            _registrationError.value = null
            repository.registerPhoneAndUniqueId(
                displayName = displayName,
                countryCode = countryCode,
                localNumber = localNumber,
                uniqueIdRaw = uniqueIdRaw
            ).onSuccess {
                _statusBanner.value = "Phone number & unique ID activated"
            }.onFailure { err ->
                _registrationError.value = err.localizedMessage ?: "Registration failed"
            }
            _isRegistrationSubmitting.value = false
        }
    }

    fun dialByPhoneOrId(
        rawInput: String,
        callType: String,
        onCallStarted: (String) -> Unit
    ) {
        if (_isDialingLookup.value) return
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            _statusBanner.value = "Enter a phone number or @unique_id"
            return
        }
        viewModelScope.launch {
            _isDialingLookup.value = true
            repository.lookupContactByPhoneOrId(trimmed)
                .onSuccess { peer ->
                    val sorted = listOf(currentUserId, peer.userId).sorted()
                    val chatId = "dm_${sorted[0].take(20)}_${sorted[1].take(20)}"
                    val myProfile = (directoryState.value as? UiState.Success)?.data
                        ?.firstOrNull { it.userId == currentUserId }
                        ?: DirectoryProfile(userId = currentUserId, displayName = "Me")
                    repository.startCall(chatId, myProfile, peer, callType)
                        .onSuccess { callId ->
                            _activeCallId.value = callId
                            CallForegroundService.startForActiveCall(
                                context = appCtx,
                                callId = callId,
                                peerName = peer.displayName,
                                callType = callType
                            )
                            onCallStarted(callId)
                        }
                        .onFailure { err ->
                            _statusBanner.value = err.localizedMessage ?: "Failed to start call"
                        }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "Contact not found"
                }
            _isDialingLookup.value = false
        }
    }

    fun findAndChatByPhoneOrId(
        rawInput: String,
        onChatOpened: (String) -> Unit
    ) {
        if (_isDialingLookup.value) return
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            _isDialingLookup.value = true
            repository.lookupContactByPhoneOrId(trimmed)
                .onSuccess { peer ->
                    val myProfile = (directoryState.value as? UiState.Success)?.data
                        ?.firstOrNull { it.userId == currentUserId }
                        ?: DirectoryProfile(
                            userId = currentUserId,
                            publicKey = _identityKeyPair.value?.publicKeyBase64 ?: ""
                        )
                    val sorted = listOf(currentUserId, peer.userId).sorted()
                    val optimisticId = "dm_${sorted[0].take(20)}_${sorted[1].take(20)}"
                    val optimisticConv = Conversation(
                        id = optimisticId,
                        chatType = "direct",
                        memberUids = sorted,
                        adminUids = sorted,
                        createdBy = currentUserId,
                        readByUids = listOf(currentUserId)
                    )
                    repository.createOrGetDirectChat(myProfile, peer)
                        .onSuccess { chatId ->
                            _optimisticConversations.update { it + (chatId to optimisticConv.copy(id = chatId)) }
                            _activeChatId.value = chatId
                            onChatOpened(chatId)
                        }
                        .onFailure { err ->
                            _statusBanner.value = err.localizedMessage ?: "Failed to open chat"
                        }
                }
                .onFailure { err ->
                    _statusBanner.value = err.localizedMessage ?: "User not found"
                }
            _isDialingLookup.value = false
        }
    }

    // --- ChatBee Extended Message, Call, Social & Privacy Actions ---

    fun editMessage(conversation: Conversation, message: ChatMessage, newText: String) {
        val myKeys = _identityKeyPair.value ?: return
        val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        val peerPub = conversation.memberUids.firstOrNull { it != currentUserId }?.let { directory[it]?.publicKey }
        val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null
        viewModelScope.launch {
            chatActionsRepository.editMessage(conversation, message, myKeys, peerPub, groupKey, newText)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Edit failed" }
        }
    }

    fun deleteMessageForEveryone(conversation: Conversation, message: ChatMessage) {
        val myKeys = _identityKeyPair.value ?: return
        val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
        val peerPub = conversation.memberUids.firstOrNull { it != currentUserId }?.let { directory[it]?.publicKey }
        val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null
        viewModelScope.launch {
            chatActionsRepository.deleteMessageForEveryone(conversation, message, myKeys, peerPub, groupKey)
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun toggleMessageReaction(chatId: String, message: ChatMessage, emoji: String) {
        viewModelScope.launch {
            chatActionsRepository.toggleMessageReaction(chatId, message, emoji)
        }
    }

    fun forwardMessageToChat(targetConversation: Conversation, plaintext: String, originalSenderName: String) {
        viewModelScope.launch {
            val myKeys = resolveIdentityKeys()
            val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
            val senderName = directory[currentUserId]?.displayName ?: "Me"
            val peerPub = targetConversation.memberUids.firstOrNull { it != currentUserId }?.let { directory[it]?.publicKey }
            val groupKey = if (targetConversation.chatType == "group") resolveGroupKey(targetConversation, directory) else null
            chatActionsRepository.sendEnhancedMessage(
                conversation = targetConversation,
                senderName = senderName,
                myKeyPair = myKeys,
                peerPublicKey = peerPub,
                groupKeyBase64 = groupKey,
                plaintext = plaintext,
                forwardedFrom = originalSenderName,
                disappearingSeconds = targetConversation.disappearingSeconds
            ).onSuccess { _statusBanner.value = "Message forwarded" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Forward failed" }
        }
    }

    fun sendLiveLocation(conversation: Conversation) {
        viewModelScope.launch {
            val myKeys = resolveIdentityKeys()
            val directory = (directoryState.value as? UiState.Success)?.data.orEmpty().associateBy { it.userId }
            val senderName = directory[currentUserId]?.displayName ?: "Me"
            val peerPub = conversation.memberUids.firstOrNull { it != currentUserId }?.let { directory[it]?.publicKey }
            val groupKey = if (conversation.chatType == "group") resolveGroupKey(conversation, directory) else null
            LocationHelper.getCurrentLocation(appCtx)
                .onSuccess { loc ->
                    chatActionsRepository.sendEnhancedMessage(
                        conversation = conversation,
                        senderName = senderName,
                        myKeyPair = myKeys,
                        peerPublicKey = peerPub,
                        groupKeyBase64 = groupKey,
                        plaintext = "📍 Live Location: ${loc.label}",
                        messageType = "location",
                        locationLat = loc.latitude,
                        locationLng = loc.longitude,
                        locationLabel = loc.label,
                        disappearingSeconds = conversation.disappearingSeconds
                    ).onFailure { _statusBanner.value = it.localizedMessage ?: "Could not send location" }
                }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Location unavailable" }
        }
    }

    fun setDisappearingTimer(chatId: String, seconds: Long) {
        viewModelScope.launch {
            chatActionsRepository.setDisappearingTimer(chatId, seconds)
                .onSuccess { _statusBanner.value = if (seconds == 0L) "Disappearing messages off" else "Disappearing timer updated" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun deleteCallFromHistory(callId: String) {
        viewModelScope.launch {
            chatActionsRepository.deleteCallFromHistory(callId)
                .onSuccess { _statusBanner.value = "Call removed from history" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Delete failed" }
        }
    }

    fun clearAllCallHistory(callIds: List<String>) {
        viewModelScope.launch {
            chatActionsRepository.clearAllCallHistory(callIds)
                .onSuccess { _statusBanner.value = "Call history cleared" }
                .onFailure { _statusBanner.value = it.localizedMessage ?: "Clear failed" }
        }
    }

    fun startGroupCall(conversation: Conversation, callType: String, onStarted: (String) -> Unit) {
        val myProfile = (directoryState.value as? UiState.Success)?.data
            ?.firstOrNull { it.userId == currentUserId }
            ?: DirectoryProfile(userId = currentUserId, displayName = "Host")
        viewModelScope.launch {
            chatActionsRepository.startGroupCall(
                chatId = conversation.id,
                callerProfile = myProfile,
                memberUids = conversation.memberUids,
                groupTitle = conversation.title.ifBlank { "Group Video" },
                callType = callType
            ).onSuccess { callId ->
                _activeCallId.value = callId
                CallForegroundService.startForActiveCall(appCtx, callId, conversation.title.ifBlank { "Group Call" }, callType)
                onStarted(callId)
            }.onFailure { _statusBanner.value = it.localizedMessage ?: "Group call failed" }
        }
    }

    fun joinGroupCall(callId: String) {
        viewModelScope.launch { chatActionsRepository.joinGroupCall(callId) }
    }

    fun observeGroupSignals(callId: String): Flow<List<GroupCallSignal>> =
        chatActionsRepository.observeGroupSignals(callId, currentUserId)

    fun sendGroupSignal(callId: String, toUid: String, memberUids: List<String>, signalType: String, payload: String, sdpMid: String? = null, sdpMLineIndex: Int? = null) {
        viewModelScope.launch {
            chatActionsRepository.sendGroupSignal(callId, toUid, memberUids, signalType, payload, sdpMid, sdpMLineIndex)
        }
    }

    fun updateScreenShareState(callId: String, peerName: String, callType: String, sharing: Boolean) {
        CallForegroundService.setScreenSharingActive(appCtx, callId, peerName, callType, sharing)
        viewModelScope.launch {
            chatActionsRepository.updateScreenShareState(callId, sharing)
        }
    }

    fun updateCoverPhoto(coverData: String) {
        viewModelScope.launch {
            chatActionsRepository.updateCoverPhoto(coverData)
                .onSuccess { _statusBanner.value = "Cover photo updated" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun toggleFollowUser(targetUid: String, currentlyFollowing: Boolean) {
        viewModelScope.launch {
            chatActionsRepository.toggleFollowUser(targetUid, currentlyFollowing)
        }
    }

    fun toggleHideLastSeenFrom(targetUid: String, currentlyHidden: Boolean) {
        viewModelScope.launch {
            chatActionsRepository.toggleHideLastSeenFrom(targetUid, currentlyHidden)
        }
    }

    fun toggleBlockUser(targetUid: String, currentlyBlocked: Boolean) {
        viewModelScope.launch {
            chatActionsRepository.toggleBlockUser(targetUid, currentlyBlocked)
                .onSuccess { _statusBanner.value = if (currentlyBlocked) "User unblocked" else "User blocked" }
        }
    }

    fun submitReport(targetUid: String, reason: String, details: String) {
        viewModelScope.launch {
            chatActionsRepository.submitReport(targetUid, reason, details)
                .onSuccess { _statusBanner.value = "Safety report submitted" }
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            chatActionsRepository.updateBiometricLock(enabled)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    fun setScreenshotProtection(enabled: Boolean) {
        viewModelScope.launch {
            chatActionsRepository.updateScreenshotProtection(enabled)
                .onFailure { _statusBanner.value = it.localizedMessage }
        }
    }

    override fun onCleared() {
        super.onCleared()
    }

    private companion object {
        const val TAG = "BartaVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
