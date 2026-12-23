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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.TranslationProviderType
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
        val translationCfg by CustomHookBootstrap.translationConfig.collectAsState()
        val filterStatsFlow = remember { CustomHookBootstrap.getDialogsFilterController()?.stats }
        val filterStats = filterStatsFlow?.collectAsState()?.value
        val appearTick by tabAppearTick.collectAsState()
        val scrollTick by scrollToTopTick.collectAsState()
        val dark = isTelegramDarkTheme
        val listState = rememberLazyListState()
        val hazeState = rememberFrostHazeState()
        val uiScope = rememberCoroutineScope()

        var accounts by remember { mutableStateOf<List<AccountSummary>>(emptyList()) }
        var cacheCount by remember { mutableIntStateOf(0) }
        var testStatus by remember { mutableStateOf<String?>(null) }
        var testRunning by remember { mutableStateOf(false) }
        var apiEndpointDraft by remember(translationCfg.customApiEndpoint) {
            mutableStateOf(translationCfg.customApiEndpoint.orEmpty())
        }
        var apiKeyDraft by remember(translationCfg.customApiKey) {
            mutableStateOf(translationCfg.customApiKey.orEmpty())
        }

        LaunchedEffect(appearTick, currentAccount) {
            accounts = loadActivatedAccounts(currentAccount)
            cacheCount = CustomHookBootstrap.getTranslationController()?.getManager()?.cacheEntryCount() ?: 0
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
                            text = "TeleFrost · 形态预设、磨砂档位与多账号管理",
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

            // Translation Engine & Chinese-First Settings (Stage 4)
            item(key = "translation_settings") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Translate,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "全场景翻译引擎（中文优先）",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "已自动解锁非会员整窗翻译与气泡双语展开，HTTP 自动适配内置代理与兜底降级链",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        val providerRow1 = listOf(
                            Triple(TranslationProviderType.GOOGLE_FREE, "Google 免密", "推荐默认"),
                            Triple(TranslationProviderType.BING_FREE, "Bing 免密", "微软兜底"),
                            Triple(TranslationProviderType.TELEGRAM_NATIVE, "TG 原生", "官方通道")
                        )
                        val providerRow2 = listOf(
                            Triple(TranslationProviderType.DEEPL, "DeepL", "需 Key"),
                            Triple(TranslationProviderType.OPENAI_COMPATIBLE, "OpenAI", "大模型"),
                            Triple(TranslationProviderType.GEMINI, "Gemini", "大模型")
                        )
                        for (rowItems in listOf(providerRow1, providerRow2)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for ((prov, label, sub) in rowItems) {
                                    CompactChipCard(
                                        modifier = Modifier.weight(1f),
                                        title = label,
                                        subtitle = sub,
                                        selected = translationCfg.provider == prov,
                                        dark = dark,
                                        accent = accent,
                                        primaryText = primaryText,
                                        secondaryText = secondaryText
                                    ) {
                                        uiScope.launch {
                                            CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                                it.copy(provider = prov)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        val needsCustomKey = translationCfg.provider == TranslationProviderType.DEEPL ||
                            translationCfg.provider == TranslationProviderType.OPENAI_COMPATIBLE ||
                            translationCfg.provider == TranslationProviderType.GEMINI

                        if (needsCustomKey) {
                            Spacer(modifier = Modifier.height(4.dp))
                            GlassInputRow(
                                label = "自定义接口地址（可选，留空走官方默认）",
                                value = apiEndpointDraft,
                                onValueChange = {
                                    apiEndpointDraft = it
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                            cfg.copy(customApiEndpoint = it.trim().ifEmpty { null })
                                        }
                                    }
                                },
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            GlassInputRow(
                                label = "API Key（仅保存在本地 DataStore）",
                                value = apiKeyDraft,
                                onValueChange = {
                                    apiKeyDraft = it
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                            cfg.copy(customApiKey = it.trim().ifEmpty { null })
                                        }
                                    }
                                },
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                        }

                        Text(
                            text = "输入框发送双向译目标语种",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = secondaryText,
                            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val sendTargets = listOf("en" to "英文", "ja" to "日文", "ko" to "韩文", "ru" to "俄文")
                            for ((code, name) in sendTargets) {
                                CompactChipCard(
                                    modifier = Modifier.weight(1f),
                                    title = name,
                                    subtitle = code,
                                    selected = translationCfg.inputTranslateTarget.equals(code, ignoreCase = true),
                                    dark = dark,
                                    accent = accent,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                            it.copy(inputTranslateTarget = code)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        ToggleSettingRow(
                            title = "气泡双语对照（保留原文）",
                            subtitle = "关闭则直接以中文覆盖原消息文本",
                            checked = translationCfg.keepOriginalText,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(keepOriginalText = checked)
                                }
                            }
                        }
                        ToggleSettingRow(
                            title = "输入框「译」键与 Bot 按钮汉化",
                            subtitle = "打字时在输入框右上方显示双向译键，并启用 Bot 按钮原地汉化",
                            checked = translationCfg.showInlineTranslateButton,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(showInlineTranslateButton = checked)
                                }
                            }
                        }
                        ToggleSettingRow(
                            title = "冷门英文页悬浮「译」对照层",
                            subtitle = "在官方未汉化设置/二级页右侧提供可拖动双语悬浮按钮",
                            checked = translationCfg.showUiFallbackTranslateButton,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(showUiFallbackTranslateButton = checked)
                                }
                            }
                        }
                        ToggleSettingRow(
                            title = "OpenCC 繁简自动转换",
                            subtitle = "自动将繁体中文消息与译文统一转换为地道简体中文",
                            checked = translationCfg.enableOpenCC,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(enableOpenCC = checked)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(accent.copy(alpha = if (dark) 0.28f else 0.16f))
                                    .clickable(enabled = !testRunning) {
                                        val mgr = CustomHookBootstrap.getTranslationController()?.getManager()
                                        if (mgr != null) {
                                            testRunning = true
                                            testStatus = "正在连接翻译引擎..."
                                            uiScope.launch {
                                                val res = mgr.translate(
                                                    sourceText = "Hello from TeleFrost! One-tap translation is ready.",
                                                    config = translationCfg,
                                                    account = currentAccount
                                                )
                                                testRunning = false
                                                cacheCount = mgr.cacheEntryCount()
                                                testStatus = res.fold(
                                                    onSuccess = {
                                                        val tag = if (it.fromCache) "缓存命中" else "${it.providerUsed.name} · ${it.elapsedMs}ms"
                                                        "✓ [$tag] ${it.translatedText}"
                                                    },
                                                    onFailure = { "✗ 测试失败：${it.message}" }
                                                )
                                            }
                                        }
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (testRunning) "测试中..." else "实时测试翻译",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dark) Color(0xFFBAE6FD) else accent
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (dark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.05f))
                                    .clickable {
                                        CustomHookBootstrap.getTranslationController()?.getManager()?.clearAllCaches()
                                        cacheCount = 0
                                        testStatus = "已清空本地 SQLite 翻译缓存"
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "清空缓存",
                                        tint = secondaryText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "清缓存 ($cacheCount)",
                                        fontSize = 12.5.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                        }

                        if (!testStatus.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = testStatus!!,
                                fontSize = 12.sp,
                                color = if (testStatus!!.startsWith("✓")) (if (dark) Color(0xFF86EFAC) else Color(0xFF15803D)) else secondaryText
                            )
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

@Composable
private fun ToggleSettingRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    primaryText: Color,
    secondaryText: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = primaryText
            )
            Text(
                text = subtitle,
                fontSize = 11.5.sp,
                color = secondaryText
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun GlassInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (dark) Color.White.copy(alpha = 0.06f) else Color.Black.copy(alpha = 0.04f))
            .padding(horizontal = 12.dp, vertical = 9.dp)
    ) {
        Text(text = label, fontSize = 11.sp, color = secondaryText)
        Spacer(modifier = Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = primaryText, fontSize = 13.5.sp),
            cursorBrush = SolidColor(accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
