package com.example.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.example.data.model.AppLanguage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SpeechState(
    val isListening: Boolean = false,
    val partialTranscript: String = "",
    val rmsDb: Float = 0f,
    val errorMessage: String? = null,
    val isAvailable: Boolean = true,
)

class NovaSpeechManager(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    private val _state = MutableStateFlow(
        SpeechState(isAvailable = SpeechRecognizer.isRecognitionAvailable(context))
    )
    val state: StateFlow<SpeechState> = _state.asStateFlow()

    fun startListening(
        language: AppLanguage,
        onFinalResult: (String) -> Unit,
    ) {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(context)) {
                _state.value = SpeechState(
                    isListening = false,
                    isAvailable = false,
                    errorMessage = if (language == AppLanguage.BENGALI) {
                        "এই ডিভাইসে Speech Recognition সার্ভিস পাওয়া যায়নি। Google অ্যাপ চালু আছে কি না দেখুন।"
                    } else {
                        "Speech recognition is not available on this device."
                    },
                )
                return@post
            }

            stopInternal()
            val sr = SpeechRecognizer.createSpeechRecognizer(context)
            recognizer = sr

            sr.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    _state.value = _state.value.copy(
                        isListening = true,
                        partialTranscript = "",
                        errorMessage = null,
                    )
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {
                    _state.value = _state.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
                }

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
                }

                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_AUDIO ->
                            if (language == AppLanguage.BENGALI) "মাইক্রোফোন অডিও সমস্যা হয়েছে।" else "Audio recording error."
                        SpeechRecognizer.ERROR_NO_MATCH ->
                            if (language == AppLanguage.BENGALI) "কোনো কথা স্পষ্টভাবে শোনা যায়নি।" else "No speech matched. Try again."
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                            if (language == AppLanguage.BENGALI) "সময় শেষ — আবার চেষ্টা করুন।" else "Speech timed out. Try again."
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            if (language == AppLanguage.BENGALI) "মাইক্রোফোন অনুমতি দেওয়া হয়নি।" else "Microphone permission required."
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                            if (language == AppLanguage.BENGALI) "ইন্টারনেট সংযোগ সমস্যা।" else "Network error during speech recognition."
                        else ->
                            if (language == AppLanguage.BENGALI) "ভয়েস ইনপুট ব্যর্থ হয়েছে (কোড $error)।" else "Voice input failed (code $error)."
                    }
                    _state.value = _state.value.copy(
                        isListening = false,
                        rmsDb = 0f,
                        errorMessage = msg,
                    )
                }

                override fun onResults(results: Bundle?) {
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty().trim()
                    _state.value = _state.value.copy(
                        isListening = false,
                        rmsDb = 0f,
                        partialTranscript = "",
                    )
                    if (text.isNotBlank()) {
                        onFinalResult(text)
                    }
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults
                        ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull()
                        .orEmpty()
                    if (partial.isNotBlank()) {
                        _state.value = _state.value.copy(partialTranscript = partial)
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language.localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            try {
                sr.startListening(intent)
                _state.value = _state.value.copy(isListening = true, errorMessage = null)
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isListening = false,
                    errorMessage = e.localizedMessage ?: "Could not start speech recognizer",
                )
            }
        }
    }

    fun stopListening() {
        mainHandler.post { stopInternal() }
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }

    private fun stopInternal() {
        try {
            recognizer?.stopListening()
            recognizer?.cancel()
            recognizer?.destroy()
        } catch (_: Exception) {
        } finally {
            recognizer = null
            _state.value = _state.value.copy(isListening = false, rmsDb = 0f)
        }
    }

    fun release() {
        mainHandler.post { stopInternal() }
    }
}
