package com.telefrost.customui.settings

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.LoginActivity

/**
 * Secondary Settings Page 2: 「硬核魔改」 (entered strictly from official SettingsActivity).
 * Full Phase C 6-capability control center:
 * 1. Anti-Recall (private / group / channel SQLite persistence + subtle timestamp badge)
 * 2. Ghost Mode (3 independent toggles: hide read receipts + reply auto-read / manual mark read,
 *    hide typing/recording/uploading status, suppress active online status)
 * 3. Remove Sponsored Messages (channel & bot ads)
 * 4. Forward Without Quote (default ON, toggleable per-forward in preview & ShareAlert)
 * 5. One-Tap Translation Engine (clean default Google/Bing + collapsible Advanced section)
 * 6. Multi-Account 20-Slot Expansion (Java + C++ JNI status & quick Add Account)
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
        val accent = remember(skin.accent.primaryHex) {
            runCatching { Color(android.graphics.Color.parseColor(skin.accent.primaryHex)) }
                .getOrDefault(Color(0xFF4A90E2))
        }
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

        val activeAccountCount = remember { runCatching { UserConfig.getActivatedAccountsCount() }.getOrDefault(1) }
        val maxAccountCount = remember { runCatching { UserConfig.getMaxAccountCount() }.getOrDefault(20) }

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
                            text = "6 大增强能力全部独立开关 · 最小侵入零原生回归",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // 1. Anti-Recall (Private / Group / Channel + SQLite Persistence)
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
                            dark = dark,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ModToggleRow(
                            title = "拦截消息撤回（私聊 / 群组 / 频道）",
                            subtitle = "对方删除或撤回消息时本地保留原文与媒体，不篡改 pts 同步序列，重启后依然持久保留",
                            checked = modsCfg.antiRecallEnabled,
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
                            ModToggleRow(
                                title = "时间旁显示低调「已撤回」标识",
                                subtitle = "在被撤回气泡的时间左侧展示「已撤回 · 12:30」",
                                checked = modsCfg.antiRecallShowBadge,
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

            // 2. Ghost Mode (3 Independent Toggles + Reply Auto-Read + Manual Mark Read)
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
                            dark = dark,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ModToggleRow(
                            title = "隐藏已读回执（防蓝双勾）",
                            subtitle = "点进聊天与浏览绝不发送已读；聊天页右上角「…」新增「标记已读」可随时手动上报",
                            checked = modsCfg.ghostHideReadReceipt,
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
                            ModToggleRow(
                                title = "主动回复该对话时自动标为已读",
                                subtitle = "仅在你主动发送消息或回复后才同步已读回执",
                                checked = modsCfg.ghostMarkReadOnReply,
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
                        ModToggleRow(
                            title = "隐藏输入 / 录音 / 上传状态",
                            subtitle = "对方不会看到「正在输入」「正在录制语音」「正在上传文件」等实时提示",
                            checked = modsCfg.ghostHideTypingStatus,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(ghostHideTypingStatus = checked)
                                }
                            }
                        }
                        ModToggleRow(
                            title = "进入聊天与前台使用不触发在线",
                            subtitle = "拦截主动在线心跳包，刷消息期间保持离线状态",
                            checked = modsCfg.ghostHideOnlineStatus,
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

            // 3. Remove Sponsored Ads & 4. Forward Without Quote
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
                            dark = dark,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ModToggleRow(
                            title = "去除频道与机器人官方赞助广告",
                            subtitle = "直接拦截 Sponsored Messages 请求与卡片插入，频道阅读清爽零推广",
                            checked = modsCfg.removeSponsoredAds,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateHardcoreModsConfig {
                                    it.copy(removeSponsoredAds = checked)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Forward,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "无来源转发（自动联动 Tab 2 情报流）",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (dark) Color(0xFF7DD3FC) else accent
                            )
                        }
                        ModToggleRow(
                            title = "转发默认隐藏原发送者（drop_author）",
                            subtitle = "默认开启；点击转发预览栏或长按分享发送键仍可单次改回「显示发送者名称」（存至已保存消息自动保留溯源链接）",
                            checked = modsCfg.forwardWithoutQuoteByDefault,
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

            // 5. One-Tap Translation Engine (Stage 4 preserved cleanly: compact default + collapsible Advanced)
            item(key = "translation") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        ModCardHeader(
                            icon = Icons.Rounded.Translate,
                            title = "一键翻译（免密开箱即用）",
                            badge = translationCfg.provider.name.replace("_FREE", ""),
                            accent = accent,
                            dark = dark,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "默认内置 Google 与微软 Bing 免密接口并支持失败自动回退，适配单条消息、整窗、输入框与 Bot 按钮。",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModChip(
                                modifier = Modifier.weight(1f),
                                title = "TG 原生",
                                subtitle = "直连抗风控",
                                selected = translationCfg.provider == TranslationProviderType.TELEGRAM_NATIVE,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(provider = TranslationProviderType.TELEGRAM_NATIVE)
                                    }
                                }
                            }
                            ModChip(
                                modifier = Modifier.weight(1f),
                                title = "MyMemory",
                                subtitle = "免密兜底",
                                selected = translationCfg.provider == TranslationProviderType.MYMEMORY_FREE,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(provider = TranslationProviderType.MYMEMORY_FREE)
                                    }
                                }
                            }
                            ModChip(
                                modifier = Modifier.weight(1f),
                                title = "Google",
                                subtitle = "自动降级",
                                selected = translationCfg.provider == TranslationProviderType.GOOGLE_FREE,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(provider = TranslationProviderType.GOOGLE_FREE)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        ModToggleRow(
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
                        ModToggleRow(
                            title = "输入框「译」键与 Bot 按钮汉化",
                            subtitle = "打字时支持双向互译，Bot 按钮原地汉化与镜像面板",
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

                        Spacer(modifier = Modifier.height(8.dp))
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
                                text = "高级翻译设置（DeepL / OpenAI / Gemini / OpenCC / 缓存）",
                                fontSize = 12.5.sp,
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
                                    ModChip(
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
                                    accent = accent,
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
                                    accent = accent,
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
                            Text(
                                text = "输入框发送默认目标语言",
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for ((code, name) in listOf("en" to "英文", "ja" to "日文", "ko" to "韩文", "ru" to "俄文")) {
                                    ModChip(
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

                            Spacer(modifier = Modifier.height(8.dp))
                            ModToggleRow(
                                title = "OpenCC 繁简自动转换",
                                subtitle = "将繁体中文消息与译文统一转换为简体中文",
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
                            ModToggleRow(
                                title = "冷门英文页悬浮「译」对照层",
                                subtitle = "在未汉化官方二级页右侧显示可拖动悬浮译键",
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

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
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
                                    color = if (dark) Color(0xFF7DD3FC) else accent
                                )
                            }
                        }
                    }
                }
            }

            // 6. Multi-Account 20-Slot Expansion
            item(key = "multi_account") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        ModCardHeader(
                            icon = Icons.Rounded.Groups,
                            title = "多账号数量上限突破",
                            badge = "$activeAccountCount / $maxAccountCount",
                            accent = accent,
                            dark = dark,
                            primaryText = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "已同步解除 Java 与 C++ tgnet 原生层限制（支持最多 $maxAccountCount 个账号懒加载自由登录与切换，未登录槽位零内存占用）。",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .background(accent.copy(alpha = if (dark) 0.28f else 0.16f))
                                .clickable {
                                    val freeSlot = (0 until UserConfig.MAX_ACCOUNT_COUNT)
                                        .firstOrNull { !UserConfig.getInstance(it).isClientActivated }
                                    if (freeSlot != null) {
                                        presentFragment(LoginActivity(freeSlot))
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                tint = primaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "登录新账号（剩余 ${(maxAccountCount - activeAccountCount).coerceAtLeast(0)} 个槽位）",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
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
    accent: Color,
    dark: Boolean,
    primaryText: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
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
                color = if (dark) Color(0xFF7DD3FC) else accent
            )
        }
    }
}

@Composable
private fun ModChip(
    modifier: Modifier,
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
        selected -> accent.copy(alpha = if (dark) 0.28f else 0.16f)
        dark -> Color(0x18FFFFFF)
        else -> Color(0x0E0F172A)
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(bg)
            .border(1.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(13.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 9.dp)
    ) {
        Text(text = title, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
        Text(text = subtitle, fontSize = 10.5.sp, color = secondaryText)
    }
}

@Composable
private fun ModToggleRow(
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
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
            Text(text = subtitle, fontSize = 11.5.sp, color = secondaryText)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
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
