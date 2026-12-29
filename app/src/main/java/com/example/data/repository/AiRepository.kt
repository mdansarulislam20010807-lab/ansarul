package com.example.data.repository

import com.example.data.model.AppLanguage
import com.example.data.model.ChatMessage
import com.example.data.model.DocumentAttachmentInfo
import com.example.data.model.WebSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

data class AiStreamChunk(
    val textSoFar: String,
    val sources: List<WebSource> = emptyList(),
    val isComplete: Boolean = false,
    val isPlaceholder: Boolean = true,
)

/**
 * Single AI gateway interface for Nova AI.
 * Firebase setup was declined, so all inference currently flows through
 * [LocalPlaceholderAiRepository] returning clearly labeled sample responses.
 * When Firebase AI Logic is enabled later, drop in a FirebaseAiRepository
 * implementation without modifying UI or ViewModel layers.
 */
interface AiRepository {
    val isLiveAiConnected: Boolean

    fun sendChatMessage(
        prompt: String,
        history: List<ChatMessage>,
        language: AppLanguage,
        webSearchEnabled: Boolean,
        attachment: DocumentAttachmentInfo? = null,
    ): Flow<AiStreamChunk>

    suspend fun analyzeDocument(
        attachment: DocumentAttachmentInfo,
        question: String,
        language: AppLanguage,
    ): AiStreamChunk
}

class LocalPlaceholderAiRepository : AiRepository {

    override val isLiveAiConnected: Boolean = false

    override fun sendChatMessage(
        prompt: String,
        history: List<ChatMessage>,
        language: AppLanguage,
        webSearchEnabled: Boolean,
        attachment: DocumentAttachmentInfo?,
    ): Flow<AiStreamChunk> = flow {
        val isBn = language == AppLanguage.BENGALI
        val lower = prompt.lowercase()

        val sources = if (webSearchEnabled) {
            if (isBn) {
                listOf(
                    WebSource(
                        title = "নমুনা সূত্র — Google Search (Firebase প্রয়োজন)",
                        url = "https://firebase.google.com/docs/ai-logic",
                        snippet = "আসল ওয়েব সার্চ ও যাচাইকৃত সূত্র পেতে Firebase AI Logic চালু করুন।",
                    ),
                    WebSource(
                        title = "Android Developer Guides",
                        url = "https://developer.android.com",
                        snippet = "Android Assistant, SpeechRecognizer এবং Intent API ডকুমেন্টেশন।",
                    ),
                )
            } else {
                listOf(
                    WebSource(
                        title = "Sample Reference — Firebase AI Logic Docs",
                        url = "https://firebase.google.com/docs/ai-logic",
                        snippet = "Enable Firebase AI Logic to receive live grounded web results.",
                    ),
                    WebSource(
                        title = "Android Developer Guides",
                        url = "https://developer.android.com",
                        snippet = "Official documentation for SpeechRecognizer, TTS, and Assist intents.",
                    ),
                )
            }
        } else {
            emptyList()
        }

        val fullText = buildSampleReply(
            prompt = prompt,
            lower = lower,
            isBn = isBn,
            webSearchEnabled = webSearchEnabled,
            attachment = attachment,
            turnCount = history.size,
        )

        val words = fullText.split(" ")
        val sb = StringBuilder()
        for (i in words.indices) {
            if (i > 0) sb.append(" ")
            sb.append(words[i])
            if (i % 4 == 0 || i == words.lastIndex) {
                emit(
                    AiStreamChunk(
                        textSoFar = sb.toString(),
                        sources = if (i == words.lastIndex) sources else emptyList(),
                        isComplete = i == words.lastIndex,
                        isPlaceholder = true,
                    )
                )
                if (i != words.lastIndex) delay(45L)
            }
        }
    }

    override suspend fun analyzeDocument(
        attachment: DocumentAttachmentInfo,
        question: String,
        language: AppLanguage,
    ): AiStreamChunk {
        delay(350L)
        val isBn = language == AppLanguage.BENGALI
        val sizeKb = (attachment.sizeBytes / 1024L).coerceAtLeast(1L)
        val text = if (isBn) {
            buildString {
                appendLine("[নমুনা বিশ্লেষণ — লাইভ Gemini AI চালু করতে Firebase প্রয়োজন]")
                appendLine()
                appendLine("ফাইল: ${attachment.displayName}")
                appendLine("ধরন: ${if (attachment.type.name == "PDF") "PDF ডকুমেন্ট" else "ছবি (Image)"}")
                if (attachment.sizeBytes > 0) appendLine("আকার: প্রায় $sizeKb KB")
                if (attachment.pageCount > 0) appendLine("পৃষ্ঠা সংখ্যা (ডিভাইসে গণনা করা): ${attachment.pageCount} পৃষ্ঠা")
                appendLine()
                if (question.isNotBlank()) {
                    appendLine("আপনার প্রশ্ন: \"$question\"")
                }
                append("এই মুহূর্তে Nova AI অফলাইন নমুনা মোডে আছে কারণ Firebase Setup বাতিল করা হয়েছে। ফাইলটির আসল টেক্সট/OCR, সারাংশ এবং প্রশ্নোত্তর পেতে AI Studio থেকে Firebase চালু করুন।")
            }
        } else {
            buildString {
                appendLine("[Sample Analysis — Firebase is required for live Gemini AI]")
                appendLine()
                appendLine("File: ${attachment.displayName}")
                appendLine("Type: ${if (attachment.type.name == "PDF") "PDF Document" else "Image"}")
                if (attachment.sizeBytes > 0) appendLine("Size: approx. $sizeKb KB")
                if (attachment.pageCount > 0) appendLine("Pages (measured on-device): ${attachment.pageCount}")
                appendLine()
                if (question.isNotBlank()) {
                    appendLine("Your question: \"$question\"")
                }
                append("Nova AI is currently running in sample preview mode because Firebase setup was declined. Enable Firebase AI Logic to unlock real OCR, image understanding, and PDF Q&A.")
            }
        }
        return AiStreamChunk(
            textSoFar = text,
            isComplete = true,
            isPlaceholder = true,
        )
    }

