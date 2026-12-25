package com.example

import com.example.proximity.ProximityGateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityGateEngineTest {

    @Test
    fun rejectsWeakAcrossRoomAndCouchRssiEvenWhenTopSensorsAreNear() {
        var now = 1000L
        val engine = ProximityGateEngine(clockMs = { now })
        engine.configure(
            thresholdDbm = -55,
            strictSensorMode = false,
            hasProximitySensor = true,
            bluetoothReady = true
        )
        engine.setServiceFlags(listening = true, advertising = true, bluetoothReady = true)
        engine.updateProximitySensor(distanceCm = 0f, maxRangeCm = 5f)

        // -68 dBm (different room) and -61 dBm (couch) stay rejected even with +3 dB helper boost (-58 dBm effective)
        assertNull(engine.onBlePacket("peer1", "Maya", -68))
        now += 400L
        assertNull(engine.onBlePacket("peer1", "Maya", -61))
        val telemetry = engine.snapshotTelemetry()
        assertEquals(false, telemetry.rssiPasses)
        assertTrue(telemetry.gateStatusReason.contains("Peer Found (Maya)"))
    }

    @Test
    fun allowsNaturalTiltTwentyToFortyFiveDegreesForValidCloseRangeBlePeer() {
        var now = 2000L
        val engine = ProximityGateEngine(clockMs = { now })
        engine.configure(
            thresholdDbm = -55,
            strictSensorMode = false,
            hasProximitySensor = true,
            bluetoothReady = true
        )
        engine.setServiceFlags(listening = true, advertising = true, bluetoothReady = true)
        engine.updateProximitySensor(distanceCm = 5f, maxRangeCm = 5f) // edge-to-edge didn't cover optical prox
        engine.updateAccelerometer(ax = 0.2f, ay = 4.6f, az = 8.6f) // ~28 deg natural handheld tilt

        val trigger = engine.onBlePacket("peer1", "Maya", -51)
        assertNotNull(trigger)
        assertTrue(trigger!!.smoothedRssiDbm >= -55)
        assertTrue(trigger.topEdgeScore > 0.55f)
    }

    @Test
    fun briefRssiDipDoesNotCancelActiveCloseRangeEncounterAndCooldownApplies() {
        var now = 5000L
        val engine = ProximityGateEngine(clockMs = { now })
        engine.configure(
            thresholdDbm = -55,
            strictSensorMode = false,
            hasProximitySensor = true,
            bluetoothReady = true
        )
        engine.setServiceFlags(listening = true, advertising = true, bluetoothReady = true)

        // Initial far packet
        assertNull(engine.onBlePacket("peer1", "Jordan", -62))
        now += 200L
        // Strong close packet pulls EMA up, then slight dip to -56 still stabilizes >= -55
        assertNotNull(engine.onBlePacket("peer1", "Jordan", -48))
        now += 300L
        // Cooldown prevents instant double-trigger
        assertNull(engine.onBlePacket("peer1", "Jordan", -56))
        assertTrue(engine.snapshotTelemetry().smoothedRssiDbm!! >= -55)
    }
}
