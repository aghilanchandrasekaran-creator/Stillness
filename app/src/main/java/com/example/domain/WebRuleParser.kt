package com.example.domain

import java.net.IDN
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
        val extractedHost = uri?.host
            ?: token
                .substringAfter("://")
                .substringBefore('/')
                .substringBefore('?')
                .substringBefore('#')
                .substringBefore(':')
                .substringAfterLast('@')

        val asciiHost = runCatching {
            IDN.toASCII(extractedHost.trim().trimEnd('.'), IDN.ALLOW_UNASSIGNED)
        }.getOrNull()?.lowercase(Locale.US) ?: return null

        var cleanHost = asciiHost.trim().trimEnd('.')
        for (prefix in STRIP_SUBDOMAIN_PREFIXES) {
            if (cleanHost.startsWith(prefix) && cleanHost.length > prefix.length + 2) {
                val remainder = cleanHost.removePrefix(prefix)
                if (remainder.contains('.')) {
                    cleanHost = remainder
                }
            }
        }

        if (!isValidDomain(cleanHost)) return null

        // DNS filtering only sees the domain, never URL paths; always store bare domains.
        val label = buildFriendlyLabel(cleanHost)
        return ParsedWebRule(
            domain = cleanHost,
            pathFilter = "",
            displayUrl = cleanHost,
            label = label
        )
    }

    fun matchesHost(ruleDomain: String, queriedHost: String): Boolean {
        val normalizedRule = runCatching {
            IDN.toASCII(ruleDomain.trim().trimEnd('.'), IDN.ALLOW_UNASSIGNED)
        }.getOrNull()?.lowercase(Locale.US) ?: return false
        val normalizedQuery = runCatching {
            IDN.toASCII(queriedHost.trim().trimEnd('.'), IDN.ALLOW_UNASSIGNED)
        }.getOrNull()?.lowercase(Locale.US) ?: return false
        if (normalizedRule.isEmpty() || normalizedQuery.isEmpty()) return false
        return normalizedQuery == normalizedRule || normalizedQuery.endsWith(".$normalizedRule")
    }

    private fun isValidDomain(host: String): Boolean {
        if (host.length < 3 || host.length > 253 || !host.contains('.')) return false
        if (host.contains("..") || host.startsWith('.') || host.endsWith('.')) return false
        if (host.any { it !in 'a'..'z' && it !in '0'..'9' && it != '.' && it != '-' }) return false
        val labels = host.split('.')
        return labels.all { label ->
            label.isNotEmpty() &&
                label.length <= 63 &&
                label.first().isAsciiAlphaNum() &&
                label.last().isAsciiAlphaNum() &&
                label.all { it.isAsciiAlphaNum() || it == '-' }
        }
    }

    private fun Char.isAsciiAlphaNum(): Boolean =
        this in 'a'..'z' || this in '0'..'9'

    private fun buildFriendlyLabel(domain: String): String {
        val baseName = domain.substringBefore('.')
        return baseName.replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString()
        }
    }
}
