package com.telefrost.customui.tabs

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SortByAlpha
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.DirectorySortMode
import com.telefrost.customui.config.DiscoverSearchConfig
import com.telefrost.customui.config.SearchBotProfile
import com.telefrost.customui.discover.BotSearchOutcome
import com.telefrost.customui.discover.ChinesePinyinSorter
import com.telefrost.customui.discover.CuratedChannelItem
import com.telefrost.customui.discover.CuratedChannelsCard
import com.telefrost.customui.discover.DirectoryCategory
import com.telefrost.customui.discover.DirectoryEntry
import com.telefrost.customui.discover.DirectorySnapshot
import com.telefrost.customui.discover.FrostDirectoryRepository
import com.telefrost.customui.discover.FrostSearchBotEngine
import com.telefrost.customui.discover.FrostSearchBotManagerModal
import com.telefrost.customui.discover.ParsedBotSearchPage
import com.telefrost.customui.discover.ParsedSearchItem
import com.telefrost.customui.discover.SearchResultType
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.LayoutDensityPolicy
import com.telefrost.customui.skin.rememberFrostAccent
import com.telefrost.customui.ui.FrostTelegramAvatar
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.telegram.messenger.AccountInstance
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.MainTabsActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ActiveBotSearchState(
    val query: String = "",
    val botUsername: String = "",
    val botUserId: Long = 0L,
    val isLoading: Boolean = false,
    val isPaginating: Boolean = false,
    val items: List<ParsedSearchItem> = emptyList(),
    val latestPage: ParsedBotSearchPage? = null,
    val latestFingerprint: String? = null,
    val totalFilteredAds: Int = 0,
    val errorMessage: String? = null,
    val rawNotice: String? = null,
    val visible: Boolean = false
)

/**
 * Tab 3 (发现与目录): Full Phase E implementation.
 * - Top native Search-Bot engine: editable multi-@bot selector, silent auto-mute + Tab 1
 *   zero-pollution hiding, ad-scrubbed native result cards, and silent Inline Callback pagination
 *   / category filtering (strictly 1 request per user tap).
 * - Bottom full categorized directory: Contacts / Groups / Channels / Bots with instant local
 *   filter and switchable Chinese Pinyin A-Z (with quick jump bar) vs Activity sorting.
 */
class FrostDirectoryDiscoverFragment : ComposeHostFragment(), MainTabsActivity.TabFragmentDelegate {

    private var scrollToTopRequest by mutableIntStateOf(0)
    private var showBotManagerModal by mutableStateOf(false)

    override fun onParentScrollToTop() {
        scrollToTopRequest++
    }

