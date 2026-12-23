package com.telefrost.customui.mods

import com.telefrost.customui.config.ConfigJson
import com.telefrost.customui.config.HardcoreModsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HardcoreModsEngineTest {

    @Test
    fun defaults_matchApprovedPhaseCSpecAndRoundTripJson() {
        val defaults = HardcoreModsConfig()
        assertTrue(defaults.antiRecallEnabled)
        assertTrue(defaults.antiRecallShowBadge)
        assertFalse(defaults.ghostHideReadReceipt)
        assertTrue(defaults.ghostMarkReadOnReply)
        assertFalse(defaults.ghostHideTypingStatus)
        assertFalse(defaults.ghostHideOnlineStatus)
        assertTrue(defaults.removeSponsoredAds)
        assertTrue(defaults.forwardWithoutQuoteByDefault)

        val custom = defaults.copy(
            ghostHideReadReceipt = true,
            ghostHideTypingStatus = true,
            ghostHideOnlineStatus = true,
            forwardWithoutQuoteByDefault = false
        )
        val decoded = ConfigJson.decodeHardcoreModsConfigOrDefault(ConfigJson.encodeHardcoreModsConfig(custom))
        assertEquals(custom, decoded)
        assertEquals(defaults, ConfigJson.decodeHardcoreModsConfigOrDefault("{bad_json"))
    }

    @Test
    fun antiRecall_isolatesPrivateAndChannelIdsWithoutCrossChannelCollisions() {
        val store = InMemoryRecalledMessageStore(maxEntries = 100)
        val engine = HardcoreModsEngine(store)

        // Private / basic-group recall (dialogId = 0 per Telegram TL_updateDeleteMessages)
        assertTrue(engine.handleIncomingDeleteMessages(account = 0, dialogId = 0L, messageIds = listOf(101, 102)))
        // Channel A (channelId = 555 -> dialogId = -555) recalls message #101 and #5
        assertTrue(engine.handleIncomingDeleteMessages(account = 0, dialogId = -555L, messageIds = listOf(5, 101)))

        // Private chat sees 101 & 102 as recalled, NOT 5 (which belonged only to channel 555)
        assertTrue(engine.isMessageRecalled(account = 0, dialogId = 8888L, channelId = 0L, messageId = 101))
        assertTrue(engine.isMessageRecalled(account = 0, dialogId = 8888L, channelId = 0L, messageId = 102))
        assertFalse(engine.isMessageRecalled(account = 0, dialogId = 8888L, channelId = 0L, messageId = 5))

        // Channel A sees 5 & 101 as recalled, NOT 102 (which belonged only to private chat!)
        assertTrue(engine.isMessageRecalled(account = 0, dialogId = -555L, channelId = 555L, messageId = 5))
        assertTrue(engine.isMessageRecalled(account = 0, dialogId = -555L, channelId = 555L, messageId = 101))
        assertFalse(engine.isMessageRecalled(account = 0, dialogId = -555L, channelId = 555L, messageId = 102))

        // Channel B (channelId = 777) must NOT see Channel A's #5 or Private #101 as recalled!
        assertFalse(engine.isMessageRecalled(account = 0, dialogId = -777L, channelId = 777L, messageId = 5))
        assertFalse(engine.isMessageRecalled(account = 0, dialogId = -777L, channelId = 777L, messageId = 101))

        // Account 1 isolation
        assertFalse(engine.isMessageRecalled(account = 1, dialogId = 8888L, channelId = 0L, messageId = 101))

        // Subtle badge formatting respects antiRecallShowBadge toggle
        assertEquals(HardcoreModsEngine.RECALLED_TIME_PREFIX, engine.formatRecalledBadgePrefix(0, -555L, 555L, 5))
        engine.updateConfig(HardcoreModsConfig(antiRecallEnabled = true, antiRecallShowBadge = false))
        assertNull(engine.formatRecalledBadgePrefix(0, -555L, 555L, 5))

        // Turning anti-recall off stops blocking incoming deletes
        engine.updateConfig(HardcoreModsConfig(antiRecallEnabled = false))
        assertFalse(engine.handleIncomingDeleteMessages(account = 0, dialogId = 0L, messageIds = listOf(200)))
        assertFalse(engine.isMessageRecalled(account = 0, dialogId = 8888L, channelId = 0L, messageId = 101))
    }

    @Test
    fun antiRecallStore_evictsOldestEntriesWhenExceedingCapacity() {
        val store = InMemoryRecalledMessageStore(maxEntries = 3)
        store.markRecalled(account = 0, dialogId = 0L, messageIds = listOf(1, 2, 3, 4), recalledAtMs = 1000L)
        assertEquals(3, store.totalCount())
        assertFalse(store.isRecalled(0, 99L, 0L, 1))
        assertTrue(store.isRecalled(0, 99L, 0L, 4))
    }

    @Test
    fun ghostMode_readPermitWindowAndIndependentTogglesWorkPrecisely() {
        var now = 10_000L
        val engine = HardcoreModsEngine(InMemoryRecalledMessageStore(), clockMs = { now })

        // Default: all 3 ghost toggles off
        assertFalse(engine.shouldBlockReadReceipt(0, 42L))
        assertFalse(engine.shouldBlockTypingStatus())
        assertFalse(engine.shouldBlockOnlineStatus())
        assertFalse(engine.shouldShowManualMarkReadAction())

        // Turn ON only hide read receipts
        engine.updateConfig(
            HardcoreModsConfig(
                ghostHideReadReceipt = true,
                ghostMarkReadOnReply = true,
                ghostHideTypingStatus = false,
                ghostHideOnlineStatus = false
            )
        )
        assertTrue(engine.shouldBlockReadReceipt(0, 42L))
        assertTrue(engine.shouldBlockReadReceipt(0, 99L))
        assertTrue(engine.shouldShowManualMarkReadAction())
        assertTrue(engine.shouldAutoMarkReadOnReply())
        assertFalse(engine.shouldBlockTypingStatus())
        assertFalse(engine.shouldBlockOnlineStatus())

        // Grant explicit read permit for dialog 42 only
        engine.grantExplicitReadPermit(account = 0, dialogId = 42L, durationMs = 5_000L)
        assertFalse(engine.shouldBlockReadReceipt(0, 42L))
        // Other dialogs remain strictly blocked
        assertTrue(engine.shouldBlockReadReceipt(0, 99L))

        // After permit expires, dialog 42 automatically re-locks
        now += 5_001L
        assertTrue(engine.shouldBlockReadReceipt(0, 42L))

        // Typing & Online toggles operate independently
        engine.updateConfig(
            HardcoreModsConfig(
                ghostHideReadReceipt = false,
                ghostHideTypingStatus = true,
                ghostHideOnlineStatus = true
            )
        )
        assertFalse(engine.shouldBlockReadReceipt(0, 42L))
        assertTrue(engine.shouldBlockTypingStatus())
        assertTrue(engine.shouldBlockOnlineStatus())
    }

    @Test
    fun sponsoredAdsAndNoQuoteForward_reflectLiveConfig() {
        val engine = HardcoreModsEngine(InMemoryRecalledMessageStore())
        assertTrue(engine.shouldBlockSponsoredMessages())
        assertTrue(engine.shouldForwardWithoutQuoteByDefault())

        engine.updateConfig(HardcoreModsConfig(removeSponsoredAds = false, forwardWithoutQuoteByDefault = false))
        assertFalse(engine.shouldBlockSponsoredMessages())
        assertFalse(engine.shouldForwardWithoutQuoteByDefault())
    }
}
