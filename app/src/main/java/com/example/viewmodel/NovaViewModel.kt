package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.NovaPreferences
import com.example.data.model.AppLanguage
import com.example.data.model.AppSettings
import com.example.data.model.AttachmentType
import com.example.data.model.ChatMessage
import com.example.data.model.ChatSession
import com.example.data.model.DocumentAttachmentInfo
import com.example.data.model.MessageRole
import com.example.data.model.NovaDestination
import com.example.data.model.SavedMessage
import com.example.data.model.SensitiveActionRequest
import com.example.data.repository.AiRepository
import com.example.data.repository.FirebaseAiRepository
import com.example.data.repository.FirestoreChatRepository
import com.example.ui.theme.ThemeMode
import com.example.util.DocumentHelper
import com.example.voice.CommandOutcome
import com.example.voice.DeviceCommandExecutor
import com.example.voice.NovaSpeechManager
import com.example.voice.NovaTtsManager
import com.example.voice.NovaWakeWordService
import com.example.voice.SpeechState
import com.example.voice.TtsState
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "NovaViewModel"

@OptIn(ExperimentalCoroutinesApi::class)
class NovaViewModel(
    private val appContext: Application,
    firestoreDb: FirebaseFirestore,
    private val currentUserId: String,
) : ViewModel() {

    private val chatRepo = FirestoreChatRepository(db = firestoreDb)
    private val preferences = NovaPreferences(appContext)
    private val aiRepository: AiRepository = FirebaseAiRepository(appContext)
    private val commandExecutor = DeviceCommandExecutor(appContext)

    val speechManager = NovaSpeechManager(appContext)
    val ttsManager = NovaTtsManager(appContext)

    val isLiveAiConnected: Boolean = aiRepository.isLiveAiConnected

    val settings: StateFlow<AppSettings> = preferences.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = AppSettings(),
    )

    val sessions: StateFlow<List<ChatSession>> = chatRepo.observeSessions(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing sessions", firestoreError ?: error)
            _toastMessage.value = (firestoreError ?: error).localizedMessage ?: "Failed to load sessions"
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val savedMessages: StateFlow<List<SavedMessage>> = chatRepo.observeSavedMessages(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing saved messages", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    val speechState: StateFlow<SpeechState> = speechManager.state
    val ttsState: StateFlow<TtsState> = ttsManager.state
    val wakeServiceRunning: StateFlow<Boolean> = NovaWakeWordService.isRunning

    private val _currentDestination = MutableStateFlow(NovaDestination.CHAT)
    val currentDestination: StateFlow<NovaDestination> = _currentDestination.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)

    val currentMessages: StateFlow<List<ChatMessage>> = _activeSessionId
        .flatMapLatest { id ->
            if (id.isNullOrBlank()) flowOf(emptyList())
            else chatRepo.observeMessages(currentUserId, id)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Error observing messages", firestoreError ?: error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList(),
        )

    private val _webSearchEnabled = MutableStateFlow(false)
    val webSearchEnabled: StateFlow<Boolean> = _webSearchEnabled.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<DocumentAttachmentInfo?>(null)
    val pendingAttachment: StateFlow<DocumentAttachmentInfo?> = _pendingAttachment.asStateFlow()

    private val _analysisAttachment = MutableStateFlow<DocumentAttachmentInfo?>(null)
    val analysisAttachment: StateFlow<DocumentAttachmentInfo?> = _analysisAttachment.asStateFlow()

    private val _analysisPreviewBitmap = MutableStateFlow<Bitmap?>(null)
    val analysisPreviewBitmap: StateFlow<Bitmap?> = _analysisPreviewBitmap.asStateFlow()

    private val _analysisResult = MutableStateFlow<String?>(null)
    val analysisResult: StateFlow<String?> = _analysisResult.asStateFlow()

    private val _isAnalyzing = MutableStateFlow(false)
    val isAnalyzing: StateFlow<Boolean> = _isAnalyzing.asStateFlow()

    private val _sensitiveRequest = MutableStateFlow<SensitiveActionRequest?>(null)
    val sensitiveRequest: StateFlow<SensitiveActionRequest?> = _sensitiveRequest.asStateFlow()

    private val _isUnlocked = MutableStateFlow(true)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _lastVoiceTranscript = MutableStateFlow("")
    val lastVoiceTranscript: StateFlow<String> = _lastVoiceTranscript.asStateFlow()

    private val _lastVoiceReply = MutableStateFlow("")
    val lastVoiceReply: StateFlow<String> = _lastVoiceReply.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var initialPinChecked = false
    private var generationJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.settingsFlow.collect { s ->
                if (!initialPinChecked) {
                    initialPinChecked = true
                    _isUnlocked.value = !s.hasPinLock
                    _webSearchEnabled.value = s.defaultWebSearch
                }
            }
        }
    }

    fun navigateTo(destination: NovaDestination) {
        _currentDestination.value = destination
    }

    fun startNewChat() {
        generationJob?.cancel()
        _isGenerating.value = false
        _activeSessionId.value = null
        _pendingAttachment.value = null
        _webSearchEnabled.value = settings.value.defaultWebSearch
        _currentDestination.value = NovaDestination.CHAT
    }

    fun openSession(session: ChatSession) {
        val rid = session.remoteId.ifBlank { return }
        _activeSessionId.value = rid
        _webSearchEnabled.value = session.webSearchEnabled
        _currentDestination.value = NovaDestination.CHAT
    }

    fun toggleWebSearch() {
        val next = !_webSearchEnabled.value
        _webSearchEnabled.value = next
        val id = _activeSessionId.value ?: return
        viewModelScope.launch {
            chatRepo.updateSessionWebSearch(id, next)
        }
    }

    fun clearPendingAttachment() {
        _pendingAttachment.value = null
    }

    fun attachUriToChat(uri: Uri, type: AttachmentType) {
        viewModelScope.launch {
            val info = DocumentHelper.inspectUri(appContext, uri, type)
            _pendingAttachment.value = info
        }
    }

    fun attachCameraBitmapToChat(bitmap: Bitmap) {
        viewModelScope.launch {
            val info = DocumentHelper.saveCameraBitmapToCache(appContext, bitmap)
            _pendingAttachment.value = info
        }
    }

    fun sendMessage(
        rawText: String,
        fromVoice: Boolean = false,
    ) {
        val attachment = _pendingAttachment.value
        val text = rawText.trim()
        if (text.isEmpty() && attachment == null) return

        val prompt = if (text.isEmpty() && attachment != null) {
            if (settings.value.language == AppLanguage.BENGALI) "এই ফাইলটি বিশ্লেষণ করুন: ${attachment.displayName}"
            else "Analyze this file: ${attachment.displayName}"
        } else text

        if (fromVoice) _lastVoiceTranscript.value = prompt
        _pendingAttachment.value = null

        viewModelScope.launch {
            val sessionId = ensureActiveSession(prompt) ?: return@launch
            chatRepo.addMessage(
                sessionId = sessionId,
                role = MessageRole.USER,
                content = prompt,
                attachmentType = attachment?.type ?: AttachmentType.NONE,
                attachmentName = attachment?.displayName.orEmpty(),
                attachmentUri = attachment?.uriString.orEmpty(),
            ).onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to save message"
            }

            // Native Android device commands execute first when no attachment is present
            if (attachment == null) {
                when (val outcome = commandExecutor.parseAndHandle(prompt, settings.value.language)) {
                    is CommandOutcome.Executed -> {
                        val replyRes = chatRepo.addMessage(
                            sessionId = sessionId,
                            role = MessageRole.ASSISTANT,
                            content = outcome.replyMessage,
                            isDeviceAction = true,
                        )
                        val replyId = replyRes.getOrNull()?.hashCode()?.toLong()
                        if (fromVoice) _lastVoiceReply.value = outcome.replyMessage
                        if (fromVoice || settings.value.autoSpeakResponses) {
                            ttsManager.speak(outcome.replyMessage, settings.value.language, replyId)
                        }
                        return@launch
                    }
                    is CommandOutcome.NeedsConfirmation -> {
                        _sensitiveRequest.value = outcome.request
                        val pendingText = if (settings.value.language == AppLanguage.BENGALI) {
                            "এই কাজটির জন্য আপনার নিশ্চিত অনুমতি অপেক্ষমাণ।"
                        } else {
                            "Waiting for your explicit confirmation before proceeding."
                        }
                        chatRepo.addMessage(
                            sessionId = sessionId,
                            role = MessageRole.ASSISTANT,
                            content = pendingText,
                            isDeviceAction = true,
                        )
                        if (fromVoice) _lastVoiceReply.value = pendingText
                        return@launch
                    }
                    CommandOutcome.NotACommand -> Unit
                }
            }

            streamAssistantReply(
                sessionId = sessionId,
                prompt = prompt,
                attachment = attachment,
                fromVoice = fromVoice,
            )
        }
    }

    private fun streamAssistantReply(
        sessionId: String,
        prompt: String,
        attachment: DocumentAttachmentInfo?,
        fromVoice: Boolean,
    ) {
        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            val lang = settings.value.language
            val webSearch = _webSearchEnabled.value
            val historySnapshot = currentMessages.value

            val assistantDocId = chatRepo.addMessage(
                sessionId = sessionId,
                role = MessageRole.ASSISTANT,
                content = "",
            ).getOrElse { err ->
                _toastMessage.value = err.localizedMessage ?: "Failed to create reply"
                _isGenerating.value = false
                return@launch
            }

            try {
                var finalText = ""
                var lastPushLen = 0
                aiRepository.sendChatMessage(
                    prompt = prompt,
                    history = historySnapshot,
                    language = lang,
                    webSearchEnabled = webSearch,
                    attachment = attachment,
                ).collect { chunk ->
                    finalText = chunk.textSoFar
                    if (fromVoice) _lastVoiceReply.value = finalText
                    // Throttle Firestore writes during rapid token streaming, always flush on complete
                    if (chunk.isComplete || finalText.length - lastPushLen >= 48) {
                        lastPushLen = finalText.length
                        chatRepo.updateMessageContent(
                            sessionId = sessionId,
                            messageId = assistantDocId,
                            content = finalText,
                            sources = chunk.sources,
                        )
                    }
                }
                if (finalText.isNotBlank() && (fromVoice || settings.value.autoSpeakResponses)) {
                    ttsManager.speak(finalText, lang, assistantDocId.hashCode().toLong())
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Gemini streaming timed out", e)
                val msg = if (lang == AppLanguage.BENGALI) {
                    "সময় শেষ হয়েছে (timeout)। অনুগ্রহ করে আবার চেষ্টা করুন।"
                } else {
                    "Generation timed out. Please try again."
                }
                chatRepo.updateMessageContent(sessionId, assistantDocId, msg)
                _toastMessage.value = msg
                if (fromVoice) _lastVoiceReply.value = msg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI generation failed", e)
                val msg = e.localizedMessage ?: "AI generation failed."
                chatRepo.updateMessageContent(sessionId, assistantDocId, msg)
                _toastMessage.value = msg
                if (fromVoice) _lastVoiceReply.value = msg
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun editAndResend(message: ChatMessage, newText: String) {
        val cleaned = newText.trim()
        val sessId = message.remoteSessionId.ifBlank { return }
        val msgId = message.remoteId.ifBlank { return }
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            chatRepo.updateMessageContent(sessId, msgId, cleaned)
            chatRepo.deleteMessagesAfter(sessId, message.timestamp, msgId)
            streamAssistantReply(
                sessionId = sessId,
                prompt = cleaned,
                attachment = null,
                fromVoice = false,
            )
        }
    }

    fun regenerateLastReply(assistantMessage: ChatMessage) {
        val sessId = assistantMessage.remoteSessionId.ifBlank { return }
        val msgId = assistantMessage.remoteId.ifBlank { return }
        val list = currentMessages.value
        val index = list.indexOfFirst { it.remoteId == msgId }
        val userPrompt = if (index > 0) {
            list.take(index).lastOrNull { it.role == MessageRole.USER }?.content
        } else null
        if (userPrompt.isNullOrBlank()) return

        generationJob?.cancel()
        generationJob = viewModelScope.launch {
            _isGenerating.value = true
            val lang = settings.value.language
            try {
                var finalText = ""
                var lastPushLen = 0
                aiRepository.sendChatMessage(
                    prompt = userPrompt,
                    history = list.take((index - 1).coerceAtLeast(0)),
                    language = lang,
                    webSearchEnabled = _webSearchEnabled.value,
                ).collect { chunk ->
                    finalText = chunk.textSoFar
                    if (chunk.isComplete || finalText.length - lastPushLen >= 48) {
                        lastPushLen = finalText.length
                        chatRepo.updateMessageContent(sessId, msgId, finalText, chunk.sources)
                    }
                }
                if (finalText.isNotBlank() && settings.value.autoSpeakResponses) {
                    ttsManager.speak(finalText, lang, assistantMessage.id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Regenerate failed", e)
                _toastMessage.value = e.localizedMessage ?: "Regeneration failed."
            } finally {
                _isGenerating.value = false
            }
        }
    }

    fun toggleSaveMessage(message: ChatMessage, savedMsg: String, removedMsg: String) {
        viewModelScope.launch {
            chatRepo.toggleSaveMessage(message)
                .onSuccess { saved ->
                    _toastMessage.value = if (saved) savedMsg else removedMsg
                }
                .onFailure {
                    _toastMessage.value = it.localizedMessage ?: "Could not update bookmark"
                }
        }
    }

    fun deleteSavedMessage(saved: SavedMessage) {
        viewModelScope.launch { chatRepo.deleteSavedMessage(saved) }
    }

    fun openSavedSourceChat(saved: SavedMessage) {
        val existing = sessions.value.firstOrNull { it.remoteId == saved.remoteSessionId }
        if (existing != null) {
            openSession(existing)
        } else {
            _activeSessionId.value = null
            _currentDestination.value = NovaDestination.CHAT
            sendMessage(saved.content)
        }
    }

    fun deleteSession(session: ChatSession) {
        val rid = session.remoteId.ifBlank { return }
        viewModelScope.launch {
            chatRepo.deleteSession(rid)
            if (_activeSessionId.value == rid) {
                _activeSessionId.value = null
            }
        }
    }

    fun clearAllHistory(doneToast: String) {
        viewModelScope.launch {
            chatRepo.clearAllHistory()
                .onSuccess {
                    _activeSessionId.value = null
                    _toastMessage.value = doneToast
                }
                .onFailure {
                    _toastMessage.value = it.localizedMessage ?: "Failed to clear history"
                }
        }
    }

    fun confirmSensitiveAction() {
        val req = _sensitiveRequest.value ?: return
        _sensitiveRequest.value = null
        val outcome = commandExecutor.executeAction(req.action, settings.value.language == AppLanguage.BENGALI)
        viewModelScope.launch {
            val sessionId = ensureActiveSession(req.title) ?: return@launch
            chatRepo.addMessage(
                sessionId = sessionId,
                role = MessageRole.ASSISTANT,
                content = outcome.replyMessage,
                isDeviceAction = true,
            )
            _lastVoiceReply.value = outcome.replyMessage
        }
    }

    fun dismissSensitiveAction() {
        _sensitiveRequest.value = null
    }

    // Analysis screen
    fun selectAnalysisUri(uri: Uri, type: AttachmentType) {
        viewModelScope.launch {
            val info = DocumentHelper.inspectUri(appContext, uri, type)
            _analysisAttachment.value = info
            _analysisResult.value = null
            _analysisPreviewBitmap.value = DocumentHelper.renderPreviewBitmap(appContext, info)
        }
    }

    fun selectAnalysisBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            val info = DocumentHelper.saveCameraBitmapToCache(appContext, bitmap)
            _analysisAttachment.value = info
            _analysisPreviewBitmap.value = bitmap
            _analysisResult.value = null
        }
    }

    fun runDocumentAnalysis(question: String) {
        val info = _analysisAttachment.value ?: return
        viewModelScope.launch {
            _isAnalyzing.value = true
            try {
                val res = aiRepository.analyzeDocument(info, question, settings.value.language)
                _analysisResult.value = res.textSoFar
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Document analysis timed out", e)
                _analysisResult.value = if (settings.value.language == AppLanguage.BENGALI) {
                    "বিশ্লেষণের সময় শেষ হয়েছে। আবার চেষ্টা করুন।"
                } else {
                    "Analysis timed out. Please try again."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Document analysis failed", e)
                _analysisResult.value = e.localizedMessage ?: "Document analysis failed."
            } finally {
                _isAnalyzing.value = false
            }
        }
    }

    fun sendAnalysisToChat(question: String) {
        val info = _analysisAttachment.value ?: return
        _pendingAttachment.value = info
        _currentDestination.value = NovaDestination.CHAT
        sendMessage(question)
    }

    // Voice controls
    fun startVoiceListening(sendToVoiceAssistant: Boolean = false) {
        ttsManager.stop()
        speechManager.startListening(settings.value.language) { transcript ->
            sendMessage(transcript, fromVoice = sendToVoiceAssistant)
        }
    }

    fun stopVoiceListening() {
        speechManager.stopListening()
    }

    fun toggleSpeakMessage(message: ChatMessage) {
        val current = ttsState.value
        if (current.isSpeaking && current.speakingMessageId == message.id) {
            ttsManager.stop()
        } else {
            ttsManager.speak(message.content, settings.value.language, message.id)
        }
    }

    fun stopSpeaking() {
        ttsManager.stop()
    }

    fun runQuickCommand(command: String) {
        _lastVoiceTranscript.value = command
        sendMessage(command, fromVoice = true)
    }

    // Settings
    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferences.setLanguage(language) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAutoSpeak(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoSpeak(enabled) }
    }

    fun setDefaultWebSearch(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setDefaultWebSearch(enabled)
            _webSearchEnabled.value = enabled
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setWakeWordEnabled(enabled)
            if (enabled) NovaWakeWordService.start(appContext)
            else NovaWakeWordService.stop(appContext)
        }
    }

    fun setLocalPin(pin: String) {
        viewModelScope.launch {
            preferences.setLocalPin(pin)
            _isUnlocked.value = true
        }
    }

    fun clearLocalPin() {
        viewModelScope.launch {
            preferences.clearLocalPin()
            _isUnlocked.value = true
        }
    }

    fun unlockWithPin(pin: String) {
        if (preferences.verifyPin(pin, settings.value)) {
            _isUnlocked.value = true
            _pinError.value = null
        } else {
            _pinError.value = if (settings.value.language == AppLanguage.BENGALI) {
                "ভুল PIN দিয়েছেন। আবার চেষ্টা করুন।"
            } else {
                "Incorrect PIN. Please try again."
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(message: String) {
        _toastMessage.value = message
    }

    private suspend fun ensureActiveSession(seedTitle: String): String? {
        val current = _activeSessionId.value
        if (!current.isNullOrBlank()) return current
        val title = seedTitle.replace("\n", " ").trim().take(60).ifBlank { "Nova AI" }
        val created = chatRepo.createSession(title = title, webSearchEnabled = _webSearchEnabled.value)
        return created.getOrElse { err ->
            _toastMessage.value = err.localizedMessage ?: "Failed to create chat session"
            null
        }.also { _activeSessionId.value = it }
    }

    override fun onCleared() {
        super.onCleared()
        speechManager.release()
        ttsManager.release()
    }
}
