package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.HybridExecutionOutcome
import com.example.core.YamanRuntime
import com.example.data.ChatMessage
import com.example.data.FirestoreRepository
import com.example.data.HaConnectionConfig
import com.example.data.HaConnectionStatus
import com.example.data.HaEntity
import com.example.data.HaExecutionResult
import com.example.data.HaPlannedAction
import com.example.data.LocalSmartHomeEngine
import com.example.data.MgmWeatherReport
import com.example.data.PendingSecurityConfirmation
import com.example.data.SmartRoutine
import com.example.data.UiState
import com.example.data.YamanHomeRegistry
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

private const val VM_TAG = "AuraViewModel"
private const val STOP_TIMEOUT_MS = 5_000L

data class AssistantTurnState(
    val isProcessing: Boolean = false,
    val statusLabel: String? = null,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val lastEngineBadge: String? = null,
    val lastPlannedPreview: List<HaPlannedAction> = emptyList(),
    val lastExecutionResults: List<HaExecutionResult> = emptyList(),
    val pendingSecurity: PendingSecurityConfirmation? = null
)

data class SmartHomeUiState(
    val connectionStatus: HaConnectionStatus = HaConnectionStatus.Disconnected,
    val entities: List<HaEntity> = emptyList(),
    val isRefreshing: Boolean = false,
    val busyEntityIds: Set<String> = emptySet(),
    val selectedDomainFilter: String = "all"
)

