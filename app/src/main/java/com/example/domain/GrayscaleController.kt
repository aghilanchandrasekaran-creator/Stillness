package com.example.domain

import android.content.Context
import android.provider.Settings

/**
 * Persists whether Stillness currently controls the device's system daltonizer grayscale
 * along with the user's original settings so color is always restored safely.
 */
interface GrayscaleStateStore {
    var appliedByStillness: Boolean
    var savedDaltonizerEnabled: Int
    var savedDaltonizerMode: Int
}

/**
 * Abstracts reads/writes of the Android secure display daltonizer settings for clean unit testing
 * and safe runtime permission gating.
 */
interface GrayscaleSystemBackend {
    fun hasPermission(): Boolean
    fun readDaltonizerEnabled(): Int
    fun readDaltonizerMode(): Int
    fun writeDaltonizer(enabled: Int, mode: Int?): Boolean
}

class GrayscaleController(
    private val store: GrayscaleStateStore,
    private val backend: GrayscaleSystemBackend,
    private val onRestoreBlockedWithoutPermission: (() -> Unit)? = null,
    private val onRestoreSucceeded: (() -> Unit)? = null
) {
    companion object {
        const val SECURE_DALTONIZER_ENABLED = "accessibility_display_daltonizer_enabled"
        const val SECURE_DALTONIZER_MODE = "accessibility_display_daltonizer"
        const val DALTONIZER_MODE_MONOCHROMACY = 0
        const val UNSET_MODE = -1
        private const val PREFS_NAME = "stillness_grayscale_state"
        private const val KEY_APPLIED = "applied_by_stillness"
        private const val KEY_SAVED_ENABLED = "saved_daltonizer_enabled"
        private const val KEY_SAVED_MODE = "saved_daltonizer_mode"

        fun create(
            context: Context,
            onRestoreBlockedWithoutPermission: (() -> Unit)? = null
        ): GrayscaleController {
            val appContext = context.applicationContext
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val store = object : GrayscaleStateStore {
                override var appliedByStillness: Boolean
                    get() = prefs.getBoolean(KEY_APPLIED, false)
                    set(value) {
                        prefs.edit().putBoolean(KEY_APPLIED, value).commit()
                    }

                override var savedDaltonizerEnabled: Int
                    get() = prefs.getInt(KEY_SAVED_ENABLED, 0)
                    set(value) {
                        prefs.edit().putInt(KEY_SAVED_ENABLED, value).commit()
                    }

                override var savedDaltonizerMode: Int
                    get() = prefs.getInt(KEY_SAVED_MODE, UNSET_MODE)
                    set(value) {
                        prefs.edit().putInt(KEY_SAVED_MODE, value).commit()
                    }
            }
            val backend = object : GrayscaleSystemBackend {
                override fun hasPermission(): Boolean =
                    PermissionChecker.isWriteSecureSettingsGranted(appContext)

                override fun readDaltonizerEnabled(): Int {
                    return runCatching {
                        Settings.Secure.getInt(appContext.contentResolver, SECURE_DALTONIZER_ENABLED, 0)
                    }.getOrDefault(0)
                }

                override fun readDaltonizerMode(): Int {
                    return runCatching {
                        Settings.Secure.getInt(appContext.contentResolver, SECURE_DALTONIZER_MODE, UNSET_MODE)
                    }.getOrDefault(UNSET_MODE)
                }

                override fun writeDaltonizer(enabled: Int, mode: Int?): Boolean {
                    if (!hasPermission()) return false
                    return runCatching {
                        val resolver = appContext.contentResolver
                        if (mode != null) {
                            Settings.Secure.putInt(resolver, SECURE_DALTONIZER_MODE, mode)
                        }
                        Settings.Secure.putInt(resolver, SECURE_DALTONIZER_ENABLED, enabled)
                        true
                    }.getOrDefault(false)
                }
            }
            return GrayscaleController(
                store = store,
                backend = backend,
                onRestoreBlockedWithoutPermission = onRestoreBlockedWithoutPermission,
                onRestoreSucceeded = {
                    com.example.service.NotificationHelper(appContext)
                        .clearGrayscaleRestoreWarningNotification()
                }
            )
        }
    }

    private val lock = Any()

    @Volatile
    private var activeInMemory: Boolean = store.appliedByStillness

    private var warnedWithoutPermission = false

    fun isGrayscaleActive(): Boolean = activeInMemory || store.appliedByStillness

    fun isRestorePending(): Boolean = store.appliedByStillness

    fun setGrayscaleActive(shouldBeActive: Boolean): Boolean {
        synchronized(lock) {
            return if (shouldBeActive) {
                enableGrayscaleLocked()
            } else {
                restoreOriginalLocked()
            }
        }
    }

    fun restoreIfApplied(): Boolean = setGrayscaleActive(false)

    private fun enableGrayscaleLocked(): Boolean {
        if (!backend.hasPermission()) {
            // Do NOT clear pending-restore state here: if Stillness previously turned grayscale on,
            // keep saved values so colors can be restored once WRITE_SECURE_SETTINGS returns.
            if ((activeInMemory || store.appliedByStillness) && !warnedWithoutPermission) {
                warnedWithoutPermission = true
                onRestoreBlockedWithoutPermission?.invoke()
            }
            return false
        }

        val alreadyApplied = activeInMemory && store.appliedByStillness
        if (alreadyApplied) {
            // Fast O(1) check if already applied and untouched by user
            val currentEnabled = backend.readDaltonizerEnabled()
            val currentMode = backend.readDaltonizerMode()
            if (currentEnabled == 1 && currentMode == DALTONIZER_MODE_MONOCHROMACY) {
                return true
            }
            // Re-apply monochrome without overwriting saved original user values
            return backend.writeDaltonizer(enabled = 1, mode = DALTONIZER_MODE_MONOCHROMACY)
        }

        // Capture user's existing daltonizer configuration before enabling grayscale
        if (!store.appliedByStillness) {
            store.savedDaltonizerEnabled = backend.readDaltonizerEnabled()
            store.savedDaltonizerMode = backend.readDaltonizerMode()
        }

        val wrote = backend.writeDaltonizer(enabled = 1, mode = DALTONIZER_MODE_MONOCHROMACY)
        if (wrote) {
            store.appliedByStillness = true
            activeInMemory = true
            warnedWithoutPermission = false
        }
        return wrote
    }

    private fun restoreOriginalLocked(): Boolean {
        if (!activeInMemory && !store.appliedByStillness) {
            warnedWithoutPermission = false
            return false
        }

        if (!backend.hasPermission()) {
            // Keep appliedByStillness and saved daltonizer values so we can restore when permission returns.
            if (!warnedWithoutPermission) {
                warnedWithoutPermission = true
                onRestoreBlockedWithoutPermission?.invoke()
            }
            return false
        }

        val originalEnabled = store.savedDaltonizerEnabled
        val originalMode = store.savedDaltonizerMode.takeIf { it >= 0 }
        val restored = backend.writeDaltonizer(enabled = originalEnabled, mode = originalMode)
        if (restored) {
            activeInMemory = false
            store.appliedByStillness = false
            store.savedDaltonizerEnabled = 0
            store.savedDaltonizerMode = UNSET_MODE
            warnedWithoutPermission = false
            onRestoreSucceeded?.invoke()
        }
        return restored
    }
}
