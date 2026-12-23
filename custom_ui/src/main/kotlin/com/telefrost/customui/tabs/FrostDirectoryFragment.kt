package com.telefrost.customui.tabs

import android.os.Bundle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.host.ComposeHostFragment
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView

private enum class DirectoryKind(val label: String) {
    CONTACT("联系人"), GROUP("群组"), CHANNEL("频道")
}

private data class DirectoryEntry(val id: Long, val title: String, val handle: String?, val lastActivity: Int, val peer: TLObject)

class FrostDirectoryFragment : ComposeHostFragment() {
    @Composable
    override fun Content() {
        val context = LocalContext.current
        val owner = UserConfig.getInstance(currentAccount).clientUserId
        val botData = remember(currentAccount, owner) { BotDirectoryData(context.applicationContext, currentAccount) }
        val scope = rememberCoroutineScope()
        val appear by tabAppearTick.collectAsState()
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val compact = skin.layout.listDensity == ListDensity.COMPACT
        var revision by remember { mutableIntStateOf(0) }
        var kind by remember { mutableStateOf(DirectoryKind.CONTACT) }
        var byActivity by remember { mutableStateOf(false) }
        var filter by remember { mutableStateOf("") }
        var query by remember(botData) { mutableStateOf("") }
        var bots by remember(botData) { mutableStateOf(botData.bots()) }
        var selected by remember(botData) { mutableStateOf(botData.selected()?.takeIf { it in bots } ?: bots.firstOrNull()) }
        var manage by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf<String?>(null) }
        var page by remember(botData) { mutableStateOf<BotResultPage?>(null) }

        DisposableEffect(currentAccount) {
            val center = NotificationCenter.getInstance(currentAccount)
            val changes = NotificationCenter.NotificationCenterDelegate { _, _, _ -> revision++ }
            center.addObserver(changes, NotificationCenter.contactsDidLoad)
            center.addObserver(changes, NotificationCenter.dialogsNeedReload)
            onDispose {
                center.removeObserver(changes, NotificationCenter.contactsDidLoad)
                center.removeObserver(changes, NotificationCenter.dialogsNeedReload)
            }
        }

