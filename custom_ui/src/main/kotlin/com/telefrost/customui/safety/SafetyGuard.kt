package com.telefrost.customui.safety

import java.net.URI
import java.util.Locale
import kotlin.math.ceil

/**
 * Pure-Kotlin rate-limiting, FloodWait parsing, cache TTL, and risky link detection
 * helpers designed to minimize main-account risk during daily Telegram browsing & search.
 */
internal object SafetyGuard {
    const val DEFAULT_SEARCH_COOLDOWN_MS: Long = 8_000L
    const val DEFAULT_FEED_CACHE_TTL_MS: Long = 5L * 60L * 1000L
    const val MAX_FEED_CONCURRENCY: Int = 2
    const val FEED_REQUEST_STAGGER_MS: Long = 120L

    private val floodWaitRegex = Regex("""FLOOD_WAIT_(\d+)""", RegexOption.IGNORE_CASE)
    private val floodWaitProseRegex = Regex("""flood\s+wait\s+of\s+(\d+)""", RegexOption.IGNORE_CASE)

    fun parseFloodWaitSeconds(errorText: String?): Int? {
        if (errorText.isNullOrBlank()) return null
        val match = floodWaitRegex.find(errorText) ?: floodWaitProseRegex.find(errorText) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 3600)
    }

    fun remainingCooldownSeconds(
        lastSearchAtMs: Long,
        floodLockUntilMs: Long,
        nowMs: Long,
        cooldownMs: Long = DEFAULT_SEARCH_COOLDOWN_MS,
        cooldownEnabled: Boolean = true
    ): Int {
        val floodRemainingMs = (floodLockUntilMs - nowMs).coerceAtLeast(0L)
        val normalRemainingMs = if (cooldownEnabled && lastSearchAtMs > 0L) {
            (lastSearchAtMs + cooldownMs - nowMs).coerceAtLeast(0L)
        } else {
            0L
        }
        val maxMs = maxOf(floodRemainingMs, normalRemainingMs)
        return if (maxMs <= 0L) 0 else ceil(maxMs / 1000.0).toInt()
    }

    fun isCacheFresh(
        lastFetchedAtMs: Long,
        nowMs: Long,
        ttlMs: Long = DEFAULT_FEED_CACHE_TTL_MS
    ): Boolean = lastFetchedAtMs > 0L && nowMs >= lastFetchedAtMs && (nowMs - lastFetchedAtMs) < ttlMs

    /**
     * Flags invite links (t.me/+..., joinchat/...) so the UI can present a concise anti-phishing
     * confirmation before jumping in on the user's main account.
     */
    fun isInviteLink(url: String): Boolean {
        val uri = runCatching {
            val normalized = if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else "https://$url"
            URI(normalized)
        }.getOrNull() ?: return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        if (host != "t.me" && host != "telegram.me") return false
        val path = uri.rawPath.orEmpty()
        return path.startsWith("/+") || path.startsWith("/joinchat/", ignoreCase = true)
    }
}
