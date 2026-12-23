package com.telefrost.customui.nav

import android.app.Activity
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.telefrost.customui.config.AppMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.DialogObject
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ChatActivity
import org.telegram.ui.DialogsActivity
import org.telegram.ui.LaunchActivity
import java.lang.ref.WeakReference
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Tab 1 fixed 6 horizontal sub-categories placed directly beneath the search bar.
 */
enum class Tab1Category(val labelZh: String) {
    ALL("全部"),
    PRIVATE("私信"),
    GROUPS("群组"),
    CHANNELS("频道"),
    BOTS("机器人"),
    SAVED("收藏")
}

sealed class Tab1Selection {
    data class BuiltIn(val category: Tab1Category) : Tab1Selection()
    data class CloudFolder(val filterId: Int, val title: String) : Tab1Selection()
}

data class FilteredDialogStats(
    val active: Boolean = true,
    val hiddenChannelCount: Int = 0,
    val hiddenBotCount: Int = 0
)

/**
 * Pure-Kotlin Tab 1 sub-category matching policy (100% unit-testable on JVM).
 */
object Tab1DialogMatchPolicy {

    const val TELEGRAM_SERVICE_USER_ID: Long = 777000L

    fun matches(
        selection: Tab1Selection,
        dialogId: Long,
        folderId: Int,
        isPinned: Boolean,
        isSelf: Boolean,
        isUser: Boolean,
        isGroup: Boolean,
        isChannel: Boolean,
        isBot: Boolean,
        isHiddenSearchProxyBot: Boolean = false
    ): Boolean {
        if (folderId != 0) return true // Never alter Archive or non-main folders
        val builtIn = selection as? Tab1Selection.BuiltIn ?: return true

        // Managed Tab 3 search-bot proxy chats stay hidden from Tab 1 ALL/BOTS to ensure zero pollution
        if (isHiddenSearchProxyBot && (builtIn.category == Tab1Category.ALL || builtIn.category == Tab1Category.BOTS)) {
            return false
        }

        return when (builtIn.category) {
            Tab1Category.ALL -> true
            Tab1Category.PRIVATE -> (isUser && !isBot && !isSelf) || dialogId == TELEGRAM_SERVICE_USER_ID
            Tab1Category.GROUPS -> isGroup
            Tab1Category.CHANNELS -> isChannel
            Tab1Category.BOTS -> isBot
            Tab1Category.SAVED -> isSelf || isPinned
        }
    }
}

/**
 * Backwards-compatible wrapper retained for existing unit tests / callers.
 */
object DialogsFilterPolicy {
    const val TELEGRAM_SERVICE_USER_ID: Long = Tab1DialogMatchPolicy.TELEGRAM_SERVICE_USER_ID

    fun shouldHideDialog(
        appMode: AppMode,
        dialogId: Long,
        folderId: Int,
        isPinned: Boolean,
        isChannel: Boolean,
        isBot: Boolean,
        selfUserId: Long = 0L,
        selection: Tab1Selection = Tab1Selection.BuiltIn(Tab1Category.ALL),
        isHiddenSearchProxyBot: Boolean = false
    ): Boolean {
        val isSelf = selfUserId != 0L && dialogId == selfUserId
        val isUser = dialogId > 0L
        val isGroup = dialogId < 0L && !isChannel
        return !Tab1DialogMatchPolicy.matches(
            selection = selection,
            dialogId = dialogId,
            folderId = folderId,
            isPinned = isPinned,
            isSelf = isSelf,
            isUser = isUser,
            isGroup = isGroup,
            isChannel = isChannel,
            isBot = isBot,
            isHiddenSearchProxyBot = isHiddenSearchProxyBot
        )
    }
}

/**
 * Concrete [CustomHookBridge.DialogsFilterDelegate] powering Tab 1's 6 built-in category pills
 * (全部 / 私信 / 群组 / 频道 / 机器人 / 收藏), appended official Telegram Cloud Folders,
 * one-tap Saved Messages banner, and managed Tab 3 search-bot zero-pollution hiding.
 */
