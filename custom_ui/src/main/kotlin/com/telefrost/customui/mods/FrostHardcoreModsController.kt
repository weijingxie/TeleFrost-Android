package com.telefrost.customui.mods

import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import com.telefrost.customui.config.HardcoreModsConfig
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.MessagesController
import org.telegram.messenger.NotificationCenter
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin decision engine for Phase C「硬核魔改」policies.
 * Deterministic time source enables thorough JVM unit testing of Anti-Recall,
 * Ghost Mode read-permit windows, Sponsored ad blocking, and No-Quote forwarding.
 */
class HardcoreModsEngine(
    private val recalledStore: RecalledMessageStore,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    @Volatile
    private var config: HardcoreModsConfig = HardcoreModsConfig()

    // Short-lived explicit read permits keyed by "$account:$dialogId" -> expiresAtMs
    private val explicitReadPermits = ConcurrentHashMap<String, Long>()

    fun updateConfig(next: HardcoreModsConfig) {
        config = next.sanitized()
        if (!config.ghostHideReadReceipt) {
            explicitReadPermits.clear()
        }
    }

    fun currentConfig(): HardcoreModsConfig = config

    fun handleIncomingDeleteMessages(
        account: Int,
        dialogId: Long,
        messageIds: List<Int>?
    ): Boolean {
        if (!config.antiRecallEnabled) return false
        if (messageIds.isNullOrEmpty()) return false
        recalledStore.markRecalled(
            account = account,
            dialogId = dialogId,
            messageIds = messageIds,
            recalledAtMs = clockMs()
        )
        return true
    }

    fun isMessageRecalled(account: Int, dialogId: Long, channelId: Long, messageId: Int): Boolean {
        if (!config.antiRecallEnabled) return false
        return recalledStore.isRecalled(account, dialogId, channelId, messageId)
    }

    fun formatRecalledBadgePrefix(account: Int, dialogId: Long, channelId: Long, messageId: Int): String? {
        if (!config.antiRecallEnabled || !config.antiRecallShowBadge) return null
        if (!recalledStore.isRecalled(account, dialogId, channelId, messageId)) return null
        return RECALLED_TIME_PREFIX
    }

    fun grantExplicitReadPermit(account: Int, dialogId: Long, durationMs: Long = DEFAULT_READ_PERMIT_MS) {
        if (dialogId == 0L) return
        explicitReadPermits[permitKey(account, dialogId)] = clockMs() + durationMs.coerceAtLeast(500L)
    }

    fun shouldBlockReadReceipt(account: Int, dialogId: Long): Boolean {
        if (!config.ghostHideReadReceipt) return false
        if (dialogId == 0L) return false
        val key = permitKey(account, dialogId)
        val expiresAt = explicitReadPermits[key] ?: return true
        return if (clockMs() <= expiresAt) {
            false
        } else {
            explicitReadPermits.remove(key)
            true
        }
    }

    fun shouldAutoMarkReadOnReply(): Boolean {
        return config.ghostHideReadReceipt && config.ghostMarkReadOnReply
    }

    fun shouldShowManualMarkReadAction(): Boolean {
        return config.ghostHideReadReceipt
    }

    fun shouldBlockTypingStatus(): Boolean = config.ghostHideTypingStatus

    fun shouldBlockOnlineStatus(): Boolean = config.ghostHideOnlineStatus

    fun shouldBlockSponsoredMessages(): Boolean = config.removeSponsoredAds

    fun shouldForwardWithoutQuoteByDefault(): Boolean = config.forwardWithoutQuoteByDefault

    fun recalledCount(): Int = recalledStore.totalCount()

    fun clearRecalledMarkers() {
        recalledStore.clearAll()
    }

    private fun permitKey(account: Int, dialogId: Long): String = "$account:$dialogId"

    companion object {
        const val RECALLED_TIME_PREFIX: String = "已撤回 · "
        const val DEFAULT_READ_PERMIT_MS: Long = 6_000L
    }
}

/**
 * Android/Telegram runtime adapter binding [HardcoreModsEngine] into [CustomHookBridge.HardcoreModsDelegate].
 */
