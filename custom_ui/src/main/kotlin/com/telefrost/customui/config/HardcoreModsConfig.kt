package com.telefrost.customui.config

import kotlinx.serialization.Serializable

/**
 * Persistent configuration for Phase C「硬核魔改」6 core capabilities:
 * 1. Anti-Recall (private / group / channel with SQLite persistence + subtle timestamp badge)
 * 2. Ghost Mode (3 independent toggles: hide read receipts + reply auto-read / manual mark read,
 *    hide typing/recording/uploading status, suppress active online heartbeat)
 * 3. Remove Sponsored Messages (channel & bot sponsored ads)
 * 4. One-Tap Translation (stored in TranslationConfig, surfaced inside Hardcore Mods)
 * 5. Forward Without Quote (default ON, toggleable per-forward in preview / ShareAlert)
 * 6. Multi-Account 20-slot expansion (Java + C++ JNI, managed in Hardcore Mods UI)
 */
@Serializable
data class HardcoreModsConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val antiRecallEnabled: Boolean = true,
    val antiRecallShowBadge: Boolean = true,
    val ghostHideReadReceipt: Boolean = false,
    val ghostMarkReadOnReply: Boolean = true,
    val ghostHideTypingStatus: Boolean = false,
    val ghostHideOnlineStatus: Boolean = false,
    val removeSponsoredAds: Boolean = true,
    val forwardWithoutQuoteByDefault: Boolean = true
) {
    fun sanitized(): HardcoreModsConfig = copy(
        schemaVersion = CURRENT_SCHEMA_VERSION
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
