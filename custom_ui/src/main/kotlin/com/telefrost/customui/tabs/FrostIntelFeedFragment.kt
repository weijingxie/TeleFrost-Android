package com.telefrost.customui.tabs

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.IntelSourceMode
import com.telefrost.customui.discover.CuratedChannelItem
import com.telefrost.customui.discover.CuratedChannelsCard
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.intel.FrostCloudToolboxDrawer
import com.telefrost.customui.intel.IntelChannelOption
import com.telefrost.customui.intel.IntelDealClassifier
import com.telefrost.customui.intel.IntelFeedCategory
import com.telefrost.customui.intel.IntelFeedItem
import com.telefrost.customui.intel.IntelFeedRepository
import com.telefrost.customui.intel.IntelFolderOption
import com.telefrost.customui.intel.NetdiskLinkParser
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.LayoutDensityPolicy
import com.telefrost.customui.skin.rememberFrostAccent
import com.telefrost.customui.ui.FrostTelegramAvatar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.MessageObject
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.CacheControlActivity
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.ShareAlert
import org.telegram.ui.MainTabsActivity
import java.util.Locale
import kotlin.math.abs

/**
 * Tab 2 (情报流): Full Phase D Aggregated Channel Intelligence Feed + Personal Cloud & Toolbox Drawer.
 * - Defaults to all subscribed broadcast channels; top picker switches between All / Cloud Folder / Selected Channels
 * - Reverse-chronological frosted news cards with:
 *   1. Mark Read (+ top "自动隐藏已读" toggle)
 *   2. Save to Saved Messages
 *   3. Forward via native ShareAlert (automatically inherits Phase C No-Quote Forward default!)
 *   4. In-place Translate via Stage 4 TranslationManager
 *   5. Direct tap to jump straight to exact channel message context
 * - Top-right「云盘抽屉」opens FrostCloudToolboxDrawer (5-category Saved Cloud, Netdisk+Code Extractor,
 *   Quick Memo, Downloads Manager & One-Tap Cache Clean).
 */
class FrostIntelFeedFragment : ComposeHostFragment(), MainTabsActivity.TabFragmentDelegate {

    private var scrollToTopRequest by mutableStateOf(0)
    private var showToolboxDrawer by mutableStateOf(false)
    private var showSourcePicker by mutableStateOf(false)

    override fun onParentScrollToTop() {
        scrollToTopRequest++
    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (showToolboxDrawer) {
            if (invoked) showToolboxDrawer = false
            return false
        }
        if (showSourcePicker) {
            if (invoked) showSourcePicker = false
            return false
        }
        return super.onBackPressed(invoked)
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val intelCfg by CustomHookBootstrap.intelFeedConfig.collectAsState()
        val transCfg by CustomHookBootstrap.translationConfig.collectAsState()
        val tabTick by tabAppearTick.collectAsState()

        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFD6E2F0) else Color(0xFF475569)
        val frostAccent = rememberFrostAccent(skin, dark)
        val accent = frostAccent.primary
        val accentTint = frostAccent.foregroundTint
        val cardPad = LayoutDensityPolicy.cardPaddingDp(skin.layout.listDensity).dp
        val itemGap = LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp

        val hazeState = remember { HazeState() }
        val listState = rememberLazyListState()

        var allChannels by remember { mutableStateOf<List<IntelChannelOption>>(emptyList()) }
        var folders by remember { mutableStateOf<List<IntelFolderOption>>(emptyList()) }
        var feedItems by remember { mutableStateOf<List<IntelFeedItem>>(emptyList()) }
        var isRefreshing by remember { mutableStateOf(false) }
        var searchQuery by remember { mutableStateOf("") }
        var activeCategory by remember { mutableStateOf(IntelFeedCategory.ALL) }
        var showWelfareHub by remember { mutableStateOf(false) }

        // Per-card in-place translation state
        val translatedMap = remember { mutableStateMapOf<String, String>() }
        val translatingKeys = remember { mutableStateMapOf<String, Boolean>() }

