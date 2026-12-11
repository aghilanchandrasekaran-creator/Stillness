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
    fun clearsActiveAppWhenCurrentActivityPausesWithoutReplacement() {
        val tracker = ForegroundEventTracker()

        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 1_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 5_000L)
            )
        )
        assertNull(tracker.activePackage)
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
            sequenceOf(
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.RESUMED, 10_000L),
                SampledEvent("com.google.android.apps.nexuslauncher", "Launcher", EventKind.PAUSED, 12_000L)
            )
        )
        assertNull(tracker.activePackage)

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
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 12_600L)
            )
        )
        assertEquals("com.instagram.android", tracker.activePackage)
    }

    @Test
    fun ignoresStaleOrOlderFallbackAfterPause() {
        val tracker = ForegroundEventTracker()
        tracker.processEvents(
            sequenceOf(
                SampledEvent("com.instagram.android", "MainActivity", EventKind.RESUMED, 10_000L),
                SampledEvent("com.instagram.android", "MainActivity", EventKind.PAUSED, 20_000L)
            )
        )
        assertNull(tracker.activePackage)

        // Stale stats older than the pause timestamp (18_000 <= 20_000) must not reactivate Instagram
        tracker.applyRecentStatsFallbackIfNeeded(
            fallbackPackage = "com.instagram.android",
            fallbackLastTimeUsedMillis = 18_000L,
            nowMillis = 21_000L,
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
    fun detectsGuardedSettingsAndOemInstallers() {
        org.junit.Assert.assertTrue(com.example.domain.SettingsGuardHelper.isGuardedSettingsPackage("com.android.settings"))
        org.junit.Assert.assertTrue(com.example.domain.SettingsGuardHelper.isGuardedSettingsPackage("com.miui.packageinstaller"))
        org.junit.Assert.assertTrue(com.example.domain.SettingsGuardHelper.isGuardedSettingsPackage("com.samsung.android.packageinstaller"))
        org.junit.Assert.assertTrue(com.example.domain.SettingsGuardHelper.isGuardedSettingsPackage("com.oplus.appdetail"))
        org.junit.Assert.assertFalse(com.example.domain.SettingsGuardHelper.isGuardedSettingsPackage("com.instagram.android"))
    }
}
