package com.telefrost.customui.translate

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.security.MessageDigest
import java.util.LinkedHashMap

/**
 * Abstract translation cache so core logic can be verified cleanly on pure JVM
 * while Android runtime uses L1 LRU + L2 SQLite persistence.
 */
interface TranslationCache {
    fun get(key: String): String?
    fun put(key: String, provider: String, targetLang: String, translatedText: String)
    fun count(): Int
    fun clear()
}

class InMemoryLruTranslationCache(
    private val maxEntries: Int = 2000
) : TranslationCache {

    private val map = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > maxEntries
        }
    }

    @Synchronized
    override fun get(key: String): String? = map[key]

    @Synchronized
    override fun put(key: String, provider: String, targetLang: String, translatedText: String) {
        map[key] = translatedText
    }

    @Synchronized
    override fun count(): Int = map.size

    @Synchronized
    override fun clear() {
        map.clear()
    }
}

/**
 * Two-tier L1 LRU + L2 SQLite persistent translation cache.
 * Zero repeat network requests for identical (provider, targetLang, text) tuples across restarts.
 */
class SqliteTranslationCacheStore(
    context: Context,
    maxMemoryEntries: Int = 2000,
    private val maxDbRows: Int = 20_000
) : TranslationCache {

    private val memoryCache = InMemoryLruTranslationCache(maxMemoryEntries)
    private val dbHelper = CacheDbHelper(context.applicationContext)

    override fun get(key: String): String? {
        memoryCache.get(key)?.let { return it }
        return runCatching {
            val db = dbHelper.readableDatabase
            db.query(
                TABLE_NAME,
                arrayOf(COL_TRANSLATED),
                "$COL_KEY = ?",
                arrayOf(key),
                null,
                null,
                null,
                "1"
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    val value = cursor.getString(0)
                    memoryCache.put(key, "", "", value)
                    value
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    override fun put(key: String, provider: String, targetLang: String, translatedText: String) {
        memoryCache.put(key, provider, targetLang, translatedText)
        runCatching {
            val db = dbHelper.writableDatabase
            val cv = ContentValues().apply {
                put(COL_KEY, key)
                put(COL_PROVIDER, provider)
                put(COL_TARGET_LANG, targetLang)
                put(COL_TRANSLATED, translatedText)
                put(COL_UPDATED_AT, System.currentTimeMillis())
            }
            db.insertWithOnConflict(TABLE_NAME, null, cv, SQLiteDatabase.CONFLICT_REPLACE)

            // Occasional pruning if database grows beyond maxDbRows
            if (key.hashCode() and 0x3F == 0) {
                db.execSQL(
                    "DELETE FROM $TABLE_NAME WHERE $COL_KEY NOT IN (" +
                        "SELECT $COL_KEY FROM $TABLE_NAME ORDER BY $COL_UPDATED_AT DESC LIMIT $maxDbRows)"
                )
            }
        }
    }

    override fun count(): Int {
        return runCatching {
            val db = dbHelper.readableDatabase
            db.rawQuery("SELECT COUNT(*) FROM $TABLE_NAME", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }
        }.getOrDefault(memoryCache.count())
    }

    override fun clear() {
        memoryCache.clear()
        runCatching {
            dbHelper.writableDatabase.delete(TABLE_NAME, null, null)
        }
    }

    private class CacheDbHelper(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS $TABLE_NAME (" +
                    "$COL_KEY TEXT PRIMARY KEY, " +
                    "$COL_PROVIDER TEXT NOT NULL, " +
                    "$COL_TARGET_LANG TEXT NOT NULL, " +
                    "$COL_TRANSLATED TEXT NOT NULL, " +
                    "$COL_UPDATED_AT INTEGER NOT NULL)"
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_updated_at ON $TABLE_NAME ($COL_UPDATED_AT)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            db.execSQL("DROP TABLE IF EXISTS $TABLE_NAME")
            onCreate(db)
        }
    }

    companion object {
        private const val DB_NAME = "telefrost_translation_cache.db"
        private const val DB_VERSION = 1
        private const val TABLE_NAME = "translations"
        private const val COL_KEY = "cache_key"
        private const val COL_PROVIDER = "provider"
        private const val COL_TARGET_LANG = "target_lang"
        private const val COL_TRANSLATED = "translated_text"
        private const val COL_UPDATED_AT = "updated_at"

        fun buildCacheKey(providerName: String, targetLang: String, openCc: Boolean, sourceText: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val raw = "$providerName|$targetLang|$openCc|$sourceText"
            val bytes = digest.digest(raw.toByteArray(Charsets.UTF_8))
            val hex = StringBuilder(bytes.size * 2)
            for (b in bytes) {
                val i = b.toInt() and 0xFF
                hex.append(HEX_CHARS[i ushr 4])
                hex.append(HEX_CHARS[i and 0x0F])
            }
            return hex.toString()
        }

        private val HEX_CHARS = "0123456789abcdef".toCharArray()
    }
}
