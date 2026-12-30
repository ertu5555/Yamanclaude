package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val WS_TAG = "HaWebSocketManager"
private const val LOCAL_CONNECT_TIMEOUT_MS = 2_000L
private const val REMOTE_CONNECT_TIMEOUT_MS = 6_000L
private const val WS_COMMAND_TIMEOUT_MS = 5_000L

/**
 * Persistent OkHttp WebSocket manager for Home Assistant with automatic Wi-Fi Local -> Remote HTTPS
 * failover (< 2s local probe), live state_changed cache, and sub-50ms call_service execution.
 */
class HomeAssistantWebSocketManager(
    private val context: Context,
    private val restClient: HomeAssistantClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val localWsClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(LOCAL_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val remoteWsClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(REMOTE_CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()

    private val msgIdCounter = AtomicInteger(1)
    private val pendingCalls = ConcurrentHashMap<Int, CompletableDeferred<JSONObject>>()

    private var activeWebSocket: WebSocket? = null
    private var activeConfig: HaConnectionConfig? = null
    private var activeHttpBaseUrl: String? = null
    private var activeRoute: HaActiveRoute = HaActiveRoute.NONE
    private var connectJob: Job? = null
    private var reconnectJob: Job? = null

    private val _connectionStatus = MutableStateFlow<HaConnectionStatus>(HaConnectionStatus.Disconnected)
    val connectionStatus: StateFlow<HaConnectionStatus> = _connectionStatus.asStateFlow()

    private val _entitiesMap = MutableStateFlow<Map<String, HaEntity>>(emptyMap())
    val entitiesMap: StateFlow<Map<String, HaEntity>> = _entitiesMap.asStateFlow()

    private val _entitiesList = MutableStateFlow<List<HaEntity>>(emptyList())
    val entitiesList: StateFlow<List<HaEntity>> = _entitiesList.asStateFlow()

    fun isConnected(): Boolean = _connectionStatus.value is HaConnectionStatus.Connected

    fun connect(config: HaConnectionConfig, forceReconnect: Boolean = false) {
        if (!config.hasCredentials) {
            disconnect()
            return
        }
        val prev = activeConfig
        if (!forceReconnect &&
            prev?.localUrl == config.localUrl &&
            prev?.remoteUrl == config.remoteUrl &&
            prev?.accessToken == config.accessToken &&
            activeWebSocket != null &&
            isConnected()
        ) {
            return
        }

        activeConfig = config
        reconnectJob?.cancel()
        connectJob?.cancel()
        connectJob = scope.launch {
            performSmartConnect(config)
        }
    }

    fun disconnect() {
        reconnectJob?.cancel()
        connectJob?.cancel()
        activeConfig = null
        activeHttpBaseUrl = null
        activeRoute = HaActiveRoute.NONE
        closeCurrentSocket()
        _entitiesMap.value = emptyMap()
        _entitiesList.value = emptyList()
        _connectionStatus.value = HaConnectionStatus.Disconnected
    }

    suspend fun refreshStates(): Result<List<HaEntity>> {
        val cfg = activeConfig ?: return Result.failure(IllegalStateException("Home Assistant yapılandırılmadı."))
        if (activeWebSocket != null && isConnected()) {
            val res = sendWsCommand("get_states")
            if (res.isSuccess) {
                val arr = res.getOrNull()?.optJSONArray("result")
                if (arr != null) {
                    applyStatesJsonArray(arr)
                    return Result.success(_entitiesList.value)
                }
            }
        }
        // Fallback to REST states refresh
        val targetUrl = activeHttpBaseUrl ?: cfg.localUrl.ifBlank { cfg.remoteUrl }
        val restRes = restClient.fetchStates(targetUrl, cfg.accessToken)
        restRes.getOrNull()?.let { list ->
            updateEntitiesFromList(list)
        }
        return restRes
    }

    suspend fun callService(
        domain: String,
        service: String,
        serviceData: JSONObject
    ): Result<Long> {
        val cfg = activeConfig ?: return Result.failure(IllegalStateException("Home Assistant bağlı değil."))
        val startMs = SystemClock.elapsedRealtime()

        // Fast Path: persistent open WebSocket (< 50ms on LAN)
        if (activeWebSocket != null && isConnected()) {
            val extra = JSONObject().apply {
                put("domain", domain.trim().lowercase())
                put("service", service.trim().lowercase())
                put("service_data", serviceData)
            }
            val wsResult = sendWsCommand("call_service", extra)
            if (wsResult.isSuccess) {
                val elapsed = SystemClock.elapsedRealtime() - startMs
                return Result.success(elapsed)
            }
        }

        // Fallback Path: direct REST API call to active route (or remote fallback)
        val candidateUrls = buildRouteCandidates(cfg).map { it.first }
        var lastError: Throwable? = null
        for (url in candidateUrls) {
            val restResult = restClient.callService(
                baseUrl = url,
                accessToken = cfg.accessToken,
                domain = domain,
                service = service,
                payload = serviceData
            )
            if (restResult.isSuccess) {
                activeHttpBaseUrl = url
                val elapsed = SystemClock.elapsedRealtime() - startMs
                return Result.success(elapsed)
            }
            lastError = restResult.exceptionOrNull()
        }
        return Result.failure(lastError ?: IOException("Home Assistant servis çağrısı başarısız oldu."))
    }

    suspend fun executePlannedAction(action: HaPlannedAction): HaExecutionResult {
        val payload = JSONObject().apply {
            if (action.entityId.isNotBlank()) {
                put("entity_id", action.entityId)
            }
            if (action.domain == "light" && action.service == "turn_on") {
                action.brightnessPct?.let { put("brightness_pct", it.coerceIn(1, 100)) }
                action.colorTempKelvin?.let { put("color_temp_kelvin", it.coerceIn(2000, 6500)) }
            }
            if (action.domain == "climate" && action.service == "set_temperature" && action.temperature != null) {
                put("temperature", action.temperature.coerceIn(10.0, 35.0))
                if (!action.hvacMode.isNullOrBlank()) {
                    put("hvac_mode", action.hvacMode)
                }
            }
            if (action.domain == "climate" && action.service == "set_hvac_mode" && !action.hvacMode.isNullOrBlank()) {
                put("hvac_mode", action.hvacMode)
            }
        }

        val res = callService(action.domain, action.service, payload)
        return if (res.isSuccess) {
            HaExecutionResult(
                action = action,
                succeeded = true,
                detail = "${action.toHumanDescription()} (${res.getOrDefault(0L)} ms)"
            )
        } else {
            HaExecutionResult(
                action = action,
                succeeded = false,
                detail = "${action.friendlyName.ifBlank { action.entityId }}: ${res.exceptionOrNull()?.message ?: "Hata"}"
            )
        }
    }

    private suspend fun performSmartConnect(config: HaConnectionConfig) {
        _connectionStatus.value = HaConnectionStatus.Connecting
        closeCurrentSocket()

        val candidates = buildRouteCandidates(config)
        if (candidates.isEmpty()) {
            _connectionStatus.value = HaConnectionStatus.Error("Yerel veya uzak Home Assistant adresi girin.")
            return
        }

        var lastErrorMsg = "Home Assistant sunucusuna bağlanılamadı."
        for ((httpUrl, route) in candidates) {
            val validation = restClient.validateBaseUrl(httpUrl)
            if (validation.isFailure) {
                lastErrorMsg = validation.exceptionOrNull()?.message ?: lastErrorMsg
                continue
            }
            val normalizedHttp = validation.getOrThrow()
            val timeoutMs = if (route == HaActiveRoute.LOCAL_WIFI) {
                LOCAL_CONNECT_TIMEOUT_MS
            } else {
                REMOTE_CONNECT_TIMEOUT_MS
            }

            val startMs = SystemClock.elapsedRealtime()
            val attempt = tryOpenAuthenticatedWebSocket(
                httpBaseUrl = normalizedHttp,
                token = config.accessToken,
                route = route,
                timeoutMs = timeoutMs
            )

            if (attempt.isSuccess) {
                val latency = SystemClock.elapsedRealtime() - startMs
                activeHttpBaseUrl = normalizedHttp
                activeRoute = route
                // Immediately hydrate all states & subscribe to state_changed
                val statesRes = sendWsCommand("get_states")
                statesRes.getOrNull()?.optJSONArray("result")?.let { applyStatesJsonArray(it) }
                sendWsCommand(
                    type = "subscribe_events",
                    extra = JSONObject().put("event_type", "state_changed")
                )
                _connectionStatus.value = HaConnectionStatus.Connected(
                    apiMessage = "WebSocket Aktif",
                    entityCount = _entitiesList.value.size,
                    route = route,
                    latencyMs = latency
                )
                return
            } else {
                lastErrorMsg = attempt.exceptionOrNull()?.message ?: lastErrorMsg
                Log.w(WS_TAG, "Route $route failed: $lastErrorMsg")
            }
        }

        _connectionStatus.value = HaConnectionStatus.Error(lastErrorMsg)
        scheduleReconnect()
    }

    private fun buildRouteCandidates(config: HaConnectionConfig): List<Pair<String, HaActiveRoute>> {
        val onWifi = isOnWifiNetwork()
        val local = config.localUrl.trim().trimEnd('/')
        val remote = config.remoteUrl.trim().trimEnd('/')
        val list = mutableListOf<Pair<String, HaActiveRoute>>()
        if (onWifi) {
            if (local.isNotEmpty()) list.add(local to HaActiveRoute.LOCAL_WIFI)
            if (remote.isNotEmpty()) list.add(remote to HaActiveRoute.REMOTE_HTTPS)
        } else {
            // Cellular / non-Wi-Fi: prefer Remote HTTPS directly, fallback to local if remote empty
            if (remote.isNotEmpty()) list.add(remote to HaActiveRoute.REMOTE_HTTPS)
            if (local.isNotEmpty()) list.add(local to HaActiveRoute.LOCAL_WIFI)
        }
        return list
    }

    private fun isOnWifiNetwork(): Boolean {
        return try {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
            val activeNet = cm.activeNetwork ?: return true
            val caps = cm.getNetworkCapabilities(activeNet) ?: return true
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } catch (_: Exception) {
            true
        }
    }

    private suspend fun tryOpenAuthenticatedWebSocket(
        httpBaseUrl: String,
        token: String,
        route: HaActiveRoute,
        timeoutMs: Long
    ): Result<Unit> {
        val wsUrl = toWebSocketUrl(httpBaseUrl)
        val authResult = CompletableDeferred<Result<Unit>>()
        val clientToUse = if (route == HaActiveRoute.LOCAL_WIFI) localWsClient else remoteWsClient

        val request = Request.Builder()
            .url(wsUrl)
            .build()

        var socketRef: WebSocket? = null
        val listener = object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    when (json.optString("type")) {
                        "auth_required" -> {
                            val authMsg = JSONObject()
                                .put("type", "auth")
                                .put("access_token", token.trim())
                            webSocket.send(authMsg.toString())
                        }
                        "auth_ok" -> {
                            activeWebSocket = webSocket
                            if (!authResult.isCompleted) {
                                authResult.complete(Result.success(Unit))
                            }
                        }
                        "auth_invalid" -> {
                            val err = json.optString("message", "Home Assistant token geçersiz.")
                            if (!authResult.isCompleted) {
                                authResult.complete(Result.failure(IOException("Kimlik doğrulama hatası: $err")))
                            }
                            webSocket.close(1000, "auth_invalid")
                        }
                        "result" -> {
                            val id = json.optInt("id", -1)
                            pendingCalls.remove(id)?.complete(json)
                        }
                        "event" -> {
                            handleStateChangedEvent(json)
                        }
                    }
                } catch (e: Exception) {
                    Log.w(WS_TAG, "WS message parse issue: ${e.javaClass.simpleName}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val msg = t.localizedMessage ?: "WebSocket bağlantısı koptu."
                if (!authResult.isCompleted) {
                    authResult.complete(Result.failure(IOException(msg)))
                }
                if (activeWebSocket === webSocket) {
                    activeWebSocket = null
                    failAllPending(IOException("Bağlantı kesildi."))
                    if (activeConfig?.hasCredentials == true) {
                        _connectionStatus.value = HaConnectionStatus.Error("Bağlantı koptu, yeniden bağlanılıyor...")
                        scheduleReconnect()
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (activeWebSocket === webSocket) {
                    activeWebSocket = null
                    failAllPending(IOException("WebSocket kapandı."))
                    if (activeConfig?.hasCredentials == true && code != 1000) {
                        scheduleReconnect()
                    }
                }
            }
        }

        socketRef = clientToUse.newWebSocket(request, listener)

        return try {
            withTimeout(timeoutMs) {
                authResult.await()
            }
        } catch (e: CancellationException) {
            socketRef.cancel()
            throw e
        } catch (e: Exception) {
            socketRef.cancel()
            Result.failure(IOException("Zaman aşımı (${timeoutMs} ms): $httpBaseUrl"))
        }
    }

    private suspend fun sendWsCommand(
        type: String,
        extra: JSONObject? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val ws = activeWebSocket ?: return@withContext Result.failure(IOException("WebSocket bağlı değil."))
        val id = msgIdCounter.getAndIncrement()
        val deferred = CompletableDeferred<JSONObject>()
        pendingCalls[id] = deferred

        val payload = JSONObject().apply {
            put("id", id)
            put("type", type)
            if (extra != null) {
                val keys = extra.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    put(k, extra.get(k))
                }
            }
        }

        if (!ws.send(payload.toString())) {
            pendingCalls.remove(id)
            return@withContext Result.failure(IOException("WebSocket mesajı gönderilemedi."))
        }

        try {
            val response = withTimeout(WS_COMMAND_TIMEOUT_MS) { deferred.await() }
            if (response.optBoolean("success", false)) {
                Result.success(response)
            } else {
                val errMsg = response.optJSONObject("error")?.optString("message")
                    ?: "Home Assistant komutu reddedildi."
                Result.failure(IOException(errMsg))
            }
        } catch (e: CancellationException) {
            pendingCalls.remove(id)
            throw e
        } catch (e: Exception) {
            pendingCalls.remove(id)
            Result.failure(IOException(e.localizedMessage ?: "Komut zaman aşımına uğradı."))
        }
    }

    private fun handleStateChangedEvent(eventEnvelope: JSONObject) {
        val data = eventEnvelope.optJSONObject("event")?.optJSONObject("data") ?: return
        val newStateObj = data.optJSONObject("new_state") ?: return
        val parsed = restClient.parseEntityObject(newStateObj) ?: return
        val mutable = _entitiesMap.value.toMutableMap()
        mutable[parsed.entityId] = parsed
        _entitiesMap.value = mutable
        _entitiesList.value = restClient.sortEntities(mutable.values.toList())
    }

    private fun applyStatesJsonArray(array: JSONArray) {
        val list = restClient.parseStatesArray(array)
        updateEntitiesFromList(list)
    }

    private fun updateEntitiesFromList(list: List<HaEntity>) {
        val map = LinkedHashMap<String, HaEntity>(list.size)
        list.forEach { map[it.entityId] = it }
        _entitiesMap.value = map
        _entitiesList.value = list
    }

    private fun scheduleReconnect() {
        val cfg = activeConfig ?: return
        if (!cfg.hasCredentials) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(4_500L)
            if (activeConfig != null && !isConnected()) {
                performSmartConnect(cfg)
            }
        }
    }

    private fun closeCurrentSocket() {
        val ws = activeWebSocket
        activeWebSocket = null
        runCatching { ws?.close(1000, "reconnect") }
        failAllPending(IOException("Bağlantı yenilendi."))
    }

    private fun failAllPending(error: Throwable) {
        val keys = pendingCalls.keys.toList()
        for (k in keys) {
            pendingCalls.remove(k)?.completeExceptionally(error)
        }
    }

    private fun toWebSocketUrl(httpBaseUrl: String): String {
        val clean = httpBaseUrl.trim().trimEnd('/')
        val wsBase = when {
            clean.startsWith("https://", ignoreCase = true) -> "wss://" + clean.removePrefix("https://")
            clean.startsWith("http://", ignoreCase = true) -> "ws://" + clean.removePrefix("http://")
            else -> "ws://$clean"
        }
        return "$wsBase/api/websocket"
    }
}
