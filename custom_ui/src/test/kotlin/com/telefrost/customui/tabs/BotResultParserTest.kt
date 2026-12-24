package com.telefrost.customui.tabs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BotResultParserTest {
    @Test
    fun removesAdsAndUnrelatedDomainsFromBotReplies() {
        val reply = """
            中文频道 https://t.me/example_channel
            广告 https://t.me/advertiser
            代理促销 https://t.me/custom_ad
            假链接 https://example.test/t.me/not_a_result
            资源帖子 https://t.me/s/example_channel/12?comment=5&track=ignore
        """.trimIndent()
        val actual = BotResultParser.parseText(reply, setOf("代理促销"))
        assertEquals(
            listOf("https://t.me/example_channel", "https://t.me/example_channel/12?comment=5"),
            actual.map { it.url }
        )
    }

    @Test
    fun acceptsNativeLinksAndRejectsExternalOrCredentialUrls() {
        assertEquals("https://t.me/+ExampleToken", BotResultParser.normalizeUrl("https://t.me/+ExampleToken"))
        assertEquals("https://t.me/c/345678/12", BotResultParser.normalizeUrl("https://t.me/c/345678/12"))
        assertEquals("https://t.me/soso", BotResultParser.normalizeUrl("https://t.me/soso"))
        assertNull(BotResultParser.normalizeUrl("https://t.me.example.test/channel"))
        assertNull(BotResultParser.normalizeUrl("https://account@t.me/channel_name"))
    }

    @Test
    fun recognizesOnlyNavigationLabelsAsNextPage() {
        assertTrue(BotResultParser.isNext("下一页 ➡️"))
        assertTrue(BotResultParser.isNext("Next page"))
        assertFalse(BotResultParser.isNext("加入群组"))
        assertFalse(BotResultParser.isNext("购买权限"))
    }

    @Test
    fun builtinSearchBotsNormalizeFourCharUsernamesAndDisplayCase() {
        assertEquals(listOf("soso", "kuai", "smss", "cjsy"), DefaultSearchBots.usernames())
        assertEquals("soso", DefaultSearchBots.normalizeUsername("@soso"))
        assertEquals("kuai", DefaultSearchBots.normalizeUsername("https://t.me/kuai"))
        assertEquals("smss", DefaultSearchBots.normalizeUsername("t.me/smss?start=1"))
        assertEquals("cjsy", DefaultSearchBots.normalizeUsername("@CJSY"))
        assertEquals("CJSY", DefaultSearchBots.displayHandle("cjsy"))
        assertNull(DefaultSearchBots.normalizeUsername("abc"))
        assertNull(DefaultSearchBots.normalizeUsername("1abc"))
        assertTrue(BotResultParser.isAd("博彩推荐", emptySet()))
    }
}
