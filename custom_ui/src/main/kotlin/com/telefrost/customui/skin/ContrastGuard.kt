package com.telefrost.customui.skin

import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class BackdropReadabilityProfile(
    val effectiveTier: PerformanceTier,
    val isDarkTheme: Boolean,
    val wallpaperLuminance: Float,
    val effectiveDarkDimming: Float,
    val effectiveScrimAlpha: Float,
    val scrimBaseColor: Int,
    val surfaceBaseColor: Int,
    val effectiveSurfaceAlpha: Float,
    val backdropLuminance: Float,
    val preferLightText: Boolean
)

/**
 * Pure-Kotlin WCAG 2.1 contrast calculator and tier resolver.
 * Keeps text legible over arbitrary bright, dark, or busy custom wallpapers.
 */
object ContrastGuard {

    const val ANDROID_12_API_LEVEL: Int = 31
    const val MIN_PRIMARY_TEXT_CONTRAST: Float = 4.5f
    const val MIN_SECONDARY_TEXT_CONTRAST: Float = 3.0f

    const val LIGHT_INK_PRIMARY: Int = 0xFF0F172A.toInt()
    const val LIGHT_INK_SECONDARY: Int = 0xFF334155.toInt()
    const val DARK_INK_PRIMARY: Int = 0xFFF8FAFC.toInt()
    const val DARK_INK_SECONDARY: Int = 0xFFCBD5E1.toInt()

    private const val LIGHT_GLASS_BASE: Int = 0xFFFFFFFF.toInt()
    private const val DARK_GLASS_BASE: Int = 0xFF0E1621.toInt()
    private const val LIGHT_SCRIM_BASE: Int = 0xFFF4F8FC.toInt()
    private const val DARK_SCRIM_BASE: Int = 0xFF070C12.toInt()

    fun resolveEffectiveTier(
        requestedTier: PerformanceTier,
        glassEnabled: Boolean,
        sdkInt: Int
    ): PerformanceTier {
        if (!glassEnabled) return PerformanceTier.TIER_SOLID
        return when (requestedTier) {
            PerformanceTier.TIER_SOLID -> PerformanceTier.TIER_SOLID
            PerformanceTier.TIER_STATIC_BLUR -> PerformanceTier.TIER_STATIC_BLUR
            PerformanceTier.TIER_REALTIME_GLASS -> {
                if (sdkInt >= ANDROID_12_API_LEVEL) {
                    PerformanceTier.TIER_REALTIME_GLASS
                } else {
                    PerformanceTier.TIER_STATIC_BLUR
                }
            }
        }
    }

    fun computeBackdropProfile(
        skin: SkinConfig,
        wallpaperLuminance: Float,
        isDarkTheme: Boolean,
        sdkInt: Int
    ): BackdropReadabilityProfile {
        val safeWallLum = wallpaperLuminance.coerceIn(0f, 1f)
        val effectiveTier = resolveEffectiveTier(skin.performanceTier, skin.glass.enabled, sdkInt)

        val rawDimming = skin.wallpaper.darkModeDimming.coerceIn(0f, 1f)
        // Avoid crushing already-dark wallpapers to near-black while keeping full dimming on bright wallpapers.
        var baseDimming = if (isDarkTheme && safeWallLum < 0.28f) {
            rawDimming * (0.35f + 0.65f * (safeWallLum / 0.28f))
        } else {
            rawDimming
        }
        var scrimAlpha = skin.wallpaper.scrimAlpha.coerceIn(0f, 1f)
        val surfaceAlpha = skin.glass.surfaceAlpha.coerceIn(0.15f, 0.96f)
        if (skin.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI) {
            if (isDarkTheme) {
                baseDimming = max(baseDimming, 0.39f)
                scrimAlpha = max(scrimAlpha, 0.34f)
            } else {
                scrimAlpha = max(scrimAlpha, 0.64f)
            }
        }

        // When autoContrastText is enabled, gently lift scrim floor against extreme opposite-brightness wallpapers.
        if (skin.wallpaper.autoContrastText && effectiveTier != PerformanceTier.TIER_SOLID) {
            if (isDarkTheme && safeWallLum > 0.65f) {
                scrimAlpha = max(scrimAlpha, 0.42f)
            } else if (!isDarkTheme && safeWallLum < 0.30f) {
                scrimAlpha = max(scrimAlpha, 0.40f)
            }
        }

        val scrimBase = if (isDarkTheme) DARK_SCRIM_BASE else LIGHT_SCRIM_BASE
        val surfaceBase = if (isDarkTheme) DARK_GLASS_BASE else LIGHT_GLASS_BASE

        // Composite approximate luminance: wallpaper -> dark dimming -> scrim -> frosted surface tint
        val afterDim = safeWallLum * (1f - baseDimming)
        val scrimLum = relativeLuminance(scrimBase)
        val afterScrim = afterDim * (1f - scrimAlpha) + scrimLum * scrimAlpha
        val surfaceLum = relativeLuminance(surfaceBase)
        val backdropLum = (afterScrim * (1f - surfaceAlpha) + surfaceLum * surfaceAlpha).coerceIn(0f, 1f)

        val preferLightText = backdropLum < 0.46f

        return BackdropReadabilityProfile(
            effectiveTier = effectiveTier,
            isDarkTheme = isDarkTheme,
            wallpaperLuminance = safeWallLum,
            effectiveDarkDimming = baseDimming,
            effectiveScrimAlpha = scrimAlpha,
            scrimBaseColor = scrimBase,
            surfaceBaseColor = surfaceBase,
            effectiveSurfaceAlpha = surfaceAlpha,
            backdropLuminance = backdropLum,
            preferLightText = preferLightText
        )
    }

