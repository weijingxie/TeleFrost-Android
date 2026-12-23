package com.telefrost.customui.discover

import java.nio.charset.Charset
import java.util.Locale

/**
 * Lightweight zero-dependency Chinese Pinyin initial & activity sorter (100% JVM unit-testable).
 * Uses standard GBK/GB2312 Level-1 Hanzi collation boundaries (3,755 primary simplified characters)
 * augmented with common Traditional/polyphone surname overrides, yielding A..Z buckets plus '#'.
 */
object ChinesePinyinSorter {

    private val GBK_CHARSET: Charset? = runCatching { Charset.forName("GBK") }.getOrNull()

    // Standard GB2312 Level-1 phonetic section start values (area * 100 + pos) for A..Z (excluding I, U, V)
    private val SEC_POS_BOUNDS = intArrayOf(
        1601, 1637, 1833, 2078, 2274, 2302, 2433, 2594, 2787,
        3106, 3212, 3472, 3635, 3722, 3730, 3858, 4027, 4086,
        4390, 4558, 4684, 4925, 5249, 5590
    )

    private val SEC_POS_LETTERS = charArrayOf(
        'A', 'B', 'C', 'D', 'E', 'F', 'G', 'H', 'J',
        'K', 'L', 'M', 'N', 'O', 'P', 'Q', 'R', 'S',
        'T', 'W', 'X', 'Y', 'Z'
    )

    // High-frequency Traditional Chinese / GB2312 Level-2 / surname overrides
    private val EXTRA_INITIALS: Map<Char, Char> = mapOf(
        '重' to 'C', '曾' to 'Z', '单' to 'S', '仇' to 'Q', '解' to 'X',
        '查' to 'Z', '区' to 'O', '冼' to 'X', '种' to 'C', '秘' to 'B',
        '盖' to 'G', '乐' to 'Y', '长' to 'C', '朝' to 'C', '盛' to 'S',
        '廣' to 'G', '東' to 'D', '國' to 'G', '際' to 'J', '資' to 'Z',
        '訊' to 'X', '報' to 'B', '紙' to 'Z', '網' to 'W', '絡' to 'L',
        '電' to 'D', '腦' to 'N', '軟' to 'R', '體' to 'T', '開' to 'K',
        '發' to 'F', '學' to 'X', '習' to 'X', '書' to 'S', '庫' to 'K',
        '影' to 'Y', '視' to 'S', '劇' to 'J', '動' to 'D', '漫' to 'M',
        '遊' to 'Y', '戲' to 'X', '音' to 'Y', '樂' to 'Y', '頻' to 'P',
        '道' to 'D', '群' to 'Q', '組' to 'Z', '機' to 'J', '器' to 'Q',
        '聯' to 'L', '繫' to 'X', '張' to 'Z', '陳' to 'C', '劉' to 'L',
        '楊' to 'Y', '黃' to 'H', '趙' to 'Z', '吳' to 'W', '孫' to 'S',
        '馬' to 'M', '鄭' to 'Z', '謝' to 'X', '鄧' to 'D', '許' to 'X',
        '蕭' to 'X', '葉' to 'Y', '蘇' to 'S', '盧' to 'L', '蔣' to 'J',
        '賈' to 'J', '鄒' to 'Z', '熊' to 'X', '錢' to 'Q', '萬' to 'W',
        '歐' to 'O', '陽' to 'Y', '雲' to 'Y', '風' to 'F', '飛' to 'F',
        '龍' to 'L', '鳳' to 'F', '華' to 'H', '臺' to 'T', '台' to 'T',
        '灣' to 'W', '港' to 'G', '澳' to 'A', '極' to 'J', '搜' to 'S',
        '清' to 'Q', '霜' to 'S', '藍' to 'L', '綠' to 'L', '紅' to 'H',
        '黑' to 'H', '銀' to 'Y', '鐵' to 'T', '點' to 'D', '線' to 'X',
        '無' to 'W', '為' to 'W', '與' to 'Y', '這' to 'Z', '說' to 'S',
        '時' to 'S', '間' to 'J', '經' to 'J', '濟' to 'J', '財' to 'C',
        '聞' to 'W', '論' to 'L', '壇' to 'T', '社' to 'S', '區' to 'Q',
        '喵' to 'M', '咩' to 'M', '萌' to 'M', '哒' to 'D', '嗯' to 'E',
        '丨' to 'G', '丶' to 'Z', '〇' to 'L', '犇' to 'B', '鑫' to 'X',
        '淼' to 'M', '森' to 'S', '焱' to 'Y', '垚' to 'Y', '皓' to 'H',
        '昊' to 'H', '茗' to 'M', '琪' to 'Q', '琦' to 'Q', '琳' to 'L',
        '瑾' to 'J', '瑜' to 'Y', '轩' to 'X', '宇' to 'Y', '宸' to 'C',
        '梓' to 'Z', '沐' to 'M', '汐' to 'X', '悦' to 'Y', '怡' to 'Y',
        '婧' to 'J', '婷' to 'T', '雯' to 'W', '萱' to 'X', '瑶' to 'Y',
        '晗' to 'H', '晨' to 'C', '曦' to 'X', '睿' to 'R', '泽' to 'Z',
        '彦' to 'Y', '硕' to 'S', '熠' to 'Y', '奕' to 'Y', '岚' to 'L'
    )

