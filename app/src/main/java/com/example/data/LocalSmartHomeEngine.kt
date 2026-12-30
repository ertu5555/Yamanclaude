package com.example.data

import java.util.Locale

/**
 * Default Home Assistant entity map for the user's real smart home, dynamically enriched
 * with live entities from WebSocket get_states.
 */
object YamanHomeRegistry {

    // NEVER turned off during "tüm ışıkları kapat", "gece modu", or "evden çıkıyorum"!
    val PROTECTED_ENTITIES: Set<String> = setOf(
        "switch.tablet_sarji"
    )

    // Security & Locks
    const val LOCK_CELIK_KAPI = "lock.lock_ultra_02"
    const val SENSOR_CELIK_KAPI_OPEN = "binary_sensor.celik_kapi_kapi"
    const val SENSOR_KEYPAD_BATTERY = "sensor.giris_keypad_vision_pro_pil"

    // Appliances
    const val BINARY_WASHER_STATUS = "binary_sensor.washing_machine_status"
    const val SENSOR_WASHER_REMAINING = "sensor.washing_machine_remaining_time"
    const val SENSOR_WASHER_PROGRAM = "sensor.washing_machine_program_name"
    const val BINARY_DRYER_STATUS = "binary_sensor.tumble_dryer_status"
    const val SENSOR_DRYER_REMAINING = "sensor.tumble_dryer_remaining_time"

    // System Monitor
    const val SENSOR_CPU_USAGE = "sensor.system_monitor_islemci_kullanimi"
    const val SENSOR_CPU_TEMP = "sensor.system_monitor_islemci_sicakligi"

    // Room default entity groups
    val ROOM_DEFAULT_ENTITIES: Map<String, List<String>> = mapOf(
        "salon" to listOf("switch.salon"),
        "ofis" to listOf("switch.ofis"),
        "mutfak" to listOf("switch.mutfak"),
        "koridor" to listOf("switch.koridor"),
        "yatak odasi" to listOf(
            "switch.sonoff_10021c63d9_1",
            "switch.sonoff_10021c63d9_2",
            "light.sonoff_10021c63d9"
        ),
        "genc odasi" to listOf("switch.sonoff_zbminir2_2"),
        "banyo" to listOf("switch.sonoff_zbminir2", "light.banyo_depo"),
        "teras" to listOf(
            "switch.balkon",
            "switch.sonoff_100267f7ef_1",
            "switch.sonoff_100267f7ef_2",
            "switch.sonoff_100267f7ef_3"
        )
    )

    val ALL_DEFAULT_LIGHT_AND_SWITCH_ENTITIES: List<String> =
        ROOM_DEFAULT_ENTITIES.values.flatten().distinct().filterNot { it in PROTECTED_ENTITIES }

    val PERSON_EXCLUDED_KEYWORDS = listOf("tablet", "mqtt", "kiosk")

    data class RoomDeviceSeed(
        val entityId: String,
        val defaultName: String,
        val domain: String
    )

    data class HomeRoomGroup(
        val key: String,
        val title: String,
        val iconKey: String,
        val entities: List<HaEntity>,
        val hasMasterSwitch: Boolean
    )

