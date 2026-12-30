package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JarvisTurquoise
import com.example.ui.theme.JarvisTurquoiseBright
import com.example.ui.theme.JarvisTurquoiseDeep
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.WarmAmber
import com.example.ui.theme.WarmAmberSoft
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class JarvisOrbMode {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING
}

enum class JarvisOrbPalette(
    val key: String,
    val label: String,
    val primaryGlow: Color,
    val brightGlow: Color,
    val secondaryRing: Color,
    val outerGear: Color,
    val outerGearSoft: Color,
    val emblemCore: Color
) {
    JARVIS_CLASSIC(
        key = "jarvis_classic",
        label = "Turkuaz & Altın",
        primaryGlow = Color(0xFF00E5FF),
        brightGlow = Color(0xFF67F3FF),
        secondaryRing = Color(0xFF0EA5E9),
        outerGear = Color(0xFFF59E0B),
        outerGearSoft = Color(0xFFFCD34D),
        emblemCore = Color(0xFFF2FDFF)
    ),
    ARC_BLUE(
        key = "arc_blue",
        label = "Ark Mavisi",
        primaryGlow = Color(0xFF38BDF8),
        brightGlow = Color(0xFFBAE6FD),
        secondaryRing = Color(0xFF2563EB),
        outerGear = Color(0xFF93C5FD),
        outerGearSoft = Color(0xFFE0F2FE),
        emblemCore = Color(0xFFF0F9FF)
    ),
    IRON_RED_GOLD(
        key = "iron_red_gold",
        label = "Kırmızı & Altın",
        primaryGlow = Color(0xFFFF3B5C),
        brightGlow = Color(0xFFFF8FA3),
        secondaryRing = Color(0xFFE11D48),
        outerGear = Color(0xFFFBBF24),
        outerGearSoft = Color(0xFFFDE68A),
        emblemCore = Color(0xFFFFF5F7)
    ),
    EMERALD_MATRIX(
        key = "emerald_matrix",
        label = "Zümrüt Yeşil",
        primaryGlow = Color(0xFF10B981),
        brightGlow = Color(0xFF6EE7B7),
        secondaryRing = Color(0xFF059669),
        outerGear = Color(0xFFA3E635),
        outerGearSoft = Color(0xFFD9F99D),
        emblemCore = Color(0xFFECFDF5)
    ),
    ULTRON_VIOLET(
        key = "ultron_violet",
        label = "Mor & Pembe",
        primaryGlow = Color(0xFFA855F7),
        brightGlow = Color(0xFFD8B4FE),
        secondaryRing = Color(0xFFEC4899),
        outerGear = Color(0xFFF472B6),
        outerGearSoft = Color(0xFFFBCFE8),
        emblemCore = Color(0xFFFAF5FF)
    ),
    SOLAR_AMBER(
        key = "solar_amber",
        label = "Altın & Turuncu",
        primaryGlow = Color(0xFFF59E0B),
        brightGlow = Color(0xFFFDE68A),
        secondaryRing = Color(0xFFF97316),
        outerGear = Color(0xFFFB7185),
        outerGearSoft = Color(0xFFFECDD3),
        emblemCore = Color(0xFFFFFBEB)
    );

    companion object {
        fun fromKey(key: String?): JarvisOrbPalette =
            entries.firstOrNull { it.key == key } ?: JARVIS_CLASSIC
    }
}

private val DeepVoidBlue = Color(0xFF020812)

/**
 * Yaman Assist signature JARVIS-style continuously rotating concentric mechanical gear orb
 * featuring an outer toothed gear with 8 cardinal flares, counter-rotating HUD rings,
 * voice-reactive radial waveform ticks, customizable color palettes, and a luminous bold "Y" core.
 */
