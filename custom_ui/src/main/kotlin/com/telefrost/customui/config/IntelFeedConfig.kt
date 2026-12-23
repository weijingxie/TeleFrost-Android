package com.telefrost.customui.config

import kotlinx.serialization.Serializable

@Serializable
enum class IntelSourceMode {
    ALL_CHANNELS,
    FOLDER,
    SELECTED_CHANNELS
}

/**
 * Persistent configuration for Phase D Tab 2「情报流」:
 * - Data source mode (default ALL_CHANNELS, switchable to a Cloud Folder or custom selected channels)
 * - Auto-hide read cards toggle
 * - Bounded locally-marked read message keys ("dialogId:messageId")
 */
@Serializable
data class IntelFeedConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val sourceMode: IntelSourceMode = IntelSourceMode.ALL_CHANNELS,
    val selectedFolderId: Int? = null,
    val selectedChannelIds: Set<Long> = emptySet(),
    val hideReadItems: Boolean = false,
    val readItemKeys: List<String> = emptyList()
) {
    fun sanitized(): IntelFeedConfig {
        val trimmedRead = if (readItemKeys.size > MAX_STORED_READ_KEYS) {
            readItemKeys.takeLast(MAX_STORED_READ_KEYS)
        } else {
            readItemKeys
        }
        val normalizedMode = when (sourceMode) {
            IntelSourceMode.FOLDER -> if (selectedFolderId != null) IntelSourceMode.FOLDER else IntelSourceMode.ALL_CHANNELS
            else -> sourceMode
        }
        return copy(
            schemaVersion = CURRENT_SCHEMA_VERSION,
            sourceMode = normalizedMode,
            readItemKeys = trimmedRead.distinct()
        )
    }

    fun isItemRead(dialogId: Long, messageId: Int): Boolean {
        return readItemKeys.contains(itemKey(dialogId, messageId))
    }

    fun markItemRead(dialogId: Long, messageId: Int): IntelFeedConfig {
        val key = itemKey(dialogId, messageId)
        if (readItemKeys.contains(key)) return this
        return copy(readItemKeys = (readItemKeys + key).takeLast(MAX_STORED_READ_KEYS))
    }

    fun markItemsRead(pairs: Collection<Pair<Long, Int>>): IntelFeedConfig {
        if (pairs.isEmpty()) return this
        val next = LinkedHashSet<String>(readItemKeys.size + pairs.size)
        next.addAll(readItemKeys)
        for ((did, mid) in pairs) {
            if (mid > 0) next.add(itemKey(did, mid))
        }
        val list = next.toList()
        return copy(readItemKeys = if (list.size > MAX_STORED_READ_KEYS) list.takeLast(MAX_STORED_READ_KEYS) else list)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
        const val MAX_STORED_READ_KEYS: Int = 800

        fun itemKey(dialogId: Long, messageId: Int): String = "$dialogId:$messageId"
    }
}
