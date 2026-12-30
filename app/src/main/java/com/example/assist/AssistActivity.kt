package com.example.assist

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainActivity
import com.example.core.HybridExecutionOutcome
import com.example.core.VoiceController
import com.example.core.YamanRuntime
import com.example.core.configureAppCheck
import com.example.data.ChatMessage
import com.example.data.HaConnectionConfig
import com.example.data.HaConnectionStatus
import com.example.data.LocalSmartHomeEngine
import com.example.data.PendingSecurityConfirmation
import com.example.data.WebSource
import com.example.ui.components.JarvisOrbMode
import com.example.ui.components.JarvisOrbPalette
import com.example.ui.components.JarvisVoiceOrb
import com.example.ui.theme.AuraEvTheme
import com.example.ui.theme.JarvisTurquoise
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarmAmber
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Tony Stark JARVIS-style Lock-Screen & Over-All-Apps Hologram Overlay Activity.
 * - Wakes and floats directly over the lock screen or any running app.
 * - When triggered by "Yaman", speaks a JARVIS greeting ("Evet efendim...", "Buyurun efendim...")
 *   and automatically engages the microphone the instant the greeting finishes.
 * - Answers smart home (0 ms local), MGM Sancaktepe weather, and live Google Search questions.
 * - Smoothly disappears completely from the screen once the conversation finishes so the orb
 *   never clutters the home screen or active app.
 */
class AssistActivity : ComponentActivity() {

