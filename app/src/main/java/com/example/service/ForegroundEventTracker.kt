package com.example.service

/**
 * Tracks the currently active foreground app across UsageStatsManager polling windows.
 * Handles silent intervals (long videos/reels with zero new Activity events),
 * intra-app Activity transitions, transient mid-scroll pauses (debounced + USER_INTERACTION),
 * dying-task PAUSED events delivered after quick reopen, transient SystemUI overlays,
 * and UsageStats visibility/recency reconciliation.
 */
class ForegroundEventTracker {

    enum class EventKind {
        RESUMED,
        PAUSED,
        INTERACTED,
        SCREEN_ON,
        SCREEN_OFF,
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
        const val PAUSE_CONFIRM_DELAY_MS = 3_000L
        const val DYING_TASK_PAUSE_GRACE_MS = 1_200L
        const val LOCK_TEARDOWN_GRACE_MS = 1_500L
        private const val MAX_RECONCILE_GAP_SECONDS = 4 * 60 * 60

        private val IGNORED_PACKAGES = setOf(
            "com.android.systemui",
            "android"
        )

        private fun isInputMethodPackage(packageName: String): Boolean {
            val lower = packageName.lowercase()
            return lower.contains("inputmethod") || lower.endsWith(".ime")
        }

        /**
         * Estimates uninterrupted interactive seconds that [targetPackage] has currently been
         * active up to [nowMillis] using chronological [events], ignoring time prior to
         * [sinceTimestampMillis] and never crediting screen-off time.
         */
        fun estimateCurrentStintSeconds(
            events: Sequence<SampledEvent>,
            targetPackage: String,
            nowMillis: Long,
            sinceTimestampMillis: Long
        ): Int {
            var activePkg: String? = null
            var activeClass: String? = null
            var lastResumeTs = 0L
            var stintStartTs = 0L
            var screenInteractive = true

            for (event in events) {
                when (event.kind) {
                    EventKind.SCREEN_OFF -> {
                        screenInteractive = false
                        activePkg = null
                        activeClass = null
                        stintStartTs = 0L
                    }
                    EventKind.SCREEN_ON -> {
                        screenInteractive = true
                    }
                    EventKind.RESUMED -> {
                        if (event.packageName in IGNORED_PACKAGES) continue
                        activePkg = event.packageName
                        activeClass = event.className
                        lastResumeTs = event.timestampMillis
                        if (event.packageName == targetPackage && screenInteractive) {
                            if (stintStartTs == 0L) {
                                stintStartTs = event.timestampMillis
                            }
                        } else {
                            stintStartTs = 0L
                        }
                    }
                    EventKind.INTERACTED -> {
                        if (event.packageName in IGNORED_PACKAGES || isInputMethodPackage(event.packageName)) continue
                        if (event.packageName == targetPackage && screenInteractive) {
                            activePkg = event.packageName
                            activeClass = event.className
                            if (stintStartTs == 0L) {
                                stintStartTs = event.timestampMillis
                            }
                        } else if (event.packageName != targetPackage) {
                            activePkg = event.packageName
                            activeClass = event.className
                            stintStartTs = 0L
                        }
                    }
                    EventKind.PAUSED -> {
                        if (event.packageName in IGNORED_PACKAGES) continue
                        if (
                            event.packageName == activePkg &&
                            (activeClass == null || event.className == null || event.className == activeClass) &&
                            (event.timestampMillis - lastResumeTs) > DYING_TASK_PAUSE_GRACE_MS
                        ) {
                            activePkg = null
                            activeClass = null
                            stintStartTs = 0L
                        }
                    }
                    EventKind.OTHER -> Unit
                }
            }

            if (activePkg != targetPackage || !screenInteractive || stintStartTs <= 0L) {
                return 0
            }
            val effectiveStart = maxOf(stintStartTs, sinceTimestampMillis)
            if (nowMillis <= effectiveStart) return 0
            return ((nowMillis - effectiveStart) / 1000L).toInt()
                .coerceIn(0, MAX_RECONCILE_GAP_SECONDS)
        }
    }

    var activePackage: String? = null
        private set
    var activeClass: String? = null
        private set
    var lastTransitionTimestampMillis: Long = 0L
        private set
    private var lastResumeTimestampMillis: Long = 0L
    private var pendingPausePackage: String? = null
    private var pendingPauseAtMillis: Long = 0L
    private var lastPausedPackage: String? = null
    private var lastPausedAtMillis: Long = 0L
    private var lockedOutPackage: String? = null
    private var lockedOutAtMillis: Long = 0L

