package com.telefrost.customui.safety

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGuardTest {
    @Test
    fun parsesFloodWaitDurationsSafely() {
        assertEquals(42, SafetyGuard.parseFloodWaitSeconds("FLOOD_WAIT_42"))
        assertEquals(120, SafetyGuard.parseFloodWaitSeconds("A flood wait of 120 seconds is required"))
        assertEquals(3600, SafetyGuard.parseFloodWaitSeconds("FLOOD_WAIT_99999"))
        assertNull(SafetyGuard.parseFloodWaitSeconds("NETWORK_ERROR"))
        assertNull(SafetyGuard.parseFloodWaitSeconds(null))
    }

    @Test
    fun calculatesCooldownAndFloodLockRemainingSeconds() {
        assertEquals(0, SafetyGuard.remainingCooldownSeconds(lastSearchAtMs = 0L, floodLockUntilMs = 0L, nowMs = 10_000L))
        assertEquals(5, SafetyGuard.remainingCooldownSeconds(lastSearchAtMs = 7_000L, floodLockUntilMs = 0L, nowMs = 10_000L, cooldownMs = 8_000L))
        assertEquals(0, SafetyGuard.remainingCooldownSeconds(lastSearchAtMs = 7_000L, floodLockUntilMs = 0L, nowMs = 10_000L, cooldownEnabled = false))
        assertEquals(25, SafetyGuard.remainingCooldownSeconds(lastSearchAtMs = 7_000L, floodLockUntilMs = 35_000L, nowMs = 10_000L, cooldownEnabled = false))
    }

    @Test
    fun checksFeedCacheFreshnessAndInviteLinks() {
        assertTrue(SafetyGuard.isCacheFresh(lastFetchedAtMs = 100_000L, nowMs = 200_000L, ttlMs = 300_000L))
        assertFalse(SafetyGuard.isCacheFresh(lastFetchedAtMs = 100_000L, nowMs = 450_000L, ttlMs = 300_000L))
        assertFalse(SafetyGuard.isCacheFresh(lastFetchedAtMs = 0L, nowMs = 100_000L))

        assertTrue(SafetyGuard.isInviteLink("https://t.me/+AbCdEf123456"))
        assertTrue(SafetyGuard.isInviteLink("https://t.me/joinchat/AbCdEf123456"))
        assertFalse(SafetyGuard.isInviteLink("https://t.me/nodeseekc"))
        assertFalse(SafetyGuard.isInviteLink("https://example.com/+nottelegram"))
    }
}