@Composable
fun JarvisVoiceOrb(
    mode: JarvisOrbMode,
    modifier: Modifier = Modifier,
    audioLevel: Float = 0f,
    palette: JarvisOrbPalette = JarvisOrbPalette.JARVIS_CLASSIC,
    onClick: (() -> Unit)? = null,
    contentDesc: String = "Yaman Assist sesli asistan simgesi"
) {
    val infinite = rememberInfiniteTransition(label = "yaman_gear_orb")

    // Outer golden gear rotates continuously clockwise
    val goldGearRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    JarvisOrbMode.THINKING -> 5200
                    JarvisOrbMode.LISTENING -> 7800
                    JarvisOrbMode.SPEAKING -> 7200
                    JarvisOrbMode.IDLE -> 15000
                },
                easing = LinearEasing
            )
        ),
        label = "gold_gear_rot"
    )

    // Middle cyan/cobalt mechanical gear rotates continuously counter-clockwise
    val cyanGearRotation by infinite.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    JarvisOrbMode.THINKING -> 2600
                    JarvisOrbMode.LISTENING -> 4200
                    JarvisOrbMode.SPEAKING -> 3800
                    JarvisOrbMode.IDLE -> 9200
                },
                easing = LinearEasing
            )
        ),
        label = "cyan_gear_rot"
    )

    // Inner rapid telemetry ring rotates clockwise
    val innerHudRotation by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (mode) {
                    JarvisOrbMode.THINKING -> 1800
                    JarvisOrbMode.LISTENING -> 2900
                    JarvisOrbMode.SPEAKING -> 2500
                    JarvisOrbMode.IDLE -> 6400
                },
                easing = LinearEasing
            )
        ),
        label = "inner_hud_rot"
    )

    val wavePhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing)
        ),
        label = "wave_phase"
    )

    val corePulse by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (mode == JarvisOrbMode.IDLE) 2000 else 720,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_pulse"
    )

    val smoothAudio by animateFloatAsState(
        targetValue = when (mode) {
            JarvisOrbMode.LISTENING -> audioLevel.coerceIn(0.22f, 1f)
            JarvisOrbMode.SPEAKING -> 0.58f
            JarvisOrbMode.THINKING -> 0.45f
            JarvisOrbMode.IDLE -> 0.10f
        },
        animationSpec = spring(stiffness = 280f, dampingRatio = 0.65f),
        label = "smooth_audio"
    )

    val interactionModifier = if (onClick != null) {
        modifier
            .clip(CircleShape)
            .semantics { contentDescription = contentDesc }
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier.semantics { contentDescription = contentDesc }
    }

    Box(
        modifier = interactionModifier,
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val minDim = size.minDimension
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = minDim / 2f

            // 1. Deep void halo + atmospheric aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryGlow.copy(alpha = if (mode == JarvisOrbMode.IDLE) 0.25f else 0.45f),
                        palette.secondaryRing.copy(alpha = 0.16f),
                        DeepVoidBlue.copy(alpha = 0.85f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR
                ),
                radius = maxR,
                center = center
            )

            // 2. Continuously rotating outer Mechanical Gear Ring
            rotate(degrees = goldGearRotation, pivot = center) {
                val gearOuterR = maxR * 0.94f
                val gearBaseR = maxR * 0.86f
                val teethCount = 36
                val toothStroke = (minDim * 0.022f).coerceAtLeast(1.6f)

                drawCircle(
                    color = palette.outerGear.copy(alpha = 0.78f),
                    radius = gearBaseR,
                    center = center,
                    style = Stroke(width = (minDim * 0.015f).coerceAtLeast(1.2f))
                )
                drawCircle(
                    color = palette.outerGearSoft.copy(alpha = 0.35f),
                    radius = gearBaseR * 0.95f,
                    center = center,
                    style = Stroke(width = (minDim * 0.008f).coerceAtLeast(0.8f))
                )

                for (i in 0 until teethCount) {
                    val angleRad = Math.toRadians(i * (360.0 / teethCount))
                    val p1 = Offset(
                        center.x + (cos(angleRad) * gearBaseR).toFloat(),
                        center.y + (sin(angleRad) * gearBaseR).toFloat()
                    )
                    val p2 = Offset(
                        center.x + (cos(angleRad) * gearOuterR).toFloat(),
                        center.y + (sin(angleRad) * gearOuterR).toFloat()
                    )
                    drawLine(
                        color = palette.outerGear.copy(alpha = 0.88f),
                        start = p1,
                        end = p2,
                        strokeWidth = toothStroke,
                        cap = StrokeCap.Butt
                    )
                }

                // 8 cardinal bright light flares
                for (k in 0 until 8) {
                    val rad = Math.toRadians(k * 45.0)
                    val flarePos = Offset(
                        center.x + (cos(rad) * gearBaseR).toFloat(),
                        center.y + (sin(rad) * gearBaseR).toFloat()
                    )
                    val flareR = (minDim * 0.052f).coerceAtLeast(3.5f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.95f),
                                palette.outerGearSoft.copy(alpha = 0.85f),
                                palette.outerGear.copy(alpha = 0.25f),
                                Color.Transparent
                            ),
                            center = flarePos,
                            radius = flareR
                        ),
                        radius = flareR,
                        center = flarePos
                    )
                }
            }

            // 3. Counter-rotating Segmented Gear Ring
            rotate(degrees = cyanGearRotation, pivot = center) {
                val midR = maxR * 0.72f
                val midStroke = (minDim * 0.026f).coerceAtLeast(2.0f)
                val topLeft = Offset(center.x - midR, center.y - midR)
                val arcSize = Size(midR * 2f, midR * 2f)

                drawCircle(
                    color = palette.secondaryRing.copy(alpha = 0.28f),
                    radius = midR,
                    center = center,
                    style = Stroke(width = midStroke * 0.45f)
                )

                for (i in 0 until 4) {
                    drawArc(
                        color = if (i % 2 == 0) palette.primaryGlow.copy(alpha = 0.92f)
                        else palette.secondaryRing.copy(alpha = 0.88f),
                        startAngle = i * 90f + 8f,
                        sweepAngle = 56f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = midStroke, cap = StrokeCap.Butt)
                    )
                }

                val tickOuter = maxR * 0.79f
                val tickInner = maxR * 0.75f
                val tickW = (minDim * 0.008f).coerceAtLeast(0.9f)
                for (i in 0 until 48) {
                    val rad = Math.toRadians(i * 7.5)
                    val s = Offset(
                        center.x + (cos(rad) * tickInner).toFloat(),
                        center.y + (sin(rad) * tickInner).toFloat()
                    )
                    val e = Offset(
                        center.x + (cos(rad) * tickOuter).toFloat(),
                        center.y + (sin(rad) * tickOuter).toFloat()
                    )
                    drawLine(
                        color = palette.brightGlow.copy(alpha = if (i % 4 == 0) 0.75f else 0.30f),
                        start = s,
                        end = e,
                        strokeWidth = tickW
                    )
                }
            }

            // 4. Inner fast-rotating gear ring
            rotate(degrees = innerHudRotation, pivot = center) {
                val innerR = maxR * 0.56f
                val innerStroke = (minDim * 0.018f).coerceAtLeast(1.6f)
                val tl = Offset(center.x - innerR, center.y - innerR)
                val sz = Size(innerR * 2f, innerR * 2f)

                for (i in 0 until 3) {
                    drawArc(
                        color = if (mode == JarvisOrbMode.THINKING && i == 0) {
                            palette.outerGear
                        } else {
                            palette.brightGlow.copy(alpha = 0.90f)
                        },
                        startAngle = i * 120f,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = tl,
                        size = sz,
                        style = Stroke(width = innerStroke, cap = StrokeCap.Round)
                    )
                }
            }

            // 5. Audio-reactive radial energy ticks around the core
            val eqBaseR = maxR * 0.43f
            val barCount = 24
            val barStroke = (minDim * 0.012f).coerceAtLeast(1.1f)
            for (i in 0 until barCount) {
                val angle = (i * (2.0 * PI / barCount)).toFloat()
                val harmonic = 0.5f + 0.5f * sin(wavePhase + i * 0.75f)
                val barLen = maxR * (0.03f + smoothAudio * 0.11f * harmonic)
                val p1 = Offset(
                    center.x + cos(angle) * eqBaseR,
                    center.y + sin(angle) * eqBaseR
                )
                val p2 = Offset(
                    center.x + cos(angle) * (eqBaseR + barLen),
                    center.y + sin(angle) * (eqBaseR + barLen)
                )
                drawLine(
                    color = palette.brightGlow.copy(alpha = 0.45f + 0.45f * harmonic),
                    start = p1,
                    end = p2,
                    strokeWidth = barStroke,
                    cap = StrokeCap.Round
                )
            }

            // 6. Glowing Plasma Core Ring
            val coreR = maxR * 0.37f * corePulse * (0.96f + smoothAudio * 0.08f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryGlow.copy(alpha = 0.42f),
                        palette.secondaryRing.copy(alpha = 0.28f),
                        DeepVoidBlue.copy(alpha = 0.92f)
                    ),
                    center = center,
                    radius = coreR
                ),
                radius = coreR,
                center = center
            )
            drawCircle(
                color = palette.brightGlow.copy(alpha = 0.95f),
                radius = coreR,
                center = center,
                style = Stroke(width = (minDim * 0.022f).coerceAtLeast(1.8f))
            )

            // 7. Crisp Glowing Geometric "Y" Emblem right in the center
            drawCenterYEmblem(
                center = center,
                radius = coreR * 0.56f,
                strokeBase = minDim,
                palette = palette
            )
        }
    }
}