    private val ROOM_BLUEPRINTS: List<Triple<String, Pair<String, String>, List<RoomDeviceSeed>>> = listOf(
        Triple(
            "salon",
            "Salon" to "living",
            listOf(
                RoomDeviceSeed("switch.salon", "Salon Ana Işık", "switch")
            )
        ),
        Triple(
            "mutfak",
            "Mutfak" to "kitchen",
            listOf(
                RoomDeviceSeed("switch.mutfak", "Mutfak Işığı", "switch")
            )
        ),
        Triple(
            "ofis",
            "Ofis" to "office",
            listOf(
                RoomDeviceSeed("switch.ofis", "Ofis Işığı", "switch")
            )
        ),
        Triple(
            "koridor",
            "Koridor" to "hallway",
            listOf(
                RoomDeviceSeed("switch.koridor", "Koridor Işığı", "switch"),
                RoomDeviceSeed("switch.tablet_sarji", "Tablet Şarjı", "switch")
            )
        ),
        Triple(
            "yatak_odasi",
            "Yatak Odası" to "bedroom",
            listOf(
                RoomDeviceSeed("switch.sonoff_10021c63d9_1", "Yatak Odası Anahtar 1", "switch"),
                RoomDeviceSeed("switch.sonoff_10021c63d9_2", "Yatak Odası Anahtar 2", "switch"),
                RoomDeviceSeed("light.sonoff_10021c63d9", "Yatak Odası Işığı", "light")
            )
        ),
        Triple(
            "genc_odasi",
            "Genç Odası" to "youth",
            listOf(
                RoomDeviceSeed("switch.sonoff_zbminir2_2", "Genç Odası Işığı", "switch")
            )
        ),
        Triple(
            "banyo",
            "Banyo & Depo" to "bathroom",
            listOf(
                RoomDeviceSeed("switch.sonoff_zbminir2", "Banyo Işığı", "switch"),
                RoomDeviceSeed("light.banyo_depo", "Banyo Depo Işığı", "light")
            )
        ),
        Triple(
            "teras",
            "Teras / Balkon" to "balcony",
            listOf(
                RoomDeviceSeed("switch.balkon", "Balkon Işığı", "switch"),
                RoomDeviceSeed("switch.sonoff_100267f7ef_1", "Teras Işık 1", "switch"),
                RoomDeviceSeed("switch.sonoff_100267f7ef_2", "Teras Işık 2", "switch"),
                RoomDeviceSeed("switch.sonoff_100267f7ef_3", "Teras Işık 3", "switch")
            )
        ),
        Triple(
            "guvenlik",
            "Güvenlik & Kapı" to "security",
            listOf(
                RoomDeviceSeed(LOCK_CELIK_KAPI, "Çelik Kapı Kilidi", "lock"),
                RoomDeviceSeed(SENSOR_CELIK_KAPI_OPEN, "Çelik Kapı Sensörü", "binary_sensor"),
                RoomDeviceSeed(SENSOR_KEYPAD_BATTERY, "Giriş Keypad Pil", "sensor")
            )
        ),
        Triple(
            "beyaz_esya",
            "Beyaz Eşya" to "appliances",
            listOf(
                RoomDeviceSeed(BINARY_WASHER_STATUS, "Çamaşır Makinesi", "binary_sensor"),
                RoomDeviceSeed(SENSOR_WASHER_REMAINING, "Çamaşır Kalan Süre", "sensor"),
                RoomDeviceSeed(SENSOR_WASHER_PROGRAM, "Çamaşır Programı", "sensor"),
                RoomDeviceSeed(BINARY_DRYER_STATUS, "Kurutma Makinesi", "binary_sensor"),
                RoomDeviceSeed(SENSOR_DRYER_REMAINING, "Kurutma Kalan Süre", "sensor")
            )
        ),
        Triple(
            "sistem_aile",
            "Sistem & Aile" to "system",
            listOf(
                RoomDeviceSeed(SENSOR_CPU_USAGE, "Sunucu İşlemci Kullanımı", "sensor"),
                RoomDeviceSeed(SENSOR_CPU_TEMP, "Sunucu İşlemci Sıcaklığı", "sensor")
            )
        )
    )

    private val ROOM_DYNAMIC_KEYWORDS: Map<String, List<String>> = mapOf(
        "salon" to listOf("salon", "oturma"),
        "mutfak" to listOf("mutfak"),
        "ofis" to listOf("ofis", "calisma"),
        "koridor" to listOf("koridor", "antre", "hol", "tablet_sarji"),
        "yatak_odasi" to listOf("yatak", "10021c63d9"),
        "genc_odasi" to listOf("genc", "cocuk", "zbminir2_2"),
        "banyo" to listOf("banyo", "depo", "wc", "tuvalet"),
        "teras" to listOf("teras", "balkon", "100267f7ef"),
        "guvenlik" to listOf("kapi", "lock", "keypad", "alarm", "guvenlik"),
        "beyaz_esya" to listOf("washing", "dryer", "camasir", "kurutma", "bulasik", "buzdolabi"),
        "sistem_aile" to listOf("system_monitor", "islemci", "cpu")
    )

    /**
     * Groups the user's real home rooms and devices cleanly, overlaying live Home Assistant
     * states whenever connected and merging any additional live HA entities into matching rooms.
     */
    fun buildHomeRooms(liveEntities: List<HaEntity>): List<HomeRoomGroup> {
        val liveById = liveEntities.associateBy { it.entityId }
        val assignedIds = HashSet<String>()
        val roomBuckets = LinkedHashMap<String, MutableList<HaEntity>>()

        // 1. Seed each room with its known real home devices (hydrated with live state if present)
        for ((roomKey, _, seeds) in ROOM_BLUEPRINTS) {
            val bucket = mutableListOf<HaEntity>()
            for (seed in seeds) {
                val live = liveById[seed.entityId]
                bucket.add(
                    live ?: HaEntity(
                        entityId = seed.entityId,
                        domain = seed.domain,
                        friendlyName = seed.defaultName,
                        state = "offline"
                    )
                )
                assignedIds.add(seed.entityId)
            }
            roomBuckets[roomKey] = bucket
        }

        // 2. Dynamically place any additional live HA entities into matching rooms (or "Diğer Cihazlar")
        val otherDevices = mutableListOf<HaEntity>()
        val allowedExtraDomains = setOf("light", "switch", "climate", "fan", "cover", "lock", "person", "sensor", "binary_sensor")
        for (entity in liveEntities) {
            if (entity.entityId in assignedIds) continue
            if (entity.domain !in allowedExtraDomains) continue
            if (entity.domain == "person") {
                val excluded = PERSON_EXCLUDED_KEYWORDS.any { kw ->
                    entity.entityId.contains(kw, ignoreCase = true) ||
                        entity.friendlyName.contains(kw, ignoreCase = true)
                }
                if (!excluded) {
                    roomBuckets["sistem_aile"]?.add(entity)
                    assignedIds.add(entity.entityId)
                }
                continue
            }

            val normId = LocalSmartHomeEngine.normalizeTr(entity.entityId)
            val normName = LocalSmartHomeEngine.normalizeTr(entity.friendlyName)
            val matchedRoom = ROOM_DYNAMIC_KEYWORDS.entries.firstOrNull { (_, keywords) ->
                keywords.any { kw -> normId.contains(kw) || normName.contains(kw) }
            }?.key

            if (matchedRoom != null) {
                roomBuckets[matchedRoom]?.add(entity)
                assignedIds.add(entity.entityId)
            } else if (entity.domain in setOf("light", "switch", "climate", "fan", "cover", "lock")) {
                otherDevices.add(entity)
                assignedIds.add(entity.entityId)
            }
        }

        val groups = ROOM_BLUEPRINTS.map { (roomKey, titleAndIcon, _) ->
            val devices = roomBuckets[roomKey].orEmpty()
            val controllable = devices.any {
                (it.domain == "light" || it.domain == "switch") && it.entityId !in PROTECTED_ENTITIES
            }
            HomeRoomGroup(
                key = roomKey,
                title = titleAndIcon.first,
                iconKey = titleAndIcon.second,
                entities = devices,
                hasMasterSwitch = controllable
            )
        }.toMutableList()

        if (otherDevices.isNotEmpty()) {
            groups.add(
                HomeRoomGroup(
                    key = "diger",
                    title = "Diğer Cihazlar",
                    iconKey = "other",
                    entities = otherDevices,
                    hasMasterSwitch = otherDevices.any {
                        (it.domain == "light" || it.domain == "switch") && it.entityId !in PROTECTED_ENTITIES
                    }
                )
            )
        }
        return groups
    }
}

