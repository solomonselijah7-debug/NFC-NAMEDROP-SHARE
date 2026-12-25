package com.example

import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.firebase.configureAppCheck
import com.example.data.model.DropRecord
import com.example.data.model.DropType
import com.example.data.model.IncomingDropPayload
import com.example.data.model.PosterStyle
import com.example.data.preferences.LocalPrefsRepository
import com.example.data.repository.NameDropRepository
import com.example.nfc.NameDropHceService
import com.example.nfc.NfcTapHelper
import com.example.service.NameDropRuntimeBus
import com.example.service.NameDropService
import com.example.ui.ActiveDropOutcome
import com.example.ui.components.ContactCardOverlay
import com.example.ui.theme.NameDropTheme
import com.example.util.ContactsHelper
import com.example.util.HapticsHelper
import com.example.util.QuickShareHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

/**
 * Translucent iOS-style floating prompt launched directly when the user taps:
 * Gallery -> Photo -> Share -> "NameDrop Share Android".
 * Arms the shared photos for BOTH NFC HCE and BLE advertising, listens with NFC Reader Mode,
 * and launches the slow-motion lightning + Quick Share / Contact Card overlay when tapped!
 */
class NameDropShareActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    private var sharedUris by mutableStateOf<List<Uri>>(emptyList())
    private var sharedMimeType by mutableStateOf("image/*")
    private var nfcState by mutableStateOf(NfcHardwareState.UNAVAILABLE)
    private var cachedSenderName by mutableStateOf("Nearby Android")
    private var holdPopupVisible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        extractAndArmShareIntent(intent)
        refreshNfcState()

        val prefsRepo = LocalPrefsRepository(applicationContext)
        val repository = NameDropRepository(applicationContext)

        setContent {
            NameDropTheme {
                val activeDrop by NameDropRuntimeBus.activeOverlayDrop.collectAsStateWithLifecycle()
                val telemetry by NameDropRuntimeBus.telemetry.collectAsStateWithLifecycle()
                val scope = rememberCoroutineScope()
                var outcome by remember { mutableStateOf(ActiveDropOutcome()) }

                LaunchedEffect(Unit) {
                    holdPopupVisible = true
                    val cached = prefsRepo.settingsFlow.firstOrNull()
                    val sender = cached?.cachedDisplayName?.takeIf { it.isNotBlank() }
                        ?: Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                        ?: "Nearby Phone"
                    cachedSenderName = sender
                    if (sharedUris.isNotEmpty()) {
                        NameDropHceService.setTemporaryMediaSharePayload(
                            senderName = sender,
                            mediaCount = sharedUris.size
                        )
                    }
                    // Start BLE foreground service so non-NFC phones or background proximity also trigger
                    runCatching { NameDropService.start(applicationContext) }
                }

                BackHandler {
                    if (activeDrop != null) {
                        NameDropRuntimeBus.dismissOverlay()
                    } else {
                        closeSharePrompt()
                    }
                }

                val currentDrop = activeDrop
                if (currentDrop != null) {
                    ContactCardOverlay(
                        payload = currentDrop,
                        outcome = outcome,
                        onReceiveContact = { contactDrop, isSwap ->
                            scope.launch {
                                val res = ContactsHelper.saveContactToDevice(
                                    context = this@NameDropShareActivity,
                                    displayName = contactDrop.peerName,
                                    phoneNumber = contactDrop.peerPhone,
                                    email = contactDrop.peerEmail,
                                    socialHandle = contactDrop.peerSocial,
                                    tagline = contactDrop.peerTagline
                                )
                                val uid = Firebase.auth.currentUser?.uid
                                val docId = if (uid != null) {
                                    repository.recordDrop(
                                        DropRecord(
                                            userId = uid,
                                            peerName = contactDrop.peerName,
                                            peerPhone = contactDrop.peerPhone,
                                            peerEmail = contactDrop.peerEmail,
                                            peerSocial = contactDrop.peerSocial,
                                            peerTagline = contactDrop.peerTagline,
                                            peerPosterStyle = contactDrop.posterStyle.name,
                                            dropType = if (isSwap) DropType.CONTACT_SWAPPED.name else DropType.CONTACT_RECEIVED.name,
                                            rssiDbm = contactDrop.rssiDbm.toLong(),
                                            topEdgeScore = contactDrop.topEdgeScore.toDouble(),
                                            savedToContacts = res.isSuccess,
                                            note = if (isSwap) "Swapped via NFC Share" else "Received via NFC Share"
                                        )
                                    ).getOrNull()
                                } else null

                                outcome = ActiveDropOutcome(
                                    dropId = docId,
                                    rawContactId = res.getOrNull(),
                                    received = true,
                                    swapped = isSwap,
                                    statusBanner = if (res.isSuccess) {
                                        "Saved ${contactDrop.peerName} to Contacts"
                                    } else {
                                        "Accepted ${contactDrop.peerName}"
                                    }
                                )
                            }
                        },
                        onUnreceiveOrDeclineContact = {
                            scope.launch {
                                outcome.rawContactId?.let {
                                    ContactsHelper.removeSavedContact(this@NameDropShareActivity, it)
                                }
                                NameDropRuntimeBus.dismissOverlay()
                                closeSharePrompt()
                            }
                        },
                        onAcceptPhotos = { photoDrop ->
                            val urisToSend = if (photoDrop.photoUris.isNotEmpty()) {
                                photoDrop.photoUris
                            } else {
                                sharedUris
                            }
                            if (urisToSend.isNotEmpty()) {
                                QuickShareHelper.launchQuickShareHandoff(
                                    context = this@NameDropShareActivity,
                                    uris = urisToSend,
                                    mimeType = photoDrop.mimeType.ifBlank { sharedMimeType }
                                )
                                NameDropRuntimeBus.clearArmedPhotos()
                            }
                            NameDropRuntimeBus.dismissOverlay()
                            closeSharePrompt()
                        },
                        onDismiss = {
                            NameDropRuntimeBus.dismissOverlay()
                            closeSharePrompt()
                        }
                    )
                } else {
                    HoldNearNfcSheet(
                        visible = holdPopupVisible,
                        sharedUris = sharedUris,
                        nfcState = nfcState,
                        blePeerRssi = telemetry.smoothedRssiDbm,
                        onOpenNfcSettings = {
                            runCatching { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) }
                        },
                        onOpenSystemQuickShare = {
                            if (sharedUris.isNotEmpty()) {
                                QuickShareHelper.launchQuickShareHandoff(
                                    context = this@NameDropShareActivity,
                                    uris = sharedUris,
                                    mimeType = sharedMimeType
                                )
                            }
                            closeSharePrompt()
                        },
                        onSimulateOrTest = {
                            val now = System.currentTimeMillis()
                            HapticsHelper.playNameDropPulse(this@NameDropShareActivity)
                            NameDropRuntimeBus.triggerDropOverlay(
                                IncomingDropPayload.PhotoDrop(
                                    id = "share_preview_$now",
                                    senderName = "Nearby Phone",
                                    photoUris = sharedUris,
                                    photoCount = sharedUris.size.coerceAtLeast(1),
                                    mimeType = sharedMimeType,
                                    summaryLabel = "${sharedUris.size} photo${if (sharedUris.size == 1) "" else "s"} ready to send",
                                    rssiDbm = -24,
                                    topEdgeScore = 1.0f,
                                    requiresUnlock = false,
                                    isOutgoingHandoff = true,
                                    triggeredAtMs = now,
                                    isDemo = false
                                )
                            )
                        },
                        onCancel = { closeSharePrompt() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NameDropRuntimeBus.setAppInForeground(true)
        refreshNfcState()
        NfcTapHelper.enableReaderMode(this, this)
    }

    override fun onPause() {
        super.onPause()
        NameDropRuntimeBus.setAppInForeground(false)
        NfcTapHelper.disableReaderMode(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        NameDropHceService.restoreContactPayload()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractAndArmShareIntent(intent)
        if (sharedUris.isNotEmpty()) {
            NameDropHceService.setTemporaryMediaSharePayload(
                senderName = cachedSenderName,
                mediaCount = sharedUris.size
            )
        }
    }

    override fun onTagDiscovered(tag: Tag?) {
        val result = NfcTapHelper.exchangeWithPeer(tag)
        result.onSuccess { peer ->
            val now = System.currentTimeMillis()
            runOnUiThread {
                HapticsHelper.playNameDropPulse(this)
                val payload = if (sharedUris.isNotEmpty()) {
                    IncomingDropPayload.PhotoDrop(
                        id = "nfc_share_out_$now",
                        senderName = peer.name.ifBlank { "Nearby NFC Device" },
                        photoUris = sharedUris,
                        photoCount = sharedUris.size,
                        mimeType = sharedMimeType,
                        summaryLabel = "${sharedUris.size} item${if (sharedUris.size == 1) "" else "s"} ready to share with ${peer.name}",
                        rssiDbm = -22,
                        topEdgeScore = 1.0f,
                        requiresUnlock = false,
                        isOutgoingHandoff = true,
                        triggeredAtMs = now,
                        isDemo = false
                    )
                } else {
                    NameDropHceService.toIncomingDropPayload(peer, nowMs = now)
                }
                NameDropRuntimeBus.triggerDropOverlay(payload)
            }
        }.onFailure {
            runOnUiThread {
                Toast.makeText(
                    this,
                    getString(R.string.nfc_connection_dropped),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun refreshNfcState() {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(this) }.getOrNull()
        nfcState = when {
            adapter == null -> NfcHardwareState.UNAVAILABLE
            adapter.isEnabled -> NfcHardwareState.ENABLED
            else -> NfcHardwareState.DISABLED
        }
    }

    @Suppress("DEPRECATION")
    private fun extractAndArmShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) uris.add(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris.addAll(list)
            }
        }
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        if (uris.isNotEmpty()) {
            sharedUris = uris.toList()
            sharedMimeType = intent.type ?: "image/*"
            NameDropRuntimeBus.setArmedPhotos(sharedUris, sharedMimeType)
        }
    }

    private fun closeSharePrompt() {
        NameDropHceService.restoreContactPayload()
        finish()
    }
}

private enum class NfcHardwareState {
    ENABLED,
    DISABLED,
    UNAVAILABLE
}

@Composable
private fun HoldNearNfcSheet(
    visible: Boolean,
    sharedUris: List<Uri>,
    nfcState: NfcHardwareState,
    blePeerRssi: Int?,
    onOpenNfcSettings: () -> Unit,
    onOpenSystemQuickShare: () -> Unit,
    onSimulateOrTest: () -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val infinite = rememberInfiniteTransition(label = "nfc_hold_pulse")
    val ring1 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1900, delayMillis = 950, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.48f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onCancel
            )
    ) {
        // Subtle top-edge beacon aura pulling the user's eye up to the NFC/camera bar
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
        ) {
            val w = size.width
            val topCenter = Offset(w * 0.5f, 0f)
            val r = w * (0.28f + 0.14f * ring1)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF38BDF8).copy(alpha = 0.55f * (1f - ring1 * 0.4f)),
                        Color(0xFF0A84FF).copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = topCenter,
                    radius = r
                ),
                center = topCenter,
                radius = r
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            contentAlignment = Alignment.BottomCenter
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = fadeIn(tween(220)) + scaleIn(
                    initialScale = 0.90f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                ) + slideInVertically(
                    animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMediumLow),
                    initialOffsetY = { it / 2 }
                ),
                exit = fadeOut(tween(180))
            ) {
                Surface(
                    shape = RoundedCornerShape(34.dp),
                    color = Color(0xFF141824).copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .shadow(28.dp, RoundedCornerShape(34.dp), spotColor = Color(0xFF0A84FF).copy(alpha = 0.35f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        )
                        .testTag("hold_near_nfc_sheet")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .width(40.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(Color.White.copy(alpha = 0.28f))
                            )
                            IconButton(
                                onClick = onCancel,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .size(48.dp)
                                    .testTag("share_prompt_close_btn")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Cancel",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Pulsing NFC icon halo
                        Box(
                            modifier = Modifier.size(116.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val c = Offset(size.width / 2f, size.height / 2f)
                                val maxR = size.minDimension / 2f
                                listOf(ring1, ring2).forEach { p ->
                                    drawCircle(
                                        color = Color(0xFF38BDF8).copy(alpha = (1f - p) * 0.65f),
                                        radius = maxR * (0.38f + 0.62f * p),
                                        center = c,
                                        style = Stroke(width = 2.5.dp.toPx())
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color(0xFF0A84FF).copy(alpha = 0.22f),
                                border = BorderStroke(1.5.dp, Color(0xFF5AC8FA).copy(alpha = 0.8f)),
                                modifier = Modifier.size(64.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Nfc,
                                        contentDescription = "Hold near NFC device",
                                        tint = Color.White,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.hold_near_nfc_title),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = stringResource(R.string.hold_near_nfc_body),
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = Color.White.copy(alpha = 0.78f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )

                        Spacer(modifier = Modifier.height(14.dp))

                        // Live NFC / BLE readiness pill
                        val pillColor = when {
                            nfcState == NfcHardwareState.ENABLED -> Color(0xFF30D158)
                            blePeerRssi != null -> Color(0xFF38BDF8)
                            nfcState == NfcHardwareState.DISABLED -> Color(0xFFFF9F0A)
                            else -> Color(0xFF5AC8FA)
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = pillColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .clickable(enabled = nfcState == NfcHardwareState.DISABLED) {
                                    onOpenNfcSettings()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (nfcState == NfcHardwareState.ENABLED) {
                                        Icons.Rounded.Nfc
                                    } else {
                                        Icons.Rounded.Sensors
                                    },
                                    contentDescription = null,
                                    tint = pillColor,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        nfcState == NfcHardwareState.ENABLED -> "NFC Ready • Hold Top Edges Together"
                                        nfcState == NfcHardwareState.DISABLED -> "NFC is Off • Tap to Enable NFC"
                                        blePeerRssi != null -> "Nearby Phone Found ($blePeerRssi dBm)"
                                        else -> "Bluetooth Proximity Ready"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = pillColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (sharedUris.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(sharedUris.take(6)) { uri ->
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Photo queued to share",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${sharedUris.size} item${if (sharedUris.size == 1) "" else "s"} ready to send",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.6f)
                            )
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        Button(
                            onClick = onOpenSystemQuickShare,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color(0xFF0A0F1C)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("share_prompt_quick_share_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Send with Quick Share Now",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedButton(
                            onClick = onSimulateOrTest,
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("share_prompt_preview_tap_btn")
                        ) {
                            Text(
                                text = "Preview Tap Overlay",
                                color = Color.White.copy(alpha = 0.9f),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}