    override fun onBackPressed(invoked: Boolean): Boolean {
        if (showBotManagerModal) {
            if (invoked) showBotManagerModal = false
            return false
        }
        return super.onBackPressed(invoked)
    }

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val keyboard = LocalSoftwareKeyboardController.current
        val scope = rememberCoroutineScope()

        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val searchCfg by CustomHookBootstrap.discoverSearchConfig.collectAsState()
        val tabTick by tabAppearTick.collectAsState()

        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFD6E2F0) else Color(0xFF475569)
        val frostAccent = rememberFrostAccent(skin, dark)
        val accent = frostAccent.primary
        val accentTint = frostAccent.foregroundTint
        val pendingQuery by CustomHookBootstrap.pendingDiscoverQuery.collectAsState()
        val cardPad = LayoutDensityPolicy.cardPaddingDp(skin.layout.listDensity).dp
        val itemGap = LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp

        val hazeState = remember { HazeState() }
        val listState = rememberLazyListState()

        var searchInput by remember { mutableStateOf("") }
        var searchState by remember { mutableStateOf(ActiveBotSearchState()) }

        var selectedCategory by remember { mutableStateOf(DirectoryCategory.CONTACTS) }
        var directoryFilter by remember { mutableStateOf("") }
        var directorySnapshot by remember { mutableStateOf(DirectorySnapshot()) }

        val activeBot = remember(searchCfg) { searchCfg.activeBot() }

        LaunchedEffect(scrollToTopRequest) {
            if (scrollToTopRequest > 0) {
                listState.animateScrollToItem(0)
            }
        }

        LaunchedEffect(currentAccount, tabTick, searchCfg.bots) {
            directorySnapshot = withContext(Dispatchers.Default) {
                FrostDirectoryRepository.loadSnapshot(currentAccount, searchCfg)
            }
        }

        fun openOriginalBotChat(profile: SearchBotProfile) {
            scope.launch {
                val uid = if (profile.resolvedUserId > 0L) {
                    profile.resolvedUserId
                } else {
                    FrostSearchBotEngine.resolveBotUserId(
                        account = currentAccount,
                        rawUsername = profile.username,
                        autoMute = searchCfg.autoMuteManagedBots
                    ).first
                }
                if (uid > 0L) {
                    val args = Bundle().apply { putLong("user_id", uid) }
                    presentFragment(ChatActivity(args))
                } else {
                    runCatching {
                        AccountInstance.getInstance(currentAccount).messagesController
                            .openByUserName(profile.username, this@FrostDirectoryDiscoverFragment, 0)
                    }.onFailure {
                        Toast.makeText(context, "无法打开 @${profile.username}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        fun openBotChatByIdOrName(botUserId: Long, botUsername: String) {
            if (botUserId > 0L) {
                val args = Bundle().apply { putLong("user_id", botUserId) }
                presentFragment(ChatActivity(args))
            } else {
                openOriginalBotChat(SearchBotProfile(botUsername, "@$botUsername"))
            }
        }

        fun runBotSearch(queryOverride: String? = null, botOverride: SearchBotProfile? = null) {
            val q = (queryOverride ?: searchInput).trim()
            if (q.isEmpty()) {
                Toast.makeText(context, "请输入要搜索的群组/频道关键词", Toast.LENGTH_SHORT).show()
                return
            }
            val bot = botOverride ?: activeBot
            keyboard?.hide()
            searchState = ActiveBotSearchState(
                query = q,
                botUsername = bot.username,
                botUserId = bot.resolvedUserId,
                isLoading = true,
                visible = true
            )
            scope.launch {
                val outcome = FrostSearchBotEngine.search(
                    account = currentAccount,
                    botUsername = bot.username,
                    query = q,
                    config = searchCfg
                )
                searchState = when (outcome) {
                    is BotSearchOutcome.Success -> ActiveBotSearchState(
                        query = q,
                        botUsername = outcome.botUsername,
                        botUserId = outcome.botUserId,
                        isLoading = false,
                        items = outcome.page.items,
                        latestPage = outcome.page,
                        latestFingerprint = FrostSearchBotEngine.fingerprint(outcome.page),
                        totalFilteredAds = outcome.page.filteredAdCount,
                        rawNotice = outcome.rawNotice,
                        visible = true
                    )
                    is BotSearchOutcome.Failure -> ActiveBotSearchState(
                        query = q,
                        botUsername = outcome.botUsername,
                        botUserId = outcome.botUserId,
                        isLoading = false,
                        errorMessage = outcome.reason,
                        rawNotice = outcome.rawNotice,
                        visible = true
                    )
                }
            }
        }

        fun runPaginationOrFilter(callbackData: ByteArray, appendItems: Boolean) {
            val cur = searchState
            val latest = cur.latestPage ?: return
            if (cur.isLoading || cur.isPaginating) return
            searchState = cur.copy(isPaginating = true, errorMessage = null)
            scope.launch {
                val outcome = FrostSearchBotEngine.triggerCallback(
                    account = currentAccount,
                    botUsername = cur.botUsername,
                    botUserId = cur.botUserId,
                    messageId = latest.sourceMessageId,
                    callbackData = callbackData,
                    previousReplyFingerprint = cur.latestFingerprint,
                    config = searchCfg
                )
                searchState = when (outcome) {
                    is BotSearchOutcome.Success -> {
                        val mergedItems = if (appendItems) {
                            val seen = LinkedHashSet<String>(cur.items.size + outcome.page.items.size)
                            val out = ArrayList<ParsedSearchItem>(cur.items.size + outcome.page.items.size)
                            for (it in cur.items) {
                                if (seen.add(it.url.lowercase())) out.add(it)
                            }
                            for (it in outcome.page.items) {
                                if (seen.add(it.url.lowercase())) out.add(it)
                            }
                            out
                        } else {
                            outcome.page.items
                        }
                        cur.copy(
                            isPaginating = false,
                            items = mergedItems,
                            latestPage = outcome.page,
                            latestFingerprint = FrostSearchBotEngine.fingerprint(outcome.page),
                            totalFilteredAds = if (appendItems) {
                                cur.totalFilteredAds + outcome.page.filteredAdCount
                            } else {
                                outcome.page.filteredAdCount
                            },
                            rawNotice = outcome.rawNotice,
                            errorMessage = null
                        )
                    }
                    is BotSearchOutcome.Failure -> {
                        Toast.makeText(context, outcome.reason, Toast.LENGTH_SHORT).show()
                        cur.copy(isPaginating = false)
                    }
                }
            }
        }

        LaunchedEffect(pendingQuery) {
            val q = pendingQuery
            if (!q.isNullOrBlank()) {
                CustomHookBootstrap.consumePendingDiscoverQuery()
                searchInput = q
                runBotSearch(queryOverride = q)
            }
        }

        // Compute filtered & sorted directory entries
        val rawDirectoryList = directorySnapshot.listFor(selectedCategory)
        val filteredDirectory = remember(rawDirectoryList, directoryFilter) {
            val q = directoryFilter.trim().lowercase()
            if (q.isEmpty()) {
                rawDirectoryList
            } else {
                rawDirectoryList.filter { entry ->
                    entry.title.lowercase().contains(q) ||
                        (entry.username?.lowercase()?.contains(q) == true) ||
                        ChinesePinyinSorter.initialLetter(entry.title).lowercaseChar().toString() == q
                }
            }
        }

        val pinyinSections = remember(filteredDirectory, searchCfg.directorySortMode) {
            if (searchCfg.directorySortMode == DirectorySortMode.PINYIN_ALPHA) {
                ChinesePinyinSorter.groupByPinyinInitial(filteredDirectory) { it.title }
            } else {
                emptyList()
            }
        }

        val activitySorted = remember(filteredDirectory, searchCfg.directorySortMode) {
            if (searchCfg.directorySortMode == DirectorySortMode.ACTIVITY) {
                ChinesePinyinSorter.sortByActivity(
                    items = filteredDirectory,
                    lastActivitySecSelector = { it.lastActivitySec },
                    unreadCountSelector = { it.unreadCount },
                    nameSelector = { it.title }
                )
            } else {
                emptyList()
            }
        }

        // Precompute LazyColumn anchor indices for Pinyin quick-jump bar
        val fixedItemsBeforeDirectory = remember(searchState.visible) {
            // header(1) + search_engine_card(1) + optional search_results_card(0/1) + curated_card(1) + dir_header_card(1)
            if (searchState.visible) 5 else 4
        }
        val letterToIndex = remember(pinyinSections, fixedItemsBeforeDirectory) {
            val map = LinkedHashMap<Char, Int>()
            var idx = fixedItemsBeforeDirectory
            for ((letter, entries) in pinyinSections) {
                map[letter] = idx
                idx += 1 + entries.size
            }
            map
        }

        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(hazeState)
                    .statusBarsPadding()
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(itemGap)
            ) {
                // 1. Page Header
                item(key = "discover_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "发现与目录",
                                fontSize = 25.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Text(
                                text = "原生搜群代理 @${activeBot.username} · 静音无污染",
                                fontSize = 11.5.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(accent.copy(alpha = if (dark) 0.28f else 0.16f))
                                .border(
                                    1.dp,
                                    accent.copy(alpha = if (dark) 0.55f else 0.3f),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { showBotManagerModal = true }
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "管理 Bot",
                                    tint = accentTint,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "管理 Bot",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (dark) Color.White else accent
                                )
                            }
                        }
                    }
                }

                // 2. Native Search-Bot Engine Box + Bot Switcher Chips
                item(key = "search_bot_engine_card") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        darkTheme = dark
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(cardPad),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Search input row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (dark) Color(0x660F172A) else Color(0x140F172A))
                                    .border(
                                        1.dp,
                                        if (dark) Color(0x33FFFFFF) else Color(0x1F0F172A),
                                        RoundedCornerShape(13.dp)
                                    )
                                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(19.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(modifier = Modifier.weight(1f)) {
                                    if (searchInput.isEmpty()) {
                                        Text(
                                            text = "全网搜群 / 搜频道 / 搜资源...",
                                            fontSize = 13.5.sp,
                                            color = secondaryText.copy(alpha = 0.78f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    BasicTextField(
                                        value = searchInput,
                                        onValueChange = { searchInput = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = primaryText, fontSize = 14.sp),
                                        cursorBrush = SolidColor(accent),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                        keyboardActions = KeyboardActions(onSearch = { runBotSearch() }),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                if (searchInput.isNotEmpty()) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "清除",
                                        tint = secondaryText,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable { searchInput = "" }
                                            .padding(4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(accent.copy(alpha = if (dark) 0.72f else 0.9f))
                                        .clickable(enabled = !searchState.isLoading) { runBotSearch() }
                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (searchState.isLoading) "搜索中" else "搜索",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }

                            // Quick @bot Switcher Row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                for (bot in searchCfg.bots) {
                                    val selected = bot.username.equals(activeBot.username, ignoreCase = true)
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(
                                                if (selected) accent.copy(alpha = if (dark) 0.42f else 0.22f)
                                                else if (dark) Color(0x28FFFFFF) else Color(0x120F172A)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) accent.copy(alpha = 0.75f)
                                                else if (dark) Color(0x22FFFFFF) else Color(0x180F172A),
                                                CircleShape
                                            )
                                            .clickable {
                                                scope.launch {
                                                    CustomHookBootstrap.requireRepository()
                                                        .updateDiscoverSearchConfig { cur ->
                                                            cur.copy(activeBotUsername = bot.username)
                                                        }
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${bot.displayName} (@${bot.username})",
                                            fontSize = 11.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (selected && !dark) accent else primaryText
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (dark) Color(0x22FFFFFF) else Color(0x100F172A))
                                        .clickable { showBotManagerModal = true }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Shield,
                                        contentDescription = null,
                                        tint = if (dark) Color(0xFF86EFAC) else Color(0xFF15803D),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "黑名单(${searchCfg.adKeywordBlacklist.size})",
                                        fontSize = 11.5.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                        }
                    }
                }

                // 3. Scrubbed Native Bot Search Results Panel (only visible when user searched)
                if (searchState.visible) {
                    item(key = "search_bot_results_card") {
                        FrostGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            hazeState = hazeState,
                            darkTheme = dark
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(cardPad),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Results Status Header
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "「${searchState.query}」搜索结果",
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val statusDetail = buildString {
                                            append("@").append(searchState.botUsername)
                                            if (searchState.isLoading) {
                                                append(" · 正在静默检索并清洗广告...")
                                            } else {
                                                append(" · ").append(searchState.items.size).append(" 条结果")
                                                if (searchState.totalFilteredAds > 0) {
                                                    append(" · 已屏蔽 ").append(searchState.totalFilteredAds).append(" 条广告")
                                                }
                                                searchState.latestPage?.pageHint?.let {
                                                    append(" · ").append(it)
                                                }
                                            }
                                        }
                                        Text(
                                            text = statusDetail,
                                            fontSize = 11.5.sp,
                                            color = if (searchState.totalFilteredAds > 0 && dark) {
                                                Color(0xFF86EFAC)
                                            } else {
                                                secondaryText
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (dark) Color(0x28FFFFFF) else Color(0x140F172A))
                                            .clickable {
                                                openBotChatByIdOrName(searchState.botUserId, searchState.botUsername)
                                            }
                                            .padding(horizontal = 8.dp, vertical = 5.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                                contentDescription = "原会话",
                                                tint = primaryText,
                                                modifier = Modifier.size(13.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("原会话", fontSize = 11.sp, color = primaryText)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "收起结果",
                                        tint = secondaryText,
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .clickable { searchState = ActiveBotSearchState() }
                                            .padding(4.dp)
                                    )
                                }

                                // Loading state
                                if (searchState.isLoading) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 18.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.2.dp,
                                            color = accentTint
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "等待 @${searchState.botUsername} 返回并自动过滤广告...",
                                            fontSize = 12.5.sp,
                                            color = secondaryText
                                        )
                                    }
                                } else {
                                    // Bot-supplied category filter buttons (if any)
                                    val catButtons = searchState.latestPage?.categoryButtons.orEmpty()
                                    if (catButtons.isNotEmpty()) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            for (cb in catButtons) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (dark) Color(0x2AFFFFFF) else Color(0x140F172A))
                                                        .clickable(enabled = !searchState.isPaginating) {
                                                            runPaginationOrFilter(cb.callbackData, appendItems = false)
                                                        }
                                                        .padding(horizontal = 9.dp, vertical = 5.dp)
                                                ) {
                                                    Text(
                                                        text = cb.label,
                                                        fontSize = 11.5.sp,
                                                        color = primaryText
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Error or notice box
                                    if (searchState.errorMessage != null) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (dark) Color(0x38EF4444) else Color(0x18DC2626))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = searchState.errorMessage!!,
                                                fontSize = 12.5.sp,
                                                color = primaryText
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(accent.copy(alpha = 0.7f))
                                                        .clickable { runBotSearch() }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text("重试", fontSize = 12.sp, color = Color.White, fontWeight = FontWeight.SemiBold)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .background(if (dark) Color(0x33FFFFFF) else Color(0x1A0F172A))
                                                        .clickable {
                                                            openBotChatByIdOrName(searchState.botUserId, searchState.botUsername)
                                                        }
                                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Text("打开原会话核对", fontSize = 12.sp, color = primaryText)
                                                }
                                            }
                                        }
                                    } else if (searchState.items.isEmpty()) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(if (dark) Color(0x28FFFFFF) else Color(0x100F172A))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "未解析到有效群组/频道条目（可能无匹配或该 Bot 需先在原会话完成验证）。",
                                                fontSize = 12.5.sp,
                                                color = primaryText
                                            )
                                            searchState.rawNotice?.let { notice ->
                                                Text(
                                                    text = "Bot 原文：$notice",
                                                    fontSize = 11.5.sp,
                                                    color = secondaryText,
                                                    maxLines = 4,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    } else {
                                        // Clean native result rows
                                        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                            for (item in searchState.items) {
                                                SearchResultRow(
                                                    item = item,
                                                    darkTheme = dark,
                                                    accentTint = accentTint,
                                                    primaryText = primaryText,
                                                    secondaryText = secondaryText,
                                                    onClick = {
                                                        FrostSearchBotEngine.openResult(
                                                            context = context,
                                                            fragment = this@FrostDirectoryDiscoverFragment,
                                                            account = currentAccount,
                                                            item = item
                                                        )
                                                    }
                                                )
                                            }
                                        }

                                        // Silent Inline Callback Pagination Controls
                                        val prevBtn = searchState.latestPage?.prevButton
                                        val nextBtn = searchState.latestPage?.nextButton
                                        if (prevBtn != null || nextBtn != null) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (prevBtn != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(0.8f)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(if (dark) Color(0x28FFFFFF) else Color(0x140F172A))
                                                            .clickable(enabled = !searchState.isPaginating) {
                                                                runPaginationOrFilter(prevBtn.callbackData, appendItems = false)
                                                            }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Text(
                                                            text = "上一页",
                                                            fontSize = 12.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = primaryText
                                                        )
                                                    }
                                                }
                                                if (nextBtn != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .weight(1.4f)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(accent.copy(alpha = if (dark) 0.45f else 0.85f))
                                                            .clickable(enabled = !searchState.isPaginating) {
                                                                runPaginationOrFilter(nextBtn.callbackData, appendItems = true)
                                                            }
                                                            .padding(vertical = 9.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (searchState.isPaginating) {
                                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                                CircularProgressIndicator(
                                                                    modifier = Modifier.size(14.dp),
                                                                    strokeWidth = 2.dp,
                                                                    color = Color.White
                                                                )
                                                                Spacer(modifier = Modifier.width(6.dp))
                                                                Text(
                                                                    text = "静默翻页加载中...",
                                                                    fontSize = 12.5.sp,
                                                                    color = Color.White
                                                                )
                                                            }
                                                        } else {
                                                            Text(
                                                                text = "加载更多（下一页）",
                                                                fontSize = 12.5.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = Color.White
                                                            )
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
                }

                // 3.5 Curated AI / Deals / Freebie Channels & One-Tap Hot Search
                item(key = "curated_channels_card") {
                    CuratedChannelsCard(
                        title = "精选频道推荐（AI 情报 / 比价 / 羊毛）",
                        subtitle = "展开即可预览订阅，或点下方热词用搜群引擎全网直搜",
                        collapsible = true,
                        initiallyExpanded = false,
                        hazeState = hazeState,
                        darkTheme = dark,
                        accent = accent,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        onOpenChannel = { item -> openCuratedChannel(context, item) },
                        onQuickSearchKeyword = { kw ->
                            searchInput = kw
                            runBotSearch(queryOverride = kw)
                        }
                    )
                }

                // 4. Directory Section Controls Card (4 Categories + Local Filter + Sort Switcher + Quick Pinyin Jump Bar)
                item(key = "directory_controls_card") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        darkTheme = dark
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(cardPad),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // 4 Category Tabs
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                val counts = mapOf(
                                    DirectoryCategory.CONTACTS to directorySnapshot.contacts.size,
                                    DirectoryCategory.GROUPS to directorySnapshot.groups.size,
                                    DirectoryCategory.CHANNELS to directorySnapshot.channels.size,
                                    DirectoryCategory.BOTS to directorySnapshot.bots.size
                                )
                                for (cat in DirectoryCategory.entries) {
                                    val selected = cat == selectedCategory
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(
                                                if (selected) accent.copy(alpha = if (dark) 0.42f else 0.2f)
                                                else if (dark) Color(0x24FFFFFF) else Color(0x100F172A)
                                            )
                                            .border(
                                                1.dp,
                                                if (selected) accent.copy(alpha = 0.7f) else Color.Transparent,
                                                RoundedCornerShape(11.dp)
                                            )
                                            .clickable { selectedCategory = cat }
                                            .padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                            Text(
                                                text = cat.labelZh,
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (selected && !dark) accent else primaryText,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${counts[cat] ?: 0}",
                                                fontSize = 10.5.sp,
                                                color = secondaryText
                                            )
                                        }
                                    }
                                }
                            }

                            // Local Filter + Sort Mode Switcher
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (dark) Color(0x550F172A) else Color(0x120F172A))
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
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
                                        if (directoryFilter.isEmpty()) {
                                            Text(
                                                text = "筛选${selectedCategory.labelZh}（名称 / @用户名 / 首字母）",
                                                fontSize = 12.sp,
                                                color = secondaryText.copy(alpha = 0.75f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        BasicTextField(
                                            value = directoryFilter,
                                            onValueChange = { directoryFilter = it },
                                            singleLine = true,
                                            textStyle = TextStyle(color = primaryText, fontSize = 12.5.sp),
                                            cursorBrush = SolidColor(accent),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                    if (directoryFilter.isNotEmpty()) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "清除筛选",
                                            tint = secondaryText,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable { directoryFilter = "" }
                                        )
                                    }
                                }

                                val isPinyin = searchCfg.directorySortMode == DirectorySortMode.PINYIN_ALPHA
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (dark) Color(0x2EFFFFFF) else Color(0x160F172A))
                                        .clickable {
                                            val next = if (isPinyin) DirectorySortMode.ACTIVITY else DirectorySortMode.PINYIN_ALPHA
                                            scope.launch {
                                                CustomHookBootstrap.requireRepository()
                                                    .updateDiscoverSearchConfig { cur ->
                                                        cur.copy(directorySortMode = next)
                                                    }
                                            }
                                        }
                                        .padding(horizontal = 9.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isPinyin) Icons.Rounded.SortByAlpha else Icons.Rounded.Schedule,
                                        contentDescription = "切换排序",
                                        tint = accentTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isPinyin) "拼音" else "活跃",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText
                                    )
                                }
                            }

                            // Compact Horizontal Pinyin Quick-Jump Index (when in Pinyin mode)
                            if (searchCfg.directorySortMode == DirectorySortMode.PINYIN_ALPHA && letterToIndex.size > 1) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    for ((letter, targetIdx) in letterToIndex) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(7.dp))
                                                .background(if (dark) Color(0x26FFFFFF) else Color(0x120F172A))
                                                .clickable {
                                                    scope.launch { listState.animateScrollToItem(targetIdx) }
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = letter.toString(),
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = accentTint
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 5. Directory Items (Pinyin Grouped or Activity Sorted)
                if (filteredDirectory.isEmpty()) {
                    item(key = "directory_empty") {
                        FrostGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            hazeState = hazeState,
                            darkTheme = dark
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (directoryFilter.isNotBlank()) "未找到匹配的${selectedCategory.labelZh}"
                                    else "当前分类下暂无条目",
                                    fontSize = 13.5.sp,
                                    color = secondaryText
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "刷新",
                                    tint = secondaryText,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            scope.launch {
                                                directorySnapshot = withContext(Dispatchers.Default) {
                                                    FrostDirectoryRepository.loadSnapshot(currentAccount, searchCfg)
                                                }
                                            }
                                        }
                                )
                            }
                        }
                    }
                } else if (searchCfg.directorySortMode == DirectorySortMode.PINYIN_ALPHA) {
                    for ((letter, sectionItems) in pinyinSections) {
                        item(key = "pinyin_hdr_${selectedCategory.name}_$letter") {
                            Text(
                                text = letter.toString(),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = accentTint,
                                modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                            )
                        }
                        items(sectionItems, key = { "py_${it.category.name}_${it.isUser}_${it.id}" }) { entry ->
                            DirectoryEntryCard(
                                account = currentAccount,
                                entry = entry,
                                showActivityBadge = false,
                                hazeState = hazeState,
                                darkTheme = dark,
                                accent = accent,
                                accentTint = accentTint,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                onClick = { openDirectoryEntry(entry) }
                            )
                        }
                    }
                } else {
                    items(activitySorted, key = { "act_${it.category.name}_${it.isUser}_${it.id}" }) { entry ->
                        DirectoryEntryCard(
                            account = currentAccount,
                            entry = entry,
                            showActivityBadge = true,
                            hazeState = hazeState,
                            darkTheme = dark,
                            accent = accent,
                            accentTint = accentTint,
                            primaryText = primaryText,
                            secondaryText = secondaryText,
                            onClick = { openDirectoryEntry(entry) }
                        )
                    }
                }
            }

            // Manage Search Bots & Ad Blacklist Modal
            if (showBotManagerModal) {
                FrostSearchBotManagerModal(
                    config = searchCfg,
                    darkTheme = dark,
                    accent = accent,
                    onDismiss = { showBotManagerModal = false },
                    onSelectDefaultBot = { uname ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur -> cur.copy(activeBotUsername = uname) }
                        }
                    },
                    onAddBot = { uname, alias ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur -> cur.withAddedBot(uname, alias) }
                            Toast.makeText(context, "已添加 @$uname 并设为默认", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRemoveBot = { uname ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur -> cur.withRemovedBot(uname) }
                        }
                    },
                    onOpenOriginalBotChat = { profile ->
                        showBotManagerModal = false
                        openOriginalBotChat(profile)
                    },
                    onToggleAutoMute = { enabled ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur -> cur.copy(autoMuteManagedBots = enabled) }
                        }
                    },
                    onToggleHideInTab1 = { enabled ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur -> cur.copy(hideManagedBotsFromTab1 = enabled) }
                        }
                    },
                    onAddBlacklistWord = { kw ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur ->
                                    cur.copy(adKeywordBlacklist = cur.adKeywordBlacklist + kw)
                                }
                        }
                    },
                    onRemoveBlacklistWord = { kw ->
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur ->
                                    cur.copy(adKeywordBlacklist = cur.adKeywordBlacklist.filterNot { it.equals(kw, ignoreCase = true) })
                                }
                        }
                    },
                    onResetBlacklist = {
                        scope.launch {
                            CustomHookBootstrap.requireRepository()
                                .updateDiscoverSearchConfig { cur ->
                                    cur.copy(adKeywordBlacklist = DiscoverSearchConfig.DEFAULT_AD_BLACKLIST)
                                }
                            Toast.makeText(context, "已恢复默认广告黑名单", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
            }
        }
    }

    private fun openDirectoryEntry(entry: DirectoryEntry) {
        val args = Bundle().apply {
            if (entry.isUser) putLong("user_id", entry.id)
            else putLong("chat_id", entry.id)
        }
        presentFragment(ChatActivity(args))
    }

    private fun openCuratedChannel(context: android.content.Context, item: CuratedChannelItem) {
        runCatching {
            AccountInstance.getInstance(currentAccount).messagesController
                .openByUserName(item.username, this, 0)
        }.onFailure {
            runCatching {
                org.telegram.messenger.browser.Browser.openUrl(context, "https://t.me/${item.username}")
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    item: ParsedSearchItem,
    darkTheme: Boolean,
    accentTint: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val badgeBg = when (item.type) {
        SearchResultType.CHANNEL -> Color(0xFF0284C7)
        SearchResultType.GROUP -> Color(0xFF059669)
        SearchResultType.BOT -> Color(0xFF7C3AED)
        SearchResultType.MESSAGE -> Color(0xFFD97706)
        SearchResultType.LINK -> Color(0xFF475569)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (darkTheme) Color(0x380F172A) else Color(0x100F172A))
            .border(1.dp, if (darkTheme) Color(0x22FFFFFF) else Color(0x160F172A), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(badgeBg.copy(alpha = if (darkTheme) 0.85f else 0.92f))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        ) {
            Text(
                text = item.type.badgeZh,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
        }
        Spacer(modifier = Modifier.width(9.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primaryText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!item.memberHint.isNullOrBlank()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.memberHint,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = accentTint
                    )
                }
            }
            val subText = buildString {
                if (!item.username.isNullOrBlank()) {
                    append("@").append(item.username)
                } else {
                    append(item.url.removePrefix("https://").removePrefix("http://"))
                }
                if (!item.snippet.isNullOrBlank()) {
                    append(" · ").append(item.snippet)
                }
            }
            Text(
                text = subText,
                fontSize = 11.5.sp,
                color = secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = secondaryText,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun DirectoryEntryCard(
    account: Int,
    entry: DirectoryEntry,
    showActivityBadge: Boolean,
    hazeState: HazeState,
    darkTheme: Boolean,
    accent: Color,
    accentTint: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    FrostGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        hazeState = hazeState,
        darkTheme = darkTheme
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 13.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostTelegramAvatar(
                account = account,
                entityId = entry.id,
                isUser = entry.isUser,
                fallbackTitle = entry.title,
                size = 40.dp
            )
            Spacer(modifier = Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entry.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (entry.isManagedSearchBot) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(accent.copy(alpha = if (darkTheme) 0.35f else 0.16f))
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "搜群代理",
                                fontSize = 10.sp,
                                color = accentTint,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                if (entry.subtitle.isNotBlank()) {
                    Text(
                        text = entry.subtitle,
                        fontSize = 11.5.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (showActivityBadge && entry.lastActivitySec > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatRelativeActivity(entry.lastActivitySec),
                        fontSize = 11.sp,
                        color = secondaryText
                    )
                    if (entry.unreadCount > 0) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (entry.unreadCount > 99) "99+" else entry.unreadCount.toString(),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatRelativeActivity(epochSec: Int): String {
    if (epochSec <= 0) return ""
    val nowSec = System.currentTimeMillis() / 1000L
    val diff = (nowSec - epochSec.toLong()).coerceAtLeast(0L)
    return when {
        diff < 120L -> "刚刚"
        diff < 3600L -> "${diff / 60L}分钟前"
        diff < 86_400L -> "${diff / 3600L}小时前"
        diff < 172_800L -> "昨天"
        diff < 604_800L -> "${diff / 86_400L}天前"
        else -> SimpleDateFormat("MM-dd", Locale.CHINA).format(Date(epochSec.toLong() * 1000L))
    }
}
