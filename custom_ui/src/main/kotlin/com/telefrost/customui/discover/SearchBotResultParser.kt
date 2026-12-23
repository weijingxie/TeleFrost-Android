package com.telefrost.customui.discover

import com.telefrost.customui.config.DiscoverSearchConfig

/**
 * Pure-Kotlin Telegram search-bot reply scrubber & parser (100% JVM unit-testable).
 * Extracts structured channel/group/bot/message links from Bot replies, removes ad lines
 * and sponsored buttons using default heuristics + user-editable keyword blacklist, and
 * detects Inline Callback pagination & filter buttons for silent background takeover.
 */
data class RawTextEntity(
    val offset: Int,
    val length: Int,
    val url: String
)

data class RawInlineButton(
    val text: String,
    val url: String? = null,
    val callbackData: ByteArray? = null,
    val rowIndex: Int = 0
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is RawInlineButton) return false
        return text == other.text &&
            url == other.url &&
            rowIndex == other.rowIndex &&
            callbackData.contentEquals(other.callbackData)
    }

    override fun hashCode(): Int {
        var result = text.hashCode()
        result = 31 * result + (url?.hashCode() ?: 0)
        result = 31 * result + (callbackData?.contentHashCode() ?: 0)
        result = 31 * result + rowIndex
        return result
    }
}

data class RawBotReply(
    val messageId: Int,
    val text: String,
    val entities: List<RawTextEntity> = emptyList(),
    val buttons: List<RawInlineButton> = emptyList()
)

enum class SearchResultType(val badgeZh: String) {
    CHANNEL("频道"),
    GROUP("群组"),
    BOT("机器人"),
    MESSAGE("消息"),
    LINK("链接")
}

data class ParsedSearchItem(
    val title: String,
    val url: String,
    val username: String?,
    val type: SearchResultType,
    val memberHint: String? = null,
    val snippet: String? = null
)

data class SearchPaginationButton(
    val label: String,
    val callbackData: ByteArray,
    val isNext: Boolean
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SearchPaginationButton) return false
        return label == other.label && isNext == other.isNext && callbackData.contentEquals(other.callbackData)
    }

    override fun hashCode(): Int {
        var result = label.hashCode()
        result = 31 * result + callbackData.contentHashCode()
        result = 31 * result + isNext.hashCode()
        return result
    }
}

data class SearchFilterButton(
    val label: String,
    val callbackData: ByteArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SearchFilterButton) return false
        return label == other.label && callbackData.contentEquals(other.callbackData)
    }

    override fun hashCode(): Int {
        var result = label.hashCode()
        result = 31 * result + callbackData.contentHashCode()
        return result
    }
}

data class ParsedBotSearchPage(
    val sourceMessageId: Int,
    val items: List<ParsedSearchItem>,
    val nextButton: SearchPaginationButton? = null,
    val prevButton: SearchPaginationButton? = null,
    val categoryButtons: List<SearchFilterButton> = emptyList(),
    val pageHint: String? = null,
    val filteredAdCount: Int = 0
)

object SearchBotResultParser {

    private val TG_URL_REGEX = Regex(
        """(?i)(?:https?://)?(?:t\.me|telegram\.me)/([A-Za-z0-9_+][A-Za-z0-9_+/=-]*(?:\?[^\s\])<>]*)?)"""
    )
    private val AT_HANDLE_REGEX = Regex("""(?<![A-Za-z0-9_])@([A-Za-z][A-Za-z0-9_]{3,31})\b""")
    private val LEADING_INDEX_REGEX = Regex("""^\s*(?:\d{1,3}[.、)）]\s*|[①②③④⑤⑥⑦⑧⑨⑩]\s*|[•·▪▫➤➔►▸]\s*)+""")
    private val MEMBER_COUNT_REGEX = Regex(
        """(?i)(?:[-–—|｜·]\s*|\(\s*|（\s*|\s+)(\d+(?:\.\d+)?\s*[kKwWmM万千]|\d{1,3}(?:,\d{3})+(?:\s*(?:人|成员|订阅|位|members?|subs?))?|\d+\s*(?:人|成员|订阅|位|members?|subs?))(?:\s*[)）])?\s*$"""
    )
    private val PAGE_HINT_REGEX = Regex("""(?:第\s*\d+\s*(?:/\s*\d+\s*)?页|\b\d{1,3}\s*/\s*\d{1,4}\b)""")

