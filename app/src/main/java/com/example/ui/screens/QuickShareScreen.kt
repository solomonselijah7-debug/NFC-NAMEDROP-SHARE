package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Nfc
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ProximityTelemetry
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.RoseDecline
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian

@Composable
fun QuickShareScreen(
    isServiceRunning: Boolean,
    telemetry: ProximityTelemetry,
    armedPhotos: List<Uri>,
    onArmMedia: (List<Uri>, String) -> Unit,
    onRemoveArmedPhoto: (Uri) -> Unit,
    onClearArmedPhotos: () -> Unit,
    onToggleBroadcast: (Boolean) -> Unit,
    onLaunchQuickShare: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pendingBroadcastStart by remember { mutableStateOf(false) }

    val blePermissions = remember { buildQuickSharePermissions() }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        if (pendingBroadcastStart) {
            pendingBroadcastStart = false
            onToggleBroadcast(true)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        if (uris.isNotEmpty()) {
            onArmMedia(uris, "image/*")
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            onArmMedia(uris, "*/*")
        }
    }

    val isBroadcastingMedia = isServiceRunning && armedPhotos.isNotEmpty()
    val isBroadcasting = isServiceRunning && telemetry.isAdvertising

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.quick_share_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(R.string.quick_share_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = when {
                        isBroadcastingMedia -> EmeraldSignal.copy(alpha = 0.2f)
                        isBroadcasting -> NeonCyan.copy(alpha = 0.2f)
                        else -> Color.White.copy(alpha = 0.08f)
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            isBroadcastingMedia -> EmeraldSignal.copy(alpha = 0.55f)
                            isBroadcasting -> NeonCyan.copy(alpha = 0.45f)
                            else -> GlassBorder
                        }
                    )
                ) {
                    Text(
                        text = when {
                            isBroadcastingMedia -> "BROADCASTING"
                            isBroadcasting -> "BLE READY"
                            else -> "STANDBY"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = when {
                            isBroadcastingMedia -> EmeraldSignal
                            isBroadcasting -> NeonCyan
                            else -> TextSecondary
                        },
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            // Animated Bluetooth Discovery Radar Card
            Surface(
                shape = RoundedCornerShape(28.dp),
                color = GlassSurface.copy(alpha = 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (isBroadcastingMedia) NeonCyan.copy(alpha = 0.55f) else GlassBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickShareRadarVisual(
                        active = isServiceRunning,
                        broadcastingMedia = isBroadcastingMedia,
                        hasNearbyPeer = telemetry.nearbyPeerCount > 0 || telemetry.smoothedRssiDbm != null
                    )

                    Text(
                        text = when {
                            isBroadcastingMedia && telemetry.smoothedRssiDbm != null ->
                                "Peer detected at ${telemetry.smoothedRssiDbm} dBm — tap top edges!"
                            isBroadcastingMedia ->
                                "Broadcasting ${armedPhotos.size} item${if (armedPhotos.size == 1) "" else "s"} over Bluetooth"
                            isServiceRunning ->
                                "Bluetooth discovery active — pick photos to broadcast"
                            else ->
                                "Pick photos, then start Bluetooth broadcast"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusChipPill(
                            label = if (telemetry.isAdvertising) "Tx Active" else "Tx Idle",
                            active = telemetry.isAdvertising,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChipPill(
                            label = "${telemetry.nearbyPeerCount} Nearby",
                            active = telemetry.nearbyPeerCount > 0,
                            modifier = Modifier.weight(1f)
                        )
                        StatusChipPill(
                            label = telemetry.smoothedRssiDbm?.let { "$it dBm" } ?: "No Signal",
                            active = telemetry.rssiPasses,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Gallery Selection Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = GlassSurfaceElevated.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = "Selected media",
                                tint = NeonPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (armedPhotos.isEmpty()) {
                                    "Media Queue"
                                } else {
                                    "Media Queue (${armedPhotos.size})"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (armedPhotos.isNotEmpty()) {
                            TextButton(
                                onClick = onClearArmedPhotos,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("quick_share_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Clear selected media",
                                    tint = RoseDecline,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear", color = RoseDecline)
                            }
                        }
                    }

                    if (armedPhotos.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = Color.White.copy(alpha = 0.04f),
                            border = BorderStroke(1.dp, GlassBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 22.dp, horizontal = 16.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(30.dp)
                                )
                                Text(
                                    text = "No photos or files selected yet",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Uses the zero-permission Android Photo Picker",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(armedPhotos, key = { it.toString() }) { uri ->
                                Box(modifier = Modifier.size(92.dp)) {
                                    AsyncImage(
                                        model = uri,
                                        contentDescription = "Selected photo for Quick Share",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                    )
                                    IconButton(
                                        onClick = { onRemoveArmedPhoto(uri) },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(48.dp)
                                            .testTag("quick_share_remove_item")
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove item",
                                                tint = Color.White,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(1.25f)
                                .height(48.dp)
                                .testTag("quick_share_pick_photos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.quick_share_pick_photos),
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            modifier = Modifier
                                .weight(0.95f)
                                .height(48.dp)
                                .testTag("quick_share_pick_files_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AttachFile,
                                contentDescription = null,
                                tint = NeonPurple,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.quick_share_pick_files),
                                color = TextPrimary,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // Broadcast & System Share Actions
            Button(
                onClick = {
                    if (isServiceRunning) {
                        onToggleBroadcast(false)
                    } else {
                        val missing = blePermissions.any { perm ->
                            ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
                        }
                        if (missing) {
                            pendingBroadcastStart = true
                            permissionLauncher.launch(blePermissions)
                        } else {
                            onToggleBroadcast(true)
                        }
                    }
                },
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isServiceRunning) RoseDecline else NeonCyan,
                    contentColor = if (isServiceRunning) Color.White else VoidObsidian
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("quick_share_broadcast_button")
            ) {
                Icon(
                    imageVector = if (isServiceRunning) Icons.Rounded.StopCircle else Icons.AutoMirrored.Rounded.BluetoothSearching,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isServiceRunning) {
                        stringResource(R.string.quick_share_stop_broadcast)
                    } else {
                        stringResource(R.string.quick_share_start_broadcast)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            OutlinedButton(
                onClick = {
                    if (armedPhotos.isEmpty()) {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    } else {
                        onLaunchQuickShare()
                    }
                },
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.65f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("quick_share_system_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = null,
                    tint = NeonPurple,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.quick_share_open_system),
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
            }

            // NFC + BLE Tap Tip Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = NeonCyan.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Nfc,
                        contentDescription = "NFC ready",
                        tint = NeonCyan,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "NFC card emulation (HCE) is also armed while Name Drop is open. Tap phones top-to-top to share instantly over NFC or BLE.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickShareRadarVisual(
    active: Boolean,
    broadcastingMedia: Boolean,
    hasNearbyPeer: Boolean
) {
    val infiniteTransition = rememberInfiniteTransition(label = "quick_share_radar")
    val ring1 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring1"
    )
    val ring2 by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, delayMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ring2"
    )

    val ringColor = when {
        broadcastingMedia -> EmeraldSignal
        hasNearbyPeer -> NeonCyan
        active -> NeonCyan
        else -> NeonPurple
    }

    Box(
        modifier = Modifier.size(164.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxRadius = size.minDimension / 2f

            // Subtle concentric base rings
            drawCircle(
                color = ringColor.copy(alpha = if (active) 0.16f else 0.08f),
                radius = maxRadius * 0.92f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = ringColor.copy(alpha = if (active) 0.22f else 0.12f),
                radius = maxRadius * 0.66f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            if (active) {
                listOf(ring1, ring2).forEach { progress ->
                    val r = maxRadius * (0.34f + 0.62f * progress)
                    val a = (1f - progress) * 0.55f
                    drawCircle(
                        color = ringColor.copy(alpha = a),
                        radius = r,
                        center = center,
                        style = Stroke(width = (3f - 1.5f * progress).dp.toPx())
                    )
                }
            }
        }

        Surface(
            shape = CircleShape,
            color = if (active) ringColor.copy(alpha = 0.2f) else GlassSurfaceElevated,
            border = BorderStroke(
                width = 1.5.dp,
                brush = Brush.linearGradient(
                    if (active) listOf(ringColor, NeonPurple) else listOf(GlassBorder, GlassBorder)
                )
            ),
            modifier = Modifier.size(74.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (active) Icons.Rounded.Radar else Icons.AutoMirrored.Rounded.BluetoothSearching,
                    contentDescription = if (active) "Broadcasting over Bluetooth" else "Bluetooth standby",
                    tint = if (active) ringColor else TextSecondary,
                    modifier = Modifier.size(34.dp)
                )
            }
        }
    }
}

@Composable
private fun StatusChipPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) EmeraldSignal.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (active) EmeraldSignal.copy(alpha = 0.45f) else GlassBorder
        ),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) EmeraldSignal else TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
        )
    }
}

private fun buildQuickSharePermissions(): Array<String> {
    val perms = mutableListOf<String>()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        perms += Manifest.permission.BLUETOOTH_SCAN
        perms += Manifest.permission.BLUETOOTH_ADVERTISE
        perms += Manifest.permission.BLUETOOTH_CONNECT
    } else {
        perms += Manifest.permission.ACCESS_FINE_LOCATION
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        perms += Manifest.permission.POST_NOTIFICATIONS
    }
    return perms.toTypedArray()
}
