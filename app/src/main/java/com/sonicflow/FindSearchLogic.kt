package com.sonicflow

internal enum class FindSearchMode { SEARCHING, CONFIRMING, FOUND }
internal data class FindSearchSnapshot(val mode: FindSearchMode, val enteredFound: Boolean = false)

/** Requires uninterrupted, fresh very-near samples before confirming. */
internal class FindConfirmationMachine(
    private val confirmAfterMillis: Long = FOUND_CONFIRMATION_MS,
    private val maximumSampleAgeMillis: Long = RSSI_MAX_SAMPLE_AGE_MS
) {
    var mode: FindSearchMode = FindSearchMode.SEARCHING
        private set
    private var confirmationStartedAt: Long? = null

    fun update(band: ProximityBand?, sampleTimestampMillis: Long, nowMillis: Long): FindSearchSnapshot {
        if (mode == FindSearchMode.FOUND) return FindSearchSnapshot(mode)
        val sampleIsFresh = sampleTimestampMillis > 0L && nowMillis - sampleTimestampMillis in 0..maximumSampleAgeMillis
        if (band != ProximityBand.VERY_NEAR || !sampleIsFresh) {
            confirmationStartedAt = null
            mode = FindSearchMode.SEARCHING
            return FindSearchSnapshot(mode)
        }
        val started = confirmationStartedAt ?: nowMillis.also { confirmationStartedAt = it }
        mode = FindSearchMode.CONFIRMING
        if (nowMillis - started >= confirmAfterMillis) {
            mode = FindSearchMode.FOUND
            confirmationStartedAt = null
            return FindSearchSnapshot(mode, enteredFound = true)
        }
        return FindSearchSnapshot(mode)
    }

    fun markFound(): FindSearchSnapshot {
        val entered = mode != FindSearchMode.FOUND
        mode = FindSearchMode.FOUND
        confirmationStartedAt = null
        return FindSearchSnapshot(mode, enteredFound = entered)
    }

    fun reset(): FindSearchSnapshot {
        mode = FindSearchMode.SEARCHING
        confirmationStartedAt = null
        return FindSearchSnapshot(mode)
    }
}

internal data class AdaptiveVibrationPattern(val intervalMillis: Long, val durationMillis: Long, val amplitude: Int)

internal fun adaptiveVibrationPattern(proximity: Float, trend: SignalTrend, amplitudeControl: Boolean): AdaptiveVibrationPattern {
    val p = proximity.coerceIn(0f, 1f)
    val eased = p * p * (3f - 2f * p)
    var interval = (1_500f - 1_350f * eased).toLong().coerceIn(150L, 1_500L)
    var duration = 45L + (45f * eased).toLong()
    var strength = .20f + .80f * eased
    when (trend) {
        SignalTrend.WARMING -> { interval = (interval - 90L).coerceAtLeast(150L); duration = 42L }
        SignalTrend.COOLING -> { interval = (interval + 120L).coerceAtMost(1_500L); duration = (duration + 35L).coerceAtMost(120L); strength *= .72f }
        SignalTrend.START -> Unit
    }
    return AdaptiveVibrationPattern(interval, duration, if (amplitudeControl) (255f * strength).toInt().coerceIn(51, 255) else 255)
}

internal data class FindFoundEffects(
    val stopSound: Boolean = false,
    val stopVibration: Boolean = false,
    val stopRssi: Boolean = false,
    val confirmationPulse: Boolean = false
) {
    companion object { val ON_FOUND = FindFoundEffects(true, true, true, true) }
}

internal interface AlarmVolumeStream {
    fun current(): Int
    fun maximum(): Int
    fun set(value: Int)
}

/** Saves the user's original alarm volume, ramps during playback, and restores once on every exit path. */
internal class RestorableAlarmVolume(private val stream: AlarmVolumeStream) {
    private var original: Int? = null
    private var rampStart = 0
    private var target = 0

    fun begin(targetVolume: Int): Int {
        if (original != null) return original!!
        original = stream.current()
        target = targetVolume.coerceIn(0, stream.maximum())
        rampStart = (target * .30f).toInt().coerceAtMost(target)
        stream.set(rampStart)
        return original!!
    }

    fun ramp(elapsedMillis: Long) {
        if (original == null) return
        val fraction = (elapsedMillis.toFloat() / VOLUME_RAMP_DURATION_MS).coerceIn(0f, 1f)
        stream.set((rampStart + (target - rampStart) * fraction).toInt().coerceIn(0, stream.maximum()))
    }

    fun restore(): Int? {
        val value = original ?: return null
        stream.set(value)
        original = null
        return value
    }

    companion object {
        const val VOLUME_RAMP_DURATION_MS = 3_000L
    }
}

internal const val FOUND_CONFIRMATION_MS = 2_000L
internal const val RSSI_MAX_SAMPLE_AGE_MS = 1_500L
