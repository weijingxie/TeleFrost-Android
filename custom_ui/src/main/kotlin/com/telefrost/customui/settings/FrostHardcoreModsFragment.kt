package com.telefrost.customui.settings

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.TranslationProviderType
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.LayoutDensityPolicy
import com.telefrost.customui.skin.ResolvedFrostAccent
import com.telefrost.customui.skin.rememberFrostAccent
import com.telefrost.customui.ui.FrostOptionChip
import com.telefrost.customui.ui.FrostToggleRow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.telegram.ui.ActionBar.Theme

/**
 * Streamlined Secondary Settings Page 2: 「硬核魔改」.
 * Consolidated 4-card control center:
 * 1. 全场景防撤回 (SQLite persistent across private / group / channel)
 * 2. 幽灵隐身模式 (3 independent toggles + reply auto-read + manual mark read)
 * 3. 去广告与无来源转发
 * 4. 一键翻译 (3 primary free engines + collapsible Advanced API / OpenCC / fallback overlay / test)
 *
 * Redundant duplicate 20-account card removed (Tab 1 top-right avatar menu already handles adding
 * and switching across all 20 lazy-loaded accounts).
 */
class FrostHardcoreModsFragment : ComposeHostFragment() {

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val translationCfg by CustomHookBootstrap.translationConfig.collectAsState()
        val modsCfg by CustomHookBootstrap.hardcoreModsConfig.collectAsState()
        val uiScope = rememberCoroutineScope()
        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFD6E2F0) else Color(0xFF475569)
        val accent = rememberFrostAccent(skin, dark)
        val hazeState = remember { HazeState() }
        val cardPad = LayoutDensityPolicy.cardPaddingDp(skin.layout.listDensity).dp
        val itemGap = LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp

        var showAdvancedTranslate by remember { mutableStateOf(false) }
        var apiEndpointDraft by remember(translationCfg.customApiEndpoint) {
            mutableStateOf(translationCfg.customApiEndpoint.orEmpty())
        }
        var apiKeyDraft by remember(translationCfg.customApiKey) {
            mutableStateOf(translationCfg.customApiKey.orEmpty())
        }
        var testStatus by remember { mutableStateOf<String?>(null) }
        var testRunning by remember { mutableStateOf(false) }
        var cacheCount by remember { mutableIntStateOf(0) }
        var recalledCount by remember {
            mutableIntStateOf(CustomHookBootstrap.getHardcoreModsController()?.recalledCount() ?: 0)
        }

        LaunchedEffect(Unit) {
            cacheCount = CustomHookBootstrap.getTranslationController()?.getManager()?.cacheEntryCount() ?: 0
            recalledCount = CustomHookBootstrap.getHardcoreModsController()?.recalledCount() ?: 0
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(itemGap)
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { finishFragment() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "返回",
                            tint = primaryText
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Column {
                        Text(
                            text = "硬核魔改",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "防撤回 · 幽灵隐身 · 去广告 · 无来源转发 · 四重翻译",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // 1. Anti-Recall
            item(key = "anti_recall") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        ModCardHeader(
                            icon = Icons.Rounded.History,
                            title = "全场景防撤回",
                            badge = if (modsCfg.antiRecallEnabled) "已保护 $recalledCount 条" else "已关闭",
                            accent = accent,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FrostToggleRow(
                            title = "拦截消息撤回（私聊 / 群组 / 频道）",
                            subtitle = "对方删除消息时本地持久保留原文与媒体，不破坏同步序列",
                            checked = modsCfg.antiRecallEnabled,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(antiRecallEnabled = checked)
                                }
                            }
                        }
                        if (modsCfg.antiRecallEnabled) {
                            FrostToggleRow(
                                title = "时间旁显示低调「已撤回」标识",
                                subtitle = "在被撤回气泡时间左侧展示「已撤回 · 12:30」",
                                checked = modsCfg.antiRecallShowBadge,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { checked ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                        it.copy(antiRecallShowBadge = checked)
                                    }
                                }
                            }
                            if (recalledCount > 0) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(if (dark) Color(0x18FFFFFF) else Color(0x0E0F172A))
                                        .clickable {
                                            CustomHookBootstrap.getHardcoreModsController()?.clearRecalledMarkers()
                                            recalledCount = 0
                                        }
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
                                        tint = secondaryText,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "清空「已撤回」历史标记 ($recalledCount)",
                                        fontSize = 12.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Ghost Mode
            item(key = "ghost_mode") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        val activeGhostCount = listOf(
                            modsCfg.ghostHideReadReceipt,
                            modsCfg.ghostHideTypingStatus,
                            modsCfg.ghostHideOnlineStatus
                        ).count { it }
                        ModCardHeader(
                            icon = Icons.Rounded.VisibilityOff,
                            title = "幽灵隐身模式",
                            badge = if (activeGhostCount > 0) "已开 $activeGhostCount/3 项" else "未开启",
                            accent = accent,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FrostToggleRow(
                            title = "隐藏已读回执（防蓝双勾）",
                            subtitle = "浏览绝不发已读；聊天页右上角「…」可手动「标记已读」",
                            checked = modsCfg.ghostHideReadReceipt,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(ghostHideReadReceipt = checked)
                                }
                            }
                        }
                        if (modsCfg.ghostHideReadReceipt) {
                            FrostToggleRow(
                                title = "主动回复该对话时自动标为已读",
                                subtitle = "仅在你主动发消息或回复后同步已读回执",
                                checked = modsCfg.ghostMarkReadOnReply,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { checked ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                        it.copy(ghostMarkReadOnReply = checked)
                                    }
                                }
                            }
                        }
                        FrostToggleRow(
                            title = "隐藏输入 / 录音 / 上传状态",
                            subtitle = "屏蔽「正在输入」「正在录音」「正在上传」提示",
                            checked = modsCfg.ghostHideTypingStatus,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(ghostHideTypingStatus = checked)
                                }
                            }
                        }
                        FrostToggleRow(
                            title = "进入聊天与前台使用不触发在线",
                            subtitle = "拦截主动在线心跳包，刷消息保持离线",
                            checked = modsCfg.ghostHideOnlineStatus,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(ghostHideOnlineStatus = checked)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Ad-Free & Forward Without Quote
            item(key = "ads_and_forward") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        ModCardHeader(
                            icon = Icons.Rounded.Block,
                            title = "去广告与无来源转发",
                            badge = if (modsCfg.removeSponsoredAds && modsCfg.forwardWithoutQuoteByDefault) "已全开" else null,
                            accent = accent,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        FrostToggleRow(
                            title = "去除频道与机器人官方赞助广告",
                            subtitle = "直接拦截 Sponsored Messages 请求与推广卡片",
                            checked = modsCfg.removeSponsoredAds,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(removeSponsoredAds = checked)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                contentDescription = null,
                                tint = accent.foregroundTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "自动联动 Tab 2 情报流转发",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent.foregroundTint
                            )
                        }
                        FrostToggleRow(
                            title = "转发默认隐藏原发送者（drop_author）",
                            subtitle = "转发预览页或长按发送键可单次改回显示（收藏保留溯源链接）",
                            checked = modsCfg.forwardWithoutQuoteByDefault,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(forwardWithoutQuoteByDefault = checked)
                                }
                            }
                        }
                    }
                }
            }

            // 4. One-Tap Translation Engine (3 crisp defaults + collapsible Advanced)
            item(key = "translation") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        ModCardHeader(
                            icon = Icons.Rounded.Translate,
                            title = "一键翻译引擎",
                            badge = "4 重自动降级",
                            accent = accent,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "默认自动走「TG 原生 → MyMemory → Google → Bing」降级链，坏节点自动冷却 3 分钟",
                            fontSize = 11.5.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val primaries = listOf(
                                Triple(TranslationProviderType.TELEGRAM_NATIVE, "TG 原生", "直连抗风控"),
                                Triple(TranslationProviderType.MYMEMORY_FREE, "MyMemory", "免密兜底"),
                                Triple(TranslationProviderType.GOOGLE_FREE, "Google", "自动降级")
                            )
                            for ((prov, label, sub) in primaries) {
                                FrostOptionChip(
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

                        Spacer(modifier = Modifier.height(6.dp))
                        FrostToggleRow(
                            title = "气泡双语对照（保留原文）",
                            subtitle = "关闭则直接以中文覆盖原消息文本",
                            checked = translationCfg.keepOriginalText,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(keepOriginalText = checked)
                                }
                            }
                        }
                        FrostToggleRow(
                            title = "输入框「译」键与 Bot 按钮汉化",
                            subtitle = "打字双向互译；聊天「…」合并为一项「翻译 Bot 按钮」",
                            checked = translationCfg.showInlineTranslateButton,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                    it.copy(showInlineTranslateButton = checked)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (dark) Color(0x16FFFFFF) else Color(0x0C0F172A))
                                .clickable { showAdvancedTranslate = !showAdvancedTranslate }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "高级翻译设置（自定义 API / OpenCC / 悬浮译球 / 缓存）",
                                fontSize = 12.2.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (showAdvancedTranslate) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        if (showAdvancedTranslate) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                val extras = listOf(
                                    Triple(TranslationProviderType.BING_FREE, "Bing", "免密"),
                                    Triple(TranslationProviderType.DEEPL, "DeepL", "API"),
                                    Triple(TranslationProviderType.OPENAI_COMPATIBLE, "OpenAI", "LLM"),
                                    Triple(TranslationProviderType.GEMINI, "Gemini", "LLM")
                                )
                                for ((prov, label, sub) in extras) {
                                    FrostOptionChip(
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

                            val needsKey = translationCfg.provider == TranslationProviderType.DEEPL ||
                                translationCfg.provider == TranslationProviderType.OPENAI_COMPATIBLE ||
                                translationCfg.provider == TranslationProviderType.GEMINI
                            if (needsKey) {
                                Spacer(modifier = Modifier.height(8.dp))
                                ModInputField(
                                    label = "自定义 Endpoint（留空走官方默认）",
                                    value = apiEndpointDraft,
                                    dark = dark,
                                    accent = accent.primary,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    apiEndpointDraft = it
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                            cfg.copy(customApiEndpoint = it.trim().ifEmpty { null })
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                ModInputField(
                                    label = "API Key（仅存本地 DataStore）",
                                    value = apiKeyDraft,
                                    dark = dark,
                                    accent = accent.primary,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    apiKeyDraft = it
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                            cfg.copy(customApiKey = it.trim().ifEmpty { null })
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(text = "输入框发送默认目标语言", fontSize = 12.sp, color = secondaryText)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for ((code, name) in listOf("en" to "英文", "ja" to "日文", "ko" to "韩文", "ru" to "俄文")) {
                                    FrostOptionChip(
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

                            Spacer(modifier = Modifier.height(6.dp))
                            FrostToggleRow(
                                title = "OpenCC 繁简自动转换",
                                subtitle = "将繁体中文消息与译文统一转为简体中文",
                                checked = translationCfg.enableOpenCC,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { checked ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(enableOpenCC = checked)
                                    }
                                }
                            }
                            FrostToggleRow(
                                title = "冷门英文页悬浮「译」圆球",
                                subtitle = "默认关闭；开启后在未汉化官方二级页右侧显示可拖动译键",
                                checked = translationCfg.showUiFallbackTranslateButton,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { checked ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(showUiFallbackTranslateButton = checked)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(accent.selectedBg)
                                        .clickable(enabled = !testRunning) {
                                            val mgr = CustomHookBootstrap.getTranslationController()?.getManager()
                                            if (mgr != null) {
                                                testRunning = true
                                                testStatus = "正在连接翻译引擎..."
                                                uiScope.launch {
                                                    val res = mgr.translate(
                                                        sourceText = "Hello from FrostGram! One-tap translation is ready.",
                                                        config = translationCfg,
                                                        account = currentAccount
                                                    )
                                                    testRunning = false
                                                    cacheCount = mgr.cacheEntryCount()
                                                    testStatus = res.fold(
                                                        onSuccess = { "${it.providerUsed.name} · ${it.elapsedMs}ms → ${it.translatedText}" },
                                                        onFailure = { "测试失败：${it.message ?: "网络异常"}" }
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
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (dark) Color(0x18FFFFFF) else Color(0x0E0F172A))
                                        .clickable {
                                            uiScope.launch {
                                                CustomHookBootstrap.getTranslationController()?.getManager()?.clearAllCaches()
                                                cacheCount = 0
                                                testStatus = "本地翻译缓存已清空"
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = null,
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
                            if (!testStatus.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = testStatus!!,
                                    fontSize = 12.sp,
                                    color = accent.foregroundTint
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModCardHeader(
    icon: ImageVector,
    title: String,
    badge: String?,
    accent: ResolvedFrostAccent,
    primaryText: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent.foregroundTint,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = primaryText,
            modifier = Modifier.weight(1f)
        )
        if (!badge.isNullOrBlank()) {
            Text(
                text = badge,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = accent.foregroundTint
            )
        }
    }
}

@Composable
private fun ModInputField(
    label: String,
    value: String,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onValueChange: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(text = label, fontSize = 11.5.sp, color = secondaryText)
        Spacer(modifier = Modifier.height(4.dp))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
            cursorBrush = SolidColor(accent),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(if (dark) Color(0x1CFFFFFF) else Color(0x100F172A))
                .padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}
