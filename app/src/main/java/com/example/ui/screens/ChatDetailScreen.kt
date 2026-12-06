package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.Settings
import android.util.Base64
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Summarize
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.ChatMessage
import com.example.data.model.Conversation
import com.example.data.model.DirectoryProfile
import com.example.data.model.UiState
import com.example.ui.components.AvatarView
import com.example.ui.components.ChatAttachmentSheet
import com.example.ui.components.MessageActionsBottomSheet
import com.example.ui.components.MessageBubble
import com.example.ui.theme.IncomingBubbleDark
import com.example.ui.theme.IncomingBubbleLight
import com.example.ui.theme.OutgoingBubbleDark
import com.example.ui.theme.OutgoingBubbleLight
import com.example.ui.viewmodel.ConversationDisplay
import com.example.util.BartaStrings
import com.example.util.LocationHelper
import com.example.util.MediaUtils
import com.example.util.VoiceNotePlayer
import com.example.util.VoiceNoteRecorder
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatDetailScreen(
    strings: BartaStrings,
    currentUserId: String,
    themeMode: String,
    display: ConversationDisplay,
    allConversations: List<Conversation>,
    directoryMap: Map<String, DirectoryProfile>,
    blockedUids: List<String>,
    messagesState: UiState<List<ChatMessage>>,
    uploadProgress: Float?,
    downloadProgressMap: Map<String, Float>,
    downloadedFilesMap: Map<String, File>,
    expandedLongTextsMap: Map<String, String>,
    inlineTranslationsMap: Map<String, String>,
    chatSummaryState: UiState<String>?,
    replySuggestionsState: UiState<List<String>>?,
    voiceTranscriptState: UiState<String>?,
    decryptMessage: (ChatMessage, Conversation, Map<String, DirectoryProfile>) -> String,
    onBack: () -> Unit,
    onSendMessage: (
        plaintext: String,
        messageType: String,
        mediaData: String?,
        mediaName: String?,
        mediaMime: String?,
        mediaSizeBytes: Long,
        replyToId: String?
    ) -> Unit,
    onSendMediaOrFileUri: (uri: Uri, caption: String, forceDocument: Boolean, replyToId: String?) -> Unit,
    onDownloadAttachment: (ChatMessage, (File) -> Unit) -> Unit,
    onLoadFullLongText: (ChatMessage) -> Unit,
    onMarkRead: (List<ChatMessage>) -> Unit,
    onTypingChanged: (Boolean) -> Unit,
    onStartVoiceCall: (DirectoryProfile) -> Unit,
    onStartVideoCall: (DirectoryProfile) -> Unit,
    onStartGroupVideoCall: () -> Unit,
    onEditMessage: (ChatMessage, String) -> Unit,
    onDeleteMessage: (ChatMessage) -> Unit,
    onToggleReaction: (ChatMessage, String) -> Unit,
    onForwardMessage: (Conversation, String, String) -> Unit,
    onTranslateMessage: (ChatMessage, String, String) -> Unit,
    onSendLiveLocation: () -> Unit,
    onScheduleMessage: (String, Long) -> Unit,
    onSetDisappearingTimer: (Long) -> Unit,
    onSummarizeChat: (List<String>) -> Unit,
    onClearSummary: () -> Unit,
    onGenerateSmartReplies: (List<String>, String) -> Unit,
    onTranscribeVoiceBytes: (ByteArray, String) -> Unit,
    onSaveFileToVault: (String, String, File) -> Unit,
    onToggleBlockPeer: (DirectoryProfile, Boolean) -> Unit,
    onReportPeer: (DirectoryProfile, String, String) -> Unit
) {
    val context = LocalContext.current
    val conv = display.conversation
    val listState = rememberLazyListState()

    var textInput by remember { mutableStateOf("") }
    var replyTarget by remember { mutableStateOf<ChatMessage?>(null) }
    var actionTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var editTargetMessage by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardPayload by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showSafetyDialog by remember { mutableStateOf(false) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var showDisappearingDialog by remember { mutableStateOf(false) }
    var showTopMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showVoiceToTextDialog by remember { mutableStateOf(false) }
    var previewImageBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var previewImageFile by remember { mutableStateOf<Pair<File, String>?>(null) }
    var previewVideoFile by remember { mutableStateOf<Pair<File, String>?>(null) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var isPermissionError by remember { mutableStateOf(false) }
    var pendingMicAction by remember { mutableStateOf("voice_note") }

    val voiceRecorder = remember { VoiceNoteRecorder(context) }
    val voicePlayer = remember { VoiceNotePlayer(context) }
    var isRecordingVoice by remember { mutableStateOf(false) }
    var isRecordingDictation by remember { mutableStateOf(false) }
    var playingMessageId by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            voiceRecorder.stopAndDiscard()
            voicePlayer.stop()
            onTypingChanged(false)
        }
    }

    val mediaPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onSendMediaOrFileUri(uri, textInput.trim(), false, replyTarget?.id)
            textInput = ""
            replyTarget = null
            onTypingChanged(false)
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            onSendMediaOrFileUri(uri, textInput.trim(), true, replyTarget?.id)
            textInput = ""
            replyTarget = null
            onTypingChanged(false)
        }
    }

    val fallbackFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            onSendMediaOrFileUri(uri, textInput.trim(), true, replyTarget?.id)
            textInput = ""
            replyTarget = null
            onTypingChanged(false)
        }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val ok = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            onSendLiveLocation()
        } else {
            isPermissionError = true
            mediaError = "Location permission is required to share GPS location. Enable it in App Settings if needed."
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            if (pendingMicAction == "dictation") {
                if (voiceRecorder.startRecording()) isRecordingDictation = true
            } else {
                if (voiceRecorder.startRecording()) isRecordingVoice = true
            }
        } else {
            isPermissionError = true
            mediaError = "Microphone permission is required for voice messages. Enable it in App Settings if needed."
        }
    }

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            onMarkRead(messages)
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val isDark = themeMode == "amoled" || themeMode == "dark" ||
        (themeMode == "system" && isSystemInDarkTheme())
    val outgoingColor = if (isDark) OutgoingBubbleDark else OutgoingBubbleLight
    val incomingColor = if (isDark) IncomingBubbleDark else IncomingBubbleLight

    val callTarget = display.peerProfile
        ?: conv.memberUids.firstOrNull { it != currentUserId }?.let { directoryMap[it] }
    val isPeerBlocked = callTarget != null && callTarget.userId in blockedUids

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { showSafetyDialog = true }
                    ) {
                        AvatarView(
                            name = display.title,
                            avatarData = display.avatarData,
                            size = 40.dp,
                            isOnline = display.isOnline,
                            isGroup = conv.chatType == "group"
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = display.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val peerTyping = conv.typingUids.any { it != currentUserId }
                            Text(
                                text = when {
                                    peerTyping -> "typing..."
                                    conv.chatType == "group" -> "${conv.memberUids.size} members • E2EE"
                                    display.isOnline -> "Online • Encrypted"
                                    else -> if (conv.disappearingSeconds > 0L) "⏱ Disappearing • E2EE" else "End-to-End Encrypted"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (peerTyping || display.isOnline) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("chat_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (conv.chatType == "group") {
                        IconButton(onClick = onStartGroupVideoCall, modifier = Modifier.testTag("group_video_call_button")) {
                            Icon(Icons.Filled.Videocam, contentDescription = strings.groupVideoCall)
                        }
                    } else if (callTarget != null) {
                        IconButton(onClick = { onStartVoiceCall(callTarget) }, modifier = Modifier.testTag("voice_call_button")) {
                            Icon(Icons.Filled.Call, contentDescription = strings.voiceCall)
                        }
                        IconButton(onClick = { onStartVideoCall(callTarget) }, modifier = Modifier.testTag("video_call_button")) {
                            Icon(Icons.Filled.Videocam, contentDescription = strings.videoCall)
                        }
                    }

                    Box {
                        IconButton(onClick = { showTopMenu = true }, modifier = Modifier.testTag("chat_more_menu")) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Chat Options")
                        }
                        DropdownMenu(expanded = showTopMenu, onDismissRequest = { showTopMenu = false }) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Summarize, contentDescription = null) },
                                text = { Text(strings.summarizeChat) },
                                onClick = {
                                    showTopMenu = false
                                    val lines = messages.filter { !it.isDeleted }.takeLast(35).map { m ->
                                        "${m.senderName}: ${expandedLongTextsMap[m.id] ?: decryptMessage(m, conv, directoryMap)}"
                                    }
                                    onSummarizeChat(lines)
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Timer, contentDescription = null) },
                                text = { Text(strings.disappearingMessages) },
                                onClick = { showTopMenu = false; showDisappearingDialog = true }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Filled.Security, contentDescription = null) },
                                text = { Text(strings.safetyCode) },
                                onClick = { showTopMenu = false; showSafetyDialog = true }
                            )
                            if (callTarget != null) {
                                DropdownMenuItem(
                                    text = { Text(if (isPeerBlocked) "Unblock ${callTarget.displayName}" else "Block ${callTarget.displayName}") },
                                    onClick = { showTopMenu = false; onToggleBlockPeer(callTarget, isPeerBlocked) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Report ${callTarget.displayName}") },
                                    onClick = { showTopMenu = false; showReportDialog = true }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_chat_wallpaper),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().alpha(if (isDark) 0.35f else 0.08f)
            )

            Column(modifier = Modifier.fillMaxSize()) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                                .clickable { showSafetyDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = strings.e2eeNotice,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }

                    items(messages, key = { it.id.ifBlank { "${it.senderId}_${it.ciphertext.hashCode()}" } }) { msg ->
                        val isMe = msg.senderId == currentUserId
                        val decrypted = remember(msg.id, msg.ciphertext, msg.iv, msg.isDeleted, expandedLongTextsMap[msg.id]) {
                            expandedLongTextsMap[msg.id] ?: decryptMessage(msg, conv, directoryMap)
                        }
                        val quotedMsg = remember(msg.replyToMessageId, messages) {
                            msg.replyToMessageId?.let { rid -> messages.firstOrNull { it.id == rid } }
                        }
                        val quotedPreview = quotedMsg?.let { decryptMessage(it, conv, directoryMap) }

                        MessageBubble(
                            msg = msg,
                            decryptedText = decrypted,
                            quotedPreview = quotedPreview,
                            inlineTranslation = inlineTranslationsMap[msg.id],
                            isMe = isMe,
                            isGroup = conv.chatType == "group",
                            bubbleColor = if (isMe) outgoingColor else incomingColor,
                            isPlayingVoice = playingMessageId == msg.id,
                            downloadProgress = downloadProgressMap[msg.id],
                            downloadedFile = downloadedFilesMap[msg.id],
                            isLongTextLoaded = expandedLongTextsMap.containsKey(msg.id),
                            onOpenActions = { actionTargetMessage = msg },
                            onLoadFullLongText = { onLoadFullLongText(msg) },
                            onImageClick = { inlineBmp ->
                                if (msg.hasChunkedPayload) {
                                    onDownloadAttachment(msg) { file ->
                                        val fullBmp = BitmapFactory.decodeFile(file.absolutePath)
                                        if (fullBmp != null) {
                                            previewImageBitmap = fullBmp
                                            previewImageFile = file to (msg.mediaMime ?: "image/*")
                                        } else {
                                            MediaUtils.openOrShareFile(context, file, msg.mediaMime ?: "image/*")
                                        }
                                    }
                                } else if (inlineBmp != null) {
                                    previewImageBitmap = inlineBmp
                                    previewImageFile = null
                                }
                            },
                            onVideoClick = {
                                onDownloadAttachment(msg) { file ->
                                    previewVideoFile = file to (msg.mediaMime ?: "video/mp4")
                                }
                            },
                            onPlayVoice = { base64Audio ->
                                if (playingMessageId == msg.id) {
                                    voicePlayer.stop()
                                    playingMessageId = null
                                } else {
                                    playingMessageId = msg.id
                                    voicePlayer.playBase64(base64Audio) { playingMessageId = null }
                                }
                            },
                            onOpenFile = {
                                if (msg.hasChunkedPayload) {
                                    onDownloadAttachment(msg) { file ->
                                        MediaUtils.openOrShareFile(context, file, msg.mediaMime ?: "application/octet-stream")
                                    }
                                } else if (!msg.mediaData.isNullOrBlank()) {
                                    runCatching {
                                        val bytes = Base64.decode(msg.mediaData, Base64.NO_WRAP)
                                        val outFile = File(context.cacheDir, (msg.mediaName ?: "file").replace(Regex("[^a-zA-Z0-9._-]"), "_"))
                                        outFile.writeBytes(bytes)
                                        MediaUtils.openOrShareFile(context, outFile, msg.mediaMime ?: "application/octet-stream")
                                    }
                                }
                            },
                            onOpenLocation = { lat, lng, label ->
                                LocationHelper.openInMaps(context, lat, lng, label)
                            }
                        )
                    }
                }

                // AI Smart Replies / Writing Assistant Bar
                if (replySuggestionsState != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        when (replySuggestionsState) {
                            is UiState.Loading -> {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Generating AI suggestions...", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            is UiState.Error -> Text(replySuggestionsState.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(10.dp))
                            is UiState.Success -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    replySuggestionsState.data.forEach { suggestion ->
                                        FilterChip(
                                            selected = false,
                                            onClick = { textInput = suggestion },
                                            label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (uploadProgress != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Encrypting & uploading chunks...", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text("${(uploadProgress * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            LinearProgressIndicator(progress = { uploadProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }

                if (replyTarget != null) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Replying to ${replyTarget!!.senderName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(decryptMessage(replyTarget!!, conv, directoryMap), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { replyTarget = null }) { Icon(Icons.Filled.Close, contentDescription = "Cancel reply") }
                        }
                    }
                }

                // Composer Row
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { showAttachSheet = true },
                            modifier = Modifier.testTag("attach_tools_button")
                        ) {
                            Icon(Icons.Filled.AddCircleOutline, contentDescription = "Attachments & Tools", tint = MaterialTheme.colorScheme.primary)
                        }

                        IconButton(
                            onClick = { filePicker.launch(arrayOf("*/*")) },
                            modifier = Modifier.testTag("attach_file_button")
                        ) {
                            Icon(Icons.Filled.AttachFile, contentDescription = "Attach any file", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        OutlinedTextField(
                            value = textInput,
                            onValueChange = {
                                textInput = it
                                onTypingChanged(it.isNotBlank())
                            },
                            placeholder = {
                                Text(
                                    text = if (isRecordingVoice) "Recording voice note..." else strings.typeMessage,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = {
                                        val recent = messages.filter { !it.isDeleted }.takeLast(6).map { m ->
                                            "${m.senderName}: ${decryptMessage(m, conv, directoryMap)}"
                                        }
                                        onGenerateSmartReplies(recent, textInput.trim())
                                    },
                                    modifier = Modifier.testTag("ai_reply_suggest_button")
                                ) {
                                    Icon(Icons.Filled.AutoAwesome, contentDescription = "AI reply suggestions", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            },
                            maxLines = 4,
                            shape = RoundedCornerShape(24.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedBorderColor = MaterialTheme.colorScheme.primary,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier.weight(1f).testTag("message_input_field")
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        if (textInput.isNotBlank()) {
                            Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape, modifier = Modifier.size(48.dp)) {
                                IconButton(
                                    onClick = {
                                        val msgText = textInput.trim()
                                        if (msgText.isNotEmpty()) {
                                            onSendMessage(msgText, "text", null, null, null, 0L, replyTarget?.id)
                                            textInput = ""
                                            replyTarget = null
                                            onTypingChanged(false)
                                        }
                                    },
                                    modifier = Modifier.testTag("send_message_button")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = MaterialTheme.colorScheme.onPrimary)
                                }
                            }
                        } else {
                            Surface(
                                color = if (isRecordingVoice) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primaryContainer,
                                shape = CircleShape,
                                modifier = Modifier.size(48.dp)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (isRecordingVoice) {
                                            isRecordingVoice = false
                                            val encoded = voiceRecorder.stopAndEncode()
                                            if (encoded != null) {
                                                onSendMessage(
                                                    "🎤 Voice Note",
                                                    "voice",
                                                    encoded.base64Data,
                                                    encoded.fileName,
                                                    encoded.mimeType,
                                                    encoded.sizeBytes,
                                                    replyTarget?.id
                                                )
                                                replyTarget = null
                                            }
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                if (voiceRecorder.startRecording()) isRecordingVoice = true
                                            } else {
                                                pendingMicAction = "voice_note"
                                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("voice_record_button")
                                ) {
                                    Icon(
                                        imageVector = if (isRecordingVoice) Icons.Filled.Stop else Icons.Filled.Mic,
                                        contentDescription = if (isRecordingVoice) "Stop & Send" else "Record voice note",
                                        tint = if (isRecordingVoice) Color.White else MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAttachSheet) {
        ChatAttachmentSheet(
            onDismiss = { showAttachSheet = false },
            onPickPhotoVideo = {
                mediaPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onPickDocumentOpenDoc = { filePicker.launch(arrayOf("*/*")) },
            onPickAnyGetContent = { fallbackFilePicker.launch("*/*") },
            onSendLiveLocation = {
                if (LocationHelper.hasLocationPermission(context)) onSendLiveLocation()
                else locationPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            },
            onScheduleMessage = { showScheduleDialog = true },
            onAiVoiceToText = { showVoiceToTextDialog = true }
        )
    }

    val targetMsg = actionTargetMessage
    if (targetMsg != null) {
        val plain = expandedLongTextsMap[targetMsg.id] ?: decryptMessage(targetMsg, conv, directoryMap)
        val cachedFile = downloadedFilesMap[targetMsg.id]
        MessageActionsBottomSheet(
            msg = targetMsg,
            isMe = targetMsg.senderId == currentUserId,
            canSaveToVault = cachedFile != null && targetMsg.messageType == "file",
            onDismiss = { actionTargetMessage = null },
            onReact = { emoji -> onToggleReaction(targetMsg, emoji) },
            onReply = { replyTarget = targetMsg },
            onEdit = { editTargetMessage = targetMsg },
            onDelete = { onDeleteMessage(targetMsg) },
            onForward = { forwardPayload = plain to targetMsg.senderName },
            onTranslate = { lang -> onTranslateMessage(targetMsg, plain, lang) },
            onSaveToVault = {
                if (cachedFile != null) {
                    onSaveFileToVault(targetMsg.mediaName ?: cachedFile.name, targetMsg.mediaMime ?: "application/octet-stream", cachedFile)
                }
            }
        )
    }

    val editMsg = editTargetMessage
    if (editMsg != null) {
        var editedText by remember(editMsg.id) { mutableStateOf(decryptMessage(editMsg, conv, directoryMap)) }
        AlertDialog(
            onDismissRequest = { editTargetMessage = null },
            title = { Text("Edit Message") },
            text = {
                OutlinedTextField(value = editedText, onValueChange = { editedText = it }, maxLines = 4, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                Button(enabled = editedText.isNotBlank(), onClick = {
                    onEditMessage(editMsg, editedText.trim())
                    editTargetMessage = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editTargetMessage = null }) { Text("Cancel") } }
        )
    }

    val fwd = forwardPayload
    if (fwd != null) {
        val targets = remember(allConversations, conv.id) { allConversations.filter { it.id != conv.id } }
        AlertDialog(
            onDismissRequest = { forwardPayload = null },
            title = { Text("Forward Message To...") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (targets.isEmpty()) Text("No other conversations available yet.")
                    targets.forEach { dest ->
                        val peerUid = dest.memberUids.firstOrNull { it != currentUserId }
                        val destName = if (dest.chatType == "group") dest.title else (directoryMap[peerUid]?.displayName ?: "ChatBee Contact")
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                onForwardMessage(dest, fwd.first, fwd.second)
                                forwardPayload = null
                            }
                        ) {
                            Text(destName, modifier = Modifier.padding(12.dp), fontWeight = FontWeight.Medium)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { forwardPayload = null }) { Text("Close") } }
        )
    }

    if (showScheduleDialog) {
        var schedText by remember { mutableStateOf(textInput) }
        var delayMin by remember { mutableLongStateOf(5L) }
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text("Schedule Encrypted Message") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = schedText, onValueChange = { schedText = it }, label = { Text("Message") }, maxLines = 3)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1L to "1 min", 5L to "5 min", 30L to "30 min", 60L to "1 hr").forEach { (m, lbl) ->
                            FilterChip(selected = delayMin == m, onClick = { delayMin = m }, label = { Text(lbl) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(enabled = schedText.isNotBlank(), onClick = {
                    onScheduleMessage(schedText.trim(), delayMin)
                    if (schedText.trim() == textInput.trim()) textInput = ""
                    showScheduleDialog = false
                }) { Text("Schedule") }
            },
            dismissButton = { TextButton(onClick = { showScheduleDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDisappearingDialog) {
        AlertDialog(
            onDismissRequest = { showDisappearingDialog = false },
            title = { Text(strings.disappearingMessages) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0L to "Off", 86_400L to "24 Hours", 604_800L to "7 Days").forEach { (sec, lbl) ->
                        FilterChip(
                            selected = conv.disappearingSeconds == sec,
                            onClick = { onSetDisappearingTimer(sec); showDisappearingDialog = false },
                            label = { Text(lbl) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showDisappearingDialog = false }) { Text("Close") } }
        )
    }

    if (chatSummaryState != null) {
        AlertDialog(
            onDismissRequest = onClearSummary,
            title = { Text(strings.summarizeChat) },
            text = {
                when (chatSummaryState) {
                    is UiState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Summarizing encrypted chat with Gemini...")
                    }
                    is UiState.Error -> Text(chatSummaryState.message, color = MaterialTheme.colorScheme.error)
                    is UiState.Success -> Text(chatSummaryState.data)
                }
            },
            confirmButton = { TextButton(onClick = onClearSummary) { Text("Close") } }
        )
    }

    if (showVoiceToTextDialog) {
        AlertDialog(
            onDismissRequest = {
                if (isRecordingDictation) voiceRecorder.stopAndDiscard()
                isRecordingDictation = false
                showVoiceToTextDialog = false
            },
            title = { Text(strings.voiceToText) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            if (isRecordingDictation) {
                                isRecordingDictation = false
                                val encoded = voiceRecorder.stopAndEncode()
                                if (encoded != null) {
                                    onTranscribeVoiceBytes(Base64.decode(encoded.base64Data, Base64.NO_WRAP), encoded.mimeType)
                                }
                            } else {
                                val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                if (ok && voiceRecorder.startRecording()) isRecordingDictation = true
                                else {
                                    pendingMicAction = "dictation"
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        }
                    ) {
                        Icon(if (isRecordingDictation) Icons.Filled.Stop else Icons.Filled.Mic, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isRecordingDictation) "Stop & Transcribe" else "Record Speech")
                    }
                    when (voiceTranscriptState) {
                        is UiState.Loading -> CircularProgressIndicator()
                        is UiState.Error -> Text(voiceTranscriptState.message, color = MaterialTheme.colorScheme.error)
                        is UiState.Success -> Text(voiceTranscriptState.data)
                        null -> Text("Record Bengali or English speech to insert as text.")
                    }
                }
            },
            confirmButton = {
                if (voiceTranscriptState is UiState.Success) {
                    Button(onClick = {
                        textInput = (textInput + " " + voiceTranscriptState.data).trim()
                        showVoiceToTextDialog = false
                    }) { Text("Insert into Chat") }
                }
            },
            dismissButton = { TextButton(onClick = { showVoiceToTextDialog = false }) { Text("Close") } }
        )
    }

    if (showReportDialog && callTarget != null) {
        var reason by remember { mutableStateOf("Spam") }
        var details by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report ${callTarget.displayName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Spam", "Abuse", "Harassment").forEach { opt ->
                            FilterChip(selected = reason == opt, onClick = { reason = opt }, label = { Text(opt) })
                        }
                    }
                    OutlinedTextField(value = details, onValueChange = { details = it }, label = { Text("Details") })
                }
            },
            confirmButton = {
                Button(onClick = { onReportPeer(callTarget, reason, details); showReportDialog = false }) { Text("Submit Report") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
        )
    }

    if (showSafetyDialog) {
        AlertDialog(
            onDismissRequest = { showSafetyDialog = false },
            icon = { Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text(strings.safetyCode) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(strings.e2eeNotice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(14.dp))
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = display.safetyFingerprint ?: "Group AES-256-GCM Wrapped Session Key",
                            fontFamily = FontFamily.Monospace,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSafetyDialog = false }) { Text("Close") } }
        )
    }

    if (previewImageBitmap != null) {
        AlertDialog(
            onDismissRequest = { previewImageBitmap = null; previewImageFile = null },
            text = {
                Image(
                    bitmap = previewImageBitmap!!.asImageBitmap(),
                    contentDescription = "Shared photo preview",
                    modifier = Modifier.fillMaxWidth().height(360.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Fit
                )
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    previewImageFile?.let { (file, mime) ->
                        TextButton(onClick = { MediaUtils.openOrShareFile(context, file, mime) }) { Text("Save / Share") }
                    }
                    TextButton(onClick = { previewImageBitmap = null; previewImageFile = null }) { Text("Close") }
                }
            }
        )
    }

    if (previewVideoFile != null) {
        val (videoFile, videoMime) = previewVideoFile!!
        AlertDialog(
            onDismissRequest = { previewVideoFile = null },
            title = { Text(videoFile.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Box(modifier = Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black)) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoPath(videoFile.absolutePath)
                                setOnPreparedListener { mp -> mp.isLooping = false; start() }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { MediaUtils.openOrShareFile(context, videoFile, videoMime) }) { Text("Open External") }
                    TextButton(onClick = { previewVideoFile = null }) { Text("Close") }
                }
            }
        )
    }

    if (mediaError != null) {
        AlertDialog(
            onDismissRequest = { mediaError = null; isPermissionError = false },
            title = { Text(if (isPermissionError) "Permission Required" else "Attachment") },
            text = { Text(mediaError ?: "") },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isPermissionError) {
                        TextButton(onClick = {
                            mediaError = null
                            isPermissionError = false
                            runCatching {
                                val intent = Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", context.packageName, null)
                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                context.startActivity(intent)
                            }
                        }) { Text("Open Settings") }
                    }
                    TextButton(onClick = { mediaError = null; isPermissionError = false }) { Text("OK") }
                }
            }
        )
    }
}
