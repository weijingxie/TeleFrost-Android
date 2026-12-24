package com.telefrost.customui.intel

import java.util.Locale

/**
 * Filter chips & auto-tag categories for Tab 2「情报流」:
 * highlights 羊毛 (deals/cashback), 白嫖 (freebies/free quotas), 抽奖 (giveaways/lotteries),
 * AI 情报 (frontier models/tools), and 好价 (sharing/VPS/price comparison).
 */
enum class IntelFeedCategory(
    val labelZh: String,
    val badgeColorHex: Long
) {
    ALL("全部", 0xFF475569),
    WOOL("羊毛", 0xFFF97316),
    FREEBIE("白嫖", 0xFF10B981),
    GIVEAWAY("抽奖", 0xFFEC4899),
    AI("AI 情报", 0xFF0284C7),
    DEAL("好价", 0xFF8B5CF6)
}

/**
 * Pure-Kotlin keyword & URL classifier for Tab 2 Intel Feed posts (100% JVM unit-testable).
 */
object IntelDealClassifier {

    private val GIVEAWAY_KEYWORDS = listOf(
        "抽奖", "中奖", "开奖", "抽送", "抽一位", "抽两位", "抽三位", "抽5", "抽10", "转发抽", "参与抽",
        "送会员", "送账号", "幸运星", "福利抽", "大福利", "宠粉", "giveaway", "raffle", "lottery",
        "myluckystar"
    )

    private val FREEBIE_KEYWORDS = listOf(
        "白嫖", "免费领", "免费送", "免费用", "免费额度", "送额度", "限免", "零元", "0元", "0 元",
        "免费白嫖", "永久免费", "开源免费", "兑换码", "激活码", "体验卡", "测试额度", "邀请码互填",
        "注册送", "打卡送", "签到领", "福利站", "免费api", "免费 api", "公益站", "公益api", "免费订阅"
    )

    private val WOOL_KEYWORDS = listOf(
        "羊毛", "薅羊毛", "线报", "返现", "抵扣", "立减", "红包", "优惠券", "代金券", "折扣码", "优惠码",
        "神价", "史低", "bug价", "漏洞价", "补贴", "满减", "领券", "券后", "返利", "白菜价", "活动汇总"
    )

    private val AI_KEYWORDS = listOf(
        "chatgpt", "openai", "gpt-4", "gpt-5", "gpt4", "gpt5", "gemini", "claude", "anthropic",
        "deepseek", "muse ai", "muse", "llm", "大模型", "人工智能", "ai情报", "ai资讯", "ai新闻",
        "midjourney", "sora", "codex", "cursor", "windsurf", "copilot", "api额度", "api 额度",
        "公益api", "公益 api", "免费api", "免费 api", "中转站", "提示词", "prompt"
    )

    private val DEAL_KEYWORDS = listOf(
        "拼车", "合租", "比价", "车位", "家庭组", "vps", "小鸡", "补货", "特价", "低价", "续费",
        "月付", "年付", "促销", "黑五", "折扣", "发车", "翻车", "机场", "家宽", "专线"
    )

    fun classify(
        text: String,
        channelTitle: String = "",
        extraUrls: List<String> = emptyList()
    ): List<IntelFeedCategory> {
        val combined = buildString(text.length + channelTitle.length + 64) {
            append(channelTitle.lowercase(Locale.ROOT)).append('\n')
            append(text.lowercase(Locale.ROOT))
            for (u in extraUrls) {
                append(' ').append(u.lowercase(Locale.ROOT))
            }
        }
        if (combined.isBlank()) return emptyList()

        val tags = ArrayList<IntelFeedCategory>(3)
        if (GIVEAWAY_KEYWORDS.any { combined.contains(it) }) {
            tags.add(IntelFeedCategory.GIVEAWAY)
        }
        if (FREEBIE_KEYWORDS.any { combined.contains(it) }) {
            tags.add(IntelFeedCategory.FREEBIE)
        }
        if (WOOL_KEYWORDS.any { combined.contains(it) }) {
            tags.add(IntelFeedCategory.WOOL)
        }
        if (AI_KEYWORDS.any { matchesAiKeyword(combined, it) }) {
            tags.add(IntelFeedCategory.AI)
        }
        if (DEAL_KEYWORDS.any { combined.contains(it) }) {
            tags.add(IntelFeedCategory.DEAL)
        }
        return tags
    }

    fun matchesFilter(tags: List<IntelFeedCategory>, filter: IntelFeedCategory): Boolean {
        if (filter == IntelFeedCategory.ALL) return true
        return tags.contains(filter)
    }

    fun countByCategory(itemsTags: List<List<IntelFeedCategory>>): Map<IntelFeedCategory, Int> {
        val counts = LinkedHashMap<IntelFeedCategory, Int>()
        counts[IntelFeedCategory.ALL] = itemsTags.size
        for (cat in IntelFeedCategory.entries) {
            if (cat == IntelFeedCategory.ALL) continue
            counts[cat] = itemsTags.count { it.contains(cat) }
        }
        return counts
    }

    private fun matchesAiKeyword(haystack: String, keyword: String): Boolean {
        // Avoid matching "muse" inside unrelated words like "museum" or "amusement"
        return if (keyword == "muse") {
            MUSE_WORD_REGEX.containsMatchIn(haystack)
        } else {
            haystack.contains(keyword)
        }
    }

    private val MUSE_WORD_REGEX = Regex("""\bmuse\b""")
}
