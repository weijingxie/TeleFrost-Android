package com.telefrost.customui.intel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IntelDealClassifierTest {

    @Test
    fun classify_detectsGiveawayFreebieWoolAiAndDealAccurately() {
        val lotteryTags = IntelDealClassifier.classify(
            text = "【宠粉抽奖】转发抽三位送一年会员，使用 @MyLuckyStar8_Bot 开奖",
            channelTitle = "福利线报"
        )
        assertTrue(lotteryTags.contains(IntelFeedCategory.GIVEAWAY))

        val freebieTags = IntelDealClassifier.classify(
            text = "LINUX DO 公益 API 免费额度限免领取，附兑换码！",
            channelTitle = "白嫖聚合"
        )
        assertTrue(freebieTags.contains(IntelFeedCategory.FREEBIE))
        assertTrue(freebieTags.contains(IntelFeedCategory.AI))

        val woolTags = IntelDealClassifier.classify(
            text = "京东神价史低线报：领券立减 30 元再返现红包",
            channelTitle = "羊毛日报"
        )
        assertTrue(woolTags.contains(IntelFeedCategory.WOOL))

        val dealTags = IntelDealClassifier.classify(
            text = "ChatGPT Plus 家庭组拼车还差 2 个车位，月付特价",
            channelTitle = "NodeSeek"
        )
        assertTrue(dealTags.contains(IntelFeedCategory.AI))
        assertTrue(dealTags.contains(IntelFeedCategory.DEAL))
    }

    @Test
    fun classify_avoidsFalsePositiveOnMuseumForMuseKeyword() {
        val museumTags = IntelDealClassifier.classify(
            text = "We visited the national museum and amusement park yesterday.",
            channelTitle = "Travel Diary"
        )
        assertFalse(museumTags.contains(IntelFeedCategory.AI))

        val museAiTags = IntelDealClassifier.classify(
            text = "Meta Muse model benchmark just dropped today!",
            channelTitle = "Tech Updates"
        )
        assertTrue(museAiTags.contains(IntelFeedCategory.AI))
    }

    @Test
    fun matchesFilterAndCounts_workAsExpected() {
        val all = listOf(
            listOf(IntelFeedCategory.GIVEAWAY, IntelFeedCategory.FREEBIE),
            listOf(IntelFeedCategory.WOOL),
            listOf(IntelFeedCategory.AI),
            emptyList()
        )
        val counts = IntelDealClassifier.countByCategory(all)
        assertEquals(4, counts[IntelFeedCategory.ALL])
        assertEquals(1, counts[IntelFeedCategory.GIVEAWAY])
        assertEquals(1, counts[IntelFeedCategory.FREEBIE])
        assertEquals(1, counts[IntelFeedCategory.WOOL])
        assertEquals(1, counts[IntelFeedCategory.AI])
        assertEquals(0, counts[IntelFeedCategory.DEAL])

        assertTrue(IntelDealClassifier.matchesFilter(all[0], IntelFeedCategory.ALL))
        assertTrue(IntelDealClassifier.matchesFilter(all[0], IntelFeedCategory.GIVEAWAY))
        assertFalse(IntelDealClassifier.matchesFilter(all[1], IntelFeedCategory.GIVEAWAY))
    }
}