    private val NEXT_PAGE_TOKENS = listOf("下一页", "下页", "后一页", "next", "➡", "▶", "»", "👉", "加载更多", "更多结果")
    private val PREV_PAGE_TOKENS = listOf("上一页", "上页", "前一页", "prev", "⬅", "◀", "«", "👈")
    private val CATEGORY_TOKENS = listOf("全部", "群组", "频道", "视频", "图文", "图片", "音频", "文档", "文件", "机器人", "bot", "链接", "软件")
    private val PROMO_BUTTON_HINTS = listOf("邀请", "分享赚", "充值", "开通", "买广告", "投放", "客服", "推广", "赞助", "广告", "合作", "签到", "钱包", "我的")
    private val LOADING_HINTS = listOf("正在搜索", "搜索中", "查询中", "请稍候", "请稍等", "loading", "searching")

    fun isTransientLoadingReply(reply: RawBotReply): Boolean {
        val text = reply.text.trim()
        if (text.isEmpty() && reply.buttons.isEmpty()) return true
        if (reply.entities.isNotEmpty() || TG_URL_REGEX.containsMatchIn(text)) return false
        if (reply.buttons.any { it.callbackData != null }) return false
        val lower = text.lowercase()
        return text.length <= 80 && LOADING_HINTS.any { lower.contains(it) }
    }

