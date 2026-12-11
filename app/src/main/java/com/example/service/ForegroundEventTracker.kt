package com.example.service

/**
 * Tracks the currently active foreground app across UsageStatsManager polling windows.
 * Handles silent intervals (long videos/reels with zero new Activity events),
 * intra-app Activity transitions (Activity A pauses -> Activity B resumes -> Activity A stops),
 * transient SystemUI overlays, delayed UsageEvents via UsageStats reconciliation,
 * and long-session restarts.
 */
class ForegroundEventTracker {

    enum class EventKind {
        RESUMED,
        PAUSED,
        OTHER
    }

    data class SampledEvent(
        val packageName: String,
        val className: String?,
        val kind: EventKind,
        val timestampMillis: Long
    )

    companion object {
        private const val RECENT_FALLBACK_MAX_AGE_MS = 15_000L

        private val IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "android"
        )
    }

    var activePackage: String? = null
        private set
    private var activeClass: String? = null
    var lastTransitionTimestampMillis: Long = 0L
        private set

    fun reset() {
        activePackage = null
        activeClass = null
        lastTransitionTimestampMillis = 0L
    }

    fun processEvents(events: Sequence<SampledEvent>) {
        for (event in events) {
            if (event.packageName in IGNORED_PACKAGES) continue

            when (event.kind) {
                EventKind.RESUMED -> {
                    if (event.timestampMillis >= lastTransitionTimestampMillis) {
                        activePackage = event.packageName
                        activeClass = event.className
                        lastTransitionTimestampMillis = event.timestampMillis
                    }
                }

                EventKind.PAUSED -> {
                    // Only clear foreground if the currently active activity itself paused
                    // AFTER its resume timestamp; ignores older activity pauses during intra-app switches.
                    if (
                        event.timestampMillis > lastTransitionTimestampMillis &&
                        event.packageName == activePackage &&
                        (activeClass == null || event.className == null || event.className == activeClass)
                    ) {
                        activePackage = null
                        activeClass = null
                        lastTransitionTimestampMillis = event.timestampMillis
                    }
                }

                EventKind.OTHER -> Unit
            }
        }
    }

    fun applyFallbackIfEmpty(fallbackPackage: String?, nowMillis: Long) {
        applyRecentStatsFallbackIfNeeded(
            fallbackPackage = fallbackPackage,
            fallbackLastTimeUsedMillis = nowMillis,
            nowMillis = nowMillis,
            isInitialOrStale = true
        )
    }

    fun applyRecentStatsFallbackIfNeeded(
        fallbackPackage: String?,
        fallbackLastTimeUsedMillis: Long,
        nowMillis: Long,
        isInitialOrStale: Boolean
    ) {
        if (activePackage != null || fallbackPackage == null || fallbackPackage in IGNORED_PACKAGES) {
            return
        }
        val clampedUsedAt = fallbackLastTimeUsedMillis.coerceAtMost(nowMillis)
        if (isInitialOrStale) {
            activePackage = fallbackPackage
            activeClass = null
            lastTransitionTimestampMillis = clampedUsedAt
        } else if (
            clampedUsedAt > lastTransitionTimestampMillis &&
            (nowMillis - clampedUsedAt) <= RECENT_FALLBACK_MAX_AGE_MS
        ) {
            activePackage = fallbackPackage
            activeClass = null
            lastTransitionTimestampMillis = clampedUsedAt
        }
    }
}
