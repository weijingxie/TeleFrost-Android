package com.telefrost.customui.config

import kotlinx.serialization.Serializable

@Serializable
enum class AppearancePreset(val label: String, val telegramTheme: String, val dark: Boolean) {
    FROST_DARK("深邃毛玻璃", "Dark Blue", true),
    AMOLED("纯黑极简", "Night", true),
    FROST_LIGHT("浅色毛玻璃", "Day", false);

    fun applyTo(skin: SkinConfig): SkinConfig = when (this) {
        FROST_DARK -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0.35f, scrimAlpha = 0.28f),
            glass = GlassConfig()
        )
        AMOLED -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_SOLID,
            glass = skin.glass.copy(enabled = false)
        )
        FROST_LIGHT -> skin.copy(
            appearancePreset = this,
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = skin.wallpaper.copy(darkModeDimming = 0f, scrimAlpha = 0.12f),
            glass = GlassConfig(surfaceAlpha = 0.60f)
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

@Serializable
enum class BubbleStyle {
    GLASS_ROUNDED,
    NATIVE_CLASSIC,
    SOFT_FLAT
}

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
    val personalWallpapersApplied: Boolean = false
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
