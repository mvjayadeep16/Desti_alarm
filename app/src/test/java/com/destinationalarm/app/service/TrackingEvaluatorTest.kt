package com.destinationalarm.app.service

import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PollingTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEvaluatorTest {

    // Destination: New Delhi Railway Station (approx 28.6428, 77.2195)
    private val newDelhiTarget = DestinationTarget(
        name = "New Delhi Railway Station",
        subtitle = "Railway Station • New Delhi, India",
        latitude = 28.6428,
        longitude = 77.2195,
        radiusKm = 3.0f,
        earphoneOnly = false,
        etaTriggerEnabled = false,
        etaTriggerMinutes = 10
    )

    @Test
    fun adaptivePollingTiers_transitionCorrectlyAcrossDistanceThresholds() {
        val evaluator = TrackingEvaluator(newDelhiTarget)

        // ~40 km north (far tier: > 20 km -> 5 min poll)
        val farOut = evaluator.evaluate(
            LocationSample(latitude = 29.0028, longitude = 77.2195, accuracyMeters = 20f, timeMs = 1_000_000L)
        )
        assertEquals(PollingTier.FAR, farOut.pollingTier)
        assertEquals(300_000L, farOut.pollingTier.intervalMs)
        assertNull(farOut.triggerReason)

        // ~11.1 km north (medium tier: 5–20 km -> 1 min poll)
        val medOut = evaluator.evaluate(
            LocationSample(latitude = 28.7428, longitude = 77.2195, accuracyMeters = 20f, timeMs = 1_300_000L)
        )
        assertEquals(PollingTier.MEDIUM, medOut.pollingTier)
        assertEquals(60_000L, medOut.pollingTier.intervalMs)
        assertNull(medOut.triggerReason)

        // ~4.0 km north (near tier: < 5 km -> 20s poll, still outside 3.0 km trigger radius)
        val nearOut = evaluator.evaluate(
            LocationSample(latitude = 28.6788, longitude = 77.2195, accuracyMeters = 15f, timeMs = 1_360_000L)
        )
        assertEquals(PollingTier.NEAR, nearOut.pollingTier)
        assertEquals(20_000L, nearOut.pollingTier.intervalMs)
        assertNull(nearOut.triggerReason)

        // ~2.2 km north (inside 3.0 km radius -> alarm triggers)
        val triggerOut = evaluator.evaluate(
            LocationSample(latitude = 28.6626, longitude = 77.2195, accuracyMeters = 12f, timeMs = 1_380_000L)
        )
        assertEquals(AlarmTriggerReason.RADIUS_REACHED, triggerOut.triggerReason)
        assertFalse(triggerOut.forceMaxVolume)
    }

    @Test
    fun fullOvernightTrainJourney_approachesSteadilyAndTriggersAtRadius() {
        val evaluator = TrackingEvaluator(newDelhiTarget.copy(radiusKm = 2.0f))

        // Step southwards from ~55 km away down to ~2.13 km away (still outside 2.0 km radius)
        val latitudes = listOf(
            29.1400, 29.0500, 28.9500, 28.8500, 28.7600,
            28.7000, 28.6700, 28.6650, 28.6620
        )
        var t = 10_000_000L
        for (lat in latitudes) {
            val out = evaluator.evaluate(
                LocationSample(latitude = lat, longitude = 77.2195, speedMps = 25f, accuracyMeters = 15f, timeMs = t)
            )
            assertTrue("Expected no premature trigger at lat=$lat (dist=${out.distanceMeters}m)", out.triggerReason == null)
            t += 60_000L
        }

        // Now ~1.7 km away (< 2.0 km)
        val arrival = evaluator.evaluate(
            LocationSample(latitude = 28.6581, longitude = 77.2195, speedMps = 22f, accuracyMeters = 10f, timeMs = t)
        )
        assertEquals(AlarmTriggerReason.RADIUS_REACHED, arrival.triggerReason)
        assertTrue(arrival.distanceMeters <= 2000f)
    }

    @Test
    fun etaTrigger_firesBeforeRadiusWhenMovingAtHighwaySpeed() {
        val target = newDelhiTarget.copy(
            radiusKm = 2.0f,
            etaTriggerEnabled = true,
            etaTriggerMinutes = 10
        )
        val evaluator = TrackingEvaluator(target)

        // ~12 km away moving at 25 m/s (90 km/h) -> ETA = 12000 / 25 / 60 = 8 min <= 10 min
        val out = evaluator.evaluate(
            LocationSample(latitude = 28.7507, longitude = 77.2195, speedMps = 25f, accuracyMeters = 15f, timeMs = 100_000L)
        )
        assertEquals(AlarmTriggerReason.ETA_REACHED, out.triggerReason)
        assertNotNull(out.etaMinutes)
        assertTrue(out.etaMinutes!! <= 10)
    }

    @Test
    fun etaTrigger_doesNotFireWhenStationaryOrBelowMinSpeed() {
        val target = newDelhiTarget.copy(
            radiusKm = 2.0f,
            etaTriggerEnabled = true,
            etaTriggerMinutes = 10
        )
        val evaluator = TrackingEvaluator(target)

        // ~6 km away, stationary (0.2 m/s)
        val out = evaluator.evaluate(
            LocationSample(latitude = 28.6968, longitude = 77.2195, speedMps = 0.2f, accuracyMeters = 15f, timeMs = 100_000L)
        )
        assertNull(out.etaMinutes)
        assertNull(out.triggerReason)
    }

    @Test
    fun fallbackDeltaSpeedCalculation_worksWhenGpsSpeedMissing() {
        val target = newDelhiTarget.copy(
            radiusKm = 1.0f,
            etaTriggerEnabled = true,
            etaTriggerMinutes = 10
        )
        val evaluator = TrackingEvaluator(target)

        // Fix 1 at ~11.1 km away (no speed provided)
        val first = evaluator.evaluate(
            LocationSample(latitude = 28.7428, longitude = 77.2195, speedMps = null, accuracyMeters = 15f, timeMs = 100_000L)
        )
        assertEquals(0f, first.speedMps, 0.01f)
        assertNull(first.triggerReason)

        // Fix 2 60s later, moved ~1.67 km closer (~27.8 m/s = 100 km/h), now ~9.45 km away -> ETA ~6 min <= 10 min
        val second = evaluator.evaluate(
            LocationSample(latitude = 28.7278, longitude = 77.2195, speedMps = null, accuracyMeters = 15f, timeMs = 160_000L)
        )
        assertTrue("Expected fallback speed > 20 m/s, got ${second.speedMps}", second.speedMps > 20f)
        assertEquals(AlarmTriggerReason.ETA_REACHED, second.triggerReason)
    }

    @Test
    fun overshootDetection_triggersMaxVolumeAlarmAfterTwoConsecutiveIncreasesWhenArmed() {
        // Radius 1.0 km -> armedThreshold = max(1.5 km, 3.5 km) = 3.5 km
        val target = newDelhiTarget.copy(radiusKm = 1.0f)
        val evaluator = TrackingEvaluator(target)

        // Approach to ~2.5 km north (inside 3.5 km arm zone, outside 1.0 km radius)
        val approach1 = evaluator.evaluate(
            LocationSample(latitude = 28.6653, longitude = 77.2195, accuracyMeters = 15f, timeMs = 100_000L)
        )
        assertNull(approach1.triggerReason)

        // Closest approach ~1.5 km east (bus bypassed on expressway ring road)
        val closest = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2348, accuracyMeters = 15f, timeMs = 120_000L)
        )
        assertNull(closest.triggerReason)

        // Sample 1 moving away (~1.9 km away -> +400m > min+250m) -> 1st increasing sample, no trigger yet
        val away1 = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2390, accuracyMeters = 15f, timeMs = 140_000L)
        )
        assertNull(away1.triggerReason)

        // Sample 2 moving further away (~2.4 km away) -> 2nd consecutive increase -> OVERSHOOT!
        val away2 = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2440, accuracyMeters = 15f, timeMs = 160_000L)
        )
        assertEquals(AlarmTriggerReason.OVERSHOOT_DETECTED, away2.triggerReason)
        assertTrue(away2.forceMaxVolume)
    }

    @Test
    fun overshootDetection_ignoresSingleGpsJitterOrLowAccuracyCellSpike() {
        val target = newDelhiTarget.copy(radiusKm = 1.0f)
        val evaluator = TrackingEvaluator(target)

        // Close approach ~2.0 km
        evaluator.evaluate(
            LocationSample(latitude = 28.6608, longitude = 77.2195, accuracyMeters = 15f, timeMs = 100_000L)
        )

        // Coarse cell-tower spike (accuracy = 800m) jumping 3 km away -> MUST NOT count toward overshoot
        val spike1 = evaluator.evaluate(
            LocationSample(latitude = 28.6878, longitude = 77.2195, accuracyMeters = 800f, timeMs = 120_000L)
        )
        assertTrue(spike1.ignoredLowAccuracyForOvershoot)
        assertNull(spike1.triggerReason)

        val spike2 = evaluator.evaluate(
            LocationSample(latitude = 28.6950, longitude = 77.2195, accuracyMeters = 900f, timeMs = 140_000L)
        )
        assertTrue(spike2.ignoredLowAccuracyForOvershoot)
        assertNull(spike2.triggerReason)

        // Single accurate jitter +300m, followed by resuming closer approach -> resets counter, no overshoot
        val singleAway = evaluator.evaluate(
            LocationSample(latitude = 28.6638, longitude = 77.2195, accuracyMeters = 20f, timeMs = 160_000L)
        )
        assertNull(singleAway.triggerReason)

        val backCloser = evaluator.evaluate(
            LocationSample(latitude = 28.6590, longitude = 77.2195, accuracyMeters = 20f, timeMs = 180_000L)
        )
        assertNull(backCloser.triggerReason)
    }

    @Test
    fun coarseCellTowerJumpOver1kmAccuracy_doesNotPrematurelyTriggerRadius() {
        val evaluator = TrackingEvaluator(newDelhiTarget.copy(radiusKm = 3.0f))

        // Coarse network location landing 1.5 km from target with 2500m accuracy should be ignored for trigger
        val coarseOut = evaluator.evaluate(
            LocationSample(latitude = 28.6560, longitude = 77.2195, accuracyMeters = 2500f, timeMs = 100_000L)
        )
        assertNull(coarseOut.triggerReason)

        // Genuine GPS fix inside radius with 18m accuracy triggers immediately
        val gpsOut = evaluator.evaluate(
            LocationSample(latitude = 28.6560, longitude = 77.2195, accuracyMeters = 18f, timeMs = 110_000L)
        )
        assertEquals(AlarmTriggerReason.RADIUS_REACHED, gpsOut.triggerReason)
    }

    @Test
    fun serviceRestartRecovery_usesRestoredMinDistanceForOvershoot() {
        // Simulate service killed & restarted with persisted minDistance = 1800m
        val evaluator = TrackingEvaluator(
            target = newDelhiTarget.copy(radiusKm = 1.0f),
            initialMinDistanceMeters = 1800f
        )

        val s1 = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2410, accuracyMeters = 15f, timeMs = 200_000L)
        )
        assertNull(s1.triggerReason)

        val s2 = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2450, accuracyMeters = 15f, timeMs = 220_000L)
        )
        assertNull(s2.triggerReason)

        val s3 = evaluator.evaluate(
            LocationSample(latitude = 28.6428, longitude = 77.2490, accuracyMeters = 15f, timeMs = 240_000L)
        )
        assertEquals(AlarmTriggerReason.OVERSHOOT_DETECTED, s3.triggerReason)
        assertTrue(s3.forceMaxVolume)
    }
}
