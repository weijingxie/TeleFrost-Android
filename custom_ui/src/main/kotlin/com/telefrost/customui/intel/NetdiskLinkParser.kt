package com.telefrost.customui.intel

import java.util.Locale

enum class CloudFileCategory(val labelZh: String) {
    ALL("全部"),
    PHOTO("图片"),
    VIDEO("视频"),
    DOCUMENT("文档"),
    APK("APK"),
    LINK("链接")
}

enum class NetdiskProvider(val labelZh: String, val shortTag: String) {
    QUARK("夸克网盘", "夸克"),
    ALIYUN("阿里云盘", "阿里"),
    BAIDU("百度网盘", "百度"),
    CLOUD_115("115 网盘", "115"),
    PIKPAK("PikPak", "PikPak"),
    OTHER_CLOUD("其他网盘", "云盘"),
    MAGNET("磁力链接", "磁力"),
    DIRECT("直链资源", "直链")
}

enum class NetdiskSource(val labelZh: String) {
    SAVED_MESSAGES("已保存"),
    CLIPBOARD("剪贴板"),
    INTEL_FEED("情报流")
}

data class ExtractedNetdiskLink(
    val id: String,
    val provider: NetdiskProvider,
    val url: String,
    val extractCode: String?,
    val titleSnippet: String,
    val source: NetdiskSource,
    val sourceTitle: String,
    val dialogId: Long = 0L,
    val messageId: Int = 0,
    val timestampSec: Int = 0
)

/**
 * Pure-Kotlin Personal Cloud 5-category classifier & Netdisk/Extract-Code extractor.
 * Covers Quark, Aliyun, Baidu, 115, PikPak, Lanzou/UC/189/Xunlei/123pan, Magnet, and Direct links,
 * pairing nearby Chinese/English extraction codes (?pwd=, 提取码, 密码, 访问码, 口令, code).
 */
object NetdiskLinkParser {

    private val URL_REGEX = Regex(
        """(magnet:\?xt=urn:btih:[A-Za-z0-9]{16,64}[^\s"'<>]*|https?://[^\s"'<>\]\)）】》」』]+)""",
        RegexOption.IGNORE_CASE
    )

    private val URL_PWD_PARAM_REGEX = Regex(
        """[?&](?:pwd|password|passcode|code|extract)=([A-Za-z0-9]{3,16})""",
        RegexOption.IGNORE_CASE
    )

    private val NEARBY_CODE_REGEX = Regex(
        """(?:提取码|提取密码|访问码|分享密码|解压密码|解压码|密码|口令|密匙|密钥|暗号|passcode|password|pwd|code)\s*[:：=是为\(\[【]?\s*([A-Za-z0-9]{3,12})""",
        RegexOption.IGNORE_CASE
    )

    private val DIRECT_FILE_EXTENSIONS = setOf(
        ".apk", ".xapk", ".zip", ".rar", ".7z", ".tar.gz", ".pdf", ".epub",
        ".mp4", ".mkv", ".mov", ".mp3", ".flac", ".dmg", ".exe", ".msi", ".iso"
    )

    private val EXTRA_CLOUD_HOSTS = listOf(
        "lanzou", "lanzn.com", "cloud.189.cn", "drive.uc.cn", "pan.xunlei.com",
        "123pan.com", "123684.com", "123865.com", "123912.com", "mega.nz",
        "drive.google.com", "mediafire.com", "onedrive.live.com", "1drv.ms", "terabox"
    )

    fun detectProvider(rawUrl: String): NetdiskProvider? {
        val lower = rawUrl.lowercase(Locale.ROOT)
        if (lower.startsWith("magnet:?xt=urn:btih:")) return NetdiskProvider.MAGNET

        val host = extractHost(lower) ?: return null
        return when {
            host == "pan.quark.cn" || host.endsWith(".quark.cn") -> NetdiskProvider.QUARK
            host == "alipan.com" || host.endsWith(".alipan.com") ||
                host == "aliyundrive.com" || host.endsWith(".aliyundrive.com") -> NetdiskProvider.ALIYUN
            host == "pan.baidu.com" || host == "yun.baidu.com" || host.endsWith(".pan.baidu.com") -> NetdiskProvider.BAIDU
            host == "115.com" || host.endsWith(".115.com") ||
                host == "115cdn.com" || host.endsWith(".115cdn.com") ||
                host == "anxia.com" || host.endsWith(".anxia.com") -> NetdiskProvider.CLOUD_115
            host == "mypikpak.com" || host.endsWith(".mypikpak.com") ||
                host == "pikpak.me" || host.endsWith(".pikpak.me") -> NetdiskProvider.PIKPAK
            EXTRA_CLOUD_HOSTS.any { host.contains(it) } -> NetdiskProvider.OTHER_CLOUD
            isDirectDownloadUrl(lower) -> NetdiskProvider.DIRECT
            else -> null
        }
    }

