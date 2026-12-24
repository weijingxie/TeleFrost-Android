package com.telefrost.customui.settings

import android.app.Activity
import android.content.Intent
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.AppearancePresetPolicy
import com.telefrost.customui.skin.FrostAccentPreset
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.FrostWallpaperCropDialog
import com.telefrost.customui.skin.LayoutDensityPolicy
import com.telefrost.customui.skin.rememberFrostAccent
import com.telefrost.customui.ui.FrostOptionChip
import com.telefrost.customui.ui.FrostSectionTitle
import com.telefrost.customui.ui.FrostToggleRow
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.telegram.ui.ActionBar.Theme
import kotlin.math.roundToInt

/**
 * Streamlined Secondary Settings Page 1: 「外观与布局」.
 * - Prominent 7-Color Global Theme Swatch Selector (Blue / Cyan / Purple / Pink / Red / Green / Amber)
 *   syncing Compose UI, Bottom Dock, Tab 1 Capsules AND native Telegram accents with zero restart
 * - 4 Appearance Presets (Personal Dark Portrait / Deep Frost / Pure Black AMOLED / Light Frost)
 * - 2 Layout Density Presets (Comfortable / Compact)
 * - Unified Global + Chat Wallpaper Management card (merged, compact)
 * - Frosted Glass Fine-Tuning Sliders & Bottom Dock Style
 * Redundant Performance Tier buttons were removed (handled cleanly by presets & blur slider).
 */
class FrostAppearanceFragment : ComposeHostFragment() {

    private val pickerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onFragmentDestroy() {
        pickerScope.cancel()
        super.onFragmentDestroy()
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        val uri = data?.data ?: return
        val activity = getParentActivity() ?: return

        when (requestCode) {
            REQ_PICK_GLOBAL_WALLPAPER -> {
                FrostWallpaperCropDialog.show(
                    activity = activity,
                    sourceUri = uri,
                    scope = pickerScope,
                    titleText = "裁剪全局壁纸（列表 / 设置页）",
                    filePrefix = "custom_global_"
                ) { savedFileUri ->
                    pickerScope.launch {
                        CustomHookBootstrap.requireRepository().updateSkinConfig { current ->
                            val nextPreset = if (current.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED) {
                                AppearancePreset.CUSTOM_DARK_PORTRAIT
                            } else {
                                current.appearancePreset
                            }
                            current.copy(
                                appearancePreset = nextPreset,
                                performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
                                glass = current.glass.copy(enabled = true),
                                wallpaper = current.wallpaper.copy(globalUri = savedFileUri)
                            )
                        }
                    }
                }
            }
            REQ_PICK_CHAT_WALLPAPER -> {
                FrostWallpaperCropDialog.show(
                    activity = activity,
                    sourceUri = uri,
                    scope = pickerScope,
                    titleText = "裁剪聊天页专属壁纸",
                    filePrefix = "custom_chat_"
                ) { savedFileUri ->
                    pickerScope.launch {
                        CustomHookBootstrap.requireRepository().updateSkinConfig { current ->
                            current.copy(
                                wallpaper = current.wallpaper.copy(chatOverrideUri = savedFileUri)
                            )
                        }
                    }
                }
            }
        }
    }