sealed interface LocalCommandResult {
    data class ExecuteActions(
        val actions: List<HaPlannedAction>,
        val spokenReply: String,
        val summaryTitle: String
    ) : LocalCommandResult

    data class DirectStatusAnswer(
        val spokenReply: String,
        val summaryTitle: String
    ) : LocalCommandResult

    data class RequiresDoorUnlockConfirmation(
        val entityId: String,
        val spokenPrompt: String
    ) : LocalCommandResult

    data class WeatherQuery(
        val province: String,
        val district: String,
        val askTomorrow: Boolean,
        val askRain: Boolean
    ) : LocalCommandResult

    data object NoMatch : LocalCommandResult
}

/**
 * Tier 1 Instant Local Kotlin Rule Engine (0 ms AI latency).
 * Handles room switches/lights, all-off (strictly protecting switch.tablet_sarji), steel door lock
 * & guarded unlock, preset home modes, MGM weather queries, and real-time appliance/family/power/CPU queries.
 */
class LocalSmartHomeEngine {

    private val numberRegex = Regex("(\\d+(?:[.,]\\d+)?)")

    fun parse(
        rawCommand: String,
        liveEntities: Map<String, HaEntity>
    ): LocalCommandResult {
        val norm = normalizeTr(rawCommand)
        if (norm.isBlank()) return LocalCommandResult.NoMatch

        // Multi-intent compound sentences with "ve", "sonra", "acip", "kapatip" that mix actions -> Tier 2 AI
        val hasMixedTurnOnAndOff = containsTurnOn(norm) && containsTurnOff(norm)
        if (hasMixedTurnOnAndOff) {
            return LocalCommandResult.NoMatch
        }

        // 0. DIRECT MGM WEATHER QUERIES (0 ms AI delay -> direct mgm.gov.tr live data)
        if (isDirectWeatherQuery(norm)) {
            val (province, district) = MgmWeatherService.detectLocationFromQuery(rawCommand)
            val askTomorrow = norm.contains("yarin")
            val askRain = norm.contains("yagmur") || norm.contains("yagis") ||
                norm.contains("saganak") || norm.contains("semsiye") || norm.contains("kar ")
            return LocalCommandResult.WeatherQuery(
                province = province,
                district = district,
                askTomorrow = askTomorrow,
                askRain = askRain
            )
        }

        // 1. PRESET HOME MODES
        if (norm.contains("gece modu") || norm.contains("iyi geceler")) {
            return buildNightMode(liveEntities)
        }
        if (norm.contains("evden cikiyorum") || norm.contains("disarida modu") || norm.contains("disari cikiyorum")) {
            return buildAwayMode(liveEntities)
        }
        if (norm.contains("film modu") || norm.contains("sinema modu")) {
            return buildMovieMode(liveEntities)
        }
        if (norm.contains("ev ozeti") || norm.contains("evin ozeti") || norm.contains("ev durumu") || norm.contains("evin durumu")) {
            return buildHomeSummary(liveEntities)
        }

        // 2. CRITICAL SECURITY: STEEL DOOR LOCK / UNLOCK
        val mentionsDoor = norm.contains("celik kapi") || norm.contains("kapiyi") ||
            norm.contains("kapi kilid") || norm.contains("mandali")
        if (mentionsDoor) {
            if (norm.contains("kilitle") || norm.contains("kitle") || norm.contains("kapat")) {
                return LocalCommandResult.ExecuteActions(
                    actions = listOf(
                        HaPlannedAction(
                            domain = "lock",
                            service = "lock",
                            entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
                            friendlyName = "Çelik Kapı"
                        )
                    ),
                    spokenReply = "Çelik kapı kilitlendi.",
                    summaryTitle = "Çelik Kapı Kilitlendi"
                )
            }
            if (norm.contains("ac") || norm.contains("mandali cek") || norm.contains("kilidi coz")) {
                return LocalCommandResult.RequiresDoorUnlockConfirmation(
                    entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
                    spokenPrompt = "Çelik kapıyı açayım mı? Onayla."
                )
            }
            if (norm.contains("acik mi") || norm.contains("kapali mi") || norm.contains("durum")) {
                return answerDoorStatus(liveEntities)
            }
        }

        // 3. INSTANT STATUS QUERIES (0 ms AI)
        if (norm.contains("camasir")) {
            return answerWasherStatus(liveEntities)
        }
        if (norm.contains("kurutma")) {
            return answerDryerStatus(liveEntities)
        }
        if (norm.contains("evde kim var") || norm.contains("kimler evde") || norm.contains("kac kisi evde")) {
            return answerPeopleHome(liveEntities)
        }
        if (norm.contains("elektrik") || norm.contains("watt") || norm.contains("tuketim") || norm.contains("guc")) {
            return answerPowerUsage(liveEntities)
        }
        if (norm.contains("keypad") || norm.contains("kapi pili") || norm.contains("kilit pili")) {
            return answerKeypadBattery(liveEntities)
        }
        if (norm.contains("islemci") || norm.contains("cpu") || norm.contains("sistem durumu")) {
            return answerSystemMonitor(liveEntities)
        }
        if ((norm.contains("kac derece") || norm.contains("sicaklik kac")) && !norm.contains("yap") && !norm.contains("ayarla")) {
            return answerTemperatureQuery(norm, liveEntities)
        }

        // 4. DIRECT TEMPERATURE SET (e.g. "Sıcaklığı 22 derece yap")
        if ((norm.contains("sicakli") || norm.contains("termostat") || norm.contains("klima") || norm.contains("derece")) &&
            (norm.contains("yap") || norm.contains("ayarla") || norm.contains("getir"))
        ) {
            val temp = extractFirstNumber(norm)
            if (temp != null && temp in 15.0..32.0) {
                val climateEntity = liveEntities.values.firstOrNull { it.domain == "climate" }
                val entityId = climateEntity?.entityId ?: "climate.salon"
                val name = climateEntity?.friendlyName ?: "Termostat"
                val tempStr = "%.1f".format(temp).removeSuffix(".0")
                return LocalCommandResult.ExecuteActions(
                    actions = listOf(
                        HaPlannedAction(
                            domain = "climate",
                            service = "set_temperature",
                            entityId = entityId,
                            friendlyName = name,
                            temperature = temp
                        )
                    ),
                    spokenReply = "Sıcaklık $tempStr derece yapıldı.",
                    summaryTitle = "$name → ${tempStr}°C"
                )
            }
        }

        // 5. ALL LIGHTS OFF / ON (STRICTLY PROTECTING switch.tablet_sarji!)
        val mentionsAllLights = (norm.contains("tum") || norm.contains("butun") || norm.contains("hepsi") || norm.contains("her yer")) &&
            (norm.contains("isik") || norm.contains("lamba") || norm.contains("aydinlatma"))
        if (mentionsAllLights) {
            val targetIds = collectAllControllableLightsAndRoomSwitches(liveEntities)
            if (containsTurnOff(norm)) {
                val actions = targetIds.map { id ->
                    buildToggleAction(id, turnOn = false, liveEntities = liveEntities)
                }
                return LocalCommandResult.ExecuteActions(
                    actions = actions,
                    spokenReply = "Tüm ışıklar kapatıldı.",
                    summaryTitle = "Tüm Işıklar Kapatıldı (Tablet Şarjı Korundu)"
                )
            }
            if (containsTurnOn(norm)) {
                val actions = targetIds.map { id ->
                    buildToggleAction(id, turnOn = true, liveEntities = liveEntities)
                }
                return LocalCommandResult.ExecuteActions(
                    actions = actions,
                    spokenReply = "Tüm ışıklar açıldı.",
                    summaryTitle = "Tüm Işıklar Açıldı"
                )
            }
        }

        // 6. SINGLE ROOM / ENTITY LIGHT & SWITCH CONTROL
        val isTurnOn = containsTurnOn(norm)
        val isTurnOff = containsTurnOff(norm)
        if (isTurnOn || isTurnOff) {
            val roomMatch = detectSingleRoom(norm)
            if (roomMatch != null) {
                val (roomKey, roomDisplay) = roomMatch
                val entityIds = resolveEntitiesForRoom(roomKey, liveEntities)
                val brightnessPct = if (isTurnOn && norm.contains("%")) {
                    extractFirstNumber(norm)?.toInt()?.coerceIn(5, 100)
                } else null

                val actions = entityIds.map { id ->
                    buildToggleAction(id, turnOn = isTurnOn, liveEntities = liveEntities, brightnessPct = brightnessPct)
                }
                val verb = if (isTurnOn) "açıldı" else "kapatıldı"
                return LocalCommandResult.ExecuteActions(
                    actions = actions,
                    spokenReply = "$roomDisplay $verb.",
                    summaryTitle = "$roomDisplay $verb"
                )
            }

            // Dynamic friendlyName fallback for any live entity
            val dynamicEntity = findEntityByFriendlyName(norm, liveEntities)
            if (dynamicEntity != null) {
                // Protect switch.tablet_sarji unless explicitly named "tablet sarji"
                if (dynamicEntity.entityId in YamanHomeRegistry.PROTECTED_ENTITIES && !norm.contains("tablet")) {
                    return LocalCommandResult.NoMatch
                }
                val action = buildToggleAction(dynamicEntity.entityId, turnOn = isTurnOn, liveEntities = liveEntities)
                val verb = if (isTurnOn) "açıldı" else "kapatıldı"
                return LocalCommandResult.ExecuteActions(
                    actions = listOf(action),
                    spokenReply = "${dynamicEntity.friendlyName} $verb.",
                    summaryTitle = "${dynamicEntity.friendlyName} $verb"
                )
            }
        }

        return LocalCommandResult.NoMatch
    }