        val directory = remember(kind, byActivity, filter, revision, appear, owner) {
            directory(kind, byActivity, filter)
        }
        val runSearch: () -> Unit = {
            val bot = selected
            val keyword = query.trim()
            if (!busy && bot != null && keyword.isNotBlank()) {
                page = null
                info = null
                busy = true
                scope.launch {
                    try {
                        page = botData.search(bot, keyword)
                    } catch (ex: CancellationException) {
                        throw ex
                    } catch (ex: IllegalStateException) {
                        info = ex.message
                    } finally {
                        busy = false
                    }
                }
            }
        }

        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 15.dp, end = 15.dp, top = 12.dp, bottom = 98.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 6.dp else 10.dp)
        ) {
            item {
                FrostTabPanel {
                    FrostTabTitle("联系人与发现")
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        label = { Text("搜群组、频道或资源") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() })
                    )
                    if (bots.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            bots.forEach { bot ->
                                FilterChip(
                                    selected = selected == bot,
                                    enabled = !busy,
                                    onClick = {
                                        selected = bot
                                        botData.writeSelected(bot)
                                        page = null
                                        info = null
                                    },
                                    label = { Text("@$bot") }
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (bots.isEmpty()) {
                            Text(
                                "添加一个搜群 Bot 后即可搜索。",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FilledTonalButton({ manage = true }) { Text("管理 Bot") }
                        } else {
                            TextButton({ manage = true }, enabled = !busy) { Text("管理 Bot") }
                            FilledTonalButton(runSearch, enabled = !busy && selected != null && query.isNotBlank()) { Text("搜索") }
                        }
                    }
                    val status = when {
                        busy -> "正在等待 Bot 回复…"
                        info != null -> info
                        page != null && page?.results.isNullOrEmpty() -> "暂无符合条件的 Telegram 链接。"
                        else -> null
                    }
                    if (status != null) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(page?.results.orEmpty(), key = { "result:${it.url}" }) { result ->
                FrostTabPanel(Modifier.clickable {
                    parentActivity?.let { Browser.openUrl(it, result.url) }
                }) {
                    Text(result.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(result.category, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(result.url, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                val current = page
                val next = current?.next
                if (current != null && next != null) FilledTonalButton(onClick = {
                    if (!busy) {
                        busy = true
                        info = null
                        scope.launch {
                            try {
                                val loaded = botData.next(current.botId, next)
                                page = loaded.copy(results = (current.results + loaded.results).distinctBy { it.url })
                            } catch (ex: CancellationException) {
                                throw ex
                            } catch (ex: IllegalStateException) {
                                info = ex.message
                            } finally {
                                busy = false
                            }
                        }
                    }
                }, enabled = !busy) { Text("下一页") }
                FrostTabPanel {
                    Text("分类目录", style = MaterialTheme.typography.titleMedium)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DirectoryKind.entries.forEach {
                            FilterChip(kind == it, { kind = it }, { Text(it.label) })
                        }
                    }
                    OutlinedTextField(
                        filter, { filter = it }, Modifier.fillMaxWidth(),
                        label = { Text("查找目录") }, shape = RoundedCornerShape(16.dp), singleLine = true
                    )
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(!byActivity, { byActivity = false }, { Text("按名称") })
                        FilterChip(byActivity, { byActivity = true }, { Text("按最近活跃") })
                    }
                    if (directory.isEmpty()) Text("没有匹配的${kind.label}。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(directory, key = { "peer:${it.id}" }) { entry ->
                FrostTabPanel(Modifier.clickable { openChat(entry.id) },
                    padding = PaddingValues(horizontal = 12.dp, vertical = if (compact) 7.dp else 12.dp)) {
                    Row(Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        AndroidView(
                            modifier = Modifier.size(36.dp),
                            factory = { BackupImageView(it).apply { setRoundRadius(AndroidUtilities.dp(18f)) } },
                            update = { view ->
                                val avatar = AvatarDrawable()
                                when (val peer = entry.peer) {
                                    is TLRPC.User -> avatar.setInfo(peer)
                                    is TLRPC.Chat -> avatar.setInfo(peer)
                                }
                                view.setForUserOrChat(entry.peer, avatar)
                            }
                        )
                        Column(Modifier.weight(1f)) {
                            Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            entry.handle?.let {
                                Text("@$it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if (manage) ManageBots(botData, bots, { manage = false }) { newBots ->
            bots = newBots
            if (selected !in newBots) {
                selected = newBots.firstOrNull()
                botData.writeSelected(selected)
                page = null
                info = null
            }
        }
    }

    @Composable
    private fun ManageBots(data: BotDirectoryData, bots: List<String>, close: () -> Unit, updated: (List<String>) -> Unit) {
        var input by remember { mutableStateOf("") }
        var blocked by remember { mutableStateOf(data.blocked().joinToString(", ")) }
        var archived by remember { mutableStateOf(data.archive()) }
        var invalid by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = close,
            title = { Text("搜群 Bot 设置") },
            text = {
                LazyColumn(Modifier.heightIn(max = 390.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        OutlinedTextField(input, { input = it; invalid = false }, Modifier.fillMaxWidth(),
                            label = { Text("@bot_username") }, singleLine = true, isError = invalid,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false))
                        TextButton(onClick = {
                            val name = data.normalizeUsername(input)
                            if (name == null) invalid = true else {
                                val next = (bots + name).distinct().sorted()
                                data.writeBots(next)
                                updated(next)
                                input = ""
                            }
                        }) { Text("添加 Bot") }
                    }
                    items(bots) { bot ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("@$bot", Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            TextButton({
                                parentActivity?.let { Browser.openUrl(it, "https://t.me/$bot") }
                            }) { Text("打开") }
                            TextButton({
                                val next = bots - bot
                                data.writeBots(next)
                                updated(next)
                            }) { Text("移除") }
                        }
                    }
                    item {
                        OutlinedTextField(blocked, { blocked = it }, Modifier.fillMaxWidth(),
                            label = { Text("广告过滤词") }, placeholder = { Text("用逗号或换行分隔") })
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text("自动归档 Bot 会话", Modifier.weight(1f))
                            Switch(archived, { archived = it })
                        }
                        Text("点击搜索时，关键词会发给你所选的 Bot。", style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                TextButton({
                    data.writeBlocked(blocked.split(',', '，', '\n').map { it.trim() }.filter { it.isNotEmpty() }.toSet())
                    data.writeArchive(archived)
                    close()
                }) { Text("保存") }
            }
        )
    }

    private fun directory(kind: DirectoryKind, byActivity: Boolean, query: String): List<DirectoryEntry> {
        val instance = AccountInstance.getInstance(currentAccount)
        val controller = instance.messagesController
        val source = if (kind == DirectoryKind.CONTACT) {
            ArrayList(instance.contactsController.contacts).mapNotNull { contact ->
                val user = controller.getUser(contact.user_id) ?: return@mapNotNull null
                if (user.deleted || user.self || user.bot) return@mapNotNull null
                val name = UserObject.getUserName(user)
                DirectoryEntry(user.id, name, UserObject.getPublicUsername(user), controller.dialogs_dict[user.id]?.last_message_date ?: 0, user)
            }
        } else {
            ArrayList(controller.allDialogs).mapNotNull { dialog ->
                if (dialog.id >= 0) return@mapNotNull null
                val chat = controller.getChat(-dialog.id) ?: return@mapNotNull null
                if (ChatObject.isChannelAndNotMegaGroup(chat) != (kind == DirectoryKind.CHANNEL)) return@mapNotNull null
                DirectoryEntry(dialog.id, chat.title.orEmpty(), ChatObject.getPublicUsername(chat), dialog.last_message_date, chat)
            }
        }
        val keyword = query.trim().removePrefix("@")
        val collator = Collator.getInstance(Locale.SIMPLIFIED_CHINESE)
        return source.distinctBy { it.id }.filter {
            it.title.contains(keyword, true) || it.handle?.contains(keyword, true) == true
        }.sortedWith { first, second ->
            val activity = if (byActivity) second.lastActivity.compareTo(first.lastActivity) else 0
            if (activity != 0) activity else collator.compare(first.title, second.title)
        }
    }

    private fun openChat(dialogId: Long) {
        val args = Bundle().apply {
            if (dialogId > 0) putLong("user_id", dialogId) else putLong("chat_id", -dialogId)
        }
        if (AccountInstance.getInstance(currentAccount).messagesController.checkCanOpenChat(args, this)) {
            presentFragment(ChatActivity(args).also { it.setCurrentAccount(currentAccount) })
        }
    }
}
