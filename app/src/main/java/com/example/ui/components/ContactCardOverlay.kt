package com.example.ui.components

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.IncomingDropPayload
import com.example.ui.ActiveDropOutcome
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RoseDecline
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val SheetWhite = Color(0xFFFFFFFF)
private val SheetSoftBg = Color(0xFFF3F7FC)
private val SheetInk = Color(0xFF111827)
private val SheetMuted = Color(0xFF64748B)
private val SheetBlue = Color(0xFF2888F2)
private val SheetOutline = Color(0xFFD5E1F0)
private val SheetSuccessBg = Color(0xFFE8F8F0)
private val SheetSuccessText = Color(0xFF0F764A)
private val SheetAmberBg = Color(0xFFFFF7E6)
private val SheetAmberAccent = Color(0xFFB45309)

@Composable
fun ContactCardOverlay(
    payload: IncomingDropPayload,
    outcome: ActiveDropOutcome,
    onReceiveContact: (IncomingDropPayload.ContactDrop, Boolean) -> Unit,
    onUnreceiveOrDeclineContact: (IncomingDropPayload.ContactDrop) -> Unit,
    onAcceptPhotos: (IncomingDropPayload.PhotoDrop) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var isUnlocked by remember(payload.id) { mutableStateOf(!payload.requiresUnlock) }
    var showFallbackPinSheet by remember(payload.id) { mutableStateOf(false) }
    var lockError by remember(payload.id) { mutableStateOf<String?>(null) }
    var cardVisible by remember(payload.triggeredAtMs) { mutableStateOf(false) }

    val triggerUnlockPrompt = {
        requestDeviceUnlock(
            context = context,
            onUnlocked = {
                isUnlocked = true
                lockError = null
            },
            onFallbackPinNeeded = {
                showFallbackPinSheet = true
            },
            onError = { msg ->
                lockError = msg
            }
        )
    }

    LaunchedEffect(payload.id, payload.requiresUnlock) {
        if (payload.requiresUnlock) {
            isUnlocked = false
        }
    }

    // Slow-motion pacing: let the lightning bars slide from camera bar -> corners -> down side edges,
    // play the charging chime at ~1728ms, and then spring-scale the Contact Card into view
    LaunchedEffect(payload.triggeredAtMs) {
        cardVisible = false
        delay(1730L)
        cardVisible = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        // Bottom-anchored crisp white floating card matching the reference video & business card image
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = cardVisible,
                enter = fadeIn(tween(240)) + scaleIn(
                    initialScale = 0.86f,
                    animationSpec = spring(
                        dampingRatio = 0.70f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + slideInVertically(
                    animationSpec = spring(
                        dampingRatio = 0.76f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    initialOffsetY = { it / 2 }
                ),
                modifier = Modifier
                    .widthIn(max = 500.dp)
                    .fillMaxWidth()
            ) {
                val isContactDrop = payload is IncomingDropPayload.ContactDrop
                Surface(
                    shape = RoundedCornerShape(36.dp),
                    color = if (isContactDrop) Color(0xFF0E1322) else SheetWhite,
                    border = BorderStroke(
                        1.dp,
                        if (isContactDrop) Color.White.copy(alpha = 0.22f) else Color(0xFFDCEBFF)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .shadow(
                            elevation = 28.dp,
                            shape = RoundedCornerShape(36.dp),
                            spotColor = Color(0xFF0F172A).copy(alpha = 0.40f)
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (payload) {
                            is IncomingDropPayload.ContactDrop -> {
                                val modeTag = if (payload.isDemo) "DEMO" else "NameDrop • ${payload.rssiDbm} dBm"

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    ContactCardPoster(
                                        displayName = payload.peerName,
                                        phoneNumber = payload.peerPhone,
                                        email = payload.peerEmail,
                                        socialHandle = payload.peerSocial,
                                        tagline = payload.peerTagline,
                                        posterStyle = payload.posterStyle,
                                        badgeLabel = modeTag,
                                        shareToken = "${(payload.topEdgeScore * 100).roundToInt()}% MATCH"
                                    )

                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(top = 6.dp, end = 6.dp)
                                            .size(48.dp)
                                            .testTag("overlay_close_button")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(Color.White.copy(alpha = 0.22f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Close overlay",
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp)
                                        .padding(top = 12.dp, bottom = 18.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (outcome.statusBanner != null) {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = SheetSuccessBg,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = null,
                                                    tint = SheetSuccessText,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = outcome.statusBanner,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = SheetSuccessText,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = !isUnlocked,
                                        enter = fadeIn(),
                                        exit = fadeOut()
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(20.dp),
                                            color = SheetAmberBg,
                                            border = BorderStroke(1.dp, SheetAmberAccent.copy(alpha = 0.35f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(16.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Lock,
                                                    contentDescription = "Device locked",
                                                    tint = SheetAmberAccent,
                                                    modifier = Modifier.size(28.dp)
                                                )
                                                Text(
                                                    text = stringResource(R.string.unlock_to_receive),
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = SheetInk,
                                                    textAlign = TextAlign.Center
                                                )
                                                Text(
                                                    text = "Preview visible over lock screen. Unlock to enable Receive, Swap, and Decline.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = SheetMuted,
                                                    textAlign = TextAlign.Center
                                                )
                                                if (lockError != null) {
                                                    Text(
                                                        text = lockError.orEmpty(),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = RoseDecline,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                                Button(
                                                    onClick = triggerUnlockPrompt,
                                                    shape = RoundedCornerShape(999.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = SheetInk,
                                                        contentColor = SheetWhite
                                                    ),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(48.dp)
                                                        .testTag("unlock_device_button")
                                                ) {
                                                    Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Unlock with Biometrics / PIN", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }

                                    AnimatedVisibility(
                                        visible = isUnlocked,
                                        enter = fadeIn() + slideInVertically { it / 3 }
                                    ) {
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (!outcome.received) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Button(
                                                        onClick = { onReceiveContact(payload, false) },
                                                        shape = RoundedCornerShape(999.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = Color.White.copy(alpha = 0.16f),
                                                            contentColor = Color.White
                                                        ),
                                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(52.dp)
                                                            .testTag("overlay_receive_button")
                                                    ) {
                                                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = stringResource(R.string.receive_cta),
                                                            fontWeight = FontWeight.SemiBold,
                                                            maxLines = 1
                                                        )
                                                    }

                                                    Button(
                                                        onClick = { onReceiveContact(payload, true) },
                                                        shape = RoundedCornerShape(999.dp),
                                                        colors = ButtonDefaults.buttonColors(
                                                            containerColor = Color.White,
                                                            contentColor = Color(0xFF0A0F1C)
                                                        ),
                                                        modifier = Modifier
                                                            .weight(1f)
                                                            .height(52.dp)
                                                            .testTag("overlay_swap_button")
                                                    ) {
                                                        Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        Text(
                                                            text = stringResource(R.string.swap_cta),
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                    }
                                                }
                                            }

                                            OutlinedButton(
                                                onClick = { onUnreceiveOrDeclineContact(payload) },
                                                shape = RoundedCornerShape(999.dp),
                                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.20f)),
                                                colors = ButtonDefaults.outlinedButtonColors(
                                                    contentColor = if (outcome.received) RoseDecline else Color.White.copy(alpha = 0.78f)
                                                ),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .testTag("overlay_decline_unreceive_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (outcome.received) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.Close,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (outcome.received) {
                                                        stringResource(R.string.unreceive_cta)
                                                    } else {
                                                        stringResource(R.string.decline_cta)
                                                    },
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }

                                            if (outcome.received) {
                                                TextButton(
                                                    onClick = onDismiss,
                                                    modifier = Modifier.align(Alignment.CenterHorizontally)
                                                ) {
                                                    Text("Done", color = SheetBlue, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            is IncomingDropPayload.PhotoDrop -> {
                                // Crisp white Quick Share bottom sheet matching 0:19–0:27 of reference video
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 18.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.align(Alignment.Center),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Share,
                                                contentDescription = null,
                                                tint = SheetBlue,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Quick Share",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = SheetInk,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        IconButton(
                                            onClick = onDismiss,
                                            modifier = Modifier
                                                .align(Alignment.CenterEnd)
                                                .size(48.dp)
                                                .testTag("overlay_close_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Close",
                                                tint = SheetMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = if (payload.isOutgoingHandoff) {
                                            "Ready to share with ${payload.senderName}"
                                        } else {
                                            "${payload.senderName} is sharing with you"
                                        },
                                        style = MaterialTheme.typography.titleLarge,
                                        color = SheetInk,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )

                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = SheetSoftBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            if (payload.photoUris.isNotEmpty()) {
                                                LazyRow(
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    items(payload.photoUris) { uri ->
                                                        AsyncImage(
                                                            model = uri,
                                                            contentDescription = "Media queued for Quick Share",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier
                                                                .size(96.dp)
                                                                .clip(RoundedCornerShape(14.dp))
                                                        )
                                                    }
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(64.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(Color(0xFFDCEBFF)),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PhotoLibrary,
                                                        contentDescription = "Photo drop",
                                                        tint = SheetBlue,
                                                        modifier = Modifier.size(30.dp)
                                                    )
                                                }
                                            }

                                            Text(
                                                text = payload.summaryLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = SheetMuted,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = onDismiss,
                                            shape = RoundedCornerShape(999.dp),
                                            border = BorderStroke(1.dp, SheetOutline),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                        ) {
                                            Text("Decline", color = SheetInk, fontWeight = FontWeight.SemiBold)
                                        }

                                        Button(
                                            onClick = { onAcceptPhotos(payload) },
                                            shape = RoundedCornerShape(999.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SheetInk,
                                                contentColor = SheetWhite
                                            ),
                                            modifier = Modifier
                                                .weight(1.25f)
                                                .height(48.dp)
                                                .testTag("accept_photos_button")
                                        ) {
                                            Text(
                                                text = when {
                                                    payload.isDemo -> "Accept (Demo)"
                                                    payload.isOutgoingHandoff -> "Quick Share"
                                                    else -> "Accept"
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Top-Edge NameDrop Wave rendered edge-to-edge from y = 0 directly above the backdrop and rising sheet
        NameDropWaveOverlay(
            triggerTimestamp = payload.triggeredAtMs,
            ambientMode = false
        )

        if (showFallbackPinSheet) {
            SimulatedPinUnlockModal(
                onUnlocked = {
                    showFallbackPinSheet = false
                    isUnlocked = true
                    lockError = null
                },
                onDismiss = { showFallbackPinSheet = false }
            )
        }
    }
}

@Composable
private fun SimulatedPinUnlockModal(
    onUnlocked: () -> Unit,
    onDismiss: () -> Unit
) {
    var entered by remember { mutableStateOf("") }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = GlassSurfaceElevated,
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
            modifier = Modifier
                .padding(24.dp)
                .widthIn(max = 360.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Verify Device PIN",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "No hardware biometric is enrolled on this device/emulator. Enter any 4 digits to simulate lock-screen unlock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(4) { idx ->
                        val filled = idx < entered.length
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (filled) NeonCyan else GlassSurface,
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier.size(16.dp)
                        ) {}
                    }
                }

                val rows = listOf(
                    listOf("1", "2", "3"),
                    listOf("4", "5", "6"),
                    listOf("7", "8", "9"),
                    listOf("C", "0", "OK")
                )
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        row.forEach { key ->
                            OutlinedButton(
                                onClick = {
                                    when (key) {
                                        "C" -> entered = ""
                                        "OK" -> if (entered.length >= 4) onUnlocked()
                                        else -> {
                                            if (entered.length < 4) {
                                                entered += key
                                                if (entered.length == 4) onUnlocked()
                                            }
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("pin_key_$key")
                            ) {
                                Text(key, color = TextPrimary, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                TextButton(onClick = onDismiss) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
private fun requestDeviceUnlock(
    context: Context,
    onUnlocked: () -> Unit,
    onFallbackPinNeeded: () -> Unit,
    onError: (String) -> Unit
) {
    val activity = context as? Activity
    val keyguardManager = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null && keyguardManager?.isKeyguardLocked == true) {
        keyguardManager.requestDismissKeyguard(
            activity,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    onUnlocked()
                }

                override fun onDismissCancelled() {
                    onError("Unlock cancelled.")
                }

                override fun onDismissError() {
                    onFallbackPinNeeded()
                }
            }
        )
        return
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val biometricManager = context.getSystemService(BiometricManager::class.java)
        val canAuth = biometricManager?.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        ) ?: BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED

        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            onFallbackPinNeeded()
            return
        }

        val prompt = BiometricPrompt.Builder(context)
            .setTitle("Unlock NameDrop")
            .setSubtitle("Verify identity to receive or decline this Contact Card")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        prompt.authenticate(
            CancellationSignal(),
            context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    if (errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_NOT_PRESENT ||
                        errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_DEVICE_CREDENTIAL
                    ) {
                        onFallbackPinNeeded()
                    } else {
                        onError(errString?.toString() ?: "Authentication cancelled")
                    }
                }
            }
        )
    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val prompt = BiometricPrompt.Builder(context)
            .setTitle("Unlock NameDrop")
            .setSubtitle("Verify identity to receive Contact Card")
            .setDeviceCredentialAllowed(true)
            .build()
        prompt.authenticate(
            CancellationSignal(),
            context.mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                    onUnlocked()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                    onFallbackPinNeeded()
                }
            }
        )
    } else {
        onFallbackPinNeeded()
    }
}