    private fun buildNightMode(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val actions = mutableListOf<HaPlannedAction>()
        collectAllControllableLightsAndRoomSwitches(liveEntities).forEach { id ->
            actions.add(buildToggleAction(id, turnOn = false, liveEntities = liveEntities))
        }
        actions.add(
            HaPlannedAction(
                domain = "lock",
                service = "lock",
                entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
                friendlyName = "Çelik Kapı"
            )
        )
        val doorOpen = liveEntities[YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN]?.isActive == true
        val reply = if (doorOpen) {
            "Gece modu açıldı. Dikkat, çelik kapı açık!"
        } else {
            "İyi geceler, ışıklar kapandı, kapı kilitlendi."
        }
        return LocalCommandResult.ExecuteActions(
            actions = actions,
            spokenReply = reply,
            summaryTitle = "Gece Modu Aktif"
        )
    }

    private fun buildAwayMode(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val actions = mutableListOf<HaPlannedAction>()
        collectAllControllableLightsAndRoomSwitches(liveEntities).forEach { id ->
            actions.add(buildToggleAction(id, turnOn = false, liveEntities = liveEntities))
        }
        actions.add(
            HaPlannedAction(
                domain = "lock",
                service = "lock",
                entityId = YamanHomeRegistry.LOCK_CELIK_KAPI,
                friendlyName = "Çelik Kapı"
            )
        )
        val warnings = mutableListOf<String>()
        if (liveEntities[YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN]?.isActive == true) {
            warnings.add("çelik kapı açık")
        }
        if (liveEntities[YamanHomeRegistry.BINARY_WASHER_STATUS]?.isActive == true) {
            warnings.add("çamaşır makinesi çalışıyor")
        }
        if (liveEntities[YamanHomeRegistry.BINARY_DRYER_STATUS]?.isActive == true) {
            warnings.add("kurutma çalışıyor")
        }
        val reply = if (warnings.isEmpty()) {
            "Dışarıda modu aktif, kapı kilitlendi."
        } else {
            "Işıklar kapandı, kapı kilitlendi. Uyarı: ${warnings.joinToString(" ve ")}."
        }
        return LocalCommandResult.ExecuteActions(
            actions = actions,
            spokenReply = reply,
            summaryTitle = "Dışarıda Modu Aktif"
        )
    }

