package com.example.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private const val MGM_TAG = "MgmWeatherService"
private const val MGM_CACHE_TTL_MS = 5 * 60 * 1000L

data class MgmDailyForecast(
    val dayIndex: Int,
    val dateIso: String,
    val conditionCode: String,
    val conditionText: String,
    val minTempC: Int?,
    val maxTempC: Int?,
    val maxHumidityPct: Int?,
    val windSpeedKmh: Int?
)

data class MgmWeatherReport(
    val province: String,
    val district: String,
    val currentTempC: Double?,
    val conditionCode: String,
    val conditionText: String,
    val humidityPct: Int?,
    val windSpeedKmh: Double?,
    val observedAt: String,
    val dailyForecasts: List<MgmDailyForecast>,
    val fetchedAtMs: Long = System.currentTimeMillis()
) {
    val locationLabel: String
        get() = if (district.isNotBlank() && !district.equals(province, ignoreCase = true)) {
            "$province, $district"
        } else {
            province
        }

    fun isFresh(nowMs: Long = System.currentTimeMillis()): Boolean =
        (nowMs - fetchedAtMs) < MGM_CACHE_TTL_MS

    fun formatShortSpokenSummary(askTomorrow: Boolean = false, askRain: Boolean = false): String {
        val place = district.ifBlank { province }
        if (askTomorrow) {
            val tomorrow = dailyForecasts.getOrNull(1)
            if (tomorrow != null) {
                val range = if (tomorrow.minTempC != null && tomorrow.maxTempC != null) {
                    "${tomorrow.minTempC} ile ${tomorrow.maxTempC} derece arası"
                } else ""
                return "$place yarın ${tomorrow.conditionText.lowercase(Locale.forLanguageTag("tr-TR"))}" +
                    if (range.isNotEmpty()) ", $range." else "."
            }
        }

        if (askRain) {
            val today = dailyForecasts.firstOrNull()
            val tomorrow = dailyForecasts.getOrNull(1)
            val currentRain = isRainCode(conditionCode)
            val todayRain = today != null && isRainCode(today.conditionCode)
            val tomorrowRain = tomorrow != null && isRainCode(tomorrow.conditionCode)
            return when {
                currentRain -> "$place şu an ${conditionText.lowercase(Locale.forLanguageTag("tr-TR"))}, şemsiye alın."
                todayRain -> "$place bugün ${today!!.conditionText.lowercase(Locale.forLanguageTag("tr-TR"))} bekleniyor."
                tomorrowRain -> "$place bugün yağış yok, yarın ${tomorrow!!.conditionText.lowercase(Locale.forLanguageTag("tr-TR"))}."
                else -> "$place bugün ve yarın yağış görünmüyor, hava ${conditionText.lowercase(Locale.forLanguageTag("tr-TR"))}."
            }
        }

        val tempStr = currentTempC?.roundToInt()?.let { "$it derece" }
        val today = dailyForecasts.firstOrNull()
        val cond = conditionText.lowercase(Locale.forLanguageTag("tr-TR"))
        val mainPart = when {
            tempStr != null -> "$place $tempStr, $cond."
            today?.maxTempC != null -> "$place bugün ${today.maxTempC} derece, $cond."
            else -> "$place şu an $cond."
        }
        val extraPart = if (today?.minTempC != null && today.maxTempC != null) {
            " Bugün en yüksek ${today.maxTempC}, en düşük ${today.minTempC} derece."
        } else {
            ""
        }
        return mainPart + extraPart
    }

    fun formatGeminiContext(): String = buildString {
        appendLine("[Canlı Hava Durumu - Meteoroloji Genel Müdürlüğü (mgm.gov.tr)]")
        appendLine("Konum: $locationLabel")
        currentTempC?.let { appendLine("Anlık Sıcaklık: ${"%.1f".format(it)}°C") }
        appendLine("Anlık Hadise: $conditionText ($conditionCode)")
        humidityPct?.let { appendLine("Nem: %$it") }
        windSpeedKmh?.let { appendLine("Rüzgar: ${"%.1f".format(it)} km/sa") }
        if (dailyForecasts.isNotEmpty()) {
            appendLine("5 Günlük MGM Tahmini:")
            dailyForecasts.forEach { d ->
                val dayLabel = when (d.dayIndex) {
                    1 -> "Bugün"
                    2 -> "Yarın"
                    else -> "${d.dayIndex}. Gün"
                }
                appendLine("- $dayLabel (${d.dateIso.take(10)}): ${d.conditionText}, En Düşük ${d.minTempC ?: "-"}°C / En Yüksek ${d.maxTempC ?: "-"}°C")
            }
        }
    }

    companion object {
        fun isRainCode(code: String): Boolean {
            val c = code.uppercase(Locale.US)
            return c in setOf("HY", "Y", "KY", "KKY", "HKY", "K", "YKY", "HSY", "SY", "KSY", "MSY", "DY", "GSY", "KGY")
        }
    }
}