    val hasPendingPause: Boolean
        get() = pendingPausePackage != null && pendingPausePackage == activePackage

    fun reset() {
        activePackage = null
        activeClass = null
        lastTransitionTimestampMillis = 0L
        lastResumeTimestampMillis = 0L
        pendingPausePackage = null
        pendingPauseAtMillis = 0L
        lastPausedPackage = null
        lastPausedAtMillis = 0L
        lockedOutPackage = null
        lockedOutAtMillis = 0L
    }

    /**
     * Immediately clears the tracked active package when Stillness enforces a break or daily-limit
     * lock, preventing the 3-second pause confirmation window, teardown bounces, or UsageStats
     * recency from keeping or resurrecting the locked app while the user opens unselected apps.
     */
    fun clearActiveOnLock(lockedPackage: String?, nowMillis: Long) {
        val clearedPkg = lockedPackage ?: activePackage ?: pendingPausePackage
        if (lockedPackage == null || activePackage == lockedPackage || pendingPausePackage == lockedPackage) {
            activePackage = null
            activeClass = null
            pendingPausePackage = null
            pendingPauseAtMillis = 0L
        }
        if (clearedPkg != null) {
            lastPausedPackage = clearedPkg
            lastPausedAtMillis = maxOf(lastPausedAtMillis, nowMillis)
            lockedOutPackage = clearedPkg
            lockedOutAtMillis = maxOf(lockedOutAtMillis, nowMillis)
        }
        lastTransitionTimestampMillis = maxOf(lastTransitionTimestampMillis, nowMillis)
    }