    private fun buildMovieMode(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val actions = mutableListOf<HaPlannedAction>()
        actions.add(
            HaPlannedAction(
                domain = "switch",
                service = "turn_off",
                entityId = "switch.salon",
                friendlyName = liveEntities["switch.salon"]?.friendlyName ?: "Salon Ana Işık"
            )
        )
        // Find any salon ambient light entity dynamically
        val salonAmbientLights = liveEntities.values.filter {
            it.domain == "light" && (
                normalizeTr(it.friendlyName).contains("salon") ||
                    normalizeTr(it.friendlyName).contains("ambiyans") ||
                    normalizeTr(it.friendlyName).contains("led") ||
                    it.entityId.contains("salon", ignoreCase = true)
                )
        }
        salonAmbientLights.forEach { light ->
            actions.add(
                HaPlannedAction(
                    domain = "light",
                    service = "turn_on",
                    entityId = light.entityId,
                    friendlyName = light.friendlyName,
                    brightnessPct = 30,
                    colorTempKelvin = 2700
                )
            )
        }
        return LocalCommandResult.ExecuteActions(
            actions = actions,
            spokenReply = "Film modu açıldı.",
            summaryTitle = "Film Modu Aktif"
        )
    }

    private fun buildHomeSummary(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        if (liveEntities.isEmpty()) {
            return LocalCommandResult.DirectStatusAnswer(
                spokenReply = "Home Assistant bağlı değil, özet alınamadı.",
                summaryTitle = "Home Assistant Bağlı Değil"
            )
        }
        val peopleHome = getPeopleHome(liveEntities)
        val lockState = liveEntities[YamanHomeRegistry.LOCK_CELIK_KAPI]?.state
        val doorOpen = liveEntities[YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN]?.isActive == true
        val doorText = when {
            doorOpen -> "çelik kapı açık"
            lockState.equals("locked", ignoreCase = true) -> "çelik kapı kilitli"
            lockState.equals("unlocked", ignoreCase = true) -> "çelik kapı kilitsiz"
            else -> "kapı durumu bilinmiyor"
        }

        val openLightsCount = collectAllControllableLightsAndRoomSwitches(liveEntities)
            .count { id -> liveEntities[id]?.isActive == true }

        val appliances = mutableListOf<String>()
        if (liveEntities[YamanHomeRegistry.BINARY_WASHER_STATUS]?.isActive == true) {
            val rem = liveEntities[YamanHomeRegistry.SENSOR_WASHER_REMAINING]?.state
            appliances.add(if (!rem.isNullOrBlank()) "çamaşır ($rem)" else "çamaşır")
        }
        if (liveEntities[YamanHomeRegistry.BINARY_DRYER_STATUS]?.isActive == true) {
            val rem = liveEntities[YamanHomeRegistry.SENSOR_DRYER_REMAINING]?.state
            appliances.add(if (!rem.isNullOrBlank()) "kurutma ($rem)" else "kurutma")
        }

        val sentence1 = "Evde ${peopleHome.size} kişi var ve $doorText."
        val sentence2 = if (appliances.isEmpty()) {
            "$openLightsCount ışık açık, çalışan makine yok."
        } else {
            "$openLightsCount ışık açık, çalışan: ${appliances.joinToString(", ")}."
        }
        return LocalCommandResult.DirectStatusAnswer(
            spokenReply = "$sentence1 $sentence2",
            summaryTitle = "Ev Özeti"
        )
    }

