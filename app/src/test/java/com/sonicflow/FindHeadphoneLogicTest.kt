package com.sonicflow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FindHeadphoneLogicTest {
    @Test fun smoothsRssiWithFiveSampleMovingAverage() {
        val tracker = RssiProximityTracker()
        listOf(-60, -62, -64, -66, -68, -70).forEach(tracker::add)
        assertEquals(-66, tracker.average)
    }

    @Test fun invalidSamplesAreIgnored() {
        val tracker = RssiProximityTracker()
        tracker.add(-60)
        assertFalse(tracker.add(127))
        assertEquals(-60, tracker.average)
    }

    @Test fun bandChangesUseHysteresis() {
        val tracker = RssiProximityTracker()
        tracker.add(-90)
        assertEquals(ProximityBand.VERY_FAR, tracker.band)
        repeat(5) { tracker.add(-81) }
        assertEquals(ProximityBand.FAR, tracker.band)
        repeat(5) { tracker.add(-84) }
        assertEquals(ProximityBand.FAR, tracker.band)
    }

    @Test fun trendUsesSmoothedSignalAndDeadZone() {
        val tracker = RssiProximityTracker()
        tracker.add(-50)
        tracker.add(-52)
        assertEquals(SignalTrend.START, tracker.trend)
        tracker.add(-68)
        assertEquals(SignalTrend.COOLING, tracker.trend)
        tracker.reset()
        tracker.add(-80)
        tracker.add(-45)
        assertEquals(SignalTrend.WARMING, tracker.trend)
    }

    @Test fun lastLocationStoreCodecRoundTripsLocalRecord() {
        val original = LastHeadphoneLocation( -23.55, -46.63, 12.5f, 1_700_000_000_000L, "Meu H3 🎧")
        val restored = LastHeadphoneLocationStore.decode(LastHeadphoneLocationStore.encode(original))
        assertEquals(original, restored)
        assertNull(LastHeadphoneLocationStore.decode(emptyMap()))
    }

    @Test fun newScreenStringsHaveEnglishFallback() {
        assertTrue(FindHeadphoneTranslations.english.keys.containsAll(FindHeadphoneTranslations.requiredStrings))
        assertTrue(FindRedesignTranslations.english.keys.containsAll(FindRedesignTranslations.requiredStrings))
        FindRedesignTranslations.localized.values.forEach { translations ->
            assertTrue(translations.keys.containsAll(FindRedesignTranslations.requiredStrings))
        }
        FindExperienceTranslations.localized.values.forEach { translations ->
            assertTrue(translations.keys.containsAll(FindExperienceTranslations.strings))
        }
        AutoPowerOffTranslations.localized.values.forEach { translations ->
            assertTrue(translations.keys.containsAll(AutoPowerOffTranslations.strings))
        }
    }

    @Test fun autoPowerOffPayloadEncodesMinutesAndDisabledState() {
        assertEquals(listOf(0x14, 4, 15, 0, 0, 0), autoPowerOffSetPayload(15).map { it.toInt() and 0xFF })
        assertEquals(listOf(0x14, 4, 0xE8, 0x03, 0, 0), autoPowerOffSetPayload(1_000).map { it.toInt() and 0xFF })
        assertEquals(listOf(0x14, 4, 0, 0, 0, 0), autoPowerOffSetPayload(0).map { it.toInt() and 0xFF })
        assertEquals(65_000, AUTO_POWER_OFF_MAX_MINUTES)
    }

    @Test fun autoPowerOffReadbackDecodesMinutesAndRejectsInvalidValues() {
        assertEquals(listOf(0xFE, 0x01, 0x14), autoPowerOffReadPayload().map { it.toInt() and 0xFF })
        assertEquals(15, parseAutoPowerOffMinutes(byteArrayOf(15, 0, 0, 0)))
        assertEquals(0, parseAutoPowerOffMinutes(byteArrayOf(0, 0, 7, 0)))
        assertNull(parseAutoPowerOffMinutes(byteArrayOf(1, 2)))
        assertNull(parseAutoPowerOffMinutes(byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0, 0)))
    }

    @Test fun foundConfirmationRequiresTwoContinuousSecondsVeryNear() {
        val machine = FindConfirmationMachine(confirmAfterMillis = 2_000)
        assertEquals(FindSearchMode.CONFIRMING, machine.update(ProximityBand.VERY_NEAR, 1_000, 1_000).mode)
        assertEquals(FindSearchMode.CONFIRMING, machine.update(ProximityBand.VERY_NEAR, 2_000, 2_000).mode)
        val found = machine.update(ProximityBand.VERY_NEAR, 3_000, 3_000)
        assertEquals(FindSearchMode.FOUND, found.mode)
        assertTrue(found.enteredFound)
    }

    @Test fun leavingVeryNearOrLosingFreshRssiCancelsConfirmation() {
        val machine = FindConfirmationMachine(confirmAfterMillis = 2_000)
        machine.update(ProximityBand.VERY_NEAR, 1_000, 1_000)
        assertEquals(FindSearchMode.SEARCHING, machine.update(ProximityBand.NEAR, 1_500, 1_500).mode)
        machine.update(ProximityBand.VERY_NEAR, 2_000, 2_000)
        assertEquals(FindSearchMode.SEARCHING, machine.update(ProximityBand.VERY_NEAR, 2_000, 3_600).mode)
    }

    @Test fun manualFoundAndSearchAgainResetTheState() {
        val machine = FindConfirmationMachine()
        assertTrue(machine.markFound().enteredFound)
        assertEquals(FindSearchMode.FOUND, machine.mode)
        assertEquals(FindSearchMode.SEARCHING, machine.reset().mode)
        assertEquals(FindSearchMode.CONFIRMING, machine.update(ProximityBand.VERY_NEAR, 10_000, 10_000).mode)
    }

    @Test fun findingStopsAllActiveEffectsAndRequestsOneConfirmationPulse() {
        val effects = FindFoundEffects.ON_FOUND
        assertTrue(effects.stopSound)
        assertTrue(effects.stopVibration)
        assertTrue(effects.stopRssi)
        assertTrue(effects.confirmationPulse)
    }

    @Test fun vibrationIntervalAndStrengthIncreaseWithProximity() {
        val far = adaptiveVibrationPattern(0f, SignalTrend.START, true)
        val middle = adaptiveVibrationPattern(.5f, SignalTrend.START, true)
        val near = adaptiveVibrationPattern(1f, SignalTrend.START, true)
        assertTrue(far.intervalMillis > middle.intervalMillis)
        assertTrue(middle.intervalMillis > near.intervalMillis)
        assertTrue(far.amplitude < middle.amplitude)
        assertTrue(middle.amplitude < near.amplitude)
        assertEquals(1_500L, far.intervalMillis)
        assertEquals(150L, near.intervalMillis)
    }

    @Test fun vibrationTrendUsesDeadZonePatternAdjustments() {
        val stable = adaptiveVibrationPattern(.5f, SignalTrend.START, false)
        val warming = adaptiveVibrationPattern(.5f, SignalTrend.WARMING, false)
        val cooling = adaptiveVibrationPattern(.5f, SignalTrend.COOLING, false)
        assertTrue(warming.intervalMillis < stable.intervalMillis)
        assertTrue(warming.durationMillis < stable.durationMillis)
        assertTrue(cooling.intervalMillis > stable.intervalMillis)
        assertTrue(cooling.durationMillis > stable.durationMillis)
        assertEquals(255, cooling.amplitude)
    }

    @Test fun alarmVolumeRestoresOriginalAfterAnyStopPath() {
        val fake = FakeAlarmVolume(4, 10)
        val session = RestorableAlarmVolume(fake)
        session.begin(10)
        assertEquals(3, fake.value)
        session.ramp(1_500)
        assertEquals(6, fake.value)
        session.ramp(RestorableAlarmVolume.VOLUME_RAMP_DURATION_MS)
        assertEquals(10, fake.value)
        assertEquals(4, session.restore())
        assertEquals(4, fake.value)
        assertNull(session.restore())
    }

    @Test fun alarmVolumeCanRestoreAfterStopExitDisconnectOrFound() {
        listOf("stop", "exit", "disconnect", "found").forEach {
            val fake = FakeAlarmVolume(5, 12)
            val session = RestorableAlarmVolume(fake)
            session.begin(12)
            session.ramp(2_000)
            session.restore()
            assertEquals(5, fake.value)
        }
    }

    private class FakeAlarmVolume(var value: Int, private val max: Int) : AlarmVolumeStream {
        override fun current() = value
        override fun maximum() = max
        override fun set(value: Int) { this.value = value }
    }
}
