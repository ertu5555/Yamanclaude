package com.example.core

import android.app.KeyguardManager
import android.content.Context
import android.os.SystemClock
import com.example.data.ChatMessage
import com.example.data.GeminiAssistantService
import com.example.data.HaConnectionConfig
import com.example.data.HaExecutionResult
import com.example.data.HaPlannedAction
import com.example.data.HomeAssistantClient
import com.example.data.HomeAssistantWebSocketManager
import com.example.data.LocalCommandResult
import com.example.data.LocalSmartHomeEngine
import com.example.data.MgmWeatherReport
import com.example.data.MgmWeatherService
import com.example.data.PendingSecurityConfirmation
import com.example.data.SettingsStore
import com.example.data.WebSource
import com.example.data.YamanHomeRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.random.Random

sealed interface HybridExecutionOutcome {
    data class Completed(
        val spokenReply: String,
        val actionSummary: String?,
        val latencyMs: Long,
        val engineLabel: String,
        val executionResults: List<HaExecutionResult> = emptyList(),
        val webSources: List<WebSource> = emptyList(),
        val usedGoogleSearch: Boolean = false,
        val hadSuccessAction: Boolean = false,
        val shouldDismissAfterSpeech: Boolean = false
    ) : HybridExecutionOutcome

    data class NeedsSecurityConfirmation(
        val confirmation: PendingSecurityConfirmation,
        val latencyMs: Long
    ) : HybridExecutionOutcome

    data class BlockedOnLockScreen(
        val spokenReply: String,
        val latencyMs: Long
    ) : HybridExecutionOutcome
}

/**
 * Shared process-level runtime container so MainActivity (AuraViewModel), AssistActivity
 * (lock-screen & over-all-apps JARVIS hologram overlay), and YamanWakeWordService share
 * the SAME warm WebSocket, entity cache, MGM weather cache, Google-Search-grounded Gemini AI,
 * and mic coordination state.
 */
class YamanRuntime private constructor(appContext: Context) {

    private val context = appContext.applicationContext
    private val runtimeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore = SettingsStore(context)
    val haClient = HomeAssistantClient()
    val wsManager = HomeAssistantWebSocketManager(context, haClient)
    val localEngine = LocalSmartHomeEngine()
    val mgmWeather = MgmWeatherService()
    val geminiService = GeminiAssistantService()
    val feedback = FeedbackController(context)

    // Coordinates microphone ownership between always-ready wake-word service and active Assist overlay
    private val _isOverlayActive = MutableStateFlow(false)
    val isOverlayActive: StateFlow<Boolean> = _isOverlayActive.asStateFlow()

    private val _isWakeWordServiceRunning = MutableStateFlow(false)
    val isWakeWordServiceRunning: StateFlow<Boolean> = _isWakeWordServiceRunning.asStateFlow()

    private val jarvisGreetings = listOf(
        "Evet efendim, dinliyorum.",
        "Buyurun efendim.",
        "Emrinizdeyim efendim.",
        "Hazırım efendim, sizi dinliyorum."
    )

    init {
        runtimeScope.launch {
            settingsStore.configFlow.collect { cfg ->
                if (cfg.hasCredentials) {
                    wsManager.connect(cfg)
                } else {
                    wsManager.disconnect()
                }
            }
        }
        runtimeScope.launch {
            mgmWeather.getWeather()
        }
    }

    fun setOverlayActive(active: Boolean) {
        _isOverlayActive.value = active
    }

    fun setWakeWordServiceRunning(running: Boolean) {
        _isWakeWordServiceRunning.value = running
    }

    fun pickJarvisGreeting(): String = jarvisGreetings[Random.nextInt(jarvisGreetings.size)]

    fun isDeviceLocked(): Boolean {
        val km = context.getSystemService(KeyguardManager::class.java)
        return km?.isKeyguardLocked == true
    }

    suspend fun getCurrentConfig(): HaConnectionConfig = settingsStore.configFlow.first()

