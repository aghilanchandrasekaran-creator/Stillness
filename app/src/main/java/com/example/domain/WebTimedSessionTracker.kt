package com.example.domain

/**
 * Tracks per-domain elapsed timed-website usage so switching between timed domains
 * never resets accumulated time, and enforces counting rules against screen state,
 * non-app surfaces (launcher / Stillness / SystemUI), browser presence, and grace windows.
 */
class WebTimedSessionTracker {

    data class TickResult(
        val triggeredDomain: String? = null,
        val triggeredLabel: String? = null,
        val activeDomain: String? = null,
        val activeLabel: String? = null,
        val activeElapsedSeconds: Int = 0
    )

    private val lock = Any()
    private val elapsedByDomain = mutableMapOf<String, Int>()
    private val labelByDomain = mutableMapOf<String, String>()
    private val lastDnsQueryByDomain = mutableMapOf<String, Long>()

    private var activeDomain: String? = null
    private var activeLabel: String? = null
    private var lastDnsQueryMillis: Long = 0L

    fun onDomainAccessed(domain: String, label: String, nowMillis: Long) {
        synchronized(lock) {
            labelByDomain[domain] = label
            elapsedByDomain.putIfAbsent(domain, 0)
            lastDnsQueryByDomain[domain] = nowMillis
            activeDomain = domain
            activeLabel = label
            lastDnsQueryMillis = nowMillis
        }
    }

    fun pruneToEnabledTimedDomains(enabledDomains: Set<String>) {
        synchronized(lock) {
            elapsedByDomain.keys.retainAll(enabledDomains)
            labelByDomain.keys.retainAll(enabledDomains)
            lastDnsQueryByDomain.keys.retainAll(enabledDomains)
            if (activeDomain != null && activeDomain !in enabledDomains) {
                activeDomain = elapsedByDomain.keys.firstOrNull()
                activeLabel = activeDomain?.let { labelByDomain[it] }
                lastDnsQueryMillis = activeDomain?.let { lastDnsQueryByDomain[it] ?: 0L } ?: 0L
            }
        }
    }

    fun clearAll() {
        synchronized(lock) {
            elapsedByDomain.clear()
            labelByDomain.clear()
            lastDnsQueryByDomain.clear()
            activeDomain = null
            activeLabel = null
            lastDnsQueryMillis = 0L
        }
    }

    fun clearDomain(domain: String) {
        synchronized(lock) {
            elapsedByDomain.remove(domain)
            labelByDomain.remove(domain)
            lastDnsQueryByDomain.remove(domain)
            if (activeDomain == domain) {
                activeDomain = null
                activeLabel = null
                lastDnsQueryMillis = 0L
            }
        }
    }

    fun snapshot(): Triple<String?, String?, Int> {
        synchronized(lock) {
            val d = activeDomain
            val l = activeLabel
            val e = if (d != null) elapsedByDomain[d] ?: 0 else 0
            return Triple(d, l, e)
        }
    }

    fun elapsedForDomain(domain: String): Int {
        synchronized(lock) {
            return elapsedByDomain[domain] ?: 0
        }
    }

    /**
     * Advances the active timed domain only when:
     * - screen is interactive,
     * - foreground app is NOT Stillness, launcher, or SystemUI, and
     * - EITHER a timed-domain DNS query was observed within [graceResetSeconds], OR a browser is foreground.
     */
    fun advanceTick(
        stepSeconds: Int,
        nowMillis: Long,
        limitSeconds: Int,
        graceResetSeconds: Int,
        isScreenInteractive: Boolean,
        isBrowserForeground: Boolean,
        isExcludedSurfaceForeground: Boolean
    ): TickResult {
        synchronized(lock) {
            val domain = activeDomain ?: return TickResult()
            val label = activeLabel ?: domain
            val autoResetEnabled = graceResetSeconds > 0
            val recentWindowMs = if (autoResetEnabled) graceResetSeconds * 1000L else 30_000L
            val recentDnsQuery = lastDnsQueryMillis > 0L && (nowMillis - lastDnsQueryMillis) <= recentWindowMs

            val canCount = isScreenInteractive &&
                !isExcludedSurfaceForeground &&
                (recentDnsQuery || isBrowserForeground)

            if (!canCount) {
                if (!isScreenInteractive || !recentDnsQuery) {
                    if (lastDnsQueryMillis > 0L && (nowMillis - lastDnsQueryMillis) > recentWindowMs) {
                        if (autoResetEnabled) {
                            elapsedByDomain.remove(domain)
                            labelByDomain.remove(domain)
                            lastDnsQueryByDomain.remove(domain)
                        }
                        activeDomain = null
                        activeLabel = null
                        lastDnsQueryMillis = 0L
                    }
                }
                val currentElapsed = activeDomain?.let { elapsedByDomain[it] ?: 0 } ?: 0
                return TickResult(
                    activeDomain = activeDomain,
                    activeLabel = activeLabel,
                    activeElapsedSeconds = currentElapsed
                )
            }

            if (stepSeconds <= 0) {
                return TickResult(
                    activeDomain = domain,
                    activeLabel = label,
                    activeElapsedSeconds = elapsedByDomain[domain] ?: 0
                )
            }

            val updated = (elapsedByDomain[domain] ?: 0) + stepSeconds
            elapsedByDomain[domain] = updated

            if (updated >= limitSeconds) {
                // Global web break starts — clear all timed entries
                elapsedByDomain.clear()
                labelByDomain.clear()
                lastDnsQueryByDomain.clear()
                activeDomain = null
                activeLabel = null
                lastDnsQueryMillis = 0L
                return TickResult(
                    triggeredDomain = domain,
                    triggeredLabel = label
                )
            }

            return TickResult(
                activeDomain = domain,
                activeLabel = label,
                activeElapsedSeconds = updated
            )
        }
    }
}
