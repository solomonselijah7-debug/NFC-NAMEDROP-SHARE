package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.SensorsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import android.media.MediaPlayer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuraMagenta
import com.example.ui.theme.DeepGlassNavy
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun LiquidGlassBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "bg_drift")
    val drift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(VoidObsidian)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(VoidObsidian, DeepGlassNavy, VoidObsidian)
                )
            )

            // Upper-left neon cyan liquid glass orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NeonCyan.copy(alpha = 0.19f),
                        ElectricBlue.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.20f + 0.12f * drift), h * 0.16f),
                    radius = w * 0.65f
                ),
                center = Offset(w * (0.20f + 0.12f * drift), h * 0.16f),
                radius = w * 0.65f
            )

            // Lower-right neon purple liquid glass orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NeonPurple.copy(alpha = 0.22f),
                        AuraMagenta.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.82f - 0.14f * drift), h * 0.72f),
                    radius = w * 0.75f
                ),
                center = Offset(w * (0.82f - 0.14f * drift), h * 0.72f),
                radius = w * 0.75f
            )
        }
        content()
    }
}

/**
 * Exact NameDrop Top-Edge Luminous Burst, Concentric Ripple Arcs & Perimeter Glow Wave
 * matching the reference animation:
 * 1. Intense plasma core & iridescent edge glow hugging the top bezel/camera bar (y = 0).
 * 2. Concentric cyan-blue radar arcs radiating outward from the top-center contact point.
 * 3. Smooth luminous wave curtain descending from the top edge as the Contact Card slides up.
 */
@Composable
fun NameDropWaveOverlay(
    triggerTimestamp: Long,
    ambientMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val burstProgress = remember { Animatable(0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "ambient_wave")
    val ambientPhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ambient_phase"
    )

    val context = LocalContext.current
    var soundPlayed by remember(triggerTimestamp) { mutableStateOf(false) }
    var activeMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeMediaPlayer?.release() }
            activeMediaPlayer = null
        }
    }

    LaunchedEffect(triggerTimestamp) {
        if (triggerTimestamp > 0L && !ambientMode) {
            burstProgress.snapTo(0f)
            soundPlayed = false
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 2400, easing = FastOutSlowInEasing)
            )
        }
    }

    val p = burstProgress.value.coerceIn(0f, 1f)
    if (!ambientMode && triggerTimestamp > 0L && p >= 0.72f && !soundPlayed) {
        soundPlayed = true
        runCatching {
            activeMediaPlayer?.release()
            val mp = MediaPlayer.create(context, R.raw.iphone_charging)
            activeMediaPlayer = mp
            mp?.setOnCompletionListener { player ->
                runCatching { player.release() }
                if (activeMediaPlayer === player) activeMediaPlayer = null
            }
            mp?.setOnErrorListener { player, _, _ ->
                runCatching { player.release() }
                if (activeMediaPlayer === player) activeMediaPlayer = null
                true
            }
            mp?.start()
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val topCenter = Offset(w * 0.5f, 0f)

        if (ambientMode) {
            val pulseRadius = w * (0.34f + 0.08f * sin(ambientPhase * 2f * PI).toFloat())
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        NeonCyan.copy(alpha = 0.26f),
                        NeonPurple.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = topCenter,
                    radius = pulseRadius
                ),
                center = topCenter,
                radius = pulseRadius
            )
        }

        if (!ambientMode && p > 0.001f && p < 0.999f) {
            val fade = when {
                p < 0.80f -> 1f
                else -> ((1f - p) / 0.20f).coerceIn(0f, 1f)
            }
            val lightningWhite = Color(0xFFFFFFFF)
            val lightningIce = Color(0xFFE0F2FE)
            val lightningCyan = Color(0xFF00FFFF)
            val lightningViolet = Color(0xFFC084FC)

            val cornerInset = 4.dp.toPx()
            val midY = h * 0.48f
            val centerMeet = Offset(w * 0.5f, midY)

            // Slow-motion path:
            // 1) p in 0.00..0.32 -> outward from top camera bar (topCenter) to both top corners
            // 2) p in 0.32..0.72 -> turn corners and slide slowly downward along left/right edges to midY
            // 3) p in 0.72..1.00 -> curve inward to center, play charging chime & ignite burst
            val leftPath = Path().apply { moveTo(topCenter.x, cornerInset) }
            val rightPath = Path().apply { moveTo(topCenter.x, cornerInset) }

            when {
                p <= 0.32f -> {
                    val sub = (p / 0.32f).coerceIn(0f, 1f)
                    leftPath.lineTo(topCenter.x + (cornerInset - topCenter.x) * sub, cornerInset)
                    rightPath.lineTo(topCenter.x + ((w - cornerInset) - topCenter.x) * sub, cornerInset)
                }
                p <= 0.72f -> {
                    val sub = ((p - 0.32f) / 0.40f).coerceIn(0f, 1f)
                    val curY = cornerInset + (midY - cornerInset) * sub
                    leftPath.lineTo(cornerInset, cornerInset)
                    leftPath.lineTo(cornerInset, curY)
                    rightPath.lineTo(w - cornerInset, cornerInset)
                    rightPath.lineTo(w - cornerInset, curY)
                }
                else -> {
                    val sub = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                    leftPath.lineTo(cornerInset, cornerInset)
                    leftPath.lineTo(cornerInset, midY)
                    leftPath.lineTo(cornerInset + (centerMeet.x - cornerInset) * sub, midY)

                    rightPath.lineTo(w - cornerInset, cornerInset)
                    rightPath.lineTo(w - cornerInset, midY)
                    rightPath.lineTo((w - cornerInset) + (centerMeet.x - (w - cornerInset)) * sub, midY)
                }
            }

            // Soft outer neon glow aura
            val glowStroke = Stroke(width = (18f * fade + 4f).dp.toPx(), cap = StrokeCap.Round)
            val coreStroke = Stroke(width = (6.5f * fade + 1.5f).dp.toPx(), cap = StrokeCap.Round)
            val barBrush = Brush.verticalGradient(
                colors = listOf(
                    lightningWhite.copy(alpha = 0.95f * fade),
                    lightningCyan.copy(alpha = 0.90f * fade),
                    lightningViolet.copy(alpha = 0.78f * fade)
                )
            )
            val glowBrush = Brush.verticalGradient(
                colors = listOf(
                    lightningCyan.copy(alpha = 0.42f * fade),
                    lightningIce.copy(alpha = 0.25f * fade),
                    lightningViolet.copy(alpha = 0.30f * fade)
                )
            )

            drawPath(path = leftPath, brush = glowBrush, style = glowStroke)
            drawPath(path = rightPath, brush = glowBrush, style = glowStroke)
            drawPath(path = leftPath, brush = barBrush, style = coreStroke)
            drawPath(path = rightPath, brush = barBrush, style = coreStroke)

            // Plasma glow at camera bar origin
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        lightningWhite.copy(alpha = 0.85f * fade),
                        lightningCyan.copy(alpha = 0.45f * fade),
                        Color.Transparent
                    ),
                    center = topCenter,
                    radius = w * 0.26f
                ),
                center = topCenter,
                radius = w * 0.26f
            )

            // Center convergence plasma burst as sound triggers and card springs up
            if (p >= 0.72f) {
                val burstP = ((p - 0.72f) / 0.28f).coerceIn(0f, 1f)
                val burstRadius = w * (0.14f + 0.42f * burstP)
                val burstAlpha = (1f - burstP).coerceIn(0f, 1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            lightningWhite.copy(alpha = 0.92f * burstAlpha),
                            lightningCyan.copy(alpha = 0.65f * burstAlpha),
                            lightningViolet.copy(alpha = 0.35f * burstAlpha),
                            Color.Transparent
                        ),
                        center = centerMeet,
                        radius = burstRadius
                    ),
                    center = centerMeet,
                    radius = burstRadius
                )
            }
        }
    }
}

