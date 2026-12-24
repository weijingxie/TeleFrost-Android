package com.telefrost.customui.tabs

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.widget.Toast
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Forward
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.safety.AdFilterEngine
import com.telefrost.customui.safety.SafetyGuard
import com.telefrost.customui.settings.HardcorePreferences
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessageObject
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.CacheControlActivity
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.ShareAlert
import org.telegram.ui.DialogsActivity

private fun categoryAccent(category: String): Color = when (category) {
    "好羊毛" -> Color(0xFFFB923C)
    "白嫖福利" -> Color(0xFF34D399)
    "抽奖活动" -> Color(0xFFA78BFA)
    "AI 情报" -> Color(0xFF38BDF8)
    else -> Color(0xFF60A5FA)
}

private fun categoryIcon(category: String): ImageVector = when (category) {
    "好羊毛" -> Icons.Rounded.LocalOffer
    "白嫖福利" -> Icons.Rounded.Redeem
    "抽奖活动" -> Icons.Rounded.CardGiftcard
    "AI 情报" -> Icons.Rounded.AutoAwesome
    else -> Icons.Rounded.Explore
}

class FrostDiscoverFragment : ComposeHostFragment() {
    private val selfId get() = UserConfig.getInstance(currentAccount).clientUserId
    private var exportMessage: MessageObject? = null

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val repo = remember(currentAccount, selfId) { FeedData(context.applicationContext, currentAccount) }
        val appearance by CustomHookBootstrap.skinConfig.collectAsState()
        val appearanceTick by tabAppearTick.collectAsState()
        val compact = appearance.layout.listDensity == ListDensity.COMPACT
        val dark = isFrostDark()
        val topPadding = rememberFrostStatusBarTopPadding()
        val accent = MaterialTheme.colorScheme.primary

        var sources by remember(repo) { mutableStateOf(repo.sources()) }
        var read by remember(repo) { mutableStateOf(repo.seen()) }
        var hideRead by remember(repo) { mutableStateOf(repo.hideSeen()) }
        var showRecommendations by remember(repo) { mutableStateOf(sources.isEmpty()) }
        var selectedCategory by remember { mutableStateOf("全部") }
        var sourceEditor by remember { mutableStateOf(false) }
        var toolbox by remember { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        var lastHandledRefresh by remember(repo) { mutableIntStateOf(-1) }
        var loading by remember { mutableStateOf(false) }
        var incomplete by remember { mutableStateOf(false) }
        var floodNotice by remember { mutableStateOf<String?>(null) }
        var adFilterEnabled by remember(appearanceTick) { mutableStateOf(HardcorePreferences.enabled(HardcorePreferences.KEY_AD_FILTER_ENABLED)) }
        var customAdWords by remember(appearanceTick) { mutableStateOf(HardcorePreferences.customAdWords()) }
        var pendingExternalRec by remember { mutableStateOf<FeedRecommendation?>(null) }
        val initialSnap = remember(repo, sources) { repo.cachedSnapshot(sources) }
        var feed by remember(repo) { mutableStateOf(initialSnap?.entries.orEmpty()) }
        var loadedSources by remember(repo) { mutableStateOf(initialSnap?.sources.orEmpty()) }
        val translations = remember(repo) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
        val translating = remember(repo) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }

