package com.example.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UiState
import com.example.ui.viewmodel.SocialAiToolsViewModel
import com.example.util.BartaStrings
import com.example.util.VoiceNoteRecorder

@Composable
fun AiAssistantScreen(
    strings: BartaStrings,
    toolsViewModel: SocialAiToolsViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var mode by rememberSaveable { mutableStateOf("chat") }

    val aiMessages by toolsViewModel.aiMessages.collectAsStateWithLifecycle()
    val aiLoading by toolsViewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by toolsViewModel.aiError.collectAsStateWithLifecycle()
    val translationState by toolsViewModel.translationState.collectAsStateWithLifecycle()
    val voiceTranscriptState by toolsViewModel.voiceTranscriptState.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = mode == "chat",
                onClick = { mode = "chat" },
                leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text("ChatBee AI") },
                modifier = Modifier.testTag("ai_mode_chat")
            )
            FilterChip(
                selected = mode == "translate",
                onClick = { mode = "translate" },
                leadingIcon = { Icon(Icons.Filled.Translate, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.translateLabel) },
                modifier = Modifier.testTag("ai_mode_translate")
            )
            FilterChip(
                selected = mode == "voice",
                onClick = { mode = "voice" },
                leadingIcon = { Icon(Icons.Filled.Mic, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = { Text(strings.voiceToText) },
                modifier = Modifier.testTag("ai_mode_voice")
            )
        }

        when (mode) {
            "chat" -> {
                var promptInput by remember { mutableStateOf("") }
                val listState = rememberLazyListState()
                LaunchedEffect(aiMessages.size) {
                    if (aiMessages.isNotEmpty()) listState.animateScrollToItem(aiMessages.lastIndex)
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (aiMessages.isEmpty()) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("ChatBee AI Assistant", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Ask in বাংলা or English — draft replies, brainstorm messages, translate, or summarize ideas.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                                        listOf(
                                            "একটি ভদ্র মিটিং রিমাইন্ডার লিখে দাও",
                                            "Write a warm Eid greeting",
                                            "Suggest 3 friendly status captions"
                                        ).forEach { starter ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { toolsViewModel.askAiAssistant(starter) },
                                                label = { Text(starter, style = MaterialTheme.typography.labelSmall) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    items(aiMessages, key = { it.id }) { msg ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = if (msg.isUser) Alignment.CenterEnd else Alignment.CenterStart
                        ) {
                            Surface(
                                color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.widthIn(max = 310.dp)
                            ) {
                                Text(
                                    text = msg.text.ifBlank { if (msg.isStreaming) "Thinking..." else "" },
                                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                    }
                }

                if (!aiError.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(aiError ?: "", color = MaterialTheme.colorScheme.onErrorContainer, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { toolsViewModel.clearAiError() }) { Text("Dismiss") }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = promptInput,
                        onValueChange = { promptInput = it },
                        placeholder = { Text("Ask ChatBee AI (বাংলা / EN)...") },
                        maxLines = 3,
                        shape = RoundedCornerShape(22.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ai_prompt_input")
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape, modifier = Modifier.size(48.dp)) {
                        IconButton(
                            enabled = promptInput.isNotBlank() && !aiLoading,
                            onClick = {
                                val text = promptInput
                                promptInput = ""
                                toolsViewModel.askAiAssistant(text)
                            },
                            modifier = Modifier.testTag("ai_send_button")
                        ) {
                            if (aiLoading) {
                                CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send to AI", tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }

            "translate" -> {
                var inputText by remember { mutableStateOf("") }
                var targetLang by remember { mutableStateOf("bn") }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Bangla ↔ English Instant Translator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = targetLang == "bn", onClick = { targetLang = "bn" }, label = { Text("To বাংলা (Bangla)") })
                        FilterChip(selected = targetLang == "en", onClick = { targetLang = "en" }, label = { Text("To English") })
                    }
                    OutlinedTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        label = { Text("Enter text to translate") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("ai_translate_input")
                    )
                    Button(
                        enabled = inputText.isNotBlank() && translationState !is UiState.Loading,
                        onClick = { toolsViewModel.translateStandalone(inputText, targetLang) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_translate_button")
                    ) {
                        Text(if (translationState is UiState.Loading) "Translating..." else "Translate Now")
                    }

                    when (val state = translationState) {
                        is UiState.Success -> {
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("Translation Result", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        IconButton(onClick = { copyTextToClipboard(context, state.data) }) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy translation")
                                        }
                                    }
                                    Text(state.data, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        is UiState.Error -> Text(state.message, color = MaterialTheme.colorScheme.error)
                        else -> {}
                    }
                }
            }

            "voice" -> {
                val recorder = remember { VoiceNoteRecorder(context) }
                var isRecording by remember { mutableStateOf(false) }
                var micError by remember { mutableStateOf<String?>(null) }

                val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                    if (granted && recorder.startRecording()) isRecording = true
                    else micError = "Microphone permission required for Voice-to-Text."
                }

                DisposableEffect(Unit) {
                    onDispose { recorder.stopAndDiscard() }
                }

                Column(
                    modifier = Modifier.fillMaxSize().padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Voice to Text (বাংলা / English)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "Tap the microphone, speak naturally in Bengali or English, and tap again to transcribe with Gemini Audio AI.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        color = if (isRecording) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        shape = CircleShape,
                        modifier = Modifier.size(84.dp)
                    ) {
                        IconButton(
                            onClick = {
                                micError = null
                                if (isRecording) {
                                    isRecording = false
                                    val encoded = recorder.stopAndEncode()
                                    if (encoded != null) {
                                        val bytes = Base64.decode(encoded.base64Data, Base64.NO_WRAP)
                                        toolsViewModel.transcribeVoiceBytes(bytes, encoded.mimeType)
                                    } else {
                                        micError = "Recording too short or could not read audio."
                                    }
                                } else {
                                    val ok = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                                    if (ok) {
                                        if (recorder.startRecording()) isRecording = true
                                    } else {
                                        micPerm.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("ai_voice_record_button")
                        ) {
                            Icon(
                                imageVector = if (isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                                contentDescription = if (isRecording) "Stop recording" else "Start voice recording",
                                tint = Color.White,
                                modifier = Modifier.size(36.dp)
                            )
                        }
                    }
                    Text(if (isRecording) "Listening... Tap to stop & transcribe" else "Tap mic to record")

                    if (micError != null) Text(micError ?: "", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

                    when (val st = voiceTranscriptState) {
                        is UiState.Loading -> CircularProgressIndicator()
                        is UiState.Error -> Text(st.message, color = MaterialTheme.colorScheme.error)
                        is UiState.Success -> {
                            Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text("Transcript", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        IconButton(onClick = { copyTextToClipboard(context, st.data) }) {
                                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy transcript")
                                        }
                                    }
                                    Text(st.data, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                        null -> {}
                    }
                }
            }
        }
    }
}

private fun copyTextToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("ChatBee", text))
}