        fun reloadFeed(fetchNetwork: Boolean) {
            val channels = IntelFeedRepository.listSubscribedChannels(currentAccount)
            val folderList = IntelFeedRepository.listChannelFolders(currentAccount, channels)
            allChannels = channels
            folders = folderList
            val targets = IntelFeedRepository.resolveTargetChannels(intelCfg, channels, folderList)

            // Instant cached seed
            val cached = IntelFeedRepository.loadCachedFeedItems(currentAccount, targets)
            if (cached.isNotEmpty() || feedItems.isEmpty()) {
                feedItems = cached
            }

            if (fetchNetwork && targets.isNotEmpty()) {
                scope.launch {
                    isRefreshing = true
                    val fresh = IntelFeedRepository.fetchFreshFeedItems(currentAccount, targets)
                    if (fresh.isNotEmpty()) {
                        val merged = (fresh + cached)
                            .distinctBy { it.uniqueKey }
                            .sortedByDescending { it.dateSec }
                        feedItems = merged
                    }
                    isRefreshing = false
                }
            }
        }

        LaunchedEffect(scrollToTopRequest) {
            if (scrollToTopRequest > 0) {
                listState.animateScrollToItem(0)
            }
        }

        LaunchedEffect(currentAccount, tabTick, intelCfg.sourceMode, intelCfg.selectedFolderId, intelCfg.selectedChannelIds) {
            reloadFeed(fetchNetwork = true)
        }

        val itemTagsMap = remember(feedItems) {
            feedItems.associate { item ->
                item.uniqueKey to IntelDealClassifier.classify(
                    text = item.bodyText,
                    channelTitle = item.channelTitle,
                    extraUrls = item.entityUrls
                )
            }
        }

        val categoryCounts = remember(feedItems, intelCfg.hideReadItems, intelCfg.readItemKeys, itemTagsMap) {
            val baseTags = feedItems.mapNotNull { item ->
                val locallyRead = intelCfg.isItemRead(item.dialogId, item.messageId)
                if (intelCfg.hideReadItems && locallyRead) null else (itemTagsMap[item.uniqueKey].orEmpty())
            }
            IntelDealClassifier.countByCategory(baseTags)
        }

        val visibleItems = remember(feedItems, intelCfg.hideReadItems, intelCfg.readItemKeys, searchQuery, activeCategory, itemTagsMap) {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            feedItems.filter { item ->
                val locallyRead = intelCfg.isItemRead(item.dialogId, item.messageId)
                val hideOk = !intelCfg.hideReadItems || !locallyRead
                val tags = itemTagsMap[item.uniqueKey].orEmpty()
                val catOk = IntelDealClassifier.matchesFilter(tags, activeCategory)
                val qOk = q.isEmpty() ||
                    item.channelTitle.lowercase(Locale.ROOT).contains(q) ||
                    item.bodyText.lowercase(Locale.ROOT).contains(q) ||
                    item.mediaBadge?.lowercase(Locale.ROOT)?.contains(q) == true ||
                    tags.any { it.labelZh.lowercase(Locale.ROOT).contains(q) }
                hideOk && catOk && qOk
            }
        }

        val activeTargetChannels = remember(allChannels, folders, intelCfg) {
            IntelFeedRepository.resolveTargetChannels(intelCfg, allChannels, folders)
        }
        val sourceSummary = remember(intelCfg, activeTargetChannels, folders) {
            when (intelCfg.sourceMode) {
                IntelSourceMode.ALL_CHANNELS -> "全部 ${activeTargetChannels.size} 个频道"
                IntelSourceMode.FOLDER -> {
                    val fName = folders.firstOrNull { it.folderId == intelCfg.selectedFolderId }?.name ?: "云端文件夹"
                    "文件夹：$fName (${activeTargetChannels.size})"
                }
                IntelSourceMode.SELECTED_CHANNELS -> "自选 ${activeTargetChannels.size} 个频道"
            }
        }