/**
 * Prominent glowing center Master Toggle Button ("NameDrop Android")
 */
@Composable
fun MasterNameDropToggleOrb(
    isActive: Boolean,
    rssiPasses: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val scale by animateFloatAsState(
        targetValue = if (isActive) 1.02f else 0.98f,
        animationSpec = spring(dampingRatio = 0.65f),
        label = "toggle_scale"
    )

    Box(
        modifier = modifier.size(230.dp),
        contentAlignment = Alignment.Center
    ) {
        if (isActive) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .scale(pulse)
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (rssiPasses) NeonCyan else NeonPurple).copy(alpha = 0.36f),
                            NeonCyan.copy(alpha = 0.14f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    center = center,
                    radius = radius
                )
                drawCircle(
                    brush = Brush.sweepGradient(listOf(NeonCyan, NeonPurple, AuraMagenta, NeonCyan)),
                    radius = radius * 0.84f,
                    center = center,
                    style = Stroke(width = 2.5.dp.toPx())
                )
            }
        }

        Surface(
            modifier = Modifier
                .size(182.dp)
                .scale(scale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = NeonCyan),
                    onClick = onToggle
                )
                .testTag("master_namedrop_toggle"),
            shape = CircleShape,
            color = if (isActive) GlassSurface.copy(alpha = 0.92f) else GlassSurface.copy(alpha = 0.62f),
            border = BorderStroke(
                width = if (isActive) 2.dp else 1.2.dp,
                brush = if (isActive) {
                    Brush.linearGradient(listOf(NeonCyan, NeonPurple))
                } else {
                    Brush.linearGradient(listOf(GlassBorder, GlassBorder))
                }
            ),
            tonalElevation = if (isActive) 12.dp else 2.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            if (isActive) {
                                listOf(
                                    NeonCyan.copy(alpha = 0.18f),
                                    NeonPurple.copy(alpha = 0.14f),
                                    VoidObsidian.copy(alpha = 0.55f)
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.05f),
                                    VoidObsidian.copy(alpha = 0.45f)
                                )
                            }
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(16.dp)
                ) {
                    Icon(
                        imageVector = if (isActive) Icons.Rounded.Sensors else Icons.Rounded.SensorsOff,
                        contentDescription = if (isActive) "NameDrop Active" else "NameDrop Off",
                        tint = if (isActive) NeonCyan else TextSecondary,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "NameDrop\nAndroid",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isActive) NeonCyan.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Text(
                            text = if (isActive) "NameDrop Active" else "NameDrop Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isActive) NeonCyan else TextSecondary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}
