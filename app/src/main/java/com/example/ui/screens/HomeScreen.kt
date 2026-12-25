package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.model.ProximityTelemetry
import com.example.data.preferences.LocalNameDropSettings
import com.example.ui.components.MasterNameDropToggleOrb
import com.example.ui.theme.AmberGate
import com.example.ui.theme.EmeraldSignal
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPurple
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.VoidObsidian
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    isServiceRunning: Boolean,
    settings: LocalNameDropSettings,
    telemetry: ProximityTelemetry,
    armedPhotos: List<Uri>,
    onToggleService: (Boolean) -> Unit,
    onUpdateRssiThreshold: (Int) -> Unit,
    onUpdateStrictSensor: (Boolean) -> Unit,
    onArmMedia: (List<Uri>, String) -> Unit,
    onClearArmedPhotos: () -> Unit,
    onLaunchQuickShare: () -> Unit,
    onSimulateUnlocked: () -> Unit,
    onSimulateLocked: () -> Unit,
    onSimulatePhotoDrop: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val liveModeActive = isServiceRunning || settings.serviceEnabled
    var missingPermissionsCount by remember { mutableStateOf(countMissingPermissions(context)) }
    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var launchQuickShareAfterPick by remember { mutableStateOf(false) }

    val runtimePermissions = remember { buildRequiredPermissionsArray() }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        missingPermissionsCount = countMissingPermissions(context)
        if (liveModeActive) {
            com.example.service.NameDropService.start(context)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 8)
    ) { uris ->
        val openShare = launchQuickShareAfterPick
        launchQuickShareAfterPick = false
        if (uris.isNotEmpty()) {
            onArmMedia(uris, "image/*")
            if (openShare) {
                com.example.util.QuickShareHelper.launchQuickShareHandoff(
                    context = context,
                    uris = uris,
                    mimeType = "image/*"
                )
            }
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

    LaunchedEffect(Unit) {
        missingPermissionsCount = countMissingPermissions(context)
        hasOverlayPermission = Settings.canDrawOverlays(context)
        if (missingPermissionsCount > 0) {
            permissionLauncher.launch(runtimePermissions)
        }
    }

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
            // Permissions readiness strip
            if (missingPermissionsCount > 0 || !hasOverlayPermission) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = AmberGate.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, AmberGate.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = AmberGate,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Background Permissions Setup",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (missingPermissionsCount > 0) {
                                Button(
                                    onClick = { permissionLauncher.launch(runtimePermissions) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberGate,
                                        contentColor = VoidObsidian
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_permissions_button")
                                ) {
                                    Text("Grant BLE & Contacts ($missingPermissionsCount)", maxLines = 1)
                                }
                            }
                            if (!hasOverlayPermission) {
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                        context.startActivity(intent)
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, AmberGate.copy(alpha = 0.7f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("grant_overlay_button")
                                ) {
                                    Icon(Icons.Rounded.Layers, contentDescription = null, tint = AmberGate, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Overlay Popup", color = AmberGate, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Centerpiece Master Toggle Orb
            MasterNameDropToggleOrb(
                isActive = liveModeActive,
                rssiPasses = telemetry.rssiPasses,
                onToggle = {
                    val target = !liveModeActive
                    if (target && missingPermissionsCount > 0) {
                        permissionLauncher.launch(runtimePermissions)
                    }
                    onToggleService(target)
                }
            )

            // Live Top Camera-Bar Proximity Gate HUD
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = GlassSurface.copy(alpha = 0.80f),
                border = BorderStroke(
                    1.dp,
                    if (liveModeActive) NeonCyan.copy(alpha = 0.45f) else GlassBorder
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Bluetooth,
                                contentDescription = null,
                                tint = if (liveModeActive) NeonCyan else TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (liveModeActive) {
                                    "Live Proximity Gate"
                                } else {
                                    "Top-to-Top Proximity Gate"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = (when {
                                telemetry.rssiPasses -> EmeraldSignal
                                telemetry.smoothedRssiDbm != null -> NeonCyan
                                else -> NeonPurple
                            }).copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = telemetry.smoothedRssiDbm?.let { "Peer Found: $it dBm" } ?: "No Peer",
                                style = MaterialTheme.typography.labelSmall,
                                color = when {
                                    telemetry.rssiPasses -> EmeraldSignal
                                    telemetry.smoothedRssiDbm != null -> NeonCyan
                                    else -> NeonPurple
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = telemetry.gateStatusReason,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Text(
                        text = "Both phones must have NameDrop Active ON (even minimized in background).",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )

                    LinearProgressIndicator(
                        progress = { telemetry.topEdgeScore },
                        color = if (telemetry.rssiPasses) NeonCyan else NeonPurple,
                        trackColor = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GateSensorPill(
                            label = "RSSI ≥ ${settings.rssiThresholdDbm} dBm",
                            active = telemetry.rssiPasses,
                            modifier = Modifier.weight(1f)
                        )
                        GateSensorPill(
                            label = "Pitch ${telemetry.pitchDegrees.roundToInt()}°",
                            active = telemetry.orientationAligned,
                            modifier = Modifier.weight(0.85f)
                        )
                        GateSensorPill(
                            label = if (telemetry.isAdvertising) "BLE Tx ON" else "BLE Tx OFF",
                            active = telemetry.isAdvertising,
                            modifier = Modifier.weight(0.85f)
                        )
                    }

                    // Calibration controls
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Close-Range BLE Trigger (Primary)",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                            Text(
                                text = "${settings.rssiThresholdDbm} dBm",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                        Slider(
                            value = settings.rssiThresholdDbm.toFloat(),
                            onValueChange = { onUpdateRssiThreshold(it.roundToInt()) },
                            valueRange = -70f..-30f,
                            colors = SliderDefaults.colors(
                                thumbColor = NeonCyan,
                                activeTrackColor = NeonCyan
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Strict Top Proximity Sensor Lock",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = "Off by default — BLE close range triggers smoothly at 20°–45° tilt",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = settings.strictTopEdgeSensor,
                            onCheckedChange = onUpdateStrictSensor,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = VoidObsidian,
                                checkedTrackColor = NeonCyan
                            )
                        )
                    }
                }
            }

            // Real Live Mode: Photos & Files Quick Share Bridge Card
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = GlassSurface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, GlassBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = NeonPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Quick Share Photo Bridge",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                        }
                        if (armedPhotos.isNotEmpty()) {
                            IconButton(
                                onClick = onClearArmedPhotos,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear armed media", tint = TextSecondary)
                            }
                        }
                    }

                    Text(
                        text = if (armedPhotos.isEmpty()) {
                            "Tap Arm Photos (or Share from Google Photos -> NameDrop Android). Keep NameDrop Active on both phones and touch top edges, or tap Quick Share."
                        } else {
                            "${armedPhotos.size} item${if (armedPhotos.size == 1) "" else "s"} armed! Touch top edges to play wave + Quick Share, or tap Quick Share now."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    if (armedPhotos.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(armedPhotos) { uri ->
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Armed media thumbnail",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                launchQuickShareAfterPick = false
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("pick_photos_button")
                        ) {
                            Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Arm Photos", color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = { filePickerLauncher.launch(arrayOf("*/*")) },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.6f)),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier
                                .weight(0.78f)
                                .height(48.dp)
                                .testTag("pick_files_button")
                        ) {
                            Icon(Icons.Rounded.AttachFile, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("Files", color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                if (armedPhotos.isNotEmpty()) {
                                    onLaunchQuickShare()
                                } else {
                                    launchQuickShareAfterPick = true
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NeonCyan,
                                contentColor = VoidObsidian
                            ),
                            modifier = Modifier
                                .weight(1.15f)
                                .height(48.dp)
                                .testTag("quick_share_handoff_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Quick Share", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }

            // Strictly Separated Demo Mode (Active ONLY when Main Toggle is OFF)
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = GlassSurfaceElevated.copy(alpha = if (liveModeActive) 0.45f else 0.85f),
                border = BorderStroke(
                    1.dp,
                    if (liveModeActive) GlassBorder else NeonPurple.copy(alpha = 0.45f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircleOutline,
                                contentDescription = null,
                                tint = if (liveModeActive) TextMuted else NeonPurple,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Offline Demo Mode (Preview Only)",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (liveModeActive) TextSecondary else TextPrimary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = (if (liveModeActive) TextMuted else NeonPurple).copy(alpha = 0.18f)
                        ) {
                            Text(
                                text = if (liveModeActive) "PAUSED (LIVE ON)" else "OFFLINE",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (liveModeActive) TextMuted else NeonPurple,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (liveModeActive) {
                        Text(
                            text = "Real Live Mode is active. Turn NameDrop Android OFF above if you want to preview animations offline without a second phone.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    } else {
                        Text(
                            text = "Preview the glowing top-edge wave, lock-screen unlock flow, and Quick Share popup offline without sending real files.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onSimulateUnlocked,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonCyan,
                                    contentColor = VoidObsidian
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("simulate_unlocked_button")
                            ) {
                                Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Simulate Tap\n(Unlocked)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Button(
                                onClick = onSimulateLocked,
                                shape = RoundedCornerShape(16.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonPurple,
                                    contentColor = TextPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("simulate_locked_button")
                            ) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Simulate Tap\n(Locked)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSimulatePhotoDrop,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, NeonPurple.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("simulate_photo_button")
                        ) {
                            Icon(Icons.Rounded.Sensors, contentDescription = null, tint = NeonPurple, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Preview Photo Drop Wave (Offline Demo)", color = NeonPurple)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GateSensorPill(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = if (active) EmeraldSignal.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f),
        border = BorderStroke(
            1.dp,
            if (active) EmeraldSignal.copy(alpha = 0.5f) else GlassBorder
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (active) EmeraldSignal else TextSecondary,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
        )
    }
}

private fun buildRequiredPermissionsArray(): Array<String> {
    val perms = mutableListOf(
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS
    )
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

private fun countMissingPermissions(context: Context): Int {
    return buildRequiredPermissionsArray().count { perm ->
        ContextCompat.checkSelfPermission(context, perm) != PackageManager.PERMISSION_GRANTED
    }
}
