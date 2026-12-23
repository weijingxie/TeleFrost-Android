package com.telefrost.customui.discover

import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedChannelCatalogTest {

    @Test
    fun allCategoriesHaveValidChannelsAndHotSearchKeywords() {
        val handleRegex = Regex("^[A-Za-z][A-Za-z0-9_]{3,31}$")
        for (cat in CuratedCategory.entries) {
            val list = CuratedChannelCatalog.byCategory(cat)
            assertTrue("Category $cat should have curated channels", list.size >= 3)
            for (item in list) {
                assertTrue("Invalid username: ${item.username}", handleRegex.matches(item.username))
                assertTrue(item.title.isNotBlank())
                assertTrue(item.description.isNotBlank())
            }
            val keywords = CuratedChannelCatalog.HOT_SEARCH_KEYWORDS[cat].orEmpty()
            assertTrue("Category $cat should have quick search keywords", keywords.size >= 3)
        }
        assertTrue(
            "No duplicate curated usernames",
            CuratedChannelCatalog.CHANNELS.map { it.username.lowercase() }.distinct().size == CuratedChannelCatalog.CHANNELS.size
        )
    }
}