    /**
     * Returns uppercase ASCII 'A'..'Z' for English letters or Chinese characters, or '#' otherwise.
     */
    fun initialLetter(rawName: String): Char {
        val cleaned = rawName.trimStart { ch ->
            ch.isWhitespace() || (!ch.isLetterOrDigit() && !isHanzi(ch))
        }
        if (cleaned.isEmpty()) return '#'
        val ch = cleaned[0]
        return charToInitial(ch)
    }

    fun charToInitial(ch: Char): Char {
        if (ch in 'A'..'Z') return ch
        if (ch in 'a'..'z') return ch.uppercaseChar()
        if (ch in '\uFF21'..'\uFF3A') return ('A'.code + (ch.code - '\uFF21'.code)).toChar()
        if (ch in '\uFF41'..'\uFF5A') return ('A'.code + (ch.code - '\uFF41'.code)).toChar()

        EXTRA_INITIALS[ch]?.let { return it }

        if (isHanzi(ch)) {
            gbkInitial(ch)?.let { return it }
        }
        return '#'
    }

    /**
     * Generates a compact sortable Pinyin-initial prefix key for ordering items inside the same bucket.
     */
    fun sortKey(rawName: String): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return "~"
        val sb = StringBuilder(trimmed.length * 2)
        val first = initialLetter(trimmed)
        sb.append(if (first == '#') '~' else first)
        sb.append('|')
        for (i in 0 until minOf(trimmed.length, 16)) {
            val c = trimmed[i]
            val init = charToInitial(c)
            if (init != '#') {
                sb.append(init)
            } else {
                sb.append(c.lowercaseChar())
            }
        }
        sb.append('|')
        sb.append(trimmed.lowercase(Locale.ROOT))
        return sb.toString()
    }

    /**
     * Groups items by Pinyin initial ('A'..'Z', then '#') with deterministic intra-section ordering.
     */
    fun <T> groupByPinyinInitial(
        items: List<T>,
        nameSelector: (T) -> String
    ): List<Pair<Char, List<T>>> {
        if (items.isEmpty()) return emptyList()
        val buckets = LinkedHashMap<Char, MutableList<T>>()
        val sorted = items.sortedBy { sortKey(nameSelector(it)) }
        for (item in sorted) {
            val initial = initialLetter(nameSelector(item))
            buckets.getOrPut(initial) { ArrayList() }.add(item)
        }
        val keys = buckets.keys.sortedWith(compareBy<Char> { if (it == '#') 1 else 0 }.thenBy { it })
        return keys.map { k -> k to buckets[k]!!.toList() }
    }

    /**
     * Sorts items by recent activity (descending timestamp), then unread count, then Pinyin name.
     */
    fun <T> sortByActivity(
        items: List<T>,
        lastActivitySecSelector: (T) -> Int,
        unreadCountSelector: (T) -> Int = { 0 },
        nameSelector: (T) -> String
    ): List<T> {
        return items.sortedWith(
            compareByDescending<T> { lastActivitySecSelector(it) }
                .thenByDescending { unreadCountSelector(it) }
                .thenBy { sortKey(nameSelector(it)) }
        )
    }

    private fun isHanzi(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) || (code in 0x3400..0x4DBF)
    }

    private fun gbkInitial(ch: Char): Char? {
        val cs = GBK_CHARSET ?: return null
        val bytes = ch.toString().toByteArray(cs)
        if (bytes.size != 2) return null
        val area = (bytes[0].toInt() and 0xFF) - 160
        val pos = (bytes[1].toInt() and 0xFF) - 160
        if (area !in 16..55 || pos !in 1..94) return null
        val secPos = area * 100 + pos
        for (i in 0 until SEC_POS_LETTERS.size) {
            if (secPos >= SEC_POS_BOUNDS[i] && secPos < SEC_POS_BOUNDS[i + 1]) {
                return SEC_POS_LETTERS[i]
            }
        }
        return null
    }
}
