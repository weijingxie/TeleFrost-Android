package com.telefrost.customui.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AccentConfig
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationProviderType
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.nav.AppModePolicy
import com.telefrost.customui.skin.ContrastGuard
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.GlobalWallpaperView
import com.telefrost.customui.skin.LoadedWallpaperState
import com.telefrost.customui.tabs.FrostIconButton
import com.telefrost.customui.tabs.FrostPillChip
import com.telefrost.customui.tabs.FrostSectionCard
import com.telefrost.customui.tabs.FrostTabPanel
import com.telefrost.customui.tabs.frostAccentSwatches
import com.telefrost.customui.tabs.isFrostDark
import com.telefrost.customui.tabs.rememberFrostStatusBarTopPadding
import com.telefrost.customui.theme.parseFrostAccentOrDefault
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.PhotoCropActivity

class AppearanceSettingsFragment : ComposeHostFragment() {
    override fun shouldSuppressTranslateOverlay(): Boolean = true
    private val repository get() = CustomHookBootstrap.requireRepository()

    @Composable
    override fun Content() {
        val config by CustomHookBootstrap.skinConfig.collectAsState()
        val scope = rememberCoroutineScope()
        val dark = isFrostDark()
        val topPadding = rememberFrostStatusBarTopPadding()
        val accent = MaterialTheme.colorScheme.primary

        val update: ((SkinConfig) -> SkinConfig) -> Unit = { transform ->
            scope.launch { repository.updateSkinConfig(transform) }
        }
        val backdropTint = when {
            config.appearancePreset == AppearancePreset.AMOLED -> Color.Black
            config.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI ->
                MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.28f else 0.42f)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.85f else 0.92f)
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(backdropTint)
                .navigationBarsPadding()
        ) {
            SettingsPageTitle(
                title = "外观与布局",
                subtitle = "${config.appearancePreset.label} · 实时预览已开启",
                topPadding = topPadding,
                back = ::finishSettingsPage
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 15.dp, end = 15.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppearancePreview(config, dark)

                // 1. Visual Preset Carousel (6 curated themes)
                FrostSectionCard(
                    title = "外观预设",
                    subtitle = "左右滑动选择整体氛围与磨砂强度",
                    icon = Icons.Rounded.Palette
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppearancePreset.entries.forEach { preset ->
                            val isSelected = config.appearancePreset == preset && preset.dark == isTelegramDarkTheme
                            PresetSwatchCard(
                                preset = preset,
                                selected = isSelected,
                                onClick = {
                                    scope.launch {
                                        repository.updateSkinConfig(preset::applyTo)
                                        val theme = Theme.getTheme(preset.telegramTheme)
                                        if (theme != null && Theme.getActiveTheme() !== theme) {
                                            NotificationCenter.getGlobalInstance().postNotificationName(
                                                NotificationCenter.needSetDayNightTheme, theme, false, null, -1
                                            )
                                        }
                                    }
                                }
                            )
                        }
                    }
                }

                // 2. Accent Color Picker
                FrostSectionCard(
                    title = "主题强调色",
                    subtitle = if (config.accent.useDynamicMaterialYou) "当前跟随系统 Material You 取色" else "当前色值：${config.accent.primaryHex.uppercase()}",
                    icon = Icons.Rounded.Contrast
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostPillChip(
                            label = "跟随系统",
                            selected = config.accent.useDynamicMaterialYou,
                            icon = Icons.Rounded.AutoAwesome,
                            onClick = {
                                update { it.copy(accent = it.accent.copy(useDynamicMaterialYou = true)) }
                            }
                        )
                        frostAccentSwatches.forEach { swatch ->
                            val active = !config.accent.useDynamicMaterialYou &&
                                config.accent.primaryHex.equals(swatch.hex, ignoreCase = true)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        update {
                                            it.copy(
                                                accent = AccentConfig(
                                                    useDynamicMaterialYou = false,
                                                    primaryHex = swatch.hex
                                                ),
                                                frostUiV2Applied = true
                                            )
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch.color)
                                        .border(
                                            width = if (active) 2.5.dp else 1.dp,
                                            color = if (active) Color.White else Color.White.copy(alpha = 0.25f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (active) {
                                        Icon(
                                            Icons.Rounded.Check,
                                            contentDescription = swatch.name,
                                            tint = Color(0xFF061A2B),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Text(
                                    swatch.name,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // 3. Layout Density Cards
                FrostSectionCard(
                    title = "布局密度",
                    subtitle = "切换会话列表与卡片的舒展程度",
                    icon = Icons.Rounded.ViewAgenda
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DensityOptionCard(
                            title = "舒适宽松版",
                            desc = "三行摘要 · 呼吸留白",
                            compactBars = false,
                            selected = config.layout.listDensity != ListDensity.COMPACT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    repository.updateSkinConfig {
                                        it.copy(layout = it.layout.copy(listDensity = ListDensity.COMFORTABLE))
                                    }
                                    SharedConfig.setUseThreeLinesLayout(true)
                                }
                            }
                        )
                        DensityOptionCard(
                            title = "高密度效率版",
                            desc = "紧凑排版 · 一屏更多",
                            compactBars = true,
                            selected = config.layout.listDensity == ListDensity.COMPACT,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                scope.launch {
                                    repository.updateSkinConfig {
                                        it.copy(layout = it.layout.copy(listDensity = ListDensity.COMPACT))
                                    }
                                    SharedConfig.setUseThreeLinesLayout(false)
                                }
                            }
                        )
                    }
                }

                // 4. Global Wallpaper Controls
                FrostSectionCard(
                    title = "全局壁纸",
                    subtitle = "支持自由裁剪与明暗遮罩实时调节",
                    icon = Icons.Rounded.Wallpaper
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrostIconButton(
                            label = "从相册选择",
                            icon = Icons.Rounded.PhotoLibrary,
                            emphasized = true,
                            enabled = config.glass.enabled,
                            onClick = ::selectWallpaper
                        )
                        FrostIconButton(
                            label = "恢复默认壁纸",
                            icon = Icons.Rounded.Restore,
                            enabled = config.glass.enabled,
                            onClick = {
                                val context = parentActivity ?: return@FrostIconButton
                                val uri = if (FrostDefaultWallpaper.hasPersonalWallpapers(context)) {
                                    FrostDefaultWallpaper.PERSONAL_GLOBAL_URI
                                } else FrostDefaultWallpaper.DEFAULT_URI
                                update { it.copy(wallpaper = it.wallpaper.copy(globalUri = uri)) }
                            }
                        )
                    }
                    if (config.glass.enabled) {
                        HorizontalDivider(color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f))
                        PercentSlider("壁纸压暗", config.wallpaper.darkModeDimming) { dimming ->
                            update { it.copy(wallpaper = it.wallpaper.copy(darkModeDimming = dimming)) }
                        }
                        PercentSlider("壁纸遮罩", config.wallpaper.scrimAlpha) { alpha ->
                            update { it.copy(wallpaper = it.wallpaper.copy(scrimAlpha = alpha)) }
                        }
                    } else {
                        Text(
                            "当前处于「纯黑极简」无模糊模式，切换其他毛玻璃预设即可调节壁纸与透光参数。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 5. Frosted Glass Fine-Tuning
                if (config.glass.enabled) {
                    FrostSectionCard(
                        title = "磨砂玻璃参数",
                        subtitle = "细调卡片通透度、模糊与高光描边",
                        icon = Icons.Rounded.BlurOn
                    ) {
                        PercentSlider("玻璃透明度", 1f - config.glass.surfaceAlpha) { transparency ->
                            update { it.copy(glass = it.glass.copy(surfaceAlpha = 1f - transparency)) }
                        }
                        DpSlider("模糊强度", config.glass.cardBlurRadiusDp, 0f..48f) { radius ->
                            update { it.copy(glass = it.glass.copy(cardBlurRadiusDp = radius, navBlurRadiusDp = radius)) }
                        }
                        DpSlider("圆角半径", config.glass.cornerRadiusDp, 0f..36f) { radius ->
                            update { it.copy(glass = it.glass.copy(cornerRadiusDp = radius)) }
                        }
                        HorizontalDivider(color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("边缘高光描边", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text("为磨砂卡片顶部增加冰白折射高光线", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(
                                modifier = Modifier.semantics { contentDescription = "边缘高光描边" },
                                checked = config.glass.borderHighlightAlpha > 0f,
                                onCheckedChange = { enabled ->
                                    update { it.copy(glass = it.glass.copy(borderHighlightAlpha = if (enabled) 0.30f else 0f)) }
                                }
                            )
                        }
                    }
                }

                // 6. Mode, Dock Style & Performance Tier (consolidated from FrostMeFragment)
                FrostSectionCard(
                    title = "形态与底部栏",
                    subtitle = "切换应用形态与导航栏样式，实时生效",
                    icon = Icons.Rounded.DashboardCustomize
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            AppMode.ALL_IN_ONE to "全能 4-Tab",
                            AppMode.READER to "沉浸阅读",
                            AppMode.MINIMALIST to "极简克制"
                        ).forEach { (mode, title) ->
                            FrostPillChip(
                                label = title,
                                selected = config.appMode == mode,
                                onClick = { update { it.copy(appMode = mode) } }
                            )
                        }
                    }
                    Text(
                        AppModePolicy.resolve(config.appMode).descriptionZh,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f))
                    Text("底部导航栏样式", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FrostPillChip(
                            label = "悬浮磨砂胶囊",
                            selected = config.layout.dockStyle == DockStyle.FLOATING_PILL,
                            onClick = { update { it.copy(layout = it.layout.copy(dockStyle = DockStyle.FLOATING_PILL)) } }
                        )
                        FrostPillChip(
                            label = "传统贴底栏",
                            selected = config.layout.dockStyle == DockStyle.CLASSIC_BAR,
                            onClick = { update { it.copy(layout = it.layout.copy(dockStyle = DockStyle.CLASSIC_BAR)) } }
                        )
                    }
                }

                FrostSectionCard(
                    title = "磨砂性能分级",
                    subtitle = "可根据发热与续航灵活切换渲染档位",
                    icon = Icons.Rounded.Speed
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            PerformanceTier.TIER_REALTIME_GLASS to "实时磨砂",
                            PerformanceTier.TIER_STATIC_BLUR to "静态模糊",
                            PerformanceTier.TIER_SOLID to "极速纯色"
                        ).forEach { (tier, title) ->
                            FrostPillChip(
                                label = title,
                                selected = config.performanceTier == tier,
                                onClick = { update { it.copy(performanceTier = tier) } }
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun AppearancePreview(config: SkinConfig, dark: Boolean) {
        val wallpaperFlow = CustomHookBootstrap.getWallpaperCache()?.state
        val state = wallpaperFlow?.collectAsState()?.value ?: LoadedWallpaperState()
        val accent = MaterialTheme.colorScheme.primary
        val profile = remember(config, state.averageLuminance, dark) {
            ContrastGuard.computeBackdropProfile(config, state.averageLuminance, dark, Build.VERSION.SDK_INT)
        }
        val radius = config.glass.cornerRadiusDp.coerceIn(10, 28).dp

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(228.dp)
                .clip(RoundedCornerShape(radius))
                .border(
                    1.dp,
                    if (dark) Color.White.copy(alpha = 0.22f) else Color(0xFF1E3A5F).copy(alpha = 0.14f),
                    RoundedCornerShape(radius)
                )
        ) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = ::GlobalWallpaperView,
                update = { it.applyState(config, state, profile) }
            )
            Column(
                modifier = Modifier.fillMaxSize().padding(12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Mini frosted header
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 14.dp,
                    darkTheme = dark,
                    minimumSurfaceAlpha = if (dark) 0.50f else 0.66f
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(accent, Color(0xFF60A5FA)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("霜", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("清霜电报 · 实时预览", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("当前预设：${config.appearancePreset.label}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.22f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text("在线", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
                        }
                    }
                }

                // Mini incoming + outgoing chat bubbles
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FrostGlassCard(
                        cornerRadius = 13.dp,
                        darkTheme = dark,
                        minimumSurfaceAlpha = if (dark) 0.56f else 0.72f
                    ) {
                        Text(
                            "冰霜毛玻璃质感怎么样？",
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(13.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.72f))
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(13.dp))
                                .padding(horizontal = 11.dp, vertical = 7.dp)
                        ) {
                            Text(
                                "通透又清晰，文字对比度刚刚好 ✨",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (dark) Color(0xFF061A2B) else Color.White
                            )
                        }
                    }
                }

                // Mini floating bottom dock pill
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    FrostGlassCard(
                        cornerRadius = 20.dp,
                        darkTheme = dark,
                        minimumSurfaceAlpha = if (dark) 0.62f else 0.78f
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf("消息", "情报", "发现", "设置").forEachIndexed { idx, label ->
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    fontWeight = if (idx == 3) FontWeight.Bold else FontWeight.Normal,
                                    color = if (idx == 3) accent else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun PresetSwatchCard(
        preset: AppearancePreset,
        selected: Boolean,
        onClick: () -> Unit
    ) {
        val base = remember(preset) { parseFrostAccentOrDefault(preset.previewBaseHex, Color(0xFF0B1626)) }
        val surface = remember(preset) { parseFrostAccentOrDefault(preset.previewSurfaceHex, Color(0xFF18304D)) }
        val swatchAccent = remember(preset) { parseFrostAccentOrDefault(preset.defaultAccentHex, Color(0xFF38BDF8)) }
        val borderColor by animateColorAsState(
            if (selected) swatchAccent else if (isFrostDark()) Color.White.copy(alpha = 0.14f) else Color(0xFF1E3A5F).copy(alpha = 0.14f),
            label = "presetBorder"
        )

        Column(
            modifier = Modifier
                .width(126.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(base)
                .border(if (selected) 2.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
                .clickable(onClick = onClick)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Miniature UI swatch
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Brush.verticalGradient(listOf(surface.copy(alpha = 0.90f), base.copy(alpha = 0.95f))))
                    .border(0.8.dp, Color.White.copy(alpha = if (preset.dark) 0.18f else 0.65f), RoundedCornerShape(10.dp))
                    .padding(7.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.62f)
                            .height(10.dp)
                            .clip(CircleShape)
                            .background(if (preset.dark) Color.White.copy(alpha = 0.22f) else Color(0xFF0F172A).copy(alpha = 0.14f))
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.56f)
                                .height(11.dp)
                                .clip(CircleShape)
                                .background(swatchAccent)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.45f)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(swatchAccent.copy(alpha = 0.35f))
                    )
                }
                if (selected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "已选中",
                        tint = swatchAccent,
                        modifier = Modifier.align(Alignment.TopEnd).size(16.dp)
                    )
                }
            }

            Text(
                preset.label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (preset.dark) Color(0xFFF8FAFC) else Color(0xFF0F172A),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                preset.subtitle,
                fontSize = 10.sp,
                color = if (preset.dark) Color(0xFFCBD5E1) else Color(0xFF475569),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }

    @Composable
    private fun DensityOptionCard(
        title: String,
        desc: String,
        compactBars: Boolean,
        selected: Boolean,
        modifier: Modifier = Modifier,
        onClick: () -> Unit
    ) {
        val dark = isFrostDark()
        val accent = MaterialTheme.colorScheme.primary
        val bg = when {
            selected -> accent.copy(alpha = if (dark) 0.22f else 0.14f)
            dark -> Color.Black.copy(alpha = 0.20f)
            else -> Color.White.copy(alpha = 0.48f)
        }
        val border = when {
            selected -> accent.copy(alpha = 0.72f)
            dark -> Color.White.copy(alpha = 0.12f)
            else -> Color(0xFF1E3A5F).copy(alpha = 0.10f)
        }
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(14.dp))
                .background(bg)
                .border(if (selected) 1.5.dp else 1.dp, border, RoundedCornerShape(14.dp))
                .clickable(onClick = onClick)
                .padding(11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Miniature line rhythm preview
            Column(verticalArrangement = Arrangement.spacedBy(if (compactBars) 3.dp else 6.dp)) {
                repeat(if (compactBars) 3 else 2) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (compactBars) 10.dp else 14.dp)
                                .clip(CircleShape)
                                .background(if (selected) accent.copy(alpha = 0.75f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(if (compactBars) 5.dp else 7.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = if (selected) 0.42f else 0.20f))
                        )
                    }
                }
            }
            Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(desc, fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }

    private fun finishSettingsPage() = finishFragment()

    private fun selectWallpaper() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivityForResult(picker, PICK_WALLPAPER)
        } catch (_: android.content.ActivityNotFoundException) {
            showWallpaperError("找不到可用的相册")
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode != PICK_WALLPAPER || resultCode != Activity.RESULT_OK) return
        val source = data?.data ?: return
        val crop = PhotoCropActivity(Bundle().apply {
            putParcelable("photoUri", source)
            putBoolean("freeform", true)
        })
        crop.setDelegate { bitmap ->
            if (bitmap != null) saveWallpaper(bitmap) else showWallpaperError("未能裁剪这张图片")
        }
        if (!presentFragment(crop)) showWallpaperError("未能打开这张图片")
    }

    private fun saveWallpaper(bitmap: Bitmap) {
        val context = parentActivity?.applicationContext ?: return
        lifecycleScope.launch {
            val directory = File(context.filesDir, "frost_wallpapers")
            var output: File? = null
            var previous: String? = null
            try {
                val uri = withContext(Dispatchers.IO) {
                    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("wallpaper directory")
                    val image = File.createTempFile("wallpaper-", ".jpg", directory)
                    output = image
                    image.outputStream().use {
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) throw IOException("wallpaper image")
                    }
                    Uri.fromFile(image).toString()
                }
                repository.updateSkinConfig {
                    previous = it.wallpaper.globalUri
                    it.copy(wallpaper = it.wallpaper.copy(globalUri = uri))
                }
                output = null
                withContext(Dispatchers.IO) {
                    previous?.let { Uri.parse(it).path }?.let(::File)?.takeIf {
                        it.parentFile == directory && it.name.startsWith("wallpaper-")
                    }?.delete()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                showWallpaperError("未能保存壁纸")
            } finally {
                output?.delete()
            }
        }
    }

    private fun showWallpaperError(text: String) {
        parentActivity?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        const val PICK_WALLPAPER = 13812
    }
}

