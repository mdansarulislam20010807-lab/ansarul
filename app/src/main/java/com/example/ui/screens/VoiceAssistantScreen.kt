package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.strings.NovaStrings
import com.example.ui.components.NovaFirebaseNoticeBanner
import com.example.ui.components.NovaVoiceOrb
import com.example.voice.SpeechState
import com.example.voice.TtsState

@Composable
fun VoiceAssistantScreen(
    strings: NovaStrings,
    isLiveAiConnected: Boolean,
    hasMicPermission: Boolean,
    isGenerating: Boolean,
    speechState: SpeechState,
    ttsState: TtsState,
    lastTranscript: String,
    lastReply: String,
    onRequestMicPermission: () -> Unit,
    onToggleListening: () -> Unit,
    onStopSpeaking: () -> Unit,
    onQuickCommand: (String) -> Unit,
) {
    val statusText = when {
        speechState.isListening -> strings.voiceStatusListening
        isGenerating -> strings.voiceStatusProcessing
        ttsState.isSpeaking -> strings.voiceStatusSpeaking
        else -> strings.voiceStatusIdle
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow,
                        MaterialTheme.colorScheme.background,
                    )
                )
            )
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (!isLiveAiConnected) {
            NovaFirebaseNoticeBanner(strings = strings)
        }

        if (!hasMicPermission) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = strings.voiceMicPermissionRequired,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onRequestMicPermission,
                        modifier = Modifier.testTag("voice_grant_mic_button"),
                    ) {
                        Text(strings.grantPermission)
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))

        NovaVoiceOrb(
            isListening = speechState.isListening,
            isSpeaking = ttsState.isSpeaking,
            isProcessing = isGenerating,
            rmsDb = speechState.rmsDb,
            size = 216.dp,
            onClick = {
                if (!hasMicPermission) onRequestMicPermission() else onToggleListening()
            },
            modifier = Modifier.testTag("voice_orb_button"),
        )

        Text(
            text = statusText,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = if (speechState.isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )

        if (speechState.errorMessage != null) {
            Text(
                text = speechState.errorMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }

        // Live / last transcript & reply cards
        val shownUser = speechState.partialTranscript.ifBlank { lastTranscript }
        if (shownUser.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "“$shownUser”",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        if (lastReply.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = lastReply,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        // Main Voice Controls
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    if (!hasMicPermission) onRequestMicPermission() else onToggleListening()
                },
                shape = CircleShape,
                colors = if (speechState.isListening) {
                    ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                } else ButtonDefaults.buttonColors(),
                modifier = Modifier.height(56.dp).testTag("voice_main_mic_button"),
            ) {
                Icon(
                    imageVector = if (speechState.isListening) Icons.Filled.Stop else Icons.Filled.Mic,
                    contentDescription = if (speechState.isListening) strings.voiceTapToStop else strings.voiceTapToSpeak,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text(if (speechState.isListening) strings.voiceTapToStop else strings.voiceTapToSpeak)
            }

            if (ttsState.isSpeaking) {
                OutlinedButton(
                    onClick = onStopSpeaking,
                    shape = CircleShape,
                    modifier = Modifier.height(56.dp).testTag("voice_stop_tts_button"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = strings.stopSpeaking)
                }
            }
        }

        // Real device command quick chips
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = strings.voiceCommandHintsTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val quickCmds = if (strings.isBn) {
                    listOf(
                        "YouTube খোলো" to "নোভা, YouTube খোলো।",
                        "Flashlight চালু" to "নোভা, Flashlight চালু করো।",
                        "Flashlight বন্ধ" to "নোভা, Flashlight বন্ধ করো।",
                        "Calculator" to "নোভা, Calculator খোলো।",
                        "Camera" to "নোভা, Camera খোলো।",
                        "Volume কমাও" to "নোভা, ফোনের Volume কমাও।",
                        "Maps" to "নোভা, Google Maps খোলো।",
                        "Settings" to "নোভা, Settings খোলো।",
                    )
                } else {
                    listOf(
                        "Open YouTube" to "Nova, open YouTube.",
                        "Flashlight On" to "Nova, turn on flashlight.",
                        "Flashlight Off" to "Nova, turn off flashlight.",
                        "Calculator" to "Nova, open calculator.",
                        "Camera" to "Nova, open camera.",
                        "Volume Down" to "Nova, turn volume down.",
                        "Maps" to "Nova, open Google Maps.",
                        "Settings" to "Nova, open settings.",
                    )
                }
                quickCmds.forEach { (label, cmd) ->
                    AssistChip(
                        onClick = { onQuickCommand(cmd) },
                        label = { Text(label) },
                    )
                }
            }
        }

        Text(
            text = strings.voiceWakeWordTip,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp),
        )
    }
}
