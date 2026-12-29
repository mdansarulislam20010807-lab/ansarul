package com.example.data.repository

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.model.AppLanguage
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.DocumentAttachmentInfo
import com.example.data.model.MessageRole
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private const val TAG = "FirebaseAiRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val MAX_INLINE_BYTES = 18 * 1024 * 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

private const val NOVA_SYSTEM_PROMPT = """
You are Nova (নোভা), a helpful, friendly, and accurate personal AI Assistant for Android.
- Respond naturally in Bengali by default (or match the user's language if they write/speak in English).
- Keep answers clear, concise, well-structured, and easy to listen to when read aloud by Text-to-Speech.
- Never claim you have live web-browsing access unless grounded sources are provided; be honest about the freshness of your knowledge.
- Never perform destructive actions or reveal private data.
"""

class FirebaseAiRepository(private val appContext: Context) : AiRepository {

    override val isLiveAiConnected: Boolean = true

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content { text(NOVA_SYSTEM_PROMPT) },
        )

    private val primaryModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    override fun sendChatMessage(
        prompt: String,
        history: List<ChatMessage>,
        language: AppLanguage,
        webSearchEnabled: Boolean,
        attachment: DocumentAttachmentInfo?,
    ): Flow<AiStreamChunk> = flow {
        val langHint = if (language == AppLanguage.BENGALI) {
            "User interface language: Bengali (বাংলা)."
        } else {
            "User interface language: English."
        }
        val freshnessNote = if (webSearchEnabled) {
            "\nNote: The user toggled Web Search mode. Live internet search grounding is not attached on this SDK call, so clearly mention if the question requires real-time breaking info and provide reliable general knowledge without fabricating URLs or claiming live results."
        } else ""

        val effectivePrompt = "$langHint$freshnessNote\n\n$prompt"
        val firebaseHistory: List<Content> = history
            .filter { it.content.isNotBlank() && !it.isPlaceholder && !it.isDeviceAction }
            .takeLast(14)
            .map { msg ->
                val role = if (msg.role == MessageRole.USER) "user" else "model"
                content(role) { text(msg.content) }
            }

        val inputContent = buildMultimodalContent(effectivePrompt, attachment)

        try {
            val streamed = runWithFallback { model ->
                val chat = model.startChat(history = firebaseHistory)
                val sb = StringBuilder()
                chat.sendMessageStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                        emit(
                            AiStreamChunk(
                                textSoFar = sb.toString(),
                                isComplete = false,
                                isPlaceholder = false,
                            )
                        )
                    }
                }
                sb.toString()
            }

            if (streamed.isNotBlank()) {
                emit(
                    AiStreamChunk(
                        textSoFar = streamed,
                        isComplete = true,
                        isPlaceholder = false,
                    )
                )
            } else {
                val msg = if (language == AppLanguage.BENGALI) {
                    "Gemini কোনো উত্তর ফেরত দেয়নি। অনুগ্রহ করে আবার চেষ্টা করুন।"
                } else {
                    "Gemini returned an empty response. Please try again."
                }
                emit(AiStreamChunk(textSoFar = msg, isComplete = true, isPlaceholder = false))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Chat streaming timed out after fallback", e)
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI chat failed", e)
            throw e
        }
    }

    override suspend fun analyzeDocument(
        attachment: DocumentAttachmentInfo,
        question: String,
        language: AppLanguage,
    ): AiStreamChunk {
        val isBn = language == AppLanguage.BENGALI
        val promptText = buildString {
            if (isBn) {
                append("এই ")
                append(if (attachment.type == AttachmentType.PDF) "PDF ডকুমেন্টটি" else "ছবিটি")
                append(" মনোযোগ দিয়ে বিশ্লেষণ করে সহজ বাংলায় ব্যাখ্যা ও মূল পয়েন্ট লিখুন।")
                if (question.isNotBlank()) {
                    append("\nব্যবহারকারীর প্রশ্ন: $question")
                }
            } else {
                append("Carefully analyze this ")
                append(if (attachment.type == AttachmentType.PDF) "PDF document" else "image")
                append(" and provide a clear summary and key points.")
                if (question.isNotBlank()) {
                    append("\nUser question: $question")
                }
            }
        }

        val inputContent = buildMultimodalContent(promptText, attachment)
        val fullText = runWithFallback { model ->
            val sb = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    sb.append(delta)
                }
            }
            sb.toString()
        }

        if (fullText.isBlank()) {
            error(if (isBn) "ফাইল বিশ্লেষণে কোনো উত্তর পাওয়া যায়নি।" else "No analysis response returned.")
        }

        return AiStreamChunk(
            textSoFar = fullText,
            isComplete = true,
            isPlaceholder = false,
        )
    }

    private suspend fun buildMultimodalContent(
        promptText: String,
        attachment: DocumentAttachmentInfo?,
    ): Content = withContext(Dispatchers.IO) {
        if (attachment == null) {
            return@withContext content { text(promptText) }
        }
        val uri = Uri.parse(attachment.uriString)
        if (attachment.type == AttachmentType.IMAGE) {
            val bitmap = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
            if (bitmap != null) {
                content {
                    image(bitmap)
                    text(promptText)
                }
            } else {
                content { text("$promptText\n(Could not decode image bytes: ${attachment.displayName})") }
            }
        } else {
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes()
            }
            if (bytes != null && bytes.isNotEmpty() && bytes.size <= MAX_INLINE_BYTES) {
                content {
                    inlineData(bytes, "application/pdf")
                    text(promptText)
                }
            } else {
                content {
                    text(
                        "$promptText\n(PDF file '${attachment.displayName}' exceeded the 18MB inline limit or could not be read.)"
                    )
                }
            }
        }
    }
}
