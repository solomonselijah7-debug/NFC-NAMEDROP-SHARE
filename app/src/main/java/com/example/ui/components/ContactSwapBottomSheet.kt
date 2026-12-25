package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import kotlin.math.PI
import kotlin.math.sin

data class ContactCardPreviewModel(
    val displayName: String = "Maya Lin",
    val subtitleHandle: String = "@mayalin · Product Designer",
    val phoneNumber: String = "+1 (415) 555-0142",
    val email: String = "maya.lin@studio.dev",
    val avatarUri: String? = null,
    val avatarAccentIndex: Int = 0
)

enum class SwapExchangeAction {
    RECEIVE_ONLY,
    SHARE
}

private val AccentBlue = Color(0xFF0A84FF)
private val AccentSky = Color(0xFF5AC8FA)

private val AvatarGradients = listOf(
    listOf(Color(0xFF0A84FF), Color(0xFF5AC8FA)),
    listOf(Color(0xFF5E5CE6), Color(0xFFBF5AF2)),
    listOf(Color(0xFF30D158), Color(0xFF64D2FF)),
    listOf(Color(0xFFFF9F0A), Color(0xFFFF375F))
)

/**
 * Top-edge luminous light wave radiating from y = 0 when triggered.
 * Uses strictly clamped Canvas values and duration >= 250ms for universal Android compatibility.
 */
