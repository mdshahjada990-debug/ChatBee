package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

data class AiAssistantMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)

class ChatBeeAiRepository {

    private fun buildModel(modelName: String, level: ThinkingLevel, systemText: String): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(systemText) }
        )

    private val primaryChatModel by lazy {
        buildModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            systemText = "You are ChatBee AI, a helpful bilingual assistant fluent in Bengali (বাংলা) and English. " +
                "Be concise, accurate, friendly, and directly answer in the language the user writes in."
        )
    }

    private val fallbackChatModel by lazy {
        buildModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemText = "You are ChatBee AI, a helpful bilingual assistant fluent in Bengali (বাংলা) and English. " +
                "Be concise, accurate, friendly, and directly answer in the language the user writes in."
        )
    }

    private val primaryFastModel by lazy {
        buildModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            systemText = "You are a precise bilingual Bengali/English messaging assistant. Output clean plain text with no markdown bloat."
        )
    }

    private val fallbackFastModel by lazy {
        buildModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            systemText = "You are a precise bilingual Bengali/English messaging assistant. Output clean plain text with no markdown bloat."
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryFastModel,
        fallback: GenerativeModel = fallbackFastModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary Gemini model timed out after ${PRIMARY_TIMEOUT_MS}ms; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary Gemini model transient failure; switching to fallback", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamAssistantReply(
        history: List<AiAssistantMessage>,
        userPrompt: String
    ): Flow<String> = flow {
        val contents = buildList {
            for (msg in history.takeLast(12)) {
                if (msg.text.isNotBlank()) {
                    add(
                        content(role = if (msg.isUser) "user" else "model") {
                            text(msg.text)
                        }
                    )
                }
            }
            add(content(role = "user") { text(userPrompt) })
        }

        val full = runWithFallback(primaryChatModel, fallbackChatModel) { model ->
            val sb = StringBuilder()
            model.generateContentStream(contents).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                    emit(sb.toString())
                }
            }
            sb.toString()
        }
        if (full.isBlank()) {
            throw IllegalStateException("AI model returned an empty response.")
        }
    }

    suspend fun translateText(text: String, targetLanguage: String): Result<String> {
        return try {
            val langLabel = if (targetLanguage == "bn") "Bengali (বাংলা)" else "English"
            val prompt = "Translate the following message naturally into $langLabel. Return ONLY the translated text without quotes or explanations:\n\n$text"
            val result = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            require(result.isNotBlank()) { "Empty translation from Gemini" }
            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Translation timed out", e)
            Result.failure(IllegalStateException("AI translation timed out. Please try again."))
        } catch (e: Exception) {
            Log.e(TAG, "Translation failed", e)
            Result.failure(e)
        }
    }

    suspend fun summarizeConversation(transcriptLines: List<String>, languageCode: String): Result<String> {
        return try {
            val outputLang = if (languageCode == "bn") "Bengali (বাংলা)" else "English"
            val transcript = transcriptLines.takeLast(35).joinToString("\n")
            val prompt = "Summarize the key points, decisions, and action items from this chat conversation in 3-5 concise bullet points in $outputLang:\n\n$transcript"
            val summary = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            require(summary.isNotBlank()) { "Empty summary from Gemini" }
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Summary timed out", e)
            Result.failure(IllegalStateException("Chat summary timed out. Please try again."))
        } catch (e: Exception) {
            Log.e(TAG, "Summary failed", e)
            Result.failure(e)
        }
    }

    suspend fun suggestReplies(recentLines: List<String>, draft: String, languageCode: String): Result<List<String>> {
        return try {
            val langHint = if (languageCode == "bn") "Bengali (বাংলা) or natural Banglish/English matching the conversation" else "English"
            val contextBlock = recentLines.takeLast(6).joinToString("\n")
            val prompt = if (draft.isNotBlank()) {
                "Given the recent chat context:\n$contextBlock\n\nImprove and offer 3 short natural ways to send this draft in $langHint: \"$draft\". Return exactly 3 lines, one option per line, no numbering or quotes."
            } else {
                "Given the recent chat context:\n$contextBlock\n\nSuggest 3 short, polite, natural quick replies in $langHint. Return exactly 3 lines, one reply per line, no numbering or quotes."
            }
            val raw = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            val lines = raw.lines()
                .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                .filter { it.isNotBlank() }
                .take(3)
            require(lines.isNotEmpty()) { "No reply suggestions returned" }
            Result.success(lines)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Reply suggestions timed out", e)
            Result.failure(IllegalStateException("AI suggestion timed out."))
        } catch (e: Exception) {
            Log.e(TAG, "Reply suggestions failed", e)
            Result.failure(e)
        }
    }

    suspend fun transcribeVoiceAudio(audioBytes: ByteArray, mimeType: String = "audio/mp4"): Result<String> {
        return try {
            require(audioBytes.isNotEmpty()) { "Recorded audio was empty" }
            val inputContent: Content = content {
                inlineData(audioBytes, mimeType)
                text(
                    "Transcribe this voice message accurately in its original language (Bengali or English). " +
                        "Return ONLY the spoken transcript with proper punctuation, no extra commentary."
                )
            }
            val transcript = runWithFallback { model ->
                val sb = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    chunk.text?.let { sb.append(it) }
                }
                sb.toString().trim()
            }
            require(transcript.isNotBlank()) { "Could not transcribe any speech from audio." }
            Result.success(transcript)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Voice transcription timed out", e)
            Result.failure(IllegalStateException("Voice transcription timed out."))
        } catch (e: Exception) {
            Log.e(TAG, "Voice transcription failed", e)
            Result.failure(e)
        }
    }

    private companion object {
        const val TAG = "ChatBeeAI"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand",
            "resource exhausted", "resource_exhausted", "quota",
            "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