        fun openShareAlert(msgObj: MessageObject) {
            val act = getParentActivity() ?: return
            runCatching {
                val alert = ShareAlert.createShareAlert(
                    act,
                    msgObj,
                    null,
                    msgObj.isFromChannel,
                    null,
                    false
                )
                showDialog(alert)
            }.onFailure {
                Toast.makeText(context, "打开转发弹窗失败：${it.message}", Toast.LENGTH_SHORT).show()
            }
        }

        fun openChannelMessage(channelId: Long, messageId: Int) {
            val args = Bundle().apply {
                putLong("chat_id", channelId)
                if (messageId > 0) putInt("message_id", messageId)
            }
            presentFragment(ChatActivity(args))
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(itemGap)
            ) {
                // Header Row
                item(key = "intel_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "情报流",
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Text(
                                text = "$sourceSummary · ${if (isRefreshing) "正在拉取最新资讯..." else "${visibleItems.size} 条资讯"}",
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                        // Data source selector button
                        IconButton(onClick = { showSourcePicker = true }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "切换频道源",
                                tint = primaryText,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                        // Refresh button
                        IconButton(onClick = { reloadFeed(fetchNetwork = true) }, modifier = Modifier.size(36.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "刷新情报流",
                                tint = if (isRefreshing) accent else primaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        // Top-right Personal Cloud & Toolbox Drawer button
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(15.dp))
                                .background(accent.copy(alpha = if (dark) 0.34f else 0.18f))
                                .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(15.dp))
                                .clickable { showToolboxDrawer = true }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CloudQueue,
                                contentDescription = "个人云盘与工具箱",
                                tint = accentTint,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "云盘工具箱",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                    }
                }

                // Filter & Search Control Bar
                item(key = "intel_controls") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (dark) Color(0x360A1220) else Color(0x20FFFFFF))
                                .border(
                                    1.dp,
                                    if (dark) Color(0x28FFFFFF) else Color(0x220F172A),
                                    RoundedCornerShape(13.dp)
                                )
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(text = "筛选频道或关键词...", fontSize = 12.5.sp, color = secondaryText.copy(alpha = 0.72f))
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = primaryText, fontSize = 12.5.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // Auto-hide read toggle pill
                        val hideActive = intelCfg.hideReadItems
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    if (hideActive) accent.copy(alpha = if (dark) 0.40f else 0.22f)
                                    else if (dark) Color(0x360A1220) else Color(0x160F172A)
                                )
                                .border(
                                    1.dp,
                                    if (hideActive) accent else Color(0x26FFFFFF),
                                    RoundedCornerShape(13.dp)
                                )
                                .clickable {
                                    scope.launch {
                                        CustomHookBootstrap.requireRepository().updateIntelFeedConfig {
                                            it.copy(hideReadItems = !it.hideReadItems)
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = if (hideActive) "已隐藏已读" else "隐藏已读",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                        }

                        // Mark all visible read button
                        if (visibleItems.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    val pairs = visibleItems.map { it.dialogId to it.messageId }
                                    scope.launch {
                                        CustomHookBootstrap.requireRepository().updateIntelFeedConfig {
                                            it.markItemsRead(pairs)
                                        }
                                    }
                                    // Sync latest message per channel to Telegram server
                                    visibleItems.groupBy { it.dialogId }.values.forEach { list ->
                                        list.maxByOrNull { it.messageId }?.let { latest ->
                                            IntelFeedRepository.markIntelItemReadOnServer(currentAccount, latest)
                                        }
                                    }
                                    Toast.makeText(context, "已将当前 ${visibleItems.size} 条标记为已读", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DoneAll,
                                    contentDescription = "全部标为已读",
                                    tint = secondaryText,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                }

                // Category Filter Capsules (全部 / 羊毛 / 白嫖 / 抽奖 / AI 情报 / 好价)
                item(key = "intel_category_pills") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (cat in IntelFeedCategory.entries) {
                            val selected = cat == activeCategory
                            val count = categoryCounts[cat] ?: 0
                            val pillColor = if (cat == IntelFeedCategory.ALL) accent else Color(cat.badgeColorHex)
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            selected -> pillColor.copy(alpha = if (dark) 0.44f else 0.22f)
                                            dark -> Color(0x28FFFFFF)
                                            else -> Color(0x140F172A)
                                        }
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) pillColor.copy(alpha = 0.85f) else Color(0x22FFFFFF),
                                        shape = CircleShape
                                    )
                                    .clickable { activeCategory = cat }
                                    .padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (count > 0 && cat != IntelFeedCategory.ALL) {
                                        "${cat.labelZh} $count"
                                    } else {
                                        cat.labelZh
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected && !dark) pillColor else primaryText
                                )
                            }
                        }
                    }
                }

                // Collapsible 羊毛 / 白嫖 / 福利抽奖 Quick Hub
                item(key = "intel_welfare_hub") {
                    WelfareLotteryQuickCard(
                        expanded = showWelfareHub || (activeCategory in listOf(IntelFeedCategory.WOOL, IntelFeedCategory.FREEBIE, IntelFeedCategory.GIVEAWAY) && visibleItems.isEmpty()),
                        hazeState = hazeState,
                        dark = dark,
                        accentTint = accentTint,
                        accentSelectedBg = frostAccent.selectedBg,
                        accentBorder = frostAccent.borderTint,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onToggleExpand = { showWelfareHub = !showWelfareHub },
                        onOpenChannel = { username ->
                            runCatching {
                                AccountInstance.getInstance(currentAccount).messagesController
                                    .openByUserName(username, this@FrostIntelFeedFragment, 0)
                            }.onFailure {
                                runCatching { Browser.openUrl(context, "https://t.me/$username") }
                            }
                        },
                        onQuickSearchDiscover = { kw ->
                            CustomHookBootstrap.dispatchDiscoverSearch(kw)
                        }
                    )
                }

                // Empty State
                if (visibleItems.isEmpty()) {
                    item(key = "intel_empty") {
                        FrostGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            hazeState = hazeState,
                            darkTheme = dark
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RssFeed,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(34.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = when {
                                        isRefreshing -> "正在并发拉取已订阅频道的最新动态..."
                                        allChannels.isEmpty() -> "暂未订阅任何广播频道"
                                        intelCfg.hideReadItems -> "当前所选频道情报已全部阅读完毕"
                                        else -> "暂无匹配的情报卡片"
                                    },
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (allChannels.isEmpty()) {
                                        "点击下方精选频道预览并加入，或前往 Tab 3「发现」全网搜群，此处将自动聚合成信息流"
                                    } else {
                                        "可点右上角筛选数据源、关闭「隐藏已读」或刷新最新动态"
                                    },
                                    fontSize = 12.sp,
                                    color = secondaryText
                                )
                            }
                        }
                    }
                    if (allChannels.isEmpty()) {
                        item(key = "intel_empty_curated_channels") {
                            CuratedChannelsCard(
                                title = "精选频道推荐（点击预览并加入）",
                                subtitle = "AI 情报 · 账号比价 · 论坛白嫖与羊毛抽奖，订阅后返回刷新即可聚合",
                                collapsible = false,
                                initiallyExpanded = true,
                                hazeState = hazeState,
                                darkTheme = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                onOpenChannel = { ch: CuratedChannelItem ->
                                    runCatching {
                                        AccountInstance.getInstance(currentAccount).messagesController
                                            .openByUserName(ch.username, this@FrostIntelFeedFragment, 0)
                                    }.onFailure {
                                        runCatching { Browser.openUrl(context, "https://t.me/${ch.username}") }
                                    }
                                }
                            )
                        }
                    }
                } else {
                    items(visibleItems, key = { it.uniqueKey }) { item ->
                        val isRead = intelCfg.isItemRead(item.dialogId, item.messageId)
                        val translatedText = translatedMap[item.uniqueKey]
                        val isTranslating = translatingKeys[item.uniqueKey] == true

                        IntelFeedCard(
                            account = currentAccount,
                            item = item,
                            tags = itemTagsMap[item.uniqueKey].orEmpty(),
                            isRead = isRead,
                            translatedText = translatedText,
                            isTranslating = isTranslating,
                            cardPad = cardPad,
                            hazeState = hazeState,
                            dark = dark,
                            accent = accent,
                            accentTint = accentTint,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onOpenContext = { openChannelMessage(item.channelId, item.messageId) },
                            onMarkRead = {
                                scope.launch {
                                    CustomHookBootstrap.requireRepository().updateIntelFeedConfig {
                                        it.markItemRead(item.dialogId, item.messageId)
                                    }
                                }
                                IntelFeedRepository.markIntelItemReadOnServer(currentAccount, item)
                            },
                            onSaveToCloud = {
                                val ok = IntelFeedRepository.saveMessageToSavedMessages(currentAccount, item.messageObject)
                                Toast.makeText(
                                    context,
                                    if (ok) "已收藏至「已保存消息」" else "收藏失败",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            onForward = { openShareAlert(item.messageObject) },
                            onTranslateToggle = {
                                if (translatedText != null) {
                                    translatedMap.remove(item.uniqueKey)
                                } else if (!isTranslating && item.bodyText.isNotBlank()) {
                                    val mgr = CustomHookBootstrap.getTranslationController()?.getManager()
                                    if (mgr != null) {
                                        translatingKeys[item.uniqueKey] = true
                                        scope.launch {
                                            val res = mgr.translate(
                                                sourceText = item.bodyText,
                                                config = transCfg,
                                                account = currentAccount
                                            )
                                            translatingKeys.remove(item.uniqueKey)
                                            res.onSuccess {
                                                translatedMap[item.uniqueKey] = it.translatedText
                                            }.onFailure { err ->
                                                Toast.makeText(
                                                    context,
                                                    "翻译失败：${err.message ?: "请检查网络"}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                }
                            },
                            onCopyNetdisk = { link ->
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val payload = if (!link.extractCode.isNullOrBlank()) {
                                    "${link.url}\n提取码：${link.extractCode}"
                                } else {
                                    link.url
                                }
                                cm?.setPrimaryClip(ClipData.newPlainText("网盘资源", payload))
                                Toast.makeText(
                                    context,
                                    if (!link.extractCode.isNullOrBlank()) "已复制${link.provider.shortTag}链接与提取码 ${link.extractCode}"
                                    else "已复制${link.provider.shortTag}链接",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }

            // Data Source Selector Sheet Overlay
            if (showSourcePicker) {
                IntelSourcePickerOverlay(
                    currentMode = intelCfg.sourceMode,
                    selectedFolderId = intelCfg.selectedFolderId,
                    selectedChannelIds = intelCfg.selectedChannelIds,
                    allChannels = allChannels,
                    folders = folders,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onSelectAll = {
                        scope.launch {
                            CustomHookBootstrap.requireRepository().updateIntelFeedConfig {
                                it.copy(sourceMode = IntelSourceMode.ALL_CHANNELS, selectedFolderId = null)
                            }
                        }
                        showSourcePicker = false
                    },
                    onSelectFolder = { folderId ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository().updateIntelFeedConfig {
                                it.copy(sourceMode = IntelSourceMode.FOLDER, selectedFolderId = folderId)
                            }
                        }
                        showSourcePicker = false
                    },
                    onToggleChannel = { dialogId ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository().updateIntelFeedConfig { cur ->
                                val nextSet = if (cur.sourceMode == IntelSourceMode.SELECTED_CHANNELS) {
                                    cur.selectedChannelIds.toMutableSet()
                                } else {
                                    mutableSetOf()
                                }
                                if (!nextSet.add(dialogId)) nextSet.remove(dialogId)
                                cur.copy(
                                    sourceMode = if (nextSet.isEmpty()) IntelSourceMode.ALL_CHANNELS else IntelSourceMode.SELECTED_CHANNELS,
                                    selectedChannelIds = nextSet
                                )
                            }
                        }
                    },
                    onDismiss = { showSourcePicker = false }
                )
            }

            // Top-Right Personal Cloud & Toolbox Drawer Overlay
            if (showToolboxDrawer) {
                FrostCloudToolboxDrawer(
                    currentAccount = currentAccount,
                    activity = getParentActivity(),
                    intelItems = feedItems,
                    dark = dark,
                    accent = accent,
                    onDismiss = { showToolboxDrawer = false },
                    onOpenSavedMessages = { msgId ->
                        showToolboxDrawer = false
                        val selfId = UserConfig.getInstance(currentAccount).clientUserId
                        if (selfId != 0L) {
                            val args = Bundle().apply {
                                putLong("user_id", selfId)
                                if (msgId != null && msgId > 0) putInt("message_id", msgId)
                            }
                            presentFragment(ChatActivity(args))
                        }
                    },
                    onForwardMessage = { msgObj ->
                        openShareAlert(msgObj)
                    },
                    onOpenOfficialCacheControl = {
                        showToolboxDrawer = false
                        presentFragment(CacheControlActivity())
                    }
                )
            }
        }
    }
}

@Composable
private fun IntelFeedCard(
    account: Int,
    item: IntelFeedItem,
    tags: List<IntelFeedCategory>,
    isRead: Boolean,
    translatedText: String?,
    isTranslating: Boolean,
    cardPad: androidx.compose.ui.unit.Dp,
    hazeState: HazeState,
    dark: Boolean,
    accent: Color,
    accentTint: Color,
    primaryText: Color,
    secondaryText: Color,
    onOpenContext: () -> Unit,
    onMarkRead: () -> Unit,
    onSaveToCloud: () -> Unit,
    onForward: () -> Unit,
    onTranslateToggle: () -> Unit,
    onCopyNetdisk: (com.telefrost.customui.intel.ExtractedNetdiskLink) -> Unit
) {
    FrostGlassCard(
        modifier = Modifier.fillMaxWidth(),
        hazeState = hazeState,
        darkTheme = dark
    ) {
        Column(modifier = Modifier.padding(cardPad)) {
            // Channel Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenContext),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FrostTelegramAvatar(
                    account = account,
                    entityId = item.channelId,
                    isUser = false,
                    fallbackTitle = item.channelTitle,
                    size = 34.dp
                )
                Spacer(modifier = Modifier.width(9.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.channelTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isRead) primaryText.copy(alpha = 0.72f) else primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = NetdiskLinkParser.formatRelativeTimeZh(item.dateSec),
                        fontSize = 11.sp,
                        color = secondaryText
                    )
                }
                if (!isRead && item.hasUnread) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                }
            }

            // Clickable Post Body -> jump to exact channel message
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clickable(onClick = onOpenContext)
            ) {
                if (tags.isNotEmpty() || !item.mediaBadge.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (tag in tags.take(3)) {
                            val badgeColor = Color(tag.badgeColorHex)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(badgeColor.copy(alpha = if (dark) 0.85f else 0.90f))
                                    .padding(horizontal = 7.dp, vertical = 2.5.dp)
                            ) {
                                Text(
                                    text = tag.labelZh,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                            }
                        }
                        if (!item.mediaBadge.isNullOrBlank()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = if (dark) 0.24f else 0.14f))
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.mediaBadge,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = accentTint,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (item.bodyText.isNotBlank()) {
                    Text(
                        text = item.bodyText,
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = if (isRead) primaryText.copy(alpha = 0.76f) else primaryText,
                        maxLines = 6,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Inline Netdisk Quick-Copy Pill if detected
            val firstNetdisk = item.netdiskLinks.firstOrNull()
            if (firstNetdisk != null) {
                Spacer(modifier = Modifier.height(7.dp))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .background(Color(0x2822C55E))
                        .clickable { onCopyNetdisk(firstNetdisk) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (!firstNetdisk.extractCode.isNullOrBlank()) {
                            "${firstNetdisk.provider.shortTag}资源 · 提取码 ${firstNetdisk.extractCode}（点击复制）"
                        } else {
                            "${firstNetdisk.provider.shortTag}资源链接（点击复制）"
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (dark) Color(0xFF86EFAC) else Color(0xFF15803D)
                    )
                }
            }

            // Inline Translation Box
            if (isTranslating || !translatedText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(11.dp))
                        .background(accent.copy(alpha = if (dark) 0.18f else 0.10f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (isTranslating) "正在翻译..." else "中文译文",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentTint
                    )
                    if (!translatedText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = translatedText,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = primaryText
                        )
                    }
                }
            }

            // 5-Action Footer Bar
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FeedActionBtn(
                    icon = Icons.Rounded.Check,
                    label = if (isRead) "已读" else "标已读",
                    highlighted = isRead,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = onMarkRead
                )
                FeedActionBtn(
                    icon = Icons.Rounded.BookmarkBorder,
                    label = "收藏",
                    highlighted = false,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = onSaveToCloud
                )
                FeedActionBtn(
                    icon = Icons.AutoMirrored.Rounded.Forward,
                    label = "转发",
                    highlighted = false,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = onForward
                )
                FeedActionBtn(
                    icon = Icons.Rounded.Translate,
                    label = if (translatedText != null) "收起" else "译",
                    highlighted = translatedText != null,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = onTranslateToggle
                )
                FeedActionBtn(
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                    label = "原文",
                    highlighted = false,
                    dark = dark,
                    accent = accent,
                    primaryText = primaryText,
                    secondaryText = secondaryText,
                    onClick = onOpenContext
                )
            }
        }
    }
}

@Composable
private fun FeedActionBtn(
    icon: ImageVector,
    label: String,
    highlighted: Boolean,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val tint = if (highlighted) frostFeedActionAccentTint(accent, dark) else secondaryText
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (highlighted) accent.copy(alpha = if (dark) 0.24f else 0.14f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(3.dp))
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (highlighted) FontWeight.Bold else FontWeight.Medium,
            color = if (highlighted) primaryText else secondaryText
        )
    }
}

