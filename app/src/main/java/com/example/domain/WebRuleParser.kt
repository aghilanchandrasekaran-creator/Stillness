package com.example.domain

import java.net.URI
import java.util.Locale

data class ParsedWebRule(
    val domain: String,
    val pathFilter: String,
    val displayUrl: String,
    val label: String
)

object WebRuleParser {

    private val STRIP_SUBDOMAIN_PREFIXES = listOf("www.", "m.", "mobile.")

    fun parse(rawInput: String): ParsedWebRule? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        // Extract first URL-like token if user pasted surrounding text
        val token = trimmed.split(Regex("\\s+")).firstOrNull { it.contains('.') } ?: trimmed
        val withScheme = if (token.contains("://")) token else "https://$token"

        val uri = runCatching { URI(withScheme) }.getOrNull()
        val rawHost = uri?.host?.lowercase(Locale.US)
            ?: token
                .substringAfter("://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .lowercase(Locale.US)

        var cleanHost = rawHost.trim().trimEnd('.')
        for (prefix in STRIP_SUBDOMAIN_PREFIXES) {
            if (cleanHost.startsWith(prefix) && cleanHost.length > prefix.length + 2) {
                val remainder = cleanHost.removePrefix(prefix)
                if (remainder.contains('.')) {
                    cleanHost = remainder
                }
            }
        }

        if (!isValidDomain(cleanHost)) return null

        val rawPath = uri?.path?.trim()?.trimEnd('/').orEmpty()
        val pathFilter = if (rawPath.isNotEmpty() && rawPath != "/") rawPath else ""
        val displayUrl = if (pathFilter.isNotEmpty()) "$cleanHost$pathFilter" else cleanHost
        val label = buildFriendlyLabel(cleanHost, pathFilter)

        return ParsedWebRule(
            domain = cleanHost,
            pathFilter = pathFilter,
            displayUrl = displayUrl,
            label = label
        )
    }

    fun matchesHost(ruleDomain: String, queriedHost: String): Boolean {
        val normalizedRule = ruleDomain.trim().trimEnd('.').lowercase(Locale.US)
        val normalizedQuery = queriedHost.trim().trimEnd('.').lowercase(Locale.US)
        if (normalizedRule.isEmpty() || normalizedQuery.isEmpty()) return false
        return normalizedQuery == normalizedRule || normalizedQuery.endsWith(".$normalizedRule")
    }

    private fun isValidDomain(host: String): Boolean {
        if (host.length < 3 || host.length > 253 || !host.contains('.')) return false
        if (host.contains("..") || host.startsWith('.') || host.endsWith('.')) return false
        val labels = host.split('.')
        return labels.all { label ->
            label.isNotEmpty() &&
                label.length <= 63 &&
                label.first().isLetterOrDigit() &&
                label.last().isLetterOrDigit() &&
                label.all { it.isLetterOrDigit() || it == '-' }
        }
    }

    private fun buildFriendlyLabel(domain: String, pathFilter: String): String {
        val baseName = domain.substringBefore('.').replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }
        return when {
            domain == "youtube.com" && pathFilter.startsWith("/shorts") -> "YouTube Shorts"
            domain == "instagram.com" && pathFilter.startsWith("/reels") -> "Instagram Reels"
            pathFilter.isNotEmpty() -> "$baseName (${pathFilter.take(18)})"
            else -> baseName
        }
    }
}
