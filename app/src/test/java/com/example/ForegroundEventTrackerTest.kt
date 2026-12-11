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
}
