package com.telefrost.customui.safety

import java.util.Locale

/**
 * Shared precision ad/gambling/doxxing/scam filter used by BOTH search-bot results
 * and the Intel Feed.
 *
 * Explicitly preserves:
 * - Community / social discussion keywords ("社群", "交流"...)
 * - Proxy / VPN / airport referral keywords ("机场", "节点", "梯子", "VPN", "专线"...)
 * - Normal deals, freebies, giveaways, limited-time free, and AI intel
 */
internal object AdFilterEngine {

    val promoAdKeywords: List<String> = listOf(
        "广告", "推广", "赞助", "商务合作", "置顶推广", "付费推广",
        "广告位", "招商", "招租", "合作联系", "赞助商",
        "ad:", "sponsored", "[ad]", "【广告】"
    )

    val gamblingKeywords: List<String> = listOf(
        "博彩", "赌场", "棋牌", "菠菜", "赌博", "网赌",
        "pg电子", "开云", "百家乐", "六合彩", "体育投注", "真人视讯"
    )

    val doxxingScamKeywords: List<String> = listOf(
        "社工库", "查档", "开盒", "短信轰炸",
        "跑分", "洗钱", "黑u", "假钞", "卡接", "代收代付",
        "盗号", "刷单", "兼职日结", "稳赚不赔"
    )

    val allDefaultKeywords: List<String> = promoAdKeywords + gamblingKeywords + doxxingScamKeywords

    private val promoUrlRegex = Regex(
        """[?&](?:start|startapp|ref)=(?:ad_|tg_ad|sponsor|promo)""",
        RegexOption.IGNORE_CASE
    )

    fun matchReason(text: String, url: String = "", customFilters: Set<String> = emptySet()): String? {
        val hay = text.lowercase(Locale.ROOT)
        val urlLower = url.lowercase(Locale.ROOT)
        if (urlLower.isNotEmpty() && promoUrlRegex.containsMatchIn(urlLower)) {
            return "推广链接"
        }
        promoAdKeywords.firstOrNull { hay.contains(it) || urlLower.contains(it) }?.let {
            return "推广广告"
        }
        gamblingKeywords.firstOrNull { hay.contains(it) || urlLower.contains(it) }?.let {
            return "赌博赌场"
        }
        doxxingScamKeywords.firstOrNull { hay.contains(it) || urlLower.contains(it) }?.let {
            return "社工灰产"
        }
        customFilters.firstOrNull { raw ->
            val word = raw.trim().lowercase(Locale.ROOT)
            word.isNotEmpty() && (hay.contains(word) || urlLower.contains(word))
        }?.let {
            return "自定义屏蔽"
        }
        return null
    }

    fun isBlocked(text: String, url: String = "", customFilters: Set<String> = emptySet()): Boolean =
        matchReason(text, url, customFilters) != null

    fun parseCustomKeywords(raw: String): Set<String> =
        raw.split(',', '，', '\n', ';', '；')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    fun <T> filterList(
        items: List<T>,
        enabled: Boolean,
        customFilters: Set<String>,
        textOf: (T) -> String,
        urlOf: (T) -> String = { "" }
    ): Pair<List<T>, Int> {
        if (!enabled) return items to 0
        val kept = ArrayList<T>(items.size)
        var blocked = 0
        for (item in items) {
            if (isBlocked(textOf(item), urlOf(item), customFilters)) {
                blocked++
            } else {
                kept.add(item)
            }
        }
        return kept to blocked
    }
}
