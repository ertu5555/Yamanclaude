package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.Assistant
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.assist.AssistActivity
import com.example.assist.YamanWakeWordService
import com.example.data.HaConnectionConfig
import com.example.data.HaConnectionStatus
import com.example.data.MgmWeatherReport
import com.example.data.YamanAiModel
import com.example.ui.components.JarvisOrbMode
import com.example.ui.components.JarvisOrbPalette
import com.example.ui.components.JarvisVoiceOrb
import com.example.ui.theme.JarvisTurquoise
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarmAmber
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsPane(
    userEmail: String?,
    userDisplayName: String?,
    config: HaConnectionConfig,
    haStatus: HaConnectionStatus,
    weatherReport: MgmWeatherReport?,
    isWakeWordRunning: Boolean,
    onToggleWakeWord: (Boolean) -> Unit,
    onSelectModel: (String) -> Unit,
    onSelectOrbColor: (String) -> Unit,
    onSaveAndTestHa: (localUrl: String, remoteUrl: String, token: String) -> Unit,
    onDisconnectHa: () -> Unit,
    onSetTtsEnabled: (Boolean) -> Unit,
    onSetTtsSpeechRate: (Float) -> Unit,
    onSetFollowUpSeconds: (Int) -> Unit,
    onSetPersona: (String) -> Unit,
    onRefreshWeather: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var localUrlInput by remember(config.localUrl) { mutableStateOf(config.localUrl) }
    var remoteUrlInput by remember(config.remoteUrl) { mutableStateOf(config.remoteUrl) }
    var tokenInput by remember(config.accessToken) { mutableStateOf(config.accessToken) }
    var showToken by remember { mutableStateOf(false) }

    var speechRateSlider by remember(config.ttsSpeechRate) { mutableFloatStateOf(config.ttsSpeechRate) }
    var followUpSlider by remember(config.followUpSeconds) { mutableFloatStateOf(config.followUpSeconds.toFloat()) }

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return pm?.isIgnoringBatteryOptimizations(context.packageName) ?: true
    }
    var isBatteryUnrestricted by remember { mutableStateOf(isIgnoringBatteryOptimizations()) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
                isBatteryUnrestricted = isIgnoringBatteryOptimizations()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val wakePermissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val micGranted = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (micGranted) {
            YamanWakeWordService.start(context)
            onToggleWakeWord(true)
        } else {
            onToggleWakeWord(false)
        }
    }

    val handleWakeSwitch: (Boolean) -> Unit = { desired ->
        if (desired) {
            val needed = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                needed += Manifest.permission.RECORD_AUDIO
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                needed += Manifest.permission.POST_NOTIFICATIONS
            }
            if (needed.isEmpty()) {
                YamanWakeWordService.start(context)
                onToggleWakeWord(true)
            } else {
                wakePermissionsLauncher.launch(needed.toTypedArray())
            }
        } else {
            YamanWakeWordService.stop(context)
            onToggleWakeWord(false)
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize()
    ) {
        // 0. JARVIS Lock-Screen "Yaman" Wake Word + Display Over All Apps + Google Search Card
        item(key = "jarvis_wake_overlay_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.2.dp, JarvisTurquoise.copy(alpha = 0.55f)),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Hearing,
                            contentDescription = null,
                            tint = JarvisTurquoiseBright,
                            modifier = Modifier.size(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "JARVIS Modu: 'Yaman' & Ekran Üstü",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Kilit ekranında 'Yaman' deyince belirir, 'Evet efendim' deyip dinler ve konuşma bitince kaybolur.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Wake-Word Toggle Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "'Yaman' Sessiz Uyanma (Arka Plan & Kilit)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isWakeWordRunning) {
                                    "Aktif — uyarı sesi çıkarmadan arka planda sessizce dinliyor"
                                } else {
                                    "Kapalı — açınca uygulama kapalı ve kilitliyken bile sessizce dinler"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isWakeWordRunning) SuccessEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.wakeWordEnabled || isWakeWordRunning,
                            onCheckedChange = handleWakeSwitch,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF002026),
                                checkedTrackColor = JarvisTurquoise
                            ),
                            modifier = Modifier.testTag("settings_wake_word_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // Display Over Other Apps Permission Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Layers,
                            contentDescription = null,
                            tint = if (canDrawOverlays) SuccessEmerald else WarmAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Tüm Uygulamaların Üzerinde Çalışma",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (canDrawOverlays) {
                                    "İzin verildi — Yaman her uygulamanın ve kilit ekranının üzerinde açılır"
                                } else {
                                    "Diğer uygulamaların ve kilit ekranının üstünde açılması için izin gerekli"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (canDrawOverlays) SuccessEmerald else WarmAmber
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val overlayIntent = Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    Uri.parse("package:${context.packageName}")
                                ).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(overlayIntent) }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("grant_overlay_permission_button")
                        ) {
                            Icon(
                                imageVector = if (canDrawOverlays) Icons.Rounded.CheckCircle else Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = if (canDrawOverlays) SuccessEmerald else WarmAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (canDrawOverlays) "İzin Aktif" else "İzni Aç",
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val testIntent = Intent(context, AssistActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    putExtra(AssistActivity.EXTRA_TRIGGER_SOURCE, "settings_test")
                                    putExtra(AssistActivity.EXTRA_WAKE_GREETING, true)
                                }
                                context.startActivity(testIntent)
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisTurquoise,
                                contentColor = Color(0xFF002026)
                            ),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("test_jarvis_overlay_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Yaman'ı Çağır",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Battery Optimization Exemption Row — without this most phones (Xiaomi,
                    // Samsung, Huawei, Oppo...) silently kill the mic service a few minutes
                    // after the screen locks, which is why "Yaman" stops responding.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BatteryAlert,
                            contentDescription = null,
                            tint = if (isBatteryUnrestricted) SuccessEmerald else WarmAmber,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pil Optimizasyonundan Muaf Tut",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isBatteryUnrestricted) {
                                    "İzin verildi — telefon kilitliyken sistem servisi kapatmaz"
                                } else {
                                    "Kapalı — bazı telefonlar kilit ekranında dinleme servisini birkaç dakika içinde kapatır"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isBatteryUnrestricted) SuccessEmerald else WarmAmber
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val batteryIntent = Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:${context.packageName}")
                                ).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                val launched = runCatching { context.startActivity(batteryIntent) }.isSuccess
                                if (!launched) {
                                    val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    }
                                    runCatching { context.startActivity(fallback) }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_battery_exemption_button")
                        ) {
                            Icon(
                                imageVector = if (isBatteryUnrestricted) Icons.Rounded.CheckCircle else Icons.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = if (isBatteryUnrestricted) SuccessEmerald else WarmAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isBatteryUnrestricted) "Pil İzni Aktif" else "Pil Kısıtlamasını Kaldır",
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Live Google Search Grounding Badge
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = JarvisTurquoise.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.28f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TravelExplore,
                                contentDescription = null,
                                tint = JarvisTurquoiseBright,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Canlı Google Arama aktif: Yaman bilmediği sorularda Google üzerinden araştırıp sesli yanıt verir.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // 0.5 AI Model Selector & JARVIS Orb Color Customizer Card
        item(key = "ai_model_and_orb_color_section") {
            val activePalette = remember(config.orbColorTheme) {
                JarvisOrbPalette.fromKey(config.orbColorTheme)
            }
            val selectedModel = remember(config.selectedModelId) {
                YamanAiModel.fromId(config.selectedModelId)
            }
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, activePalette.primaryGlow.copy(alpha = 0.45f)),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // --- AI Model Selection ---
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Memory,
                            contentDescription = null,
                            tint = activePalette.primaryGlow,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Asistan Yapay Zeka Modeli",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sohbet ve Google Arama için kullanılacak Gemini modelini seçin",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        YamanAiModel.entries.forEach { model ->
                            val isSelected = selectedModel == model
                            Surface(
                                onClick = { onSelectModel(model.modelId) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isSelected) {
                                    activePalette.primaryGlow.copy(alpha = 0.14f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f)
                                },
                                border = BorderStroke(
                                    width = if (isSelected) 1.3.dp else 1.dp,
                                    color = if (isSelected) {
                                        activePalette.primaryGlow.copy(alpha = 0.72f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("model_${model.modelId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { onSelectModel(model.modelId) },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = activePalette.primaryGlow
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = model.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isSelected) activePalette.brightGlow else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                        Text(
                                            text = model.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    // --- JARVIS Orb Color Theme Customizer with Live Spinning Preview ---
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        JarvisVoiceOrb(
                            mode = JarvisOrbMode.IDLE,
                            palette = activePalette,
                            contentDesc = "Seçili Yaman simge rengi önizlemesi",
                            modifier = Modifier
                                .size(74.dp)
                                .testTag("settings_orb_preview")
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Palette,
                                    contentDescription = null,
                                    tint = activePalette.outerGear,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Simge Renkleri",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Aktif tema: ${activePalette.label}",
                                style = MaterialTheme.typography.bodySmall,
                                color = activePalette.brightGlow
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        JarvisOrbPalette.entries.forEach { palette ->
                            val selected = palette == activePalette
                            Surface(
                                onClick = { onSelectOrbColor(palette.key) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) {
                                    palette.primaryGlow.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.65f)
                                },
                                border = BorderStroke(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) palette.primaryGlow else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.testTag("orb_color_${palette.key}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(palette.primaryGlow, palette.outerGear)
                                                )
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = null,
                                                tint = Color(0xFF00141A),
                                                modifier = Modifier.size(13.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = palette.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) palette.brightGlow else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1. One-Tap Android Default Digital Assistant Card
        item(key = "default_assistant_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.40f)),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assistant,
                            contentDescription = null,
                            tint = WarmAmber,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Varsayılan Dijital Asistan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Güç tuşu, köşeden kaydırma ve Bluetooth kulaklık ile anında aç",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val primaryIntent = Intent(Settings.ACTION_VOICE_INPUT_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            runCatching { context.startActivity(primaryIntent) }.onFailure {
                                val fallback = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                runCatching { context.startActivity(fallback) }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WarmAmber,
                            contentColor = Color(0xFF1F1200)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("set_default_assistant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Varsayılan Dijital Asistanı Ayarla",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 2. Dual-Route Home Assistant WebSocket Connection Card
        item(key = "ha_connection_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.35f)),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Home,
                            contentDescription = null,
                            tint = JarvisTurquoise,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.ha_settings_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Kalıcı WebSocket • Wi-Fi (2 sn) → Uzak HTTPS otomatik geçiş",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    val (statusText, statusColor, statusIcon) = when (haStatus) {
                        is HaConnectionStatus.Connected -> Triple(
                            "Bağlı (${haStatus.route.label} • ${haStatus.latencyMs} ms) — ${haStatus.entityCount} varlık",
                            SuccessEmerald,
                            Icons.Rounded.CheckCircle
                        )
                        HaConnectionStatus.Connecting -> Triple(
                            "Home Assistant WebSocket bağlantısı kuruluyor...",
                            JarvisTurquoise,
                            Icons.Rounded.Link
                        )
                        is HaConnectionStatus.Error -> Triple(
                            haStatus.message,
                            MaterialTheme.colorScheme.error,
                            Icons.Rounded.ErrorOutline
                        )
                        HaConnectionStatus.Disconnected -> Triple(
                            "Bağlı değil. Yerel IP ve/veya Nabu Casa adresinizi ve tokenınızı girin.",
                            WarmAmber,
                            Icons.Rounded.LinkOff
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = statusColor.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (haStatus is HaConnectionStatus.Connecting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = JarvisTurquoise
                                )
                            } else {
                                Icon(
                                    imageVector = statusIcon,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    OutlinedTextField(
                        value = localUrlInput,
                        onValueChange = { localUrlInput = it },
                        label = { Text("Yerel Wi-Fi Adresi (Öncelikli)") },
                        placeholder = { Text("http://192.168.1.50:8123") },
                        leadingIcon = { Icon(Icons.Rounded.Lan, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ha_local_url_input")
                    )

                    OutlinedTextField(
                        value = remoteUrlInput,
                        onValueChange = { remoteUrlInput = it },
                        label = { Text("Uzak Adres (Nabu Casa / HTTPS)") },
                        placeholder = { Text("https://xxxxx.ui.nabu.casa") },
                        leadingIcon = { Icon(Icons.Rounded.Cloud, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ha_remote_url_input")
                    )

                    OutlinedTextField(
                        value = tokenInput,
                        onValueChange = { tokenInput = it },
                        label = { Text(stringResource(R.string.ha_token_label)) },
                        placeholder = { Text("Home Assistant profilinizden aldığınız uzun ömürlü token") },
                        leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        trailingIcon = {
                            IconButton(onClick = { showToken = !showToken }) {
                                Icon(
                                    imageVector = if (showToken) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    contentDescription = if (showToken) "Tokenı gizle" else "Tokenı göster",
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        },
                        visualTransformation = if (showToken) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ha_token_input")
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Security,
                            contentDescription = null,
                            tint = SuccessEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Token yalnızca bu cihazın özel depolamasında tutulur; loglara veya kaynak koda yazılmaz. switch.tablet_sarji toplu kapatmalarda daima korunur.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val canSaveHa = (localUrlInput.isNotBlank() || remoteUrlInput.isNotBlank()) &&
                            tokenInput.isNotBlank()
                        Button(
                            onClick = { onSaveAndTestHa(localUrlInput, remoteUrlInput, tokenInput) },
                            enabled = canSaveHa,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = JarvisTurquoise,
                                contentColor = Color(0xFF002026)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("save_test_ha_button")
                        ) {
                            Text(
                                text = stringResource(R.string.ha_save_test),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (config.hasCredentials) {
                            OutlinedButton(
                                onClick = {
                                    localUrlInput = ""
                                    remoteUrlInput = ""
                                    tokenInput = ""
                                    onDisconnectHa()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(50.dp)
                                    .testTag("disconnect_ha_button")
                            ) {
                                Text("Kaldır")
                            }
                        }
                    }
                }
            }
        }

        // 3. MGM Weather Integration Status Card
        item(key = "mgm_weather_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WbSunny,
                        contentDescription = null,
                        tint = WarmAmber,
                        modifier = Modifier.size(28.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MGM Hava Durumu (İstanbul / Sancaktepe)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (weatherReport != null) {
                                "${weatherReport.currentTempC?.roundToInt() ?: "--"}°C • ${weatherReport.conditionText} • Kaynak: mgm.gov.tr"
                            } else {
                                "Kaynak: mgm.gov.tr/tahmin/il-ve-ilceler.aspx?il=İstanbul&ilce=Sancaktepe"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onRefreshWeather,
                        modifier = Modifier.testTag("settings_refresh_mgm")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "MGM hava durumunu yenile",
                            tint = JarvisTurquoise,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 4. Voice, TTS Speed, Follow-Up Listening & Persona Settings Card
        item(key = "voice_persona_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RecordVoiceOver,
                            contentDescription = null,
                            tint = JarvisTurquoise,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Ses, Takip Dinleme ve Üslup",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Sesli Yanıt (Türkçe TTS)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Kısa ve net 3–6 kelimelik sesli onaylar",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = config.ttsEnabled,
                            onCheckedChange = onSetTtsEnabled,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color(0xFF002026),
                                checkedTrackColor = JarvisTurquoise
                            ),
                            modifier = Modifier.testTag("settings_tts_switch")
                        )
                    }

                    // TTS Speech Rate Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Konuşma Hızı (TTS)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${"%.2f".format(speechRateSlider)}x",
                                style = MaterialTheme.typography.labelLarge,
                                color = JarvisTurquoiseBright
                            )
                        }
                        Slider(
                            value = speechRateSlider,
                            onValueChange = { speechRateSlider = it },
                            onValueChangeFinished = { onSetTtsSpeechRate(speechRateSlider) },
                            valueRange = 0.80f..1.50f,
                            colors = SliderDefaults.colors(
                                thumbColor = JarvisTurquoise,
                                activeTrackColor = JarvisTurquoise
                            ),
                            modifier = Modifier.testTag("settings_tts_rate_slider")
                        )
                    }

                    // Continuous Follow-Up Listening Duration Slider
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Sürekli Takip Dinleme Süresi",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (followUpSlider.roundToInt() == 0) "Kapalı" else "${followUpSlider.roundToInt()} sn",
                                style = MaterialTheme.typography.labelLarge,
                                color = WarmAmber
                            )
                        }
                        Slider(
                            value = followUpSlider,
                            onValueChange = { followUpSlider = it },
                            onValueChangeFinished = { onSetFollowUpSeconds(followUpSlider.roundToInt()) },
                            valueRange = 0f..8f,
                            steps = 7,
                            colors = SliderDefaults.colors(
                                thumbColor = WarmAmber,
                                activeTrackColor = WarmAmber
                            ),
                            modifier = Modifier.testTag("settings_followup_slider")
                        )
                    }

                    Text(
                        text = "Asistan Üslubu",
                        style = MaterialTheme.typography.labelLarge,
                        color = JarvisTurquoiseBright
                    )

                    val personas = listOf(
                        "Tony Stark JARVIS (Efendim)",
                        "Kısa ve net (JARVIS)",
                        "Samimi ve kısa",
                        "Detaylı teknik uzman",
                        "Akıllı ev odaklı hızlı"
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        personas.forEach { persona ->
                            FilterChip(
                                selected = config.assistantPersona == persona,
                                onClick = { onSetPersona(persona) },
                                label = { Text(persona) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = JarvisTurquoiseBright
                                )
                            )
                        }
                    }
                }
            }
        }

        // 5. Google Account & Multi-Device Sync Card
        item(key = "account_section") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = JarvisTurquoise,
                            modifier = Modifier.size(34.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = userDisplayName?.takeIf { it.isNotBlank() } ?: "Google Hesabı",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = userEmail ?: "Telefon ve tablet senkronizasyonu aktif",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.sign_out))
                    }
                }
            }
        }

        item(key = "settings_spacer") {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
