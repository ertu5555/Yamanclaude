package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val actionSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isFromUser(): Boolean = role == "user"
}

@Keep
@IgnoreExtraProperties
data class SmartRoutine(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val prompt: String = "",
    val category: String = "assistant",
    val iconKey: String = "spark",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class YamanAiModel(
    val modelId: String,
    val displayName: String,
    val subtitle: String
) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        displayName = "Gemini 4 Hydrogen",
        subtitle = "Önerilen • En zeki ve dengeli"
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        displayName = "Gemini 3.5 Flash-Lite",
        subtitle = "Ultra hızlı • Anlık sesli yanıt"
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        displayName = "Gemini 3.8 Flash",
        subtitle = "Güçlü alternatif • Detaylı analiz"
    );

    companion object {
        fun fromId(id: String?): YamanAiModel =
            entries.firstOrNull { it.modelId == id } ?: GEMINI_4_HYDROGEN
    }
}

data class HaConnectionConfig(
    val localUrl: String = "",
    val remoteUrl: String = "",
    val accessToken: String = "",
    val ttsEnabled: Boolean = true,
    val ttsSpeechRate: Float = 1.10f,
    val followUpSeconds: Int = 4,
    val wakeWordEnabled: Boolean = false,
    val assistantPersona: String = "Tony Stark JARVIS (Efendim)",
    val selectedModelId: String = YamanAiModel.GEMINI_4_HYDROGEN.modelId,
    val orbColorTheme: String = "jarvis_classic"
) {
    val baseUrl: String
        get() = localUrl.ifBlank { remoteUrl }

    val hasCredentials: Boolean
        get() = (localUrl.isNotBlank() || remoteUrl.isNotBlank()) && accessToken.isNotBlank()
}

data class WebSource(
    val title: String,
    val url: String
)

enum class HaActiveRoute(val label: String) {
    NONE("Bağlı Değil"),
    LOCAL_WIFI("Yerel Wi-Fi (WS)"),
    REMOTE_HTTPS("Uzak HTTPS (WS)"),
    REST_FALLBACK("REST API")
}

data class HaEntity(
    val entityId: String,
    val domain: String,
    val friendlyName: String,
    val state: String,
    val brightnessPct: Int? = null,
    val currentTemperature: Double? = null,
    val targetTemperature: Double? = null,
    val minTemp: Double = 16.0,
    val maxTemp: Double = 30.0,
    val hvacMode: String? = null,
    val hvacModes: List<String> = emptyList(),
    val unitOfMeasurement: String? = null,
    val deviceClass: String? = null,
    val lastUpdated: String = ""
) {
    val isActive: Boolean
        get() = when (domain) {
            "light", "switch", "fan", "binary_sensor" -> state.equals("on", ignoreCase = true)
            "cover" -> state.equals("open", ignoreCase = true)
            "lock" -> state.equals("locked", ignoreCase = true)
            "person" -> state.equals("home", ignoreCase = true)
            "climate" -> !state.equals("off", ignoreCase = true) && !state.equals("unavailable", ignoreCase = true)
            else -> false
        }

    val isAvailable: Boolean
        get() = !state.equals("unavailable", ignoreCase = true) && !state.equals("unknown", ignoreCase = true)
}

data class HaPlannedAction(
    val domain: String,
    val service: String,
    val entityId: String,
    val friendlyName: String,
    val temperature: Double? = null,
    val brightnessPct: Int? = null,
    val colorTempKelvin: Int? = null,
    val hvacMode: String? = null
) {
    fun toEndpointLabel(): String = "WS/POST $domain.$service"

    fun toHumanDescription(): String {
        val target = friendlyName.ifBlank { entityId }
        return when {
            domain == "lock" && service == "lock" -> "$target → Kilitlendi"
            domain == "lock" && service == "unlock" -> "$target → Kilit Açıldı"
            domain == "light" && service == "turn_on" && brightnessPct != null ->
                "$target → Aç (%$brightnessPct)"
            domain == "light" && service == "turn_on" -> "$target → Açıldı"
            domain == "light" && service == "turn_off" -> "$target → Kapatıldı"
            domain == "climate" && service == "set_temperature" && temperature != null ->
                "$target → ${"%.1f".format(temperature).removeSuffix(".0")}°C"
            domain == "climate" && service == "set_hvac_mode" && !hvacMode.isNullOrBlank() ->
                "$target → Mod: $hvacMode"
            service == "turn_on" -> "$target → Açıldı"
            service == "turn_off" -> "$target → Kapatıldı"
            service == "open_cover" -> "$target → Açıldı"
            service == "close_cover" -> "$target → Kapatıldı"
            else -> "$target → $domain.$service"
        }
    }
}

data class HaExecutionResult(
    val action: HaPlannedAction,
    val succeeded: Boolean,
    val detail: String
)

data class PendingSecurityConfirmation(
    val entityId: String,
    val title: String,
    val spokenPrompt: String,
    val createdAtMs: Long = System.currentTimeMillis()
)

sealed interface HaConnectionStatus {
    data object Disconnected : HaConnectionStatus
    data object Connecting : HaConnectionStatus
    data class Connected(
        val apiMessage: String,
        val entityCount: Int,
        val route: HaActiveRoute = HaActiveRoute.LOCAL_WIFI,
        val latencyMs: Long = 0L
    ) : HaConnectionStatus
    data class Error(val message: String) : HaConnectionStatus
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