    fun ensureReadableTextColor(
        originalColor: Int,
        backdropLuminance: Float,
        minRatio: Float,
        autoContrast: Boolean,
        isPrimary: Boolean
    ): Int {
        if (!autoContrast) return originalColor
        val opaqueOriginal = originalColor or 0xFF000000.toInt()
        val originalLum = relativeLuminance(opaqueOriginal)
        if (contrastRatioFromLuminance(originalLum, backdropLuminance) >= minRatio) {
            return originalColor
        }
        val originalAlpha = (originalColor ushr 24) and 0xFF
        val fallbackInk = if (backdropLuminance < 0.46f) {
            if (isPrimary) DARK_INK_PRIMARY else DARK_INK_SECONDARY
        } else {
            if (isPrimary) LIGHT_INK_PRIMARY else LIGHT_INK_SECONDARY
        }
        return (fallbackInk and 0x00FFFFFF) or (originalAlpha shl 24)
    }

    fun withAlpha(rgbColor: Int, alphaFraction: Float): Int {
        val alphaByte = (alphaFraction.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (rgbColor and 0x00FFFFFF) or (alphaByte shl 24)
    }

    fun relativeLuminance(argb: Int): Float {
        val r = linearizeChannel(((argb shr 16) and 0xFF) / 255f)
        val g = linearizeChannel(((argb shr 8) and 0xFF) / 255f)
        val b = linearizeChannel((argb and 0xFF) / 255f)
        return (0.2126f * r + 0.7152f * g + 0.0722f * b).coerceIn(0f, 1f)
    }

    fun contrastRatio(foregroundArgb: Int, backgroundArgb: Int): Float {
        return contrastRatioFromLuminance(
            relativeLuminance(foregroundArgb),
            relativeLuminance(backgroundArgb)
        )
    }

    fun contrastRatioFromLuminance(lumA: Float, lumB: Float): Float {
        val lighter = max(lumA, lumB)
        val darker = min(lumA, lumB)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    fun estimateAverageLuminance(pixels: IntArray): Float {
        if (pixels.isEmpty()) return 0.5f
        var sum = 0.0
        for (px in pixels) {
            val r = ((px shr 16) and 0xFF) / 255.0
            val g = ((px shr 8) and 0xFF) / 255.0
            val b = (px and 0xFF) / 255.0
            sum += 0.2126 * r + 0.7152 * g + 0.0722 * b
        }
        return (sum / pixels.size).toFloat().coerceIn(0f, 1f)
    }

    private fun linearizeChannel(channel: Float): Float {
        return if (channel <= 0.03928f) {
            channel / 12.92f
        } else {
            ((channel + 0.055f) / 1.055f).toDouble().pow(2.4).toFloat()
        }
    }
}
