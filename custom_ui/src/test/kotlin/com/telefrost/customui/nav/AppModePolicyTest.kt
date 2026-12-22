package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModePolicyTest {

    @Test
    fun allInOneMode_showsDock_hidesDrawer_startsOnChats_andFiltersTab1() {
        val behavior = AppModePolicy.resolve(AppMode.ALL_IN_ONE)
        assertTrue(behavior.showBottomDock)
        assertFalse(behavior.allowMinimalistDrawer)
        assertTrue(behavior.allowTabSwipe)
        assertEquals(FrostTab.CHATS.index, behavior.initialTabIndex)
        assertTrue(behavior.filterTab1ChannelsAndBots)
        assertFalse(behavior.reduceExtraTransitions)
    }

    @Test
    fun minimalistMode_hidesDock_restoresDrawer_locksSwipe_andReleasesTab1Filter() {
        val behavior = AppModePolicy.resolve(AppMode.MINIMALIST)
        assertFalse(behavior.showBottomDock)
        assertTrue(behavior.allowMinimalistDrawer)
        assertFalse(behavior.allowTabSwipe)
        assertEquals(FrostTab.CHATS.index, behavior.initialTabIndex)
        assertFalse(behavior.filterTab1ChannelsAndBots)
        assertTrue(behavior.reduceExtraTransitions)
    }

    @Test
    fun readerMode_showsDock_startsOnDiscover_andFiltersTab1() {
        val behavior = AppModePolicy.resolve(AppMode.READER)
        assertTrue(behavior.showBottomDock)
        assertFalse(behavior.allowMinimalistDrawer)
        assertTrue(behavior.allowTabSwipe)
        assertEquals(FrostTab.DISCOVER.index, behavior.initialTabIndex)
        assertTrue(behavior.filterTab1ChannelsAndBots)
    }

    @Test
    fun frostTabIndices_coverFourDistinctSlots() {
        assertEquals(4, FrostTab.COUNT)
        assertEquals(FrostTab.CHATS, FrostTab.fromIndex(0))
        assertEquals(FrostTab.DISCOVER, FrostTab.fromIndex(1))
        assertEquals(FrostTab.SPACE, FrostTab.fromIndex(2))
        assertEquals(FrostTab.ME, FrostTab.fromIndex(3))
        assertEquals(FrostTab.CHATS, FrostTab.fromIndex(99))
    }
}
