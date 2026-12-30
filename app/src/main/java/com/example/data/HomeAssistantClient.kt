package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val HA_TAG = "HomeAssistantClient"

class HomeAssistantClient {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .followRedirects(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val supportedDomains = setOf(
        "light", "climate", "switch", "fan", "cover", "scene", "script",
        "media_player", "lock", "binary_sensor", "person", "sensor"
    )

    private val allowedServiceDomains = setOf(
        "light", "climate", "switch", "fan", "cover", "scene", "script",
        "media_player", "lock", "homeassistant"
    )

    private val importantExactEntities = setOf(
        YamanHomeRegistry.LOCK_CELIK_KAPI,
        YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN,
        YamanHomeRegistry.SENSOR_KEYPAD_BATTERY,
        YamanHomeRegistry.BINARY_WASHER_STATUS,
        YamanHomeRegistry.SENSOR_WASHER_REMAINING,
        YamanHomeRegistry.SENSOR_WASHER_PROGRAM,
        YamanHomeRegistry.BINARY_DRYER_STATUS,
        YamanHomeRegistry.SENSOR_DRYER_REMAINING,
        YamanHomeRegistry.SENSOR_CPU_USAGE,
        YamanHomeRegistry.SENSOR_CPU_TEMP
    )

    private val safeSlugRegex = Regex("^[a-z0-9_]+$")

    fun validateBaseUrl(rawUrl: String): Result<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Sunucu adresi boş olamaz."))
        }
        val parsed = trimmed.toHttpUrlOrNull()
            ?: return Result.failure(
                IllegalArgumentException("Geçerli bir HTTP veya HTTPS adresi girin (ör. http://192.168.1.50:8123).")
            )
        if (parsed.scheme != "http" && parsed.scheme != "https") {
            return Result.failure(
                IllegalArgumentException("Yalnızca http:// veya https:// protokolü desteklenir.")
            )
        }
        if (parsed.host.isBlank()) {
            return Result.failure(IllegalArgumentException("Sunucu alan adı veya IP adresi geçersiz."))
        }
        return Result.success(trimmed)
    }

    suspend fun testConnection(baseUrl: String, accessToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = validateBaseUrl(baseUrl).getOrElse { return@withContext Result.failure(it) }
                val token = accessToken.trim()
                if (token.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Uzun Ömürlü Erişim Belirteci (Token) gerekli.")
                    )
                }

                val request = Request.Builder()
                    .url("$normalized/api/")
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException(mapHttpError(response.code)))
                    }
                    val message = runCatching {
                        JSONObject(bodyStr).optString("message", "API running.")
                    }.getOrDefault("API running.")
                    Result.success(message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HA_TAG, "Connection test failed: ${e.javaClass.simpleName}")
                Result.failure(IOException(mapNetworkError(e)))
            }
        }

    suspend fun fetchStates(baseUrl: String, accessToken: String): Result<List<HaEntity>> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = validateBaseUrl(baseUrl).getOrElse { return@withContext Result.failure(it) }
                val token = accessToken.trim()
                if (token.isEmpty()) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Home Assistant erişim belirteci eksik.")
                    )
                }

                val request = Request.Builder()
                    .url("$normalized/api/states")
                    .header("Authorization", "Bearer $token")
                    .header("Accept", "application/json")
                    .get()
                    .build()

                client.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(IOException(mapHttpError(response.code)))
                    }
                    val array = JSONArray(bodyStr)
                    Result.success(parseStatesArray(array))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(HA_TAG, "fetchStates failed: ${e.javaClass.simpleName}")
                Result.failure(IOException(mapNetworkError(e)))
            }
        }

    fun parseStatesArray(array: JSONArray): List<HaEntity> {
        val parsed = mutableListOf<HaEntity>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseEntityObject(obj)?.let { parsed.add(it) }
        }
        return sortEntities(parsed)
    }

    fun parseEntityObject(obj: JSONObject): HaEntity? {
        val entityId = obj.optString("entity_id", "")
        if (entityId.isBlank()) return null
        val domain = entityId.substringBefore('.', "")
        if (domain !in supportedDomains) return null

        val attributes = obj.optJSONObject("attributes") ?: JSONObject()
        val deviceClass = attributes.optString("device_class", "").takeIf { it.isNotBlank() }
        val unit = attributes.optString("unit_of_measurement", "").takeIf { it.isNotBlank() }

        // Keep relevant sensors & binary_sensors (plus all exact user registry entities)
        val isExactTracked = entityId in importantExactEntities
        if (domain == "sensor" && !isExactTracked) {
            val keepClass = deviceClass in setOf("temperature", "humidity", "power", "energy", "battery")
            val keepKeyword = entityId.contains("watt", true) ||
                entityId.contains("power", true) ||
                entityId.contains("washing", true) ||
                entityId.contains("dryer", true) ||
                entityId.contains("islemci", true) ||
                entityId.contains("keypad", true) ||
                unit.equals("W", ignoreCase = true) ||
                unit == "°C"
            if (!keepClass && !keepKeyword) return null
        }

        if (domain == "binary_sensor" && !isExactTracked) {
            val keepBinary = deviceClass in setOf("door", "window", "lock", "running", "motion", "occupancy") ||
                entityId.contains("kapi", true) ||
                entityId.contains("washing", true) ||
                entityId.contains("dryer", true)
            if (!keepBinary) return null
        }

        val friendlyName = attributes.optString("friendly_name", entityId)
        val state = obj.optString("state", "unknown")

        val rawBrightness = if (attributes.has("brightness") && !attributes.isNull("brightness")) {
            attributes.optInt("brightness", -1)
        } else -1
        val brightnessPct = if (rawBrightness in 0..255) {
            ((rawBrightness / 255.0) * 100.0).toInt().coerceIn(0, 100)
        } else null

        val currentTemp = attributes.optDoubleOrNull("current_temperature")
        val targetTemp = attributes.optDoubleOrNull("temperature")
        val minTemp = attributes.optDoubleOrNull("min_temp") ?: 16.0
        val maxTemp = attributes.optDoubleOrNull("max_temp") ?: 30.0
        val hvacMode = if (domain == "climate") state else null
        val hvacModes = mutableListOf<String>()
        val modesArray = attributes.optJSONArray("hvac_modes")
        if (modesArray != null) {
            for (m in 0 until modesArray.length()) {
                modesArray.optString(m).takeIf { it.isNotBlank() }?.let { hvacModes.add(it) }
            }
        }
        val lastUpdated = obj.optString("last_updated", "")

        return HaEntity(
            entityId = entityId,
            domain = domain,
            friendlyName = friendlyName,
            state = state,
            brightnessPct = brightnessPct,
            currentTemperature = currentTemp,
            targetTemperature = targetTemp,
            minTemp = minTemp,
            maxTemp = maxTemp,
            hvacMode = hvacMode,
            hvacModes = hvacModes,
            unitOfMeasurement = unit,
            deviceClass = deviceClass,
            lastUpdated = lastUpdated
        )
    }

    fun sortEntities(entities: List<HaEntity>): List<HaEntity> =
        entities.sortedWith(
            compareBy<HaEntity>(
                { domainSortOrder(it.domain) },
                { it.friendlyName.lowercase() }
            )
        )

    suspend fun callService(
        baseUrl: String,
        accessToken: String,
        domain: String,
        service: String,
        payload: JSONObject
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val normalized = validateBaseUrl(baseUrl).getOrElse { return@withContext Result.failure(it) }
            val token = accessToken.trim()
            if (token.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Erişim belirteci eksik."))
            }
            val cleanDomain = domain.trim().lowercase()
            val cleanService = service.trim().lowercase()
            if (cleanDomain !in allowedServiceDomains || !safeSlugRegex.matches(cleanService)) {
                return@withContext Result.failure(
                    IllegalArgumentException("Desteklenmeyen servis çağrısı: $cleanDomain/$cleanService")
                )
            }

            val request = Request.Builder()
                .url("$normalized/api/services/$cleanDomain/$cleanService")
                .header("Authorization", "Bearer $token")
                .header("Accept", "application/json")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(mapHttpError(response.code)))
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(HA_TAG, "callService failed for $domain/$service: ${e.javaClass.simpleName}")
            Result.failure(IOException(mapNetworkError(e)))
        }
    }

    suspend fun executePlannedAction(
        baseUrl: String,
        accessToken: String,
        action: HaPlannedAction
    ): HaExecutionResult {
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

        val result = callService(
            baseUrl = baseUrl,
            accessToken = accessToken,
            domain = action.domain,
            service = action.service,
            payload = payload
        )

        return if (result.isSuccess) {
            HaExecutionResult(
                action = action,
                succeeded = true,
                detail = action.toHumanDescription()
            )
        } else {
            HaExecutionResult(
                action = action,
                succeeded = false,
                detail = "${action.friendlyName.ifBlank { action.entityId }}: ${result.exceptionOrNull()?.message ?: "Hata"}"
            )
        }
    }

    private fun JSONObject.optDoubleOrNull(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        return if (v.isNaN()) null else v
    }

    private fun domainSortOrder(domain: String): Int = when (domain) {
        "lock" -> 0
        "light" -> 1
        "switch" -> 2
        "climate" -> 3
        "fan" -> 4
        "cover" -> 5
        "scene" -> 6
        "script" -> 7
        "media_player" -> 8
        "person" -> 9
        "binary_sensor" -> 10
        "sensor" -> 11
        else -> 12
    }

    private fun mapHttpError(code: Int): String = when (code) {
        401 -> "Kimlik doğrulama başarısız (401). Uzun Ömürlü Erişim Belirtecinizi kontrol edin."
        403 -> "Erişim reddedildi (403)."
        404 -> "Home Assistant API uç noktası bulunamadı (404). Sunucu adresini kontrol edin."
        in 500..599 -> "Home Assistant sunucu hatası ($code)."
        else -> "Home Assistant isteği başarısız oldu (HTTP $code)."
    }

    private fun mapNetworkError(e: Exception): String {
        val msg = e.message.orEmpty().lowercase()
        return when {
            "failed to connect" in msg || "econnrefused" in msg ->
                "Home Assistant sunucusuna ulaşılamadı. Yerel IP veya uzak adresi kontrol edin."
            "timeout" in msg || "timed out" in msg ->
                "Home Assistant bağlantısı zaman aşımına uğradı."
            "unable to resolve host" in msg ->
                "Sunucu adresi çözümlenemedi. IP veya Nabu Casa adresini doğrulayın."
            else -> e.localizedMessage ?: "Ağ bağlantısı hatası oluştu."
        }
    }
}
