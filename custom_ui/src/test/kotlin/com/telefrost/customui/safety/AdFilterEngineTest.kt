package com.telefrost.customui.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdFilterEngineTest {
    @Test
    fun blocksPromoGamblingAndDoxxingScams() {
        assertEquals("推广广告", AdFilterEngine.matchReason("置顶推广：请联系商务合作"))
        assertEquals("推广广告", AdFilterEngine.matchReason("Sponsored channel [AD]"))
        assertEquals("赌博赌场", AdFilterEngine.matchReason("PG电子 百家乐 体育投注 线上赌场"))
        assertEquals("社工灰产", AdFilterEngine.matchReason("免费社工库 查档 开盒 短信轰炸"))
        assertEquals("社工灰产", AdFilterEngine.matchReason("跑分洗钱黑U 代收代付"))
        assertEquals("推广链接", AdFilterEngine.matchReason("正常标题", "https://t.me/somebot?start=ad_12345"))
        assertEquals("推广链接", AdFilterEngine.matchReason("正常标题", "https://t.me/somebot?start=sponsor_9"))
    }

    @Test
    fun preservesCommunityProxyAirportDealsFreebiesGiveawaysAndAi() {
        assertNull(AdFilterEngine.matchReason("NodeSeek 官方社群交流与讨论"))
        assertNull(AdFilterEngine.matchReason("优质机场节点推荐，IPLC 专线梯子 VPN 测速"))
        assertNull(AdFilterEngine.matchReason("今日好羊毛：Steam 喜加一限免领取，白嫖福利汇总"))
        assertNull(AdFilterEngine.matchReason("LuckyStar 社区抽奖活动：送 VPS 与 AI 免费额度"))
        assertNull(AdFilterEngine.matchReason("OpenMinds 公益站每日发放 GPT/Gemini 兑换码"))
        assertFalse(AdFilterEngine.isBlocked("社群交流群", "https://t.me/nodeseekg"))
    }

    @Test
    fun supportsCustomKeywordsAndListFilteringWithCounts() {
        val custom = AdFilterEngine.parseCustomKeywords("代练, 卖课，\n引流测试")
        assertEquals(setOf("代练", "卖课", "引流测试"), custom)
        assertTrue(AdFilterEngine.isBlocked("专业代练上分", customFilters = custom))
        assertEquals("自定义屏蔽", AdFilterEngine.matchReason("优质卖课合集", customFilters = custom))

        val items = listOf("Steam 限免好羊毛", "线上赌场 PG电子", "机场节点测速", "商务合作广告位")
        val (kept, blocked) = AdFilterEngine.filterList(items, enabled = true, customFilters = custom, textOf = { it })
        assertEquals(listOf("Steam 限免好羊毛", "机场节点测速"), kept)
        assertEquals(2, blocked)

        val (keptDisabled, blockedDisabled) = AdFilterEngine.filterList(items, enabled = false, customFilters = custom, textOf = { it })
        assertEquals(4, keptDisabled.size)
        assertEquals(0, blockedDisabled)
    }
}
