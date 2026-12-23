package com.telefrost.customui.discover

import com.telefrost.customui.config.DiscoverSearchConfig
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC

enum class DirectoryCategory(val labelZh: String) {
    CONTACTS("联系人"),
    GROUPS("群组"),
    CHANNELS("频道"),
    BOTS("机器人")
}

data class DirectoryEntry(
    val id: Long,
    val isUser: Boolean,
    val category: DirectoryCategory,
    val title: String,
    val subtitle: String,
    val username: String?,
    val lastActivitySec: Int,
    val unreadCount: Int,
    val isManagedSearchBot: Boolean = false
)

data class DirectorySnapshot(
    val contacts: List<DirectoryEntry> = emptyList(),
    val groups: List<DirectoryEntry> = emptyList(),
    val channels: List<DirectoryEntry> = emptyList(),
    val bots: List<DirectoryEntry> = emptyList()
) {
    fun listFor(category: DirectoryCategory): List<DirectoryEntry> = when (category) {
        DirectoryCategory.CONTACTS -> contacts
        DirectoryCategory.GROUPS -> groups
        DirectoryCategory.CHANNELS -> channels
        DirectoryCategory.BOTS -> bots
    }
}

/**
 * Loads categorized Contacts / Groups / Channels / Bots for Tab 3 with activity timestamps & metadata.
 */
object FrostDirectoryRepository {

    fun loadSnapshot(account: Int, searchConfig: DiscoverSearchConfig): DirectorySnapshot {
        return runCatching {
            val inst = AccountInstance.getInstance(account)
            val mc = inst.messagesController
            val cc = inst.contactsController
            val managedIds = searchConfig.managedBotUserIds()
            val managedUsers = searchConfig.managedBotUsernamesLower()

            val dialogMeta = HashMap<Long, TLRPC.Dialog>()
            val allDialogs = ArrayList(mc.getAllDialogs())
            for (d in allDialogs) {
                if (d != null) {
                    dialogMeta[d.id] = d
                }
            }

            val contactMap = LinkedHashMap<Long, DirectoryEntry>()
            val botMap = LinkedHashMap<Long, DirectoryEntry>()
            val groupMap = LinkedHashMap<Long, DirectoryEntry>()
            val channelMap = LinkedHashMap<Long, DirectoryEntry>()

            // 1. Contacts from ContactsController
            for (c in ArrayList(cc.contacts)) {
                val user = mc.getUser(c.user_id) ?: continue
                if (user.self) continue
                val d = dialogMeta[user.id]
                val activity = maxOf(d?.last_message_date ?: 0, user.status?.expires ?: 0)
                val name = UserObject.getUserName(user).ifBlank { "用户 ${user.id}" }
                val uname = user.username?.takeIf { it.isNotBlank() }
                if (user.bot) {
                    val isProxy = managedIds.contains(user.id) || (uname != null && managedUsers.contains(uname.lowercase()))
                    botMap[user.id] = DirectoryEntry(
                        id = user.id,
                        isUser = true,
                        category = DirectoryCategory.BOTS,
                        title = name,
                        subtitle = buildBotSubtitle(uname, isProxy),
                        username = uname,
                        lastActivitySec = activity,
                        unreadCount = d?.unread_count ?: 0,
                        isManagedSearchBot = isProxy
                    )
                } else {
                    contactMap[user.id] = DirectoryEntry(
                        id = user.id,
                        isUser = true,
                        category = DirectoryCategory.CONTACTS,
                        title = name,
                        subtitle = uname?.let { "@$it" } ?: "通讯录联系人",
                        username = uname,
                        lastActivitySec = activity,
                        unreadCount = d?.unread_count ?: 0
                    )
                }
            }

            // 2. Dialogs (private chats, groups, channels, bots)
            for (d in allDialogs) {
                if (d == null) continue
                if (DialogObject.isUserDialog(d.id)) {
                    val user = mc.getUser(d.id) ?: continue
                    if (user.self) continue
                    val name = UserObject.getUserName(user).ifBlank { "用户 ${user.id}" }
                    val uname = user.username?.takeIf { it.isNotBlank() }
                    val activity = maxOf(d.last_message_date, user.status?.expires ?: 0)
                    if (user.bot) {
                        if (!botMap.containsKey(user.id)) {
                            val isProxy = managedIds.contains(user.id) || (uname != null && managedUsers.contains(uname.lowercase()))
                            botMap[user.id] = DirectoryEntry(
                                id = user.id,
                                isUser = true,
                                category = DirectoryCategory.BOTS,
                                title = name,
                                subtitle = buildBotSubtitle(uname, isProxy),
                                username = uname,
                                lastActivitySec = activity,
                                unreadCount = d.unread_count,
                                isManagedSearchBot = isProxy
                            )
                        }
                    } else if (!contactMap.containsKey(user.id)) {
                        contactMap[user.id] = DirectoryEntry(
                            id = user.id,
                            isUser = true,
                            category = DirectoryCategory.CONTACTS,
                            title = name,
                            subtitle = uname?.let { "@$it" } ?: "私聊对话",
                            username = uname,
                            lastActivitySec = activity,
                            unreadCount = d.unread_count
                        )
                    }
                } else if (DialogObject.isChatDialog(d.id)) {
                    val chat = mc.getChat(-d.id) ?: continue
                    val title = chat.title?.takeIf { it.isNotBlank() } ?: "未命名"
                    val uname = chat.username?.takeIf { it.isNotBlank() }
                    val sub = buildString {
                        if (uname != null) append("@").append(uname)
                        if (chat.participants_count > 0) {
                            if (isNotEmpty()) append(" · ")
                            append(chat.participants_count).append(" 位成员")
                        }
                    }
                    if (ChatObject.isChannelAndNotMegaGroup(chat)) {
                        channelMap[chat.id] = DirectoryEntry(
                            id = chat.id,
                            isUser = false,
                            category = DirectoryCategory.CHANNELS,
                            title = title,
                            subtitle = sub.ifBlank { "广播频道" },
                            username = uname,
                            lastActivitySec = d.last_message_date,
                            unreadCount = d.unread_count
                        )
                    } else {
                        groupMap[chat.id] = DirectoryEntry(
                            id = chat.id,
                            isUser = false,
                            category = DirectoryCategory.GROUPS,
                            title = title,
                            subtitle = sub.ifBlank { "群组对话" },
                            username = uname,
                            lastActivitySec = d.last_message_date,
                            unreadCount = d.unread_count
                        )
                    }
                }
            }

            DirectorySnapshot(
                contacts = contactMap.values.toList(),
                groups = groupMap.values.toList(),
                channels = channelMap.values.toList(),
                bots = botMap.values.toList()
            )
        }.getOrDefault(DirectorySnapshot())
    }

    private fun buildBotSubtitle(username: String?, isProxy: Boolean): String {
        val handle = username?.let { "@$it" } ?: "机器人"
        return if (isProxy) "$handle · 搜群代理" else handle
    }
}