    fun processEvents(events: Sequence<SampledEvent>, nowMillis: Long = 0L) {
        for (event in events) {
            when (event.kind) {
                EventKind.SCREEN_OFF -> {
                    if (event.timestampMillis >= lastTransitionTimestampMillis) {
                        if (activePackage != null) {
                            lastPausedPackage = activePackage
                            lastPausedAtMillis = event.timestampMillis
                        }
                        activePackage = null
                        activeClass = null
                        pendingPausePackage = null
                        pendingPauseAtMillis = 0L
                        lastTransitionTimestampMillis = event.timestampMillis
                    }
                }

                EventKind.SCREEN_ON -> Unit

                EventKind.RESUMED -> {
                    if (event.packageName in IGNORED_PACKAGES) continue
                    // Ignore teardown/animation bounces of a just-locked app while HOME/BreakLock settles
                    if (
                        event.packageName == lockedOutPackage &&
                        event.timestampMillis <= lockedOutAtMillis + LOCK_TEARDOWN_GRACE_MS
                    ) {
                        continue
                    }
                    if (event.timestampMillis >= lastTransitionTimestampMillis) {
                        if (event.packageName == lockedOutPackage) {
                            lockedOutPackage = null
                            lockedOutAtMillis = 0L
                        }
                        if (event.packageName == lastPausedPackage) {
                            lastPausedPackage = null
                            lastPausedAtMillis = 0L
                        }
                        activePackage = event.packageName
                        activeClass = event.className
                        lastTransitionTimestampMillis = event.timestampMillis
                        lastResumeTimestampMillis = event.timestampMillis
                        pendingPausePackage = null
                        pendingPauseAtMillis = 0L
                    }
                }

                EventKind.INTERACTED -> {
                    if (event.packageName in IGNORED_PACKAGES) continue
                    if (event.timestampMillis >= lastTransitionTimestampMillis) {
                        if (event.packageName == activePackage && event.packageName != lockedOutPackage) {
                            // User interaction confirms the current app is still active and cancels stray pauses
                            pendingPausePackage = null
                            pendingPauseAtMillis = 0L
                            lastTransitionTimestampMillis = event.timestampMillis
                        } else if (
                            !isInputMethodPackage(event.packageName) &&
                            event.packageName != lockedOutPackage &&
                            event.packageName != lastPausedPackage
                        ) {
                            activePackage = event.packageName
                            activeClass = event.className
                            pendingPausePackage = null
                            pendingPauseAtMillis = 0L
                            lastTransitionTimestampMillis = event.timestampMillis
                        }
                    }
                }

                EventKind.PAUSED -> {
                    if (event.packageName in IGNORED_PACKAGES) continue
                    if (
                        event.timestampMillis > lastTransitionTimestampMillis &&
                        event.packageName == activePackage &&
                        (activeClass == null || event.className == null || event.className == activeClass)
                    ) {
                        // Ignore a dying task's PAUSED event delivered immediately after reopening the same app
                        if ((event.timestampMillis - lastResumeTimestampMillis) <= DYING_TASK_PAUSE_GRACE_MS) {
                            continue
                        }
                        pendingPausePackage = event.packageName
                        pendingPauseAtMillis = event.timestampMillis
                    } else if (
                        activePackage == null &&
                        event.timestampMillis > lastTransitionTimestampMillis &&
                        (event.timestampMillis - lastResumeTimestampMillis) > DYING_TASK_PAUSE_GRACE_MS
                    ) {
                        lastPausedPackage = event.packageName
                        lastPausedAtMillis = maxOf(lastPausedAtMillis, event.timestampMillis)
                        lastTransitionTimestampMillis = event.timestampMillis
                    }
                }

                EventKind.OTHER -> Unit
            }
        }

        if (
            nowMillis > 0L &&
            pendingPausePackage != null &&
            pendingPausePackage == activePackage &&
            (nowMillis - pendingPauseAtMillis) >= PAUSE_CONFIRM_DELAY_MS
        ) {
            lastPausedPackage = pendingPausePackage
            lastPausedAtMillis = pendingPauseAtMillis
            activePackage = null
            activeClass = null
            lastTransitionTimestampMillis = maxOf(lastTransitionTimestampMillis, pendingPauseAtMillis)
            pendingPausePackage = null
            pendingPauseAtMillis = 0L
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
        if (fallbackPackage == null || fallbackPackage in IGNORED_PACKAGES) {
            return
        }
        val clampedUsedAt = fallbackLastTimeUsedMillis.coerceAtMost(nowMillis)

        // Never resurrect a package we already saw pause or lock out via UsageStats recency;
        // only an explicit UsageEvents.RESUMED event may reactivate it.
        if (fallbackPackage == lockedOutPackage || fallbackPackage == lastPausedPackage) {
            return
        }

        // Never use UsageStats recency/visibility to cancel a pending pause of the same app,
        // because Android updates lastTimeUsed/lastTimeVisible when an Activity stops/closes.
        if (hasPendingPause && fallbackPackage == activePackage) {
            return
        }

        // Allow switching away when another non-IME, non-paused app has newer UsageStats recency
        if (activePackage != null && fallbackPackage != activePackage) {
            val referenceTs = if (hasPendingPause) pendingPauseAtMillis else lastTransitionTimestampMillis
            if (
                !isInputMethodPackage(fallbackPackage) &&
                clampedUsedAt > referenceTs &&
                (nowMillis - clampedUsedAt) <= RECENT_FALLBACK_MAX_AGE_MS
            ) {
                if (hasPendingPause) {
                    lastPausedPackage = activePackage
                    lastPausedAtMillis = pendingPauseAtMillis
                }
                activePackage = fallbackPackage
                activeClass = null
                pendingPausePackage = null
                pendingPauseAtMillis = 0L
                lastTransitionTimestampMillis = clampedUsedAt
            }
            return
        }

        if (activePackage != null) {
            return
        }

        // Only accept initial/stale fallback unconditionally when UsageEvents returned no transitions at all.
        // Once a PAUSED/SCREEN_OFF transition has been observed, require a strictly newer timestamp.
        if (isInitialOrStale && lastTransitionTimestampMillis == 0L) {
            if ((nowMillis - clampedUsedAt) <= RECENT_FALLBACK_MAX_AGE_MS) {
                activePackage = fallbackPackage
                activeClass = null
                pendingPausePackage = null
                pendingPauseAtMillis = 0L
                lastTransitionTimestampMillis = clampedUsedAt
            }
        } else if (
            clampedUsedAt > lastTransitionTimestampMillis &&
            (nowMillis - clampedUsedAt) <= RECENT_FALLBACK_MAX_AGE_MS
        ) {
            activePackage = fallbackPackage
            activeClass = null
            pendingPausePackage = null
            pendingPauseAtMillis = 0L
            lastTransitionTimestampMillis = clampedUsedAt
        }
    }
}