    fun extractAllUrls(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return URL_REGEX.findAll(text)
            .map { trimTrailingPunctuation(it.value) }
            .filter { it.length >= 10 }
            .distinct()
            .toList()
    }

    fun extractFromText(
        text: String,
        source: NetdiskSource,
        sourceTitle: String,
        dialogId: Long = 0L,
        messageId: Int = 0,
        timestampSec: Int = 0,
        extraEntityUrls: List<String> = emptyList()
    ): List<ExtractedNetdiskLink> {
        val matches = if (text.isNotBlank()) URL_REGEX.findAll(text).toList() else emptyList()
        val results = ArrayList<ExtractedNetdiskLink>()
        val seenUrls = HashSet<String>()

        for (i in matches.indices) {
            val m = matches[i]
            val cleanUrl = trimTrailingPunctuation(m.value)
            val provider = detectProvider(cleanUrl) ?: continue
            val normKey = normalizeUrlKey(cleanUrl)
            if (!seenUrls.add(normKey)) continue

            val nextMatchStart = if (i + 1 < matches.size) matches[i + 1].range.first else text.length
            val windowEnd = minOf(nextMatchStart, m.range.last + 1 + 64)
            val forwardWindow = if (m.range.last + 1 < windowEnd) {
                text.substring(m.range.last + 1, windowEnd)
            } else {
                ""
            }
            val code = extractCodeFromUrl(cleanUrl)
                ?: extractCodeFromSnippet(forwardWindow)
                ?: if (matches.size == 1) extractCodeFromSnippet(text) else null

            val titleSnippet = buildTitleSnippet(text, m.range.first, cleanUrl, sourceTitle)
            results.add(
                ExtractedNetdiskLink(
                    id = "${source.name}:$normKey",
                    provider = provider,
                    url = cleanUrl,
                    extractCode = code,
                    titleSnippet = titleSnippet,
                    source = source,
                    sourceTitle = sourceTitle,
                    dialogId = dialogId,
                    messageId = messageId,
                    timestampSec = timestampSec
                )
            )
        }

        // Also inspect entity-embedded hyperlinks (e.g. "点击下载" -> https://pan.quark.cn/s/...)
        for (rawExtra in extraEntityUrls) {
            val cleanUrl = trimTrailingPunctuation(rawExtra.trim())
            val provider = detectProvider(cleanUrl) ?: continue
            val normKey = normalizeUrlKey(cleanUrl)
            if (!seenUrls.add(normKey)) continue
            val code = extractCodeFromUrl(cleanUrl) ?: extractCodeFromSnippet(text)
            results.add(
                ExtractedNetdiskLink(
                    id = "${source.name}:$normKey",
                    provider = provider,
                    url = cleanUrl,
                    extractCode = code,
                    titleSnippet = buildTitleSnippet(text, text.length, cleanUrl, sourceTitle),
                    source = source,
                    sourceTitle = sourceTitle,
                    dialogId = dialogId,
                    messageId = messageId,
                    timestampSec = timestampSec
                )
            )
        }

        return results
    }

    fun deduplicate(items: List<ExtractedNetdiskLink>): List<ExtractedNetdiskLink> {
        val byKey = LinkedHashMap<String, ExtractedNetdiskLink>()
        for (item in items) {
            val key = normalizeUrlKey(item.url)
            val existing = byKey[key]
            if (existing == null) {
                byKey[key] = item
            } else if (existing.extractCode.isNullOrBlank() && !item.extractCode.isNullOrBlank()) {
                byKey[key] = item
            } else if (item.timestampSec > existing.timestampSec &&
                (!item.extractCode.isNullOrBlank() || existing.extractCode.isNullOrBlank())
            ) {
                byKey[key] = item
            }
        }
        return byKey.values.sortedByDescending { it.timestampSec }
    }