class AuraViewModel(
    private val currentUserId: String,
    private val firestoreRepository: FirestoreRepository,
    private val runtime: YamanRuntime
) : ViewModel() {

    val messagesState: StateFlow<UiState<List<ChatMessage>>> =
        firestoreRepository.observeMessages(currentUserId)
            .map<List<ChatMessage>, UiState<List<ChatMessage>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing messages", rootError)
                emit(UiState.Error(rootError.message ?: "Sohbet geçmişi yüklenemedi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val routinesState: StateFlow<UiState<List<SmartRoutine>>> =
        firestoreRepository.observeRoutines(currentUserId)
            .map<List<SmartRoutine>, UiState<List<SmartRoutine>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(VM_TAG, "Error observing routines", rootError)
                emit(UiState.Error(rootError.message ?: "Rutinler yüklenemedi."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val configState: StateFlow<HaConnectionConfig> = runtime.settingsStore.configFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
            initialValue = HaConnectionConfig()
        )

    val weatherState: StateFlow<MgmWeatherReport?> = runtime.mgmWeather.defaultWeather

    val isWakeWordRunning: StateFlow<Boolean> = runtime.isWakeWordServiceRunning

    private val _turnState = MutableStateFlow(AssistantTurnState())
    val turnState: StateFlow<AssistantTurnState> = _turnState.asStateFlow()

    private val _uiControlState = MutableStateFlow(SmartHomeUiState())

    val smartHomeState: StateFlow<SmartHomeUiState> = combine(
        runtime.wsManager.connectionStatus,
        runtime.wsManager.entitiesList,
        _uiControlState
    ) { connStatus, liveEntities, localControls ->
        localControls.copy(
            connectionStatus = connStatus,
            entities = liveEntities
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = SmartHomeUiState()
    )

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _ttsSpeakEvents = MutableSharedFlow<String>(extraBufferCapacity = 2)
    val ttsSpeakEvents: SharedFlow<String> = _ttsSpeakEvents.asSharedFlow()

    init {
        viewModelScope.launch {
            firestoreRepository.seedStarterRoutinesIfEmpty(currentUserId)
        }
        viewModelScope.launch {
            runtime.mgmWeather.getWeather()
        }
    }

    fun selectDomainFilter(domain: String) {
        _uiControlState.update { it.copy(selectedDomainFilter = domain) }
    }

    fun refreshWeather() {
        viewModelScope.launch {
            val res = runtime.mgmWeather.getWeather(forceRefresh = true)
            if (res.isSuccess) {
                val w = res.getOrThrow()
                _snackbarEvents.tryEmit("MGM güncel: ${w.locationLabel} ${w.currentTempC?.toInt() ?: ""}°C, ${w.conditionText}")
            } else {
                _snackbarEvents.tryEmit(res.exceptionOrNull()?.message ?: "MGM hava durumu yenilenemedi.")
            }
        }
    }

    fun saveAndTestHomeAssistant(localUrl: String, remoteUrl: String, accessToken: String) {
        viewModelScope.launch {
            val cleanLocal = normalizeHaUrl(localUrl, preferHttps = false)
            val cleanRemote = normalizeHaUrl(remoteUrl, preferHttps = true)
            val cleanToken = accessToken.trim()

            if (cleanLocal.isEmpty() && cleanRemote.isEmpty()) {
                _snackbarEvents.tryEmit("En az bir yerel IP veya uzak HTTPS (Nabu Casa) adresi girin.")
                return@launch
            }
            if (cleanLocal.isNotEmpty()) {
                val v = runtime.haClient.validateBaseUrl(cleanLocal)
                if (v.isFailure) {
                    _snackbarEvents.tryEmit("Yerel adres: ${v.exceptionOrNull()?.message}")
                    return@launch
                }
            }
            if (cleanRemote.isNotEmpty()) {
                val v = runtime.haClient.validateBaseUrl(cleanRemote)
                if (v.isFailure) {
                    _snackbarEvents.tryEmit("Uzak adres: ${v.exceptionOrNull()?.message}")
                    return@launch
                }
            }
            if (cleanToken.isEmpty()) {
                _snackbarEvents.tryEmit("Lütfen Home Assistant Uzun Ömürlü Erişim Belirtecini girin.")
                return@launch
            }

            runtime.settingsStore.saveHomeAssistantCredentials(cleanLocal, cleanRemote, cleanToken)
            val newCfg = configState.value.copy(
                localUrl = cleanLocal,
                remoteUrl = cleanRemote,
                accessToken = cleanToken
            )
            runtime.wsManager.connect(newCfg, forceReconnect = true)
            _snackbarEvents.tryEmit("Kaydedildi — Home Assistant bağlantısı kuruluyor...")
        }
    }

    private fun normalizeHaUrl(raw: String, preferHttps: Boolean): String {
        val trimmed = raw.trim().trimEnd('/')
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val scheme = if (preferHttps) "https://" else "http://"
        return "$scheme$trimmed"
    }

    fun disconnectHomeAssistant() {
        viewModelScope.launch {
            runtime.settingsStore.clearHomeAssistantCredentials()
            runtime.wsManager.disconnect()
            _snackbarEvents.tryEmit("Home Assistant bağlantısı kaldırıldı.")
        }
    }

    fun refreshHomeAssistantStates() {
        val cfg = configState.value
        if (!cfg.hasCredentials) {
            _snackbarEvents.tryEmit("Önce Ayarlar sekmesinden Home Assistant bağlantısını kurun.")
            return
        }
        viewModelScope.launch {
            _uiControlState.update { it.copy(isRefreshing = true) }
            try {
                if (!runtime.wsManager.isConnected()) {
                    runtime.wsManager.connect(cfg, forceReconnect = true)
                } else {
                    val res = runtime.wsManager.refreshStates()
                    if (res.isSuccess) {
                        _snackbarEvents.tryEmit("Cihazlar senkronize edildi (${res.getOrDefault(emptyList()).size} varlık).")
                    } else {
                        _snackbarEvents.tryEmit(res.exceptionOrNull()?.message ?: "Cihazlar yenilenemedi.")
                    }
                }
            } finally {
                _uiControlState.update { it.copy(isRefreshing = false) }
            }
        }
    }

    fun toggleEntity(entity: HaEntity) {
        // Critical security guard for steel door unlock from UI card as well!
        if (entity.domain == "lock") {
            if (entity.isActive) {
                // Currently locked -> require explicit confirmation before unlocking!
                if (runtime.isDeviceLocked()) {
                    _snackbarEvents.tryEmit("Kilit ekranından çelik kapı açılamaz.")
                    return
                }
                runtime.feedback.playSecurityPrompt()
                _turnState.update {
                    it.copy(
                        pendingSecurity = PendingSecurityConfirmation(
                            entityId = entity.entityId,
                            title = "${entity.friendlyName} Kilidini Aç",
                            spokenPrompt = "Çelik kapıyı açayım mı? Onayla."
                        )
                    )
                }
                if (configState.value.ttsEnabled) {
                    _ttsSpeakEvents.tryEmit("Çelik kapıyı açayım mı? Onayla.")
                }
            } else {
                // Currently unlocked -> lock immediately!
                executeDirectService(
                    entity = entity,
                    service = "lock",
                    payload = JSONObject().put("entity_id", entity.entityId),
                    successLabel = "${entity.friendlyName} kilitlendi."
                )
            }
            return
        }

        val service = when (entity.domain) {
            "light", "switch", "fan" -> if (entity.isActive) "turn_off" else "turn_on"
            "cover" -> if (entity.isActive) "close_cover" else "open_cover"
            "scene", "script" -> "turn_on"
            else -> return
        }
        executeDirectService(
            entity = entity,
            service = service,
            payload = JSONObject().put("entity_id", entity.entityId),
            successLabel = "${entity.friendlyName} güncellendi."
        )
    }

    fun toggleRoomDevices(roomTitle: String, entities: List<HaEntity>, turnOn: Boolean) {
        if (!configState.value.hasCredentials) {
            _snackbarEvents.tryEmit("Home Assistant bağlantısını Ayarlar sekmesinden kurun.")
            return
        }
        val targets = entities.filter { entity ->
            (entity.domain == "light" || entity.domain == "switch") &&
                (turnOn || entity.entityId !in YamanHomeRegistry.PROTECTED_ENTITIES)
        }
        if (targets.isEmpty()) return

        viewModelScope.launch {
            val targetIds = targets.map { it.entityId }.toSet()
            _uiControlState.update { it.copy(busyEntityIds = it.busyEntityIds + targetIds) }
            try {
                val service = if (turnOn) "turn_on" else "turn_off"
                var successCount = 0
                for (entity in targets) {
                    val res = runtime.wsManager.callService(
                        domain = entity.domain,
                        service = service,
                        serviceData = JSONObject().put("entity_id", entity.entityId)
                    )
                    if (res.isSuccess) successCount += 1
                }
                if (successCount > 0) {
                    runtime.feedback.playCommandSuccess()
                    val verb = if (turnOn) "açıldı" else "kapatıldı"
                    _snackbarEvents.tryEmit("$roomTitle cihazları $verb.")
                } else {
                    _snackbarEvents.tryEmit("$roomTitle cihazlarına ulaşılamadı.")
                }
            } finally {
                _uiControlState.update { it.copy(busyEntityIds = it.busyEntityIds - targetIds) }
            }
        }
    }

    fun lockSteelDoorNow() {
        val lockEntity = smartHomeState.value.entities.firstOrNull {
            it.entityId == YamanHomeRegistry.LOCK_CELIK_KAPI
        } ?: HaEntity(
            entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
            domain = "lock",
            friendlyName = "Çelik Kapı",
            state = "unlocked"
        )
        executeDirectService(
            entity = lockEntity,
            service = "lock",
            payload = JSONObject().put("entity_id", lockEntity.entityId),
            successLabel = "Çelik kapı kilitlendi."
        )
    }

    fun requestSteelDoorUnlock() {
        if (runtime.isDeviceLocked()) {
            _snackbarEvents.tryEmit("Güvenlik nedeniyle kilit ekranından çelik kapı açılamaz.")
            return
        }
        runtime.feedback.playSecurityPrompt()
        _turnState.update {
            it.copy(
                pendingSecurity = PendingSecurityConfirmation(
                    entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
                    title = "Çelik Kapı Kilidini Aç",
                    spokenPrompt = "Çelik kapıyı açayım mı? Onayla."
                )
            )
        }
        if (configState.value.ttsEnabled) {
            _ttsSpeakEvents.tryEmit("Çelik kapıyı açayım mı? Onayla.")
        }
    }

    fun confirmPendingDoorUnlock() {
        val pending = _turnState.value.pendingSecurity ?: return
        _turnState.update { it.copy(pendingSecurity = null, isProcessing = true, statusLabel = "Çelik kapı açılıyor...") }
        viewModelScope.launch {
            val outcome = runtime.executeConfirmedDoorUnlock(pending.entityId)
            when (outcome) {
                is HybridExecutionOutcome.Completed -> {
                    firestoreRepository.addMessage(
                        userId = currentUserId,
                        role = "assistant",
                        text = outcome.spokenReply,
                        actionSummary = outcome.actionSummary
                    )
                    _turnState.update {
                        it.copy(
                            isProcessing = false,
                            statusLabel = null,
                            lastEngineBadge = outcome.engineLabel
                        )
                    }
                    if (configState.value.ttsEnabled) _ttsSpeakEvents.tryEmit(outcome.spokenReply)
                }
                is HybridExecutionOutcome.BlockedOnLockScreen -> {
                    _turnState.update { it.copy(isProcessing = false, statusLabel = null) }
                    _snackbarEvents.tryEmit(outcome.spokenReply)
                    if (configState.value.ttsEnabled) _ttsSpeakEvents.tryEmit(outcome.spokenReply)
                }
                else -> _turnState.update { it.copy(isProcessing = false, statusLabel = null) }
            }
        }
    }

    fun cancelPendingDoorUnlock() {
        _turnState.update { it.copy(pendingSecurity = null) }
        _snackbarEvents.tryEmit("Çelik kapı açma işlemi iptal edildi.")
    }

    fun setLightBrightness(entity: HaEntity, brightnessPct: Int) {
        val clamped = brightnessPct.coerceIn(5, 100)
        executeDirectService(
            entity = entity,
            service = "turn_on",
            payload = JSONObject()
                .put("entity_id", entity.entityId)
                .put("brightness_pct", clamped),
            successLabel = "${entity.friendlyName} parlaklığı %$clamped yapıldı."
        )
    }

    fun setClimateTemperature(entity: HaEntity, temperature: Double) {
        val clamped = temperature.coerceIn(entity.minTemp, entity.maxTemp)
        executeDirectService(
            entity = entity,
            service = "set_temperature",
            payload = JSONObject()
                .put("entity_id", entity.entityId)
                .put("temperature", clamped),
            successLabel = "${entity.friendlyName} hedef sıcaklığı ${"%.1f".format(clamped).removeSuffix(".0")}°C yapıldı."
        )
    }

    private fun executeDirectService(
        entity: HaEntity,
        service: String,
        payload: JSONObject,
        successLabel: String
    ) {
        if (!configState.value.hasCredentials) {
            _snackbarEvents.tryEmit("Home Assistant bağlı değil.")
            return
        }
        viewModelScope.launch {
            _uiControlState.update { it.copy(busyEntityIds = it.busyEntityIds + entity.entityId) }
            try {
                val res = runtime.wsManager.callService(
                    domain = entity.domain,
                    service = service,
                    serviceData = payload
                )
                if (res.isSuccess) {
                    runtime.feedback.playCommandSuccess()
                    _snackbarEvents.tryEmit("$successLabel (${res.getOrDefault(0L)} ms)")
                } else {
                    _snackbarEvents.tryEmit(
                        res.exceptionOrNull()?.message ?: "Cihaz komutu gönderilemedi."
                    )
                }
            } finally {
                _uiControlState.update { it.copy(busyEntityIds = it.busyEntityIds - entity.entityId) }
            }
        }
    }

    fun sendMessage(rawInput: String) {
        val prompt = rawInput.trim()
        if (prompt.isEmpty() || _turnState.value.isProcessing) return

        // Handle voice/text confirmation if steel door unlock is awaiting approval
        val activePending = _turnState.value.pendingSecurity
        if (activePending != null) {
            if (LocalSmartHomeEngine.isVoiceConfirmationPositive(prompt)) {
                confirmPendingDoorUnlock()
                return
            }
            if (LocalSmartHomeEngine.isVoiceConfirmationNegative(prompt)) {
                cancelPendingDoorUnlock()
                if (configState.value.ttsEnabled) _ttsSpeakEvents.tryEmit("İptal edildi, kapı kilitli.")
                return
            }
            _turnState.update { it.copy(pendingSecurity = null) }
        }

        val existingHistory = (messagesState.value as? UiState.Success)?.data.orEmpty()
        val cfg = configState.value

        viewModelScope.launch {
            _turnState.update {
                it.copy(
                    isProcessing = true,
                    statusLabel = "Komut işleniyor...",
                    streamingText = "",
                    errorMessage = null
                )
            }

            // 1. Persist user message to Firestore in background/first so history syncs
            val saveUserResult = firestoreRepository.addMessage(
                userId = currentUserId,
                role = "user",
                text = prompt
            )
            if (saveUserResult.isFailure) {
                val err = saveUserResult.exceptionOrNull()?.localizedMessage
                    ?: "Mesaj buluta kaydedilemedi."
                _turnState.update { it.copy(isProcessing = false, statusLabel = null, errorMessage = err) }
                _snackbarEvents.tryEmit(err)
                return@launch
            }

            try {
                val outcome = runtime.processCommand(
                    rawInput = prompt,
                    historyMessages = existingHistory,
                    conciseOverlayMode = false,
                    onStatusUpdate = { st ->
                        _turnState.update { it.copy(statusLabel = st) }
                    },
                    onStreamChunk = { accumulated ->
                        _turnState.update { st ->
                            st.copy(statusLabel = null, streamingText = accumulated)
                        }
                    }
                )

                when (outcome) {
                    is HybridExecutionOutcome.Completed -> {
                        firestoreRepository.addMessage(
                            userId = currentUserId,
                            role = "assistant",
                            text = outcome.spokenReply,
                            actionSummary = outcome.actionSummary
                        )
                        _turnState.update {
                            it.copy(
                                isProcessing = false,
                                statusLabel = null,
                                streamingText = "",
                                errorMessage = null,
                                lastEngineBadge = outcome.engineLabel,
                                lastExecutionResults = outcome.executionResults
                            )
                        }
                        if (cfg.ttsEnabled) {
                            _ttsSpeakEvents.tryEmit(outcome.spokenReply)
                        }
                    }

                    is HybridExecutionOutcome.NeedsSecurityConfirmation -> {
                        firestoreRepository.addMessage(
                            userId = currentUserId,
                            role = "assistant",
                            text = outcome.confirmation.spokenPrompt,
                            actionSummary = "🔒 Güvenlik Onayı Bekleniyor"
                        )
                        _turnState.update {
                            it.copy(
                                isProcessing = false,
                                statusLabel = null,
                                streamingText = "",
                                lastEngineBadge = "Güvenlik Koruması",
                                pendingSecurity = outcome.confirmation
                            )
                        }
                        if (cfg.ttsEnabled) {
                            _ttsSpeakEvents.tryEmit(outcome.confirmation.spokenPrompt)
                        }
                    }

                    is HybridExecutionOutcome.BlockedOnLockScreen -> {
                        firestoreRepository.addMessage(
                            userId = currentUserId,
                            role = "assistant",
                            text = outcome.spokenReply,
                            actionSummary = "🔒 Kilit Ekranı Engeli"
                        )
                        _turnState.update {
                            it.copy(
                                isProcessing = false,
                                statusLabel = null,
                                streamingText = "",
                                lastEngineBadge = "Kilit Ekranı Engeli"
                            )
                        }
                        if (cfg.ttsEnabled) {
                            _ttsSpeakEvents.tryEmit(outcome.spokenReply)
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(VM_TAG, "Gemini request timed out", e)
                _turnState.update {
                    it.copy(
                        isProcessing = false,
                        statusLabel = null,
                        streamingText = "",
                        errorMessage = "Yanıt zaman aşımına uğradı. Lütfen tekrar deneyin."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(VM_TAG, "Assistant turn failed", e)
                _turnState.update {
                    it.copy(
                        isProcessing = false,
                        statusLabel = null,
                        streamingText = "",
                        errorMessage = e.localizedMessage ?: "Asistan yanıtı oluşturulamadı."
                    )
                }
            }
        }
    }

    fun dismissTurnError() {
        _turnState.update { it.copy(errorMessage = null) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            val res = firestoreRepository.clearMessages(currentUserId)
            if (res.isSuccess) {
                _turnState.update {
                    it.copy(
                        lastPlannedPreview = emptyList(),
                        lastExecutionResults = emptyList(),
                        pendingSecurity = null
                    )
                }
                _snackbarEvents.tryEmit("Sohbet geçmişi temizlendi.")
            } else {
                _snackbarEvents.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Geçmiş temizlenemedi.")
            }
        }
    }

    fun saveRoutine(
        existingId: String?,
        title: String,
        prompt: String,
        category: String,
        iconKey: String
    ) {
        viewModelScope.launch {
            val result = if (existingId.isNullOrBlank()) {
                firestoreRepository.addRoutine(currentUserId, title, prompt, category, iconKey)
            } else {
                firestoreRepository.updateRoutine(currentUserId, existingId, title, prompt, category, iconKey)
            }
            if (result.isSuccess) {
                _snackbarEvents.tryEmit("Rutin kaydedildi ve tüm cihazlarınıza senkronize edildi.")
            } else {
                _snackbarEvents.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Rutin kaydedilemedi.")
            }
        }
    }

    fun deleteRoutine(routineId: String) {
        viewModelScope.launch {
            val result = firestoreRepository.deleteRoutine(currentUserId, routineId)
            if (result.isSuccess) {
                _snackbarEvents.tryEmit("Rutin silindi.")
            } else {
                _snackbarEvents.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Rutin silinemedi.")
            }
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { runtime.settingsStore.setTtsEnabled(enabled) }
    }

    fun setTtsSpeechRate(rate: Float) {
        viewModelScope.launch { runtime.settingsStore.setTtsSpeechRate(rate) }
    }

    fun setFollowUpSeconds(seconds: Int) {
        viewModelScope.launch { runtime.settingsStore.setFollowUpSeconds(seconds) }
    }

    fun setAssistantPersona(persona: String) {
        viewModelScope.launch {
            runtime.settingsStore.setAssistantPersona(persona)
            _snackbarEvents.tryEmit("Asistan üslubu güncellendi: $persona")
        }
    }

    fun setWakeWordEnabled(enabled: Boolean) {
        viewModelScope.launch {
            runtime.settingsStore.setWakeWordEnabled(enabled)
            if (enabled) {
                _snackbarEvents.tryEmit("'Yaman' sessiz uyanma aktif — uygulama kapalı ve ekran kilitliyken bile dinler.")
            } else {
                _snackbarEvents.tryEmit("'Yaman' sesli uyanma durduruldu.")
            }
        }
    }

    fun setSelectedModelId(modelId: String) {
        viewModelScope.launch {
            runtime.settingsStore.setSelectedModelId(modelId)
            val chosen = com.example.data.YamanAiModel.fromId(modelId)
            _snackbarEvents.tryEmit("Asistan modeli değiştirildi: ${chosen.displayName}")
        }
    }

    fun setOrbColorTheme(themeKey: String) {
        viewModelScope.launch {
            runtime.settingsStore.setOrbColorTheme(themeKey)
        }
    }
}