@Composable
private fun IntelSourcePickerOverlay(
    currentMode: IntelSourceMode,
    selectedFolderId: Int?,
    selectedChannelIds: Set<Long>,
    allChannels: List<IntelChannelOption>,
    folders: List<IntelFolderOption>,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onSelectAll: () -> Unit,
    onSelectFolder: (Int) -> Unit,
    onToggleChannel: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetBg = if (dark) Color(0xF20C1524) else Color(0xF7FFFFFF)
    val rowBg = if (dark) Color(0x1CFFFFFF) else Color(0x0E0F172A)

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x88040810))
                .clickable(onClick = onDismiss)
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(sheetBg)
                .border(
                    1.dp,
                    if (dark) Color(0x30FFFFFF) else Color(0x1E0F172A),
                    RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
                )
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "选择情报流数据源",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "关闭", tint = primaryText)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Mode 1: All Subscribed Channels
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (currentMode == IntelSourceMode.ALL_CHANNELS) accent.copy(alpha = 0.28f) else rowBg)
                    .clickable(onClick = onSelectAll)
                    .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "全部已订阅频道（默认 · ${allChannels.size} 个）",
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryText,
                    modifier = Modifier.weight(1f)
                )
                if (currentMode == IntelSourceMode.ALL_CHANNELS) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                }
            }

            if (folders.isNotEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "按官方云端文件夹", fontSize = 12.sp, color = secondaryText)
                Spacer(modifier = Modifier.height(5.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (folder in folders) {
                        val isSel = currentMode == IntelSourceMode.FOLDER && selectedFolderId == folder.folderId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (isSel) accent.copy(alpha = 0.28f) else rowBg)
                                .clickable { onSelectFolder(folder.folderId) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${folder.name}（${folder.channelIds.size} 个频道）",
                                fontSize = 13.sp,
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            if (isSel) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text(text = "或自由勾选指定频道（支持多选）", fontSize = 12.sp, color = secondaryText)
            Spacer(modifier = Modifier.height(5.dp))
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(allChannels, key = { it.dialogId }) { ch ->
                    val checked = currentMode == IntelSourceMode.SELECTED_CHANNELS && ch.dialogId in selectedChannelIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(rowBg)
                            .clickable { onToggleChannel(ch.dialogId) }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { onToggleChannel(ch.dialogId) })
                        Text(
                            text = ch.title,
                            fontSize = 13.sp,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WelfareLotteryQuickCard(
    expanded: Boolean,
    hazeState: HazeState,
    dark: Boolean,
    accentTint: Color,
    accentSelectedBg: Color,
    accentBorder: Color,
    primaryText: Color,
    secondaryText: Color,
    onToggleExpand: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onQuickSearchDiscover: (String) -> Unit
) {
    val quickChannels = remember {
        listOf(
            Triple("baipiaotg", "白嫖线报聚合", Color(0xFF10B981)),
            Triple("linux_do_channel", "LINUX DO 福利", Color(0xFF0284C7)),
            Triple("nodeseekg", "NodeSeek 线报", Color(0xFF8B5CF6)),
            Triple("nodeseekc", "NodeSeek 好价", Color(0xFFF97316)),
            Triple("hezu2", "合租比价导航", Color(0xFF6366F1)),
            Triple("MyLuckyStar8_Bot", "幸运星抽奖", Color(0xFFEC4899))
        )
    }
    val hotKeywords = remember {
        listOf("羊毛", "白嫖", "福利抽奖", "免费额度", "限免", "兑换码", "ChatGPT 拼车", "Muse AI")
    }

    FrostGlassCard(
        modifier = Modifier.fillMaxWidth(),
        hazeState = hazeState,
        darkTheme = dark
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.CardGiftcard,
                    contentDescription = null,
                    tint = Color(0xFFF472B6),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(7.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "羊毛 · 白嫖 · 福利抽奖快捷入口",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = "一键直达高活跃线报/抽奖助手，或带词跳转搜群全网抓最新",
                        fontSize = 11.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "收起" else "展开",
                    tint = secondaryText,
                    modifier = Modifier.size(20.dp)
                )
            }

            if (expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    for ((username, label, color) in quickChannels) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(color.copy(alpha = if (dark) 0.28f else 0.14f))
                                .border(1.dp, color.copy(alpha = 0.58f), RoundedCornerShape(10.dp))
                                .clickable { onOpenChannel(username) }
                                .padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dark) Color.White else color
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = if (dark) Color.White.copy(alpha = 0.85f) else color,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = "搜群直达：", fontSize = 11.sp, color = secondaryText)
                    for (kw in hotKeywords) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accentSelectedBg)
                                .border(1.dp, accentBorder.copy(alpha = 0.4f), CircleShape)
                                .clickable { onQuickSearchDiscover(kw) }
                                .padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = accentTint,
                                modifier = Modifier.size(11.5.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(text = kw, fontSize = 11.sp, color = primaryText)
                        }
                    }
                }
            }
        }
    }
}

private fun frostFeedActionAccentTint(accent: Color, dark: Boolean): Color {
    val hex = String.format(
        "#%06X",
        0xFFFFFF and android.graphics.Color.argb(
            255,
            (accent.red * 255).toInt(),
            (accent.green * 255).toInt(),
            (accent.blue * 255).toInt()
        )
    )
    return com.telefrost.customui.skin.FrostAccentPalette.resolveInts(hex, dark).foregroundTint
}
