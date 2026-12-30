package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.assist.YamanWakeWordService
import com.example.core.VoiceController
import com.example.core.YamanRuntime
import com.example.core.authStateFlow
import com.example.core.signOut
import com.example.data.FirestoreRepository
import com.example.data.UiState
import com.example.ui.components.JarvisOrbMode
import com.example.ui.components.JarvisOrbPalette
import com.example.ui.components.JarvisVoiceHudOverlay
import com.example.ui.screens.AssistantPane
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.SettingsPane
import com.example.ui.screens.SmartHomePane
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.viewmodel.AuraViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class AuraDestination {
    ASSISTANT,
    SMART_HOME,
    SETTINGS
}

@Composable
fun AuraAppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        AuthScreen(onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ })
    } else {
        key(user.uid) {
            AuraMainShell(
                currentUserId = user.uid,
                userEmail = user.email,
                userDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuraMainShell(
    currentUserId: String,
    userEmail: String?,
    userDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val runtime = remember(context) { YamanRuntime.get(context) }

    val auraViewModel: AuraViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AuraViewModel(
                    currentUserId = currentUserId,
                    firestoreRepository = FirestoreRepository(db),
                    runtime = YamanRuntime.get(app.applicationContext)
                )
            }
        }
    )

    val messagesState by auraViewModel.messagesState.collectAsStateWithLifecycle()
    val routinesState by auraViewModel.routinesState.collectAsStateWithLifecycle()
    val configState by auraViewModel.configState.collectAsStateWithLifecycle()
    val turnState by auraViewModel.turnState.collectAsStateWithLifecycle()
    val smartHomeState by auraViewModel.smartHomeState.collectAsStateWithLifecycle()
    val weatherReport by auraViewModel.weatherState.collectAsStateWithLifecycle()
    val isWakeWordRunning by auraViewModel.isWakeWordRunning.collectAsStateWithLifecycle()
    val orbPalette = remember(configState.orbColorTheme) {
        JarvisOrbPalette.fromKey(configState.orbColorTheme)
    }

    var currentDestination by rememberSaveable { mutableStateOf(AuraDestination.ASSISTANT) }
    var showVoiceHud by rememberSaveable { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var partialTranscript by remember { mutableStateOf("") }
    var audioLevel by remember { mutableFloatStateOf(0f) }

    // Keep always-ready Yaman wake-word service synced with user preference & mic permission
    LaunchedEffect(configState.wakeWordEnabled) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (configState.wakeWordEnabled && hasMic) {
            YamanWakeWordService.start(context)
        } else if (!configState.wakeWordEnabled && isWakeWordRunning) {
            YamanWakeWordService.stop(context)
        }
    }

    // Pause background wake-word mic while in-app Voice HUD is actively listening
    LaunchedEffect(showVoiceHud) {
        runtime.setOverlayActive(showVoiceHud)
    }
    DisposableEffect(runtime) {
        onDispose { runtime.setOverlayActive(false) }
    }

    // VoiceController for SpeechRecognizer + Turkish TextToSpeech with haptic feedback
    val voiceController = remember(context, currentUserId) {
        VoiceController(
            context = context,
            onListeningChanged = { listening ->
                isListening = listening
                if (!listening) audioLevel = 0f
            },
            onPartialResult = { partial ->
                partialTranscript = partial
            },
            onFinalResult = { finalTranscript ->
                partialTranscript = finalTranscript
                showVoiceHud = false
                currentDestination = AuraDestination.ASSISTANT
                auraViewModel.sendMessage(finalTranscript)
            },
            onError = { errMsg ->
                scope.launch { snackbarHostState.showSnackbar(errMsg) }
            },
            onSpeakingChanged = { speaking ->
                isSpeaking = speaking
            },
            onRmsLevel = { rms ->
                audioLevel = rms
            }
        )
    }

    LaunchedEffect(configState.ttsSpeechRate) {
        voiceController.setSpeechRate(configState.ttsSpeechRate)
    }

    DisposableEffect(voiceController) {
        onDispose { voiceController.release() }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            partialTranscript = ""
            showVoiceHud = true
            runtime.feedback.playListenStart()
            voiceController.startListening()
        } else {
            showVoiceHud = true
            scope.launch {
                snackbarHostState.showSnackbar("Mikrofon izni verilmedi. Hızlı komutları kullanabilir veya izni Ayarlar'dan açabilirsiniz.")
            }
        }
    }

    val openVoiceHudAndListen: () -> Unit = {
        val hasMicPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMicPermission) {
            partialTranscript = ""
            showVoiceHud = true
            runtime.feedback.playListenStart()
            voiceController.startListening()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(auraViewModel) {
        auraViewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }
    LaunchedEffect(auraViewModel, voiceController) {
        auraViewModel.ttsSpeakEvents.collect { reply ->
            voiceController.speak(reply)
        }
    }

    BackHandler(enabled = showVoiceHud || currentDestination != AuraDestination.ASSISTANT) {
        when {
            showVoiceHud -> {
                voiceController.stopListening()
                showVoiceHud = false
            }
            currentDestination != AuraDestination.ASSISTANT -> {
                currentDestination = AuraDestination.ASSISTANT
            }
        }
    }

    val orbMode = when {
        isListening -> JarvisOrbMode.LISTENING
        turnState.isProcessing -> JarvisOrbMode.THINKING
        isSpeaking -> JarvisOrbMode.SPEAKING
        else -> JarvisOrbMode.IDLE
    }

    val routinesList = (routinesState as? UiState.Success)?.data.orEmpty()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTabletOrWide = maxWidth >= 600.dp
        val isDualPaneHub = maxWidth >= 840.dp

        Box(modifier = Modifier.fillMaxSize()) {
            Scaffold(
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    if (!isTabletOrWide) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AuraDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest, selected),
                                            contentDescription = destinationLabel(dest),
                                            modifier = Modifier.size(22.dp)
                                        )
                                    },
                                    label = { Text(destinationLabel(dest)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = JarvisTurquoiseBright,
                                        selectedTextColor = JarvisTurquoiseBright,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("nav_${dest.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTabletOrWide) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.fillMaxHeight()
                        ) {
                            AuraDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = destinationIcon(dest, selected),
                                            contentDescription = destinationLabel(dest),
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    label = { Text(destinationLabel(dest)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = JarvisTurquoiseBright,
                                        selectedTextColor = JarvisTurquoiseBright,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    modifier = Modifier.testTag("rail_${dest.name.lowercase()}")
                                )
                            }
                        }
                        VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }

                    when {
                        isDualPaneHub && currentDestination != AuraDestination.SETTINGS -> {
                            AssistantPane(
                                messagesState = messagesState,
                                routines = routinesList,
                                turnState = turnState,
                                haStatus = smartHomeState.connectionStatus,
                                weatherReport = weatherReport,
                                orbMode = orbMode,
                                orbPalette = orbPalette,
                                audioLevel = audioLevel,
                                ttsEnabled = configState.ttsEnabled,
                                isSpeaking = isSpeaking,
                                onSendMessage = auraViewModel::sendMessage,
                                onOpenVoiceHud = openVoiceHudAndListen,
                                onToggleTts = auraViewModel::setTtsEnabled,
                                onStopSpeaking = { voiceController.stopSpeaking() },
                                onClearHistory = auraViewModel::clearChatHistory,
                                onDismissError = auraViewModel::dismissTurnError,
                                onConfirmDoorUnlock = auraViewModel::confirmPendingDoorUnlock,
                                onCancelDoorUnlock = auraViewModel::cancelPendingDoorUnlock,
                                modifier = Modifier
                                    .weight(1.12f)
                                    .fillMaxHeight()
                            )
                            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SmartHomePane(
                                smartHomeState = smartHomeState,
                                routinesState = routinesState,
                                weatherReport = weatherReport,
                                onRefresh = auraViewModel::refreshHomeAssistantStates,
                                onRefreshWeather = auraViewModel::refreshWeather,
                                onToggleEntity = auraViewModel::toggleEntity,
                                onToggleRoom = auraViewModel::toggleRoomDevices,
                                onLockSteelDoor = auraViewModel::lockSteelDoorNow,
                                onRequestSteelDoorUnlock = auraViewModel::requestSteelDoorUnlock,
                                onSetBrightness = auraViewModel::setLightBrightness,
                                onSetTemperature = auraViewModel::setClimateTemperature,
                                onRunCommand = { prompt -> auraViewModel.sendMessage(prompt) },
                                onSaveRoutine = auraViewModel::saveRoutine,
                                onDeleteRoutine = auraViewModel::deleteRoutine,
                                modifier = Modifier
                                    .weight(0.88f)
                                    .fillMaxHeight()
                            )
                        }

                        currentDestination == AuraDestination.ASSISTANT -> {
                            AssistantPane(
                                messagesState = messagesState,
                                routines = routinesList,
                                turnState = turnState,
                                haStatus = smartHomeState.connectionStatus,
                                weatherReport = weatherReport,
                                orbMode = orbMode,
                                orbPalette = orbPalette,
                                audioLevel = audioLevel,
                                ttsEnabled = configState.ttsEnabled,
                                isSpeaking = isSpeaking,
                                onSendMessage = auraViewModel::sendMessage,
                                onOpenVoiceHud = openVoiceHudAndListen,
                                onToggleTts = auraViewModel::setTtsEnabled,
                                onStopSpeaking = { voiceController.stopSpeaking() },
                                onClearHistory = auraViewModel::clearChatHistory,
                                onDismissError = auraViewModel::dismissTurnError,
                                onConfirmDoorUnlock = auraViewModel::confirmPendingDoorUnlock,
                                onCancelDoorUnlock = auraViewModel::cancelPendingDoorUnlock,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        currentDestination == AuraDestination.SMART_HOME -> {
                            SmartHomePane(
                                smartHomeState = smartHomeState,
                                routinesState = routinesState,
                                weatherReport = weatherReport,
                                onRefresh = auraViewModel::refreshHomeAssistantStates,
                                onRefreshWeather = auraViewModel::refreshWeather,
                                onToggleEntity = auraViewModel::toggleEntity,
                                onToggleRoom = auraViewModel::toggleRoomDevices,
                                onLockSteelDoor = auraViewModel::lockSteelDoorNow,
                                onRequestSteelDoorUnlock = auraViewModel::requestSteelDoorUnlock,
                                onSetBrightness = auraViewModel::setLightBrightness,
                                onSetTemperature = auraViewModel::setClimateTemperature,
                                onRunCommand = { prompt ->
                                    currentDestination = AuraDestination.ASSISTANT
                                    auraViewModel.sendMessage(prompt)
                                },
                                onSaveRoutine = auraViewModel::saveRoutine,
                                onDeleteRoutine = auraViewModel::deleteRoutine,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        currentDestination == AuraDestination.SETTINGS -> {
                            SettingsPane(
                                userEmail = userEmail,
                                userDisplayName = userDisplayName,
                                config = configState,
                                haStatus = smartHomeState.connectionStatus,
                                weatherReport = weatherReport,
                                isWakeWordRunning = isWakeWordRunning,
                                onToggleWakeWord = auraViewModel::setWakeWordEnabled,
                                onSelectModel = auraViewModel::setSelectedModelId,
                                onSelectOrbColor = auraViewModel::setOrbColorTheme,
                                onSaveAndTestHa = auraViewModel::saveAndTestHomeAssistant,
                                onDisconnectHa = auraViewModel::disconnectHomeAssistant,
                                onSetTtsEnabled = auraViewModel::setTtsEnabled,
                                onSetTtsSpeechRate = auraViewModel::setTtsSpeechRate,
                                onSetFollowUpSeconds = auraViewModel::setFollowUpSeconds,
                                onSetPersona = auraViewModel::setAssistantPersona,
                                onRefreshWeather = auraViewModel::refreshWeather,
                                onSignOut = {
                                    YamanWakeWordService.stop(context)
                                    voiceController.release()
                                    signOut(credentialManager = credentialManager, scope = scope)
                                },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }
            }

            JarvisVoiceHudOverlay(
                visible = showVoiceHud,
                mode = orbMode,
                audioLevel = audioLevel,
                partialTranscript = partialTranscript,
                statusSubtitle = turnState.statusLabel,
                palette = orbPalette,
                onStartOrStopListening = {
                    if (isListening) {
                        voiceController.stopListening()
                    } else {
                        openVoiceHudAndListen()
                    }
                },
                onQuickVoiceCommand = { cmd ->
                    voiceController.stopListening()
                    showVoiceHud = false
                    currentDestination = AuraDestination.ASSISTANT
                    auraViewModel.sendMessage(cmd)
                },
                onDismiss = {
                    voiceController.stopListening()
                    showVoiceHud = false
                }
            )
        }
    }
}

@Composable
private fun destinationLabel(dest: AuraDestination): String = when (dest) {
    AuraDestination.ASSISTANT -> stringResource(R.string.nav_assistant)
    AuraDestination.SMART_HOME -> stringResource(R.string.nav_smart_home)
    AuraDestination.SETTINGS -> stringResource(R.string.nav_settings)
}

private fun destinationIcon(dest: AuraDestination, selected: Boolean) = when (dest) {
    AuraDestination.ASSISTANT -> if (selected) Icons.Rounded.AutoAwesome else Icons.Outlined.AutoAwesome
    AuraDestination.SMART_HOME -> if (selected) Icons.Rounded.Home else Icons.Outlined.Home
    AuraDestination.SETTINGS -> if (selected) Icons.Rounded.Settings else Icons.Outlined.Settings
}
