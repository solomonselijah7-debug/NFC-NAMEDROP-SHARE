package com.example.proximity

import com.example.data.model.ProximityTelemetry
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ProximityTriggerEvent(
    val peerId: String,
    val peerLabel: String,
    val peerDeviceAddress: String?,
    val peerHasArmedMedia: Boolean,
    val peerMediaCount: Int,
    val smoothedRssiDbm: Int,
    val topEdgeScore: Float,
    val triggeredAtMs: Long
)

/**
 * Primary BLE Proximity & Helper-Sensor Gate for NameDrop Android.
 *
 * - Primary Trigger: Close-range smoothed BLE RSSI (>= -55 dBm default, configurable),
 *   stabilized across brief 1-packet dips so normal contact/photo taps don't cancel.
 * - Sensor Helper (Non-Blocking by Default): Sensor.TYPE_PROXIMITY near the top edge / camera bar
 *   adds a +3 dB helper boost and increases topEdgeScore, while natural handheld tilts (e.g. 20°-45°)
 *   never block a valid close-range peer.
 */
class ProximityGateEngine(
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val rssiWindow = ArrayDeque<Pair<Long, Int>>()
    private val peerLastSeenMs = HashMap<String, Long>()
    private var emaRssi: Float? = null
    private var activePeerId: String? = null
    private var activePeerLabel: String = "Nearby Android"
    private var activePeerAddress: String? = null
    private var activePeerHasMedia: Boolean = false
    private var activePeerMediaCount: Int = 0
    private var lastPacketMs: Long = 0L

    private var hasProximitySensor: Boolean = false
    private var topProximityNear: Boolean = false
    private var pitchDegrees: Float = 32f
    private var orientationAligned: Boolean = true

    private var thresholdDbm: Int = DEFAULT_THRESHOLD_DBM
    private var strictSensorMode: Boolean = false
    private var isListening: Boolean = false
    private var isAdvertising: Boolean = false
    private var bluetoothReady: Boolean = true

    private var lastTriggerMs: Long = -1L

    fun configure(
        thresholdDbm: Int,
        strictSensorMode: Boolean,
        hasProximitySensor: Boolean,
        bluetoothReady: Boolean = this.bluetoothReady
    ) {
        this.thresholdDbm = thresholdDbm.coerceIn(-70, -30)
        this.strictSensorMode = strictSensorMode
        this.hasProximitySensor = hasProximitySensor
        this.bluetoothReady = bluetoothReady
    }

    fun setServiceFlags(listening: Boolean, advertising: Boolean, bluetoothReady: Boolean) {
        this.isListening = listening
        this.isAdvertising = advertising
        this.bluetoothReady = bluetoothReady
        if (!listening) {
            resetTracking()
        }
    }

    /**
     * Updates Sensor.TYPE_PROXIMITY state and re-evaluates against any recent close-range BLE peer.
     */
    fun updateProximitySensor(distanceCm: Float, maxRangeCm: Float): ProximityTriggerEvent? {
        hasProximitySensor = true
        val wasNear = topProximityNear
        topProximityNear = distanceCm < maxRangeCm || distanceCm <= 1.5f
        if (!wasNear && topProximityNear) {
            return evaluateCurrentGate()
        }
        return null
    }

    fun updateAccelerometer(ax: Float, ay: Float, az: Float) {
        val norm = sqrt(ax * ax + ay * ay + az * az)
        if (norm < 1.0f) return
        val pitchRad = atan2(abs(ay).toDouble(), abs(az).toDouble())
        val deg = Math.toDegrees(pitchRad).toFloat()
        pitchDegrees = deg
        // Any natural handheld angle (flat-ish 5 deg through 165 deg) is valid; never block 20-45 deg.
        orientationAligned = deg in MIN_TOPPITCH_DEG..MAX_TOPPITCH_DEG
    }

    fun resetTracking() {
        rssiWindow.clear()
        peerLastSeenMs.clear()
        emaRssi = null
        activePeerId = null
        activePeerAddress = null
        activePeerHasMedia = false
        activePeerMediaCount = 0
        lastPacketMs = 0L
    }

    /**
     * Processes an incoming BLE NameDrop advertisement RSSI sample and returns a
     * [ProximityTriggerEvent] immediately when smoothed BLE RSSI meets the close-range gate.
     */
    fun onBlePacket(
        peerId: String,
        peerLabel: String,
        rawRssi: Int,
        peerDeviceAddress: String? = null,
        peerHasArmedMedia: Boolean = false,
        peerMediaCount: Int = 0
    ): ProximityTriggerEvent? {
        val now = clockMs()
        if (rawRssi !in -100..0) return null

        peerLastSeenMs[peerId] = now
        pruneStalePeers(now)

        if (activePeerId != null && activePeerId != peerId && (now - lastPacketMs) > STALE_PEER_MS) {
            rssiWindow.clear()
            emaRssi = null
        }

        // Track whichever peer currently has the strongest / active signal
        val switchingToCloserPeer = activePeerId != peerId &&
            (emaRssi == null || rawRssi >= emaRssi!!.roundToInt() + 2 || (now - lastPacketMs) > STALE_PEER_MS)

        if (activePeerId == null || activePeerId == peerId || switchingToCloserPeer) {
            if (switchingToCloserPeer) {
                rssiWindow.clear()
                emaRssi = null
            }
            activePeerId = peerId
            activePeerLabel = peerLabel.ifBlank { "Nearby Android" }
            activePeerAddress = peerDeviceAddress
            activePeerHasMedia = peerHasArmedMedia
            activePeerMediaCount = peerMediaCount
            lastPacketMs = now

            while (rssiWindow.isNotEmpty() && now - rssiWindow.first().first > WINDOW_MS) {
                rssiWindow.removeFirst()
            }
            rssiWindow.addLast(now to rawRssi)

            val prev = emaRssi
            val nextEma = if (prev == null) {
                rawRssi.toFloat()
            } else {
                // Fast rise on strong packets, damped drop on brief RSSI dips
                val alpha = if (rawRssi >= prev) 0.60f else 0.35f
                alpha * rawRssi + (1f - alpha) * prev
            }
            emaRssi = nextEma
        }

        return evaluateCurrentGate()
    }

    private fun pruneStalePeers(now: Long) {
        val it = peerLastSeenMs.entries.iterator()
        while (it.hasNext()) {
            if ((now - it.next().value) > STALE_PEER_MS) {
                it.remove()
            }
        }
    }

    private fun computeStabilizedDbm(): Int? {
        val ema = emaRssi ?: return null
        val recentAvg = if (rssiWindow.size >= 2) {
            rssiWindow.takeLast(2).map { it.second }.average().toFloat()
        } else {
            ema
        }
        return maxOf(ema, (ema * 0.6f + recentAvg * 0.4f)).roundToInt()
    }

    private fun evaluateCurrentGate(): ProximityTriggerEvent? {
        if (!isListening) return null
        val now = clockMs()
        val peerId = activePeerId ?: return null
        if ((now - lastPacketMs) > STALE_PEER_MS) return null

        val smoothed = computeStabilizedDbm() ?: return null
        val inCooldown = lastTriggerMs >= 0L && (now - lastTriggerMs) < COOLDOWN_MS
        if (inCooldown) return null

        // Helper boost: when top proximity sensor detects touch, relax threshold by 3 dB
        val effectiveThreshold = if (!strictSensorMode && topProximityNear) {
            (thresholdDbm - PROXIMITY_BOOST_DB).coerceAtLeast(-70)
        } else {
            thresholdDbm
        }

        val rssiPasses = smoothed >= effectiveThreshold
        if (!rssiPasses) return null

        // Sensor acts as helper by default; optional strict mode still allows ultra-close taps (>= threshold + 6 dB)
        val sensorPasses = if (strictSensorMode && hasProximitySensor) {
            topProximityNear || smoothed >= (thresholdDbm + 6).coerceAtMost(-30)
        } else {
            true
        }
        if (!sensorPasses) return null

        lastTriggerMs = now
        return ProximityTriggerEvent(
            peerId = peerId,
            peerLabel = activePeerLabel,
            peerDeviceAddress = activePeerAddress,
            peerHasArmedMedia = activePeerHasMedia,
            peerMediaCount = activePeerMediaCount,
            smoothedRssiDbm = smoothed,
            topEdgeScore = computeTopEdgeScore(smoothed),
            triggeredAtMs = now
        )
    }

    fun snapshotTelemetry(lastRawRssi: Int? = rssiWindow.lastOrNull()?.second): ProximityTelemetry {
        val now = clockMs()
        pruneStalePeers(now)
        val stale = (now - lastPacketMs) > STALE_PEER_MS
        val smoothed = if (stale) null else computeStabilizedDbm()
        val raw = if (stale) null else lastRawRssi
        val effectiveThreshold = if (!strictSensorMode && topProximityNear) {
            (thresholdDbm - PROXIMITY_BOOST_DB).coerceAtLeast(-70)
        } else {
            thresholdDbm
        }
        val rssiPasses = smoothed != null && smoothed >= effectiveThreshold

        val score = if (smoothed != null) computeTopEdgeScore(smoothed) else {
            if (topProximityNear) 0.25f else 0f
        }

        val reason = when {
            !isListening -> "Standby — toggle NameDrop Active ON on both phones"
            !bluetoothReady -> "Turn on Bluetooth & grant Nearby Devices permissions"
            !isAdvertising -> "Scanning for peers — waiting for BLE advertising permission"
            smoothed == null -> "Active — Scanning & Advertising BLE • No peer detected yet"
            !rssiPasses -> "Peer Found ($activePeerLabel): $smoothed dBm • Bring phones closer (need ≥ $thresholdDbm dBm)"
            strictSensorMode && hasProximitySensor && !topProximityNear && smoothed < (thresholdDbm + 6).coerceAtMost(-30) ->
                "Peer Found ($activePeerLabel): $smoothed dBm • Touch top bezel / camera bar"
            (lastTriggerMs >= 0L && (now - lastTriggerMs) < COOLDOWN_MS) ->
                "Peer Found ($activePeerLabel): $smoothed dBm • NameDrop triggered!"
            else -> "Peer Found ($activePeerLabel): $smoothed dBm • Close-range lock ready"
        }

        return ProximityTelemetry(
            isListening = isListening,
            isAdvertising = isAdvertising,
            rawRssiDbm = raw,
            smoothedRssiDbm = smoothed,
            thresholdDbm = thresholdDbm,
            rssiPasses = rssiPasses,
            hasPhysicalProximitySensor = hasProximitySensor,
            topProximityNear = topProximityNear,
            pitchDegrees = pitchDegrees,
            orientationAligned = orientationAligned,
            topEdgeScore = score,
            dwellProgress = if (rssiPasses) 1f else 0f,
            nearestPeerLabel = if (stale) null else activePeerLabel,
            nearbyPeerCount = peerLastSeenMs.size,
            gateStatusReason = reason,
            strictSensorMode = strictSensorMode,
            bluetoothHardwareReady = bluetoothReady
        )
    }

    private fun computeTopEdgeScore(smoothedRssi: Int): Float {
        val rssiNorm = ((smoothedRssi - (-78f)) / ((-34f) - (-78f))).coerceIn(0f, 1f)
        val proxHelper = if (topProximityNear) 0.22f else 0.08f
        val tiltHelper = if (orientationAligned) 0.08f else 0f
        return (rssiNorm * 0.70f + proxHelper + tiltHelper).coerceIn(0f, 1f)
    }

    companion object {
        const val DEFAULT_THRESHOLD_DBM = -55
        const val PROXIMITY_BOOST_DB = 3
        const val WINDOW_MS = 2800L
        const val STALE_PEER_MS = 4500L
        const val COOLDOWN_MS = 4000L
        const val MIN_TOPPITCH_DEG = 0f
        const val MAX_TOPPITCH_DEG = 165f
    }
}
