package com.telefrost.customui.mods

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Storage contract for Anti-Recall message markers.
 *
 * Key convention matching Telegram's update model:
 * - Supergroups & Broadcast Channels (`channelId > 0`): stored under `dialogId = -channelId`
 * - Private chats & Basic Groups (`channelId == 0`): stored under `dialogId = 0L` (globally unique per account)
 */
interface RecalledMessageStore {
    fun markRecalled(account: Int, dialogId: Long, messageIds: List<Int>, recalledAtMs: Long = System.currentTimeMillis())
    fun isRecalled(account: Int, dialogId: Long, channelId: Long, messageId: Int): Boolean
    fun totalCount(): Int
    fun clearAll()
}

internal fun recallCacheKey(account: Int, storageDialogId: Long, messageId: Int): String {
    return "$account:$storageDialogId:$messageId"
}

/**
 * Pure-Kotlin in-memory implementation used in JVM unit tests.
 */
class InMemoryRecalledMessageStore(
    private val maxEntries: Int = 20_000
) : RecalledMessageStore {

    private val entries = LinkedHashMap<String, Long>()

    @Synchronized
    override fun markRecalled(account: Int, dialogId: Long, messageIds: List<Int>, recalledAtMs: Long) {
        if (messageIds.isEmpty()) return
        for (msgId in messageIds) {
            if (msgId <= 0) continue
            entries[recallCacheKey(account, dialogId, msgId)] = recalledAtMs
        }
        while (entries.size > maxEntries) {
            val oldestKey = entries.entries.firstOrNull()?.key ?: break
            entries.remove(oldestKey)
        }
    }

    @Synchronized
    override fun isRecalled(account: Int, dialogId: Long, channelId: Long, messageId: Int): Boolean {
        if (messageId <= 0) return false
        if (channelId > 0L) {
            return entries.containsKey(recallCacheKey(account, -channelId, messageId))
        }
        return entries.containsKey(recallCacheKey(account, 0L, messageId)) ||
            (dialogId != 0L && entries.containsKey(recallCacheKey(account, dialogId, messageId)))
    }

    @Synchronized
    override fun totalCount(): Int = entries.size

    @Synchronized
    override fun clearAll() {
        entries.clear()
    }
}

/**
 * Persistent SQLite-backed store with an O(1) lock-free ConcurrentHashMap mirror so
 * ChatMessageCell.measureTime() on the UI thread never blocks on disk I/O.
 */
class SqliteRecalledMessageStore(
    context: Context,
    private val ioScope: CoroutineScope,
    private val maxRows: Int = DEFAULT_MAX_ROWS
) : SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION), RecalledMessageStore {

    private val memoryCache = ConcurrentHashMap<String, Boolean>(512)
    private val writeCounter = AtomicInteger(0)

    init {
        ioScope.launch(Dispatchers.IO) {
            preloadFromDisk()
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_RECALLED (
                account INTEGER NOT NULL,
                dialog_id INTEGER NOT NULL,
                message_id INTEGER NOT NULL,
                recalled_at INTEGER NOT NULL,
                PRIMARY KEY (account, dialog_id, message_id)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_recalled_time ON $TABLE_RECALLED(recalled_at)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 1) {
            onCreate(db)
        }
    }

    override fun markRecalled(account: Int, dialogId: Long, messageIds: List<Int>, recalledAtMs: Long) {
        if (messageIds.isEmpty()) return
        val validIds = ArrayList<Int>(messageIds.size)
        for (msgId in messageIds) {
            if (msgId <= 0) continue
            validIds.add(msgId)
            memoryCache[recallCacheKey(account, dialogId, msgId)] = true
        }
        if (validIds.isEmpty()) return

        ioScope.launch(Dispatchers.IO) {
            persistBatch(account, dialogId, validIds, recalledAtMs)
        }
    }

    override fun isRecalled(account: Int, dialogId: Long, channelId: Long, messageId: Int): Boolean {
        if (messageId <= 0) return false
        if (channelId > 0L) {
            return memoryCache.containsKey(recallCacheKey(account, -channelId, messageId))
        }
        return memoryCache.containsKey(recallCacheKey(account, 0L, messageId)) ||
            (dialogId != 0L && memoryCache.containsKey(recallCacheKey(account, dialogId, messageId)))
    }

    override fun totalCount(): Int = memoryCache.size

    override fun clearAll() {
        memoryCache.clear()
        ioScope.launch(Dispatchers.IO) {
            runCatching {
                writableDatabase.delete(TABLE_RECALLED, null, null)
            }
        }
    }

    private fun preloadFromDisk() {
        runCatching {
            val db = readableDatabase
            db.query(
                TABLE_RECALLED,
                arrayOf("account", "dialog_id", "message_id"),
                null,
                null,
                null,
                null,
                "recalled_at DESC",
                maxRows.toString()
            ).use { cursor ->
                var loaded = 0
                while (cursor.moveToNext()) {
                    val account = cursor.getInt(0)
                    val dialogId = cursor.getLong(1)
                    val messageId = cursor.getInt(2)
                    memoryCache[recallCacheKey(account, dialogId, messageId)] = true
                    loaded++
                }
                Log.i(TAG, "Preloaded $loaded anti-recall markers from SQLite")
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to preload anti-recall markers: ${err.message}")
        }
    }

    private fun persistBatch(account: Int, dialogId: Long, messageIds: List<Int>, recalledAtMs: Long) {
        runCatching {
            val db = writableDatabase
            db.beginTransaction()
            try {
                val cv = ContentValues(4)
                for (msgId in messageIds) {
                    cv.clear()
                    cv.put("account", account)
                    cv.put("dialog_id", dialogId)
                    cv.put("message_id", msgId)
                    cv.put("recalled_at", recalledAtMs)
                    db.insertWithOnConflict(TABLE_RECALLED, null, cv, SQLiteDatabase.CONFLICT_REPLACE)
                }
                if (writeCounter.incrementAndGet() % PRUNE_EVERY_N_WRITES == 0 || memoryCache.size > maxRows) {
                    pruneOverflowLocked(db)
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }.onFailure { err ->
            Log.w(TAG, "Failed to persist anti-recall markers: ${err.message}")
        }
    }

    private fun pruneOverflowLocked(db: SQLiteDatabase) {
        val count = db.compileStatement("SELECT COUNT(*) FROM $TABLE_RECALLED").simpleQueryForLong()
        val excess = count - maxRows
        if (excess <= 0L) return
        db.execSQL(
            """
            DELETE FROM $TABLE_RECALLED
            WHERE rowid IN (
                SELECT rowid FROM $TABLE_RECALLED
                ORDER BY recalled_at ASC
                LIMIT $excess
            )
            """.trimIndent()
        )
    }

    companion object {
        private const val TAG = "TeleFrostAntiRecall"
        private const val DB_NAME = "telefrost_recalled.db"
        private const val DB_VERSION = 1
        private const val TABLE_RECALLED = "telefrost_recalled_messages"
        private const val DEFAULT_MAX_ROWS = 20_000
        private const val PRUNE_EVERY_N_WRITES = 40
    }
}
