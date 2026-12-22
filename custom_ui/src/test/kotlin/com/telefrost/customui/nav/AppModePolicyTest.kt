package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppModePolicyTest {

    @Test
    fun allLegacyAppModes_resolveToUnifiedFourTabShell() {
        for (mode in AppMode.entries) {
            val behavior = AppModePolicy.resolve(mode)
            assertTrue(behavior.showBottomDock)
            assertFalse(behavior.allowMinimalistDrawer)
            assertTrue(behavior.allowTabSwipe)
            assertEquals(FrostTab.CHATS.index, behavior.initialTabIndex)
        }
    }

    @Test
    fun frostTabIndices_matchV2FourTabIsolationSpec() {
        assertEquals(4, FrostTab.COUNT)
        assertEquals(FrostTab.CHATS, FrostTab.fromIndex(0))
        assertEquals("消息", FrostTab.CHATS.labelZh)
        assertEquals(FrostTab.INTEL, FrostTab.fromIndex(1))
        assertEquals("情报流", FrostTab.INTEL.labelZh)
        assertEquals(FrostTab.DISCOVER, FrostTab.fromIndex(2))
        assertEquals("发现", FrostTab.DISCOVER.labelZh)
        assertEquals(FrostTab.SETTINGS, FrostTab.fromIndex(3))
        assertEquals("设置", FrostTab.SETTINGS.labelZh)
        assertEquals(FrostTab.CHATS, FrostTab.fromIndex(99))
    }
}