private data class MgmStationInfo(
    val province: String,
    val district: String,
    val merkezId: Int,
    val sondurumIstNo: Int,
    val gunlukTahminIstNo: Int
)

/**
 * Real-time client for the Turkish State Meteorological Service (MGM - mgm.gov.tr).
 * Uses the exact official backend endpoints backing:
 * https://www.mgm.gov.tr/tahmin/il-ve-ilceler.aspx?il=%C4%B0stanbul&ilce=Sancaktepe
 */
class MgmWeatherService {

    companion object {
        const val DEFAULT_PROVINCE = "İstanbul"
        const val DEFAULT_DISTRICT = "Sancaktepe"
        const val MGM_ORIGIN = "https://www.mgm.gov.tr"
        const val MGM_REFERER = "https://www.mgm.gov.tr/"

        fun decodeHadiseCode(code: String): String = when (code.trim().uppercase(Locale.US)) {
            "A" -> "Açık"
            "AB" -> "Az Bulutlu"
            "PB" -> "Parçalı Bulutlu"
            "CB" -> "Çok Bulutlu"
            "HY" -> "Hafif Yağmurlu"
            "Y" -> "Yağmurlu"
            "KY" -> "Kuvvetli Yağmurlu"
            "KKY" -> "Karla Karışık Yağmurlu"
            "HKY" -> "Hafif Kar Yağışlı"
            "K" -> "Kar Yağışlı"
            "YKY" -> "Yoğun Kar Yağışlı"
            "HSY" -> "Hafif Sağanak Yağışlı"
            "SY" -> "Sağanak Yağışlı"
            "KSY" -> "Kuvvetli Sağanak Yağışlı"
            "MSY" -> "Mevzi Sağanak Yağışlı"
            "DY" -> "Dolu"
            "GSY" -> "Gök Gürültülü Sağanak Yağışlı"
            "KGY" -> "Kuvvetli Gök Gürültülü Sağanak"
            "SIS" -> "Sisli"
            "PUS" -> "Puslu"
            "DMN" -> "Dumanlı"
            "R" -> "Rüzgarlı"
            "GKR" -> "Güneyli Kuvvetli Rüzgar"
            "KKR" -> "Kuzeyli Kuvvetli Rüzgar"
            "SGK" -> "Soğuk"
            "SCK" -> "Sıcak"
            else -> if (code.isBlank()) "Bilinmiyor" else code
        }

        private val MAJOR_TURKISH_PROVINCES = mapOf(
            "istanbul" to "İstanbul",
            "ankara" to "Ankara",
            "izmir" to "İzmir",
            "bursa" to "Bursa",
            "antalya" to "Antalya",
            "adana" to "Adana",
            "konya" to "Konya",
            "gaziantep" to "Gaziantep",
            "kocaeli" to "Kocaeli",
            "mersin" to "Mersin",
            "trabzon" to "Trabzon",
            "samsun" to "Samsun",
            "eskisehir" to "Eskişehir",
            "kayseri" to "Kayseri",
            "sakarya" to "Sakarya",
            "tekirdag" to "Tekirdağ",
            "mugla" to "Muğla",
            "aydin" to "Aydın",
            "balikesir" to "Balıkesir",
            "denizli" to "Denizli",
            "diyarbakir" to "Diyarbakır",
            "erzurum" to "Erzurum",
            "malatya" to "Malatya",
            "manisa" to "Manisa",
            "hatay" to "Hatay",
            "sanliurfa" to "Şanlıurfa",
            "van" to "Van",
            "canakkale" to "Çanakkale",
            "edirne" to "Edirne",
            "yalova" to "Yalova",
            "bolu" to "Bolu",
            "rize" to "Rize",
            "ordu" to "Ordu",
            "giresun" to "Giresun",
            "sivas" to "Sivas"
        )

        private val ISTANBUL_DISTRICTS = mapOf(
            "sancaktepe" to "Sancaktepe",
            "kadikoy" to "Kadıköy",
            "uskudar" to "Üsküdar",
            "umraniye" to "Ümraniye",
            "atasehir" to "Ataşehir",
            "pendik" to "Pendik",
            "kartal" to "Kartal",
            "maltepe" to "Maltepe",
            "tuzla" to "Tuzla",
            "cekmekoy" to "Çekmeköy",
            "sultanbeyli" to "Sultanbeyli",
            "beykoz" to "Beykoz",
            "sile" to "Şile",
            "besiktas" to "Beşiktaş",
            "sisli" to "Şişli",
            "bakirkoy" to "Bakırköy",
            "beyoglu" to "Beyoğlu",
            "fatih" to "Fatih",
            "sariyer" to "Sarıyer",
            "basaksehir" to "Başakşehir",
            "beylikduzu" to "Beylikdüzü",
            "avcilar" to "Avcılar"
        )

        fun detectLocationFromQuery(rawQuery: String): Pair<String, String> {
            val norm = LocalSmartHomeEngine.normalizeTr(rawQuery)
            // First check specific Istanbul districts
            ISTANBUL_DISTRICTS.entries.firstOrNull { (key, _) -> norm.contains(key) }?.let {
                return "İstanbul" to it.value
            }
            // Check other Turkish provinces
            MAJOR_TURKISH_PROVINCES.entries.firstOrNull { (key, _) ->
                key != "istanbul" && norm.contains(key)
            }?.let {
                return it.value to ""
            }
            // Default: İstanbul / Sancaktepe (user's exact MGM location)
            return DEFAULT_PROVINCE to DEFAULT_DISTRICT
        }
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private val stationCache = ConcurrentHashMap<String, MgmStationInfo>()
    private val reportCache = ConcurrentHashMap<String, MgmWeatherReport>()

    private val _defaultWeather = MutableStateFlow<MgmWeatherReport?>(null)
    val defaultWeather: StateFlow<MgmWeatherReport?> = _defaultWeather.asStateFlow()

    suspend fun getWeather(
        province: String = DEFAULT_PROVINCE,
        district: String = DEFAULT_DISTRICT,
        forceRefresh: Boolean = false
    ): Result<MgmWeatherReport> = withContext(Dispatchers.IO) {
        val cleanProvince = province.trim().ifBlank { DEFAULT_PROVINCE }
        val cleanDistrict = district.trim()
        val cacheKey = "${LocalSmartHomeEngine.normalizeTr(cleanProvince)}|${LocalSmartHomeEngine.normalizeTr(cleanDistrict)}"

        if (!forceRefresh) {
            reportCache[cacheKey]?.takeIf { it.isFresh() }?.let { cached ->
                return@withContext Result.success(cached)
            }
        }

        try {
            val station = resolveStation(cleanProvince, cleanDistrict)
                ?: return@withContext Result.failure(
                    IOException("MGM istasyonu bulunamadı: $cleanProvince $cleanDistrict")
                )

            val currentObj = fetchLatestObservation(station)
            val dailyList = fetchDailyForecast(station)

            val currentTemp = currentObj?.optValidDouble("sicaklik")
            val rawHadise = currentObj?.optString("hadiseKodu", "").orEmpty().takeIf {
                it.isNotBlank() && it != "-9999" && !it.equals("null", ignoreCase = true)
            } ?: dailyList.firstOrNull()?.conditionCode.orEmpty()

            val humidity = currentObj?.optValidInt("nem")
            val windSpeed = currentObj?.optValidDouble("ruzgarHiz")
            val observedAt = currentObj?.optString("veriZamani", "").orEmpty()

            val report = MgmWeatherReport(
                province = station.province,
                district = station.district,
                currentTempC = currentTemp,
                conditionCode = rawHadise,
                conditionText = decodeHadiseCode(rawHadise),
                humidityPct = humidity,
                windSpeedKmh = windSpeed,
                observedAt = observedAt,
                dailyForecasts = dailyList
            )

            reportCache[cacheKey] = report
            if (cleanProvince.equals(DEFAULT_PROVINCE, ignoreCase = true) &&
                cleanDistrict.equals(DEFAULT_DISTRICT, ignoreCase = true)
            ) {
                _defaultWeather.value = report
            }
            Result.success(report)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(MGM_TAG, "Failed to fetch MGM weather: ${e.message}")
            // Return slightly stale cache if network temporarily drops
            reportCache[cacheKey]?.let { stale ->
                return@withContext Result.success(stale)
            }
            Result.failure(IOException("MGM hava durumu verisi alınamadı: ${e.localizedMessage ?: "Bağlantı hatası"}"))
        }
    }

    private fun resolveStation(province: String, district: String): MgmStationInfo? {
        val key = "${LocalSmartHomeEngine.normalizeTr(province)}|${LocalSmartHomeEngine.normalizeTr(district)}"
        stationCache[key]?.let { return it }

        // 1. Try exact il + ilce query first when district is provided
        if (district.isNotBlank()) {
            val exactUrl = "https://servis.mgm.gov.tr/web/merkezler".toHttpUrl().newBuilder()
                .addQueryParameter("il", province)
                .addQueryParameter("ilce", district)
                .build()
            val arr = executeJsonArray(exactUrl.toString())
            parseStationFromList(arr, province, district)?.let {
                stationCache[key] = it
                return it
            }
        }

        // 2. Fallback: query all districts in the province via ?il=... and match normalized district
        val ilUrl = "https://servis.mgm.gov.tr/web/merkezler".toHttpUrl().newBuilder()
            .addQueryParameter("il", province)
            .build()
        val provinceArr = executeJsonArray(ilUrl.toString())
        val matched = parseStationFromList(provinceArr, province, district)
        if (matched != null) {
            stationCache[key] = matched
            return matched
        }

        // 3. Secondary fallback for ilceler endpoint (MGM uses /web/merkezler/ilceler?il=...)
        val ilcelerUrl = "https://servis.mgm.gov.tr/web/merkezler/ilceler".toHttpUrl().newBuilder()
            .addQueryParameter("il", province)
            .build()
        val ilcelerArr = executeJsonArray(ilcelerUrl.toString())
        val matchedDistrict = parseStationFromList(ilcelerArr, province, district)
        if (matchedDistrict != null) {
            stationCache[key] = matchedDistrict
            return matchedDistrict
        }

        return null
    }

    private fun parseStationFromList(
        arr: JSONArray?,
        targetProvince: String,
        targetDistrict: String
    ): MgmStationInfo? {
        if (arr == null || arr.length() == 0) return null
        val normTargetDistrict = LocalSmartHomeEngine.normalizeTr(targetDistrict)

        var fallbackFirst: JSONObject? = null
        var matchedObj: JSONObject? = null

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (fallbackFirst == null) fallbackFirst = obj
            val ilce = obj.optString("ilce", "")
            val normIlce = LocalSmartHomeEngine.normalizeTr(ilce)
            if (normTargetDistrict.isNotBlank() && normIlce == normTargetDistrict) {
                matchedObj = obj
                break
            }
            if (normTargetDistrict.isBlank() && (normIlce == "merkez" || normIlce == LocalSmartHomeEngine.normalizeTr(targetProvince))) {
                matchedObj = obj
                break
            }
        }

        val chosen = matchedObj ?: fallbackFirst ?: return null
        val merkezId = chosen.optInt("merkezId", -1)
        val sondurumIstNo = chosen.optInt("sondurumIstNo", merkezId)
        val gunlukIstNo = chosen.optInt("gunlukTahminIstNo", merkezId)
        if (merkezId <= 0 && sondurumIstNo <= 0 && gunlukIstNo <= 0) return null

        return MgmStationInfo(
            province = chosen.optString("il", targetProvince).ifBlank { targetProvince },
            district = chosen.optString("ilce", targetDistrict).ifBlank { targetDistrict },
            merkezId = if (merkezId > 0) merkezId else sondurumIstNo,
            sondurumIstNo = if (sondurumIstNo > 0) sondurumIstNo else merkezId,
            gunlukTahminIstNo = if (gunlukIstNo > 0) gunlukIstNo else merkezId
        )
    }

