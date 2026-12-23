package com.telefrost.customui.skin

import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig

data class AppearancePresetMeta(
    val preset: AppearancePreset,
    val titleZh: String,
    val subtitleZh: String,
    val prefersDarkTheme: Boolean
)

/**
 * Pure-Kotlin preset transformations for TeleFrost v2 Appearance Presets:
 * - CUSTOM_DARK_PORTRAIT (flagship personal dark skin: Image 1 global + Image 2 chat, text-first readability)
 * - DEEP_FROST (translucent dark aurora frosted glass)
 * - PURE_BLACK_AMOLED (wallpaper off, true AMOLED pure black canvas)
 * - LIGHT_FROST (bright wallpaper + crisp white translucent glass)
 */
object AppearancePresetPolicy {

    val ALL_PRESETS: List<AppearancePresetMeta> = listOf(
        AppearancePresetMeta(
            preset = AppearancePreset.CUSTOM_DARK_PORTRAIT,
            titleZh = "专属暗夜人像（文字优先 · 高清通透）",
            subtitleZh = "图 1 全局/设置页（30% 压暗 · 高清人像）· 图 2 聊天专属（30% 压暗 + 顶部渐暗）",
            prefersDarkTheme = true
        ),
        AppearancePresetMeta(
            preset = AppearancePreset.DEEP_FROST,
            titleZh = "深邃毛玻璃",
            subtitleZh = "通透深色磨砂卡片 + 1dp 高光边框",
            prefersDarkTheme = true
        ),
        AppearancePresetMeta(
            preset = AppearancePreset.PURE_BLACK_AMOLED,
            titleZh = "纯黑极简",
            subtitleZh = "关闭全局与聊天壁纸 · 纯黑 AMOLED 省电专注",
            prefersDarkTheme = true
        ),
        AppearancePresetMeta(
            preset = AppearancePreset.LIGHT_FROST,
            titleZh = "浅色毛玻璃",
            subtitleZh = "亮色壁纸 + 清爽白色半透明磨砂",
            prefersDarkTheme = false
        )
    )

    fun prefersDarkTheme(preset: AppearancePreset): Boolean = when (preset) {
        AppearancePreset.CUSTOM_DARK_PORTRAIT,
        AppearancePreset.DEEP_FROST,
        AppearancePreset.PURE_BLACK_AMOLED -> true
        AppearancePreset.LIGHT_FROST -> false
    }