    fun parse(
        reply: RawBotReply,
        adBlacklist: List<String> = DiscoverSearchConfig.DEFAULT_AD_BLACKLIST,
        selfBotUsername: String? = null
    ): ParsedBotSearchPage {
        val normalizedBlacklist = adBlacklist
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        val normalizedSelfBot = selfBotUsername
            ?.trim()
            ?.removePrefix("@")
            ?.lowercase()
            ?.takeIf { it.isNotEmpty() }

        var filteredAdCount = 0
        val itemsByUrl = LinkedHashMap<String, ParsedSearchItem>()
        var pageHint: String? = PAGE_HINT_REGEX.find(reply.text)?.value

        val text = reply.text
        val lines = splitLinesWithOffsets(text)
        for (line in lines) {
            val trimmed = line.content.trim()
            if (trimmed.isEmpty()) continue

            val lineEntities = reply.entities.filter { entity ->
                val start = entity.offset
                val end = entity.offset + entity.length
                start < line.endExclusive && end > line.start && entity.url.isNotBlank()
            }

            if (isAdText(trimmed, normalizedBlacklist)) {
                if (lineEntities.isNotEmpty() || TG_URL_REGEX.containsMatchIn(trimmed) || AT_HANDLE_REGEX.containsMatchIn(trimmed)) {
                    filteredAdCount++
                }
                continue
            }

            // Skip decorative separator / metadata lines with no links
            if (lineEntities.isEmpty() && !TG_URL_REGEX.containsMatchIn(trimmed) && !AT_HANDLE_REGEX.containsMatchIn(trimmed)) {
                continue
            }

            val detectedType = detectTypeFromLinePrefix(trimmed)
            var extractedFromEntities = false

            for (entity in lineEntities) {
                val url = normalizeTelegramOrWebUrl(entity.url) ?: continue
                if (isSelfBotOrAdUrl(url, normalizedSelfBot, normalizedBlacklist)) {
                    filteredAdCount++
                    continue
                }
                val sliceStart = (entity.offset - line.start).coerceIn(0, line.content.length)
                val sliceEnd = (entity.offset + entity.length - line.start).coerceIn(sliceStart, line.content.length)
                val rawAnchor = line.content.substring(sliceStart, sliceEnd).trim()
                if (isAdText(rawAnchor, normalizedBlacklist)) {
                    filteredAdCount++
                    continue
                }

                val parsed = buildItem(
                    rawTitle = rawAnchor.ifBlank { trimmed },
                    fullLine = trimmed,
                    url = url,
                    hintedType = detectedType
                )
                if (parsed != null) {
                    val key = canonicalUrlKey(parsed.url)
                    if (!itemsByUrl.containsKey(key)) {
                        itemsByUrl[key] = parsed
                    }
                    extractedFromEntities = true
                }
            }

            if (!extractedFromEntities) {
                val urlMatches = TG_URL_REGEX.findAll(trimmed).toList()
                if (urlMatches.isNotEmpty()) {
                    for (m in urlMatches) {
                        val url = normalizeTelegramOrWebUrl(m.value) ?: continue
                        if (isSelfBotOrAdUrl(url, normalizedSelfBot, normalizedBlacklist)) {
                            filteredAdCount++
                            continue
                        }
                        val titleCandidate = trimmed.replace(m.value, "").trim()
                        val parsed = buildItem(
                            rawTitle = titleCandidate.ifBlank { url.substringAfter("t.me/") },
                            fullLine = trimmed,
                            url = url,
                            hintedType = detectedType
                        )
                        if (parsed != null) {
                            val key = canonicalUrlKey(parsed.url)
                            if (!itemsByUrl.containsKey(key)) {
                                itemsByUrl[key] = parsed
                            }
                        }
                    }
                } else {
                    val handleMatch = AT_HANDLE_REGEX.find(trimmed)
                    if (handleMatch != null) {
                        val handle = handleMatch.groupValues[1]
                        val url = "https://t.me/$handle"
                        if (isSelfBotOrAdUrl(url, normalizedSelfBot, normalizedBlacklist)) {
                            filteredAdCount++
                        } else {
                            val titleCandidate = trimmed.replace(handleMatch.value, "").trim()
                            val parsed = buildItem(
                                rawTitle = titleCandidate.ifBlank { "@$handle" },
                                fullLine = trimmed,
                                url = url,
                                hintedType = detectedType
                            )
                            if (parsed != null) {
                                val key = canonicalUrlKey(parsed.url)
                                if (!itemsByUrl.containsKey(key)) {
                                    itemsByUrl[key] = parsed
                                }
                            }
                        }
                    }
                }
            }
        }

        // Parse inline keyboard buttons: pagination callbacks, category filters, and ad-free URL buttons
        var nextBtn: SearchPaginationButton? = null
        var prevBtn: SearchPaginationButton? = null
        val categoryButtons = ArrayList<SearchFilterButton>()
        val urlButtonCandidates = ArrayList<ParsedSearchItem>()

        for (btn in reply.buttons) {
            val label = btn.text.trim()
            if (label.isEmpty()) continue
            val lower = label.lowercase()

            if (pageHint == null) {
                PAGE_HINT_REGEX.find(label)?.let { pageHint = it.value }
            }

            if (isAdText(label, normalizedBlacklist) || (btn.url != null && isSelfBotOrAdUrl(btn.url, normalizedSelfBot, normalizedBlacklist))) {
                filteredAdCount++
                continue
            }

            val cb = btn.callbackData
            if (cb != null && cb.isNotEmpty()) {
                if (nextBtn == null && NEXT_PAGE_TOKENS.any { lower.contains(it) }) {
                    nextBtn = SearchPaginationButton(label = label, callbackData = cb, isNext = true)
                    continue
                }
                if (prevBtn == null && PREV_PAGE_TOKENS.any { lower.contains(it) }) {
                    prevBtn = SearchPaginationButton(label = label, callbackData = cb, isNext = false)
                    continue
                }
                if (categoryButtons.size < 6 &&
                    label.length <= 12 &&
                    !PROMO_BUTTON_HINTS.any { lower.contains(it) } &&
                    CATEGORY_TOKENS.any { lower.contains(it) }
                ) {
                    categoryButtons.add(SearchFilterButton(label = label, callbackData = cb))
                }
                continue
            }

            val btnUrl = btn.url?.let { normalizeTelegramOrWebUrl(it) }
            if (btnUrl != null && isTelegramUrl(btnUrl)) {
                if (PROMO_BUTTON_HINTS.any { lower.contains(it) }) {
                    filteredAdCount++
                    continue
                }
                val parsed = buildItem(
                    rawTitle = label,
                    fullLine = label,
                    url = btnUrl,
                    hintedType = detectTypeFromLinePrefix(label)
                )
                if (parsed != null) {
                    urlButtonCandidates.add(parsed)
                }
            }
        }

        // Only fold non-ad Telegram URL buttons in when the reply body itself did not already yield
        // a rich list (prevents stray sponsor banner buttons from polluting normal text-list replies)
        if (itemsByUrl.size < 3 && urlButtonCandidates.isNotEmpty()) {
            for (cand in urlButtonCandidates) {
                val key = canonicalUrlKey(cand.url)
                if (!itemsByUrl.containsKey(key)) {
                    itemsByUrl[key] = cand
                }
            }
        }

        return ParsedBotSearchPage(
            sourceMessageId = reply.messageId,
            items = itemsByUrl.values.toList(),
            nextButton = nextBtn,
            prevButton = prevBtn,
            categoryButtons = categoryButtons,
            pageHint = pageHint,
            filteredAdCount = filteredAdCount
        )
    }

