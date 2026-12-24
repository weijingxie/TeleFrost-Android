package com.telefrost.customui.tabs

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedRecommendationsTest {
    @Test
    fun includesExpectedCategoriesWithoutDeadOrDuplicateEntries() {
        assertTrue(feedRecommendations.containsKey("好羊毛"))
        assertTrue(feedRecommendations.containsKey("白嫖福利"))
        assertTrue(feedRecommendations.containsKey("抽奖活动"))
        assertTrue(feedRecommendations.containsKey("AI 情报"))

        val all = feedRecommendations.values.flatten()
        val uniqueUsernames = all.map { it.username.lowercase() }.toSet()
        assertEqualsCount(all.size, uniqueUsernames.size)
        assertTrue(all.size >= 14)
    }

    @Test
    fun feedChannelRecommendationsExcludeOpenOnlyGiveawayBotsAndGroups() {
        val all = feedRecommendations.values.flatten()
        val openOnly = all.filter { it.kind == RecommendationKind.OPEN_ONLY }
        assertTrue(openOnly.any { it.username == "MyLuckyStar8_Bot" })
        assertTrue(openOnly.any { it.username == "LuckyStar9988" })

        val channelOnly = feedChannelRecommendations()
        assertTrue(channelOnly.isNotEmpty())
        assertTrue(channelOnly.all { it.canAddToFeed })
        assertFalse(channelOnly.any { it.username == "MyLuckyStar8_Bot" })
        assertFalse(channelOnly.any { it.username == "LuckyStar9988" })
    }

    private fun assertEqualsCount(expected: Int, actual: Int) {
        assertTrue("Expected $expected unique usernames, found $actual", expected == actual)
    }
}
