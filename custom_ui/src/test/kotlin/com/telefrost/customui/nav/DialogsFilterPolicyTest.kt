package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialogsFilterPolicyTest {

    @Test
    fun allInOneAndReaderModes_hideUnpinnedChannelsAndBotsOnMainFolder() {
        for (mode in listOf(AppMode.ALL_IN_ONE, AppMode.READER)) {
            assertTrue(
                DialogsFilterPolicy.shouldHideDialog(
                    appMode = mode,
                    dialogId = -1001234567890L,
                    folderId = 0,
                    isPinned = false,
                    isChannel = true,
                    isBot = false,
                    selfUserId = 42L
                )
            )
            assertTrue(
                DialogsFilterPolicy.shouldHideDialog(
                    appMode = mode,
                    dialogId = 987654321L,
                    folderId = 0,
                    isPinned = false,
                    isChannel = false,
                    isBot = true,
                    selfUserId = 42L
                )
            )
        }
    }

    @Test
    fun minimalistMode_neverHidesChannelsOrBots() {
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.MINIMALIST,
                dialogId = -1001234567890L,
                folderId = 0,
                isPinned = false,
                isChannel = true,
                isBot = false,
                selfUserId = 42L
            )
        )
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.MINIMALIST,
                dialogId = 987654321L,
                folderId = 0,
                isPinned = false,
                isChannel = false,
                isBot = true,
                selfUserId = 42L
            )
        )
    }

    @Test
    fun preservesPinnedArchiveSavedMessagesServiceChatAndGroups() {
        // Pinned channel -> preserved
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.ALL_IN_ONE,
                dialogId = -100123L,
                folderId = 0,
                isPinned = true,
                isChannel = true,
                isBot = false,
                selfUserId = 42L
            )
        )
        // Archived channel (folderId = 1) -> preserved
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.ALL_IN_ONE,
                dialogId = -100123L,
                folderId = 1,
                isPinned = false,
                isChannel = true,
                isBot = false,
                selfUserId = 42L
            )
        )
        // Saved Messages (self) -> preserved even if misclassified
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.ALL_IN_ONE,
                dialogId = 42L,
                folderId = 0,
                isPinned = false,
                isChannel = false,
                isBot = true,
                selfUserId = 42L
            )
        )
        // Telegram official service account (777000) -> preserved
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.ALL_IN_ONE,
                dialogId = DialogsFilterPolicy.TELEGRAM_SERVICE_USER_ID,
                folderId = 0,
                isPinned = false,
                isChannel = false,
                isBot = true,
                selfUserId = 42L
            )
        )
        // Private chats & megagroups (isChannel=false, isBot=false) -> preserved
        assertFalse(
            DialogsFilterPolicy.shouldHideDialog(
                appMode = AppMode.ALL_IN_ONE,
                dialogId = -100555L,
                folderId = 0,
                isPinned = false,
                isChannel = false,
                isBot = false,
                selfUserId = 42L
            )
        )
    }
}