private fun DrawScope.drawCenterYEmblem(
    center: Offset,
    radius: Float,
    strokeBase: Float,
    palette: JarvisOrbPalette
) {
    val topY = center.y - radius * 0.78f
    val midY = center.y + radius * 0.05f
    val botY = center.y + radius * 0.88f
    val armX = radius * 0.72f

    val path = Path().apply {
        moveTo(center.x - armX, topY)
        lineTo(center.x, midY)
        lineTo(center.x + armX, topY)
        moveTo(center.x, midY)
        lineTo(center.x, botY)
    }

    val glowStroke = (strokeBase * 0.068f).coerceAtLeast(4.5f)
    val mainStroke = (strokeBase * 0.036f).coerceAtLeast(2.4f)

    // Outer bloom behind the Y
    drawPath(
        path = path,
        color = palette.primaryGlow.copy(alpha = 0.48f),
        style = Stroke(width = glowStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    // Sharp illuminated Y core
    drawPath(
        path = path,
        color = palette.emblemCore,
        style = Stroke(width = mainStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JarvisVoiceHudOverlay(
    visible: Boolean,
    mode: JarvisOrbMode,
    audioLevel: Float,
    partialTranscript: String,
    statusSubtitle: String?,
    onStartOrStopListening: () -> Unit,
    onQuickVoiceCommand: (String) -> Unit,
    onDismiss: () -> Unit,
    palette: JarvisOrbPalette = JarvisOrbPalette.JARVIS_CLASSIC
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.82f)),
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.95f)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xF2061828),
                            ObsidianBg.copy(alpha = 0.97f)
                        )
                    )
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = JarvisTurquoise,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "YAMAN ASSIST • SESLİ ARAYÜZ",
                        style = MaterialTheme.typography.labelSmall,
                        color = JarvisTurquoiseBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                FilledTonalIconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("jarvis_hud_close_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Sesli arayüzü kapat",
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                JarvisVoiceOrb(
                    mode = mode,
                    audioLevel = audioLevel,
                    palette = palette,
                    onClick = onStartOrStopListening,
                    contentDesc = if (mode == JarvisOrbMode.LISTENING) "Dinlemeyi durdur" else "Dinlemeyi başlat",
                    modifier = Modifier
                        .size(236.dp)
                        .testTag("jarvis_hud_orb")
                )

                Text(
                    text = when (mode) {
                        JarvisOrbMode.LISTENING -> "Dinliyorum..."
                        JarvisOrbMode.THINKING -> statusSubtitle ?: "Komut işleniyor..."
                        JarvisOrbMode.SPEAKING -> "Yaman yanıtlıyor..."
                        JarvisOrbMode.IDLE -> "Konuşmak için Y küresine dokunun"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.brightGlow,
                    textAlign = TextAlign.Center
                )

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.78f),
                    border = BorderStroke(1.dp, palette.primaryGlow.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = partialTranscript.ifBlank {
                            "\"Salon ışığını aç\", \"Çelik kapıyı kilitle\", \"Gece modu\" veya \"Çamaşır kaç dakika kaldı\" deyin."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (partialTranscript.isBlank()) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val quickCommands = listOf(
                        "Salon ışığını aç",
                        "Gece modu",
                        "Çelik kapıyı kilitle",
                        "Ev özeti",
                        "Çamaşır kaç dakika kaldı"
                    )
                    quickCommands.forEach { cmd ->
                        Surface(
                            onClick = { onQuickVoiceCommand(cmd) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, palette.primaryGlow.copy(alpha = 0.35f)),
                            modifier = Modifier.testTag("hud_quick_${cmd.hashCode()}")
                        ) {
                            Text(
                                text = cmd,
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.brightGlow,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }

            Surface(
                onClick = onStartOrStopListening,
                shape = CircleShape,
                color = if (mode == JarvisOrbMode.LISTENING) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    palette.primaryGlow
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp)
                    .size(64.dp)
                    .testTag("jarvis_hud_mic_toggle")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (mode == JarvisOrbMode.LISTENING) Icons.Rounded.Stop else Icons.Rounded.Mic,
                        contentDescription = if (mode == JarvisOrbMode.LISTENING) "Dinlemeyi durdur" else "Mikrofonu başlat",
                        tint = if (mode == JarvisOrbMode.LISTENING) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            Color(0xFF002026)
                        },
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
    }
}
