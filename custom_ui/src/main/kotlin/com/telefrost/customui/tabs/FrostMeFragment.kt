package com.telefrost.customui.tabs

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.nav.AppModePolicy
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.rememberFrostHazeState
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.ui.LaunchActivity
import org.telegram.ui.LoginActivity
import org.telegram.ui.ProfileActivity
import org.telegram.ui.SettingsActivity

private data class AccountSummary(
    val accountIndex: Int,
    val displayName: String,
    val username: String?,
    val isSelected: Boolean
)

/**
 * Tab 4 · 我 & 模式/装扮中心 (Stage 3 Foundation, expanded into full Theme Studio in Stage 6).
 * Works both inside MainTabsActivity (Tab 4) and as a pushed secondary page from MINIMALIST mode.
 */
class FrostMeFragment @JvmOverloads constructor(
    args: Bundle? = null
) : ComposeHostFragment(args) {

    private val isStandalonePage: Boolean
        get() = arguments?.getBoolean(ARG_STANDALONE, false) == true

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val filterStatsFlow = remember { CustomHookBootstrap.getDialogsFilterController()?.stats }
        val filterStats = filterStatsFlow?.collectAsState()?.value
        val appearTick by tabAppearTick.collectAsState()
        val scrollTick by scrollToTopTick.collectAsState()
        val dark = isTelegramDarkTheme
        val listState = rememberLazyListState()
        val hazeState = rememberFrostHazeState()
        val uiScope = rememberCoroutineScope()

        var accounts by remember { mutableStateOf<List<AccountSummary>>(emptyList()) }

        LaunchedEffect(appearTick, currentAccount) {
            accounts = loadActivatedAccounts(currentAccount)
        }

        LaunchedEffect(scrollTick) {
            if (scrollTick > 0) {
                listState.animateScrollToItem(0)
            }
        }

        val primaryText = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
        val accent = MaterialTheme.colorScheme.primary
        val currentAcc = accounts.firstOrNull { it.isSelected } ?: accounts.firstOrNull()

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 12.dp,
                bottom = if (isStandalonePage) 28.dp else 94.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "top_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isStandalonePage) {
                        IconButton(onClick = { finishFragment() }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回",
                                tint = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                    Column {
                        Text(
                            text = if (isStandalonePage) "模式与装扮中心" else "我 · 装扮中心",
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "清霜电报 · 形态预设、磨砂档位与多账号管理",
                            fontSize = 13.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // Current Profile + Account Switcher
            item(key = "account_card") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openMyProfile() },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (dark) 0.28f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (currentAcc?.displayName ?: "霜").take(1).uppercase(),
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dark) Color(0xFFBAE6FD) else accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = currentAcc?.displayName ?: "当前账号",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = primaryText
                                )
                                Text(
                                    text = currentAcc?.username?.let { "@$it" } ?: "点击查看个人资料",
                                    fontSize = 13.sp,
                                    color = secondaryText
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = "个人资料",
                                tint = secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        if (accounts.size > 1 || accounts.size < UserConfig.MAX_ACCOUNT_COUNT) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (acc in accounts) {
                                    val selected = acc.isSelected
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(
                                                if (selected) accent.copy(alpha = if (dark) 0.28f else 0.18f)
                                                else (if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                            )
                                            .clickable {
                                                if (!selected) {
                                                    LaunchActivity.instance?.switchToAccount(acc.accountIndex, true)
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = acc.displayName,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (selected) (if (dark) Color(0xFFBAE6FD) else accent) else primaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (accounts.size < UserConfig.MAX_ACCOUNT_COUNT) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                            .clickable { openAddAccount() }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = "添加账号",
                                                tint = secondaryText,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(3.dp))
                                            Text("添加", fontSize = 12.sp, color = secondaryText)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Mode Presets Section
            item(key = "mode_presets") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "形态预设一键切换",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "实时生效，自动联动底部栏、左侧抽屉与 Tab 1 频道过滤",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        val modes = listOf(AppMode.ALL_IN_ONE, AppMode.MINIMALIST, AppMode.READER)
                        modes.forEachIndexed { idx, mode ->
                            val behavior = AppModePolicy.resolve(mode)
                            val selected = skin.appMode == mode
                            SelectableOptionRow(
                                title = behavior.displayNameZh,
                                subtitle = behavior.descriptionZh,
                                selected = selected,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText,
                                onClick = {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig {
                                            it.copy(appMode = mode)
                                        }
                                    }
                                    if (isStandalonePage && mode != AppMode.MINIMALIST) {
                                        finishFragment()
                                    }
                                }
                            )
                            if (idx < modes.lastIndex) Spacer(modifier = Modifier.height(8.dp))
                        }
                    }
                }
            }

            // Dock Style Section
            item(key = "dock_style") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "底部导航栏样式",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CompactChipCard(
                                modifier = Modifier.weight(1f),
                                title = "悬浮磨砂胶囊",
                                subtitle = "FLOATING_PILL",
                                selected = skin.layout.dockStyle == DockStyle.FLOATING_PILL,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig {
                                        it.copy(layout = it.layout.copy(dockStyle = DockStyle.FLOATING_PILL))
                                    }
                                }
                            }
                            CompactChipCard(
                                modifier = Modifier.weight(1f),
                                title = "传统贴底栏",
                                subtitle = "CLASSIC_BAR",
                                selected = skin.layout.dockStyle == DockStyle.CLASSIC_BAR,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig {
                                        it.copy(layout = it.layout.copy(dockStyle = DockStyle.CLASSIC_BAR))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Performance Tier Quick Switch
            item(key = "performance_tier") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "磨砂性能分级",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val tiers = listOf(
                                Triple(PerformanceTier.TIER_REALTIME_GLASS, "实时磨砂", "Android 12+"),
                                Triple(PerformanceTier.TIER_STATIC_BLUR, "静态模糊", "零掉帧"),
                                Triple(PerformanceTier.TIER_SOLID, "极速纯色", "最省电")
                            )
                            for ((tier, title, sub) in tiers) {
                                CompactChipCard(
                                    modifier = Modifier.weight(1f),
                                    title = title,
                                    subtitle = sub,
                                    selected = skin.performanceTier == tier,
                                    dark = dark,
                                    accent = accent,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig {
                                            it.copy(performanceTier = tier)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Tab 1 Filter Status Card
            item(key = "filter_status") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 18.dp,
                    darkTheme = dark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FilterList,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            val active = AppModePolicy.resolve(skin.appMode).filterTab1ChannelsAndBots
                            Text(
                                text = if (active) "消息页纯净过滤：已启用" else "消息页纯净过滤：极简模式自动放开",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            val detail = if (active && filterStats != null) {
                                "当前已收纳 ${filterStats.hiddenChannelCount} 个频道至「发现」、${filterStats.hiddenBotCount} 个机器人至「空间」（置顶项、搜索与自建分组均保留）"
                            } else if (active) {
                                "默认主列表自动剥离未置顶的频道与机器人，保留置顶、自建分组与全局搜索"
                            } else {
                                "极简模式下所有私聊、群组、频道与机器人均在单一列表完整显示"
                            }
                            Text(text = detail, fontSize = 12.sp, color = secondaryText)
                        }
                    }
                }
            }

            // Native Telegram Settings Entry
            item(key = "native_settings") {
                FrostGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { presentFragment(SettingsActivity()) },
                    hazeState = hazeState,
                    cornerRadius = 18.dp,
                    darkTheme = dark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "原生设置",
                            tint = if (dark) Color(0xFF7DD3FC) else accent,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "进入官方完整设置",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Text(
                                text = "隐私与安全、聊天主题、代理连接、数据与存储（Stage 6 将扩展完整皮肤工坊）",
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            }
        }
    }

    private fun openMyProfile() {
        val args = Bundle().apply {
            putLong("user_id", UserConfig.getInstance(currentAccount).clientUserId)
            putBoolean("my_profile", true)
        }
        presentFragment(ProfileActivity(args))
    }

    private fun openAddAccount() {
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (!UserConfig.getInstance(a).isClientActivated) {
                presentFragment(LoginActivity(a))
                return
            }
        }
    }

    private fun loadActivatedAccounts(selectedAccount: Int): List<AccountSummary> {
        return runCatching {
            val list = ArrayList<AccountSummary>()
            for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                val cfg = UserConfig.getInstance(a)
                if (!cfg.isClientActivated) continue
                val user = cfg.currentUser
                list.add(
                    AccountSummary(
                        accountIndex = a,
                        displayName = if (user != null) UserObject.getUserName(user) else "账号 ${a + 1}",
                        username = user?.username,
                        isSelected = a == selectedAccount
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val ARG_STANDALONE = "frost_standalone"

        fun newInstance(standalone: Boolean = false): FrostMeFragment {
            val args = Bundle().apply { putBoolean(ARG_STANDALONE, standalone) }
            return FrostMeFragment(args)
        }
    }
}

@Composable
private fun SelectableOptionRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> accent.copy(alpha = if (dark) 0.22f else 0.13f)
        dark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.04f)
    }
    val borderColor = if (selected) accent.copy(alpha = 0.7f) else Color.Transparent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (selected && dark) Color(0xFFBAE6FD) else primaryText
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = secondaryText
            )
        }
        if (selected) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "已选中",
                tint = if (dark) Color(0xFF7DD3FC) else accent,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun CompactChipCard(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    selected: Boolean,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    val bg = when {
        selected -> accent.copy(alpha = if (dark) 0.24f else 0.14f)
        dark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.04f)
    }
    val borderColor = if (selected) accent.copy(alpha = 0.75f) else Color.Transparent

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 11.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected && dark) Color(0xFFBAE6FD) else primaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
