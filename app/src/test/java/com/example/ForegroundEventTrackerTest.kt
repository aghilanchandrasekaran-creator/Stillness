package com.example

import com.example.service.ForegroundEventTracker
import com.example.service.ForegroundEventTracker.EventKind
import com.example.service.ForegroundEventTracker.SampledEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForegroundEventTrackerTest {

    @Test
    fun retainsActiveMonitoredAppDuringSilentReelsSession() {
        val tracker = ForegroundEventTracker()

        // User opens Instagram at t=1000
        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "com.instagram.mainactivity.MainActivity", EventKind.RESUMED, 1_000L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // 15 minutes pass with zero new Activity resume/pause events (watching Reels)
        tracker.processEvents(emptySequence())
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun ignoresOutOfOrderPauseFromPreviousInternalActivity() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 2_000L),
                SampledEvent("com.instagram.android", "ReelsActivity", EventKind.RESUMED, 2_050L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // Even if MainActivity emits a late pause/stop event after ReelsActivity resumed, Instagram stays active
        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 2_300L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun clearsActiveAppOnlyAfterPauseConfirmationWindow() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 5_000L)
            ),
            nowMillis = 6_000L
        )
        // Held during 3-second debounce to guard against transient mid-scroll pauses
        assertEquals("com.instagram.android", tracker.activePackage)

        // Confirmed once 3 seconds pass with no interaction or resume
        tracker.processEvents(emptySequence(), nowMillis = 8_100L)
        assertNull(tracker.activePackage)
    }

    @Test
    fun ignoresMidScrollPauseWhenUserInteractionFollows() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 10_000L)
            ),
            nowMillis = 10_500L
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // User scrolls or taps Reels; USER_INTERACTION cancels the transient pause
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.INTERACTED, 11_200L)
            ),
            nowMillis = 15_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun ignoresDyingTaskPauseDuringCloseAndQuickReopen() {
        val tracker = ForegroundEventTracker()

        // User closes old Instagram task and immediately reopens Instagram
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 20_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 20_400L)
            ),
            nowMillis = 21_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // Even 10 seconds later while watching Reels hands-free, the dying-task pause does not stop the timer
        tracker.processEvents(emptySequence(), nowMillis = 31_000L)
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun doesNotCancelPendingPauseFromSamePackageUsageStatsUpdate() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 10_000L)
            ),
            nowMillis = 11_000L
        )
        // Android updates lastTimeUsed/lastTimeVisible when an Activity stops/closes;
        // fallback must NOT cancel the pause or keep Instagram stuck active.
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 10_800L,
            nowMillis = 11_000L,
            isInitialOrStale = false
        )
        tracker.processEvents(emptySequence(), nowMillis = 16_000L)
        assertNull(tracker.activePackage)
    }

    @Test
    fun clearActiveOnLockPreventsResurrectionAndAllowsUnselectedApps() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L)
            ),
            nowMillis = 5_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // Break triggers and kicks user out of Instagram
        tracker.clearActiveOnLock("com.instagram.android", 5_100L)
        assertNull(tracker.activePackage)

        // Closing Activity emits PAUSED + UsageStats update at 5_200L -> must NOT resurrect Instagram
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 5_150L)
            ),
            nowMillis = 5_500L
        )
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 5_200L,
            nowMillis = 5_500L,
            isInitialOrStale = true
        )
        assertNull(tracker.activePackage)

        // Opening any unselected app (e.g. WhatsApp or GPay) tracks cleanly without reverting
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.whatsapp", "HomeActivity", EventKind.RESUMED, 6_000L)
            ),
            nowMillis = 6_200L
        )
        assertEquals("com.whatsapp", tracker.activePackage)
    }

    @Test
    fun ignoresSystemUiOverlaysAndRetainsMonitoredApp() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.android.systemui", "VolumeDialog", EventKind.RESUMED, 2_000L),
                SampledEvent("android", "ChooserActivity", EventKind.RESUMED, 3_000L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun handlesOverlapWindowIdempotentlyAcrossPolls() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.RESUMED, 1_000L),
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.PAUSED, 2_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 2_100L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)

        // Next poll includes 2-second overlap window replaying the older launcher pause and same resume
        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.PAUSED, 2_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 2_100L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun appliesFallbackOnlyWhenEventStreamEmpty() {
        val tracker = ForegroundEventTracker()
        tracker.applyFallbackIfEmpty("com.instagram.android", 10_000L)
        assertEquals("com.instagram.android", tracker.activePackage)

        // Should ignore systemui fallback
        tracker.reset()
        tracker.applyFallbackIfEmpty("com.android.systemui", 10_000L)
        assertNull(tracker.activePackage)
    }

    @Test
    fun reconcilesMissedResumeViaRecentUsageStatsFallback() {
        val tracker = ForegroundEventTracker()

        // User was on launcher then paused, but Instagram's RESUMED event wasn't emitted yet
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.RESUMED, 10_000L),
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.PAUSED, 12_000L)
            ),
            nowMillis = 13_500L
        )

        // Regular poll queries recent usage stats showing Instagram used at 12_500ms (now=13_500ms)
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 12_500L,
            nowMillis = 13_500L,
            isInitialOrStale = false
        )
        assertEquals("com.instagram.android", tracker.activePackage)
        assertEquals(12_500L, tracker.lastTransitionTimestampMillis)

        // Delayed RESUMED event for Instagram at 12_600ms still applies cleanly
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 12_600L)
            ),
            nowMillis = 14_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun ignoresStaleOrOlderFallbackAfterPause() {
        val tracker = ForegroundEventTracker()
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 10_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 20_000L)
            ),
            nowMillis = 23_500L
        )
        assertNull(tracker.activePackage)

        // Stale stats older than the pause timestamp (18_000 <= 20_000) must not reactivate Instagram
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 18_000L,
            nowMillis = 24_000L,
            isInitialOrStale = false
        )
        assertNull(tracker.activePackage)

        // Stats older than 15s on regular poll must also be ignored
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 21_000L,
            nowMillis = 40_000L,
            isInitialOrStale = false
        )
        assertNull(tracker.activePackage)
    }

    @Test
    fun resumesTrackingInstagramAfterThirtyMinuteIdleGap() {
        val tracker = ForegroundEventTracker()
        val tenMinutesMs = 10 * 60_000L
        val thirtyMinutesMs = 30 * 60_000L

        // User watches Instagram for 10 min, then locks screen
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, tenMinutesMs)
            ),
            nowMillis = tenMinutesMs + 4_000L
        )
        assertNull(tracker.activePackage)

        // 30 minutes idle passes -> stale reset + lookback finds user unlocking straight back into Instagram
        tracker.reset()
        val resumeAt = tenMinutesMs + thirtyMinutesMs
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, tenMinutesMs),
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.RESUMED, resumeAt - 2_000L),
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.PAUSED, resumeAt - 500L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, resumeAt)
            ),
            nowMillis = resumeAt + 1_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun estimatesRecoveredForegroundSecondsExcludingScreenOff() {
        val events = sequenceOf(
            SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 10_000L),
            SampledEvent("android", null, EventKind.SCREEN_OFF, 20_000L),
            SampledEvent("android", null, EventKind.SCREEN_ON, 100_000L),
            SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 105_000L)
        )
        val recovered = ForegroundEventTracker.estimateCurrentStintSeconds(
            events = events,
            targetPackage = "com.instagram.android",
            nowMillis = 150_000L,
            sinceTimestampMillis = 120_000L
        )
        // Should only count from sinceTimestampMillis (120_000L) to 150_000L = 30s
        assertEquals(30, recovered)
    }

    @Test
    fun doesNotResurrectLockedOutAppDuringPendingPauseOrTeardown() {
        val tracker = ForegroundEventTracker()

        // User watches Instagram, then break lock triggers at t=10_000L
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L)
            ),
            nowMillis = 10_000L
        )
        tracker.clearActiveOnLock("com.instagram.android", 10_000L)
        assertNull(tracker.activePackage)

        // Stray teardown RESUMED & INTERACTED within 1.5s lock grace must be ignored
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 10_400L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.INTERACTED, 10_600L)
            ),
            nowMillis = 10_800L
        )
        assertNull(tracker.activePackage)

        // BreakLockActivity / Launcher opens and then pauses while user launches WhatsApp (hasPendingPause = true)
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.aistudio.stillness.qrzwkm", "BreakLockActivity", EventKind.RESUMED, 11_000L),
                SampledEvent("com.aistudio.stillness.qrzwkm", "BreakLockActivity", EventKind.PAUSED, 13_000L)
            ),
            nowMillis = 13_500L
        )
        assertEquals("com.aistudio.stillness.qrzwkm", tracker.activePackage)
        org.junit.Assert.assertTrue(tracker.hasPendingPause)

        // Instagram's UsageStats.lastTimeUsed gets bumped while stopping in background at 13_200L..25_000L:
        // must NEVER switch activePackage back to Instagram!
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 13_200L,
            nowMillis = 13_500L,
            isInitialOrStale = false
        )
        assertEquals("com.aistudio.stillness.qrzwkm", tracker.activePackage)

        // Even after BreakLockActivity pause confirms (activePackage == null), Instagram fallback up to 25s stays ignored
        tracker.processEvents(emptySequence(), nowMillis = 16_500L)
        assertNull(tracker.activePackage)
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 20_000L,
            nowMillis = 25_000L,
            isInitialOrStale = false
        )
        assertNull(tracker.activePackage)

        // Opening WhatsApp or Firefox tracks cleanly without falling back to Instagram
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.whatsapp", "HomeActivity", EventKind.RESUMED, 25_500L)
            ),
            nowMillis = 26_000L
        )
        assertEquals("com.whatsapp", tracker.activePackage)

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("com.whatsapp", "HomeActivity", EventKind.PAUSED, 28_000L),
                SampledEvent("org.mozilla.firefox", "App", EventKind.RESUMED, 28_200L)
            ),
            nowMillis = 29_000L
        )
        assertEquals("org.mozilla.firefox", tracker.activePackage)

        // A genuine subsequent RESUMED of Instagram after 1.5s lock grace DOES reactivate tracking (for break re-lock)
        tracker.processEvents(
            events = sequenceOf(
                SampledEvent("org.mozilla.firefox", "App", EventKind.PAUSED, 35_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 35_500L)
            ),
            nowMillis = 36_000L
        )
        assertEquals("com.instagram.android", tracker.activePackage)
        assertEquals("MainActivity", tracker.activeClass)
    }

    @Test
    fun exposesActiveClassThroughHonorAppLockToWhatsAppFlow() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.applock.LockScreenActivity",
                    EventKind.RESUMED,
                    1_000L
                )
            ),
            nowMillis = 1_200L
        )
        assertEquals("com.hihonor.systemmanager", tracker.activePackage)
        assertEquals("com.hihonor.systemmanager.applock.LockScreenActivity", tracker.activeClass)

        tracker.processEvents(
            events = sequenceOf(
                SampledEvent(
                    "com.hihonor.systemmanager",
                    "com.hihonor.systemmanager.applock.LockScreenActivity",
                    EventKind.PAUSED,
                    3_000L
                ),
                SampledEvent(
                    "com.whatsapp",
                    "com.whatsapp.HomeActivity",
                    EventKind.RESUMED,
                    3_100L
                )
            ),
            nowMillis = 3_300L
        )
        assertEquals("com.whatsapp", tracker.activePackage)
        assertEquals("com.whatsapp.HomeActivity", tracker.activeClass)
    }
}
