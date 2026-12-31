package com.destinationalarm.app.service

import com.destinationalarm.app.data.model.AlarmTriggerReason
import com.destinationalarm.app.data.model.DestinationTarget
import com.destinationalarm.app.data.model.PollingTier
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LocationSample(
    val latitude: Double,
    val longitude: Double,
    val speedMps: Float? = null,
    val accuracyMeters: Float? = null,
    val timeMs: Long = System.currentTimeMillis()
)

data class EvaluationOutput(
    val distanceMeters: Float,
    val speedMps: Float,
    val etaMinutes: Int?,
    val pollingTier: PollingTier,
    val minDistanceMeters: Float,
    val triggerReason: AlarmTriggerReason? = null,
    val triggerMessage: String? = null,
    val forceMaxVolume: Boolean = false,
    val ignoredLowAccuracyForOvershoot: Boolean = false
)

class TrackingEvaluator(
    private val target: DestinationTarget,
    initialMinDistanceMeters: Float? = null,
    private val distanceCalculator: (Double, Double, Double, Double) -> Float = ::haversineDistanceMeters
) {
    var minDistanceSeenMeters: Float? = initialMinDistanceMeters
        private set
    private var previousSample: LocationSample? = null
    private var previousAccurateDistanceMeters: Float? = null
    private var consecutiveIncreasingSamples: Int = 0

    fun evaluate(sample: LocationSample): EvaluationOutput {
        val distanceMeters = distanceCalculator(
            sample.latitude,
            sample.longitude,
            target.latitude,
            target.longitude
        )

        val isAccurateForTrigger = sample.accuracyMeters == null || sample.accuracyMeters <= 1_000f
        val isAccurateForOvershoot = sample.accuracyMeters == null || sample.accuracyMeters <= 250f

        val prevMin = minDistanceSeenMeters
        val updatedMin = when {
            prevMin == null -> distanceMeters
            isAccurateForOvershoot -> min(prevMin, distanceMeters)
            else -> prevMin
        }
        if (prevMin == null || isAccurateForOvershoot) {
            minDistanceSeenMeters = updatedMin
        }

        val speedMps = computeEffectiveSpeedMps(sample)
        val etaMinutes = if (speedMps >= 1.5f) {
            (distanceMeters / speedMps / 60f).roundToInt().coerceAtLeast(1)
        } else {
            null
        }

        val pollingTier = pollingTierForDistance(distanceMeters)

        // 1. Radius trigger (ignore ultra-coarse >1km cell-tower jumps)
        val radiusMeters = target.radiusKm * 1000f
        if (isAccurateForTrigger && distanceMeters <= radiusMeters) {
            val msg = String.format(
                Locale.US,
                "You are %.1f km from %s (trigger: %.1f km).",
                distanceMeters / 1000f,
                target.name,
                target.radiusKm
            )
            previousSample = sample
            return EvaluationOutput(
                distanceMeters = distanceMeters,
                speedMps = speedMps,
                etaMinutes = etaMinutes,
                pollingTier = pollingTier,
                minDistanceMeters = updatedMin,
                triggerReason = AlarmTriggerReason.RADIUS_REACHED,
                triggerMessage = msg,
                forceMaxVolume = false
            )
        }

        // 2. ETA-based trigger (requires valid moving speed and reasonable accuracy)
        if (isAccurateForTrigger &&
            target.etaTriggerEnabled &&
            etaMinutes != null &&
            etaMinutes <= target.etaTriggerMinutes
        ) {
            val msg = String.format(
                Locale.US,
                "Estimated arrival in %d min (%.1f km away at %.0f km/h).",
                etaMinutes,
                distanceMeters / 1000f,
                speedMps * 3.6f
            )
            previousSample = sample
            return EvaluationOutput(
                distanceMeters = distanceMeters,
                speedMps = speedMps,
                etaMinutes = etaMinutes,
                pollingTier = pollingTier,
                minDistanceMeters = updatedMin,
                triggerReason = AlarmTriggerReason.ETA_REACHED,
                triggerMessage = msg,
                forceMaxVolume = false
            )
        }

        // 3. Overshoot detection (only evaluated on accurate GPS fixes)
        var triggerReason: AlarmTriggerReason? = null
        var triggerMessage: String? = null
        var forceMax = false

        if (isAccurateForOvershoot) {
            val armedThresholdMeters = max(radiusMeters * 1.5f, 3_500f)
            val isArmed = updatedMin <= armedThresholdMeters
            val lastDist = previousAccurateDistanceMeters

            if (isArmed && lastDist != null && distanceMeters > lastDist + 80f && distanceMeters > updatedMin + 250f) {
                consecutiveIncreasingSamples++
            } else if (lastDist != null && distanceMeters <= lastDist) {
                consecutiveIncreasingSamples = 0
            }

            previousAccurateDistanceMeters = distanceMeters

            if (isArmed && consecutiveIncreasingSamples >= 2) {
                triggerReason = AlarmTriggerReason.OVERSHOOT_DETECTED
                triggerMessage = String.format(
                    Locale.US,
                    "Passed %s! Distance increasing (now %.1f km, closest was %.1f km).",
                    target.name,
                    distanceMeters / 1000f,
                    updatedMin / 1000f
                )
                forceMax = true
            }
        }

        previousSample = sample

        return EvaluationOutput(
            distanceMeters = distanceMeters,
            speedMps = speedMps,
            etaMinutes = etaMinutes,
            pollingTier = pollingTier,
            minDistanceMeters = updatedMin,
            triggerReason = triggerReason,
            triggerMessage = triggerMessage,
            forceMaxVolume = forceMax,
            ignoredLowAccuracyForOvershoot = !isAccurateForOvershoot
        )
    }

    private fun computeEffectiveSpeedMps(current: LocationSample): Float {
        if (current.speedMps != null && current.speedMps > 0.5f) {
            return current.speedMps
        }
        val prev = previousSample ?: return 0f
        val dtSec = (current.timeMs - prev.timeMs) / 1000f
        if (dtSec < 5f) return 0f
        val movedMeters = distanceCalculator(
            prev.latitude,
            prev.longitude,
            current.latitude,
            current.longitude
        )
        return (movedMeters / dtSec).coerceAtLeast(0f)
    }

    companion object {
        fun pollingTierForDistance(distanceMeters: Float): PollingTier = when {
            distanceMeters > 20_000f -> PollingTier.FAR
            distanceMeters >= 5_000f -> PollingTier.MEDIUM
            else -> PollingTier.NEAR
        }

        fun haversineDistanceMeters(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double
        ): Float {
            val earthRadiusMeters = 6_371_000.0
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2) * sin(dLat / 2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                sin(dLon / 2) * sin(dLon / 2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return (earthRadiusMeters * c).toFloat()
        }
    }
}