    fun applyPreset(current: SkinConfig, preset: AppearancePreset): SkinConfig {
        val preservedUri = current.wallpaper.globalUri?.takeIf { it.isNotBlank() }
            ?: FrostDefaultWallpaper.DEFAULT_URI
        return when (preset) {
            AppearancePreset.CUSTOM_DARK_PORTRAIT -> current.copy(
                id = "preset_custom_dark_portrait",
                name = "专属暗夜人像",
                appearancePreset = AppearancePreset.CUSTOM_DARK_PORTRAIT,
                performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
                wallpaper = current.wallpaper.copy(
                    globalUri = FrostDefaultWallpaper.BUNDLED_GLOBAL_PORTRAIT_URI,
                    chatOverrideUri = FrostDefaultWallpaper.BUNDLED_CHAT_PORTRAIT_URI,
                    darkModeDimming = 0.30f,
                    chatDarkModeDimming = 0.30f,
                    scrimAlpha = 0.08f,
                    autoContrastText = true
                ),
                glass = current.glass.copy(
                    enabled = true,
                    cardBlurRadiusDp = 0,
                    navBlurRadiusDp = 20,
                    surfaceAlpha = 0.48f,
                    borderHighlightEnabled = true,
                    borderHighlightAlpha = 0.28f
                )
            )
            AppearancePreset.DEEP_FROST -> current.copy(
                id = "preset_deep_frost",
                name = "深邃毛玻璃",
                appearancePreset = AppearancePreset.DEEP_FROST,
                performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
                wallpaper = current.wallpaper.copy(
                    globalUri = preservedUri,
                    darkModeDimming = 0.28f,
                    scrimAlpha = 0.22f,
                    autoContrastText = true
                ),
                glass = current.glass.copy(
                    enabled = true,
                    cardBlurRadiusDp = 16,
                    navBlurRadiusDp = 24,
                    surfaceAlpha = 0.44f,
                    borderHighlightEnabled = true,
                    borderHighlightAlpha = 0.30f
                )
            )
            AppearancePreset.PURE_BLACK_AMOLED -> current.copy(
                id = "preset_pure_black",
                name = "纯黑极简",
                appearancePreset = AppearancePreset.PURE_BLACK_AMOLED,
                performanceTier = PerformanceTier.TIER_SOLID,
                wallpaper = current.wallpaper.copy(
                    globalUri = preservedUri,
                    darkModeDimming = 0f,
                    scrimAlpha = 0f,
                    autoContrastText = true
                ),
                glass = current.glass.copy(
                    enabled = false,
                    borderHighlightEnabled = false
                )
            )
            AppearancePreset.LIGHT_FROST -> current.copy(
                id = "preset_light_frost",
                name = "浅色毛玻璃",
                appearancePreset = AppearancePreset.LIGHT_FROST,
                performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
                wallpaper = current.wallpaper.copy(
                    globalUri = preservedUri,
                    darkModeDimming = 0.08f,
                    scrimAlpha = 0.16f,
                    autoContrastText = true
                ),
                glass = current.glass.copy(
                    enabled = true,
                    cardBlurRadiusDp = 16,
                    navBlurRadiusDp = 24,
                    surfaceAlpha = 0.56f,
                    borderHighlightEnabled = true,
                    borderHighlightAlpha = 0.32f
                )
            )
        }.sanitized()
    }
}

/**
 * Pure-Kotlin spacing & row-height calculations for TeleFrost v2's 2 Layout Density Presets:
 * - COMFORTABLE (default): generous card padding, airy list spacing
 * - COMPACT: tighter row heights and padding to show more chats/intel items per screen
 */
object LayoutDensityPolicy {

    const val MIN_COMPACT_DIALOG_HEIGHT_DP: Int = 56
    const val COMFORTABLE_EXTRA_HEIGHT_DP: Int = 4
    const val COMPACT_DELTA_HEIGHT_DP: Int = -12

    fun adjustDialogCellHeightPx(
        density: ListDensity,
        defaultHeightPx: Int,
        oneDpPx: Int
    ): Int {
        if (defaultHeightPx <= 0 || oneDpPx <= 0) return defaultHeightPx
        return when (density) {
            ListDensity.COMPACT -> {
                val minPx = MIN_COMPACT_DIALOG_HEIGHT_DP * oneDpPx
                (defaultHeightPx + COMPACT_DELTA_HEIGHT_DP * oneDpPx).coerceAtLeast(minPx)
            }
            ListDensity.COMFORTABLE -> defaultHeightPx + COMFORTABLE_EXTRA_HEIGHT_DP * oneDpPx
            ListDensity.SPACIOUS -> defaultHeightPx + (COMFORTABLE_EXTRA_HEIGHT_DP + 4) * oneDpPx
        }
    }

    fun cardPaddingDp(density: ListDensity): Int = when (density) {
        ListDensity.COMPACT -> 11
        ListDensity.COMFORTABLE -> 16
        ListDensity.SPACIOUS -> 18
    }

    fun listSpacingDp(density: ListDensity): Int = when (density) {
        ListDensity.COMPACT -> 7
        ListDensity.COMFORTABLE -> 12
        ListDensity.SPACIOUS -> 14
    }

    fun categoryChipHeightDp(density: ListDensity): Float = when (density) {
        ListDensity.COMPACT -> 29f
        ListDensity.COMFORTABLE -> 33f
        ListDensity.SPACIOUS -> 35f
    }
}
