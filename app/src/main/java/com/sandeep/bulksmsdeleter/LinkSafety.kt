package com.sandeep.bulksmsdeleter

import java.net.URI
import java.util.Locale

/**
 * 100% offline, zero-network URL risk analyzer for pre-click scam/link protection.
 * Flags suspicious links before opening a browser, especially from unknown senders.
 */
object LinkSafety {

    enum class RiskLevel { LOW, MEDIUM, HIGH }

    data class UrlRisk(
        val url: String,
        val domain: String,
        val level: RiskLevel,
        val reasons: List<String>
    )

    val URL_REGEX = Regex(
        "(?i)\\b((?:https?://|www\\.)[^\\s<>\"'()]+|(?:[a-z0-9-]+\\.)+(?:com|in|net|org|co|io|xyz|top|click|icu|vip|shop|link|buzz|loan|info|ly|gd|gy|me)(?:/[^\\s<>\"'()]*)?)"
    )

    private val SHORTENERS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "cutt.ly", "shorturl.at",
        "tiny.cc", "goo.gl", "ow.ly", "buff.ly", "s.id", "rebrand.ly"
    )

    private val RISKY_TLDS = setOf(
        ".xyz", ".top", ".click", ".icu", ".vip", ".shop", ".link", ".buzz", ".loan",
        ".gq", ".ml", ".cf", ".tk", ".ga", ".work", ".rest", ".support"
    )

    private val URGENCY_KEYWORDS = listOf(
        "kyc", "blocked", "suspended", "verify now", "urgent", "expire", "penalty",
        "refund", "lottery", "winner", "prize", "account closed", "electricity", "unpaid"
    )

    private val IP_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun findUrls(text: String): List<String> =
        URL_REGEX.findAll(text).map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }.toList()

    fun normalizeUrl(raw: String): String =
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            raw
        } else {
            "https://$raw"
        }

    fun assess(rawUrl: String, senderAddress: String, messageBody: String, isKnownContact: Boolean): UrlRisk {
        val full = normalizeUrl(rawUrl)
        val domain = try {
            URI(full).host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: rawUrl.lowercase(Locale.ROOT)
        } catch (_: Exception) {
            rawUrl.substringBefore("/").lowercase(Locale.ROOT)
        }
        val reasons = mutableListOf<String>()
        var score = 0

        if (!isKnownContact) {
            val isAlpha = senderAddress.any { it.isLetter() }
            reasons.add(if (isAlpha) "Unverified sender ID ($senderAddress)" else "Sender is not in your saved contacts")
            score += 1
        }
        if (rawUrl.startsWith("http://", ignoreCase = true)) {
            reasons.add("Unencrypted HTTP link (not HTTPS)")
            score += 2
        }
        if (SHORTENERS.any { domain == it || domain.endsWith(".$it") }) {
            reasons.add("Shortened link hides the real destination")
            score += 2
        }
        if (RISKY_TLDS.any { domain.endsWith(it) }) {
            reasons.add("Domain uses a high-risk extension")
            score += 2
        }
        if (IP_REGEX.matches(domain)) {
            reasons.add("Direct IP address instead of a named website")
            score += 3
        }
        if (full.contains("@")) {
            reasons.add("Link contains '@' redirect trick")
            score += 3
        }
        if (domain.count { it == '-' } >= 2 || domain.count { it == '.' } >= 3) {
            reasons.add("Complex/lookalike subdomain pattern")
            score += 1
        }
        val lowerBody = messageBody.lowercase(Locale.ROOT)
        if (URGENCY_KEYWORDS.any { lowerBody.contains(it) }) {
            reasons.add("Message uses urgent/scam-style wording")
            score += 2
        }

        val level = when {
            score >= 4 -> RiskLevel.HIGH
            score >= 2 -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
        return UrlRisk(full, domain, level, reasons)
    }
}
