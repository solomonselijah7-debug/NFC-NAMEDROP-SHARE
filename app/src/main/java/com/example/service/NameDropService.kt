package com.example.service

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.ParcelUuid
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.NameDropOverlayActivity
import com.example.R
import com.example.data.model.IncomingDropPayload
import com.example.data.model.PosterStyle
import com.example.data.preferences.LocalNameDropSettings
import com.example.data.preferences.LocalPrefsRepository
import com.example.nfc.NameDropHceService
import com.example.proximity.ProximityGateEngine
import com.example.proximity.ProximityTriggerEvent
import com.example.util.HapticsHelper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.UUID

class NameDropService : Service(), SensorEventListener {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val gateEngine = ProximityGateEngine()

    private lateinit var prefsRepo: LocalPrefsRepository
    private lateinit var sensorManager: SensorManager
    private var proximitySensor: Sensor? = null
    private var accelSensor: Sensor? = null

    private var bluetoothManager: BluetoothManager? = null
    private var bluetoothAdapter: BluetoothAdapter? = null
    private var bleScanner: BluetoothLeScanner? = null
    private var bleAdvertiser: BluetoothLeAdvertiser? = null
    private var gattServer: BluetoothGattServer? = null

    private var isScanning = false
    private var isAdvertising = false
    private var latestSettings = LocalNameDropSettings()
    private val peerDeviceMap = HashMap<String, BluetoothDevice>()

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                when (state) {
                    BluetoothAdapter.STATE_ON -> startBleStack()
                    BluetoothAdapter.STATE_OFF, BluetoothAdapter.STATE_TURNING_OFF -> {
                        stopBleStack()
                        syncTelemetryFlags()
                    }
                }
            }
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            handleScanResult(result)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>) {
            for (result in results) {
                handleScanResult(result)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.w(TAG, "BLE scan failed with code=$errorCode; retrying with simple UUID filter")
            isScanning = false
            syncTelemetryFlags()
            serviceScope.launch {
                delay(800L)
                if (isActive && isBluetoothOperational() && !isScanning) {
                    startBleScanInternal(useManufacturerFallbackFilter = false)
                }
            }
        }
    }

    private fun handleScanResult(result: ScanResult) {
        val scanRecord = result.scanRecord ?: return
        val hasMatchingUuid = scanRecord.serviceUuids?.contains(NAMEDROP_SERVICE_UUID) == true
        val mfgData = scanRecord.getManufacturerSpecificData(MANUFACTURER_ID_ND)
        if (!hasMatchingUuid && mfgData == null) return

        var peerName = scanRecord.deviceName ?: "Nearby Android"
        var peerHasMedia = false
        var peerMediaCount = 0

        if (mfgData != null && mfgData.size >= 3) {
            // Header: [version=1, mode (0=contact, 1=media), mediaCount, UTF-8 name...]
            peerHasMedia = (mfgData[1].toInt() and 0xFF) == 1
            peerMediaCount = mfgData[2].toInt() and 0xFF
            if (mfgData.size > 3) {
                val decoded = String(mfgData, 3, mfgData.size - 3, StandardCharsets.UTF_8).trim()
                if (decoded.isNotBlank()) peerName = decoded
            }
        }

        val peerId = result.device?.address ?: peerName
        result.device?.let { peerDeviceMap[peerId] = it }

        val trigger = gateEngine.onBlePacket(
            peerId = peerId,
            peerLabel = peerName,
            rawRssi = result.rssi,
            peerDeviceAddress = result.device?.address,
            peerHasArmedMedia = peerHasMedia,
            peerMediaCount = peerMediaCount
        )
        publishTelemetry()
        if (trigger != null) {
            onProximityGateTriggered(trigger)
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            isAdvertising = true
            syncTelemetryFlags()
        }

        override fun onStartFailure(errorCode: Int) {
            Log.w(TAG, "BLE advertise failed with code=$errorCode")
            isAdvertising = false
            syncTelemetryFlags()
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (characteristic.uuid == NAMEDROP_CARD_CHAR_UUID) {
                val payloadBytes = buildLocalCardJsonBytes()
                val slice = if (offset < payloadBytes.size) {
                    payloadBytes.copyOfRange(offset, payloadBytes.size)
                } else {
                    ByteArray(0)
                }
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
            } else {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefsRepo = LocalPrefsRepository(this)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        accelSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

        bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        bluetoothAdapter = bluetoothManager?.adapter

        registerReceiver(bluetoothStateReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))

        createNotificationChannels()
        startForegroundCompat()
        registerSensors()

        NameDropRuntimeBus.setServiceRunning(true)

        serviceScope.launch {
            prefsRepo.settingsFlow.collectLatest { settings ->
                latestSettings = settings
                NameDropHceService.updateFromCachedFields(
                    name = settings.cachedDisplayName,
                    handle = settings.cachedSocial,
                    phone = settings.cachedPhone,
                    email = settings.cachedEmail,
                    message = settings.cachedTagline
                )
                gateEngine.configure(
                    thresholdDbm = settings.rssiThresholdDbm,
                    strictSensorMode = settings.strictTopEdgeSensor,
                    hasProximitySensor = proximitySensor != null,
                    bluetoothReady = isBluetoothOperational()
                )
                if (isAdvertising) {
                    restartBleAdvertising(settings, NameDropRuntimeBus.armedPhotos.value.size)
                }
                publishTelemetry()
            }
        }

        serviceScope.launch {
            NameDropRuntimeBus.armedPhotos.collectLatest { uris ->
                if (isAdvertising) {
                    restartBleAdvertising(latestSettings, uris.size)
                }
            }
        }

        // Watchdog: recovers BLE scanning/advertising automatically as soon as permissions or BT radio become ready
        serviceScope.launch {
            while (isActive) {
                delay(2500L)
                if (isBluetoothOperational()) {
                    if (!isScanning || !isAdvertising || gattServer == null) {
                        startBleStack()
                    }
                } else {
                    syncTelemetryFlags()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                serviceScope.launch { prefsRepo.setServiceEnabled(false) }
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                startBleStack()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        runCatching { unregisterReceiver(bluetoothStateReceiver) }
        stopBleStack()
        sensorManager.unregisterListener(this)
        NameDropRuntimeBus.setServiceRunning(false)
        gateEngine.setServiceFlags(listening = false, advertising = false, bluetoothReady = isBluetoothOperational())
        NameDropRuntimeBus.publishTelemetry(gateEngine.snapshotTelemetry())
        serviceScope.cancel()
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_PROXIMITY -> {
                val maxRange = event.sensor.maximumRange
                val trigger = gateEngine.updateProximitySensor(event.values[0], maxRange)
                publishTelemetry()
                if (trigger != null) {
                    onProximityGateTriggered(trigger)
                }
            }
            Sensor.TYPE_ACCELEROMETER -> {
                gateEngine.updateAccelerometer(event.values[0], event.values[1], event.values[2])
                publishTelemetry()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun startForegroundCompat() {
        val notification = buildServiceNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID_SERVICE,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID_SERVICE, notification)
        }
    }

    private fun registerSensors() {
        proximitySensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_FASTEST)
        }
        accelSensor?.let {
            sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    private fun isBluetoothOperational(): Boolean {
        val adapter = bluetoothAdapter ?: return false
        return adapter.isEnabled && hasScanPermission()
    }

    private fun hasScanPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    private fun hasAdvertisePermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_ADVERTISE) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun hasConnectPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, android.Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    private fun startBleStack() {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled) {
            syncTelemetryFlags()
            return
        }

        startGattServer()

        if (hasScanPermission() && !isScanning) {
            startBleScanInternal(useManufacturerFallbackFilter = true)
        }

        if (hasAdvertisePermission() && !isAdvertising) {
            restartBleAdvertising(latestSettings, NameDropRuntimeBus.armedPhotos.value.size)
        }
        syncTelemetryFlags()
    }

    @SuppressLint("MissingPermission")
    private fun startBleScanInternal(useManufacturerFallbackFilter: Boolean) {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !hasScanPermission()) return
        bleScanner = adapter.bluetoothLeScanner ?: return

        val filters = buildList {
            add(ScanFilter.Builder().setServiceUuid(NAMEDROP_SERVICE_UUID).build())
            if (useManufacturerFallbackFilter) {
                add(
                    ScanFilter.Builder()
                        .setManufacturerData(
                            MANUFACTURER_ID_ND,
                            byteArrayOf(1),
                            byteArrayOf(0xFF.toByte())
                        )
                        .build()
                )
            }
        }
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setCallbackType(ScanSettings.CALLBACK_TYPE_ALL_MATCHES)
            .setMatchMode(ScanSettings.MATCH_MODE_AGGRESSIVE)
            .setNumOfMatches(ScanSettings.MATCH_NUM_MAX_ADVERTISEMENT)
            .build()
        try {
            bleScanner?.startScan(filters, settings, scanCallback)
            isScanning = true
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start BLE scan: ${e.message}")
            isScanning = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun startGattServer() {
        if (!hasConnectPermission() || gattServer != null) return
        try {
            val server = bluetoothManager?.openGattServer(this, gattServerCallback) ?: return
            val service = BluetoothGattService(
                NAMEDROP_SERVICE_UUID.uuid,
                BluetoothGattService.SERVICE_TYPE_PRIMARY
            )
            val cardChar = BluetoothGattCharacteristic(
                NAMEDROP_CARD_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_READ
            )
            service.addCharacteristic(cardChar)
            server.addService(service)
            gattServer = server
        } catch (e: Exception) {
            Log.w(TAG, "Failed to start GATT server: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun restartBleAdvertising(settings: LocalNameDropSettings, armedMediaCount: Int) {
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !hasAdvertisePermission()) return
        bleAdvertiser = adapter.bluetoothLeAdvertiser ?: return
        try {
            bleAdvertiser?.stopAdvertising(advertiseCallback)
        } catch (_: Exception) {
        }

        // Compact beacon inside Manufacturer Specific Data (within 31-byte legacy BLE limit):
        // [version=1, mode (0=contact, 1=media), mediaCount, UTF-8 name up to 20 bytes]
        val rawNameBytes = settings.cachedDisplayName
            .trim()
            .ifBlank { "NameDrop" }
            .toByteArray(StandardCharsets.UTF_8)
        val clippedName = if (rawNameBytes.size > 20) rawNameBytes.copyOf(20) else rawNameBytes
        val mfgPayload = ByteArray(3 + clippedName.size)
        mfgPayload[0] = 1
        mfgPayload[1] = if (armedMediaCount > 0) 1 else 0
        mfgPayload[2] = armedMediaCount.coerceIn(0, 255).toByte()
        System.arraycopy(clippedName, 0, mfgPayload, 3, clippedName.size)

        val advSettings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .setConnectable(true)
            .build()

        // Primary packet: 128-bit Service UUID (18 bytes <= 31-byte limit)
        val advData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(NAMEDROP_SERVICE_UUID)
            .build()

        // Scan response: Manufacturer data (max 27 bytes <= 31-byte limit)
        val scanResponse = AdvertiseData.Builder()
            .addManufacturerData(MANUFACTURER_ID_ND, mfgPayload)
            .build()

        try {
            bleAdvertiser?.startAdvertising(advSettings, advData, scanResponse, advertiseCallback)
        } catch (e: Exception) {
            Log.w(TAG, "Unable to start BLE advertising: ${e.message}")
            isAdvertising = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleStack() {
        try {
            if (isScanning && hasScanPermission()) {
                bleScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {
        }
        try {
            if (isAdvertising && hasAdvertisePermission()) {
                bleAdvertiser?.stopAdvertising(advertiseCallback)
            }
        } catch (_: Exception) {
        }
        try {
            gattServer?.close()
            gattServer = null
        } catch (_: Exception) {
        }
        isScanning = false
        isAdvertising = false
    }

    private fun buildLocalCardJsonBytes(): ByteArray {
        val json = JSONObject().apply {
            put("name", latestSettings.cachedDisplayName)
            put("phone", latestSettings.cachedPhone)
            put("email", latestSettings.cachedEmail)
            put("social", latestSettings.cachedSocial)
            put("tagline", latestSettings.cachedTagline)
            put("style", latestSettings.cachedPosterStyle.name)
            put("mediaCount", NameDropRuntimeBus.armedPhotos.value.size)
        }
        return json.toString().toByteArray(StandardCharsets.UTF_8)
    }

    @SuppressLint("MissingPermission")
    private suspend fun fetchPeerCardOverGatt(device: BluetoothDevice?): JSONObject? {
        if (device == null || !hasConnectPermission()) return null
        return withTimeoutOrNull(1200L) {
            val result = CompletableDeferred<JSONObject?>()
            var gattRef: BluetoothGatt? = null
            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        gatt.requestMtu(256)
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        if (!result.isCompleted) result.complete(null)
                        gatt.close()
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    gatt.discoverServices()
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    val char = gatt.getService(NAMEDROP_SERVICE_UUID.uuid)
                        ?.getCharacteristic(NAMEDROP_CARD_CHAR_UUID)
                    if (char == null || !gatt.readCharacteristic(char)) {
                        if (!result.isCompleted) result.complete(null)
                        gatt.disconnect()
                    }
                }

                @Deprecated("Deprecated in API 33")
                @Suppress("DEPRECATION")
                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    val text = characteristic.value?.let { String(it, StandardCharsets.UTF_8) }
                    val parsed = text?.let { runCatching { JSONObject(it) }.getOrNull() }
                    if (!result.isCompleted) result.complete(parsed)
                    gatt.disconnect()
                }

                override fun onCharacteristicRead(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray,
                    status: Int
                ) {
                    val text = String(value, StandardCharsets.UTF_8)
                    val parsed = runCatching { JSONObject(text) }.getOrNull()
                    if (!result.isCompleted) result.complete(parsed)
                    gatt.disconnect()
                }
            }
            try {
                gattRef = device.connectGatt(this@NameDropService, false, callback, BluetoothDevice.TRANSPORT_LE)
                result.await()
            } catch (_: Exception) {
                gattRef?.close()
                null
            }
        }
    }

    private fun syncTelemetryFlags() {
        gateEngine.setServiceFlags(
            listening = true,
            advertising = isAdvertising,
            bluetoothReady = isBluetoothOperational()
        )
        publishTelemetry()
    }

    private fun publishTelemetry() {
        NameDropRuntimeBus.publishTelemetry(gateEngine.snapshotTelemetry())
    }

    private fun onProximityGateTriggered(trigger: ProximityTriggerEvent) {
        HapticsHelper.playNameDropPulse(this)
        val armedMedia = NameDropRuntimeBus.armedPhotos.value
        val armedMime = NameDropRuntimeBus.armedMimeType.value
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val isLocked = keyguardManager.isKeyguardLocked

        val initialPayload = buildPayloadFromTrigger(trigger, armedMedia, armedMime, isLocked, gattJson = null)
        NameDropRuntimeBus.triggerDropOverlay(initialPayload)
        if (isLocked || !NameDropRuntimeBus.isAppInForeground.value) {
            wakeAndLaunchOverlay(isLocked, initialPayload)
        }

        if (armedMedia.isEmpty()) {
            val device = peerDeviceMap[trigger.peerId]
            if (device != null) {
                serviceScope.launch {
                    val gattJson = fetchPeerCardOverGatt(device)
                    if (gattJson != null) {
                        val enriched = buildPayloadFromTrigger(
                            trigger = trigger,
                            armedMedia = emptyList(),
                            armedMime = "*/*",
                            isLocked = isLocked,
                            gattJson = gattJson
                        )
                        NameDropRuntimeBus.triggerDropOverlay(enriched)
                    }
                }
            }
        }
    }

    private fun buildPayloadFromTrigger(
        trigger: ProximityTriggerEvent,
        armedMedia: List<android.net.Uri>,
        armedMime: String,
        isLocked: Boolean,
        gattJson: JSONObject?
    ): IncomingDropPayload {
        return when {
            armedMedia.isNotEmpty() -> {
                IncomingDropPayload.PhotoDrop(
                    id = "live_photo_out_${trigger.triggeredAtMs}",
                    senderName = trigger.peerLabel,
                    photoUris = armedMedia,
                    photoCount = armedMedia.size,
                    mimeType = armedMime,
                    summaryLabel = "${armedMedia.size} item${if (armedMedia.size == 1) "" else "s"} ready for Quick Share",
                    rssiDbm = trigger.smoothedRssiDbm,
                    topEdgeScore = trigger.topEdgeScore,
                    requiresUnlock = isLocked,
                    isOutgoingHandoff = true,
                    triggeredAtMs = trigger.triggeredAtMs,
                    isDemo = false
                )
            }
            trigger.peerHasArmedMedia -> {
                val count = trigger.peerMediaCount.coerceAtLeast(1)
                IncomingDropPayload.PhotoDrop(
                    id = "live_photo_in_${trigger.triggeredAtMs}",
                    senderName = gattJson?.optString("name")?.takeIf { it.isNotBlank() } ?: trigger.peerLabel,
                    photoUris = emptyList(),
                    photoCount = count,
                    mimeType = "*/*",
                    summaryLabel = "Incoming $count photo${if (count == 1) "" else "s"} / file${if (count == 1) "" else "s"} via Quick Share",
                    rssiDbm = trigger.smoothedRssiDbm,
                    topEdgeScore = trigger.topEdgeScore,
                    requiresUnlock = isLocked,
                    isOutgoingHandoff = false,
                    triggeredAtMs = trigger.triggeredAtMs,
                    isDemo = false
                )
            }
            else -> {
                val name = gattJson?.optString("name")?.takeIf { it.isNotBlank() } ?: trigger.peerLabel
                val phone = gattJson?.optString("phone").orEmpty()
                val email = gattJson?.optString("email").orEmpty()
                val social = gattJson?.optString("social").orEmpty()
                val tagline = gattJson?.optString("tagline")
                    ?.takeIf { it.isNotBlank() }
                    ?: "Connected live via Bluetooth top-to-top"
                val style = PosterStyle.fromRaw(gattJson?.optString("style"))
                IncomingDropPayload.ContactDrop(
                    id = "live_contact_${trigger.triggeredAtMs}",
                    peerName = name,
                    peerPhone = phone,
                    peerEmail = email,
                    peerSocial = social,
                    peerTagline = tagline,
                    posterStyle = style,
                    rssiDbm = trigger.smoothedRssiDbm,
                    topEdgeScore = trigger.topEdgeScore,
                    requiresUnlock = isLocked,
                    triggeredAtMs = trigger.triggeredAtMs,
                    isDemo = false
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeAndLaunchOverlay(isLocked: Boolean, payload: IncomingDropPayload) {
        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (!powerManager.isInteractive) {
            try {
                val wakeLock = powerManager.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "NameDrop:ProximityWake"
                )
                wakeLock.acquire(4_000L)
            } catch (e: Exception) {
                Log.w(TAG, "WakeLock skipped: ${e.message}")
            }
        }

        val overlayIntent = Intent(this, NameDropOverlayActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(EXTRA_LOCKED_MODE, isLocked)
            putExtra(EXTRA_TRIGGER_TS, payload.triggeredAtMs)
        }

        try {
            startActivity(overlayIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Background activity launch deferred to fullScreenIntent: ${e.message}")
        }

        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            101,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = when (payload) {
            is IncomingDropPayload.ContactDrop -> "NameDrop from ${payload.peerName}"
            is IncomingDropPayload.PhotoDrop -> "Photo Drop (${payload.photoCount})"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_INCOMING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("Tap to view frosted Contact Card & wave")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID_INCOMING, notif)
    }

    private fun buildServiceNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, NameDropService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_SERVICE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.namedrop_active_title))
            .setContentText(getString(R.string.namedrop_active_subtitle))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Turn Off", stopIntent)
            .build()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val serviceChannel = NotificationChannel(
                CHANNEL_SERVICE,
                getString(R.string.channel_namedrop_service),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                setSound(null, null)
            }
            val incomingChannel = NotificationChannel(
                CHANNEL_INCOMING,
                getString(R.string.channel_namedrop_incoming),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(serviceChannel)
            nm.createNotificationChannel(incomingChannel)
        }
    }

    companion object {
        private const val TAG = "NameDropService"
        const val ACTION_START = "com.example.action.START_NAMEDROP"
        const val ACTION_STOP = "com.example.action.STOP_NAMEDROP"
        const val EXTRA_LOCKED_MODE = "extra_locked_mode"
        const val EXTRA_TRIGGER_TS = "extra_trigger_ts"
        private const val CHANNEL_SERVICE = "namedrop_service_channel"
        private const val CHANNEL_INCOMING = "namedrop_incoming_channel"
        private const val NOTIFICATION_ID_SERVICE = 4001
        private const val NOTIFICATION_ID_INCOMING = 4002
        private const val MANUFACTURER_ID_ND = 0x4E44
        val NAMEDROP_SERVICE_UUID: ParcelUuid = ParcelUuid(
            UUID.fromString("7a4c0001-9f3a-4b2e-8c1d-5e6f7a8b9c0d")
        )
        val NAMEDROP_CARD_CHAR_UUID: UUID = UUID.fromString("7a4c0002-9f3a-4b2e-8c1d-5e6f7a8b9c0d")

        fun start(context: Context) {
            val intent = Intent(context, NameDropService::class.java).setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, NameDropService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
