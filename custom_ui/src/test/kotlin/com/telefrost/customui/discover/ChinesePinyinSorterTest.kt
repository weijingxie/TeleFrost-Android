package com.telefrost.customui.discover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChinesePinyinSorterTest {

    @Test
    fun initialLetter_handlesSimplifiedTraditionalAsciiAndSymbols() {
        assertEquals('A', ChinesePinyinSorter.initialLetter("Alice"))
        assertEquals('Z', ChinesePinyinSorter.initialLetter("zack"))
        assertEquals('A', ChinesePinyinSorter.initialLetter("阿里云盘"))
        assertEquals('B', ChinesePinyinSorter.initialLetter("北京交流群"))
        assertEquals('Q', ChinesePinyinSorter.initialLetter("清霜电报"))
        assertEquals('Z', ChinesePinyinSorter.initialLetter("张三"))
        assertEquals('W', ChinesePinyinSorter.initialLetter("王小明"))
        assertEquals('C', ChinesePinyinSorter.initialLetter("重庆频道"))
        assertEquals('G', ChinesePinyinSorter.initialLetter("廣東資訊"))
        assertEquals('#', ChinesePinyinSorter.initialLetter("12345数字群"))
        assertEquals('#', ChinesePinyinSorter.initialLetter("🚀 999"))
        // Leading emoji followed by Chinese letter skips decorative emoji to pick Hanzi initial
        assertEquals('K', ChinesePinyinSorter.initialLetter("🚀 开源社区"))
    }

    @Test
    fun groupByPinyinInitial_ordersAtoZThenHashBucketLast() {
        val raw = listOf("张三", "10086", "Alice", "北京", "清霜", "Bob")
        val grouped = ChinesePinyinSorter.groupByPinyinInitial(raw) { it }
        val letters = grouped.map { it.first }

        assertEquals(listOf('A', 'B', 'Q', 'Z', '#'), letters)
        assertEquals(listOf("Alice"), grouped[0].second)
        assertEquals(2, grouped[1].second.size)
        assertTrue(grouped[1].second.containsAll(listOf("Bob", "北京")))
        assertEquals(listOf("10086"), grouped.last().second)
    }

    @Test
    fun sortByActivity_ranksRecentThenUnreadThenName() {
        data class Item(val name: String, val ts: Int, val unread: Int)

        val items = listOf(
            Item("旧群", 1000, 5),
            Item("最新频道", 5000, 0),
            Item("同时无未读", 3000, 0),
            Item("同时有未读", 3000, 12)
        )

        val sorted = ChinesePinyinSorter.sortByActivity(
            items = items,
            lastActivitySecSelector = { it.ts },
            unreadCountSelector = { it.unread },
            nameSelector = { it.name }
        )

        assertEquals(listOf("最新频道", "同时有未读", "同时无未读", "旧群"), sorted.map { it.name })
    }
}
