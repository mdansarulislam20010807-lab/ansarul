package com.example.voice

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class TtsState(
    val isReady: Boolean = false,
    val isSpeaking: Boolean = false,
    val speakingMessageId: Long? = null,
)

class NovaTtsManager(context: Context) {

    private var tts: TextToSpeech? = null
    private val _state = MutableStateFlow(TtsState())
    val state: StateFlow<TtsState> = _state.asStateFlow()

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            val ok = status == TextToSpeech.SUCCESS
            _state.value = _state.value.copy(isReady = ok)
            if (ok) {
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = true)
                    }

                    override fun onDone(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = false, speakingMessageId = null)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _state.value = _state.value.copy(isSpeaking = false, speakingMessageId = null)
                    }

                    override fun onStop(utteranceId: String?, interrupted: Boolean) {
                        _state.value = _state.value.copy(isSpeaking = false, speakingMessageId = null)
                    }
                })
            }
        }
    }

    fun speak(text: String, language: AppLanguage, messageId: Long? = null) {
        val engine = tts ?: return
        val cleanText = text
            .replace(Regex("\\[.*?\\]"), "")
            .replace("**", "")
            .trim()
            .ifBlank { text }

        val targetLocale = if (language == AppLanguage.BENGALI) Locale.forLanguageTag("bn-BD") else Locale.US
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            // Fall back cleanly to English if Bengali voice pack is not installed on the device
            engine.setLanguage(Locale.US)
        }
        engine.setSpeechRate(0.98f)
        _state.value = _state.value.copy(isSpeaking = true, speakingMessageId = messageId)
        engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    fun stop() {
        tts?.stop()
        _state.value = _state.value.copy(isSpeaking = false, speakingMessageId = null)
    }

    fun release() {
        stop()
        tts?.shutdown()
        tts = null
    }
}
