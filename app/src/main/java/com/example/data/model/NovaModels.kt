package com.example.data.model

import com.example.ui.theme.ThemeMode

enum class AppLanguage(val code: String, val localeTag: String) {
    BENGALI("bn", "bn-BD"),
    ENGLISH("en", "en-US"),
}

enum class NovaDestination {
    CHAT,
    HISTORY,
    EXPLORE,
    SAVED,
    ANALYSIS,
    VOICE,
    SETTINGS,
    ABOUT,
}

enum class MessageRole {
    USER,
    ASSISTANT,
}

enum class AttachmentType {
    NONE,
    IMAGE,
    PDF,
}

data class WebSource(
    val title: String,
    val url: String,
    val snippet: String = "",
)

data class ChatSession(
    val id: Long,
    val title: String,
    val createdAt: Long,
    val updatedAt: Long,
    val webSearchEnabled: Boolean,
    val messageCount: Int = 0,
    val lastMessagePreview: String = "",
    val remoteId: String = "",
)

data class ChatMessage(
    val id: Long,
    val sessionId: Long,
    val role: MessageRole,
    val content: String,
    val timestamp: Long,
    val attachmentType: AttachmentType = AttachmentType.NONE,
    val attachmentName: String = "",
    val attachmentUri: String = "",
    val sources: List<WebSource> = emptyList(),
    val isSaved: Boolean = false,
    val isPlaceholder: Boolean = false,
    val isDeviceAction: Boolean = false,
    val remoteId: String = "",
    val remoteSessionId: String = "",
)

data class SavedMessage(
    val id: Long,
    val sourceMessageId: Long,
    val sessionId: Long,
    val title: String,
    val content: String,
    val role: MessageRole,
    val savedAt: Long,
    val isPlaceholder: Boolean = false,
    val remoteId: String = "",
    val remoteSourceMessageId: String = "",
    val remoteSessionId: String = "",
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.BENGALI,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoSpeakResponses: Boolean = false,
    val defaultWebSearch: Boolean = false,
    val wakeWordEnabled: Boolean = false,
    val hasPinLock: Boolean = false,
    val pinHash: String = "",
    val pinSalt: String = "",
)

sealed interface DeviceActionType {
    data object OpenYouTube : DeviceActionType
    data object OpenCalculator : DeviceActionType
    data object OpenCamera : DeviceActionType
    data class ToggleFlashlight(val turnOn: Boolean?) : DeviceActionType
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : DeviceActionType
    data object OpenSettings : DeviceActionType
    data class AdjustVolume(val direction: VolumeDirection) : DeviceActionType
    data object OpenMaps : DeviceActionType
    data class ConfirmCall(val phoneOrQuery: String) : DeviceActionType
    data class ConfirmSms(val recipient: String, val body: String) : DeviceActionType
    data class ConfirmShare(val text: String) : DeviceActionType
}

enum class VolumeDirection {
    UP, DOWN, MUTE
}

data class SensitiveActionRequest(
    val action: DeviceActionType,
    val title: String,
    val description: String,
    val confirmLabel: String,
)

data class DocumentAttachmentInfo(
    val uriString: String,
    val displayName: String,
    val type: AttachmentType,
    val sizeBytes: Long = 0L,
    val pageCount: Int = 0,
    val previewBase64OrNull: String? = null,
)