@Composable
fun TopEdgeContactWaveOverlay(
    triggerSeq: Long,
    modifier: Modifier = Modifier
) {
    val waveProgress = remember { Animatable(0f) }
    val context = LocalContext.current
    var soundPlayed by remember(triggerSeq) { mutableStateOf(false) }
    var activeMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeMediaPlayer?.release() }
            activeMediaPlayer = null
        }
    }

    LaunchedEffect(triggerSeq) {
        if (triggerSeq > 0L) {
            waveProgress.snapTo(0f)
            soundPlayed = false
            waveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = 2400, // Slow motion duration
                    easing = FastOutSlowInEasing
                )
            )
        } else {
            waveProgress.snapTo(0f)
            soundPlayed = false
        }
    }

    val p = waveProgress.value.coerceIn(0f, 1f)
    if (triggerSeq > 0L && p > 0.001f && p < 0.999f) {
        if (p >= 0.75f && !soundPlayed) {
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
            val fade = if (p < 0.80f) 1f else ((1f - p) / 0.20f).coerceIn(0f, 1f)

            val lightningCyan = Color(0xFF00FFFF)
            val lightningWhite = Color(0xFFFFFFFF)
            val lightningYellow = Color(0xFFE0F2FE)

            val leftPathPoints = mutableListOf<Offset>()
            val rightPathPoints = mutableListOf<Offset>()

            val topCenter = Offset(w * 0.5f, 0f)
            val topLeftCorner = Offset(0f, 0f)
            val topRightCorner = Offset(w, 0f)
            val midY = h * 0.5f

            when {
                p <= 0.35f -> {
                    val subP = (p / 0.35f).coerceIn(0f, 1f)
                    leftPathPoints.add(topCenter)
                    leftPathPoints.add(Offset(topCenter.x * (1f - subP), 0f))

                    rightPathPoints.add(topCenter)
                    rightPathPoints.add(Offset(topCenter.x + (w - topCenter.x) * subP, 0f))
                }
                p <= 0.75f -> {
                    val subP = ((p - 0.35f) / 0.40f).coerceIn(0f, 1f)
                    leftPathPoints.add(topCenter)
                    leftPathPoints.add(topLeftCorner)
                    leftPathPoints.add(Offset(0f, midY * subP))

                    rightPathPoints.add(topCenter)
                    rightPathPoints.add(topRightCorner)
                    rightPathPoints.add(Offset(w, midY * subP))
                }
                else -> {
                    val subP = ((p - 0.75f) / 0.25f).coerceIn(0f, 1f)
                    leftPathPoints.add(topCenter)
                    leftPathPoints.add(topLeftCorner)
                    leftPathPoints.add(Offset(0f, midY))
                    leftPathPoints.add(Offset(w * 0.5f * subP, midY))

                    rightPathPoints.add(topCenter)
                    rightPathPoints.add(topRightCorner)
                    rightPathPoints.add(Offset(w, midY))
                    rightPathPoints.add(Offset(w - (w * 0.5f * subP), midY))
                }
            }

            // Draw Left slow-motion lightning trail
            if (leftPathPoints.size >= 2) {
                for (i in 0 until leftPathPoints.size - 1) {
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(lightningWhite, lightningCyan, lightningYellow),
                            start = leftPathPoints[i],
                            end = leftPathPoints[i + 1]
                        ),
                        start = leftPathPoints[i],
                        end = leftPathPoints[i + 1],
                        strokeWidth = (9f * fade + 2f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Draw Right slow-motion lightning trail
            if (rightPathPoints.size >= 2) {
                for (i in 0 until rightPathPoints.size - 1) {
                    drawLine(
                        brush = Brush.linearGradient(
                            listOf(lightningWhite, lightningCyan, lightningYellow),
                            start = rightPathPoints[i],
                            end = rightPathPoints[i + 1]
                        ),
                        start = rightPathPoints[i],
                        end = rightPathPoints[i + 1],
                        strokeWidth = (9f * fade + 2f).dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Center convergence burst when approaching 1.0
            if (p >= 0.78f) {
                val burstP = (p - 0.78f) / 0.22f
                val radius = w * 0.3f * burstP
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White, lightningCyan.copy(alpha = 0.8f * (1f - burstP)), Color.Transparent),
                        center = Offset(w * 0.5f, h * 0.5f),
                        radius = radius
                    ),
                    center = Offset(w * 0.5f, h * 0.5f),
                    radius = radius
                )
            }
        }
    }
}

/**
 * Contact Card / Contact Swap Bottom Sheet with smooth slide-up & slide-down animations,
 * top-center circular avatar, contact name + optional subtitle/handle, phone & email info rows,
 * "Manage info in contact settings" link, and "Receive only" + "Share" exchange actions.
 */
@Composable
fun ContactSwapBottomSheet(
    visible: Boolean,
    contact: ContactCardPreviewModel,
    triggerWaveSeq: Long,
    onReceiveOnly: () -> Unit,
    onShare: () -> Unit,
    onManageSettings: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = isSystemInDarkTheme()
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color(0xFFFFFFFF)
    val rowBg = if (isDark) Color(0xFF2C2C2E) else Color(0xFFF2F2F7)
    val inkPrimary = if (isDark) Color(0xFFFFFFFF) else Color(0xFF000000)
    val inkSecondary = Color(0xFF8E8E93)
    val borderColor = if (isDark) Color(0xFF3A3A3C) else Color(0xFFE5E5EA)

    val subtleScale by animateFloatAsState(
        targetValue = if (visible) 1f else 0.88f,
        animationSpec = spring(
            dampingRatio = 0.70f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "sheet_scale"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Dimmed backdrop scrim (fade duration >= 250ms)
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)),
            exit = fadeOut(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
        }

        // Top-edge wave radiating cleanly during entrance
        TopEdgeContactWaveOverlay(triggerSeq = triggerWaveSeq)

        // Bottom-anchored Contact Card Sheet sliding upward smoothly & sliding down cleanly on dismiss
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    animationSpec = spring(
                        dampingRatio = 0.84f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    initialOffsetY = { fullHeight -> fullHeight }
                ) + fadeIn(
                    animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
                ),
                exit = slideOutVertically(
                    animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
                    targetOffsetY = { fullHeight -> fullHeight + 80 }
                ) + fadeOut(
                    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
                ),
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = cardBg,
                    border = BorderStroke(1.dp, borderColor),
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            val safeScale = subtleScale.coerceIn(0.90f, 1.05f)
                            scaleX = safeScale
                            scaleY = safeScale
                        }
                        .shadow(
                            elevation = 22.dp,
                            shape = RoundedCornerShape(28.dp),
                            spotColor = Color.Black.copy(alpha = 0.24f)
                        )
                        .testTag("contact_swap_bottom_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top grab handle
                        Box(
                            modifier = Modifier
                                .width(38.dp)
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(inkSecondary.copy(alpha = 0.36f))
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        // Circular profile/contact avatar at top center
                        val gradientColors = AvatarGradients[
                            contact.avatarAccentIndex.mod(AvatarGradients.size)
                        ]
                        Surface(
                            shape = CircleShape,
                            color = rowBg,
                            modifier = Modifier
                                .size(86.dp)
                                .shadow(10.dp, CircleShape, spotColor = AccentBlue.copy(alpha = 0.26f))
                                .border(3.dp, cardBg, CircleShape)
                                .testTag("contact_card_avatar")
                        ) {
                            if (!contact.avatarUri.isNullOrBlank()) {
                                AsyncImage(
                                    model = contact.avatarUri,
                                    contentDescription = "${contact.displayName} avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(CircleShape)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.linearGradient(gradientColors)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = extractInitials(contact.displayName),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Contact name
                        Text(
                            text = contact.displayName.ifBlank { "Unnamed Contact" },
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 23.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = inkPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("contact_card_name")
                        )

                        // Optional subtitle/handle below name
                        if (contact.subtitleHandle.isNotBlank()) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = contact.subtitleHandle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = inkSecondary,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("contact_card_subtitle")
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // Contact info rows (Phone + Email)
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ContactInfoRowCard(
                                icon = Icons.Rounded.Phone,
                                label = "Phone",
                                value = contact.phoneNumber.ifBlank { "Not set" },
                                containerColor = rowBg,
                                titleColor = inkSecondary,
                                valueColor = inkPrimary,
                                testTag = "contact_info_phone_row"
                            )
                            ContactInfoRowCard(
                                icon = Icons.Rounded.Email,
                                label = "Email",
                                value = contact.email.ifBlank { "Not set" },
                                containerColor = rowBg,
                                titleColor = inkSecondary,
                                valueColor = inkPrimary,
                                testTag = "contact_info_email_row"
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // "Manage info in contact settings" helper text link
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = onManageSettings)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("manage_contact_settings_link"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.manage_info_settings_link),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = AccentBlue
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Bottom action pills: "Receive only" and "Share"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onReceiveOnly,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(1.dp, borderColor),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = rowBg,
                                    contentColor = inkPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("contact_card_receive_only_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.receive_only_cta),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }

                            Button(
                                onClick = onShare,
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentBlue,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("contact_card_share_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SwapHoriz,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.share_cta),
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ContactInfoRowCard(
    icon: ImageVector,
    label: String,
    value: String,
    containerColor: Color,
    titleColor: Color,
    valueColor: Color,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(AccentBlue.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = AccentBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = titleColor
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = valueColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun extractInitials(fullName: String): String {
    val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "ND"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> "${parts.first().first().uppercaseChar()}${parts.last().first().uppercaseChar()}"
    }
}
