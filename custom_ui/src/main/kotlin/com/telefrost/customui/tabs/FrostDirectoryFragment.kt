package com.telefrost.customui.tabs

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.safety.SafetyGuard
import com.telefrost.customui.settings.HardcorePreferences
import java.text.Collator
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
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

private data class DirectoryEntry(
    val id: Long,
    val title: String,
    val handle: String?,
    val lastActivity: Int,
    val peer: TLObject
)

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
        val dark = isFrostDark()
        val topPadding = rememberFrostStatusBarTopPadding()
        val accent = MaterialTheme.colorScheme.primary

        var revision by remember { mutableIntStateOf(0) }
        var kind by remember { mutableStateOf(DirectoryKind.CONTACT) }
        var byActivity by remember { mutableStateOf(false) }
        var filter by remember { mutableStateOf("") }
        var bots by remember(botData) { mutableStateOf(botData.bots()) }
        var selected by remember(botData) { mutableStateOf(botData.selected()?.takeIf { it in bots } ?: bots.firstOrNull()) }
        val initialCache = remember(botData, selected) { selected?.let { botData.cachedResult(it) } }
        var query by remember(botData) { mutableStateOf(initialCache?.first.orEmpty()) }
        var manage by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf<String?>(null) }
        var page by remember(botData) { mutableStateOf(initialCache?.second) }
        var cooldownSec by remember(botData) { mutableIntStateOf(botData.remainingCooldownSeconds()) }
        var pendingInviteUrl by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(botData, appear, busy, cooldownSec > 0) {
            cooldownSec = botData.remainingCooldownSeconds()
            while (cooldownSec > 0) {
                delay(500L)
                cooldownSec = botData.remainingCooldownSeconds()
            }
        }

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

        val allContacts = remember(revision, appear, owner) { directory(DirectoryKind.CONTACT, false, "") }
        val allGroups = remember(revision, appear, owner) { directory(DirectoryKind.GROUP, false, "") }
        val allChannels = remember(revision, appear, owner) { directory(DirectoryKind.CHANNEL, false, "") }
        val directoryItems = remember(kind, byActivity, filter, revision, appear, owner) {
            directory(kind, byActivity, filter)
        }

        val openResultUrl: (String) -> Unit = { url ->
            if (HardcorePreferences.enabled(HardcorePreferences.KEY_SAFETY_LINK_CONFIRM) && SafetyGuard.isInviteLink(url)) {
                pendingInviteUrl = url
            } else {
                parentActivity?.let { Browser.openUrl(it, url) }
            }
        }

        val runSearch: (String) -> Unit = { rawKeyword ->
            val bot = selected
            val keyword = rawKeyword.trim()
            val remain = botData.remainingCooldownSeconds()
            if (busy || bot == null || keyword.isBlank()) {
                // ignore
            } else if (remain > 0) {
                cooldownSec = remain
                info = "安全冷却中，请 ${remain} 秒后再搜索"
            } else {
                query = keyword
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
                        cooldownSec = botData.remainingCooldownSeconds()
                    }
                }
            }
        }

        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = accent.copy(alpha = 0.72f),
            unfocusedBorderColor = if (dark) Color.White.copy(alpha = 0.16f) else Color(0xFF1E3A5F).copy(alpha = 0.16f),
            focusedContainerColor = if (dark) Color.Black.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.56f),
            unfocusedContainerColor = if (dark) Color.Black.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.42f)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = topPadding + 10.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
        ) {
            item {
                FrostTabPanel(padding = PaddingValues(15.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrostTabTitle(
                            title = "联系人与发现",
                            subtitle = if (bots.isNotEmpty()) "已内置 ${bots.size} 个 Bot · 大号冷却保护" else "添加 Bot 后即可聚合搜索",
                            modifier = Modifier.weight(1f)
                        )
                        FrostIconButton(
                            label = "管理 Bot",
                            icon = Icons.Rounded.Settings,
                            onClick = { manage = true },
                            enabled = !busy
                        )
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("搜群组、频道或资源", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accent) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        singleLine = true,
                        colors = fieldColors,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch(query) })
                    )

                    if (bots.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            bots.forEach { bot ->
                                FrostPillChip(
                                    label = "@${DefaultSearchBots.displayHandle(bot)}",
                                    selected = selected == bot,
                                    enabled = !busy,
                                    icon = Icons.Rounded.SmartToy,
                                    onClick = {
                                        selected = bot
                                        botData.writeSelected(bot)
                                        val cached = botData.cachedResult(bot)
                                        page = cached?.second
                                        info = null
                                    }
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val activeTitle = selected?.let { DefaultSearchBots.displayTitle(it) } ?: "未选择"
                            Text(
                                text = "当前引擎：$activeTitle" + if (botData.archive()) " · 自动归档" else "",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FrostIconButton(
                                label = when {
                                    busy -> "搜索中"
                                    cooldownSec > 0 -> "冷却 ${cooldownSec}s"
                                    else -> "搜索"
                                },
                                icon = if (cooldownSec > 0 && !busy) Icons.Rounded.Schedule else Icons.Rounded.Search,
                                onClick = { runSearch(query) },
                                emphasized = cooldownSec == 0,
                                enabled = !busy && cooldownSec == 0 && selected != null && query.isNotBlank()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "尚未配置搜群 Bot，可在管理中一键恢复默认 4 个引擎。",
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            FrostIconButton(
                                label = "恢复默认",
                                icon = Icons.Rounded.Restore,
                                emphasized = true,
                                onClick = {
                                    val restored = botData.restoreDefaultBots()
                                    bots = restored
                                    selected = restored.firstOrNull()
                                    botData.writeSelected(selected)
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = Color(0xFFFB923C),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            "热搜",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val hotEnabled = !busy && cooldownSec == 0 && selected != null
                        DefaultSearchBots.hotKeywords.forEach { kw ->
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (dark) Color.White.copy(alpha = if (hotEnabled) 0.08f else 0.04f) else Color(0xFF0F172A).copy(alpha = 0.06f))
                                    .border(
                                        0.8.dp,
                                        if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF1E3A5F).copy(alpha = 0.10f),
                                        CircleShape
                                    )
                                    .clickable(enabled = hotEnabled) { runSearch(kw) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    kw,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (hotEnabled) 0.9f else 0.45f)
                                )
                            }
                        }
                    }

                    val statusText = when {
                        busy -> "正在监听 @${selected?.let(DefaultSearchBots::displayHandle)} 回复（已降频省流）…"
                        info != null -> info
                        page != null && page?.results.isNullOrEmpty() -> "暂无符合条件的 Telegram 链接，可换个关键词或切换 Bot 重试。"
                        else -> null
                    }
                    if (statusText != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (dark) Color.Black.copy(alpha = 0.22f) else Color(0xFF0F172A).copy(alpha = 0.05f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (busy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = accent)
                            }
                            Text(statusText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            val currentPage = page
            val results = currentPage?.results.orEmpty()
            if (results.isNotEmpty() || (currentPage?.blockedCount ?: 0) > 0) {
                item {
                    val blockedCount = currentPage?.blockedCount ?: 0
                    FrostSectionCard(
                        title = "搜索结果",
                        subtitle = buildString {
                            append("共 ${results.size} 条")
                            if (blockedCount > 0) append(" · 已拦截 $blockedCount 条广告/赌博/社工")
                            else if (HardcorePreferences.enabled(HardcorePreferences.KEY_AD_FILTER_ENABLED)) append(" · 已开启精准屏蔽")
                        },
                        icon = Icons.Rounded.Search,
                        trailing = {
                            TextButton(onClick = {
                                selected?.let { botData.clearCachedResult(it) }
                                page = null
                                info = null
                            }) { Text("清空") }
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            results.forEach { result ->
                                val badgeColor = when (result.category) {
                                    "群组" -> Color(0xFF34D399)
                                    "频道" -> Color(0xFF38BDF8)
                                    "群组或频道邀请" -> Color(0xFFA78BFA)
                                    else -> Color(0xFF60A5FA)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(13.dp))
                                        .background(if (dark) Color.Black.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.50f))
                                        .border(
                                            0.8.dp,
                                            if (dark) Color.White.copy(alpha = 0.10f) else Color(0xFF1E3A5F).copy(alpha = 0.08f),
                                            RoundedCornerShape(13.dp)
                                        )
                                        .clickable { openResultUrl(result.url) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FrostMonogramAvatar(
                                        icon = when (result.category) {
                                            "群组" -> Icons.Rounded.Groups
                                            "频道" -> Icons.Rounded.Campaign
                                            else -> Icons.Rounded.Link
                                        },
                                        tint = badgeColor,
                                        size = 36.dp
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            result.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            FrostTagBadge(result.category, badgeColor)
                                            Text(
                                                result.url.removePrefix("https://"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accent,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "打开",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            val next = currentPage?.next
                            val activeBot = selected
                            if (currentPage != null && next != null && activeBot != null) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                    FrostIconButton(
                                        label = when {
                                            busy -> "加载中…"
                                            cooldownSec > 0 -> "冷却 ${cooldownSec}s"
                                            else -> "加载下一页"
                                        },
                                        icon = if (cooldownSec > 0 && !busy) Icons.Rounded.Schedule else Icons.Rounded.Add,
                                        emphasized = cooldownSec == 0,
                                        enabled = !busy && cooldownSec == 0,
                                        onClick = {
                                            busy = true
                                            info = null
                                            scope.launch {
                                                try {
                                                    val loaded = botData.next(activeBot, currentPage.botId, query.trim(), next)
                                                    val merged = loaded.copy(
                                                        results = (currentPage.results + loaded.results).distinctBy { it.url },
                                                        blockedCount = currentPage.blockedCount + loaded.blockedCount
                                                    )
                                                    botData.cacheResult(activeBot, query.trim(), merged)
                                                    page = merged
                                                } catch (ex: CancellationException) {
                                                    throw ex
                                                } catch (ex: IllegalStateException) {
                                                    info = ex.message
                                                } finally {
                                                    busy = false
                                                    cooldownSec = botData.remainingCooldownSeconds()
                                                }
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                FrostSectionCard(
                    title = "分类目录",
                    subtitle = "按类型快速浏览已加入的会话",
                    icon = Icons.Rounded.FolderOpen
                ) {
                    FrostSegmentedControl(
                        items = DirectoryKind.entries,
                        selected = kind,
                        onSelect = { kind = it },
                        label = { it.label },
                        count = {
                            when (it) {
                                DirectoryKind.CONTACT -> allContacts.size
                                DirectoryKind.GROUP -> allGroups.size
                                DirectoryKind.CHANNEL -> allChannels.size
                            }
                        }
                    )
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("筛选${kind.label}名称或 @用户名", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (filter.isNotEmpty()) {
                                IconButton(onClick = { filter = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        singleLine = true,
                        colors = fieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostPillChip(
                            label = "按名称",
                            selected = !byActivity,
                            icon = Icons.Rounded.SortByAlpha,
                            onClick = { byActivity = false }
                        )
                        FrostPillChip(
                            label = "按最近活跃",
                            selected = byActivity,
                            icon = Icons.Rounded.Schedule,
                            onClick = { byActivity = true }
                        )
                    }
                }
            }

            if (directoryItems.isEmpty()) {
                item {
                    FrostEmptyHero(
                        icon = when (kind) {
                            DirectoryKind.CONTACT -> Icons.Rounded.Person
                            DirectoryKind.GROUP -> Icons.Rounded.Groups
                            DirectoryKind.CHANNEL -> Icons.Rounded.Campaign
                        },
                        title = "没有匹配的${kind.label}",
                        subtitle = if (filter.isNotBlank()) "换个关键词试试，或清空筛选条件查看全部。"
                        else "可以使用上方内置搜群 Bot 搜索感兴趣的公开群组与频道。"
                    )
                }
            } else {
                item {
                    FrostTabPanel(padding = PaddingValues(vertical = 4.dp)) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            directoryItems.forEachIndexed { index, entry ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { openChat(entry.id) }
                                        .padding(horizontal = 14.dp, vertical = if (compact) 7.dp else 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    AndroidView(
                                        modifier = Modifier.size(if (compact) 34.dp else 40.dp),
                                        factory = {
                                            BackupImageView(it).apply {
                                                setRoundRadius(AndroidUtilities.dp(if (compact) 17f else 20f))
                                            }
                                        },
                                        update = { view ->
                                            val avatar = AvatarDrawable()
                                            when (val peer = entry.peer) {
                                                is TLRPC.User -> avatar.setInfo(peer)
                                                is TLRPC.Chat -> avatar.setInfo(peer)
                                            }
                                            view.setForUserOrChat(entry.peer, avatar)
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            entry.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        entry.handle?.let {
                                            Text(
                                                "@$it",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = accent.copy(alpha = 0.9f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Icon(
                                        Icons.Rounded.ChevronRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (index < directoryItems.lastIndex) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 66.dp, end = 14.dp),
                                        color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        pendingInviteUrl?.let { inviteUrl ->
            AlertDialog(
                onDismissRequest = { pendingInviteUrl = null },
                icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFFF59E0B)) },
                title = { Text("陌生邀请链接安全提示", fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        "你即将打开外部邀请链接：\n$inviteUrl\n\n请谨防钓鱼、转账与索要验证码；可在「硬核魔改 → 大号安全护航」中关闭此提示。",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingInviteUrl = null
                        parentActivity?.let { Browser.openUrl(it, inviteUrl) }
                    }) { Text("确认打开") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingInviteUrl = null }) { Text("取消") }
                }
            )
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
        var cooldownOn by remember { mutableStateOf(HardcorePreferences.enabled(HardcorePreferences.KEY_SEARCH_COOLDOWN)) }
        var adFilterOn by remember { mutableStateOf(HardcorePreferences.enabled(HardcorePreferences.KEY_AD_FILTER_ENABLED)) }
        var invalid by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = close,
            title = { Text("搜群 Bot 与防风控设置", fontWeight = FontWeight.SemiBold) },
            text = {
                LazyColumn(Modifier.heightIn(max = 430.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it; invalid = false },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("添加 @bot_username 或 t.me 链接") },
                            singleLine = true,
                            isError = invalid,
                            supportingText = {
                                if (invalid) Text("请输入 4–32 位字母/数字/下划线用户名")
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii, autoCorrectEnabled = false)
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = {
                                val name = data.normalizeUsername(input)
                                if (name == null) invalid = true else {
                                    val next = (bots + name).distinct()
                                    data.writeBots(next)
                                    updated(data.bots())
                                    input = ""
                                }
                            }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加 Bot")
                            }
                            TextButton(onClick = {
                                updated(data.restoreDefaultBots())
                            }) {
                                Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("恢复默认")
                            }
                        }
                    }
                    items(bots) { bot ->
                        val title = DefaultSearchBots.displayTitle(bot)
                        val desc = DefaultSearchBots.displayDescription(bot)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "@${DefaultSearchBots.displayHandle(bot)}" + if (title != "@$bot") " · $title" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (desc.isNotBlank()) {
                                    Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            IconButton(onClick = {
                                parentActivity?.let { Browser.openUrl(it, "https://t.me/$bot") }
                            }) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = "打开", modifier = Modifier.size(17.dp))
                            }
                            IconButton(onClick = {
                                val next = bots - bot
                                data.writeBots(next)
                                updated(data.bots())
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    item {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("搜索 8 秒安全冷却", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("降低大号高频触发风控概率", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = cooldownOn, onCheckedChange = { cooldownOn = it })
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("精准屏蔽广告/赌博/社工", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("保留社群、机场导流、正常羊毛/限免/抽奖", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = adFilterOn, onCheckedChange = { adFilterOn = it })
                        }
                        OutlinedTextField(
                            value = blocked,
                            onValueChange = { blocked = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("自定义补充屏蔽词（双端同步）") },
                            placeholder = { Text("用逗号或换行分隔") }
                        )
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("自动归档 Bot 会话", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("搜索后将机器人移入归档，避免刷屏", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = archived, onCheckedChange = { archived = it })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton({
                    HardcorePreferences.set(HardcorePreferences.KEY_SEARCH_COOLDOWN, cooldownOn)
                    HardcorePreferences.set(HardcorePreferences.KEY_AD_FILTER_ENABLED, adFilterOn)
                    HardcorePreferences.setCustomAdWordsFromText(blocked)
                    data.writeArchive(archived)
                    close()
                }) { Text("保存") }
            },
            dismissButton = {
                TextButton(onClick = close) { Text("取消") }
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