class FrostDialogsFilterController : CustomHookBridge.DialogsFilterDelegate {

    private val mainHandler = Handler(Looper.getMainLooper())

    private val _selection = MutableStateFlow<Tab1Selection>(Tab1Selection.BuiltIn(Tab1Category.ALL))
    val selection: StateFlow<Tab1Selection> = _selection.asStateFlow()

    private val _stats = MutableStateFlow(FilteredDialogStats())
    val stats: StateFlow<FilteredDialogStats> = _stats.asStateFlow()

    @Volatile
    private var hideManagedSearchBots: Boolean = true

    private val hiddenSearchBotDialogIds = CopyOnWriteArraySet<Long>()
    private val hiddenSearchBotUsernames = CopyOnWriteArraySet<String>()

    private val attachedBars = HashMap<Int, WeakReference<FrostTab1CategoryBar>>()
    private val attachedFragments = HashMap<Int, WeakReference<DialogsActivity>>()

    fun setHiddenSearchBotDialogIds(ids: Collection<Long>) {
        hiddenSearchBotDialogIds.clear()
        hiddenSearchBotDialogIds.addAll(ids)
        reloadDialogsAcrossAccounts()
    }

    fun updateManagedSearchBots(
        hideEnabled: Boolean,
        dialogIds: Collection<Long>,
        usernamesLower: Collection<String>
    ) {
        val nextIds = dialogIds.filter { it > 0L }.toSet()
        val nextUsers = usernamesLower.map { it.trim().removePrefix("@").lowercase() }.filter { it.isNotEmpty() }.toSet()
        if (hideManagedSearchBots == hideEnabled &&
            hiddenSearchBotDialogIds == nextIds &&
            hiddenSearchBotUsernames == nextUsers
        ) {
            return
        }
        hideManagedSearchBots = hideEnabled
        hiddenSearchBotDialogIds.clear()
        hiddenSearchBotDialogIds.addAll(nextIds)
        hiddenSearchBotUsernames.clear()
        hiddenSearchBotUsernames.addAll(nextUsers)
        reloadDialogsAcrossAccounts()
    }

    private fun isManagedHiddenSearchBot(dialogId: Long, user: TLRPC.User?): Boolean {
        if (!hideManagedSearchBots) return false
        if (hiddenSearchBotDialogIds.contains(dialogId)) return true
        val uname = user?.username?.trim()?.lowercase()
        return user != null && user.bot && !uname.isNullOrEmpty() && hiddenSearchBotUsernames.contains(uname)
    }

