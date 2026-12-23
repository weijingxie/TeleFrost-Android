package com.telefrost.customui.settings

import android.content.Context
import org.telegram.messenger.ApplicationLoader
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.UserConfig

object HardcorePreferences : CustomHookBridge.HardcoreSettingsDelegate {
    private val options by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences("telefrost_hardcore", Context.MODE_PRIVATE)
    }

    private val recalls by lazy {
        ApplicationLoader.applicationContext.getSharedPreferences("telefrost_local_recalls", Context.MODE_PRIVATE)
    }

    override fun enabled(key: String): Boolean =
        options.getBoolean(key, key == "quick_translation")

    fun set(key: String, enabled: Boolean) {
        options.edit().putBoolean(key, enabled).apply()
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