        LaunchedEffect(repo, sources, refresh, appearanceTick) {
            if (sources.isEmpty()) {
                feed = emptyList()
                loadedSources = emptySet()
                incomplete = false
                floodNotice = null
                loading = false
                return@LaunchedEffect
            }
            val manualRefresh = refresh != lastHandledRefresh && refresh > 0
            val cached = repo.cachedSnapshot(sources)
            if (!manualRefresh && repo.isSnapshotFresh(cached)) {
                feed = cached!!.entries
                loadedSources = cached.sources
                incomplete = cached.incomplete
                floodNotice = cached.floodWaitSeconds?.let { "触发 Telegram 频控保护（建议 ${it}s 后再手动刷新）" }
                loading = false
                return@LaunchedEffect
            }
            lastHandledRefresh = refresh
            loading = true
            floodNotice = null
            repo.clearFloodWait()

            val recommended = feedChannelRecommendations().filter { it.sourceKey in sources }
            val pubQueue = Semaphore(SafetyGuard.MAX_FEED_CONCURRENCY)
            val publicChannels = coroutineScope {
                recommended.mapIndexed { idx, entry ->
                    async {
                        pubQueue.withPermit {
                            if (repo.lastFloodWaitSeconds != null) return@withPermit null
                            if (idx > 0) delay(SafetyGuard.FEED_REQUEST_STAGGER_MS)
                            withTimeoutOrNull(10_000) { repo.resolvePublicChannel(entry) }
                        }
                    }
                }.awaitAll()
            }
            val selected = (repo.resolveChannels(sources) + publicChannels.filterNotNull()).distinctBy { it.id }
            val queue = Semaphore(SafetyGuard.MAX_FEED_CONCURRENCY)
            val response = coroutineScope {
                selected.mapIndexed { idx, channel ->
                    async {
                        queue.withPermit {
                            val dialogId = -channel.id
                            val cachedMsgs = repo.controller.dialogMessage[dialogId].orEmpty()
                            if (repo.lastFloodWaitSeconds != null) {
                                return@withPermit cachedMsgs.filter { !it.isSponsored && it.id > 0 }.map { FeedEntry(channel, it) } to true
                            }
                            if (idx > 0) delay(SafetyGuard.FEED_REQUEST_STAGGER_MS)
                            val messages = withTimeoutOrNull(15_000) { repo.history(dialogId, count = 12) }
                            (messages ?: cachedMsgs).filter { !it.isSponsored && it.id > 0 }.map { FeedEntry(channel, it) } to
                                (messages == null)
                        }
                    }
                }.awaitAll()
            }
            val nextIncomplete = publicChannels.any { it == null } || response.any { it.second }
            val nextEntries = response.flatMap { it.first }.distinctBy { it.key }.sortedByDescending { it.message.messageOwner.date }
            val floodSec = repo.lastFloodWaitSeconds
            repo.saveSnapshot(
                CachedFeedSnapshot(
                    sources = sources,
                    entries = nextEntries,
                    incomplete = nextIncomplete,
                    fetchedAtMs = System.currentTimeMillis(),
                    floodWaitSeconds = floodSec
                )
            )
            incomplete = nextIncomplete
            floodNotice = floodSec?.let { "触发 Telegram 频控保护（建议 ${it}s 后再手动刷新）" }
            feed = nextEntries
            loadedSources = sources
            loading = false
        }

