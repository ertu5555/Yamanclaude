package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ChatMessage
import com.example.data.HaConnectionStatus
import com.example.data.MgmWeatherReport
import com.example.data.SmartRoutine
import com.example.data.UiState
import com.example.ui.components.JarvisOrbMode
import com.example.ui.components.JarvisOrbPalette
import com.example.ui.components.JarvisVoiceOrb
import com.example.ui.theme.JarvisTurquoise
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.WarmAmber
import com.example.viewmodel.AssistantTurnState
import kotlin.math.roundToInt

@Composable
fun AssistantPane(
    messagesState: UiState<List<ChatMessage>>,
    routines: List<SmartRoutine>,
    turnState: AssistantTurnState,
    haStatus: HaConnectionStatus,
    weatherReport: MgmWeatherReport?,
    orbMode: JarvisOrbMode,
    orbPalette: JarvisOrbPalette = JarvisOrbPalette.JARVIS_CLASSIC,
    audioLevel: Float,
    ttsEnabled: Boolean,
    isSpeaking: Boolean,
    onSendMessage: (String) -> Unit,
    onOpenVoiceHud: () -> Unit,
    onToggleTts: (Boolean) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearHistory: () -> Unit,
    onDismissError: () -> Unit,
    onConfirmDoorUnlock: () -> Unit,
    onCancelDoorUnlock: () -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    val messages = (messagesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(messages.size, turnState.streamingText.length, turnState.isProcessing) {
        val targetIndex = messages.size + if (turnState.isProcessing) 1 else 0
        if (targetIndex > 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
    ) {
        // Top Command Deck Header with continuously rotating Golden+Turquoise "Y" Orb + Live MGM Weather Pill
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    JarvisVoiceOrb(
                        mode = orbMode,
                        audioLevel = audioLevel,
                        palette = orbPalette,
                        onClick = onOpenVoiceHud,
                        contentDesc = "Yaman Assist sesli asistanı aç",
                        modifier = Modifier
                            .size(50.dp)
                            .testTag("header_jarvis_orb")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Yaman Assist",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val haLabel = when (haStatus) {
                            is HaConnectionStatus.Connected ->
                                "${haStatus.route.label} • ${haStatus.entityCount} varlık"
                            HaConnectionStatus.Connecting -> "Akıllı ev bağlanıyor..."
                            is HaConnectionStatus.Error -> "Akıllı ev çevrimdışı"
                            HaConnectionStatus.Disconnected -> "Yaman • Google Arama & MGM Aktif"
                        }
                        val haColor = when (haStatus) {
                            is HaConnectionStatus.Connected -> SuccessEmerald
                            HaConnectionStatus.Connecting -> JarvisTurquoise
                            is HaConnectionStatus.Error -> MaterialTheme.colorScheme.error
                            HaConnectionStatus.Disconnected -> WarmAmber
                        }
                        Text(
                            text = turnState.lastEngineBadge ?: haLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (turnState.lastEngineBadge != null) JarvisTurquoiseBright else haColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Compact live MGM Sancaktepe weather chip in header
                    weatherReport?.currentTempC?.let { temp ->
                        Surface(
                            onClick = { onSendMessage("Hava nasıl?") },
                            shape = RoundedCornerShape(50),
                            color = WarmAmber.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("header_mgm_weather_chip")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WbSunny,
                                    contentDescription = "Sancaktepe hava durumu",
                                    tint = WarmAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${temp.roundToInt()}°",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = WarmAmber,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = {
                            if (isSpeaking) onStopSpeaking() else onToggleTts(!ttsEnabled)
                        },
                        modifier = Modifier.testTag("toggle_tts_button")
                    ) {
                        Icon(
                            imageVector = if (ttsEnabled) {
                                Icons.AutoMirrored.Rounded.VolumeUp
                            } else {
                                Icons.AutoMirrored.Rounded.VolumeOff
                            },
                            contentDescription = if (ttsEnabled) "Sesli yanıtı kapat" else "Sesli yanıtı aç",
                            tint = if (ttsEnabled) JarvisTurquoise else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    if (messages.isNotEmpty()) {
                        IconButton(
                            onClick = onClearHistory,
                            modifier = Modifier.testTag("clear_chat_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Sohbet geçmişini temizle",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }

        // Main Chat / Empty JARVIS Welcome Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            when (messagesState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(color = JarvisTurquoise)
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    if (messages.isEmpty() && !turnState.isProcessing) {
                        EmptyJarvisWelcome(
                            weatherReport = weatherReport,
                            orbMode = orbMode,
                            orbPalette = orbPalette,
                            audioLevel = audioLevel,
                            onOpenVoiceHud = onOpenVoiceHud,
                            onSendQuickCommand = onSendMessage
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(messages, key = { it.id.ifBlank { "${it.role}_${it.text.hashCode()}" } }) { msg ->
                                ChatMessageBubble(message = msg)
                            }

                            if (turnState.isProcessing) {
                                item(key = "streaming_turn") {
                                    StreamingAssistantBubble(
                                        statusLabel = turnState.statusLabel,
                                        streamingText = turnState.streamingText,
                                        orbPalette = orbPalette
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inline Critical Steel Door Security Confirmation Banner
        turnState.pendingSecurity?.let { sec ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0x33F59E0B),
                border = BorderStroke(1.dp, WarmAmber.copy(alpha = 0.72f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("assistant_door_confirm_banner")
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = WarmAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "${sec.title} — \"Onayla\" deyin veya butona basın",
                            style = MaterialTheme.typography.labelLarge,
                            color = WarmAmber,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onConfirmDoorUnlock,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = WarmAmber,
                                contentColor = Color(0xFF1F1200)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("confirm_door_unlock_btn")
                        ) {
                            Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Onayla ve Aç", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onCancelDoorUnlock,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_door_unlock_btn")
                        ) {
                            Text("İptal")
                        }
                    }
                }
            }
        }

        // Error Banner if turn failed
        if (!turnState.errorMessage.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = turnState.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onDismissError) {
                        Text("Tamam", color = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
            }
        }

        // Quick Smart Home + MGM Weather Chips Bar
        val chipItems = buildList {
            add("Hava nasıl?" to "Sancaktepe hava durumu nasıl?")
            if (routines.isNotEmpty()) {
                routines.take(5).forEach { add(it.title to it.prompt) }
            } else {
                add("Salon ışığını aç" to "Salon ışığını aç")
                add("Gece modu" to "Gece modu")
                add("Çelik kapıyı kilitle" to "Çelik kapıyı kilitle")
                add("Ev özeti" to "Ev özeti")
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(chipItems, key = { it.first }) { (label, prompt) ->
                Surface(
                    onClick = { onSendMessage(prompt) },
                    enabled = !turnState.isProcessing,
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, JarvisTurquoise.copy(alpha = 0.28f)),
                    modifier = Modifier.testTag("quick_chip_${label.hashCode()}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val lower = label.lowercase()
                        Icon(
                            imageVector = when {
                                "hava" in lower -> Icons.Rounded.WbSunny
                                "ışık" in lower -> Icons.Rounded.Lightbulb
                                "sıcak" in lower || "°c" in lower -> Icons.Rounded.Thermostat
                                else -> Icons.Rounded.Bolt
                            },
                            contentDescription = null,
                            tint = if ("ışık" in lower || "hava" in lower) WarmAmber else JarvisTurquoise,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Bottom Voice + Text Composer Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = onOpenVoiceHud,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.5.dp, orbPalette.primaryGlow.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("voice_command_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        JarvisVoiceOrb(
                            mode = orbMode,
                            audioLevel = audioLevel,
                            palette = orbPalette,
                            modifier = Modifier.size(44.dp)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Sesli komut ver",
                            tint = Color.Transparent,
                            modifier = Modifier.size(1.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = {
                        Text(
                            text = stringResource(R.string.input_placeholder),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    singleLine = false,
                    maxLines = 4,
                    shape = RoundedCornerShape(22.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !turnState.isProcessing) {
                                onSendMessage(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = JarvisTurquoise,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("chat_message_input")
                )

                Surface(
                    onClick = {
                        if (inputText.isNotBlank() && !turnState.isProcessing) {
                            onSendMessage(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank() && !turnState.isProcessing,
                    shape = CircleShape,
                    color = if (inputText.isNotBlank() && !turnState.isProcessing) {
                        JarvisTurquoise
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    modifier = Modifier
                        .size(50.dp)
                        .testTag("send_message_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Mesajı gönder",
                            tint = if (inputText.isNotBlank() && !turnState.isProcessing) {
                                Color(0xFF002026)
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyJarvisWelcome(
    weatherReport: MgmWeatherReport?,
    orbMode: JarvisOrbMode,
    orbPalette: JarvisOrbPalette,
    audioLevel: Float,
    onOpenVoiceHud: () -> Unit,
    onSendQuickCommand: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        JarvisVoiceOrb(
            mode = orbMode,
            audioLevel = audioLevel,
            palette = orbPalette,
            onClick = onOpenVoiceHud,
            contentDesc = "Sesli komut vermek için Yaman Y küresine dokunun",
            modifier = Modifier
                .size(168.dp)
                .testTag("welcome_jarvis_orb")
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Merhaba efendim, ben Yaman",
            style = MaterialTheme.typography.headlineMedium,
            color = orbPalette.brightGlow
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Y küresine dokunup seslenin veya yazarak evinizi kontrol edin, MGM Sancaktepe hava durumunu sorun ya da Google destekli yapay zeka ile sohbet edin.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp)
        )

        Spacer(modifier = Modifier.height(18.dp))

        Row(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExampleActionCard(
                icon = Icons.Rounded.Lightbulb,
                title = "Salon & Modlar",
                subtitle = "Salon ışığını aç",
                accent = WarmAmber,
                onClick = { onSendQuickCommand("Salon ışığını aç") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("example_lights_card")
            )
            val weatherSub = weatherReport?.let {
                "${it.district} ${it.currentTempC?.roundToInt() ?: ""}°C • ${it.conditionText}"
            } ?: "Sancaktepe MGM canlı"
            ExampleActionCard(
                icon = Icons.Rounded.WbSunny,
                title = "Hava Durumu",
                subtitle = weatherSub,
                accent = JarvisTurquoise,
                onClick = { onSendQuickCommand("Hava nasıl?") },
                modifier = Modifier
                    .weight(1f)
                    .testTag("example_weather_card")
            )
        }
    }
}

@Composable
private fun ExampleActionCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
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
                color = MaterialTheme.colorScheme.onSurface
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
private fun ChatMessageBubble(
    message: ChatMessage
) {
    val isUser = message.isFromUser()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainer
            },
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) {
                    JarvisTurquoise.copy(alpha = 0.35f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!isUser) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(JarvisTurquoise, CircleShape)
                        )
                        Text(
                            text = "YAMAN ASSIST",
                            style = MaterialTheme.typography.labelSmall,
                            color = JarvisTurquoiseBright,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isUser) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )

                if (!message.actionSummary.isNullOrBlank()) {
                    val isPending = message.actionSummary.startsWith("Bekleyen HA")
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isPending) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        } else {
                            Color(0xFF0A2A2D)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isPending) WarmAmber.copy(alpha = 0.4f) else SuccessEmerald.copy(alpha = 0.4f)
                        )
                    ) {
                        Text(
                            text = message.actionSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isPending) WarmAmber else SuccessEmerald,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    statusLabel: String?,
    streamingText: String,
    orbPalette: JarvisOrbPalette = JarvisOrbPalette.JARVIS_CLASSIC
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                width = 1.dp,
                brush = Brush.horizontalGradient(listOf(orbPalette.primaryGlow, orbPalette.outerGear))
            ),
            modifier = Modifier.widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    JarvisVoiceOrb(
                        mode = JarvisOrbMode.THINKING,
                        palette = orbPalette,
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = statusLabel ?: "Yaman yanıtlıyor...",
                        style = MaterialTheme.typography.labelSmall,
                        color = orbPalette.brightGlow
                    )
                }
                if (streamingText.isNotBlank()) {
                    Text(
                        text = streamingText,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