class AdvancedSettingsFragment : ComposeHostFragment() {
    override fun shouldSuppressTranslateOverlay(): Boolean = true
    @Composable
    override fun Content() {
        val config by CustomHookBootstrap.skinConfig.collectAsState()
        val dark = isFrostDark()
        val topPadding = rememberFrostStatusBarTopPadding()
        val alpha = if (config.glass.enabled && config.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI) {
            if (dark) 0.28f else 0.42f
        } else 0.92f
        val translation by CustomHookBootstrap.translationConfig.collectAsState()
        val scope = rememberCoroutineScope()
        var customAdDraft by remember { mutableStateOf(HardcorePreferences.customAdWords().joinToString(", ")) }
        var cacheCount by remember {
            mutableStateOf(CustomHookBootstrap.getTranslationController()?.getManager()?.cacheEntryCount() ?: 0)
        }
        var testStatus by remember { mutableStateOf<String?>(null) }
        var testRunning by remember { mutableStateOf(false) }
        var apiEndpointDraft by remember(translation.customApiEndpoint) {
            mutableStateOf(translation.customApiEndpoint.orEmpty())
        }
        var apiKeyDraft by remember(translation.customApiKey) {
            mutableStateOf(translation.customApiKey.orEmpty())
        }
        val dividerColor = if (dark) Color.White.copy(alpha = 0.08f) else Color(0xFF1E3A5F).copy(alpha = 0.08f)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = alpha))
                .navigationBarsPadding()
        ) {
            SettingsPageTitle("硬核魔改", "大号护航 · 精准屏蔽 · 幽灵模式 · 全场景翻译", topPadding) { finishFragment() }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 15.dp, end = 15.dp, top = 6.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FrostSectionCard(
                    title = "大号安全护航",
                    subtitle = "降低高频搜群与陌生外链触发风控/诈骗风险",
                    icon = Icons.Rounded.Shield
                ) {
                    HardcoreSwitch(
                        "搜索 8 秒安全冷却",
                        "每次搜群或翻页后自动冷却 8 秒；遇 FloodWait 自动锁定倒计时。",
                        HardcorePreferences.KEY_SEARCH_COOLDOWN
                    )
                    HardcoreSwitch(
                        "陌生邀请与抽奖 Bot 二次确认",
                        "打开 t.me/+ 邀请或抽奖 Bot/群前弹出防诈提醒。",
                        HardcorePreferences.KEY_SAFETY_LINK_CONFIRM
                    )
                    HardcoreSwitch(
                        "双端精准广告/赌博/社工屏蔽",
                        "搜群与情报流同步拦截推广、赌博、社工灰产；明确保留社群、机场导流、正常羊毛/限免/抽奖。",
                        HardcorePreferences.KEY_AD_FILTER_ENABLED
                    )
                    OutlinedTextField(
                        value = customAdDraft,
                        onValueChange = { customAdDraft = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("自定义补充屏蔽词（双端共享）") },
                        placeholder = { Text("逗号或换行分隔") },
                        shape = RoundedCornerShape(14.dp)
                    )
                    FrostIconButton(
                        label = "保存自定义屏蔽词",
                        icon = Icons.Rounded.Check,
                        emphasized = true,
                        onClick = {
                            HardcorePreferences.setCustomAdWordsFromText(customAdDraft)
                            parentActivity?.let { Toast.makeText(it, "已保存自定义屏蔽词", Toast.LENGTH_SHORT).show() }
                        }
                    )
                }

                FrostTabPanel {
                    HardcoreSwitch("防撤回", "已缓存的普通来信可保留并标记。阅后即焚、受保护内容和私密聊天照常处理。", HardcorePreferences.KEY_RETAIN_RECALLED)
                    HorizontalDivider(color = dividerColor)
                    Text("幽灵模式", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    HardcoreSwitch("隐藏已读回执", "普通会话的历史读取仅在本机更新。", HardcorePreferences.KEY_HIDE_READ)
                    HardcoreSwitch("隐藏输入状态", "普通会话中关闭正在输入、录音和上传提示。", HardcorePreferences.KEY_HIDE_TYPING)
                    HardcoreSwitch("隐藏在线更新", "关闭此客户端主动上报在线状态。", HardcorePreferences.KEY_HIDE_ONLINE)
                    HorizontalDivider(color = dividerColor)
                    HardcoreSwitch("隐藏频道赞助广告", "默认开启，重新打开频道后生效。", HardcorePreferences.KEY_HIDE_SPONSORED)
                    HardcoreSwitch("默认无来源转发", "转发预览中仍可调整是否保留来源。", HardcorePreferences.KEY_HIDE_FORWARD_SOURCE)
                }

                FrostSectionCard(
                    title = "全场景翻译引擎",
                    subtitle = "默认译为简体中文，主引擎异常自动降级",
                    icon = Icons.Rounded.Translate
                ) {
                    HardcoreSwitch(
                        "一键翻译",
                        "启用消息翻译、整窗翻译与情报流快捷翻译。",
                        HardcorePreferences.KEY_QUICK_TRANSLATION
                    )
                    val providers = listOf(
                        TranslationProviderType.GOOGLE_FREE to "Google 免密",
                        TranslationProviderType.BING_FREE to "微软免密",
                        TranslationProviderType.TELEGRAM_NATIVE to "TG 原生",
                        TranslationProviderType.DEEPL to "DeepL",
                        TranslationProviderType.OPENAI_COMPATIBLE to "OpenAI",
                        TranslationProviderType.GEMINI to "Gemini"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        providers.forEach { (provider, title) ->
                            FrostPillChip(
                                label = title,
                                selected = translation.provider == provider,
                                onClick = {
                                    scope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(provider = provider) }
                                    }
                                }
                            )
                        }
                    }
                    val needsKey = translation.provider == TranslationProviderType.DEEPL ||
                        translation.provider == TranslationProviderType.OPENAI_COMPATIBLE ||
                        translation.provider == TranslationProviderType.GEMINI
                    if (needsKey) {
                        OutlinedTextField(
                            value = apiEndpointDraft,
                            onValueChange = {
                                apiEndpointDraft = it
                                scope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                        cfg.copy(customApiEndpoint = it.trim().ifEmpty { null })
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("自定义接口地址（可选）") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                        OutlinedTextField(
                            value = apiKeyDraft,
                            onValueChange = {
                                apiKeyDraft = it
                                scope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig { cfg ->
                                        cfg.copy(customApiKey = it.trim().ifEmpty { null })
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("API Key（仅存本机）") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )
                    }
                    Text("输入框发送双向译目标语种", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("en" to "英文", "ja" to "日文", "ko" to "韩文", "ru" to "俄文").forEach { (code, name) ->
                            FrostPillChip(
                                label = name,
                                selected = translation.inputTranslateTarget.equals(code, ignoreCase = true),
                                onClick = {
                                    scope.launch {
                                        CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(inputTranslateTarget = code) }
                                    }
                                }
                            )
                        }
                    }
                    HorizontalDivider(color = dividerColor)
                    TranslationSwitch("气泡双语对照（保留原文）", "关闭则直接覆盖原文", translation.keepOriginalText) { checked ->
                        scope.launch { CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(keepOriginalText = checked) } }
                    }
                    TranslationSwitch("输入框「译」键与 Bot 汉化", "输入时显示快捷译键并汉化按钮", translation.showInlineTranslateButton) { checked ->
                        scope.launch { CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(showInlineTranslateButton = checked) } }
                    }
                    TranslationSwitch("官方英文页悬浮「译」层", "仅在未汉化官方二级页显示", translation.showUiFallbackTranslateButton) { checked ->
                        scope.launch { CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(showUiFallbackTranslateButton = checked) } }
                    }
                    TranslationSwitch("OpenCC 繁简自动转换", "自动将繁体内容转为简体中文", translation.enableOpenCC) { checked ->
                        scope.launch { CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(enableOpenCC = checked) } }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FrostIconButton(
                            label = if (testRunning) "测试中…" else "实时测试",
                            icon = Icons.Rounded.Translate,
                            emphasized = true,
                            enabled = !testRunning,
                            onClick = {
                                val mgr = CustomHookBootstrap.getTranslationController()?.getManager() ?: return@FrostIconButton
                                testRunning = true
                                testStatus = "正在连接翻译引擎…"
                                scope.launch {
                                    val res = mgr.translate("Hello from TeleFrost!", translation, account = currentAccount)
                                    testRunning = false
                                    cacheCount = mgr.cacheEntryCount()
                                    testStatus = res.fold(
                                        onSuccess = { "✓ [${it.providerUsed.name}] ${it.translatedText}" },
                                        onFailure = { "✗ 失败：${it.message}" }
                                    )
                                }
                            }
                        )
                        FrostIconButton(
                            label = "清缓存 ($cacheCount)",
                            icon = Icons.Rounded.DeleteOutline,
                            onClick = {
                                CustomHookBootstrap.getTranslationController()?.getManager()?.clearAllCaches()
                                cacheCount = 0
                                testStatus = "已清空本地 SQLite 翻译缓存"
                            }
                        )
                    }
                    if (!testStatus.isNullOrBlank()) {
                        Text(testStatus!!, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider(color = dividerColor)
                    Text("账号容量", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("最多可添加 20 个账号", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun TranslationSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun HardcoreSwitch(title: String, description: String, key: String) {
    var checked by remember(key) { mutableStateOf(HardcorePreferences.enabled(key)) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            modifier = Modifier.semantics { contentDescription = title },
            onCheckedChange = { enabled ->
                HardcorePreferences.set(key, enabled)
                checked = enabled
            }
        )
    }
}

@Composable
private fun SettingsPageTitle(
    title: String,
    subtitle: String? = null,
    topPadding: androidx.compose.ui.unit.Dp,
    back: () -> Unit
) {
    val dark = isFrostDark()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 16.dp, top = topPadding + 10.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (dark) Color.White.copy(alpha = 0.12f) else Color(0xFF0F172A).copy(alpha = 0.07f))
                .border(
                    1.dp,
                    if (dark) Color.White.copy(alpha = 0.18f) else Color(0xFF1E3A5F).copy(alpha = 0.12f),
                    CircleShape
                )
                .clickable(onClick = back),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.ChevronLeft,
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PercentSlider(label: String, value: Float, onCommit: (Float) -> Unit) {
    SettingSlider(label, value, 0f..1f, { "${(it * 100).roundToInt()}%" }, onCommit)
}

@Composable
private fun DpSlider(label: String, value: Int, range: ClosedFloatingPointRange<Float>, onCommit: (Int) -> Unit) {
    SettingSlider(label, value.toFloat(), range, { "${it.roundToInt()} dp" }) { onCommit(it.roundToInt()) }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onCommit: (Float) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    val accent = MaterialTheme.colorScheme.primary
    val dark = isFrostDark()
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.copy(alpha = if (dark) 0.20f else 0.14f))
                    .padding(horizontal = 9.dp, vertical = 2.dp)
            ) {
                Text(format(draft), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = accent)
            }
        }
        Slider(
            modifier = Modifier.semantics { contentDescription = label },
            value = draft,
            valueRange = range,
            onValueChange = { draft = it },
            onValueChangeFinished = { onCommit(draft) },
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = if (dark) Color.White.copy(alpha = 0.14f) else Color(0xFF1E3A5F).copy(alpha = 0.14f)
            )
        )
    }
}