    suspend fun executeConfirmedDoorUnlock(entityId: String): HybridExecutionOutcome {
        val startMs = SystemClock.elapsedRealtime()
        if (isDeviceLocked()) {
            return HybridExecutionOutcome.BlockedOnLockScreen(
                spokenReply = "Güvenlik nedeniyle kilit ekranından çelik kapı açılamaz efendim.",
                latencyMs = SystemClock.elapsedRealtime() - startMs
            )
        }
        val action = HaPlannedAction(
            domain = "lock",
            service = "unlock",
            entityId = entityId,
            friendlyName = "Çelik Kapı"
        )
        val exec = wsManager.executePlannedAction(action)
        val elapsed = SystemClock.elapsedRealtime() - startMs
        return if (exec.succeeded) {
            feedback.playCommandSuccess()
            HybridExecutionOutcome.Completed(
                spokenReply = "Çelik kapı açıldı efendim.",
                actionSummary = "✓ ${exec.detail}",
                latencyMs = elapsed,
                engineLabel = "Güvenli Kilit ($elapsed ms)",
                executionResults = listOf(exec),
                hadSuccessAction = true
            )
        } else {
            HybridExecutionOutcome.Completed(
                spokenReply = "Çelik kapı açılamadı efendim, bağlantıyı kontrol edin.",
                actionSummary = "✕ ${exec.detail}",
                latencyMs = elapsed,
                engineLabel = "Home Assistant Hatası",
                executionResults = listOf(exec),
                hadSuccessAction = false
            )
        }
    }

    suspend fun processCommand(
        rawInput: String,
        historyMessages: List<ChatMessage>,
        conciseOverlayMode: Boolean,
        onStatusUpdate: (String) -> Unit = {},
        onStreamChunk: (String) -> Unit = {}
    ): HybridExecutionOutcome {
        val startMs = SystemClock.elapsedRealtime()
        val cfg = getCurrentConfig()
        val liveEntitiesMap = wsManager.entitiesMap.value
        val liveEntitiesList = wsManager.entitiesList.value
        val isHaConnected = cfg.hasCredentials && wsManager.isConnected()

        // Quick polite dismiss phrases in overlay mode
        if (conciseOverlayMode && isConversationEndPhrase(rawInput)) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            return HybridExecutionOutcome.Completed(
                spokenReply = "Rica ederim efendim, ihtiyaç duyduğunuzda seslenmeniz yeterli.",
                actionSummary = null,
                latencyMs = elapsed,
                engineLabel = "Yaman Hazır",
                shouldDismissAfterSpeech = true
            )
        }

