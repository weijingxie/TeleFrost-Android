package com.telefrost.customui.discover

import com.telefrost.customui.config.ConfigJson
import com.telefrost.customui.config.DirectorySortMode
import com.telefrost.customui.config.DiscoverSearchConfig
import com.telefrost.customui.config.SearchBotProfile
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchBotResultParserTest {

    @Test
    fun parse_extractsCleanItemsStripsAdsAndDetectsPaginationCallbacks() {
        val text = buildString {
            appendLine("🔍 搜索结果（第 1/12 页）")
            appendLine("📌 赞助推广：高速机场低至 9 元 https://t.me/fake_vpn_promo")
            appendLine("1. 📢 科技前沿资讯频道 - 28.4K")
            appendLine("2. 👥 Android 开发者交流群 (5,200人)")
            appendLine("3. 🤖 翻译小助手机器人")
            appendLine("4. 🎬 经典电影分享资源 https://t.me/movie_hub/4096")
            appendLine("5. 商务合作/广告位招租联系 @ad_sales_contact")
            appendLine("6. 👥 私有邀请讨论群 https://t.me/+AbCdEfGh12345")
        }

        val chOffset = text.indexOf("科技前沿资讯频道")
        val grpOffset = text.indexOf("Android 开发者交流群")
        val botOffset = text.indexOf("翻译小助手机器人")

        val reply = RawBotReply(
            messageId = 8801,
            text = text,
            entities = listOf(
                RawTextEntity(chOffset, "科技前沿资讯频道".length, "https://t.me/tech_frontier_cn"),
                RawTextEntity(grpOffset, "Android 开发者交流群".length, "https://t.me/android_dev_cn"),
                RawTextEntity(botOffset, "翻译小助手机器人".length, "https://t.me/helper_trans_bot")
            ),
            buttons = listOf(
                RawInlineButton(text = "🔥 官方VIP赞助入口", url = "https://t.me/vip_sponsor", rowIndex = 0),
                RawInlineButton(text = "📢 频道", callbackData = "filter:channel".toByteArray(), rowIndex = 1),
                RawInlineButton(text = "👥 群组", callbackData = "filter:group".toByteArray(), rowIndex = 1),
                RawInlineButton(text = "💰 邀请赚钱", callbackData = "promo:invite".toByteArray(), rowIndex = 1),
                RawInlineButton(text = "⬅ 上一页", callbackData = "page:0".toByteArray(), rowIndex = 2),
                RawInlineButton(text = "1/12", callbackData = "noop".toByteArray(), rowIndex = 2),
                RawInlineButton(text = "下一页 ➡", callbackData = "page:2".toByteArray(), rowIndex = 2)
            )
        )

        val parsed = SearchBotResultParser.parse(
            reply = reply,
            adBlacklist = DiscoverSearchConfig.DEFAULT_AD_BLACKLIST,
            selfBotUsername = "jisou"
        )

        assertEquals(8801, parsed.sourceMessageId)
        assertEquals(5, parsed.items.size)
        assertTrue("Should filter at least 3 ad lines/buttons", parsed.filteredAdCount >= 3)
        assertEquals("第 1/12 页", parsed.pageHint)

        // Item 1: Channel with extracted member hint
        assertEquals("科技前沿资讯频道", parsed.items[0].title)
        assertEquals(SearchResultType.CHANNEL, parsed.items[0].type)
        assertEquals("tech_frontier_cn", parsed.items[0].username)
        assertEquals("28.4K", parsed.items[0].memberHint)

        // Item 2: Group
        assertEquals("Android 开发者交流群", parsed.items[1].title)
        assertEquals(SearchResultType.GROUP, parsed.items[1].type)
        assertEquals("5,200人", parsed.items[1].memberHint)

        // Item 3: Bot
        assertEquals(SearchResultType.BOT, parsed.items[2].type)
        assertEquals("helper_trans_bot", parsed.items[2].username)

        // Item 4: Message link
        assertEquals(SearchResultType.MESSAGE, parsed.items[3].type)
        assertEquals("https://t.me/movie_hub/4096", parsed.items[3].url)

        // Item 5: Invite link
        assertEquals(SearchResultType.GROUP, parsed.items[4].type)
        assertNull(parsed.items[4].username)
        assertEquals("https://t.me/+AbCdEfGh12345", parsed.items[4].url)

        // Pagination buttons
        assertNotNull(parsed.nextButton)
        assertArrayEquals("page:2".toByteArray(), parsed.nextButton!!.callbackData)
        assertNotNull(parsed.prevButton)
        assertArrayEquals("page:0".toByteArray(), parsed.prevButton!!.callbackData)

        // Category filter buttons exclude "邀请赚钱"
        assertEquals(2, parsed.categoryButtons.size)
        assertTrue(parsed.categoryButtons.none { it.label.contains("赚钱") })
    }

    @Test
    fun parse_respectsCustomUserAdBlacklistAndStripsSelfBotLinks() {
        val text = """
            1. 📢 极搜官方频道 https://t.me/jisou
            2. 👥 某某黑名单测试群 https://t.me/custom_spam_group
            3. 📢 干净的开源新闻 https://t.me/oss_daily
        """.trimIndent()

        val parsed = SearchBotResultParser.parse(
            reply = RawBotReply(messageId = 99, text = text),
            adBlacklist = listOf("黑名单测试"),
            selfBotUsername = "jisou"
        )

        assertEquals(1, parsed.items.size)
        assertEquals("oss_daily", parsed.items[0].username)
        assertEquals(2, parsed.filteredAdCount)
    }

    @Test
    fun isTransientLoadingReply_distinguishesLoadingPlaceholderFromRealResults() {
        val loading = RawBotReply(messageId = 1, text = "🔍 正在搜索中，请稍候...")
        assertTrue(SearchBotResultParser.isTransientLoadingReply(loading))

        val withLink = RawBotReply(messageId = 2, text = "搜索结果：https://t.me/kotlin_cn")
        assertFalse(SearchBotResultParser.isTransientLoadingReply(withLink))

        val empty = RawBotReply(messageId = 3, text = "")
        assertTrue(SearchBotResultParser.isTransientLoadingReply(empty))
    }

    @Test
    fun discoverSearchConfig_normalizesBotHandlesAndRoundTripsJson() {
        assertEquals("my_search_bot", SearchBotProfile.normalizeBotUsername("https://t.me/my_search_bot?start=123"))
        assertEquals("soso", SearchBotProfile.normalizeBotUsername("  @@soso  "))

        val updated = DiscoverSearchConfig()
            .withAddedBot("https://t.me/custom_find_bot", "自定义搜索")
            .withResolvedUserId("custom_find_bot", 998877L)
            .copy(
                hideManagedBotsFromTab1 = true,
                directorySortMode = DirectorySortMode.ACTIVITY
            )

        assertEquals("custom_find_bot", updated.activeBot().username)
        assertTrue(updated.managedBotUserIds().contains(998877L))
        assertTrue(updated.managedBotUsernamesLower().contains("custom_find_bot"))

        val json = ConfigJson.encodeDiscoverSearchConfig(updated)
        val decoded = ConfigJson.decodeDiscoverSearchConfigOrDefault(json)
        assertEquals(updated, decoded)

        // Corrupted payload gracefully falls back to defaults
        val fallback = ConfigJson.decodeDiscoverSearchConfigOrDefault("{bad_json")
        assertEquals(DiscoverSearchConfig.DEFAULT_BOTS.size, fallback.bots.size)
        assertTrue(fallback.hideManagedBotsFromTab1)
    }
}
