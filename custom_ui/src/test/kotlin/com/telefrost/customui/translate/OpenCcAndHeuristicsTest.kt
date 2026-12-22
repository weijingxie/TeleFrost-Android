package com.telefrost.customui.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenCcAndHeuristicsTest {

    @Test
    fun openCcConverter_convertsTraditionalPhrasesAndCharacters() {
        val converted = OpenCcConverter.toSimplified("請在設定中啟用網路代理並檢查翻譯快取")
        assertEquals("请在设置中启用网络代理并检查翻译缓存", converted)
        assertTrue(OpenCcConverter.containsTraditionalChars("繁體中文軟體"))
        assertFalse(OpenCcConverter.containsTraditionalChars("简体中文软件"))
    }

    @Test
    fun languageHeuristics_detectsForeignTextAndSkipsUrlsOrChinese() {
        assertTrue(LanguageHeuristics.needsTranslationToChinese("Hello world, welcome to TeleFrost!"))
        assertTrue(LanguageHeuristics.needsTranslationToChinese("Настройки прокси"))
        assertTrue(LanguageHeuristics.needsTranslationToChinese("こんにちは世界"))

        assertFalse(LanguageHeuristics.needsTranslationToChinese("这是一段正常的简体中文消息"))
        assertFalse(LanguageHeuristics.needsTranslationToChinese("https://t.me/MooProxyBot"))
        assertFalse(LanguageHeuristics.needsTranslationToChinese("/start"))
        assertFalse(LanguageHeuristics.needsTranslationToChinese("123456"))

        // Traditional Chinese triggers only when OpenCC is enabled
        assertFalse(LanguageHeuristics.needsTranslationToChinese("這是繁體中文測試", enableOpenCC = false))
        assertTrue(LanguageHeuristics.needsTranslationToChinese("這是繁體中文測試", enableOpenCC = true))
    }

    @Test
    fun bidirectionalInputTarget_switchesBetweenChineseAndForeign() {
        assertEquals("en", LanguageHeuristics.resolveInputBidirectionalTarget("你好，请问这个代理怎么用？", "en", "zh-CN"))
        assertEquals("ja", LanguageHeuristics.resolveInputBidirectionalTarget("你好世界", "ja", "zh-CN"))
        assertEquals("zh-CN", LanguageHeuristics.resolveInputBidirectionalTarget("How much is this plan?", "en", "zh-CN"))
    }

    @Test
    fun formatBilingual_keepsOriginalWhenEnabled() {
        val bilingual = LanguageHeuristics.formatBilingual("Hello", "你好", keepOriginal = true)
        assertEquals("Hello${LanguageHeuristics.BILINGUAL_SEPARATOR}你好", bilingual)

        val replaceOnly = LanguageHeuristics.formatBilingual("Hello", "你好", keepOriginal = false)
        assertEquals("你好", replaceOnly)

        val identical = LanguageHeuristics.formatBilingual("OK", "ok", keepOriginal = true)
        assertEquals("ok", identical)
    }
}