    /**
     * Classifies a Saved Messages entry into one of the 5 Personal Cloud categories.
     */
    fun classifyCloudCategory(
        isPhoto: Boolean,
        isVideo: Boolean,
        fileName: String?,
        mimeType: String?,
        text: String?,
        hasWebPage: Boolean,
        extraEntityUrls: List<String> = emptyList()
    ): CloudFileCategory? {
        val lowerName = fileName.orEmpty().lowercase(Locale.ROOT)
        val lowerMime = mimeType.orEmpty().lowercase(Locale.ROOT)

        if (lowerName.endsWith(".apk") ||
            lowerName.endsWith(".xapk") ||
            lowerMime == "application/vnd.android.package-archive"
        ) {
            return CloudFileCategory.APK
        }
        if (isPhoto || lowerMime.startsWith("image/")) {
            return CloudFileCategory.PHOTO
        }
        if (isVideo || lowerMime.startsWith("video/")) {
            return CloudFileCategory.VIDEO
        }
        if (!fileName.isNullOrBlank() || !mimeType.isNullOrBlank()) {
            return CloudFileCategory.DOCUMENT
        }
        if (hasWebPage || extraEntityUrls.isNotEmpty() || (!text.isNullOrBlank() && extractAllUrls(text).isNotEmpty())) {
            return CloudFileCategory.LINK
        }
        return null
    }

    fun formatRelativeTimeZh(timestampSec: Int, nowSec: Long = System.currentTimeMillis() / 1000L): String {
        if (timestampSec <= 0) return ""
        val diff = (nowSec - timestampSec).coerceAtLeast(0L)
        return when {
            diff < 60L -> "刚刚"
            diff < 3600L -> "${diff / 60L} 分钟前"
            diff < 86400L -> "${diff / 3600L} 小时前"
            diff < 172800L -> "昨天"
            diff < 604800L -> "${diff / 86400L} 天前"
            else -> "${diff / 86400L} 天前"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes < 1024L) return "${bytes} B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        return String.format(Locale.US, "%.2f GB", mb / 1024.0)
    }

    private fun extractCodeFromUrl(url: String): String? {
        return URL_PWD_PARAM_REGEX.find(url)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractCodeFromSnippet(snippet: String): String? {
        if (snippet.isBlank()) return null
        return NEARBY_CODE_REGEX.find(snippet)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractHost(lowerUrl: String): String? {
        val schemeIdx = lowerUrl.indexOf("://")
        if (schemeIdx < 0) return null
        val rest = lowerUrl.substring(schemeIdx + 3)
        val endIdx = rest.indexOfFirst { it == '/' || it == '?' || it == '#' || it == ':' }
        return (if (endIdx >= 0) rest.substring(0, endIdx) else rest).takeIf { it.isNotBlank() }
    }

    private fun isDirectDownloadUrl(lowerUrl: String): Boolean {
        val pathOnly = lowerUrl.substringBefore('?').substringBefore('#')
        if (DIRECT_FILE_EXTENSIONS.any { pathOnly.endsWith(it) }) return true
        if (lowerUrl.contains("github.com/") && lowerUrl.contains("/releases/")) return true
        return false
    }

    private fun trimTrailingPunctuation(raw: String): String {
        var end = raw.length
        while (end > 0) {
            val ch = raw[end - 1]
            if (ch == '.' || ch == ',' || ch == ';' || ch == '!' || ch == '?' ||
                ch == '。' || ch == '，' || ch == '；' || ch == '！' || ch == '？' ||
                ch == ')' || ch == ']' || ch == '}' || ch == '）' || ch == '】' || ch == '》'
            ) {
                end--
            } else {
                break
            }
        }
        return raw.substring(0, end)
    }

    private fun normalizeUrlKey(url: String): String {
        return url.trim().trimEnd('/').lowercase(Locale.ROOT)
    }

    private fun buildTitleSnippet(text: String, urlStart: Int, url: String, fallback: String): String {
        if (text.isBlank()) return fallback.ifBlank { url }
        val before = text.substring(0, urlStart.coerceIn(0, text.length)).trim()
        val line = before.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("http", ignoreCase = true) }
            .lastOrNull()
        val candidate = line ?: text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.isNotEmpty() && !it.startsWith("http", ignoreCase = true) && !it.startsWith("magnet:", ignoreCase = true) }
        return (candidate ?: fallback.ifBlank { url }).take(72)
    }
}