    private fun fetchLatestObservation(station: MgmStationInfo): JSONObject? {
        val byMerkez = executeJsonArray(
            "https://servis.mgm.gov.tr/web/sondurumlar?merkezid=${station.merkezId}"
        )
        byMerkez?.optJSONObject(0)?.let { return it }

        if (station.sondurumIstNo > 0) {
            val byIst = executeJsonArray(
                "https://servis.mgm.gov.tr/web/sondurumlar?istno=${station.sondurumIstNo}"
            )
            byIst?.optJSONObject(0)?.let { return it }
        }
        return null
    }

    private fun fetchDailyForecast(station: MgmStationInfo): List<MgmDailyForecast> {
        val arr = executeJsonArray(
            "https://servis.mgm.gov.tr/web/tahminler/gunluk?istno=${station.gunlukTahminIstNo}"
        ) ?: executeJsonArray(
            "https://servis.mgm.gov.tr/web/tahminler/gunluk?istno=${station.merkezId}"
        ) ?: return emptyList()

        val obj = arr.optJSONObject(0) ?: return emptyList()
        val days = mutableListOf<MgmDailyForecast>()
        for (d in 1..5) {
            val code = obj.optString("hadiseGun$d", "")
            val minT = obj.optValidInt("enDusukGun$d")
            val maxT = obj.optValidInt("enYuksekGun$d")
            val maxHum = obj.optValidInt("enYuksekNemGun$d")
            val wind = obj.optValidInt("ruzgarHizGun$d")
            val dateIso = obj.optString("tarihGun$d", "")
            if (code.isNotBlank() || minT != null || maxT != null) {
                days.add(
                    MgmDailyForecast(
                        dayIndex = d,
                        dateIso = dateIso,
                        conditionCode = code,
                        conditionText = decodeHadiseCode(code),
                        minTempC = minT,
                        maxTempC = maxT,
                        maxHumidityPct = maxHum,
                        windSpeedKmh = wind
                    )
                )
            }
        }
        return days
    }

    private fun executeJsonArray(url: String): JSONArray? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/json, text/plain, */*")
            .header("Origin", MGM_ORIGIN)
            .header("Referer", MGM_REFERER)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            .get()
            .build()

        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(MGM_TAG, "MGM HTTP ${response.code} for $url")
                    return null
                }
                val body = response.body?.string()?.trim().orEmpty()
                if (body.startsWith("[")) {
                    JSONArray(body)
                } else if (body.startsWith("{")) {
                    JSONArray().put(JSONObject(body))
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(MGM_TAG, "MGM request error for $url: ${e.javaClass.simpleName}")
            null
        }
    }

    private fun JSONObject.optValidDouble(key: String): Double? {
        if (!has(key) || isNull(key)) return null
        val v = optDouble(key, Double.NaN)
        if (v.isNaN() || v <= -999.0 || v >= 999.0) return null
        return v
    }

    private fun JSONObject.optValidInt(key: String): Int? {
        val d = optValidDouble(key) ?: return null
        return d.roundToInt()
    }
}
