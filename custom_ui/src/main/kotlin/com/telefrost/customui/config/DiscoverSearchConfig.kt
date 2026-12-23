package com.telefrost.customui.config

import kotlinx.serialization.Serializable

@Serializable
enum class DirectorySortMode {
    PINYIN_ALPHA,
    ACTIVITY
}

@Serializable
data class SearchBotProfile(
    val username: String,
    val displayName: String,
    val description: String = "",
    val resolvedUserId: Long = 0L
) {
    fun normalizedUsername(): String = normalizeBotUsername(username)

    fun sanitized(): SearchBotProfile {
        val clean = normalizeBotUsername(username)
        val cleanName = displayName.trim().ifBlank { "@$clean" }
        return copy(
            username = clean,
            displayName = cleanName,
            description = description.trim(),
            resolvedUserId = resolvedUserId.coerceAtLeast(0L)
        )
    }

    companion object {
        fun normalizeBotUsername(raw: String): String {
            var s = raw.trim()
            if (s.startsWith("https://t.me/", ignoreCase = true)) {
                s = s.substringAfter("t.me/")
            } else if (s.startsWith("http://t.me/", ignoreCase = true)) {
                s = s.substringAfter("t.me/")
            } else if (s.startsWith("t.me/", ignoreCase = true)) {
                s = s.substringAfter("t.me/")
            }
            s = s.substringBefore('?').substringBefore('/').trim()
            while (s.startsWith("@")) {
                s = s.substring(1)
            }
            return s.filter { it.isLetterOrDigit() || it == '_' }
        }
    }
}

/**
 * Persistent configuration for Phase E Tab 3「发现与目录」:
 * - Editable list of Chinese search-group / search-channel @bots
 * - Zero-pollution toggles (auto-mute + hide managed proxy bots from Tab 1 ALL/BOTS)
 * - Customizable ad-keyword blacklist for search result scrubbing
 * - Directory sort mode preference (Chinese Pinyin A-Z vs Activity/Recency)
 */
@Serializable
data class DiscoverSearchConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val bots: List<SearchBotProfile> = DEFAULT_BOTS,
    val activeBotUsername: String = DEFAULT_BOTS.first().username,
    val hideManagedBotsFromTab1: Boolean = true,
    val autoMuteManagedBots: Boolean = true,
    val adKeywordBlacklist: List<String> = DEFAULT_AD_BLACKLIST,
    val directorySortMode: DirectorySortMode = DirectorySortMode.PINYIN_ALPHA
) {
    fun sanitized(): DiscoverSearchConfig {
        val dedupBots = LinkedHashMap<String, SearchBotProfile>()
        for (bot in bots) {
            val clean = bot.sanitized()
            if (clean.username.length >= 3) {
                dedupBots[clean.username.lowercase()] = clean
            }
        }
        val finalBots = if (dedupBots.isEmpty()) DEFAULT_BOTS else dedupBots.values.toList()
        val normalizedActive = SearchBotProfile.normalizeBotUsername(activeBotUsername)
        val activeExists = finalBots.any { it.username.equals(normalizedActive, ignoreCase = true) }
        val finalActive = if (activeExists) {
            finalBots.first { it.username.equals(normalizedActive, ignoreCase = true) }.username
        } else {
            finalBots.first().username
        }

        val cleanBlacklist = adKeywordBlacklist
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(MAX_BLACKLIST_KEYWORDS)

        return copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            bots = finalBots,
            activeBotUsername = finalActive,
            adKeywordBlacklist = cleanBlacklist
        )
    }

    fun activeBot(): SearchBotProfile {
        val clean = sanitized()
        return clean.bots.firstOrNull { it.username.equals(clean.activeBotUsername, ignoreCase = true) }
            ?: clean.bots.first()
    }

    fun withAddedBot(rawUsername: String, displayName: String, description: String = "自定义搜群 Bot"): DiscoverSearchConfig {
        val cleanUser = SearchBotProfile.normalizeBotUsername(rawUsername)
        if (cleanUser.length < 3) return this
        val existingIdx = bots.indexOfFirst { it.username.equals(cleanUser, ignoreCase = true) }
        val nextList = bots.toMutableList()
        val profile = SearchBotProfile(
            username = cleanUser,
            displayName = displayName.trim().ifBlank { "@$cleanUser" },
            description = description.trim(),
            resolvedUserId = if (existingIdx >= 0) bots[existingIdx].resolvedUserId else 0L
        )
        if (existingIdx >= 0) {
            nextList[existingIdx] = profile
        } else {
            nextList.add(profile)
        }
        return copy(bots = nextList, activeBotUsername = cleanUser).sanitized()
    }

    fun withRemovedBot(username: String): DiscoverSearchConfig {
        val clean = SearchBotProfile.normalizeBotUsername(username)
        val next = bots.filterNot { it.username.equals(clean, ignoreCase = true) }
        if (next.isEmpty()) return this
        return copy(bots = next).sanitized()
    }

    fun withResolvedUserId(username: String, userId: Long): DiscoverSearchConfig {
        if (userId <= 0L) return this
        val clean = SearchBotProfile.normalizeBotUsername(username)
        var changed = false
        val next = bots.map { bot ->
            if (bot.username.equals(clean, ignoreCase = true) && bot.resolvedUserId != userId) {
                changed = true
                bot.copy(resolvedUserId = userId)
            } else {
                bot
            }
        }
        return if (changed) copy(bots = next).sanitized() else this
    }

    fun managedBotUserIds(): Set<Long> {
        return bots.mapNotNull { it.resolvedUserId.takeIf { id -> id > 0L } }.toSet()
    }

    fun managedBotUsernamesLower(): Set<String> {
        return bots.map { it.normalizedUsername().lowercase() }.filter { it.isNotEmpty() }.toSet()
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val MAX_BLACKLIST_KEYWORDS: Int = 120

        val DEFAULT_BOTS: List<SearchBotProfile> = listOf(
            SearchBotProfile(
                username = "jisou",
                displayName = "极搜",
                description = "预设中文搜群/频道模板 · 可自由替换"
            ),
            SearchBotProfile(
                username = "soso",
                displayName = "SOSO 搜群",
                description = "预设中文资源索引模板 · 可自由替换"
            ),
            SearchBotProfile(
                username = "shso",
                displayName = "神马搜",
                description = "预设中文群组搜索模板 · 可自由替换"
            ),
            SearchBotProfile(
                username = "tgsobot",
                displayName = "TG 搜群",
                description = "预设综合频道搜索模板 · 可自由替换"
            )
        )

        val DEFAULT_AD_BLACKLIST: List<String> = listOf(
            "广告",
            "赞助",
            "推广",
            "置顶推广",
            "付费推广",
            "官方赞助",
            "VIP赞助",
            "商务合作",
            "广告位",
            "招商",
            "招租",
            "博彩",
            "棋牌",
            "菠菜",
            "赌博",
            "彩票",
            "刷单",
            "兼职日结",
            "机场",
            "梯子",
            "翻墙",
            "代充",
            "跑分",
            "联系客服",
            "赚钱",
            "返佣",
            "[AD]",
            "【广告】"
        )
    }
}
