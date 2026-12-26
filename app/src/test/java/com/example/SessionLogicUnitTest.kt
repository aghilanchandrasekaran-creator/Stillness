package com.example

import com.example.data.preferences.WellnessSettings
import com.example.domain.SessionMonitorCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionLogicUnitTest {

    @Test
    fun reminderMessageLimit_trimsAndCapsAt240Chars() {
        assertEquals(240, WellnessSettings.MAX_REMINDER_MESSAGE_LENGTH)
        val raw = "   " + "a".repeat(300) + "   "
        val normalized = raw.trim().take(WellnessSettings.MAX_REMINDER_MESSAGE_LENGTH)
        assertEquals(240, normalized.length)
        assertTrue(normalized.all { it == 'a' })
    }

    @Test
    fun defaultSettings_neverAutoResetOnLeave() {
        assertEquals(0, WellnessSettings().graceResetSeconds)
        // Leaving Instagram for 5 minutes (300s) with default graceResetSeconds = 0 must NOT reset
        assertFalse(
            SessionMonitorCoordinator.shouldResetAfterGrace(
                lastLeftMillis = 10_000L,
                nowMillis = 310_000L,
                graceResetSeconds = WellnessSettings().graceResetSeconds
            )
        )
    }

    @Test
    fun shouldResetAfterGrace_enforcesBoundaries() {
        assertFalse(
            SessionMonitorCoordinator.shouldResetAfterGrace(
                lastLeftMillis = 0L,
                nowMillis = 60_000L,
                graceResetSeconds = 30
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldResetAfterGrace(
                lastLeftMillis = 10_000L,
                nowMillis = 40_000L,
                graceResetSeconds = 30
            )
        )
        assertTrue(
            SessionMonitorCoordinator.shouldResetAfterGrace(
                lastLeftMillis = 10_000L,
                nowMillis = 40_001L,
                graceResetSeconds = 30
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldResetAfterGrace(
                lastLeftMillis = 10_000L,
                nowMillis = 999_000L,
                graceResetSeconds = 0
            )
        )
    }

    @Test
    fun isDailyLimitLockExpired_handlesDateLimitAndOpens() {
        // Date rollover expires lock
        assertTrue(
            SessionMonitorCoordinator.isDailyLimitLockExpired(
                lockDate = "2026-12-20",
                todayDate = "2026-12-21",
                maxDailyOpens = 3,
                effectiveOpens = 3
            )
        )
        // Disabling limit (0) expires lock
        assertTrue(
            SessionMonitorCoordinator.isDailyLimitLockExpired(
                lockDate = "2026-12-21",
                todayDate = "2026-12-21",
                maxDailyOpens = 0,
                effectiveOpens = 5
            )
        )
        // Raising limit above effective opens expires lock
        assertTrue(
            SessionMonitorCoordinator.isDailyLimitLockExpired(
                lockDate = "2026-12-21",
                todayDate = "2026-12-21",
                maxDailyOpens = 5,
                effectiveOpens = 3
            )
        )
        // Same day and at/above limit keeps lock active
        assertFalse(
            SessionMonitorCoordinator.isDailyLimitLockExpired(
                lockDate = "2026-12-21",
                todayDate = "2026-12-21",
                maxDailyOpens = 3,
                effectiveOpens = 3
            )
        )
    }

    @Test
    fun capRecoveredGapSeconds_capsByFiveMinutesAndSessionLimit() {
        assertEquals(0, SessionMonitorCoordinator.capRecoveredGapSeconds(gapSeconds = 0, sessionLimitMinutes = 10))
        assertEquals(0, SessionMonitorCoordinator.capRecoveredGapSeconds(gapSeconds = -15, sessionLimitMinutes = 10))
        assertEquals(45, SessionMonitorCoordinator.capRecoveredGapSeconds(gapSeconds = 45, sessionLimitMinutes = 10))
        // Session limit smaller than 5m (2m = 120s)
        assertEquals(120, SessionMonitorCoordinator.capRecoveredGapSeconds(gapSeconds = 600, sessionLimitMinutes = 2))
        // Session limit larger than 5m caps at 300s
        assertEquals(300, SessionMonitorCoordinator.capRecoveredGapSeconds(gapSeconds = 1200, sessionLimitMinutes = 30))
    }
}