        val readFiltered = if (loadedSources == sources) feed.filter { !hideRead || it.key !in read } else emptyList()
        val (visibleFeed, blockedFeedCount) = remember(readFiltered, adFilterEnabled, customAdWords) {
            AdFilterEngine.filterList(
                items = readFiltered,
                enabled = adFilterEnabled,
                customFilters = customAdWords,
                textOf = { it.message.feedText() },
                urlOf = { entry -> FeedLinks.inMessage(entry.message).joinToString(" ") { it.url } }
            )
        }

        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            FrostTabPanel(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = topPadding + 10.dp, bottom = 6.dp),
                padding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FrostTabTitle(
                        title = "情报流",
                        subtitle = if (sources.isEmpty()) "尚未订阅来源 · 可从下方一键加入" else "已订阅 ${sources.size} 个来源",
                        modifier = Modifier.weight(1f)
                    )
                    FrostIconButton(
                        label = "工具箱",
                        icon = Icons.Rounded.Inventory2,
                        onClick = { toolbox = true }
                    )
                    FrostIconButton(
                        label = "来源",
                        icon = Icons.Rounded.Tune,
                        emphasized = true,
                        onClick = { sourceEditor = true }
                    )
                }
                HorizontalDivider(color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "隐藏已读",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Switch(
                        checked = hideRead,
                        onCheckedChange = { hideRead = it; repo.saveHideSeen(it) },
                        modifier = Modifier.semantics { contentDescription = "隐藏已读情报" }
                    )
                    if (blockedFeedCount > 0 || adFilterEnabled) {
                        FrostTagBadge(
                            text = if (blockedFeedCount > 0) "已拦截 $blockedFeedCount 条" else "已滤广告",
                            color = if (blockedFeedCount > 0) Color(0xFFF59E0B) else Color(0xFF34D399),
                            modifier = Modifier.clickable {
                                val next = !adFilterEnabled
                                adFilterEnabled = next
                                HardcorePreferences.set(HardcorePreferences.KEY_AD_FILTER_ENABLED, next)
                                toast(if (next) "已开启广告/赌博/社工精准过滤" else "已暂停过滤，显示全部消息")
                            }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    FrostIconButton(
                        label = if (loading) "更新中" else "刷新",
                        icon = Icons.Rounded.Refresh,
                        enabled = !loading && sources.isNotEmpty(),
                        onClick = { refresh++ }
                    )
                }
                if (floodNotice != null) {
                    Text(
                        floodNotice!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFFF59E0B)
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
            ) {
                item {
                    RecommendationPanel(
                        expanded = showRecommendations,
                        selectedCategory = selectedCategory,
                        selectedSources = sources,
                        onSelectCategory = { selectedCategory = it },
                        toggleExpanded = { showRecommendations = !showRecommendations },
                        toggleSource = { recommendation ->
                            val key = recommendation.sourceKey
                            val next = if (key in sources) sources - key else sources + key
                            repo.saveSources(next)
                            sources = next
                        },
                        onOpenExternal = { rec ->
                            if (!rec.canAddToFeed && HardcorePreferences.enabled(HardcorePreferences.KEY_SAFETY_LINK_CONFIRM)) {
                                pendingExternalRec = rec
                            } else {
                                parentActivity?.let { Browser.openUrl(it, rec.url) }
                            }
                        }
                    )
                }

                when {
                    sources.isEmpty() -> item {
                        FrostEmptyHero(
                            icon = Icons.Rounded.Explore,
                            title = "挑选你的情报来源",
                            subtitle = "从上方「好羊毛 / 白嫖福利 / AI 情报」中一键加入公开频道，不打扰你的主消息列表。",
                            actionLabel = "选择来源",
                            onAction = { sourceEditor = true }
                        )
                    }
                    loading && visibleFeed.isEmpty() -> item {
                        FrostTabPanel {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accent)
                                Spacer(Modifier.width(10.dp))
                                Text("正在同步所选频道最新情报…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    incomplete && visibleFeed.isEmpty() -> item {
                        FrostEmptyHero(
                            icon = Icons.Rounded.Refresh,
                            title = "部分来源暂不可用",
                            subtitle = "可能是网络波动或频道限制访问，可点击「刷新」重试。",
                            actionLabel = "立即刷新",
                            onAction = { refresh++ }
                        )
                    }
                    feed.isEmpty() -> item {
                        FrostEmptyHero(
                            icon = Icons.Rounded.Explore,
                            title = "所选来源暂无新消息",
                            subtitle = "稍后刷新试试，或在「来源」中添加更多活跃频道。"
                        )
                    }
                    visibleFeed.isEmpty() -> item {
                        FrostEmptyHero(
                            icon = Icons.Rounded.DoneAll,
                            title = "已全部看完",
                            subtitle = "已隐藏所有已读情报，关闭「隐藏已读」即可回看历史内容。"
                        )
                    }
                    else -> {
                        if (incomplete) {
                            item {
                                FrostTabPanel(padding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text("部分来源暂未返回结果，已展示其余频道最新内容。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                items(visibleFeed, key = { it.key }) { entry ->
                    val message = entry.message
                    val body = message.feedText()
                    val canShare = canShare(message)
                    val isSeen = entry.key in read
                    FrostTabPanel(padding = PaddingValues(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AndroidView(
                                modifier = Modifier.size(36.dp),
                                factory = { BackupImageView(it).apply { setRoundRadius(AndroidUtilities.dp(18f)) } },
                                update = { image ->
                                    val avatar = AvatarDrawable().apply { setInfo(entry.channel) }
                                    image.setForUserOrChat(entry.channel, avatar)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.channel.title.orEmpty(),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                        .format(Date(message.messageOwner.date.toLong() * 1000)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSeen) {
                                FrostTagBadge("已读", Color(0xFF94A3B8))
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openOriginal(message) },
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            MessagePreview(message)
                            if (body.isNotBlank()) {
                                Text(
                                    body,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = if (compact) 3 else 7,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        translations[entry.key]?.let { translated ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = if (dark) 0.14f else 0.10f))
                                    .border(0.8.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 11.dp, vertical = 8.dp)
                            ) {
                                Text(translated, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }

                        HorizontalDivider(color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            FeedActionButton(
                                label = if (isSeen) "已读" else "标为已读",
                                icon = Icons.Rounded.Done,
                                enabled = !isSeen,
                                onClick = {
                                    repo.markSeen(entry.key)
                                    read = repo.seen()
                                }
                            )
                            FeedActionButton(
                                label = "收藏",
                                icon = Icons.Rounded.BookmarkBorder,
                                enabled = canShare,
                                onClick = { saveToSelf(message) }
                            )
                            FeedActionButton(
                                label = "转发",
                                icon = Icons.Rounded.Forward,
                                enabled = canShare,
                                onClick = { forward(message) }
                            )
                            if (HardcorePreferences.enabled("quick_translation")) {
                                FeedActionButton(
                                    label = if (translating[entry.key] == true) "翻译中" else "翻译",
                                    icon = Icons.Rounded.Translate,
                                    enabled = body.isNotBlank() && translating[entry.key] != true,
                                    onClick = {
                                        translating[entry.key] = true
                                        CustomHookBridge.getTranslationHook().translateTextAsync(
                                            currentAccount, body, null, false,
                                            object : CustomHookBridge.TranslationResultCallback {
                                                override fun onSuccess(translatedText: String) {
                                                    translating.remove(entry.key)
                                                    translations[entry.key] = translatedText
                                                }
                                                override fun onError(reason: String) {
                                                    translating.remove(entry.key)
                                                    toast("翻译暂不可用")
                                                }
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        pendingExternalRec?.let { rec ->
            AlertDialog(
                onDismissRequest = { pendingExternalRec = null },
                icon = { Icon(Icons.Rounded.Shield, contentDescription = null, tint = Color(0xFFF59E0B)) },
                title = { Text("抽奖/外部入口安全提示", fontWeight = FontWeight.SemiBold) },
                text = {
                    Text(
                        "即将打开「${rec.title}」（@${rec.username}）。\n\n参与抽奖或互动时请勿转账、勿提交短信/登录验证码、勿授权未知登录；可在「硬核魔改 → 大号安全护航」中关闭此提醒。",
                        style = MaterialTheme.typography.bodySmall
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        pendingExternalRec = null
                        parentActivity?.let { Browser.openUrl(it, rec.url) }
                    }) { Text("已知晓并打开") }
                },
                dismissButton = {
                    TextButton(onClick = { pendingExternalRec = null }) { Text("取消") }
                }
            )
        }

        if (sourceEditor) SourceEditor(repo, sources, { sourceEditor = false }) {
            sources = it
            repo.saveSources(it)
            sourceEditor = false
        }
        if (toolbox) Toolbox(repo) { toolbox = false }
    }

    @Composable
    private fun FeedActionButton(
        label: String,
        icon: ImageVector,
        enabled: Boolean,
        onClick: () -> Unit
    ) {
        val ink = if (enabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = enabled, onClick = onClick)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(15.dp))
            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ink)
        }
    }

    @Composable
    private fun RecommendationPanel(
        expanded: Boolean,
        selectedCategory: String,
        selectedSources: Set<String>,
        onSelectCategory: (String) -> Unit,
        toggleExpanded: () -> Unit,
        toggleSource: (FeedRecommendation) -> Unit,
        onOpenExternal: (FeedRecommendation) -> Unit
    ) {
        val dark = isFrostDark()
        val totalCount = remember { feedRecommendations.values.sumOf { it.size } }
        val categories = remember { listOf("全部") + feedRecommendations.keys.toList() }

        FrostSectionCard(
            title = "推荐频道与抽奖",
            subtitle = "$totalCount 个精选 · 羊毛 / 白嫖 / 抽奖 / AI",
            icon = Icons.Rounded.AutoAwesome,
            trailing = {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF0F172A).copy(alpha = 0.06f))
                        .clickable(onClick = toggleExpanded)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(if (expanded) "收起" else "展开", fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                        Icon(
                            if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        ) {
            if (expanded) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        val catColor = if (cat == "全部") MaterialTheme.colorScheme.primary else categoryAccent(cat)
                        FrostPillChip(
                            label = cat,
                            selected = selectedCategory == cat,
                            icon = categoryIcon(cat),
                            accentColor = catColor,
                            onClick = { onSelectCategory(cat) }
                        )
                    }
                }

                val groups = if (selectedCategory == "全部") {
                    feedRecommendations.entries.toList()
                } else {
                    feedRecommendations.entries.filter { it.key == selectedCategory }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    groups.forEach { (category, list) ->
                        val color = categoryAccent(category)
                        if (selectedCategory == "全部") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(6.dp).clip(CircleShape).background(color)
                                )
                                Text(
                                    category,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = color
                                )
                            }
                        }
                        list.forEach { rec ->
                            val isAdded = rec.sourceKey in selectedSources
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (dark) Color.Black.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.52f))
                                    .border(
                                        0.8.dp,
                                        if (isAdded) color.copy(alpha = 0.45f)
                                        else if (dark) Color.White.copy(alpha = 0.10f)
                                        else Color(0xFF1E3A5F).copy(alpha = 0.08f),
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onOpenExternal(rec) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    FrostMonogramAvatar(icon = categoryIcon(category), tint = color, size = 38.dp)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            rec.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                "@${rec.username}",
                                                fontSize = 11.sp,
                                                color = color,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (rec.subscriberHint.isNotBlank()) {
                                                Text(
                                                    "· ${rec.subscriberHint}",
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                    if (rec.canAddToFeed) {
                                        FrostIconButton(
                                            label = if (isAdded) "已加入" else "加入",
                                            icon = if (isAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                                            emphasized = !isAdded,
                                            onClick = { toggleSource(rec) }
                                        )
                                    } else {
                                        FrostIconButton(
                                            label = "打开",
                                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                                            onClick = { onOpenExternal(rec) }
                                        )
                                    }
                                }
                                Text(
                                    rec.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (rec.tags.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        rec.tags.forEach { tag ->
                                            val tagColor = when (tag) {
                                                "含抽奖", "抽奖" -> Color(0xFFA78BFA)
                                                "只读防封" -> Color(0xFFF59E0B)
                                                "限免", "喜加一", "免费额度" -> Color(0xFF34D399)
                                                else -> color
                                            }
                                            FrostTagBadge(tag, tagColor)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceEditor(repo: FeedData, current: Set<String>, dismiss: () -> Unit, save: (Set<String>) -> Unit) {
        var selected by remember { mutableStateOf(current) }
        val folders = repo.filters().map { "folder:${it.id}" to it.name }
        val channels = repo.channels().map { "channel:${it.chat.id}" to it.chat.title }
        val recommendations = feedChannelRecommendations()
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("情报来源", fontWeight = FontWeight.SemiBold) },
            text = {
                LazyColumn(Modifier.height(380.dp)) {
                    if (folders.isNotEmpty()) item { Text("文件夹", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                    items(folders) { (id, title) ->
                        SourceRow(title.orEmpty(), null, id in selected) {
                            selected = if (id in selected) selected - id else selected + id
                        }
                    }
                    if (channels.isNotEmpty()) item { Text("已加入频道", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                    items(channels) { (id, title) ->
                        SourceRow(title.orEmpty(), null, id in selected) {
                            selected = if (id in selected) selected - id else selected + id
                        }
                    }
                    item { Text("推荐公开频道", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                    items(recommendations) { recommendation ->
                        val key = recommendation.sourceKey
                        SourceRow(recommendation.title, "@${recommendation.username}", key in selected) {
                            selected = if (key in selected) selected - key else selected + key
                        }
                    }
                }
            },
            confirmButton = { TextButton({ save(selected) }) { Text("保存") } },
            dismissButton = { TextButton(dismiss) { Text("取消") } }
        )
    }

    @Composable
    private fun SourceRow(title: String, subtitle: String?, selected: Boolean, toggle: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(selected, null, Modifier.padding(end = 4.dp))
            Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Toolbox(repo: FeedData, dismiss: () -> Unit) {
        var panel by remember { mutableStateOf("个人云盘") }
        var category by remember { mutableStateOf(SavedKind.PHOTO) }
        var query by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf(emptyList<MessageObject>()) }
        var clipboardLinks by remember { mutableStateOf(emptyList<ResourceLink>()) }
        var archived by remember { mutableStateOf(repo.archivedLinks()) }
        var page by remember { mutableIntStateOf(0) }
        var fetchError by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var end by remember { mutableStateOf(false) }

        LaunchedEffect(page, repo) {
            loading = true
            val offset = if (page == 0) 0 else saved.lastOrNull()?.id ?: 0
            val result = withTimeoutOrNull(15_000) { repo.history(selfId, offset, 50) }
            fetchError = result == null
            if (result != null) {
                val next = if (page == 0) result else (saved + result).distinctBy { it.id }
                end = result.size < 50 || next.size == saved.size
                saved = next
            }
            loading = false
        }

        ModalBottomSheet(onDismissRequest = dismiss) {
            LazyColumn(
                Modifier.fillMaxWidth().height(510.dp).navigationBarsPadding(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        for (tab in listOf("个人云盘", "资源链接", "快捷备忘", "下载与缓存")) {
                            FrostPillChip(label = tab, selected = panel == tab, onClick = { panel = tab })
                        }
                    }
                }
                when (panel) {
                    "个人云盘" -> {
                        item {
                            Row(
                                Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SavedKind.entries.forEach { item ->
                                    FrostPillChip(label = item.label, selected = category == item, onClick = { category = item })
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("分类内搜索") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                        }
                        val matching = saved.filter {
                            val fileName = it.document?.let { doc -> FileLoader.getDocumentFileName(doc) }.orEmpty()
                            it.storageKind() == category && (it.feedText().contains(query, true) || fileName.contains(query, true))
                        }
                        if (matching.isEmpty() && !loading) item { Text("当前分类未找到内容。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(matching, key = { it.id }) { message ->
                            val name = message.document?.let { FileLoader.getDocumentFileName(it) }.orEmpty()
                            val desc = name.ifBlank { message.feedText().ifBlank { category.label } }
                            Text(desc, Modifier.fillMaxWidth().clickable { dismiss(); openOriginal(message) },
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({ dismiss(); openOriginal(message) }) { Text("打开") }
                                TextButton({ dismiss(); forward(message) }, enabled = canShare(message)) { Text("转发") }
                                TextButton({ export(message) }, enabled = canShare(message) && category != SavedKind.LINK) { Text("保存到本地") }
                            }
                        }
                    }
                    "资源链接" -> {
                        item {
                            TextButton({
                                val clipboard = parentActivity?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
                                clipboardLinks = FeedLinks.inText(text)
                                if (clipboardLinks.isEmpty()) toast("剪贴板中未找到资源链接")
                            }) { Text("从剪贴板提取") }
                            if (clipboardLinks.isNotEmpty()) TextButton({
                                repo.storeLinks(clipboardLinks.map { if (it.passcode == null) it.url else "${it.url} 提取码：${it.passcode}" })
                                archived = repo.archivedLinks()
                            }) { Text("归档提取结果") }
                        }
                        val links = (clipboardLinks + saved.flatMap(FeedLinks::inMessage) +
                            archived.flatMap { FeedLinks.inText(it) }).distinctBy { it.url }
                        links.groupBy { it.provider }.forEach { (provider, group) ->
                            item { Text(provider, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold) }
                            items(group, key = { it.url }) { link ->
                                Text(link.url, Modifier.fillMaxWidth().clickable { openLink(link) }, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.primary)
                                link.passcode?.let { code ->
                                    TextButton({ copyCode(code) }) { Text("复制提取码：$code") }
                                }
                            }
                        }
                        if (links.isEmpty() && !loading) item { Text("还没有找到链接。", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    "快捷备忘" -> {
                        item {
                            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("备忘或待办") }, maxLines = 5, shape = RoundedCornerShape(14.dp))
                            TextButton({
                                val text = note.trim()
                                SendMessagesHelper.getInstance(currentAccount).sendMessage(
                                    SendMessagesHelper.SendMessageParams.of(text, selfId, null, null, null, false, null, null, null, true, 0, 0, null, false)
                                )
                                note = ""
                                toast("已提交到「已保存消息」")
                            }, enabled = note.isNotBlank() && selfId != 0L) { Text("保存备忘") }
                        }
                    }
                    else -> item {
                        TextButton({
                            dismiss()
                            presentFragment(DialogsActivity(Bundle().apply { putBoolean("frost_open_downloads", true) })
                                .also { it.setCurrentAccount(currentAccount) })
                        }) { Text("打开下载管理") }
                        TextButton({
                            dismiss()
                            presentFragment(CacheControlActivity().also { it.setCurrentAccount(currentAccount) })
                        }) { Text("查看与清理缓存") }
                    }
                }
                if (panel == "个人云盘" || panel == "资源链接") {
                    item {
                        if (loading) Text("正在读取已保存消息…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (fetchError) Text("暂时无法读取已保存消息。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!end && !loading) TextButton({ page++ }) { Text(if (fetchError) "重试" else "加载更多") }
                    }
                }
            }
        }
    }

    @Composable
    private fun MessagePreview(message: MessageObject) {
        val location = remember(message) { message.previewLocation() } ?: return
        AndroidView(
            modifier = Modifier.fillMaxWidth().height(156.dp).clip(RoundedCornerShape(14.dp)),
            factory = { BackupImageView(it) },
            update = { it.setImage(location, "480_260", null as Drawable?, message) }
        )
    }

    private fun canShare(message: MessageObject): Boolean =
        !message.messageOwner.noforwards && message.messageOwner.ttl_period == 0 &&
            (MessageObject.getMedia(message)?.ttl_seconds ?: 0) == 0 &&
            !AccountInstance.getInstance(currentAccount).messagesController.isPeerNoForwards(message.dialogId)

    private fun openOriginal(message: MessageObject) {
        val args = Bundle().apply {
            if (message.dialogId < 0) putLong("chat_id", -message.dialogId) else putLong("user_id", message.dialogId)
            putInt("message_id", message.id)
        }
        if (AccountInstance.getInstance(currentAccount).messagesController.checkCanOpenChat(args, this)) {
            presentFragment(ChatActivity(args).also { it.setCurrentAccount(currentAccount) })
        }
    }

    private fun saveToSelf(message: MessageObject) {
        if (selfId == 0L || !canShare(message)) return
        val result = SendMessagesHelper.getInstance(currentAccount).sendMessage(arrayListOf(message), selfId, false, false, true, 0, 0L)
        toast(if (result == 0) "已提交到「已保存消息」" else "此消息暂时无法收藏")
    }

    private fun forward(message: MessageObject) {
        val context = parentActivity ?: return
        if (!canShare(message)) return
        showDialog(ShareAlert(context, arrayListOf(message), null, message.dialogId < 0, null, false))
    }

    private fun openLink(link: ResourceLink) {
        parentActivity?.let { Browser.openUrl(it, link.url) }
    }

    private fun copyCode(code: String) {
        val manager = parentActivity?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        manager.setPrimaryClip(ClipData.newPlainText("提取码", code))
        toast("已复制提取码")
    }

    private fun export(message: MessageObject) {
        if (!canShare(message)) return
        val document = message.document
        val suggested = document?.let { FileLoader.getDocumentFileName(it) }.orEmpty().ifBlank { "TeleFrost-${message.id}.jpg" }
        exportMessage = message
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = document?.mime_type ?: "image/jpeg"
                putExtra(Intent.EXTRA_TITLE, suggested)
            }, EXPORT_REQUEST)
        } catch (_: android.content.ActivityNotFoundException) {
            exportMessage = null
            toast("系统文件选择器不可用")
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode != EXPORT_REQUEST) return
        val message = exportMessage.also { exportMessage = null } ?: return
        if (resultCode != Activity.RESULT_OK || !canShare(message)) return
        val uri = data?.data ?: return
        val resolver = parentActivity?.contentResolver ?: return
        val loader = AccountInstance.getInstance(currentAccount).fileLoader
        lifecycleScope.launch {
            val existing = withContext(Dispatchers.IO) { loader.getPathToMessage(message.messageOwner) }
            if (!existing.isFile) {
                val document = message.document
                if (document != null) {
                    loader.loadFile(document, message, FileLoader.PRIORITY_NORMAL, 0)
                } else {
                    val photo = MessageObject.getMedia(message)?.photo
                    val size = photo?.let { FileLoader.getClosestPhotoSizeWithSize(it.sizes, 1600) }
                    val location = ImageLocation.getForPhoto(size, photo)
                    if (location != null) loader.loadFile(location, message, "jpg", FileLoader.PRIORITY_NORMAL, 0)
                }
                toast("正在下载文件")
            }
            val written = withContext(Dispatchers.IO) {
                withTimeoutOrNull(120_000) {
                    var file = loader.getPathToMessage(message.messageOwner)
                    while (!file.isFile) {
                        delay(600)
                        file = loader.getPathToMessage(message.messageOwner)
                    }
                    try {
                        resolver.openOutputStream(uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } } != null
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                } == true
            }
            toast(if (written) "文件已保存" else "未能保存文件")
        }
    }

    private fun toast(text: String) {
        parentActivity?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        const val EXPORT_REQUEST = 13828
    }
}