    private fun answerWasherStatus(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val status = liveEntities[YamanHomeRegistry.BINARY_WASHER_STATUS]
        val remaining = liveEntities[YamanHomeRegistry.SENSOR_WASHER_REMAINING]
        val program = liveEntities[YamanHomeRegistry.SENSOR_WASHER_PROGRAM]
        if (status == null && remaining == null) {
            return LocalCommandResult.DirectStatusAnswer(
                spokenReply = "Çamaşır makinesi verisi henüz alınmadı.",
                summaryTitle = "Çamaşır Makinesi"
            )
        }
        val isRunning = status?.isActive == true
        val reply = if (!isRunning) {
            "Çamaşır makinesi çalışmıyor."
        } else {
            val remText = formatRemainingTime(remaining?.state)
            val prog = program?.state?.takeIf { it.isNotBlank() && !it.equals("unknown", true) && !it.equals("unavailable", true) }
            if (prog != null) "Çamaşır ($prog) $remText sonra bitecek."
            else "Çamaşır $remText sonra bitecek."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Çamaşır Makinesi")
    }

    private fun answerDryerStatus(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val status = liveEntities[YamanHomeRegistry.BINARY_DRYER_STATUS]
        val remaining = liveEntities[YamanHomeRegistry.SENSOR_DRYER_REMAINING]
        if (status == null && remaining == null) {
            return LocalCommandResult.DirectStatusAnswer(
                spokenReply = "Kurutma makinesi verisi henüz alınmadı.",
                summaryTitle = "Kurutma Makinesi"
            )
        }
        val isRunning = status?.isActive == true
        val reply = if (!isRunning) {
            "Kurutma makinesi çalışmıyor."
        } else {
            "Kurutma ${formatRemainingTime(remaining?.state)} sonra bitecek."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Kurutma Makinesi")
    }

    private fun answerPeopleHome(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val people = getPeopleHome(liveEntities)
        val reply = when {
            liveEntities.isEmpty() -> "Home Assistant bağlı değil."
            people.isEmpty() -> "Şu an evde kimse görünmüyor."
            else -> "Evde ${people.size} kişi var: ${people.joinToString(", ") { it.friendlyName }}."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Evde Kim Var")
    }

    private fun answerPowerUsage(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val powerSensor = liveEntities.values.firstOrNull { e ->
            e.domain == "sensor" && e.isAvailable && (
                e.deviceClass.equals("power", ignoreCase = true) ||
                    e.unitOfMeasurement.equals("W", ignoreCase = true) ||
                    normalizeTr(e.entityId).contains("watt") ||
                    normalizeTr(e.friendlyName).contains("elektrik") ||
                    normalizeTr(e.friendlyName).contains("guc")
                )
        }
        val reply = if (powerSensor != null) {
            val unit = powerSensor.unitOfMeasurement ?: "watt"
            "Anlık elektrik ${powerSensor.state} $unit."
        } else {
            "Anlık watt sensörü bulunamadı."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Anlık Elektrik")
    }

    private fun answerKeypadBattery(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val bat = liveEntities[YamanHomeRegistry.SENSOR_KEYPAD_BATTERY]
        val reply = if (bat != null && bat.isAvailable) {
            "Keypad pili yüzde ${bat.state}."
        } else {
            "Keypad pil bilgisi okunamadı."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Keypad Pil")
    }

    private fun answerDoorStatus(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val lock = liveEntities[YamanHomeRegistry.LOCK_CELIK_KAPI]
        val openSensor = liveEntities[YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN]
        val reply = when {
            openSensor?.isActive == true -> "Çelik kapı şu an açık!"
            lock?.state.equals("locked", ignoreCase = true) -> "Çelik kapı kapalı ve kilitli."
            lock?.state.equals("unlocked", ignoreCase = true) -> "Çelik kapı kapalı ama kilitsiz."
            else -> "Çelik kapı durumu alınamadı."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Çelik Kapı Durumu")
    }

    private fun answerSystemMonitor(liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val usage = liveEntities[YamanHomeRegistry.SENSOR_CPU_USAGE]
        val temp = liveEntities[YamanHomeRegistry.SENSOR_CPU_TEMP]
        val reply = when {
            usage != null && temp != null -> "İşlemci yüzde ${usage.state}, ${temp.state} derece."
            usage != null -> "İşlemci kullanımı yüzde ${usage.state}."
            temp != null -> "İşlemci sıcaklığı ${temp.state} derece."
            else -> "Sistem sensörleri alınamadı."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Sistem Durumu")
    }

    private fun answerTemperatureQuery(norm: String, liveEntities: Map<String, HaEntity>): LocalCommandResult {
        val roomHint = detectSingleRoom(norm)?.first
        val sensor = liveEntities.values.firstOrNull { e ->
            e.domain == "sensor" && e.isAvailable &&
                (e.deviceClass.equals("temperature", ignoreCase = true) || e.unitOfMeasurement == "°C") &&
                (roomHint == null || normalizeTr(e.friendlyName).contains(roomHint) || e.entityId.contains(roomHint))
        } ?: liveEntities.values.firstOrNull { e ->
            e.domain == "climate" && e.currentTemperature != null
        }

        val reply = when {
            sensor == null -> "Sıcaklık sensörü bulunamadı."
            sensor.domain == "climate" -> "${sensor.friendlyName} ${sensor.currentTemperature} derece."
            else -> "${sensor.friendlyName} ${sensor.state} derece."
        }
        return LocalCommandResult.DirectStatusAnswer(reply, "Sıcaklık")
    }

    private fun getPeopleHome(liveEntities: Map<String, HaEntity>): List<HaEntity> {
        return liveEntities.values.filter { e ->
            e.domain == "person" &&
                e.isActive &&
                YamanHomeRegistry.PERSON_EXCLUDED_KEYWORDS.none { kw ->
                    e.entityId.contains(kw, ignoreCase = true) ||
                        e.friendlyName.contains(kw, ignoreCase = true)
                }
        }
    }

    private fun collectAllControllableLightsAndRoomSwitches(liveEntities: Map<String, HaEntity>): List<String> {
        val result = LinkedHashSet<String>()
        result.addAll(YamanHomeRegistry.ALL_DEFAULT_LIGHT_AND_SWITCH_ENTITIES)
        liveEntities.values.forEach { entity ->
            if (entity.entityId in YamanHomeRegistry.PROTECTED_ENTITIES) return@forEach
            if (entity.domain == "light") {
                result.add(entity.entityId)
            }
        }
        result.removeAll(YamanHomeRegistry.PROTECTED_ENTITIES)
        return result.toList()
    }

    private fun resolveEntitiesForRoom(roomKey: String, liveEntities: Map<String, HaEntity>): List<String> {
        val ids = LinkedHashSet<String>()
        YamanHomeRegistry.ROOM_DEFAULT_ENTITIES[roomKey]?.let { ids.addAll(it) }
        // Dynamically enrich with any live light.* belonging to that room
        val keywords = when (roomKey) {
            "teras" -> listOf("teras", "balkon")
            "yatak odasi" -> listOf("yatak")
            "genc odasi" -> listOf("genc")
            else -> listOf(roomKey)
        }
        liveEntities.values.forEach { e ->
            if (e.entityId in YamanHomeRegistry.PROTECTED_ENTITIES) return@forEach
            if (e.domain == "light") {
                val fn = normalizeTr(e.friendlyName)
                val eid = normalizeTr(e.entityId)
                if (keywords.any { kw -> fn.contains(kw) || eid.contains(kw) }) {
                    ids.add(e.entityId)
                }
            }
        }
        ids.removeAll(YamanHomeRegistry.PROTECTED_ENTITIES)
        return ids.toList()
    }

    private fun detectSingleRoom(norm: String): Pair<String, String>? {
        val roomMatchers = listOf(
            listOf("salon") to ("salon" to "Salon"),
            listOf("ofis", "calisma odasi") to ("ofis" to "Ofis"),
            listOf("mutfak") to ("mutfak" to "Mutfak"),
            listOf("koridor", "antre", "hol") to ("koridor" to "Koridor"),
            listOf("yatak odasi", "yatak") to ("yatak odasi" to "Yatak odası"),
            listOf("genc odasi", "genc", "cocuk odasi") to ("genc odasi" to "Genç odası"),
            listOf("banyo", "depo") to ("banyo" to "Banyo"),
            listOf("teras", "balkon") to ("teras" to "Teras")
        )
        val matched = roomMatchers.filter { (keys, _) -> keys.any { norm.contains(it) } }
        return if (matched.size == 1) matched.first().second else null
    }

    private fun findEntityByFriendlyName(norm: String, liveEntities: Map<String, HaEntity>): HaEntity? {
        return liveEntities.values.firstOrNull { e ->
            e.domain in setOf("light", "switch", "fan", "scene", "script") &&
                normalizeTr(e.friendlyName).length >= 3 &&
                norm.contains(normalizeTr(e.friendlyName))
        }
    }

    private fun buildToggleAction(
        entityId: String,
        turnOn: Boolean,
        liveEntities: Map<String, HaEntity>,
        brightnessPct: Int? = null
    ): HaPlannedAction {
        val domain = entityId.substringBefore('.', "switch")
        val service = if (turnOn) "turn_on" else "turn_off"
        val friendlyName = liveEntities[entityId]?.friendlyName ?: entityId
        return HaPlannedAction(
            domain = domain,
            service = service,
            entityId = entityId,
            friendlyName = friendlyName,
            brightnessPct = if (domain == "light" && turnOn) brightnessPct else null
        )
    }

    private fun isDirectWeatherQuery(norm: String): Boolean {
        // Let complex conversational questions ("ne giysem", "plan yap", "tavsiye") use Tier 2 Gemini (which also gets live MGM data!)
        val isComplexAdvice = norm.contains("giy") || norm.contains("tavsiye") ||
            norm.contains("yuruyus") || norm.contains("piknik") || norm.contains("hafta sonu")
        if (isComplexAdvice) return false

        val mentionsWeather = norm.contains("hava durumu") ||
            norm.contains("hava nasil") ||
            norm.contains("havalar nasil") ||
            norm.contains("hava kac derece") ||
            norm.contains("disarida hava") ||
            norm.contains("disari kac derece") ||
            norm.contains("disarisi kac derece") ||
            norm.contains("yagmur") ||
            norm.contains("yagis") ||
            norm.contains("saganak") ||
            norm.contains("semsiye") ||
            norm.contains("sancaktepe") && (norm.contains("hava") || norm.contains("derece") || norm.contains("sicaklik")) ||
            norm.contains("istanbul") && (norm.contains("hava") || norm.contains("derece")) ||
            norm.contains("yarin hava") ||
            norm.contains("bugun hava") ||
            norm.contains("meteoroloji") ||
            norm.contains("mgm")
        return mentionsWeather && !norm.contains("yap") && !norm.contains("ayarla")
    }

    private fun containsTurnOn(norm: String): Boolean =
        norm.contains(" ac") || norm.startsWith("ac ") || norm.endsWith(" ac") ||
            norm.contains("yak") || norm.contains("calistir")

    private fun containsTurnOff(norm: String): Boolean =
        norm.contains("kapat") || norm.contains("sondur") || norm.contains("durdur")

    private fun extractFirstNumber(norm: String): Double? {
        val raw = numberRegex.find(norm)?.groupValues?.getOrNull(1) ?: return null
        return raw.replace(',', '.').toDoubleOrNull()
    }

    private fun formatRemainingTime(raw: String?): String {
        if (raw.isNullOrBlank() || raw.equals("unknown", true) || raw.equals("unavailable", true)) {
            return "kısa süre"
        }
        val trimmed = raw.trim()
        // Handle HH:MM or MM formats gracefully
        if (trimmed.contains(":")) {
            val parts = trimmed.split(":").mapNotNull { it.toIntOrNull() }
            if (parts.size >= 2) {
                val hours = parts[0]
                val mins = parts[1]
                return when {
                    hours > 0 && mins > 0 -> "$hours saat $mins dakika"
                    hours > 0 -> "$hours saat"
                    else -> "$mins dakika"
                }
            }
        }
        val asNum = trimmed.toIntOrNull()
        return if (asNum != null) "$asNum dakika" else trimmed
    }

    companion object {
        fun normalizeTr(input: String): String {
            return input.lowercase(Locale.forLanguageTag("tr-TR"))
                .replace('ç', 'c')
                .replace('ğ', 'g')
                .replace('ı', 'i')
                .replace('İ', 'i')
                .replace('i', 'i')
                .replace('ö', 'o')
                .replace('ş', 's')
                .replace('ü', 'u')
                .replace(Regex("[^a-z0-9%.,: ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        fun isVoiceConfirmationPositive(raw: String): Boolean {
            val n = normalizeTr(raw)
            return n == "evet" || n.contains("onayla") || n.contains("evet ac") ||
                n == "ac" || n.contains("tamam") || n.contains("dogrula")
        }

        fun isVoiceConfirmationNegative(raw: String): Boolean {
            val n = normalizeTr(raw)
            return n.contains("hayir") || n.contains("iptal") || n.contains("acma") || n.contains("vazgec")
        }
    }
}