    fun isAdText(text: String, normalizedBlacklist: List<String>): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        val lower = trimmed.lowercase()
        if (lower.startsWith("ad:") || lower.startsWith("ad ") || lower.startsWith("【赞助】")) {
            return true
        }
        return normalizedBlacklist.any { keyword -> keyword.isNotEmpty() && lower.contains(keyword) }
    }

    private fun isSelfBotOrAdUrl(
        rawUrl: String,
        normalizedSelfBot: String?,
        normalizedBlacklist: List<String>
    ): Boolean {
        val lower = rawUrl.lowercase()
        if (lower.contains("start=ad") || lower.contains("start=promo") || lower.contains("start=sponsor")) {
            return true
        }
        val username = extractTelegramUsername(rawUrl)?.lowercase()
        if (normalizedSelfBot != null && username != null && username == normalizedSelfBot) {
            return true
        }
        if (normalizedBlacklist.any { kw -> kw.length >= 2 && lower.contains(kw) }) {
            return true
        }
        return false
    }

    private fun buildItem(
        rawTitle: String,
        fullLine: String,
        url: String,
        hintedType: SearchResultType?
    ): ParsedSearchItem? {
        val username = extractTelegramUsername(url)
        val type = resolveResultType(url, username, hintedType)

        var cleanTitle = stripDecorations(rawTitle)
        var memberHint: String? = null

        val memberMatchFromTitle = MEMBER_COUNT_REGEX.find(cleanTitle)
        if (memberMatchFromTitle != null) {
            memberHint = memberMatchFromTitle.groupValues[1].trim()
            cleanTitle = cleanTitle.removeRange(memberMatchFromTitle.range).trim()
        }

        if (memberHint == null) {
            val memberMatchFromLine = MEMBER_COUNT_REGEX.find(fullLine)
            if (memberMatchFromLine != null) {
                memberHint = memberMatchFromLine.groupValues[1].trim()
            }
        }

        if (cleanTitle.isBlank()) {
            cleanTitle = username?.let { "@$it" } ?: url.substringAfter("://")
        }

        // Build optional concise snippet from the rest of the line if it adds context beyond title
        val residual = stripDecorations(
            fullLine
                .replace(rawTitle, "")
                .replace(url, "")
                .replace(url.removePrefix("https://"), "")
                .let { s -> if (memberHint != null) s.replace(memberHint, "") else s }
        ).trim(' ', '-', '—', '|', '｜', '·', ':', '：', '(', ')', '（', '）')

        val snippet = residual.takeIf { it.length >= 2 && !it.equals(cleanTitle, ignoreCase = true) }

        return ParsedSearchItem(
            title = cleanTitle.take(120),
            url = url,
            username = username,
            type = type,
            memberHint = memberHint,
            snippet = snippet?.take(140)
        )
    }

    private fun stripDecorations(raw: String): String {
        var s = raw.trim()
        s = LEADING_INDEX_REGEX.replace(s, "")
        // Strip leading decorative emoji icons used by Chinese search bots
        val leadingIcons = listOf(
            "📢", "📣", "👥", "👤", "💬", "🤖", "📄", "🎬", "🎥", "🖼", "🎵", "🎧",
            "📦", "📁", "🔗", "⭐", "🔥", "📌", "💎", "🚀", "🌐", "✅", "🔹", "🔸", "▫", "▪"
        )
        var changed = true
        while (changed) {
            changed = false
            val trimmed = s.trimStart()
            for (icon in leadingIcons) {
                if (trimmed.startsWith(icon)) {
                    s = trimmed.removePrefix(icon).trimStart('\uFE0F', ' ', ':', '：', '-', '|')
                    changed = true
                    break
                }
            }
        }
        return s.trim()
    }

    private fun detectTypeFromLinePrefix(line: String): SearchResultType? {
        val head = line.take(8)
        return when {
            head.contains("📢") || head.contains("📣") || head.contains("[频道]") || head.contains("【频道】") -> SearchResultType.CHANNEL
            head.contains("👥") || head.contains("💬") || head.contains("[群组]") || head.contains("【群组】") || head.contains("[群]") -> SearchResultType.GROUP
            head.contains("🤖") || head.contains("[机器人]") || head.contains("【机器人】") -> SearchResultType.BOT
            head.contains("📄") || head.contains("🎬") || head.contains("🎥") || head.contains("🖼") || head.contains("🎵") || head.contains("📦") -> SearchResultType.MESSAGE
            else -> null
        }
    }

    private fun resolveResultType(
        url: String,
        username: String?,
        hinted: SearchResultType?
    ): SearchResultType {
        val lower = url.lowercase()
        val path = lower.substringAfter("t.me/", "")
        if (path.isEmpty()) return hinted ?: SearchResultType.LINK
        val cleanPath = path.substringBefore('?').trimEnd('/')
        if (cleanPath.startsWith("+") || cleanPath.startsWith("joinchat/")) {
            return hinted ?: SearchResultType.GROUP
        }
        val segments = cleanPath.split('/').filter { it.isNotEmpty() }
        if (segments.size >= 2 && segments[1].all { it.isDigit() }) {
            return SearchResultType.MESSAGE
        }
        if (username != null && username.endsWith("bot", ignoreCase = true)) {
            return SearchResultType.BOT
        }
        return hinted ?: SearchResultType.CHANNEL
    }

    fun extractTelegramUsername(rawUrl: String): String? {
        val match = TG_URL_REGEX.find(rawUrl) ?: return null
        val tail = match.groupValues[1].substringBefore('?')
        if (tail.startsWith("+") || tail.startsWith("joinchat/", ignoreCase = true) || tail.startsWith("c/", ignoreCase = true)) {
            return null
        }
        val firstSeg = tail.substringBefore('/')
        if (firstSeg.length < 3) return null
        val reserved = setOf("s", "addstickers", "addtheme", "proxy", "socks", "share", "iv", "bg", "setlanguage", "addlist")
        if (reserved.contains(firstSeg.lowercase())) return null
        return firstSeg
    }

    private fun normalizeTelegramOrWebUrl(raw: String): String? {
        val trimmed = raw.trim().trimEnd('.', ',', ';', ')', ']', '》', '】', '。', '，')
        if (trimmed.isEmpty()) return null
        return when {
            trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            trimmed.startsWith("t.me/", ignoreCase = true) -> "https://$trimmed"
            trimmed.startsWith("telegram.me/", ignoreCase = true) -> "https://$trimmed"
            trimmed.startsWith("tg://", ignoreCase = true) -> trimmed
            else -> null
        }
    }

    private fun isTelegramUrl(url: String): Boolean {
        val lower = url.lowercase()
        return lower.startsWith("https://t.me/") ||
            lower.startsWith("http://t.me/") ||
            lower.startsWith("https://telegram.me/") ||
            lower.startsWith("tg://")
    }

    private fun canonicalUrlKey(url: String): String {
        return url.lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .replace("telegram.me/", "t.me/")
            .trimEnd('/')
    }

    private data class LineSpan(val start: Int, val endExclusive: Int, val content: String)

    private fun splitLinesWithOffsets(text: String): List<LineSpan> {
        val out = ArrayList<LineSpan>()
        var cursor = 0
        val len = text.length
        while (cursor <= len) {
            val nl = text.indexOf('\n', cursor)
            if (nl < 0) {
                out.add(LineSpan(cursor, len, text.substring(cursor, len).trimEnd('\r')))
                break
            } else {
                out.add(LineSpan(cursor, nl, text.substring(cursor, nl).trimEnd('\r')))
                cursor = nl + 1
            }
        }
        return out
    }
}
