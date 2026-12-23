package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.DialogObject
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC

data class FilteredDialogStats(
    val active: Boolean = true,
    val hiddenChannelCount: Int = 0,
    val hiddenBotCount: Int = 0
)

/**
 * Pure-Kotlin Tab 1 (DialogsActivity) channel & bot filtering rules.
 *
 * Locked product contract:
 * - Only filters the default main dialog list (`folderId == 0`) in ALL_IN_ONE and READER modes.
 * - Automatically disables filtering in MINIMALIST mode so all chats/channels/bots remain visible.
 * - Never hides pinned chats, Saved Messages (self), Telegram official service notifications (777000),
 *   user-created Folders (handled outside DIALOGS_TYPE_DEFAULT), Archive (`folderId != 0`), or Search.
 */
object DialogsFilterPolicy {

    const val TELEGRAM_SERVICE_USER_ID: Long = 777000L

    fun shouldHideDialog(
        appMode: AppMode,
        dialogId: Long,
        folderId: Int,
        isPinned: Boolean,
        isChannel: Boolean,
        isBot: Boolean,
        selfUserId: Long = 0L
    ): Boolean {
        if (!AppModePolicy.resolve(appMode).filterTab1ChannelsAndBots) {
            return false
        }
        if (folderId != 0) {
            return false
        }
        if (isPinned) {
            return false
        }
        if (selfUserId != 0L && dialogId == selfUserId) {
            return false
        }
        if (dialogId == TELEGRAM_SERVICE_USER_ID) {
            return false
        }
        return isChannel || isBot
    }
}

/**
 * Concrete [CustomHookBridge.DialogsFilterDelegate] wired into DialogsActivity.getDialogsArray().
 */
class FrostDialogsFilterController(
    private val appModeProvider: () -> AppMode
) : CustomHookBridge.DialogsFilterDelegate {

    private val _stats = MutableStateFlow(FilteredDialogStats())
    val stats: StateFlow<FilteredDialogStats> = _stats.asStateFlow()

    override fun createCategoryBar(context: android.content.Context, selected: Int, actions: CustomHookBridge.CategoryActions): android.view.View =
        MessageCategoryBar(context, selected, actions)

    override fun updateCategoryBar(bar: android.view.View, selected: Int) {
        (bar as? MessageCategoryBar)?.updateSelection(selected)
    }

    override fun selectCategory(account: Int, category: Int, dialogs: ArrayList<TLRPC.Dialog>): ArrayList<TLRPC.Dialog> {
        val filter = MessageCategory.entries.getOrNull(category) ?: return dialogs
        if (filter == MessageCategory.ALL) return dialogs
        val controller = AccountInstance.getInstance(account).messagesController
        return dialogs.filterTo(ArrayList()) { filter.includes(it, controller) }
    }

    override fun shouldHideDialog(
        currentAccount: Int,
        dialogId: Long,
        folderId: Int,
        isPinned: Boolean,
        isChannel: Boolean,
        isBot: Boolean
    ): Boolean {
        val selfId = runCatching { UserConfig.getInstance(currentAccount).clientUserId }.getOrDefault(0L)
        return DialogsFilterPolicy.shouldHideDialog(
            appMode = appModeProvider(),
            dialogId = dialogId,
            folderId = folderId,
            isPinned = isPinned,
            isChannel = isChannel,
            isBot = isBot,
            selfUserId = selfId
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any?> filterMainDialogs(
        currentAccount: Int,
        folderId: Int,
        dialogs: ArrayList<T>
    ): ArrayList<T> {
        val mode = appModeProvider()
        val filterEnabled = AppModePolicy.resolve(mode).filterTab1ChannelsAndBots
        if (!filterEnabled || folderId != 0 || dialogs.isEmpty()) {
            _stats.value = FilteredDialogStats(active = filterEnabled, hiddenChannelCount = 0, hiddenBotCount = 0)
            return dialogs
        }

        val messagesController = AccountInstance.getInstance(currentAccount).messagesController
        val selfUserId = UserConfig.getInstance(currentAccount).clientUserId

        var hiddenChannels = 0
        var hiddenBots = 0
        var filtered: ArrayList<T>? = null

        val size = dialogs.size
        for (i in 0 until size) {
            val item = dialogs[i]
            val dialog = item as? TLRPC.Dialog
            if (dialog == null || dialog is TLRPC.TL_dialogFolder) {
                filtered?.add(item)
                continue
            }

            val did = dialog.id
            var isChannel = false
            var isBot = false

            if (DialogObject.isChatDialog(did)) {
                val chat = messagesController.getChat(-did)
                if (chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) {
                    isChannel = true
                }
            } else if (DialogObject.isUserDialog(did)) {
                val user = messagesController.getUser(did)
                if (user != null && user.bot) {
                    isBot = true
                }
            }

            val hide = DialogsFilterPolicy.shouldHideDialog(
                appMode = mode,
                dialogId = did,
                folderId = folderId,
                isPinned = dialog.pinned,
                isChannel = isChannel,
                isBot = isBot,
                selfUserId = selfUserId
            )

            if (hide) {
                if (isChannel) hiddenChannels++
                if (isBot) hiddenBots++
                if (filtered == null) {
                    filtered = ArrayList(size)
                    for (j in 0 until i) {
                        filtered.add(dialogs[j])
                    }
                }
            } else {
                filtered?.add(item)
            }
        }

        _stats.value = FilteredDialogStats(
            active = true,
            hiddenChannelCount = hiddenChannels,
            hiddenBotCount = hiddenBots
        )
        return filtered ?: dialogs
    }
}