    private var triggerCounter by mutableIntStateOf(0)
    private var launchWakeGreeting by mutableStateOf(false)
    private var launchInitialCommand by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable reliable display over lock screen + screen wake-up
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Ensure Firebase App Check is configured even if AssistActivity cold-starts the process
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )

        val runtime = YamanRuntime.get(applicationContext)
        runtime.setOverlayActive(true)
        applyTriggerIntent(intent)

        setContent {
            AuraEvTheme {
                AssistOverlayContent(
                    runtime = runtime,
                    triggerKey = triggerCounter,
                    wakeWithGreeting = launchWakeGreeting,
                    initialCommand = launchInitialCommand,
                    onOpenFullApp = {
                        val mainIntent = Intent(this, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        startActivity(mainIntent)
                        finishOverlayCleanly()
                    },
                    onDismiss = {
                        finishOverlayCleanly()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyTriggerIntent(intent)
    }

    private fun applyTriggerIntent(intent: Intent?) {
        launchWakeGreeting = intent?.getBooleanExtra(EXTRA_WAKE_GREETING, false) == true
        launchInitialCommand = intent?.getStringExtra(EXTRA_INITIAL_COMMAND)?.takeIf { it.isNotBlank() }
        triggerCounter += 1
    }

    private fun finishOverlayCleanly() {
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        YamanRuntime.get(applicationContext).setOverlayActive(false)
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TRIGGER_SOURCE = "extra_trigger_source"
        const val EXTRA_WAKE_GREETING = "extra_wake_greeting"
        const val EXTRA_INITIAL_COMMAND = "extra_initial_command"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AssistOverlayContent(
    runtime: YamanRuntime,
    triggerKey: Int,
    wakeWithGreeting: Boolean,
    initialCommand: String?,
    onOpenFullApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val haStatus by runtime.wsManager.connectionStatus.collectAsStateWithLifecycle()
    val config by runtime.settingsStore.configFlow.collectAsStateWithLifecycle(
        initialValue = HaConnectionConfig()
    )
    val orbPalette = remember(config.orbColorTheme) { JarvisOrbPalette.fromKey(config.orbColorTheme) }
    val weatherReport by runtime.mgmWeather.defaultWeather.collectAsStateWithLifecycle()

    var sheetVisible by remember { mutableStateOf(false) }
    var isListening by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }
    var isSpeaking by remember { mutableStateOf(false) }
    var isGreetingPhase by remember { mutableStateOf(false) }
    var shouldAutoDismissAfterSpeech by remember { mutableStateOf(false) }
    var audioLevel by remember { mutableFloatStateOf(0f) }

    var transcript by remember { mutableStateOf("") }
    var replyText by remember { mutableStateOf("") }
    var statusLabel by remember { mutableStateOf("Emrinizdeyim efendim...") }
    var engineBadge by remember { mutableStateOf<String?>(null) }
    var webSources by remember { mutableStateOf<List<WebSource>>(emptyList()) }
    var pendingSecurity by remember { mutableStateOf<PendingSecurityConfirmation?>(null) }

    var followUpRemainingMs by remember { mutableIntStateOf(0) }
    var followUpTotalMs by remember { mutableIntStateOf(4000) }
    var followUpJob by remember { mutableStateOf<Job?>(null) }
    var sessionHistory by remember { mutableStateOf<List<ChatMessage>>(emptyList()) }
    var voiceControllerRef by remember { mutableStateOf<VoiceController?>(null) }

    fun cancelFollowUp() {
        followUpJob?.cancel()
        followUpJob = null
        followUpRemainingMs = 0
    }

    fun smoothDismiss() {
        cancelFollowUp()
        voiceControllerRef?.stopListening()
        voiceControllerRef?.stopSpeaking()
        sheetVisible = false
        scope.launch {
            delay(180L)
            onDismiss()
        }
    }

    fun startMicNow() {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            transcript = ""
            statusLabel = "Sizi dinliyorum efendim..."
            runtime.feedback.playListenStart()
            voiceControllerRef?.startListening()
        } else {
            statusLabel = "Mikrofon izni gerekli"
        }
    }

    fun startFollowUpWindow(autoCloseWhenExpired: Boolean) {
        val secs = config.followUpSeconds
        if (secs <= 0) {
            if (autoCloseWhenExpired && pendingSecurity == null) {
                scope.launch {
                    delay(900L)
                    smoothDismiss()
                }
            }
            return
        }
        cancelFollowUp()
        val totalMs = secs * 1000
        followUpTotalMs = totalMs
        followUpRemainingMs = totalMs

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            statusLabel = "Başka bir arzunuz var mı? (${secs} sn)"
            voiceControllerRef?.startListening()
        }

        followUpJob = scope.launch {
            val step = 100
            var left = totalMs
            while (left > 0) {
                delay(step.toLong())
                if (isProcessing || isSpeaking || isGreetingPhase) {
                    followUpRemainingMs = 0
                    return@launch
                }
                if (transcript.isNotBlank() && isListening && left < totalMs - 600) {
                    left = totalMs
                } else {
                    left -= step
                }
                followUpRemainingMs = left.coerceAtLeast(0)
            }
            if (!isProcessing && !isSpeaking && pendingSecurity == null && autoCloseWhenExpired) {
                smoothDismiss()
            }
        }
    }

    fun executeCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty() || isProcessing) return
        cancelFollowUp()
        isGreetingPhase = false
        shouldAutoDismissAfterSpeech = false
        webSources = emptyList()

        // Check steel door voice confirmation if pending
        val activePending = pendingSecurity
        if (activePending != null) {
            when {
                LocalSmartHomeEngine.isVoiceConfirmationPositive(trimmed) -> {
                    pendingSecurity = null
                    scope.launch {
                        isProcessing = true
                        statusLabel = "Çelik kapı açılıyor..."
                        val outcome = runtime.executeConfirmedDoorUnlock(activePending.entityId)
                        isProcessing = false
                        when (outcome) {
                            is HybridExecutionOutcome.Completed -> {
                                replyText = outcome.spokenReply
                                engineBadge = outcome.engineLabel
                                statusLabel = outcome.actionSummary ?: "Tamamlandı"
                                if (config.ttsEnabled) {
                                    voiceControllerRef?.speak(outcome.spokenReply)
                                } else {
                                    startFollowUpWindow(autoCloseWhenExpired = true)
                                }
                            }
                            is HybridExecutionOutcome.BlockedOnLockScreen -> {
                                replyText = outcome.spokenReply
                                engineBadge = "Kilit Ekranı Koruması"
                                statusLabel = "Güvenlik Engeli"
                                if (config.ttsEnabled) voiceControllerRef?.speak(outcome.spokenReply)
                            }
                            else -> Unit
                        }
                    }
                    return
                }
                LocalSmartHomeEngine.isVoiceConfirmationNegative(trimmed) -> {
                    pendingSecurity = null
                    replyText = "İşlem iptal edildi efendim, çelik kapı kilitli."
                    engineBadge = "Güvenlik İptali"
                    statusLabel = "İptal edildi"
                    shouldAutoDismissAfterSpeech = true
                    if (config.ttsEnabled) {
                        voiceControllerRef?.speak(replyText)
                    } else {
                        smoothDismiss()
                    }
                    return
                }
                else -> pendingSecurity = null
            }
        }

        transcript = trimmed
        replyText = ""
        isProcessing = true
        statusLabel = "Analiz ediliyor..."

        scope.launch {
            try {
                val outcome = runtime.processCommand(
                    rawInput = trimmed,
                    historyMessages = sessionHistory,
                    conciseOverlayMode = true,
                    onStatusUpdate = { st -> statusLabel = st },
                    onStreamChunk = { partial -> replyText = partial }
                )
                isProcessing = false

                when (outcome) {
                    is HybridExecutionOutcome.Completed -> {
                        replyText = outcome.spokenReply
                        engineBadge = outcome.engineLabel
                        webSources = outcome.webSources
                        statusLabel = outcome.actionSummary ?: "Tamamlandı"
                        shouldAutoDismissAfterSpeech = outcome.shouldDismissAfterSpeech
                        sessionHistory = (sessionHistory + listOf(
                            ChatMessage(role = "user", text = trimmed),
                            ChatMessage(role = "assistant", text = outcome.spokenReply)
                        )).takeLast(8)
                        if (config.ttsEnabled) {
                            voiceControllerRef?.speak(outcome.spokenReply)
                        } else if (outcome.shouldDismissAfterSpeech) {
                            smoothDismiss()
                        } else {
                            startFollowUpWindow(autoCloseWhenExpired = true)
                        }
                    }
                    is HybridExecutionOutcome.NeedsSecurityConfirmation -> {
                        pendingSecurity = outcome.confirmation
                        replyText = outcome.confirmation.spokenPrompt
                        engineBadge = "Kritik Güvenlik Onayı"
                        statusLabel = "Sesli veya dokunarak onaylayın"
                        if (config.ttsEnabled) {
                            voiceControllerRef?.speak(outcome.confirmation.spokenPrompt)
                        } else {
                            startFollowUpWindow(autoCloseWhenExpired = false)
                        }
                    }
                    is HybridExecutionOutcome.BlockedOnLockScreen -> {
                        replyText = outcome.spokenReply
                        engineBadge = "Kilit Ekranı Engeli"
                        statusLabel = "Ekran kilidini açın"
                        if (config.ttsEnabled) {
                            voiceControllerRef?.speak(outcome.spokenReply)
                        } else {
                            startFollowUpWindow(autoCloseWhenExpired = true)
                        }
                    }
                }
            } catch (e: Exception) {
                isProcessing = false
                replyText = e.localizedMessage ?: "Komut işlenirken bir hata oluştu efendim."
                statusLabel = "Hata"
            }
        }
    }

    val voiceController = remember(context) {
        VoiceController(
            context = context,
            onListeningChanged = { listening ->
                isListening = listening
                if (!listening) audioLevel = 0f
            },
            onPartialResult = { partial ->
                transcript = partial
            },
            onFinalResult = { finalText ->
                executeCommand(finalText)
            },
            onError = { errMsg ->
                if (followUpRemainingMs > 0 && pendingSecurity == null && replyText.isNotBlank()) {
                    // Conversation ended silently -> orb disappears completely from home/app screen!
                    smoothDismiss()
                } else if (!isProcessing && !isGreetingPhase) {
                    statusLabel = errMsg
                }
            },
            onSpeakingChanged = { speaking ->
                isSpeaking = speaking
            },
            onRmsLevel = { rms ->
                audioLevel = rms
            },
            onTtsFinished = {
                when {
                    // Greeting ("Evet efendim, buyurun") just ended -> immediately engage microphone!
                    isGreetingPhase -> {
                        isGreetingPhase = false
                        startMicNow()
                    }
                    // User said "teşekkürler/kapat" -> vanish cleanly right after goodbye!
                    shouldAutoDismissAfterSpeech -> {
                        shouldAutoDismissAfterSpeech = false
                        smoothDismiss()
                    }
                    // Normal answer finished -> open short follow-up window, then vanish automatically!
                    !isProcessing -> {
                        transcript = ""
                        startFollowUpWindow(autoCloseWhenExpired = pendingSecurity == null)
                    }
                }
            }
        ).also { voiceControllerRef = it }
    }

    LaunchedEffect(config.ttsSpeechRate) {
        voiceController.setSpeechRate(config.ttsSpeechRate)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            if (wakeWithGreeting && config.ttsEnabled) {
                val greeting = runtime.pickJarvisGreeting()
                isGreetingPhase = true
                replyText = greeting
                statusLabel = "Yaman devrede..."
                voiceController.speak(greeting)
            } else {
                startMicNow()
            }
        } else {
            statusLabel = "Mikrofon izni gerekli — hızlı komutları kullanabilirsiniz"
        }
    }

    // Trigger flow on open or new wake-word intent
    LaunchedEffect(triggerKey) {
        sheetVisible = true
        cancelFollowUp()
        webSources = emptyList()

        val directCmd = initialCommand?.trim()
        if (!directCmd.isNullOrEmpty()) {
            executeCommand(directCmd)
            return@LaunchedEffect
        }

        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!hasMic) {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return@LaunchedEffect
        }

        if (wakeWithGreeting && config.ttsEnabled) {
            // Tony Stark JARVIS greeting first ("Evet efendim, dinliyorum.") -> mic starts right after speech ends!
            val greeting = runtime.pickJarvisGreeting()
            isGreetingPhase = true
            transcript = ""
            replyText = greeting
            engineBadge = "Yaman Aktif"
            statusLabel = "Konuşma bitince mikrofon açılacak..."
            runtime.feedback.playListenStart()
            voiceController.speak(greeting)
        } else {
            startMicNow()
        }
    }

    DisposableEffect(voiceController) {
        onDispose {
            cancelFollowUp()
            voiceController.release()
        }
    }

    val orbMode = when {
        isListening -> JarvisOrbMode.LISTENING
        isProcessing -> JarvisOrbMode.THINKING
        isSpeaking || isGreetingPhase -> JarvisOrbMode.SPEAKING
        else -> JarvisOrbMode.IDLE
    }

    val followUpProgress by animateFloatAsState(
        targetValue = if (followUpTotalMs > 0) {
            (followUpRemainingMs.toFloat() / followUpTotalMs.toFloat()).coerceIn(0f, 1f)
        } else 0f,
        animationSpec = tween(durationMillis = 120, easing = LinearEasing),
        label = "followup_bar"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88020812))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = { smoothDismiss() }
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        AnimatedVisibility(
            visible = sheetVisible,
            enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)) +
                slideInVertically(tween(220)) { it / 2 },
            exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.92f, animationSpec = tween(160)) +
                slideOutVertically(tween(160)) { it / 2 }
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp, bottomStart = 22.dp, bottomEnd = 22.dp),
                color = Color(0xEB071625),
                border = BorderStroke(
                    width = 1.3.dp,
                    brush = Brush.linearGradient(
                        colors = listOf(
                            orbPalette.primaryGlow.copy(alpha = 0.80f),
                            orbPalette.outerGear.copy(alpha = 0.65f),
                            orbPalette.primaryGlow.copy(alpha = 0.50f)
                        )
                    )
                ),
                shadowElevation = 24.dp,
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("assist_glass_overlay_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    orbPalette.primaryGlow.copy(alpha = 0.18f),
                                    Color(0x160A1E33),
                                    Color(0x26020A14)
                                )
                            )
                        )
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Header status row: engine badge + live MGM Sancaktepe temp + open/close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            val routeLabel = when (val st = haStatus) {
                                is HaConnectionStatus.Connected -> "${st.route.label} • ${st.latencyMs}ms"
                                HaConnectionStatus.Connecting -> "HA Bağlanıyor"
                                else -> "Yaman • J.A.R.V.I.S."
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = JarvisTurquoise.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.38f))
                            ) {
                                Text(
                                    text = engineBadge ?: routeLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = JarvisTurquoiseBright,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }

                            weatherReport?.let { w ->
                                val tempLabel = w.currentTempC?.let { "${it.toInt()}°C" } ?: ""
                                if (tempLabel.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = WarmAmber.copy(alpha = 0.14f),
                                        border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.35f))
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.WbSunny,
                                                contentDescription = null,
                                                tint = WarmAmber,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Text(
                                                text = "$tempLabel ${w.district}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = WarmAmber,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onOpenFullApp,
                                modifier = Modifier.testTag("assist_open_full_app")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInNew,
                                    contentDescription = "Tam uygulamayı aç",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { smoothDismiss() },
                                modifier = Modifier.testTag("assist_close_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Asistanı kapat",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Centerpiece: Continuously rotating Golden+Turquoise "Y" JARVIS Hologram Orb
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        JarvisVoiceOrb(
                            mode = orbMode,
                            audioLevel = audioLevel,
                            palette = orbPalette,
                            onClick = {
                                cancelFollowUp()
                                isGreetingPhase = false
                                if (isListening) {
                                    voiceController.stopListening()
                                } else {
                                    startMicNow()
                                }
                            },
                            contentDesc = if (isListening) "Dinlemeyi durdur" else "Mikrofonu başlat",
                            modifier = Modifier
                                .size(96.dp)
                                .testTag("assist_overlay_orb")
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = when {
                                    isListening && transcript.isNotBlank() -> "\"$transcript\""
                                    isListening -> "Dinliyorum efendim..."
                                    replyText.isNotBlank() -> replyText
                                    transcript.isNotBlank() -> "\"$transcript\""
                                    else -> "Emrinizdeyim efendim"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = statusLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isListening || isGreetingPhase) orbPalette.brightGlow else SuccessEmerald,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Surface(
                            onClick = {
                                cancelFollowUp()
                                isGreetingPhase = false
                                if (isListening) {
                                    voiceController.stopListening()
                                } else {
                                    startMicNow()
                                }
                            },
                            shape = CircleShape,
                            color = if (isListening) MaterialTheme.colorScheme.errorContainer else orbPalette.primaryGlow,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("assist_overlay_mic_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                    contentDescription = if (isListening) "Dinlemeyi durdur" else "Konuş",
                                    tint = if (isListening) MaterialTheme.colorScheme.onErrorContainer else Color(0xFF002026),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    // Google Search Grounding Source Attribution Pills
                    if (webSources.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            webSources.take(3).forEach { source ->
                                Surface(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(source.url)).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = SuccessEmerald.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, SuccessEmerald.copy(alpha = 0.42f))
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = null,
                                            tint = SuccessEmerald,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = source.title.take(28),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SuccessEmerald,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Critical Steel Door Unlock Security Confirmation Banner
                    pendingSecurity?.let { sec ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0x33F59E0B),
                            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.75f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("assist_door_confirm_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = WarmAmber,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "${sec.title} — \"Onayla\" deyin veya dokunun",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = WarmAmber,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = { executeCommand("onayla") },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = WarmAmber,
                                            contentColor = Color(0xFF1F1200)
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("assist_confirm_unlock_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LockOpen,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Kapıyı Aç", fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = { executeCommand("iptal") },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("assist_cancel_unlock_btn")
                                    ) {
                                        Text("İptal")
                                    }
                                }
                            }
                        }
                    }

                    // Continuous follow-up auto-disappear countdown bar
                    if (followUpRemainingMs > 0) {
                        LinearProgressIndicator(
                            progress = { followUpProgress },
                            color = orbPalette.primaryGlow,
                            trackColor = orbPalette.primaryGlow.copy(alpha = 0.16f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }

                    // Quick action pills
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val quickPills = listOf(
                            "Salon ışığını aç",
                            "Gece modu",
                            "Hava nasıl?",
                            "Günün haberleri",
                            "Ev özeti"
                        )
                        quickPills.forEach { cmd ->
                            Surface(
                                onClick = {
                                    isGreetingPhase = false
                                    voiceController.stopListening()
                                    executeCommand(cmd)
                                },
                                shape = RoundedCornerShape(50),
                                color = Color(0xCC0D2337),
                                border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.32f)),
                                modifier = Modifier.testTag("assist_pill_${cmd.hashCode()}")
                            ) {
                                Text(
                                    text = cmd,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = JarvisTurquoiseBright,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
