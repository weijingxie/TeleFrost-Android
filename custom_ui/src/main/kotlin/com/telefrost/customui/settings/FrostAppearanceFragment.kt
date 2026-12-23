package com.telefrost.customui.settings

import android.app.Activity
import android.content.Intent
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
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
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.FrostWallpaperCropDialog
import com.telefrost.customui.skin.LayoutDensityPolicy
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
 * Secondary Settings Page 1: 「外观与布局」 (entered strictly from official SettingsActivity).
 *
 * Implements full Phase B specification:
 * - 3 One-Tap Appearance Presets: 深邃毛玻璃 (default) / 纯黑极简 (AMOLED) / 浅色毛玻璃
 * - 2 Layout Density Presets: 舒适宽松版 (default) / 高密度效率版
 * - Global Custom Wallpaper: System gallery picker + interactive aspect cropper + dim/scrim slider
 * - Frosted Glass Fine-Tuning: Glass Alpha, Blur Radius, Card Corner Radius, 1dp Specular Border Toggle
 * - Dock Style & Performance Tier selectors
 *
 * Explicitly excludes custom fonts and custom chat bubble styles per v1 spec.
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
                                performanceTier = if (current.performanceTier == PerformanceTier.TIER_SOLID) {
                                    PerformanceTier.TIER_REALTIME_GLASS
                                } else {
                                    current.performanceTier
                                },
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
        runCatching {
            startActivityForResult(intent, requestCode)
        }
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
        val accent = remember(skin.accent.primaryHex) {
            runCatching { Color(android.graphics.Color.parseColor(skin.accent.primaryHex)) }
                .getOrDefault(Color(0xFF4A90E2))
        }
        val hazeState = remember { HazeState() }
        val cardPad = LayoutDensityPolicy.cardPaddingDp(skin.layout.listDensity).dp
        val itemGap = LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp
        val isPureBlack = skin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED
        val hasBundledGlobal = skin.wallpaper.globalUri == FrostDefaultWallpaper.BUNDLED_GLOBAL_PORTRAIT_URI
        val hasBundledChat = skin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.BUNDLED_CHAT_PORTRAIT_URI
        val hasCustomGlobalPhoto = !skin.wallpaper.globalUri.isNullOrBlank() &&
            skin.wallpaper.globalUri != FrostDefaultWallpaper.DEFAULT_URI && !hasBundledGlobal
        val hasCustomChatPhoto = !skin.wallpaper.chatOverrideUri.isNullOrBlank() && !hasBundledChat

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
                            text = "外观与布局",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "所有调节实时生效于背景壁纸、磨砂卡片与会话列表",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            // Live Glass Preview Card
            item(key = "live_preview") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        Text(
                            text = "实时通透质感预览",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val summary = if (isPureBlack) {
                            "纯黑极简 AMOLED · 全局壁纸已关闭 · 布局：${if (skin.layout.listDensity == ListDensity.COMPACT) "高密度效率" else "舒适宽松"}"
                        } else {
                            "透明度 ${(skin.glass.surfaceAlpha * 100).roundToInt()}% · 模糊 ${skin.glass.cardBlurRadiusDp}dp · 圆角 ${skin.layout.cardCornerRadiusDp}dp · 压暗 ${(skin.wallpaper.darkModeDimming * 100).roundToInt()}%"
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
                                            accent.copy(alpha = if (dark) 0.24f else 0.14f),
                                            Color(0xFF38BDF8).copy(alpha = if (dark) 0.16f else 0.10f)
                                        )
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = if (skin.layout.listDensity == ListDensity.COMPACT) 8.dp else 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "深色磨砂自动透出底层壁纸色彩与柔和轮廓，1dp 高光描边保持精致层次",
                                fontSize = 12.sp,
                                color = primaryText
                            )
                        }
                    }
                }
            }

            // 1. 3 Appearance Presets
            item(key = "appearance_presets") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.Palette, "多外观预设（一键切换）", accent, primaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (meta in AppearancePresetPolicy.ALL_PRESETS) {
                                val selected = skin.appearancePreset == meta.preset
                                SelectablePresetRow(
                                    title = meta.titleZh,
                                    subtitle = meta.subtitleZh,
                                    selected = selected,
                                    dark = dark,
                                    accent = accent,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                            AppearancePresetPolicy.applyPreset(cur, meta.preset)
                                        }
                                        CustomHookBootstrap.getThemeInterceptor()
                                            ?.requestDayNightTheme(meta.prefersDarkTheme)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. 2 Layout Density Presets
            item(key = "layout_density") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.GridView, "多布局密度预设", accent, primaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppearanceChip(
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
                            AppearanceChip(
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
                    }
                }
            }

            // 3. Global Custom Wallpaper + Dimming Slider
            item(key = "wallpaper_section") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.Image, "全局壁纸（消息 / 发现 / 设置及全部二级页）", accent, primaryText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                isPureBlack -> "当前处于「纯黑极简」已隐藏壁纸；选图后将自动恢复暗色磨砂"
                                hasBundledGlobal -> "当前使用专属内置全局人像（图 1），文字第一优先防透字已调优"
                                hasCustomGlobalPhoto -> "已启用相册自定义全局壁纸（可随时重新裁剪或还原）"
                                else -> "当前使用默认「冰川极光」全局壁纸"
                            },
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(accent.copy(alpha = if (dark) 0.30f else 0.16f))
                                    .clickable { launchGalleryPicker(REQ_PICK_GLOBAL_WALLPAPER) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "相册换全局图",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (dark) Color(0x1AFFFFFF) else Color(0x0E0F172A))
                                    .clickable {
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
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = secondaryText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = "还原专属图 1", fontSize = 12.sp, color = secondaryText)
                            }
                        }

                        if (!isPureBlack) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LabeledSlider(
                                title = "全局壁纸压暗强度（防白衬衫透字）",
                                valueLabel = "${(skin.wallpaper.darkModeDimming * 100).roundToInt()}%",
                                value = skin.wallpaper.darkModeDimming.coerceIn(0f, 0.85f),
                                valueRange = 0f..0.85f,
                                accent = accent,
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
                        }
                    }
                }
            }

            // 3B. Chat-Only Dedicated Wallpaper + Independent Dimming Slider
            item(key = "chat_wallpaper_section") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.Image, "聊天窗口专属壁纸（仅应用在聊天页）", accent, primaryText)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = when {
                                isPureBlack -> "纯黑极简模式下聊天背景保持纯黑"
                                hasBundledChat -> "当前使用专属内置双人人像（图 2），保持人像清晰 + 顶部青色灯屏渐暗"
                                hasCustomChatPhoto -> "已启用相册自定义聊天专属壁纸"
                                else -> "当前与全局壁纸保持一致（可单独设置聊天页壁纸）"
                            },
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1.2f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(accent.copy(alpha = if (dark) 0.30f else 0.16f))
                                    .clickable { launchGalleryPicker(REQ_PICK_CHAT_WALLPAPER) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "相册换聊天图",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (dark) Color(0x1AFFFFFF) else Color(0x0E0F172A))
                                    .clickable {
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
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    tint = secondaryText,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(text = "还原专属图 2", fontSize = 12.sp, color = secondaryText)
                            }
                        }

                        if (!isPureBlack) {
                            Spacer(modifier = Modifier.height(12.dp))
                            LabeledSlider(
                                title = "聊天壁纸独立压暗强度",
                                valueLabel = "${(skin.wallpaper.chatDarkModeDimming * 100).roundToInt()}%",
                                value = skin.wallpaper.chatDarkModeDimming.coerceIn(0f, 0.85f),
                                valueRange = 0f..0.85f,
                                accent = accent,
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

            // 4. Frosted Glass Fine-Tuning Sliders
            item(key = "glass_tuning") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.Tune, "磨砂玻璃精细调节", accent, primaryText)
                        Spacer(modifier = Modifier.height(8.dp))

                        LabeledSlider(
                            title = "玻璃不透明度（Alpha）",
                            valueLabel = "${(skin.glass.surfaceAlpha * 100).roundToInt()}%",
                            value = skin.glass.surfaceAlpha.coerceIn(0.15f, 0.85f),
                            valueRange = 0.15f..0.85f,
                            accent = accent,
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
                            title = "磨砂模糊强度（Blur Radius）",
                            valueLabel = "${skin.glass.cardBlurRadiusDp} dp",
                            value = skin.glass.cardBlurRadiusDp.toFloat().coerceIn(0f, 36f),
                            valueRange = 0f..36f,
                            accent = accent,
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
                            accent = accent,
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

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "玻璃边缘 1dp 高光描边",
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText
                                )
                                Text(
                                    text = "为磨砂卡片与悬浮底栏勾勒极细微半透明高亮边框",
                                    fontSize = 11.5.sp,
                                    color = secondaryText
                                )
                            }
                            Switch(
                                checked = skin.glass.borderHighlightEnabled,
                                onCheckedChange = { checked ->
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig { cur ->
                                            cur.copy(glass = cur.glass.copy(borderHighlightEnabled = checked))
                                        }
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 5. Dock Style & Render Tier
            item(key = "dock_and_tier") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(cardPad)) {
                        SectionTitle(Icons.Rounded.AutoAwesome, "底部栏形态与渲染分级", accent, primaryText)
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AppearanceChip(
                                modifier = Modifier.weight(1f),
                                title = "悬浮磨砂胶囊",
                                subtitle = "通透浮岛",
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
                            AppearanceChip(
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
                            for ((tier, label, sub) in tiers) {
                                AppearanceChip(
                                    modifier = Modifier.weight(1f),
                                    title = label,
                                    subtitle = sub,
                                    selected = skin.performanceTier == tier,
                                    dark = dark,
                                    accent = accent,
                                    primaryText = primaryText,
                                    secondaryText = secondaryText
                                ) {
                                    uiScope.launch {
                                        CustomHookBootstrap.requireRepository().updateSkinConfig {
                                            it.copy(
                                                performanceTier = tier,
                                                glass = it.glass.copy(enabled = tier != PerformanceTier.TIER_SOLID)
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

    companion object {
        private const val REQ_PICK_GLOBAL_WALLPAPER = 9921
        private const val REQ_PICK_CHAT_WALLPAPER = 9922
    }
}

@Composable
private fun SectionTitle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    accent: Color,
    primaryText: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(imageVector = icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = title, fontSize = 15.5.sp, fontWeight = FontWeight.Bold, color = primaryText)
    }
}

@Composable
private fun SelectablePresetRow(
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
        dark -> Color(0x16FFFFFF)
        else -> Color(0x0C0F172A)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
            Text(text = subtitle, fontSize = 11.5.sp, color = secondaryText)
        }
        if (selected) {
            Text(
                text = "当前",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = if (dark) Color(0xFF7DD3FC) else accent
            )
        }
    }
}

@Composable
private fun LabeledSlider(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = primaryText, modifier = Modifier.weight(1f))
            Text(text = valueLabel, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = secondaryText.copy(alpha = 0.28f)
            )
        )
    }
}

@Composable
private fun AppearanceChip(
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
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, if (selected) accent else Color.Transparent, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(text = title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
        Text(text = subtitle, fontSize = 11.sp, color = secondaryText)
    }
}
