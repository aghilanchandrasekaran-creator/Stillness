package com.example

import com.example.domain.GrayscaleController
import com.example.domain.GrayscaleStateStore
import com.example.domain.GrayscaleSystemBackend
import com.example.domain.SessionMonitorCoordinator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GrayscaleControllerTest {

    private class FakeStore(
        override var appliedByStillness: Boolean = false,
        override var savedDaltonizerEnabled: Int = 0,
        override var savedDaltonizerMode: Int = GrayscaleController.UNSET_MODE
    ) : GrayscaleStateStore

    private class FakeBackend(
        var permissionGranted: Boolean = true,
        var currentEnabled: Int = 0,
        var currentMode: Int = GrayscaleController.UNSET_MODE
    ) : GrayscaleSystemBackend {
        var writeCount: Int = 0

        override fun hasPermission(): Boolean = permissionGranted

        override fun readDaltonizerEnabled(): Int = currentEnabled

        override fun readDaltonizerMode(): Int = currentMode

        override fun writeDaltonizer(enabled: Int, mode: Int?): Boolean {
            if (!permissionGranted) return false
            writeCount += 1
            currentEnabled = enabled
            if (mode != null) {
                currentMode = mode
            }
            return true
        }
    }

    @Test
    fun enableAndDisable_appliesMonochromeAndRestoresOriginalOffState() {
        val store = FakeStore()
        val backend = FakeBackend(permissionGranted = true, currentEnabled = 0, currentMode = -1)
        val controller = GrayscaleController(store, backend)

        assertTrue(controller.setGrayscaleActive(true))
        assertTrue(controller.isGrayscaleActive())
        assertTrue(store.appliedByStillness)
        assertEquals(1, backend.currentEnabled)
        assertEquals(GrayscaleController.DALTONIZER_MODE_MONOCHROMACY, backend.currentMode)
        assertEquals(1, backend.writeCount)

        // Idempotent second call performs zero extra writes
        assertTrue(controller.setGrayscaleActive(true))
        assertEquals(1, backend.writeCount)

        // Restore original off state
        assertTrue(controller.setGrayscaleActive(false))
        assertFalse(controller.isGrayscaleActive())
        assertFalse(store.appliedByStillness)
        assertEquals(0, backend.currentEnabled)
        assertEquals(2, backend.writeCount)

        // Repeated false calls do not touch system settings
        assertFalse(controller.setGrayscaleActive(false))
        assertEquals(2, backend.writeCount)
    }

    @Test
    fun preservesExistingUserColorCorrectionMode() {
        val store = FakeStore()
        val backend = FakeBackend(permissionGranted = true, currentEnabled = 1, currentMode = 12)
        val controller = GrayscaleController(store, backend)

        assertTrue(controller.setGrayscaleActive(true))
        assertEquals(1, backend.currentEnabled)
        assertEquals(GrayscaleController.DALTONIZER_MODE_MONOCHROMACY, backend.currentMode)

        assertTrue(controller.setGrayscaleActive(false))
        assertEquals(1, backend.currentEnabled)
        assertEquals(12, backend.currentMode)
    }

    @Test
    fun orphanedFlag_recoversAndRestoresOriginalDisplayColor() {
        val store = FakeStore(
            appliedByStillness = true,
            savedDaltonizerEnabled = 0,
            savedDaltonizerMode = GrayscaleController.UNSET_MODE
        )
        val backend = FakeBackend(permissionGranted = true, currentEnabled = 1, currentMode = 0)
        val controller = GrayscaleController(store, backend)

        assertTrue(controller.restoreIfApplied())
        assertFalse(controller.isGrayscaleActive())
        assertFalse(store.appliedByStillness)
        assertEquals(0, backend.currentEnabled)
    }

    @Test
    fun missingPermission_preservesPendingRestoreAndNotifiesOnce() {
        val store = FakeStore(appliedByStillness = true, savedDaltonizerEnabled = 0, savedDaltonizerMode = 12)
        val backend = FakeBackend(permissionGranted = false, currentEnabled = 1, currentMode = 0)
        var warnings = 0
        var restores = 0
        val controller = GrayscaleController(
            store = store,
            backend = backend,
            onRestoreBlockedWithoutPermission = { warnings += 1 },
            onRestoreSucceeded = { restores += 1 }
        )

        assertFalse(controller.setGrayscaleActive(true))
        assertTrue(controller.isGrayscaleActive())
        assertTrue(controller.isRestorePending())
        assertTrue(store.appliedByStillness)
        assertEquals(12, store.savedDaltonizerMode)
        assertEquals(0, backend.writeCount)
        assertEquals(1, warnings)
        assertEquals(0, restores)

        // Repeated attempt without permission keeps state and does not spam warning
        assertFalse(controller.restoreIfApplied())
        assertTrue(store.appliedByStillness)
        assertEquals(1, warnings)
        assertEquals(0, restores)

        // Once permission returns, restoreIfApplied() restores original settings and notifies success
        backend.permissionGranted = true
        assertTrue(controller.restoreIfApplied())
        assertFalse(controller.isGrayscaleActive())
        assertFalse(controller.isRestorePending())
        assertFalse(store.appliedByStillness)
        assertEquals(0, backend.currentEnabled)
        assertEquals(12, backend.currentMode)
        assertEquals(1, backend.writeCount)
        assertEquals(1, restores)
    }

    @Test
    fun missingPermission_whenNotAppliedDoesNotWarnOrSetPending() {
        val store = FakeStore(appliedByStillness = false, savedDaltonizerEnabled = 0, savedDaltonizerMode = -1)
        val backend = FakeBackend(permissionGranted = false, currentEnabled = 0, currentMode = -1)
        var warnings = 0
        val controller = GrayscaleController(
            store = store,
            backend = backend,
            onRestoreBlockedWithoutPermission = { warnings += 1 }
        )

        assertFalse(controller.setGrayscaleActive(true))
        assertFalse(controller.isGrayscaleActive())
        assertFalse(controller.isRestorePending())
        assertEquals(0, warnings)
        assertEquals(0, backend.writeCount)
    }

    @Test
    fun shouldEnableGrayscale_enforcesAllGuardConditions() {
        assertTrue(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = false,
                isDailyLimitLocked = false,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = false,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = false,
                isDailyLimitLocked = false,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = false,
                isAppBreakActive = false,
                isDailyLimitLocked = false,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = true,
                isDailyLimitLocked = false,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = false,
                isDailyLimitLocked = true,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = false,
                isDailyLimitLocked = false,
                activeMonitoredPackage = null,
                isPaymentApp = false
            )
        )
        assertFalse(
            SessionMonitorCoordinator.shouldEnableGrayscale(
                featureEnabled = true,
                isMonitoringEnabled = true,
                isScreenInteractive = true,
                isAppBreakActive = false,
                isDailyLimitLocked = false,
                activeMonitoredPackage = "com.instagram.android",
                isPaymentApp = true
            )
        )
    }
}
