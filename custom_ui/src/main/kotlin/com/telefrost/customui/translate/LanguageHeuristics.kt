package com.telefrost.customui.translate

/**
 * Pure-Kotlin language & script heuristics for deciding whether a piece of text
 * needs translation, choosing bidirectional input target language, and formatting
 * bilingual bubble expansion cleanly.
 */
object LanguageHeuristics {

    const val BILINGUAL_SEPARATOR: String = "\n────────\n"

    private val URL_ONLY_REGEX = Regex("^https?://\\S+$", RegexOption.IGNORE_CASE)
    private val HANDLE_OR_CMD_REGEX = Regex("^[@/#][A-Za-z0-9_]+$")

    fun isChineseTarget(lang: String?): Boolean {
        val norm = lang?.trim()?.lowercase().orEmpty()
        return norm.isEmpty() || norm.startsWith("zh")
    }

    fun normalizeTargetLanguage(lang: String?): String {
        val norm = lang?.trim().orEmpty()
        if (norm.isEmpty()) return "zh-CN"
        return when (norm.lowercase()) {
            "zh", "zh-cn", "zh_cn", "zh-hans", "zh_hans" -> "zh-CN"
            "zh-tw", "zh_tw", "zh-hk", "zh_hk", "zh-hant", "zh_hant" -> "zh-TW"
            else -> norm
        }
    }

    /**
     * Returns true when [text] contains meaningful non-Chinese words (Latin, Cyrillic,
     * Japanese Kana, Korean Hangul, Arabic, etc.) that warrant translation to Chinese.
     */
    fun needsTranslationToChinese(text: String, enableOpenCC: Boolean = false): Boolean {
        val trimmed = text.trim()
        if (trimmed.length < 2) return false
        if (URL_ONLY_REGEX.matches(trimmed) || HANDLE_OR_CMD_REGEX.matches(trimmed)) return false

        var cjkCount = 0
        var foreignLetterCount = 0

        for (ch in trimmed) {
            when {
                isCjkIdeograph(ch) -> cjkCount++
                isForeignScriptLetter(ch) -> foreignLetterCount++
            }
        }

        if (foreignLetterCount == 0 && cjkCount == 0) {
            return false // Pure digits / punctuation / emoji
        }

        if (enableOpenCC && cjkCount > 0 && OpenCcConverter.containsTraditionalChars(trimmed)) {
            return true
        }

        // If the text is already overwhelmingly Chinese (>= 60% CJK), skip translating to Chinese.
        val totalLetters = cjkCount + foreignLetterCount
        if (totalLetters == 0) return false
        return (foreignLetterCount.toFloat() / totalLetters.toFloat()) >= 0.40f && foreignLetterCount >= 2
    }

    /**
     * For the chat input composer bidirectional translate button:
     * - If user typed Chinese (contains CJK), translate into [configuredInputTarget] (default "en").
     * - If user typed foreign language (no CJK), translate into [targetUiLanguage] (default "zh-CN").
     */
    fun resolveInputBidirectionalTarget(
        inputText: String,
        configuredInputTarget: String,
        targetUiLanguage: String
    ): String {
        val hasCjk = inputText.any { isCjkIdeograph(it) }
        return if (hasCjk) {
            configuredInputTarget.ifBlank { "en" }
        } else {
            normalizeTargetLanguage(targetUiLanguage)
        }
    }

    fun formatBilingual(original: String, translated: String, keepOriginal: Boolean): String {
        val cleanOrig = original.trim()
        val cleanTrans = translated.trim()
        if (!keepOriginal || cleanOrig.isEmpty() || cleanOrig.equals(cleanTrans, ignoreCase = true)) {
            return cleanTrans
        }
        return "$cleanOrig$BILINGUAL_SEPARATOR$cleanTrans"
    }

    fun isCjkIdeograph(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x4E00..0x9FFF) ||
            (code in 0x3400..0x4DBF) ||
            (code in 0xF900..0xFAFF)
    }

    private fun isForeignScriptLetter(ch: Char): Boolean {
        if (ch in 'A'..'Z' || ch in 'a'..'z') return true
        val code = ch.code
        return (code in 0x00C0..0x024F) || // Latin Extended
            (code in 0x0400..0x04FF) || // Cyrillic
            (code in 0x0600..0x06FF) || // Arabic
            (code in 0x3040..0x30FF) || // Hiragana & Katakana
            (code in 0xAC00..0xD7AF) || // Hangul
            (code in 0x0E00..0x0E7F) || // Thai
            (code in 0x0900..0x097F)    // Devanagari
    }
}