        // --- TIER 1: INSTANT LOCAL RULE ENGINE (0 ms AI DELAY) ---
        when (val local = localEngine.parse(rawInput, liveEntitiesMap)) {
            is LocalCommandResult.WeatherQuery -> {
                onStatusUpdate("MGM canlı hava durumu alınıyor...")
                val weatherRes = mgmWeather.getWeather(local.province, local.district)
                val elapsed = SystemClock.elapsedRealtime() - startMs
                return if (weatherRes.isSuccess) {
                    val report = weatherRes.getOrThrow()
                    feedback.playCommandSuccess()
                    HybridExecutionOutcome.Completed(
                        spokenReply = report.formatShortSpokenSummary(
                            askTomorrow = local.askTomorrow,
                            askRain = local.askRain
                        ),
                        actionSummary = "MGM • ${report.locationLabel} (${report.conditionText})",
                        latencyMs = elapsed,
                        engineLabel = "MGM Canlı ($elapsed ms)",
                        hadSuccessAction = true
                    )
                } else {
                    HybridExecutionOutcome.Completed(
                        spokenReply = "Meteoroloji servisine şu an ulaşılamadı efendim, tekrar deneyin.",
                        actionSummary = "✕ MGM bağlantısı kurulamadı",
                        latencyMs = elapsed,
                        engineLabel = "MGM Hatası"
                    )
                }
            }

            is LocalCommandResult.RequiresDoorUnlockConfirmation -> {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                if (isDeviceLocked()) {
                    return HybridExecutionOutcome.BlockedOnLockScreen(
                        spokenReply = "Güvenlik için kilit ekranından çelik kapı açılamaz efendim. Önce ekran kilidini açın.",
                        latencyMs = elapsed
                    )
                }
                feedback.playSecurityPrompt()
                return HybridExecutionOutcome.NeedsSecurityConfirmation(
                    confirmation = PendingSecurityConfirmation(
                        entityId = local.entityId,
                        title = "Çelik Kapı Kilidini Aç",
                        spokenPrompt = "Çelik kapıyı açayım mı efendim? Onayla."
                    ),
                    latencyMs = elapsed
                )
            }

            is LocalCommandResult.DirectStatusAnswer -> {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                feedback.playCommandSuccess()
                return HybridExecutionOutcome.Completed(
                    spokenReply = local.spokenReply,
                    actionSummary = "✓ ${local.summaryTitle} ($elapsed ms)",
                    latencyMs = elapsed,
                    engineLabel = "Yerel Motor ($elapsed ms)",
                    hadSuccessAction = true
                )
            }

            is LocalCommandResult.ExecuteActions -> {
                if (!cfg.hasCredentials) {
                    val elapsed = SystemClock.elapsedRealtime() - startMs
                    return HybridExecutionOutcome.Completed(
                        spokenReply = "Home Assistant bağlı değil efendim. Ayarlardan sunucuyu bağlayın.",
                        actionSummary = "Bekleyen HA komutu: ${local.summaryTitle}",
                        latencyMs = elapsed,
                        engineLabel = "Yerel Motor (HA Bağlı Değil)"
                    )
                }
                onStatusUpdate("Anlık komut gönderiliyor...")
                val results = local.actions.map { action ->
                    wsManager.executePlannedAction(action)
                }
                val anySuccess = results.any { it.succeeded }
                val allSuccess = results.all { it.succeeded }
                val elapsed = SystemClock.elapsedRealtime() - startMs
                if (anySuccess) {
                    feedback.playCommandSuccess()
                }
                val summary = results.take(4).joinToString(" • ") { r ->
                    if (r.succeeded) "✓ ${r.detail}" else "✕ ${r.detail}"
                } + if (results.size > 4) " (+${results.size - 4} cihaz)" else ""

                val spoken = if (allSuccess || anySuccess) {
                    local.spokenReply
                } else {
                    "Home Assistant komutunu uygulayamadı efendim, bağlantıyı kontrol edin."
                }
                return HybridExecutionOutcome.Completed(
                    spokenReply = spoken,
                    actionSummary = summary,
                    latencyMs = elapsed,
                    engineLabel = "Yerel Motor ($elapsed ms)",
                    executionResults = results,
                    hadSuccessAction = anySuccess
                )
            }

            LocalCommandResult.NoMatch -> Unit
        }

        // --- TIER 2: GEMINI AI + GOOGLE SEARCH GROUNDING + LIVE MGM WEATHER CONTEXT ---
        onStatusUpdate("Google ve yapay zeka ile araştırılıyor...")

        val (prov, dist) = MgmWeatherService.detectLocationFromQuery(rawInput)
        val weatherReport: MgmWeatherReport? = mgmWeather.getWeather(prov, dist).getOrNull()
            ?: mgmWeather.defaultWeather.value

        val plan = geminiService.planSmartHomeActions(
            userMessage = rawInput,
            entities = liveEntitiesList
        )

        val unlockAction = plan.actions.firstOrNull {
            it.domain == "lock" && it.service == "unlock"
        }
        if (unlockAction != null) {
            val elapsed = SystemClock.elapsedRealtime() - startMs
            if (isDeviceLocked()) {
                return HybridExecutionOutcome.BlockedOnLockScreen(
                    spokenReply = "Güvenlik için kilit ekranından çelik kapı açılamaz efendim.",
                    latencyMs = elapsed
                )
            }
            feedback.playSecurityPrompt()
            return HybridExecutionOutcome.NeedsSecurityConfirmation(
                confirmation = PendingSecurityConfirmation(
                    entityId = unlockAction.entityId.ifBlank { YamanHomeRegistry.LOCK_CELIK_KAPI },
                    title = "Çelik Kapı Kilidini Aç",
                    spokenPrompt = "Çelik kapıyı açayım mı efendim? Onayla."
                ),
                latencyMs = elapsed
            )
        }

