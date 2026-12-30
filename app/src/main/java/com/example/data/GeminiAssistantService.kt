package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "GeminiAssistantService"
private const val PRIMARY_TIMEOUT_MS = 22_000L
private const val FALLBACK_TIMEOUT_MS = 32_000L
private const val PLANNER_TIMEOUT_MS = 14_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class SmartHomePlanResult(
    val hasActions: Boolean,
    val actions: List<HaPlannedAction>
)

data class AssistantReplyResult(
    val text: String,
    val searchQueries: List<String> = emptyList(),
    val sources: List<WebSource> = emptyList()
) {
    val usedGoogleSearch: Boolean
        get() = searchQueries.isNotEmpty() || sources.isNotEmpty()
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

class GeminiAssistantService {

    private val plannerSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "hasSmartHomeActions" to Schema.boolean(
                    description = "True if the user asks to control, turn on/off, dim, lock, adjust temperature, or activate Home Assistant devices or scenes."
                ),
                "actions" to Schema.array(
                    description = "Ordered list of Home Assistant service calls to perform. NEVER include switch.tablet_sarji in turn_off actions.",
                    items = Schema.obj(
                        properties = mapOf(
                            "domain" to Schema.enumeration(
                                values = listOf("light", "climate", "switch", "fan", "cover", "scene", "script", "media_player", "lock"),
                                description = "Home Assistant domain."
                            ),
                            "service" to Schema.enumeration(
                                values = listOf(
                                    "turn_on",
                                    "turn_off",
                                    "set_temperature",
                                    "set_hvac_mode",
                                    "open_cover",
                                    "close_cover",
                                    "lock",
                                    "unlock"
                                ),
                                description = "Home Assistant service name."
                            ),
                            "entityId" to Schema.string(
                                description = "Exact entity_id from the provided Home Assistant entity list or default home registry."
                            ),
                            "friendlyName" to Schema.string(
                                description = "Human-readable Turkish device friendly name."
                            ),
                            "temperature" to Schema.double(
                                description = "Target temperature in Celsius for climate.set_temperature.",
                                nullable = true
                            ),
                            "brightnessPct" to Schema.integer(
                                description = "Brightness percentage 1-100 for light.turn_on.",
                                nullable = true
                            ),
                            "colorTempKelvin" to Schema.integer(
                                description = "Color temperature in Kelvin (2000-6500) for light.turn_on.",
                                nullable = true
                            ),
                            "hvacMode" to Schema.string(
                                description = "Optional HVAC mode such as heat, cool, auto, off.",
                                nullable = true
                            )
                        ),
                        optionalProperties = listOf("temperature", "brightnessPct", "colorTempKelvin", "hvacMode")
                    )
                )
            )
        )
    }

    private fun createPlannerModel(): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = plannerSchema
                maxOutputTokens = 4096
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            },
            systemInstruction = content {
                text(
                    """
                    Sen Yaman Assist için yüksek hızlı Home Assistant JSON komut çözümleyicisisin.
                    Kullanıcının doğal Türkçe cümlesindeki tüm akıllı ev komutlarını tek seferde çıkar (ör. "İçerisi karanlık oldu, salonu açıp mutfağı kapat").
                    Ev haritası varsayılanları:
                    - Salon: switch.salon (+ salon ışıkları)
                    - Ofis: switch.ofis
                    - Mutfak: switch.mutfak
                    - Koridor: switch.koridor
                    - Yatak Odası: switch.sonoff_10021c63d9_1, switch.sonoff_10021c63d9_2, light.sonoff_10021c63d9
                    - Genç Odası: switch.sonoff_zbminir2_2
                    - Banyo: switch.sonoff_zbminir2, light.banyo_depo
                    - Teras/Balkon: switch.balkon, switch.sonoff_100267f7ef_1, switch.sonoff_100267f7ef_2, switch.sonoff_100267f7ef_3
                    - Çelik Kapı: lock.lock_ultra_02
                    KRİTİK KURALLAR:
                    1. switch.tablet_sarji varlığını ASLA turn_off listesine ekleme!
                    2. Kullanıcı sadece sohbet ediyor, güncel bilgi/Google araması soruyor, hava durumu soruyor veya durum soruyorsa hasSmartHomeActions=false ve actions=[] döndür.
                    3. Canlı cihaz listesi varsa öncelikle listedeki gerçek entity_id değerlerini kullan.
                    """.trimIndent()
                )
            }
        )

    private val plannerModel by lazy { createPlannerModel() }

    private fun createChatModel(
        modelName: String,
        level: ThinkingLevel,
        persona: String,
        conciseOverlayMode: Boolean
    ): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            tools = listOf(Tool.googleSearch()),
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = content {
                val brevityRule = if (conciseOverlayMode) {
                    "Yanıtını sesli okuma (TTS) için net ve akıcı tut: akıllı ev onaylarında 3–6 kelime (örn. 'Salon açıldı efendim.'), güncel Google araması ve bilgi sorularında doğrudan cevabı veren 1–3 temiz cümle."
                } else {
                    "Akıllı ev komut sonuçlarını 3–6 kelimelik net TTS cümleleriyle bildir (örn. 'Salon açıldı efendim.'). Güncel bilgi, haber, spor, döviz, hava durumu veya sohbet sorularında doğal, akıcı ve doğrudan cevabı veren yardımcı yanıtlar yaz."
                }
                text(
                    """
                    Sen "Yaman" (Yaman Assist) adlı, Tony Stark'ın J.A.R.V.I.S. asistanı tarzında zeki, sakin, saygılı ve son derece hızlı kişisel yapay zeka sesli asistanısın.
                    İletişim tarzın: $persona. Kullanıcıya doğal bir şekilde "efendim" diye hitap et (abartmadan, akıcı ve karizmatik JARVIS tonunda).
                    Kurallar:
                    1. Her zaman doğal Türkçe yanıt ver. $brevityRule
                    2. GOOGLE ARAMA YETENEĞİ (ZORUNLU): Sana bağlı canlı Google Arama aracın (googleSearch) var! Kullanıcı güncel olaylar, haberler, maç skorları, döviz/altın kuru, tarih, kişi, teknoloji, tarif veya emin olmadığın herhangi bir bilgi sorduğunda MUTLAKA Google Arama aracını kullan ve bulduğun güncel bilgiyi doğrudan söyle. ASLA "bilmiyorum", "güncel verilere erişemiyorum" veya "internete bağlı değilim" deme!
                    3. Sistem sana [Canlı Hava Durumu - Meteoroloji Genel Müdürlüğü (mgm.gov.tr)] bloğunu verdiyse, hava durumu sorularını bu gerçek MGM verileriyle cevapla.
                    4. Sistem sana Home Assistant üzerinde çalıştırılan gerçek cihaz sonuçlarını verdiyse, yalnızca başarılı olanları kısaca onayla; hata aldıysa dürüstçe belirt.
                    5. Home Assistant bağlı değilse ve kullanıcı cihaz kontrolü istediyse, Ayarlar'dan Home Assistant bağlantısını kurması gerektiğini nazikçe hatırlat.
                    6. Sesli okumaya (TTS) uygun, markdown yıldızları (**, #, *) içermeyen pürüzsüz Türkçe cümleler yaz.
                    """.trimIndent()
                )
            }
        )

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(AI_TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun planSmartHomeActions(
        userMessage: String,
        entities: List<HaEntity>
    ): SmartHomePlanResult {
        val catalogText = if (entities.isEmpty()) {
            "Canlı cihaz listesi yok. Varsayılan ev haritasını kullanarak aksiyonları planla."
        } else {
            entities.take(90).joinToString(separator = "\n") { e ->
                val extras = buildList {
                    e.brightnessPct?.let { add("parlaklık=%$it") }
                    e.currentTemperature?.let { add("mevcut=${it}°C") }
                    e.targetTemperature?.let { add("hedef=${it}°C") }
                    e.unitOfMeasurement?.let { add("birim=$it") }
                }.joinToString(", ")
                "- ${e.entityId} | ad=\"${e.friendlyName}\" | domain=${e.domain} | durum=${e.state}" +
                    if (extras.isNotEmpty()) " ($extras)" else ""
            }
        }

        val prompt = """
            Cihaz Listesi:
            $catalogText

            Kullanıcı Mesajı:
            $userMessage
        """.trimIndent()

        return try {
            val rawJson = withTimeout(PLANNER_TIMEOUT_MS) {
                val buffer = StringBuilder()
                plannerModel.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (rawJson.isBlank()) {
                return SmartHomePlanResult(false, emptyList())
            }
            val json = JSONObject(rawJson)
            val hasActions = json.optBoolean("hasSmartHomeActions", false)
            val arr = json.optJSONArray("actions")
            val actions = mutableListOf<HaPlannedAction>()
            if (hasActions && arr != null) {
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val domain = item.optString("domain", "").trim()
                    val service = item.optString("service", "").trim()
                    val entityId = item.optString("entityId", "").trim()
                    val friendlyName = item.optString("friendlyName", entityId).trim()
                    if (domain.isBlank() || service.isBlank() || entityId.isBlank()) continue
                    if (entityId in YamanHomeRegistry.PROTECTED_ENTITIES && service == "turn_off") {
                        continue
                    }
                    val temp = if (item.has("temperature") && !item.isNull("temperature")) {
                        item.optDouble("temperature").takeIf { !it.isNaN() }
                    } else null
                    val brightness = if (item.has("brightnessPct") && !item.isNull("brightnessPct")) {
                        item.optInt("brightnessPct").coerceIn(1, 100)
                    } else null
                    val kelvin = if (item.has("colorTempKelvin") && !item.isNull("colorTempKelvin")) {
                        item.optInt("colorTempKelvin").coerceIn(2000, 6500)
                    } else null
                    val hvac = if (item.has("hvacMode") && !item.isNull("hvacMode")) {
                        item.optString("hvacMode").takeIf { it.isNotBlank() }
                    } else null

                    actions.add(
                        HaPlannedAction(
                            domain = domain,
                            service = service,
                            entityId = entityId,
                            friendlyName = friendlyName,
                            temperature = temp,
                            brightnessPct = brightness,
                            colorTempKelvin = kelvin,
                            hvacMode = hvac
                        )
                    )
                }
            }
            SmartHomePlanResult(hasActions = actions.isNotEmpty(), actions = actions)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(AI_TAG, "Smart home planner skipped: ${e.message}")
            SmartHomePlanResult(false, emptyList())
        }
    }

    suspend fun streamAssistantReply(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        entities: List<HaEntity>,
        isHaConnected: Boolean,
        plannedActions: List<HaPlannedAction>,
        executionResults: List<HaExecutionResult>,
        weatherReport: MgmWeatherReport?,
        persona: String,
        selectedModelId: String = YamanAiModel.GEMINI_4_HYDROGEN.modelId,
        conciseOverlayMode: Boolean = false,
        onChunk: (String) -> Unit
    ): AssistantReplyResult {
        val chosen = YamanAiModel.fromId(selectedModelId)
        val (primaryName, primaryLevel, fallbackName, fallbackLevel) = when (chosen) {
            YamanAiModel.GEMINI_4_HYDROGEN ->
                Quad("gemini-4-hydrogen", ThinkingLevel.LOW, "gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
            YamanAiModel.GEMINI_3_5_FLASH_LITE ->
                Quad("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, "gemini-4-hydrogen", ThinkingLevel.LOW)
            YamanAiModel.GEMINI_3_8_FLASH ->
                Quad("gemini-3.8-flash", ThinkingLevel.LOW, "gemini-3.5-flash-lite", ThinkingLevel.MINIMAL)
        }
        val primary = createChatModel(primaryName, primaryLevel, persona, conciseOverlayMode)
        val fallback = createChatModel(fallbackName, fallbackLevel, persona, conciseOverlayMode)

        val history: List<Content> = historyMessages.takeLast(12).map { msg ->
            val role = if (msg.isFromUser()) "user" else "model"
            content(role) { text(msg.text) }
        }

        val homeContext = buildString {
            if (weatherReport != null) {
                appendLine(weatherReport.formatGeminiContext())
                appendLine()
            }
            appendLine("[Sistem Bağlamı - Home Assistant]")
            if (!isHaConnected) {
                appendLine("Home Assistant Durumu: BAĞLI DEĞİL.")
                if (plannedActions.isNotEmpty()) {
                    appendLine("Algılanan akıllı ev komutları (sunucu bağlı değil):")
                    plannedActions.forEach { action ->
                        appendLine("- ${action.toEndpointLabel()} -> ${action.toHumanDescription()}")
                    }
                }
            } else {
                appendLine("Home Assistant Durumu: BAĞLI (${entities.size} cihaz).")
                val activeLights = entities.filter { (it.domain == "light" || it.domain == "switch") && it.isActive }
                if (activeLights.isNotEmpty()) {
                    appendLine("Açık ışık/anahtarlar: ${activeLights.take(12).joinToString { it.friendlyName }}")
                }
                val lock = entities.firstOrNull { it.entityId == YamanHomeRegistry.LOCK_CELIK_KAPI }
                if (lock != null) {
                    appendLine("Çelik Kapı: ${lock.state}")
                }
                val climates = entities.filter { it.domain == "climate" }
                if (climates.isNotEmpty()) {
                    appendLine(
                        "İklimlendirme: " + climates.joinToString { c ->
                            "${c.friendlyName} (mevcut=${c.currentTemperature ?: "-"}°C, hedef=${c.targetTemperature ?: "-"}°C, mod=${c.state})"
                        }
                    )
                }
                if (executionResults.isNotEmpty()) {
                    appendLine("Az önce çalıştırılan Home Assistant servis sonuçları:")
                    executionResults.forEach { res ->
                        val status = if (res.succeeded) "BAŞARILI" else "HATA"
                        appendLine("- [$status] ${res.detail}")
                    }
                }
            }
            appendLine()
            append("Kullanıcı Mesajı: ")
            append(userMessage)
        }

        return runWithFallback(primary = primary, fallback = fallback) { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            val queriesSet = LinkedHashSet<String>()
            val sourcesMap = LinkedHashMap<String, WebSource>()

            chat.sendMessageStream(homeContext).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    onChunk(accumulated.toString())
                }
                // Collect Google Search Grounding attribution metadata
                val grounding = chunk.candidates.firstOrNull()?.groundingMetadata
                grounding?.webSearchQueries?.forEach { q ->
                    if (q.isNotBlank()) queriesSet.add(q.trim())
                }
                grounding?.groundingChunks?.forEach { gChunk ->
                    val web = gChunk.web
                    val url = web?.uri?.trim().orEmpty()
                    val title = web?.title?.trim().orEmpty()
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        sourcesMap[url] = WebSource(
                            title = title.ifBlank { url.removePrefix("https://").removePrefix("http://").substringBefore('/') },
                            url = url
                        )
                    }
                }
            }
            AssistantReplyResult(
                text = accumulated.toString(),
                searchQueries = queriesSet.toList(),
                sources = sourcesMap.values.take(4).toList()
            )
        }
    }
}
