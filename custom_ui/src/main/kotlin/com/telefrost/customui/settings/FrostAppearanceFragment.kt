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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import org.telegram.ui.ActionBar.Theme

/**
 * Secondary Settings Page 1: 「外观与布局」 (entered strictly from official SettingsActivity).
 * Phase A wires the live dock style & performance tier controls cleanly;
 * Phase B will complete the 3 Appearance Presets (深邃毛玻璃 / 纯黑极简 / 浅色毛玻璃),
 * 2 Layout Density Presets (舒适宽松 / 高密度效率), gallery wallpaper picker + cropper,
 * and real-time Alpha / Blur / Dim / Corner Radius / Highlight Border sliders.
 */
class FrostAppearanceFragment : ComposeHostFragment() {

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val uiScope = rememberCoroutineScope()
        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFBAC8DA) else Color(0xFF475569)
        val accent = remember(skin.accent.primaryHex) {
            runCatching { Color(android.graphics.Color.parseColor(skin.accent.primaryHex)) }
                .getOrDefault(Color(0xFF4A90E2))
        }
        val hazeState = remember { HazeState() }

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
                            text = "外观与布局",
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "深色磨砂玻璃、全局壁纸与多布局预设（Phase B 接入完整滑块与相册选图）",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }

            item(key = "dock_style") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 20.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "底部导航栏形态",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                        }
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
                    }
                }
            }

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
                                text = "磨砂渲染性能分级",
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
                                Triple(PerformanceTier.TIER_SOLID, "纯黑/纯色", "最省电")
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
                                            it.copy(performanceTier = tier)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "phase_b_note") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 18.dp,
                    darkTheme = dark
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "下一阶段（Phase B）即将交付",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "• 3 套一键外观预设：深邃毛玻璃（默认）/ 纯黑极简 AMOLED / 浅色毛玻璃\n• 2 套布局密度预设：舒适宽松版 / 高密度效率版\n• 系统相册选图裁剪 + 压暗、透明度、模糊半径、圆角与 1dp 高光描边滑块",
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
    val border = if (selected) accent else Color.Transparent
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = title,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = primaryText
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = secondaryText
        )
    }
}