        val executionResults = mutableListOf<HaExecutionResult>()
        if (plan.hasActions && cfg.hasCredentials) {
            onStatusUpdate("Home Assistant cihazları kontrol ediliyor...")
            for (action in plan.actions) {
                if (action.entityId in YamanHomeRegistry.PROTECTED_ENTITIES && action.service == "turn_off") {
                    continue
                }
                executionResults.add(wsManager.executePlannedAction(action))
            }
            if (executionResults.any { it.succeeded }) {
                feedback.playCommandSuccess()
            }
        }

        onStatusUpdate("Yaman yanıtlıyor...")
        val chosenModel = com.example.data.YamanAiModel.fromId(cfg.selectedModelId)
        val replyResult = geminiService.streamAssistantReply(
            userMessage = rawInput,
            historyMessages = historyMessages,
            entities = wsManager.entitiesList.value,
            isHaConnected = isHaConnected || executionResults.any { it.succeeded },
            plannedActions = plan.actions,
            executionResults = executionResults,
            weatherReport = weatherReport,
            persona = cfg.assistantPersona,
            selectedModelId = chosenModel.modelId,
            conciseOverlayMode = conciseOverlayMode,
            onChunk = onStreamChunk
        )

        val elapsed = SystemClock.elapsedRealtime() - startMs
        val actionSummaryParts = mutableListOf<String>()
        if (executionResults.isNotEmpty()) {
            actionSummaryParts.add(
                executionResults.joinToString(" • ") { res ->
                    if (res.succeeded) "✓ ${res.detail}" else "✕ ${res.detail}"
                }
            )
        } else if (plan.hasActions && !cfg.hasCredentials) {
            actionSummaryParts.add(
                "Bekleyen HA komutu: " + plan.actions.joinToString(" • ") { it.toHumanDescription() }
            )
        }
        if (replyResult.usedGoogleSearch) {
            val sourceTitles = replyResult.sources.take(2).joinToString(", ") { it.title }
            val searchTag = if (sourceTitles.isNotBlank()) {
                "Google Arama: $sourceTitles"
            } else {
                "Google Arama ile doğrulandı"
            }
            actionSummaryParts.add(searchTag)
        }

        val finalSummary = actionSummaryParts
            .joinToString(" • ")
            .takeIf { it.isNotBlank() }
            ?.take(950)

        val engineLabel = if (replyResult.usedGoogleSearch) {
            "Google + ${chosenModel.displayName} ($elapsed ms)"
        } else {
            "${chosenModel.displayName} ($elapsed ms)"
        }

        return HybridExecutionOutcome.Completed(
            spokenReply = replyResult.text.ifBlank { "Emrinizdeyim efendim." },
            actionSummary = finalSummary,
            latencyMs = elapsed,
            engineLabel = engineLabel,
            executionResults = executionResults,
            webSources = replyResult.sources,
            usedGoogleSearch = replyResult.usedGoogleSearch,
            hadSuccessAction = executionResults.any { it.succeeded } || replyResult.usedGoogleSearch
        )
    }

    companion object {
        @Volatile
        private var instance: YamanRuntime? = null

        fun get(context: Context): YamanRuntime {
            return instance ?: synchronized(this) {
                instance ?: YamanRuntime(context.applicationContext).also { instance = it }
            }
        }

        fun isConversationEndPhrase(raw: String): Boolean {
            val n = LocalSmartHomeEngine.normalizeTr(raw)
            return n == "tamam" || n == "tesekkurler" || n == "tesekkur ederim" ||
                n == "sag ol" || n == "sagol" || n == "kapat" || n == "gorusuruz" ||
                n == "bu kadar" || n == "gerek yok" || n == "yeterli" || n == "iptal"
        }
    }
}
