package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Balcony
import androidx.compose.material.icons.rounded.Bathtub
import androidx.compose.material.icons.rounded.Bed
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Chair
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DevicesOther
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Kitchen
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalLaundryService
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Summarize
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.HaConnectionStatus
import com.example.data.HaEntity
import com.example.data.MgmWeatherReport
import com.example.data.SmartRoutine
import com.example.data.UiState
import com.example.data.YamanHomeRegistry
import com.example.ui.theme.JarvisTurquoise
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.SmartHomeUiState
import kotlin.math.roundToInt

@Composable
fun SmartHomePane(
    smartHomeState: SmartHomeUiState,
    routinesState: UiState<List<SmartRoutine>>,
    weatherReport: MgmWeatherReport?,
    onRefresh: () -> Unit,
    onRefreshWeather: () -> Unit,
    onToggleEntity: (HaEntity) -> Unit,
    onToggleRoom: (roomTitle: String, entities: List<HaEntity>, turnOn: Boolean) -> Unit,
    onLockSteelDoor: () -> Unit,
    onRequestSteelDoorUnlock: () -> Unit,
    onSetBrightness: (HaEntity, Int) -> Unit,
    onSetTemperature: (HaEntity, Double) -> Unit,
    onRunCommand: (String) -> Unit,
    onSaveRoutine: (existingId: String?, title: String, prompt: String, category: String, iconKey: String) -> Unit,
    onDeleteRoutine: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var editingRoutine by remember { mutableStateOf<SmartRoutine?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedRoomKey by rememberSaveable { mutableStateOf("all") }

    val routines = (routinesState as? UiState.Success)?.data.orEmpty()
    val entitiesById = remember(smartHomeState.entities) {
        smartHomeState.entities.associateBy { it.entityId }
    }
    val allRooms = remember(smartHomeState.entities) {
        YamanHomeRegistry.buildHomeRooms(smartHomeState.entities)
    }
    val visibleRooms = remember(allRooms, selectedRoomKey) {
        if (selectedRoomKey == "all") allRooms else allRooms.filter { it.key == selectedRoomKey }
    }
    val isConnected = smartHomeState.connectionStatus is HaConnectionStatus.Connected

    Column(modifier = modifier.fillMaxSize()) {
        // Header bar with WebSocket route & latency indicator
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Yaman Akıllı Ev",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val subtitle = when (val st = smartHomeState.connectionStatus) {
                        is HaConnectionStatus.Connected ->
                            "${st.route.label} • ${st.latencyMs} ms • ${allRooms.size} oda"
                        HaConnectionStatus.Connecting -> "Sunucuya bağlanıyor..."
                        is HaConnectionStatus.Error -> "Çevrimdışı • ${allRooms.size} oda hazır"
                        HaConnectionStatus.Disconnected -> "${allRooms.size} oda • Cihazlar hazır"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = when (smartHomeState.connectionStatus) {
                            is HaConnectionStatus.Connected -> SuccessEmerald
                            is HaConnectionStatus.Error -> WarmAmber
                            else -> JarvisTurquoiseBright
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("add_routine_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Yeni akıllı ev rutini ekle",
                            tint = JarvisTurquoise,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        enabled = !smartHomeState.isRefreshing,
                        modifier = Modifier.testTag("refresh_ha_button")
                    ) {
                        if (smartHomeState.isRefreshing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = JarvisTurquoise
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Cihaz durumlarını yenile",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Live MGM İstanbul / Sancaktepe Weather Card
            item(key = "mgm_weather_card") {
                MgmWeatherCard(
                    report = weatherReport,
                    onRefresh = onRefreshWeather,
                    onAskWeather = { onRunCommand("Hava nasıl?") }
                )
            }

            // 2. Preset Home Modes (Gece Modu, Evden Çıkıyorum, Film Modu, Ev Özeti)
            item(key = "preset_home_modes") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Hazır Ev Modları (Anlık 0 ms)",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTurquoiseBright
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PresetModeTile(
                            title = "Gece Modu",
                            subtitle = "Işıklar kapalı • Kapı kilitli",
                            icon = Icons.Rounded.Nightlight,
                            accent = JarvisTurquoise,
                            onClick = { onRunCommand("Gece modu") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_night")
                        )
                        PresetModeTile(
                            title = "Evden Çıkıyorum",
                            subtitle = "Kilitle + makine uyarısı",
                            icon = Icons.Rounded.DirectionsWalk,
                            accent = WarmAmber,
                            onClick = { onRunCommand("Evden çıkıyorum") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_away")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        PresetModeTile(
                            title = "Film Modu",
                            subtitle = "Salon kapalı • %30 sıcak",
                            icon = Icons.Rounded.Movie,
                            accent = Color(0xFF38BDF8),
                            onClick = { onRunCommand("Film modu") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_movie")
                        )
                        PresetModeTile(
                            title = "Ev Özeti",
                            subtitle = "Kişi, kapı, ışık & makine",
                            icon = Icons.Rounded.Summarize,
                            accent = SuccessEmerald,
                            onClick = { onRunCommand("Ev özeti") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("mode_summary")
                        )
                    }
                }
            }

            // 3. Critical Security: Steel Door Lock Card (Instant Lock + Guarded Unlock)
            item(key = "steel_door_security_card") {
                val lockEntity = entitiesById[YamanHomeRegistry.LOCK_CELIK_KAPI]
                val openSensor = entitiesById[YamanHomeRegistry.SENSOR_CELIK_KAPI_OPEN]
                val keypadBat = entitiesById[YamanHomeRegistry.SENSOR_KEYPAD_BATTERY]
                SteelDoorCard(
                    lockEntity = lockEntity,
                    doorOpen = openSensor?.isActive == true,
                    keypadBattery = keypadBat?.state,
                    isConnected = isConnected,
                    onLockNow = onLockSteelDoor,
                    onRequestUnlock = onRequestSteelDoorUnlock
                )
            }

            // 4. Appliances, People Home & System Telemetry Strip (when live entities exist)
            if (smartHomeState.entities.isNotEmpty()) {
                item(key = "home_telemetry_strip") {
                    HomeTelemetryStrip(
                        entitiesById = entitiesById,
                        allEntities = smartHomeState.entities,
                        onRunCommand = onRunCommand
                    )
                }
            }

            // 5. Home Rooms & Room Devices Section
            item(key = "rooms_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Evin Odaları ve Cihazları",
                            style = MaterialTheme.typography.titleMedium,
                            color = JarvisTurquoiseBright
                        )
                        val activeTotal = allRooms.sumOf { room ->
                            room.entities.count { (it.domain == "light" || it.domain == "switch") && it.isActive }
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (activeTotal > 0) WarmAmber.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Text(
                                text = if (activeTotal > 0) "$activeTotal cihaz açık" else "${allRooms.size} oda",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeTotal > 0) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item(key = "room_chip_all") {
                            FilterChip(
                                selected = selectedRoomKey == "all",
                                onClick = { selectedRoomKey = "all" },
                                label = { Text("Tüm Odalar (${allRooms.size})") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = JarvisTurquoiseBright
                                ),
                                modifier = Modifier.testTag("room_filter_all")
                            )
                        }
                        items(allRooms, key = { "room_chip_${it.key}" }) { room ->
                            val activeCount = room.entities.count {
                                (it.domain == "light" || it.domain == "switch") && it.isActive
                            }
                            FilterChip(
                                selected = selectedRoomKey == room.key,
                                onClick = { selectedRoomKey = room.key },
                                leadingIcon = {
                                    Icon(
                                        imageVector = roomIcon(room.iconKey),
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        if (activeCount > 0) "${room.title} ($activeCount)" else room.title
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = JarvisTurquoiseBright
                                ),
                                modifier = Modifier.testTag("room_filter_${room.key}")
                            )
                        }
                    }
                }
            }

            items(visibleRooms, key = { "room_card_${it.key}" }) { room ->
                HomeRoomCard(
                    room = room,
                    isConnected = isConnected,
                    busyEntityIds = smartHomeState.busyEntityIds,
                    onToggleEntity = onToggleEntity,
                    onToggleRoom = { turnOn -> onToggleRoom(room.title, room.entities, turnOn) },
                    onSetBrightness = onSetBrightness,
                    onSetTemperature = onSetTemperature
                )
            }

            // 6. Synced Smart Home Routines Section
            item(key = "routines_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Özel Rutinler (Bulut Senkron)",
                        style = MaterialTheme.typography.titleMedium,
                        color = JarvisTurquoiseBright
                    )
                    TextButton(
                        onClick = { showCreateDialog = true },
                        modifier = Modifier.testTag("add_routine_text_button")
                    ) {
                        Text("+ Yeni Rutin", color = JarvisTurquoise)
                    }
                }
            }

            if (routines.isEmpty()) {
                item(key = "routines_empty") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Henüz kayıtlı rutin yok. Işık açma veya sıcaklık ayarlama için özel hızlı komutlar ekleyebilirsiniz.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(routines, key = { "routine_${it.id}" }) { routine ->
                    RoutineCard(
                        routine = routine,
                        onRun = { onRunCommand(routine.prompt) },
                        onEdit = { editingRoutine = routine },
                        onDelete = { onDeleteRoutine(routine.id) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showCreateDialog || editingRoutine != null) {
        RoutineEditorDialog(
            initial = editingRoutine,
            onDismiss = {
                showCreateDialog = false
                editingRoutine = null
            },
            onSave = { title, prompt, category, iconKey ->
                onSaveRoutine(editingRoutine?.id, title, prompt, category, iconKey)
                showCreateDialog = false
                editingRoutine = null
            }
        )
    }
}

@Composable
private fun HomeRoomCard(
    room: YamanHomeRegistry.HomeRoomGroup,
    isConnected: Boolean,
    busyEntityIds: Set<String>,
    onToggleEntity: (HaEntity) -> Unit,
    onToggleRoom: (turnOn: Boolean) -> Unit,
    onSetBrightness: (HaEntity, Int) -> Unit,
    onSetTemperature: (HaEntity, Double) -> Unit
) {
    val controllable = room.entities.filter {
        (it.domain == "light" || it.domain == "switch") && it.entityId !in YamanHomeRegistry.PROTECTED_ENTITIES
    }
    val activeControllableCount = controllable.count { it.isActive }
    val anyActive = activeControllableCount > 0
    val accent = when {
        anyActive -> WarmAmber
        room.key == "guvenlik" -> SuccessEmerald
        else -> JarvisTurquoise
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (anyActive) WarmAmber.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("room_section_${room.key}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Room Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = roomIcon(room.iconKey),
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = room.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    val statusSubtitle = when {
                        !isConnected -> "${room.entities.size} cihaz • Çevrimdışı"
                        controllable.isNotEmpty() && anyActive -> "$activeControllableCount / ${controllable.size} açık"
                        controllable.isNotEmpty() -> "${room.entities.size} cihaz • Tümü kapalı"
                        else -> "${room.entities.size} cihaz • Canlı"
                    }
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (anyActive) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (room.hasMasterSwitch) {
                    Surface(
                        onClick = { onToggleRoom(!anyActive) },
                        enabled = isConnected,
                        shape = RoundedCornerShape(50),
                        color = if (anyActive) {
                            WarmAmber.copy(alpha = 0.18f)
                        } else {
                            JarvisTurquoise.copy(alpha = 0.14f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (anyActive) WarmAmber.copy(alpha = 0.55f) else JarvisTurquoise.copy(alpha = 0.40f)
                        ),
                        modifier = Modifier.testTag("room_master_${room.key}")
                    ) {
                        Text(
                            text = if (anyActive) "Odayı Kapat" else "Odayı Aç",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (anyActive) WarmAmber else JarvisTurquoiseBright,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Devices inside the room
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                room.entities.forEach { entity ->
                    val isBusy = entity.entityId in busyEntityIds
                    when (entity.domain) {
                        "light" -> RoomLightDeviceRow(
                            entity = entity,
                            isConnected = isConnected,
                            isBusy = isBusy,
                            onToggle = { onToggleEntity(entity) },
                            onSetBrightness = { pct -> onSetBrightness(entity, pct) }
                        )
                        "climate" -> RoomClimateDeviceRow(
                            entity = entity,
                            isConnected = isConnected,
                            isBusy = isBusy,
                            onSetTemperature = { temp -> onSetTemperature(entity, temp) }
                        )
                        "sensor", "binary_sensor", "person" -> RoomSensorDeviceRow(
                            entity = entity,
                            isConnected = isConnected
                        )
                        else -> RoomSwitchOrLockRow(
                            entity = entity,
                            isConnected = isConnected,
                            isBusy = isBusy,
                            onToggle = { onToggleEntity(entity) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoomLightDeviceRow(
    entity: HaEntity,
    isConnected: Boolean,
    isBusy: Boolean,
    onToggle: () -> Unit,
    onSetBrightness: (Int) -> Unit
) {
    var sliderVal by remember(entity.brightnessPct, entity.isActive) {
        mutableFloatStateOf((entity.brightnessPct ?: if (entity.isActive) 80 else 0).toFloat())
    }
    val accent = if (entity.isActive) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (entity.isActive) WarmAmber.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entity_${entity.entityId}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lightbulb,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.friendlyName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (!isConnected) "${entity.entityId} • Çevrimdışı" else if (entity.isActive) "Açık" else "Kapalı",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = WarmAmber)
                } else {
                    Switch(
                        checked = entity.isActive,
                        enabled = isConnected,
                        onCheckedChange = { onToggle() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF281600),
                            checkedTrackColor = WarmAmber
                        )
                    )
                }
            }
            if (isConnected && entity.isActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "%${sliderVal.roundToInt()}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmAmber,
                        modifier = Modifier.width(34.dp)
                    )
                    Slider(
                        value = sliderVal,
                        onValueChange = { sliderVal = it },
                        onValueChangeFinished = { onSetBrightness(sliderVal.roundToInt()) },
                        valueRange = 5f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = WarmAmber,
                            activeTrackColor = WarmAmber
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun RoomSwitchOrLockRow(
    entity: HaEntity,
    isConnected: Boolean,
    isBusy: Boolean,
    onToggle: () -> Unit
) {
    val isProtected = entity.entityId in YamanHomeRegistry.PROTECTED_ENTITIES
    val isLock = entity.domain == "lock"
    val isTrigger = entity.domain == "scene" || entity.domain == "script"
    val icon = when {
        isLock -> if (entity.isActive) Icons.Rounded.Lock else Icons.Rounded.LockOpen
        isTrigger -> Icons.Rounded.PlayArrow
        else -> Icons.Rounded.PowerSettingsNew
    }
    val statusText = when {
        !isConnected -> "Çevrimdışı"
        isLock && entity.isActive -> "Kilitli"
        isLock -> "Kilitsiz"
        entity.isActive -> "Açık"
        else -> "Kapalı"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            1.dp,
            if (entity.isActive) JarvisTurquoise.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entity_${entity.entityId}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (entity.isActive) JarvisTurquoise else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.friendlyName + if (isProtected) " • Korunan" else "",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "${entity.entityId} • $statusText",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isProtected) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (isBusy) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = JarvisTurquoise)
            } else if (isTrigger) {
                OutlinedButton(
                    onClick = onToggle,
                    enabled = isConnected,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Çalıştır")
                }
            } else {
                Switch(
                    checked = entity.isActive,
                    enabled = isConnected,
                    onCheckedChange = { onToggle() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF002026),
                        checkedTrackColor = JarvisTurquoise
                    )
                )
            }
        }
    }
}

@Composable
private fun RoomClimateDeviceRow(
    entity: HaEntity,
    isConnected: Boolean,
    isBusy: Boolean,
    onSetTemperature: (Double) -> Unit
) {
    val target = entity.targetTemperature ?: 22.0
    val currentStr = entity.currentTemperature?.let { "${"%.1f".format(it)}°C" } ?: "--"
    val targetStr = "${"%.1f".format(target).removeSuffix(".0")}°C"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("entity_${entity.entityId}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Thermostat,
                    contentDescription = null,
                    tint = JarvisTurquoise,
                    modifier = Modifier.size(22.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entity.friendlyName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Ortam: $currentStr • Mod: ${entity.state}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isBusy) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = JarvisTurquoise)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilledTonalIconButton(
                    onClick = { onSetTemperature(target - 0.5) },
                    enabled = isConnected && !isBusy && target > entity.minTemp,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = JarvisTurquoiseBright
                    ),
                    modifier = Modifier.testTag("temp_down_${entity.entityId}")
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Sıcaklığı düşür", modifier = Modifier.size(20.dp))
                }
                Text(
                    text = targetStr,
                    style = MaterialTheme.typography.titleLarge,
                    color = JarvisTurquoiseBright,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalIconButton(
                    onClick = { onSetTemperature(target + 0.5) },
                    enabled = isConnected && !isBusy && target < entity.maxTemp,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = WarmAmber
                    ),
                    modifier = Modifier.testTag("temp_up_${entity.entityId}")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Sıcaklığı artır", modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

@Composable
private fun RoomSensorDeviceRow(
    entity: HaEntity,
    isConnected: Boolean
) {
    val icon = when (entity.domain) {
        "person" -> Icons.Rounded.Person
        else -> Icons.Rounded.Sensors
    }
    val displayVal = when {
        !isConnected && entity.state == "offline" -> "Çevrimdışı"
        entity.domain == "person" && entity.isActive -> "Evde"
        entity.domain == "person" -> "Dışarıda"
        entity.domain == "binary_sensor" && entity.isActive -> "Aktif / Açık"
        entity.domain == "binary_sensor" -> "Kapalı"
        else -> "${entity.state}${entity.unitOfMeasurement.orEmpty()}"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (entity.isActive) JarvisTurquoise else SuccessEmerald,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entity.friendlyName,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = entity.entityId,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = displayVal,
                style = MaterialTheme.typography.labelLarge,
                color = if (entity.isActive) WarmAmber else JarvisTurquoiseBright,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun MgmWeatherCard(
    report: MgmWeatherReport?,
    onRefresh: () -> Unit,
    onAskWeather: () -> Unit
) {
    Surface(
        onClick = onAskWeather,
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mgm_weather_card")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = WarmAmber.copy(alpha = 0.16f),
                modifier = Modifier.size(48.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = WarmAmber,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = report?.locationLabel ?: "İstanbul, Sancaktepe",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                if (report != null) {
                    val tempStr = report.currentTempC?.roundToInt()?.let { "$it°C" } ?: "--°C"
                    val today = report.dailyForecasts.firstOrNull()
                    val minMax = if (today?.minTempC != null && today.maxTempC != null) {
                        " • ${today.minTempC}° / ${today.maxTempC}°"
                    } else ""
                    val humStr = report.humidityPct?.let { " • Nem %$it" } ?: ""
                    Text(
                        text = "$tempStr • ${report.conditionText}$minMax$humStr",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmAmber,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                } else {
                    Text(
                        text = "MGM canlı verisi yükleniyor...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("refresh_mgm_card_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "MGM hava durumunu güncelle",
                    tint = JarvisTurquoise,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun PresetModeTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.30f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SteelDoorCard(
    lockEntity: HaEntity?,
    doorOpen: Boolean,
    keypadBattery: String?,
    isConnected: Boolean,
    onLockNow: () -> Unit,
    onRequestUnlock: () -> Unit
) {
    val isLocked = lockEntity?.state.equals("locked", ignoreCase = true)
    val accent = when {
        doorOpen -> MaterialTheme.colorScheme.error
        isLocked -> SuccessEmerald
        else -> WarmAmber
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.42f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("steel_door_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = accent.copy(alpha = 0.16f),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Çelik Kapı Güvenliği",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val stateLabel = when {
                        doorOpen -> "Dikkat: Kapı AÇIK!"
                        isLocked -> "Kapalı ve Kilitli"
                        lockEntity != null -> "Kapalı • Kilitsiz"
                        else -> "lock.lock_ultra_02"
                    }
                    val batLabel = keypadBattery?.takeIf { it.isNotBlank() && it != "unknown" }
                        ?.let { " • Keypad Pil %$it" } ?: ""
                    Text(
                        text = "$stateLabel$batLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = accent
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onLockNow,
                    enabled = isConnected,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JarvisTurquoise,
                        contentColor = Color(0xFF002026)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("lock_door_now_btn")
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Kilitle", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRequestUnlock,
                    enabled = isConnected,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("unlock_door_guarded_btn")
                ) {
                    Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Onaylı Aç")
                }
            }
        }
    }
}

@Composable
private fun HomeTelemetryStrip(
    entitiesById: Map<String, HaEntity>,
    allEntities: List<HaEntity>,
    onRunCommand: (String) -> Unit
) {
    val peopleHome = allEntities.count { e ->
        e.domain == "person" && e.isActive &&
            YamanHomeRegistry.PERSON_EXCLUDED_KEYWORDS.none { kw ->
                e.entityId.contains(kw, true) || e.friendlyName.contains(kw, true)
            }
    }
    val washerRunning = entitiesById[YamanHomeRegistry.BINARY_WASHER_STATUS]?.isActive == true
    val washerRem = entitiesById[YamanHomeRegistry.SENSOR_WASHER_REMAINING]?.state
    val dryerRunning = entitiesById[YamanHomeRegistry.BINARY_DRYER_STATUS]?.isActive == true
    val dryerRem = entitiesById[YamanHomeRegistry.SENSOR_DRYER_REMAINING]?.state
    val cpuUsage = entitiesById[YamanHomeRegistry.SENSOR_CPU_USAGE]?.state
    val cpuTemp = entitiesById[YamanHomeRegistry.SENSOR_CPU_TEMP]?.state

    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            TelemetryPill(
                label = "Evde $peopleHome kişi",
                accent = JarvisTurquoise,
                onClick = { onRunCommand("Evde kim var") }
            )
        }
        item {
            TelemetryPill(
                label = if (washerRunning) "Çamaşır: ${washerRem ?: "Çalışıyor"}" else "Çamaşır: Kapalı",
                accent = if (washerRunning) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onRunCommand("Çamaşır kaç dakika kaldı") }
            )
        }
        item {
            TelemetryPill(
                label = if (dryerRunning) "Kurutma: ${dryerRem ?: "Çalışıyor"}" else "Kurutma: Kapalı",
                accent = if (dryerRunning) WarmAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                onClick = { onRunCommand("Kurutma kaç dakika kaldı") }
            )
        }
        if (!cpuUsage.isNullOrBlank() || !cpuTemp.isNullOrBlank()) {
            item {
                TelemetryPill(
                    label = "CPU %${cpuUsage ?: "-"} • ${cpuTemp ?: "-"}°C",
                    accent = SuccessEmerald,
                    onClick = { onRunCommand("Sistem durumu") }
                )
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun RoutineCard(
    routine: SmartRoutine,
    onRun: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = when (routine.category) {
        "lighting" -> WarmAmber
        "climate" -> JarvisTurquoise
        "scene" -> SuccessEmerald
        else -> JarvisTurquoiseBright
    }

    Surface(
        onClick = onRun,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("routine_card_${routine.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = accent.copy(alpha = 0.16f),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = routineIcon(routine.iconKey),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = routine.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = routine.prompt,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onEdit) {
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Rutini düzenle",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Rutini sil",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun RoutineEditorDialog(
    initial: SmartRoutine?,
    onDismiss: () -> Unit,
    onSave: (title: String, prompt: String, category: String, iconKey: String) -> Unit
) {
    var title by remember(initial) { mutableStateOf(initial?.title.orEmpty()) }
    var prompt by remember(initial) { mutableStateOf(initial?.prompt.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "lighting") }

    val iconForCategory = when (category) {
        "lighting" -> "light"
        "climate" -> "thermostat"
        "scene" -> "home"
        else -> "spark"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (initial == null) "Yeni Akıllı Ev Rutini" else "Rutini Düzenle")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= 80) title = it },
                    label = { Text("Başlık (ör. Sinema Modu)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("routine_title_input")
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { if (it.length <= 500) prompt = it },
                    label = { Text("Sesli / Metin Komut") },
                    placeholder = { Text("Ör. Salon ışığını açıp mutfağı kapat") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("routine_prompt_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val cats = listOf(
                        "lighting" to "Işık",
                        "climate" to "İklim",
                        "scene" to "Sahne",
                        "assistant" to "Asistan"
                    )
                    items(cats, key = { it.first }) { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim(), prompt.trim(), category, iconForCategory) },
                enabled = title.isNotBlank() && prompt.isNotBlank(),
                modifier = Modifier.testTag("save_routine_confirm")
            ) {
                Text("Kaydet")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("İptal")
            }
        }
    )
}

private fun roomIcon(iconKey: String): ImageVector = when (iconKey) {
    "living" -> Icons.Rounded.Weekend
    "kitchen" -> Icons.Rounded.Kitchen
    "office" -> Icons.Rounded.Computer
    "hallway" -> Icons.Rounded.DoorFront
    "bedroom" -> Icons.Rounded.Bed
    "youth" -> Icons.Rounded.Chair
    "bathroom" -> Icons.Rounded.Bathtub
    "balcony" -> Icons.Rounded.Balcony
    "security" -> Icons.Rounded.Shield
    "appliances" -> Icons.Rounded.LocalLaundryService
    "system" -> Icons.Rounded.Memory
    else -> Icons.Rounded.DevicesOther
}

private fun routineIcon(iconKey: String): ImageVector = when (iconKey) {
    "light" -> Icons.Rounded.Lightbulb
    "thermostat" -> Icons.Rounded.Thermostat
    "night" -> Icons.Rounded.Nightlight
    "home" -> Icons.Rounded.Home
    "bolt" -> Icons.Rounded.Bolt
    else -> Icons.Rounded.AutoAwesome
}