    private fun launchGalleryPicker(requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
        }
        runCatching { startActivityForResult(intent, requestCode) }
    }

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val uiScope = rememberCoroutineScope()
        val dark = remember(skin) {
            skin.appearancePreset != AppearancePreset.LIGHT_FROST &&
                runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFBAC8DA) else Color(0xFF475569)
        val accent = rememberFrostAccent(skin, dark)
        val hazeState = remember { HazeState() }
        val cardPad = LayoutDensityPolicy.cardPaddingDp(skin.layout.listDensity).dp
        val itemGap = LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp
        val isPureBlack = skin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED
        val hasBundledGlobal = skin.wallpaper.globalUri == FrostDefaultWallpaper.BUNDLED_GLOBAL_PORTRAIT_URI
        val hasBundledChat = skin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.BUNDLED_CHAT_PORTRAIT_URI

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(itemGap)
        ) {
            // Header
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
                            text = "外观与布局",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "7 色全局主题 · 壁纸 · 磨砂玻璃 · 密度实时热切",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // Live Preview Card
            item(key = "live_preview") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "实时质感预览",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(accent.selectedBg)
                                    .border(1.dp, accent.borderTint, RoundedCornerShape(99.dp))
                                    .padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = accent.preset.labelZh,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent.foregroundTint
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        val summary = if (isPureBlack) {
                            "纯黑极简 AMOLED · 壁纸已关闭 · ${if (skin.layout.listDensity == ListDensity.COMPACT) "高密度" else "舒适"}布局"
                        } else {
                            "透明 ${(skin.glass.surfaceAlpha * 100).roundToInt()}% · 模糊 ${skin.glass.cardBlurRadiusDp}dp · 圆角 ${skin.layout.cardCornerRadiusDp}dp · 压暗 ${(skin.wallpaper.darkModeDimming * 100).roundToInt()}%"
                        }
                        Text(text = summary, fontSize = 12.sp, color = secondaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(skin.layout.cardCornerRadiusDp.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            accent.primary.copy(alpha = if (dark) 0.30f else 0.16f),
                                            accent.bright.copy(alpha = if (dark) 0.14f else 0.08f)
                                        )
                                    )
                                )
                                .border(
                                    1.dp,
                                    accent.borderTint.copy(alpha = 0.45f),
                                    RoundedCornerShape(skin.layout.cardCornerRadiusDp.dp)
                                )
                                .padding(
                                    horizontal = 12.dp,
                                    vertical = if (skin.layout.listDensity == ListDensity.COMPACT) 8.dp else 11.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "底栏、胶囊、按钮、未读角标与开关均已随「${accent.preset.labelZh}」实时联动",
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }
                    }
                }
            }

            // 1. 7-Color Global Theme Accent Selector
            item(key = "accent_color_swatches") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        FrostSectionTitle(Icons.Rounded.ColorLens, "主题强调色（全局实时切换）", accent, primaryText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "一键同步 FrostGram 全界面与 Telegram 原生开关、角标、链接色",
                            fontSize = 11.5.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            for (preset in FrostAccentPreset.entries) {
                                val swatchColor = remember(preset.primaryHex) {
                                    Color(android.graphics.Color.parseColor(preset.primaryHex))
                                }
                                val selected = !skin.accent.useDynamicMaterialYou &&
                                    skin.accent.primaryHex.equals(preset.primaryHex, ignoreCase = true)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            uiScope.launch {
                                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                                    cur.copy(
                                                        accent = cur.accent.copy(
                                                            primaryHex = preset.primaryHex,
                                                            useDynamicMaterialYou = false
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                                                shape = CircleShape
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (selected) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "已选中",
                                                tint = Color.White,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(5.dp))
                                    Text(
                                        text = preset.labelZh,
                                        fontSize = 11.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) accent.foregroundTint else secondaryText
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        FrostToggleRow(
                            title = "跟随系统壁纸动态取色（Material You）",
                            subtitle = "关闭时优先使用上方所选固定主题色（Android 12+）",
                            checked = skin.accent.useDynamicMaterialYou,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { enabled ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                    cur.copy(accent = cur.accent.copy(useDynamicMaterialYou = enabled))
                                }
                            }
                        }
                    }
                }
            }

            // 2. Appearance Presets
            item(key = "appearance_presets") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        FrostSectionTitle(Icons.Rounded.Palette, "多外观预设", accent, primaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (meta in AppearancePresetPolicy.ALL_PRESETS) {
                                val selected = skin.appearancePreset == meta.preset
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            when {
                                                selected -> accent.selectedBg
                                                dark -> Color(0x16FFFFFF)
                                                else -> Color(0x0C0F172A)
                                            }
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accent.borderTint else Color.Transparent,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            uiScope.launch {
                                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                                    AppearancePresetPolicy.applyPreset(cur, meta.preset)
                                                }
                                                CustomHookBootstrap.getThemeInterceptor()
                                                    ?.requestDayNightTheme(meta.prefersDarkTheme)
                                            }
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = meta.titleZh,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = primaryText
                                        )
                                        Text(
                                            text = meta.subtitleZh,
                                            fontSize = 11.5.sp,
                                            color = secondaryText
                                        )
                                    }
                                    if (selected) {
                                        Text(
                                            text = "当前",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = accent.foregroundTint
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Layout Density & Bottom Dock Style (merged compactly)
            item(key = "layout_and_dock") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        FrostSectionTitle(Icons.Rounded.GridView, "布局密度与底部栏", accent, primaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FrostOptionChip(
                                modifier = Modifier.weight(1f),
                                title = "舒适宽松版",
                                subtitle = "默认 · 呼吸感留白",
                                selected = skin.layout.listDensity != ListDensity.COMPACT,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig {
                                        it.copy(layout = it.layout.copy(listDensity = ListDensity.COMFORTABLE))
                                    }
                                }
                            }
                            FrostOptionChip(
                                modifier = Modifier.weight(1f),
                                title = "高密度效率版",
                                subtitle = "紧凑行距 · 同屏更多",
                                selected = skin.layout.listDensity == ListDensity.COMPACT,
                                dark = dark,
                                accent = accent,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig {
                                        it.copy(layout = it.layout.copy(listDensity = ListDensity.COMPACT))
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            FrostOptionChip(
                                modifier = Modifier.weight(1f),
                                title = "悬浮磨砂胶囊",
                                subtitle = "通透浮岛底栏",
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
                            FrostOptionChip(
                                modifier = Modifier.weight(1f),
                                title = "传统贴底栏",
                                subtitle = "全宽贴合",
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

            // 4. Unified Wallpaper Management Card (Global 图 1 + Chat 图 2 merged!)
            item(key = "unified_wallpapers") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        FrostSectionTitle(Icons.Rounded.Image, "双图壁纸管理", accent, primaryText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (isPureBlack) {
                                "纯黑极简模式下壁纸已隐藏；从相册选图将自动切回暗夜磨砂"
                            } else {
                                "全局：${if (hasBundledGlobal) "专属图 1" else "自定义/默认"}  ·  聊天专属：${if (hasBundledChat) "专属图 2" else "自定义/跟随全局"}"
                            },
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        // Global wallpaper row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WallpaperActionBtn(
                                modifier = Modifier.weight(1.2f),
                                label = "换全局图（列表/设置）",
                                bg = accent.softContainer,
                                textColor = primaryText,
                                onClick = { launchGalleryPicker(REQ_PICK_GLOBAL_WALLPAPER) }
                            )
                            WallpaperResetBtn(
                                modifier = Modifier.weight(0.85f),
                                label = "还原图 1",
                                dark = dark,
                                tint = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                        cur.copy(
                                            wallpaper = cur.wallpaper.copy(
                                                globalUri = FrostDefaultWallpaper.BUNDLED_GLOBAL_PORTRAIT_URI
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Chat-only wallpaper row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WallpaperActionBtn(
                                modifier = Modifier.weight(1.2f),
                                label = "换聊天图（仅聊天页）",
                                bg = accent.softContainer,
                                textColor = primaryText,
                                onClick = { launchGalleryPicker(REQ_PICK_CHAT_WALLPAPER) }
                            )
                            WallpaperResetBtn(
                                modifier = Modifier.weight(0.85f),
                                label = "还原图 2",
                                dark = dark,
                                tint = secondaryText
                            ) {
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                        cur.copy(
                                            wallpaper = cur.wallpaper.copy(
                                                chatOverrideUri = FrostDefaultWallpaper.BUNDLED_CHAT_PORTRAIT_URI
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        if (!isPureBlack) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LabeledSlider(
                                title = "全局壁纸压暗强度",
                                valueLabel = "${(skin.wallpaper.darkModeDimming * 100).roundToInt()}%",
                                value = skin.wallpaper.darkModeDimming.coerceIn(0f, 0.85f),
                                valueRange = 0f..0.85f,
                                accentColor = accent.primary,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { v ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                        cur.copy(
                                            wallpaper = cur.wallpaper.copy(
                                                darkModeDimming = v,
                                                scrimAlpha = (v * 0.25f).coerceIn(0.04f, 0.28f)
                                            )
                                        )
                                    }
                                }
                            }
                            LabeledSlider(
                                title = "聊天壁纸独立压暗",
                                valueLabel = "${(skin.wallpaper.chatDarkModeDimming * 100).roundToInt()}%",
                                value = skin.wallpaper.chatDarkModeDimming.coerceIn(0f, 0.85f),
                                valueRange = 0f..0.85f,
                                accentColor = accent.primary,
                                primaryText = primaryText,
                                secondaryText = secondaryText
                            ) { v ->
                                uiScope.launch {
                                    CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                        cur.copy(wallpaper = cur.wallpaper.copy(chatDarkModeDimming = v))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Frosted Glass Fine-Tuning Sliders
            item(key = "glass_tuning") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        FrostSectionTitle(Icons.Rounded.Tune, "磨砂玻璃精细调节", accent, primaryText)
                        Spacer(modifier = Modifier.height(8.dp))

                        LabeledSlider(
                            title = "玻璃不透明度（Alpha）",
                            valueLabel = "${(skin.glass.surfaceAlpha * 100).roundToInt()}%",
                            value = skin.glass.surfaceAlpha.coerceIn(0.15f, 0.85f),
                            valueRange = 0.15f..0.85f,
                            accentColor = accent.primary,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { v ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                    cur.copy(glass = cur.glass.copy(surfaceAlpha = v))
                                }
                            }
                        }

                        LabeledSlider(
                            title = "磨砂模糊强度（0dp 高清无糊）",
                            valueLabel = "${skin.glass.cardBlurRadiusDp} dp",
                            value = skin.glass.cardBlurRadiusDp.toFloat().coerceIn(0f, 36f),
                            valueRange = 0f..36f,
                            accentColor = accent.primary,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { v ->
                            val dpVal = v.roundToInt()
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                    cur.copy(
                                        glass = cur.glass.copy(
                                            cardBlurRadiusDp = dpVal,
                                            navBlurRadiusDp = (dpVal + 8).coerceIn(0, 44)
                                        )
                                    )
                                }
                            }
                        }

                        LabeledSlider(
                            title = "卡片与容器圆角半径",
                            valueLabel = "${skin.layout.cardCornerRadiusDp} dp",
                            value = skin.layout.cardCornerRadiusDp.toFloat().coerceIn(4f, 28f),
                            valueRange = 4f..28f,
                            accentColor = accent.primary,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { v ->
                            val r = v.roundToInt()
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                    cur.copy(layout = cur.layout.copy(cardCornerRadiusDp = r))
                                }
                            }
                        }

                        FrostToggleRow(
                            title = "玻璃边缘 1dp 高光描边",
                            subtitle = "为磨砂卡片与悬浮底栏勾勒微半透明高光边框",
                            checked = skin.glass.borderHighlightEnabled,
                            accent = accent,
                            primaryText = primaryText,
                            secondaryText = secondaryText
                        ) { checked ->
                            uiScope.launch {
                                CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                    cur.copy(glass = cur.glass.copy(borderHighlightEnabled = checked))
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (dark) Color(0x16FFFFFF) else Color(0x0C0F172A))
                                .clickable {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                            AppearancePresetPolicy.applyPreset(cur, AppearancePreset.CUSTOM_DARK_PORTRAIT)
                                                .copy(accent = cur.accent.copy(primaryHex = FrostAccentPreset.BLUE.primaryHex, useDynamicMaterialYou = false))
                                        }
                                        CustomHookBootstrap.getThemeInterceptor()?.requestDayNightTheme(wantDark = true)
                                    }
                                }
                                .padding(vertical = 9.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = accent.foregroundTint,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "一键恢复推荐暗夜人像与极光蓝",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val REQ_PICK_GLOBAL_WALLPAPER = 9921
        private const val REQ_PICK_CHAT_WALLPAPER = 9922
    }
}

@Composable
private fun WallpaperActionBtn(
    modifier: Modifier,
    label: String,
    bg: Color,
    textColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = textColor
        )
    }
}

@Composable
private fun WallpaperResetBtn(
    modifier: Modifier,
    label: String,
    dark: Boolean,
    tint: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (dark) Color(0x1AFFFFFF) else Color(0x0E0F172A))
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 12.sp, color = tint)
    }
}

@Composable
private fun LabeledSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    primaryText: Color,
    secondaryText: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, fontSize = 12.8.sp, color = primaryText, modifier = Modifier.weight(1f))
            Text(text = valueLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = secondaryText)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor
            )
        )
    }
}