    private fun buildSampleReply(
        prompt: String,
        lower: String,
        isBn: Boolean,
        webSearchEnabled: Boolean,
        attachment: DocumentAttachmentInfo?,
        turnCount: Int,
    ): String {
        val header = if (isBn) {
            "[নমুনা উত্তর — আসল Gemini AI-এর জন্য Firebase চালু করুন]"
        } else {
            "[Sample Response — Enable Firebase for live Gemini AI]"
        }

        val body = when {
            attachment != null -> {
                if (isBn) {
                    "আপনি '${attachment.displayName}' ফাইলটি যুক্ত করেছেন। আমি ফাইলটির প্রাথমিক তথ্য পড়তে পেরেছি" +
                        (if (attachment.pageCount > 0) " (${attachment.pageCount} পৃষ্ঠা)" else "") +
                        "। ছবি বা PDF-এর ভেতরের লেখা ও বিষয়বস্তুর আসল AI বিশ্লেষণের জন্য Firebase AI Logic সংযোগ প্রয়োজন।"
                } else {
                    "You attached '${attachment.displayName}'" +
                        (if (attachment.pageCount > 0) " (${attachment.pageCount} pages detected on-device)" else "") +
                        ". Real multimodal OCR and PDF Q&A require enabling Firebase AI Logic."
                }
            }
            "অনুবাদ" in lower || "translate" in lower -> {
                if (isBn) {
                    "আপনার অনুবাদের অনুরোধটি পেয়েছি: \"$prompt\"। Firebase চালু না থাকায় এটি একটি নমুনা প্রতিক্রিয়া; Firebase AI Logic সক্রিয় হলে আমি বাংলা ও ইংরেজিতে নির্ভুল অনুবাদ করতে পারব।"
                } else {
                    "Received your translation request: \"$prompt\". Because Firebase is not enabled yet, this is a preview response. Once connected to Firebase AI Logic, Nova will provide accurate bilingual translations."
                }
            }
            "ইমেইল" in lower || "email" in lower || "চিঠি" in lower || "write" in lower -> {
                if (isBn) {
                    "নমুনা খসড়া:\nবিষয়: আপনার অনুরোধ প্রসঙ্গে\n\nসম্মানিত মহোদয়,\nআপনার বার্তার প্রেক্ষিতে এই খসড়াটি প্রস্তুত করা হলো। সম্পূর্ণ কাস্টমাইজড লেখার জন্য Firebase AI Logic চালু করুন।\n\nশুভেচ্ছান্তে,\nNova AI (প্রিভিউ মোড)"
                } else {
                    "Sample Draft:\nSubject: Regarding your request\n\nHello,\nHere is a preview draft structure generated locally. Enable Firebase AI Logic for tailored Gemini writing.\n\nBest,\nNova AI (Preview Mode)"
                }
            }
            "হ্যালো" in lower || "হাই" in lower || "hello" in lower || "hi" == lower.trim() || "সালাম" in lower -> {
                if (isBn) {
                    "হ্যালো! আমি Nova (নোভা AI)। ফোনের কাজ যেমন YouTube খোলা, Calculator খোলা, Flashlight চালু করা, Alarm সেট করা বা Volume কমানো এখনই বাস্তবে কাজ করবে। লাইভ AI চ্যাটের জন্য Firebase চালু করতে হবে।"
                } else {
                    "Hello! I'm Nova AI. Real device commands like opening YouTube, Calculator, Camera, Flashlight, Alarm, Settings, and Volume work right now. Enable Firebase to connect live Gemini chat."
                }
            }
            else -> {
                if (isBn) {
                    "আপনি লিখেছেন: \"$prompt\" (কথোপকথনের বার্তা সংখ্যা: ${turnCount + 1})। " +
                        (if (webSearchEnabled) "Web Search চালু আছে — নিচে নমুনা সূত্র যুক্ত করা হয়েছে। " else "") +
                        "Firebase Setup বাতিল করায় এটি একটি স্থানীয় নমুনা উত্তর। বাস্তব Gemini AI উত্তর পেতে AI Studio থেকে Firebase চালু করুন।"
                } else {
                    "You asked: \"$prompt\" (conversation turn ${turnCount + 1}). " +
                        (if (webSearchEnabled) "Web Search is toggled on — sample reference links are attached below. " else "") +
                        "Because Firebase setup was declined, this is a clearly labeled placeholder response. Enable Firebase AI Logic to connect live Gemini."
                }
            }
        }

        return "$header\n\n$body"
    }
}
