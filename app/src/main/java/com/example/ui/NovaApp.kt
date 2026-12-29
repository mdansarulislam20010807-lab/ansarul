package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AttachmentType
import com.example.data.model.NovaDestination
import com.example.data.strings.stringsFor
import com.example.ui.components.NovaLogoAvatar
import com.example.ui.components.PinLockScreen
import com.example.ui.components.SensitiveCommandDialog
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AnalysisScreen
import com.example.ui.screens.ChatHistoryScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ExploreScreen
import com.example.ui.screens.SavedMessagesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.screens.signOutFromNova
import com.example.ui.theme.NovaTheme
import com.example.viewmodel.NovaViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaApp(
    viewModel: NovaViewModel,
    userDisplayName: String = "",
    userEmail: String = "",
) {
    val context = LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val destination by viewModel.currentDestination.collectAsStateWithLifecycle()
    val messages by viewModel.currentMessages.collectAsStateWithLifecycle()
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()
    val savedMessages by viewModel.savedMessages.collectAsStateWithLifecycle()
    val webSearchEnabled by viewModel.webSearchEnabled.collectAsStateWithLifecycle()
    val isGenerating by viewModel.isGenerating.collectAsStateWithLifecycle()
    val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
    val analysisAttachment by viewModel.analysisAttachment.collectAsStateWithLifecycle()
    val analysisPreviewBitmap by viewModel.analysisPreviewBitmap.collectAsStateWithLifecycle()
    val analysisResult by viewModel.analysisResult.collectAsStateWithLifecycle()
    val isAnalyzing by viewModel.isAnalyzing.collectAsStateWithLifecycle()
    val speechState by viewModel.speechState.collectAsStateWithLifecycle()
    val ttsState by viewModel.ttsState.collectAsStateWithLifecycle()
    val wakeRunning by viewModel.wakeServiceRunning.collectAsStateWithLifecycle()
    val sensitiveRequest by viewModel.sensitiveRequest.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val pinError by viewModel.pinError.collectAsStateWithLifecycle()
    val lastVoiceTranscript by viewModel.lastVoiceTranscript.collectAsStateWithLifecycle()
    val lastVoiceReply by viewModel.lastVoiceReply.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val strings = remember(settings.language) { stringsFor(settings.language) }

    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    var pendingVoiceAction by remember { mutableStateOf<String?>(null) }

    // Runtime permissions
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasMicPermission = granted
        val next = pendingVoiceAction
        pendingVoiceAction = null
        if (granted) {
            when (next) {
                "chat" -> viewModel.startVoiceListening(sendToVoiceAssistant = false)
                "voice" -> viewModel.startVoiceListening(sendToVoiceAssistant = true)
                "wake" -> viewModel.setWakeWordEnabled(true)
            }
        } else {
            viewModel.showToast(strings.voiceMicPermissionRequired)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        if (hasMicPermission) {
            viewModel.setWakeWordEnabled(true)
        } else {
            pendingVoiceAction = "wake"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Zero-permission Photo Picker & SAF PDF picker & Camera preview capture
    var pickForAnalysis by remember { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            if (pickForAnalysis) viewModel.selectAnalysisUri(uri, AttachmentType.IMAGE)
            else viewModel.attachUriToChat(uri, AttachmentType.IMAGE)
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            if (pickForAnalysis) viewModel.selectAnalysisUri(uri, AttachmentType.PDF)
            else viewModel.attachUriToChat(uri, AttachmentType.PDF)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
    ) { bitmap ->
        if (bitmap != null) {
            if (pickForAnalysis) viewModel.selectAnalysisBitmap(bitmap)
            else viewModel.attachCameraBitmapToChat(bitmap)
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    // Back handler returns secondary screens cleanly to Home Chat
    if (destination != NovaDestination.CHAT) {
        BackHandler {
            viewModel.navigateTo(NovaDestination.CHAT)
        }
    }

    fun requestStartVoice(mode: String) {
        if (hasMicPermission) {
            viewModel.startVoiceListening(sendToVoiceAssistant = mode == "voice")
        } else {
            pendingVoiceAction = mode
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun toggleWakeWordWithPermissions(enable: Boolean) {
        if (!enable) {
            viewModel.setWakeWordEnabled(false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        if (!hasMicPermission) {
            pendingVoiceAction = "wake"
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        viewModel.setWakeWordEnabled(true)
    }

    NovaTheme(
        themeMode = settings.themeMode,
        isBengali = strings.isBn,
    ) {
        if (settings.hasPinLock && !isUnlocked) {
            PinLockScreen(
                strings = strings,
                errorMessage = pinError,
                onUnlock = { viewModel.unlockWithPin(it) },
            )
            return@NovaTheme
        }

        val currentTitle = when (destination) {
            NovaDestination.CHAT -> strings.appName
            NovaDestination.HISTORY -> strings.historyTitle
            NovaDestination.EXPLORE -> strings.exploreTitle
            NovaDestination.SAVED -> strings.savedTitle
            NovaDestination.ANALYSIS -> strings.analysisTitle
            NovaDestination.VOICE -> strings.voiceTitle
            NovaDestination.SETTINGS -> strings.settingsTitle
            NovaDestination.ABOUT -> strings.aboutTitle
        }

        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                ModalDrawerSheet(
                    modifier = Modifier.width(300.dp),
                    drawerContainerColor = MaterialTheme.colorScheme.surface,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 18.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        ) {
                            NovaLogoAvatar(size = 44.dp)
                            Column {
                                Text(
                                    text = "Nova AI",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = strings.appTagline,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        // All 9 required menu entries
                        NavigationDrawerItem(
                            label = { Text(strings.navChat) },
                            selected = destination == NovaDestination.CHAT,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.CHAT)
                            },
                            icon = { Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_chat"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navNewChat) },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.startNewChat()
                            },
                            icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_new_chat"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navHistory) },
                            selected = destination == NovaDestination.HISTORY,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.HISTORY)
                            },
                            icon = { Icon(Icons.Filled.History, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_history"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navExplore) },
                            selected = destination == NovaDestination.EXPLORE,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.EXPLORE)
                            },
                            icon = { Icon(Icons.Filled.Explore, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_explore"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navSaved) },
                            selected = destination == NovaDestination.SAVED,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.SAVED)
                            },
                            icon = { Icon(Icons.Filled.Bookmark, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_saved"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navAnalysis) },
                            selected = destination == NovaDestination.ANALYSIS,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.ANALYSIS)
                            },
                            icon = { Icon(Icons.Filled.Description, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_analysis"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navVoice) },
                            selected = destination == NovaDestination.VOICE,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.VOICE)
                            },
                            icon = { Icon(Icons.Filled.GraphicEq, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_voice"),
                        )

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        NavigationDrawerItem(
                            label = { Text(strings.navSettings) },
                            selected = destination == NovaDestination.SETTINGS,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.SETTINGS)
                            },
                            icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_settings"),
                        )
                        NavigationDrawerItem(
                            label = { Text(strings.navAbout) },
                            selected = destination == NovaDestination.ABOUT,
                            onClick = {
                                scope.launch { drawerState.close() }
                                viewModel.navigateTo(NovaDestination.ABOUT)
                            },
                            icon = { Icon(Icons.Filled.Info, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_about"),
                        )

                        Spacer(Modifier.weight(1f))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                        if (userDisplayName.isNotBlank() || userEmail.isNotBlank()) {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            ) {
                                if (userDisplayName.isNotBlank()) {
                                    Text(
                                        text = userDisplayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                                if (userEmail.isNotBlank()) {
                                    Text(
                                        text = userEmail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                        NavigationDrawerItem(
                            label = { Text(if (strings.isBn) "সাইন আউট" else "Sign Out") },
                            selected = false,
                            onClick = {
                                scope.launch { drawerState.close() }
                                signOutFromNova(credentialManager, scope)
                            },
                            icon = { Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null) },
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).testTag("nav_sign_out"),
                        )
                    }
                }
            },
        ) {
            Scaffold(
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                        ),
                        navigationIcon = {
                            IconButton(
                                onClick = { scope.launch { drawerState.open() } },
                                modifier = Modifier.testTag("open_drawer_button"),
                            ) {
                                Icon(Icons.Filled.Menu, contentDescription = "Menu")
                            }
                        },
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                if (destination == NovaDestination.CHAT) {
                                    NovaLogoAvatar(size = 28.dp)
                                }
                                Text(
                                    text = currentTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        },
                        actions = {
                            // Clear visible microphone indicator when active or wake service running
                            AnimatedVisibility(visible = speechState.isListening || wakeRunning) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.16f),
                                    modifier = Modifier.padding(end = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Mic,
                                            contentDescription = strings.micActiveIndicator,
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = if (strings.isBn) "মাইক" else "Mic",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            }
                            if (ttsState.isSpeaking) {
                                IconButton(
                                    onClick = { viewModel.stopSpeaking() },
                                    modifier = Modifier.testTag("topbar_stop_tts_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.VolumeOff,
                                        contentDescription = strings.stopSpeaking,
                                        tint = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                            if (destination == NovaDestination.CHAT) {
                                IconButton(
                                    onClick = { viewModel.startNewChat() },
                                    modifier = Modifier.testTag("topbar_new_chat_button"),
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = strings.navNewChat)
                                }
                            }
                        },
                    )
                },
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    when (destination) {
                        NovaDestination.CHAT -> ChatScreen(
                            messages = messages,
                            strings = strings,
                            isLiveAiConnected = viewModel.isLiveAiConnected,
                            webSearchEnabled = webSearchEnabled,
                            isGenerating = isGenerating,
                            pendingAttachment = pendingAttachment,
                            speechState = speechState,
                            ttsState = ttsState,
                            onToggleWebSearch = { viewModel.toggleWebSearch() },
                            onSendMessage = { viewModel.sendMessage(it) },
                            onEditMessage = { msg, newText -> viewModel.editAndResend(msg, newText) },
                            onRegenerateMessage = { viewModel.regenerateLastReply(it) },
                            onToggleSaveMessage = {
                                viewModel.toggleSaveMessage(it, strings.bookmarked, strings.bookmarkRemoved)
                            },
                            onToggleSpeakMessage = { viewModel.toggleSpeakMessage(it) },
                            onClearAttachment = { viewModel.clearPendingAttachment() },
                            onPickPhoto = {
                                pickForAnalysis = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTakePhoto = {
                                pickForAnalysis = false
                                cameraLauncher.launch(null)
                            },
                            onPickPdf = {
                                pickForAnalysis = false
                                pdfPickerLauncher.launch(arrayOf("application/pdf"))
                            },
                            onToggleVoiceInput = {
                                if (speechState.isListening) viewModel.stopVoiceListening()
                                else requestStartVoice("chat")
                            },
                            onOpenVoiceScreen = { viewModel.navigateTo(NovaDestination.VOICE) },
                            onShowToast = { viewModel.showToast(it) },
                        )

                        NovaDestination.HISTORY -> ChatHistoryScreen(
                            sessions = sessions,
                            strings = strings,
                            onOpenSession = { viewModel.openSession(it) },
                            onDeleteSession = { viewModel.deleteSession(it) },
                        )

                        NovaDestination.EXPLORE -> ExploreScreen(
                            strings = strings,
                            onLaunchPrompt = { prompt ->
                                viewModel.navigateTo(NovaDestination.CHAT)
                                viewModel.sendMessage(prompt)
                            },
                            onNavigate = { viewModel.navigateTo(it) },
                        )

                        NovaDestination.SAVED -> SavedMessagesScreen(
                            savedMessages = savedMessages,
                            strings = strings,
                            onOpenSourceChat = { viewModel.openSavedSourceChat(it) },
                            onDeleteSaved = { viewModel.deleteSavedMessage(it) },
                            onSpeakText = { viewModel.ttsManager.speak(it, settings.language, null) },
                            onShowToast = { viewModel.showToast(it) },
                        )

                        NovaDestination.ANALYSIS -> AnalysisScreen(
                            strings = strings,
                            isLiveAiConnected = viewModel.isLiveAiConnected,
                            attachment = analysisAttachment,
                            previewBitmap = analysisPreviewBitmap,
                            analysisResult = analysisResult,
                            isAnalyzing = isAnalyzing,
                            onPickPhoto = {
                                pickForAnalysis = true
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onTakePhoto = {
                                pickForAnalysis = true
                                cameraLauncher.launch(null)
                            },
                            onPickPdf = {
                                pickForAnalysis = true
                                pdfPickerLauncher.launch(arrayOf("application/pdf"))
                            },
                            onAnalyze = { viewModel.runDocumentAnalysis(it) },
                            onSendToChat = { viewModel.sendAnalysisToChat(it) },
                        )

                        NovaDestination.VOICE -> VoiceAssistantScreen(
                            strings = strings,
                            isLiveAiConnected = viewModel.isLiveAiConnected,
                            hasMicPermission = hasMicPermission,
                            isGenerating = isGenerating,
                            speechState = speechState,
                            ttsState = ttsState,
                            lastTranscript = lastVoiceTranscript,
                            lastReply = lastVoiceReply,
                            onRequestMicPermission = {
                                pendingVoiceAction = "voice"
                                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            },
                            onToggleListening = {
                                if (speechState.isListening) viewModel.stopVoiceListening()
                                else requestStartVoice("voice")
                            },
                            onStopSpeaking = { viewModel.stopSpeaking() },
                            onQuickCommand = { viewModel.runQuickCommand(it) },
                        )

                        NovaDestination.SETTINGS -> SettingsScreen(
                            settings = settings,
                            strings = strings,
                            wakeServiceRunning = wakeRunning,
                            onLanguageChange = { viewModel.setLanguage(it) },
                            onThemeChange = { viewModel.setThemeMode(it) },
                            onAutoSpeakChange = { viewModel.setAutoSpeak(it) },
                            onDefaultWebSearchChange = { viewModel.setDefaultWebSearch(it) },
                            onToggleWakeWord = { toggleWakeWordWithPermissions(it) },
                            onSetPin = { viewModel.setLocalPin(it) },
                            onRemovePin = { viewModel.clearLocalPin() },
                            onClearHistory = { viewModel.clearAllHistory(strings.historyClearedToast) },
                            onShowToast = { viewModel.showToast(it) },
                        )

                        NovaDestination.ABOUT -> AboutScreen(
                            strings = strings,
                            hasMicPermission = hasMicPermission,
                        )
                    }
                }
            }
        }

        sensitiveRequest?.let { req ->
            SensitiveCommandDialog(
                request = req,
                strings = strings,
                onConfirm = { viewModel.confirmSensitiveAction() },
                onDismiss = { viewModel.dismissSensitiveAction() },
            )
        }
    }
}