    fun select(selection: Tab1Selection, account: Int) {
        if (_selection.value == selection) return
        _selection.value = selection
        mainHandler.post {
            refreshAttachedBars(account)
            for (fragRef in attachedFragments.values) {
                fragRef.get()?.getFragmentView()?.requestLayout()
            }
            NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.dialogsNeedReload)
        }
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
        val user = if (isBot && dialogId > 0L) {
            runCatching { AccountInstance.getInstance(currentAccount).messagesController.getUser(dialogId) }.getOrNull()
        } else {
            null
        }
        return DialogsFilterPolicy.shouldHideDialog(
            appMode = AppMode.ALL_IN_ONE,
            dialogId = dialogId,
            folderId = folderId,
            isPinned = isPinned,
            isChannel = isChannel,
            isBot = isBot,
            selfUserId = selfId,
            selection = _selection.value,
            isHiddenSearchProxyBot = isManagedHiddenSearchBot(dialogId, user)
        )
    }

    @Suppress("UNCHECKED_CAST")
    override fun <T : Any?> filterMainDialogs(
        currentAccount: Int,
        folderId: Int,
        dialogs: ArrayList<T>
    ): ArrayList<T> {
        if (folderId != 0) return dialogs

        val messagesController = AccountInstance.getInstance(currentAccount).messagesController
        val sel = _selection.value

        // Keep attached category bar cloud-folder pills synced whenever dialogs reload
        syncBarFromDialogs(currentAccount, dialogs)

        // Cloud Folder selection delegates directly to Telegram's official folder dialog list
        if (sel is Tab1Selection.CloudFolder) {
            val folderObj = messagesController.dialogFiltersById.get(sel.filterId)
            if (folderObj != null && folderObj.dialogs != null) {
                return ArrayList<T>(folderObj.dialogs as List<T>)
            } else {
                // Folder was deleted -> safely fall back to ALL
                _selection.value = Tab1Selection.BuiltIn(Tab1Category.ALL)
            }
        }

        if (dialogs.isEmpty()) return dialogs

        val selfUserId = UserConfig.getInstance(currentAccount).clientUserId
        val activeSel = _selection.value
        val showArchiveFolder = activeSel is Tab1Selection.BuiltIn && activeSel.category == Tab1Category.ALL

        val result = ArrayList<T>(dialogs.size)
        for (i in 0 until dialogs.size) {
            val item = dialogs[i]
            val dialog = item as? TLRPC.Dialog
            if (dialog == null) {
                result.add(item)
                continue
            }
            if (dialog is TLRPC.TL_dialogFolder) {
                if (showArchiveFolder) result.add(item)
                continue
            }

            val did = dialog.id
            val isSelf = selfUserId != 0L && did == selfUserId
            var isUser = false
            var isBot = false
            var isChannel = false
            var isGroup = false

            var resolvedUser: TLRPC.User? = null
            if (DialogObject.isChatDialog(did)) {
                val chat = messagesController.getChat(-did)
                if (chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) {
                    isChannel = true
                } else {
                    isGroup = true
                }
            } else if (DialogObject.isUserDialog(did)) {
                isUser = true
                val user = messagesController.getUser(did)
                resolvedUser = user
                if (user != null && user.bot) {
                    isBot = true
                }
            } else {
                // Encrypted / secret chats belong to private 1-on-1 conversations
                isUser = true
            }

            val keep = Tab1DialogMatchPolicy.matches(
                selection = activeSel,
                dialogId = did,
                folderId = folderId,
                isPinned = dialog.pinned,
                isSelf = isSelf,
                isUser = isUser,
                isGroup = isGroup,
                isChannel = isChannel,
                isBot = isBot,
                isHiddenSearchProxyBot = isManagedHiddenSearchBot(did, resolvedUser)
            )
            if (keep) {
                result.add(item)
            }
        }

        return result
    }

    override fun attachTab1CategoryBar(
        activity: Activity,
        dialogsActivity: Any,
        contentView: ViewGroup,
        searchField: View?,
        currentAccount: Int
    ) {
        val fragment = dialogsActivity as? DialogsActivity ?: return
        val key = System.identityHashCode(dialogsActivity)
        val existing = attachedBars[key]?.get()
        if (existing != null && existing.parent === contentView) {
            refreshAttachedBars(currentAccount)
            return
        }

        val bar = FrostTab1CategoryBar(
            context = activity,
            onSelect = { newSel ->
                select(newSel, currentAccount)
            },
            onOpenSavedMessages = {
                val selfId = UserConfig.getInstance(currentAccount).clientUserId
                if (selfId != 0L) {
                    val args = Bundle().apply { putLong("user_id", selfId) }
                    val launch = (activity as? LaunchActivity) ?: LaunchActivity.instance
                    launch?.presentFragment(ChatActivity(args))
                }
            }
        )

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        )
        contentView.addView(bar, lp)
        attachedBars[key] = WeakReference(bar)
        attachedFragments[key] = WeakReference(fragment)

        val folders = readCloudFolderChips(currentAccount)
        bar.updateState(_selection.value, folders)
        bar.syncVerticalOffset(searchField, fragment.getActionBar())
    }

    override fun getTab1CategoryBarHeightPx(dialogsActivity: Any, currentAccount: Int): Int {
        val bar = attachedBars[System.identityHashCode(dialogsActivity)]?.get() ?: return 0
        return bar.getReservedHeightPx()
    }

    override fun onDialogsTopOffsetChanged(dialogsActivity: Any, searchField: View?, actionBar: View?) {
        val bar = attachedBars[System.identityHashCode(dialogsActivity)]?.get() ?: return
        bar.syncVerticalOffset(searchField, actionBar)
    }

    override fun onDialogsSearchProgress(dialogsActivity: Any, progress: Float) {
        val bar = attachedBars[System.identityHashCode(dialogsActivity)]?.get() ?: return
        bar.applySearchProgress(progress)
    }

    override fun onDialogsThemeUpdated(dialogsActivity: Any) {
        attachedBars[System.identityHashCode(dialogsActivity)]?.get()?.refreshTheme()
    }

    override fun onDialogsDestroyed(dialogsActivity: Any) {
        val key = System.identityHashCode(dialogsActivity)
        attachedBars.remove(key)
        attachedFragments.remove(key)
    }

    fun refreshAllThemes() {
        mainHandler.post {
            for (barRef in attachedBars.values) {
                barRef.get()?.refreshTheme()
            }
        }
    }

    private fun refreshAttachedBars(account: Int) {
        val folders = readCloudFolderChips(account)
        val sel = _selection.value
        for (barRef in attachedBars.values) {
            barRef.get()?.updateState(sel, folders)
        }
    }

    private fun <T> syncBarFromDialogs(account: Int, dialogs: ArrayList<T>) {
        if (attachedBars.isEmpty()) return
        val mc = AccountInstance.getInstance(account).messagesController
        val selfId = UserConfig.getInstance(account).clientUserId
        var privUnread = 0
        var groupUnread = 0
        var chanUnread = 0
        var botUnread = 0

        for (i in 0 until dialogs.size) {
            val d = dialogs[i] as? TLRPC.Dialog ?: continue
            if (d is TLRPC.TL_dialogFolder) continue
            val u = d.unread_count
            if (u <= 0) continue
            val did = d.id
            if (DialogObject.isChatDialog(did)) {
                val chat = mc.getChat(-did)
                if (chat != null && ChatObject.isChannelAndNotMegaGroup(chat)) chanUnread += u else groupUnread += u
            } else if (DialogObject.isUserDialog(did)) {
                val user = mc.getUser(did)
                if (user != null && user.bot) {
                    if (!isManagedHiddenSearchBot(did, user)) botUnread += u
                } else if (did != selfId) {
                    privUnread += u
                }
            } else {
                privUnread += u
            }
        }

        val unreadMap = mapOf(
            Tab1Category.PRIVATE to privUnread,
            Tab1Category.GROUPS to groupUnread,
            Tab1Category.CHANNELS to chanUnread,
            Tab1Category.BOTS to botUnread
        )
        val folders = readCloudFolderChips(account)
        val sel = _selection.value
        mainHandler.post {
            for (barRef in attachedBars.values) {
                barRef.get()?.updateState(sel, folders, unreadMap)
            }
        }
    }

    private fun readCloudFolderChips(account: Int): List<CloudFolderChip> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val filters = mc.getDialogFilters() ?: return emptyList()
            val out = ArrayList<CloudFolderChip>()
            for (f in filters) {
                if (f != null && !f.isDefault && !f.name.isNullOrBlank()) {
                    out.add(CloudFolderChip(filterId = f.id, title = f.name.trim(), unreadCount = f.unreadCount))
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    private fun reloadDialogsAcrossAccounts() {
        mainHandler.post {
            for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                if (UserConfig.getInstance(a).isClientActivated) {
                    NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload)
                }
            }
        }
    }
}
