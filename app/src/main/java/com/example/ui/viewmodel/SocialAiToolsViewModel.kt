package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.AiAssistantMessage
import com.example.ai.ChatBeeAiRepository
import com.example.crypto.CryptoManager
import com.example.crypto.IdentityKeyPair
import com.example.data.model.BroadcastChannel
import com.example.data.model.ChannelPost
import com.example.data.model.Community
import com.example.data.model.CommunityTopic
import com.example.data.model.Conversation
import com.example.data.model.DirectoryProfile
import com.example.data.model.PayLedgerEntry
import com.example.data.model.ScheduledMessage
import com.example.data.model.StatusComment
import com.example.data.model.StatusStory
import com.example.data.model.UiState
import com.example.data.model.VaultItem
import com.example.data.repository.BartaRepository
import com.example.data.repository.SocialToolsRepository
import com.example.util.MediaUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

class SocialAiToolsViewModel(
    private val socialRepo: SocialToolsRepository,
    private val aiRepo: ChatBeeAiRepository,
    private val coreRepo: BartaRepository,
    private val currentUserId: String,
    appContext: Context
) : ViewModel() {

    private val appCtx = appContext.applicationContext

    private fun <T> Flow<T>.toUiState(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { err ->
                val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                if (fsErr == null && err is CancellationException) throw err
                Log.w(TAG, "Error observing $tag", fsErr ?: err)
                emit(UiState.Error((fsErr ?: err).localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val statusesState: StateFlow<UiState<List<StatusStory>>> = socialRepo.observeStatuses(currentUserId).toUiState("statuses")
    val channelsState: StateFlow<UiState<List<BroadcastChannel>>> = socialRepo.observeChannels(currentUserId).toUiState("channels")
    val communitiesState: StateFlow<UiState<List<Community>>> = socialRepo.observeCommunities(currentUserId).toUiState("communities")
    val vaultState: StateFlow<UiState<List<VaultItem>>> = socialRepo.observeVaultItems(currentUserId).toUiState("vault")
    val scheduledState: StateFlow<UiState<List<ScheduledMessage>>> = socialRepo.observeScheduledMessages(currentUserId).toUiState("scheduled")
    val payLedgerState: StateFlow<UiState<List<PayLedgerEntry>>> = socialRepo.observePayLedger(currentUserId).toUiState("pay_ledger")

    // AI Assistant States
    private val _aiMessages = MutableStateFlow<List<AiAssistantMessage>>(emptyList())
    val aiMessages: StateFlow<List<AiAssistantMessage>> = _aiMessages.asStateFlow()

    private val _aiLoading = MutableStateFlow(false)
    val aiLoading: StateFlow<Boolean> = _aiLoading.asStateFlow()

    private val _aiError = MutableStateFlow<String?>(null)
    val aiError: StateFlow<String?> = _aiError.asStateFlow()

    private val _translationState = MutableStateFlow<UiState<String>?>(null)
    val translationState: StateFlow<UiState<String>?> = _translationState.asStateFlow()

    private val _voiceTranscriptState = MutableStateFlow<UiState<String>?>(null)
    val voiceTranscriptState: StateFlow<UiState<String>?> = _voiceTranscriptState.asStateFlow()

    private val _chatSummaryState = MutableStateFlow<UiState<String>?>(null)
    val chatSummaryState: StateFlow<UiState<String>?> = _chatSummaryState.asStateFlow()

    private val _replySuggestionsState = MutableStateFlow<UiState<List<String>>?>(null)
    val replySuggestionsState: StateFlow<UiState<List<String>>?> = _replySuggestionsState.asStateFlow()

    private val _inlineTranslations = MutableStateFlow<Map<String, String>>(emptyMap())
    val inlineTranslations: StateFlow<Map<String, String>> = _inlineTranslations.asStateFlow()

    private val _toolsBanner = MutableStateFlow<String?>(null)
    val toolsBanner: StateFlow<String?> = _toolsBanner.asStateFlow()

    private val _vaultProgress = MutableStateFlow<Float?>(null)
    val vaultProgress: StateFlow<Float?> = _vaultProgress.asStateFlow()

    private var aiStreamJob: Job? = null

    fun clearToolsBanner() { _toolsBanner.value = null }
    fun clearAiError() { _aiError.value = null }
    fun clearSummary() { _chatSummaryState.value = null }
    fun clearReplySuggestions() { _replySuggestionsState.value = null }

    // --- AI Actions (Firebase AI Logic) ---

    fun askAiAssistant(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank() || _aiLoading.value) return
        val historySnapshot = _aiMessages.value
        val userMsg = AiAssistantMessage(id = UUID.randomUUID().toString(), isUser = true, text = clean)
        val botId = UUID.randomUUID().toString()
        val placeholder = AiAssistantMessage(id = botId, isUser = false, text = "", isStreaming = true)
        _aiMessages.value = historySnapshot + userMsg + placeholder
        _aiLoading.value = true
        _aiError.value = null

        aiStreamJob?.cancel()
        aiStreamJob = viewModelScope.launch {
            try {
                aiRepo.streamAssistantReply(historySnapshot, clean).collect { partial ->
                    _aiMessages.update { list ->
                        list.map { if (it.id == botId) it.copy(text = partial, isStreaming = true) else it }
                    }
                }
                _aiMessages.update { list ->
                    list.map { if (it.id == botId) it.copy(isStreaming = false) else it }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI Assistant error", e)
                val msg = e.localizedMessage ?: "ChatBee AI error occurred."
                _aiError.value = msg
                _aiMessages.update { list -> list.filterNot { it.id == botId && it.text.isBlank() } }
            } finally {
                _aiLoading.value = false
            }
        }
    }

    fun translateStandalone(text: String, targetLang: String) {
        if (text.isBlank()) return
        _translationState.value = UiState.Loading
        viewModelScope.launch {
            aiRepo.translateText(text, targetLang)
                .onSuccess { _translationState.value = UiState.Success(it) }
                .onFailure { _translationState.value = UiState.Error(it.localizedMessage ?: "Translation failed") }
        }
    }

    fun translateMessageInline(messageId: String, plaintext: String, targetLang: String) {
        if (plaintext.isBlank()) return
        viewModelScope.launch {
            _inlineTranslations.update { it + (messageId to "⏳ Translating...") }
            aiRepo.translateText(plaintext, targetLang)
                .onSuccess { translated -> _inlineTranslations.update { it + (messageId to translated) } }
                .onFailure { err ->
                    _inlineTranslations.update { it - messageId }
                    _toolsBanner.value = err.localizedMessage ?: "Translation failed"
                }
        }
    }

    fun summarizeChat(transcriptLines: List<String>, languageCode: String) {
        if (transcriptLines.isEmpty()) {
            _chatSummaryState.value = UiState.Error("No text messages to summarize yet.")
            return
        }
        _chatSummaryState.value = UiState.Loading
        viewModelScope.launch {
            aiRepo.summarizeConversation(transcriptLines, languageCode)
                .onSuccess { _chatSummaryState.value = UiState.Success(it) }
                .onFailure { _chatSummaryState.value = UiState.Error(it.localizedMessage ?: "Summary failed") }
        }
    }

    fun generateSmartReplies(recentLines: List<String>, draft: String, languageCode: String) {
        _replySuggestionsState.value = UiState.Loading
        viewModelScope.launch {
            aiRepo.suggestReplies(recentLines, draft, languageCode)
                .onSuccess { _replySuggestionsState.value = UiState.Success(it) }
                .onFailure {
                    _replySuggestionsState.value = UiState.Error(it.localizedMessage ?: "Could not generate suggestions")
                }
        }
    }

    fun transcribeVoiceBytes(audioBytes: ByteArray, mimeType: String = "audio/mp4") {
        _voiceTranscriptState.value = UiState.Loading
        viewModelScope.launch {
            aiRepo.transcribeVoiceAudio(audioBytes, mimeType)
                .onSuccess { _voiceTranscriptState.value = UiState.Success(it) }
                .onFailure { _voiceTranscriptState.value = UiState.Error(it.localizedMessage ?: "Transcription failed") }
        }
    }

    // --- Social: Statuses, Channels, Communities ---

    fun observeStatusComments(statusId: String): Flow<List<StatusComment>> =
        socialRepo.observeStatusComments(statusId, currentUserId)

    fun observeChannelPosts(channelId: String): Flow<List<ChannelPost>> =
        socialRepo.observeChannelPosts(channelId, currentUserId)

    fun observeCommunityTopics(communityId: String): Flow<List<CommunityTopic>> =
        socialRepo.observeCommunityTopics(communityId, currentUserId)

    fun postTextStatus(author: DirectoryProfile, text: String, bgHex: String, privacyMode: String, targetUids: List<String>) {
        viewModelScope.launch {
            socialRepo.postStatus(
                author = author,
                statusType = "text",
                textContent = text,
                bgColorHex = bgHex,
                mediaData = null,
                mediaName = null,
                privacyMode = privacyMode,
                allowedUids = if (privacyMode == "only") targetUids else emptyList(),
                excludedUids = if (privacyMode == "except") targetUids else emptyList()
            ).onSuccess { _toolsBanner.value = "Status shared for 24 hours" }
                .onFailure { _toolsBanner.value = it.localizedMessage ?: "Failed to post status" }
        }
    }

    fun postMediaStatus(author: DirectoryProfile, uri: Uri, caption: String, privacyMode: String) {
        viewModelScope.launch {
            val meta = MediaUtils.inspectUriMetadata(appCtx, uri)
            val isVideo = meta.mimeType.startsWith("video/")
            val mediaB64 = if (isVideo) {
                MediaUtils.extractVideoThumbnailBase64(appCtx, uri)
            } else {
                MediaUtils.compressUriToBase64(appCtx, uri, maxDimension = 720, quality = 74)
            }
            if (mediaB64 == null) {
                _toolsBanner.value = "Could not process selected media"
                return@launch
            }
            socialRepo.postStatus(
                author = author,
                statusType = if (isVideo) "video" else "image",
                textContent = caption,
                bgColorHex = "#111827",
                mediaData = mediaB64,
                mediaName = meta.fileName,
                privacyMode = privacyMode,
                allowedUids = emptyList(),
                excludedUids = emptyList()
            ).onSuccess { _toolsBanner.value = "Media status shared for 24h" }
                .onFailure { _toolsBanner.value = it.localizedMessage ?: "Failed to post media status" }
        }
    }

    fun toggleStatusLike(status: StatusStory) {
        viewModelScope.launch { socialRepo.toggleStatusLike(status) }
    }

    fun commentOnStatus(statusId: String, authorName: String, text: String) {
        viewModelScope.launch {
            socialRepo.addStatusComment(statusId, authorName, text)
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    fun createChannel(owner: DirectoryProfile, name: String, description: String) {
        viewModelScope.launch {
            socialRepo.createChannel(owner, name, description)
                .onSuccess { _toolsBanner.value = "Channel created" }
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    fun toggleFollowChannel(channel: BroadcastChannel) {
        viewModelScope.launch { socialRepo.toggleFollowChannel(channel) }
    }

    fun publishChannelPost(channelId: String, text: String) {
        viewModelScope.launch {
            socialRepo.publishChannelPost(channelId, text)
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    fun reactChannelPost(channelId: String, post: ChannelPost, emoji: String) {
        viewModelScope.launch { socialRepo.reactChannelPost(channelId, post, emoji) }
    }

    fun createCommunity(owner: DirectoryProfile, name: String, description: String, category: String) {
        viewModelScope.launch {
            socialRepo.createCommunity(owner, name, description, category)
                .onSuccess { _toolsBanner.value = "Community created" }
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    fun toggleJoinCommunity(community: Community) {
        viewModelScope.launch { socialRepo.toggleJoinCommunity(community) }
    }

    fun postCommunityTopic(communityId: String, authorName: String, title: String, body: String) {
        viewModelScope.launch {
            socialRepo.postCommunityTopic(communityId, authorName, title, body)
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    // --- File Vault ---

    fun addVaultNote(title: String, body: String) {
        viewModelScope.launch {
            socialRepo.saveVaultNote(title, body)
                .onSuccess { _toolsBanner.value = "Encrypted note saved in Vault" }
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    fun addVaultFile(uri: Uri) {
        viewModelScope.launch {
            _vaultProgress.value = 0.05f
            val meta = MediaUtils.inspectUriMetadata(appCtx, uri)
            socialRepo.saveVaultUriFile(
                context = appCtx,
                uri = uri,
                fileName = meta.fileName,
                mimeType = meta.mimeType,
                sizeBytes = meta.sizeBytes,
                onProgress = { _vaultProgress.value = it }
            ).onSuccess { _toolsBanner.value = "${meta.fileName} encrypted into File Vault" }
                .onFailure { _toolsBanner.value = it.localizedMessage ?: "Vault upload failed" }
            _vaultProgress.value = null
        }
    }

    fun openVaultItem(item: VaultItem, onNoteDecrypted: (String, String) -> Unit, onFileReady: (File) -> Unit) {
        viewModelScope.launch {
            if (item.itemType == "note") {
                val text = CryptoManager.decryptPersonalText(item.ciphertext, item.iv, currentUserId, "vault")
                    ?: "🔒 Could not decrypt note"
                onNoteDecrypted(item.title, text)
            } else {
                _vaultProgress.value = 0.2f
                socialRepo.downloadVaultFile(appCtx, item)
                    .onSuccess { onFileReady(it) }
                    .onFailure { _toolsBanner.value = it.localizedMessage ?: "Vault decrypt failed" }
                _vaultProgress.value = null
            }
        }
    }

    fun deleteVaultItem(itemId: String) {
        viewModelScope.launch { socialRepo.deleteVaultItem(itemId) }
    }

    fun saveMessageFileToVault(title: String, mime: String, file: File) {
        viewModelScope.launch {
            val uri = Uri.fromFile(file)
            socialRepo.saveVaultUriFile(appCtx, uri, title, mime, file.length())
                .onSuccess { _toolsBanner.value = "Saved \"$title\" to File Vault" }
                .onFailure { _toolsBanner.value = it.localizedMessage }
        }
    }

    // --- Message Scheduler & Automatic Dispatch ---

    fun scheduleMessage(chatId: String, recipientName: String, plaintext: String, delayMinutes: Long) {
        val targetMs = System.currentTimeMillis() + delayMinutes.coerceAtLeast(1L) * 60_000L
        viewModelScope.launch {
            socialRepo.scheduleMessage(chatId, recipientName, plaintext, targetMs)
                .onSuccess { _toolsBanner.value = "Scheduled for +${delayMinutes}m" }
                .onFailure { _toolsBanner.value = it.localizedMessage ?: "Scheduling failed" }
        }
    }

    fun cancelScheduledMessage(schedId: String) {
        viewModelScope.launch { socialRepo.updateScheduledStatus(schedId, "cancelled") }
    }

    fun startSchedulerDispatcher(
        getConversations: () -> List<Conversation>,
        getDirectory: () -> Map<String, DirectoryProfile>,
        getKeyPair: () -> IdentityKeyPair?
    ) {
        viewModelScope.launch {
            while (isActive) {
                delay(15_000L)
                val pending = (scheduledState.value as? UiState.Success)?.data
                    ?.filter { it.status == "pending" && (it.scheduledFor?.toDate()?.time ?: Long.MAX_VALUE) <= System.currentTimeMillis() }
                    .orEmpty()
                val myKeys = getKeyPair() ?: continue
                val convs = getConversations().associateBy { it.id }
                val dir = getDirectory()
                val myName = dir[currentUserId]?.displayName ?: "Me"
                for (item in pending) {
                    val conv = convs[item.chatId] ?: continue
                    val plain = CryptoManager.decryptPersonalText(item.encryptedPayload, item.iv, currentUserId, "scheduler") ?: continue
                    val peerUid = conv.memberUids.firstOrNull { it != currentUserId }
                    val peerPub = peerUid?.let { dir[it]?.publicKey }
                    val groupKey = conv.wrappedGroupKeys?.get(currentUserId)?.let { wrapped ->
                        dir[conv.createdBy]?.publicKey?.let { creatorPub ->
                            CryptoManager.unwrapGroupKey(wrapped, myKeys.privateKeyBase64, creatorPub)
                        }
                    }
                    coreRepo.sendMessage(conv, myName, myKeys, peerPub, groupKey, plain)
                        .onSuccess { socialRepo.updateScheduledStatus(item.id, "sent") }
                }
            }
        }
    }

    // --- ChatBee Pay Ledger ---

    fun addPayLedgerEntry(counterpartyUid: String, counterpartyName: String, amountBdt: Double, direction: String, note: String) {
        viewModelScope.launch {
            socialRepo.addPayLedgerEntry(counterpartyUid, counterpartyName, amountBdt, direction, note)
                .onSuccess { _toolsBanner.value = "Recorded in ChatBee Pay Ledger" }
                .onFailure { _toolsBanner.value = it.localizedMessage ?: "Invalid entry" }
        }
    }

    fun updatePayLedgerStatus(entryId: String, status: String) {
        viewModelScope.launch { socialRepo.updatePayLedgerStatus(entryId, status) }
    }

    private companion object {
        const val TAG = "ChatBeeToolsVM"
    }
}
