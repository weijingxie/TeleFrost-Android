package com.telefrost.customui.settings

import android.content.Context
import com.telefrost.customui.safety.AdFilterEngine
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.UserConfig

object HardcorePreferences : CustomHookBridge.HardcoreSettingsDelegate {
    const val KEY_RETAIN_RECALLED = "retain_recalled"
    const val KEY_HIDE_READ = "hide_read"
    const val KEY_HIDE_TYPING = "hide_typing"
    const val KEY_HIDE_ONLINE = "hide_online"
    const val KEY_HIDE_SPONSORED = "hide_sponsored"
    const val KEY_QUICK_TRANSLATION = "quick_translation"
    const val KEY_HIDE_FORWARD_SOURCE = "hide_forward_source"

    // Account-safety & precision ad-filter keys
    const val KEY_SEARCH_COOLDOWN = "search_cooldown_enabled"
    const val KEY_AD_FILTER_ENABLED = "ad_filter_enabled"
    const val KEY_SAFETY_LINK_CONFIRM = "safety_link_confirm"

    private const val KEY_CUSTOM_AD_WORDS = "custom_ad_words_shared"

    private val options by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences("telefrost_hardcore", Context.MODE_PRIVATE)
    }

    private val recalls by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences("telefrost_local_recalls", Context.MODE_PRIVATE)
    }

    override fun enabled(key: String): Boolean {
        val defaultOn = when (key) {
            KEY_QUICK_TRANSLATION,
            KEY_HIDE_SPONSORED,
            KEY_SEARCH_COOLDOWN,
            KEY_AD_FILTER_ENABLED,
            KEY_SAFETY_LINK_CONFIRM -> true
            else -> false
        }
        return options.getBoolean(key, defaultOn)
    }

    fun set(key: String, enabled: Boolean) {
        options.edit().putBoolean(key, enabled).apply()
    }

    fun customAdWords(): Set<String> =
        options.getStringSet(KEY_CUSTOM_AD_WORDS, emptySet()).orEmpty().toSet()

    fun setCustomAdWords(words: Set<String>) {
        options.edit().putStringSet(KEY_CUSTOM_AD_WORDS, words.map { it.trim() }.filter { it.isNotEmpty() }.toSet()).apply()
    }

    fun setCustomAdWordsFromText(raw: String) {
        setCustomAdWords(AdFilterEngine.parseCustomKeywords(raw))
    }

    override fun rememberRecall(account: Int, dialogId: Long, messageId: Int) {
        val key = recallKey(account, dialogId, messageId) ?: return
        recalls.edit().putBoolean(key, true).apply()
    }

    override fun wasRecalled(account: Int, dialogId: Long, messageId: Int): Boolean {
        val key = recallKey(account, dialogId, messageId) ?: return false
        return recalls.getBoolean(key, false)
    }

    private fun recallKey(account: Int, dialogId: Long, messageId: Int): String? {
        val owner = UserConfig.getInstance(account).clientUserId
        if (owner == 0L) return null
        return "$owner:$dialogId:$messageId"
    }
}
