package com.telefrost.customui.config

import kotlinx.serialization.Serializable

@Serializable
enum class AppearancePreset(
    val label: String,
    val telegramTheme: String,
    val dark: Boolean,
    val subtitle: String,
    val previewBaseHex: String,
    val previewSurfaceHex: String,
    val defaultAccentHex: String
) {
    FROST_DARK(
        label = "深邃毛玻璃",
        telegramTheme = "Dark Blue",
        dark = true,
        subtitle = "冰青透感 · 深邃护眼",
        previewBaseHex = "#0B1626",
        previewSurfaceHex = "#18304D",
        defaultAccentHex = "#38BDF8"
    ),
    GLACIER_BLUE(
        label = "冰川极光",
        telegramTheme = "Dark Blue",
        dark = true,
        subtitle = "冷冽青蓝 · 清透层次",
        previewBaseHex = "#082032",
        previewSurfaceHex = "#134260",
        defaultAccentHex = "#22D3EE"
    ),
    MIDNIGHT_VIOLET(
        label = "星夜紫幕",
        telegramTheme = "Night",
        dark = true,
        subtitle = "靛紫氛围 · 柔光磨砂",
        previewBaseHex = "#141226",
        previewSurfaceHex = "#28214A",
        defaultAccentHex = "#A78BFA"
    ),
    AMOLED(
        label = "纯黑极简",
        telegramTheme = "Night",
        dark = true,
        subtitle = "极致省电 · 纯黑无糊",
        previewBaseHex = "#000000",
        previewSurfaceHex = "#11161E",
        defaultAccentHex = "#60A5FA"
    ),
    FROST_LIGHT(
        label = "浅色毛玻璃",
        telegramTheme = "Day",
        dark = false,
        subtitle = "明净日间 · 冰透白底",
        previewBaseHex = "#DFEEFA",
        previewSurfaceHex = "#FFFFFF",
        defaultAccentHex = "#0284C7"
    ),
    MIST_DAY(
        label = "霜白柔光",
        telegramTheme = "Day",
        dark = false,
        subtitle = "柔和淡青 · 清新阅读",
        previewBaseHex = "#E1F2EE",
        previewSurfaceHex = "#F7FFFD",
        defaultAccentHex = "#0D9488"
    );

    fun applyTo(skin: SkinConfig): SkinConfig = when (this) {
        FROST_DARK -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0.36f, scrimAlpha = 0.26f),
            glass = GlassConfig(
                enabled = true,
                navBlurRadiusDp = 24,
                cardBlurRadiusDp = 12,
                surfaceAlpha = 0.56f,
                borderHighlightAlpha = 0.30f,
                cornerRadiusDp = 20
            ),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
        GLACIER_BLUE -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0.28f, scrimAlpha = 0.22f),
            glass = GlassConfig(
                enabled = true,
                navBlurRadiusDp = 28,
                cardBlurRadiusDp = 16,
                surfaceAlpha = 0.48f,
                borderHighlightAlpha = 0.38f,
                cornerRadiusDp = 22
            ),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
        MIDNIGHT_VIOLET -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0.42f, scrimAlpha = 0.30f),
            glass = GlassConfig(
                enabled = true,
                navBlurRadiusDp = 26,
                cardBlurRadiusDp = 14,
                surfaceAlpha = 0.54f,
                borderHighlightAlpha = 0.32f,
                cornerRadiusDp = 20
            ),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
        AMOLED -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_SOLID,
            glass = skin.glass.copy(enabled = false),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
        FROST_LIGHT -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0f, scrimAlpha = 0.14f),
            glass = GlassConfig(
                enabled = true,
                navBlurRadiusDp = 24,
                cardBlurRadiusDp = 12,
                surfaceAlpha = 0.64f,
                borderHighlightAlpha = 0.45f,
                cornerRadiusDp = 20
            ),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
        MIST_DAY -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0f, scrimAlpha = 0.18f),
            glass = GlassConfig(
                enabled = true,
                navBlurRadiusDp = 26,
                cardBlurRadiusDp = 14,
                surfaceAlpha = 0.68f,
                borderHighlightAlpha = 0.42f,
                cornerRadiusDp = 22
            ),
            accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = defaultAccentHex),
            frostUiV2Applied = true
        )
    }
}

@Serializable
enum class AppMode {
    MINIMALIST,
    ALL_IN_ONE,
    READER
}

@Serializable
enum class PerformanceTier {
    TIER_SOLID,
    TIER_STATIC_BLUR,
    TIER_REALTIME_GLASS
}

@Serializable
enum class DockStyle {
    FLOATING_PILL,
    CLASSIC_BAR
}