class FrostHardcoreModsController(
    private val recalledStore: RecalledMessageStore
) : CustomHookBridge.HardcoreModsDelegate {

    private val engine = HardcoreModsEngine(recalledStore)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun onConfigUpdated(config: HardcoreModsConfig) {
        val prev = engine.currentConfig()
        engine.updateConfig(config)
        val antiRecallVisualChanged = prev.antiRecallEnabled != config.antiRecallEnabled ||
            prev.antiRecallShowBadge != config.antiRecallShowBadge
        if (antiRecallVisualChanged) {
            mainHandler.post {
                for (a in 0 until org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT) {
                    if (org.telegram.messenger.UserConfig.getInstance(a).isClientActivated) {
                        NotificationCenter.getInstance(a).postNotificationName(
                            NotificationCenter.updateInterfaces,
                            MessagesController.UPDATE_MASK_MESSAGE_TEXT
                        )
                    }
                }
            }
        }
    }

    fun currentConfig(): HardcoreModsConfig = engine.currentConfig()

    fun recalledCount(): Int = engine.recalledCount()

    fun clearRecalledMarkers() {
        engine.clearRecalledMarkers()
        mainHandler.post {
            for (a in 0 until org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT) {
                if (org.telegram.messenger.UserConfig.getInstance(a).isClientActivated) {
                    NotificationCenter.getInstance(a).postNotificationName(
                        NotificationCenter.updateInterfaces,
                        MessagesController.UPDATE_MASK_MESSAGE_TEXT
                    )
                }
            }
        }
    }

    override fun isAntiRecallEnabled(): Boolean = engine.currentConfig().antiRecallEnabled

    override fun onIncomingDeleteMessages(
        currentAccount: Int,
        dialogId: Long,
        messageIds: ArrayList<Int>?
    ): Boolean {
        val blocked = engine.handleIncomingDeleteMessages(currentAccount, dialogId, messageIds)
        if (blocked) {
            mainHandler.post {
                runCatching {
                    NotificationCenter.getInstance(currentAccount).postNotificationName(
                        NotificationCenter.updateInterfaces,
                        MessagesController.UPDATE_MASK_MESSAGE_TEXT
                    )
                }
            }
        }
        return blocked
    }

    override fun isMessageRecalled(
        currentAccount: Int,
        dialogId: Long,
        channelId: Long,
        messageId: Int
    ): Boolean {
        return engine.isMessageRecalled(currentAccount, dialogId, channelId, messageId)
    }

    override fun decorateRecalledTimeString(
        currentAccount: Int,
        dialogId: Long,
        channelId: Long,
        messageId: Int,
        originalTime: CharSequence?
    ): CharSequence? {
        if (originalTime == null) return null
        val prefix = engine.formatRecalledBadgePrefix(currentAccount, dialogId, channelId, messageId)
            ?: return originalTime
        if (originalTime.toString().startsWith(prefix)) return originalTime
        return TextUtils.concat(prefix, originalTime)
    }

    override fun shouldBlockReadReceipt(currentAccount: Int, dialogId: Long): Boolean {
        return engine.shouldBlockReadReceipt(currentAccount, dialogId)
    }

    override fun shouldShowManualMarkReadAction(currentAccount: Int, dialogId: Long): Boolean {
        if (!engine.shouldShowManualMarkReadAction() || dialogId == 0L) return false
        val selfId = runCatching {
            org.telegram.messenger.UserConfig.getInstance(currentAccount).clientUserId
        }.getOrDefault(0L)
        return dialogId != selfId
    }

    override fun grantExplicitReadOnce(currentAccount: Int, dialogId: Long) {
        engine.grantExplicitReadPermit(currentAccount, dialogId)
    }

    override fun onUserSentMessageInDialog(currentAccount: Int, dialogId: Long) {
        if (dialogId == 0L || !engine.shouldAutoMarkReadOnReply()) return
        engine.grantExplicitReadPermit(currentAccount, dialogId)
        mainHandler.post {
            runCatching {
                val controller = MessagesController.getInstance(currentAccount)
                val dialog = controller.dialogs_dict.get(dialogId)
                if (dialog != null && dialog.top_message != 0) {
                    controller.markDialogAsRead(
                        dialogId,
                        dialog.top_message,
                        dialog.top_message,
                        dialog.last_message_date,
                        false,
                        0L,
                        0,
                        true,
                        0
                    )
                }
            }
        }
    }

    override fun shouldBlockTypingStatus(currentAccount: Int, dialogId: Long): Boolean {
        return engine.shouldBlockTypingStatus()
    }

    override fun shouldBlockOnlineStatus(currentAccount: Int): Boolean {
        return engine.shouldBlockOnlineStatus()
    }

    override fun shouldBlockSponsoredMessages(): Boolean {
        return engine.shouldBlockSponsoredMessages()
    }

    override fun shouldForwardWithoutQuoteByDefault(): Boolean {
        return engine.shouldForwardWithoutQuoteByDefault()
    }
}
