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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Translate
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.TranslationProviderType
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.LoginActivity

/**
 * Secondary Settings Page 2: 「硬核魔改」 (entered strictly from official SettingsActivity).
 * - Multi-Account 20-slot status & Add Account launcher (LIVE in Phase A!)
 * - One-Tap Translation Engine (clean default Google/Bing + collapsible Advanced Translation section, LIVE!)
 * - Anti-Recall / Ghost Mode / Remove Sponsored Ads / Forward Without Quote (completes in Phase C!)
 */
class FrostHardcoreModsFragment : ComposeHostFragment() {

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val translationCfg by CustomHookBootstrap.translationConfig.collectAsState()
        val uiScope = rememberCoroutineScope()
        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFBAC8DA) else Color(0xFF475569)
        val accent = remember(skin.accent.primaryHex) {
            runCatching { Color(android.graphics.Color.parseColor(skin.accent.primaryHex)) }
                .getOrDefault(Color(0xFF4A90E2))
        }
        val hazeState = remember { HazeState() }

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

        val activeAccountCount = remember { runCatching { UserConfig.getActivatedAccountsCount() }.getOrDefault(1) }
        val maxAccountCount = remember { runCatching { UserConfig.getMaxAccountCount() }.getOrDefault(20) }

        LaunchedEffect(Unit) {
            cacheCount = CustomHookBootstrap.getTranslationController()?.getManager()?.cacheEntryCount() ?: 0
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            text = "所有能力均按最小侵入钩子隔离，可随时独立开关",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // 1. Multi-Account 20-Slot Expansion (LIVE!)
            item(key = "multi_account") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Groups,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "多账号数量上限突破",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "$activeAccountCount / $maxAccountCount",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dark) Color(0xFF7DD3FC) else accent
                            )
                        }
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

            // 2. One-Tap Translation Engine (Stage 4 preserved cleanly: compact default + collapsible Advanced)
            item(key = "translation") {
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
                                text = "一键翻译（免密开箱即用）",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "默认内置 Google 与微软 Bing 免密接口并支持失败自动回退，适配单条消息、整窗、输入框与 Bot 按钮。",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ModChip(
                                modifier = Modifier.weight(1f),
                                title = "Google 免密",
                                subtitle = "默认推荐",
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
                            ModChip(
                                modifier = Modifier.weight(1f),
                                title = "微软 Bing 免密",
                                subtitle = "自动兜底",
                                selected = translationCfg.provider == TranslationProviderType.BING_FREE,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig {
                                        it.copy(provider = TranslationProviderType.BING_FREE)
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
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
                                    Triple(TranslationProviderType.TELEGRAM_NATIVE, "TG 原生", "官方"),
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

            // 3. Phase C Hardcore Mods Preview
            item(key = "phase_c_preview") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 18.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Phase C 硬核魔改项（即将接入）",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "• 防撤回（全场景私聊/群组/频道持久化 + 低调「已撤回」标识）\n• 幽灵模式（隐藏已读回执 / 隐藏输入录音状态 / 进窗不上线）\n• 去除频道官方赞助广告（Sponsored Messages）\n• 无来源转发（默认开启 + 转发页单次开关 + 情报流联动）",
                            fontSize = 12.5.sp,
                            lineHeight = 19.sp,
                            color = secondaryText
                        )
                    }
                }
            }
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