/**
 * Reserved for future bubble renderer integration (not yet wired to ChatActivity).
 * Kept in SkinConfig for JSON schema v1 backwards compatibility.
 */
@Serializable
enum class BubbleStyle {
    GLASS_ROUNDED,
    NATIVE_CLASSIC,
    SOFT_FLAT
}

/**
 * Reserved for future avatar shape integration (not yet wired to list renderers).
 * Kept in SkinConfig for JSON schema v1 backwards compatibility.
 */
@Serializable
enum class AvatarShape {
    ROUNDED_SQUARE,
    CIRCLE
}

@Serializable
enum class ListDensity {
    COMPACT,
    COMFORTABLE,
    SPACIOUS
}

@Serializable
data class WallpaperConfig(
    val globalUri: String? = "local://wallpapers/bg_main.webp",
    val chatOverrideUri: String? = null,
    val darkModeDimming: Float = 0.35f,
    val scrimAlpha: Float = 0.28f,
    val autoContrastText: Boolean = true
) {
    fun sanitized(): WallpaperConfig = copy(
        darkModeDimming = darkModeDimming.coerceIn(0f, 1f),
        scrimAlpha = scrimAlpha.coerceIn(0f, 1f)
    )
}

@Serializable
data class GlassConfig(
    val enabled: Boolean = true,
    val navBlurRadiusDp: Int = 24,
    val cardBlurRadiusDp: Int = 12,
    val surfaceAlpha: Float = 0.55f,
    val borderHighlightAlpha: Float = 0.25f,
    val cornerRadiusDp: Int = 18
) {
    fun sanitized(): GlassConfig = copy(
        navBlurRadiusDp = navBlurRadiusDp.coerceIn(0, 64),
        cardBlurRadiusDp = cardBlurRadiusDp.coerceIn(0, 64),
        surfaceAlpha = surfaceAlpha.coerceIn(0f, 1f),
        borderHighlightAlpha = borderHighlightAlpha.coerceIn(0f, 1f),
        cornerRadiusDp = cornerRadiusDp.coerceIn(0, 36)
    )
}

@Serializable
data class AccentConfig(
    val useDynamicMaterialYou: Boolean = true,
    val primaryHex: String = "#4A90E2"
) {
    fun sanitized(): AccentConfig = copy(
        primaryHex = if (HEX_COLOR_REGEX.matches(primaryHex)) primaryHex else "#4A90E2"
    )

    private companion object {
        val HEX_COLOR_REGEX = Regex("^#([0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    }
}

@Serializable
data class LayoutConfig(
    val dockStyle: DockStyle = DockStyle.FLOATING_PILL,
    val bubbleStyle: BubbleStyle = BubbleStyle.GLASS_ROUNDED,
    val bubbleCornerRadiusDp: Int = 18,
    val bubbleMaxWidthRatio: Float = 0.78f,
    val avatarShape: AvatarShape = AvatarShape.ROUNDED_SQUARE,
    val listDensity: ListDensity = ListDensity.COMFORTABLE
) {
    fun sanitized(): LayoutConfig = copy(
        bubbleCornerRadiusDp = bubbleCornerRadiusDp.coerceIn(0, 32),
        bubbleMaxWidthRatio = bubbleMaxWidthRatio.coerceIn(0.50f, 0.95f)
    )
}

@Serializable
data class SkinAssetsConfig(
    val iconPackId: String = "default",
    val bubbleDecorationUri: String? = null
)

/**
 * Matches the SkinConfig JSON schema (.tgskin.zip) specification v1.
 */
@Serializable
data class SkinConfig(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val id: String = "default_frost_glass",
    val name: String = "清透磨砂",
    val appMode: AppMode = AppMode.ALL_IN_ONE,
    val performanceTier: PerformanceTier = PerformanceTier.TIER_REALTIME_GLASS,
    val wallpaper: WallpaperConfig = WallpaperConfig(),
    val glass: GlassConfig = GlassConfig(),
    val accent: AccentConfig = AccentConfig(),
    val layout: LayoutConfig = LayoutConfig(),
    val assets: SkinAssetsConfig = SkinAssetsConfig(),
    val appearancePreset: AppearancePreset = AppearancePreset.FROST_DARK,
    val personalWallpapersApplied: Boolean = false,
    val frostUiV2Applied: Boolean = false
) {
    fun sanitized(): SkinConfig = copy(
        schemaVersion = if (schemaVersion <= 0) CURRENT_SCHEMA_VERSION else schemaVersion,
        id = id.ifBlank { "default_frost_glass" },
        name = name.ifBlank { "清透磨砂" },
        wallpaper = wallpaper.sanitized(),
        glass = glass.sanitized(),
        accent = accent.sanitized(),
        layout = layout.sanitized()
    )

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
