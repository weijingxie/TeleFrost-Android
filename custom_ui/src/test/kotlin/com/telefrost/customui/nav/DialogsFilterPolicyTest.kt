package com.telefrost.customui.nav

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogsFilterPolicyTest {

    @Test
    fun allCategory_keepsAllDialogsExceptHiddenSearchProxyBots() {
        val all = Tab1Selection.BuiltIn(Tab1Category.ALL)
        assertTrue(Tab1DialogMatchPolicy.matches(all, 100L, 0, false, false, true, false, false, false))
        assertTrue(Tab1DialogMatchPolicy.matches(all, -1001L, 0, false, false, false, true, false, false))
        assertTrue(Tab1DialogMatchPolicy.matches(all, -1002L, 0, false, false, false, false, true, false))
        assertTrue(Tab1DialogMatchPolicy.matches(all, 500L, 0, false, false, true, false, false, true))
        // Managed Tab 3 search-bot proxy stays hidden from ALL & BOTS
        assertFalse(
            Tab1DialogMatchPolicy.matches(
                selection = all,
                dialogId = 666L,
                folderId = 0,
                isPinned = false,
                isSelf = false,
                isUser = true,
                isGroup = false,
                isChannel = false,
                isBot = true,
                isHiddenSearchProxyBot = true
            )
        )
    }

    @Test
    fun privateCategory_matchesNonBotUsersAndTelegramService_excludesBotsGroupsChannelsSelf() {
        val priv = Tab1Selection.BuiltIn(Tab1Category.PRIVATE)
        assertTrue(Tab1DialogMatchPolicy.matches(priv, 100L, 0, false, false, true, false, false, false))
        assertTrue(
            Tab1DialogMatchPolicy.matches(
                priv,
                Tab1DialogMatchPolicy.TELEGRAM_SERVICE_USER_ID,
                0,
                false,
                false,
                true,
                false,
                false,
                false
            )
        )
        assertFalse(Tab1DialogMatchPolicy.matches(priv, 42L, 0, false, true, true, false, false, false))
        assertFalse(Tab1DialogMatchPolicy.matches(priv, 500L, 0, false, false, true, false, false, true))
        assertFalse(Tab1DialogMatchPolicy.matches(priv, -1001L, 0, false, false, false, true, false, false))
        assertFalse(Tab1DialogMatchPolicy.matches(priv, -1002L, 0, false, false, false, false, true, false))
    }

    @Test
    fun groupsChannelsBotsCategories_partitionCleanly() {
        val groups = Tab1Selection.BuiltIn(Tab1Category.GROUPS)
        val channels = Tab1Selection.BuiltIn(Tab1Category.CHANNELS)
        val bots = Tab1Selection.BuiltIn(Tab1Category.BOTS)

        assertTrue(Tab1DialogMatchPolicy.matches(groups, -1001L, 0, false, false, false, true, false, false))
        assertFalse(Tab1DialogMatchPolicy.matches(groups, -1002L, 0, false, false, false, false, true, false))

        assertTrue(Tab1DialogMatchPolicy.matches(channels, -1002L, 0, false, false, false, false, true, false))
        assertFalse(Tab1DialogMatchPolicy.matches(channels, -1001L, 0, false, false, false, true, false, false))

        assertTrue(Tab1DialogMatchPolicy.matches(bots, 500L, 0, false, false, true, false, false, true))
        assertFalse(
            Tab1DialogMatchPolicy.matches(
                bots, 666L, 0, false, false, true, false, false, true, isHiddenSearchProxyBot = true
            )
        )
    }

    @Test
    fun savedCategory_includesSavedMessagesAndPinnedDialogsOnly() {
        val saved = Tab1Selection.BuiltIn(Tab1Category.SAVED)
        assertTrue(Tab1DialogMatchPolicy.matches(saved, 42L, 0, false, true, true, false, false, false))
        assertTrue(Tab1DialogMatchPolicy.matches(saved, -1002L, 0, true, false, false, false, true, false))
        assertFalse(Tab1DialogMatchPolicy.matches(saved, 100L, 0, false, false, true, false, false, false))
    }

    @Test
    fun nonMainFolder_archive_isNeverAltered() {
        val channels = Tab1Selection.BuiltIn(Tab1Category.CHANNELS)
        assertTrue(Tab1DialogMatchPolicy.matches(channels, 100L, 1, false, false, true, false, false, false))
    }
}
