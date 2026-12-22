package com.telefrost.customui.skin

import com.telefrost.customui.config.GlassConfig
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.WallpaperConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContrastGuardTest {

    @Test
    fun resolveEffectiveTier_respectsSdkVersionAndGlassToggle() {
        assertEquals(
            PerformanceTier.TIER_SOLID,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_REALTIME_GLASS, glassEnabled = false, sdkInt = 37)
        )
        assertEquals(
            PerformanceTier.TIER_STATIC_BLUR,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_REALTIME_GLASS, glassEnabled = true, sdkInt = 30)
        )
        assertEquals(
            PerformanceTier.TIER_REALTIME_GLASS,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_REALTIME_GLASS, glassEnabled = true, sdkInt = 31)
        )
        assertEquals(
            PerformanceTier.TIER_REALTIME_GLASS,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_REALTIME_GLASS, glassEnabled = true, sdkInt = 37)
        )
        assertEquals(
            PerformanceTier.TIER_STATIC_BLUR,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_STATIC_BLUR, glassEnabled = true, sdkInt = 37)
        )
        assertEquals(
            PerformanceTier.TIER_SOLID,
            ContrastGuard.resolveEffectiveTier(PerformanceTier.TIER_SOLID, glassEnabled = true, sdkInt = 37)
        )
    }

    @Test
    fun wcagContrast_blackOnWhiteIs21To1() {
        val ratio = ContrastGuard.contrastRatio(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        assertEquals(21.0f, ratio, 0.05f)
    }

    @Test
    fun backdropProfile_boostsScrimAgainstOppositeBrightnessWallpaper() {
        val skin = SkinConfig(
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            wallpaper = WallpaperConfig(scrimAlpha = 0.20f, darkModeDimming = 0.35f, autoContrastText = true),
            glass = GlassConfig(enabled = true, surfaceAlpha = 0.55f)
        )

        val darkOnBrightWall = ContrastGuard.computeBackdropProfile(
            skin = skin,
            wallpaperLuminance = 0.90f,
            isDarkTheme = true,
            sdkInt = 37
        )
        assertTrue(darkOnBrightWall.effectiveScrimAlpha >= 0.42f)
        assertTrue(darkOnBrightWall.preferLightText)

        val lightOnDarkWall = ContrastGuard.computeBackdropProfile(
            skin = skin,
            wallpaperLuminance = 0.10f,
            isDarkTheme = false,
            sdkInt = 37
        )
        assertTrue(lightOnDarkWall.effectiveScrimAlpha >= 0.40f)
        assertFalse(lightOnDarkWall.preferLightText)

        // Already-dark wallpaper should get softened darkModeDimming so aurora highlights stay visible.
        val darkOnDarkWall = ContrastGuard.computeBackdropProfile(
            skin = skin,
            wallpaperLuminance = 0.10f,
            isDarkTheme = true,
            sdkInt = 37
        )
        assertTrue(darkOnDarkWall.effectiveDarkDimming < darkOnBrightWall.effectiveDarkDimming)
        assertEquals(0.35f, darkOnBrightWall.effectiveDarkDimming, 0.001f)
    }

    @Test
    fun ensureReadableTextColor_rescuesLowContrastAndPreservesHighContrast() {
        val darkText = 0xFF111111.toInt()
        val whiteBackdropLum = 0.92f
        // Already >= 4.5:1 -> kept untouched
        assertEquals(
            darkText,
            ContrastGuard.ensureReadableTextColor(darkText, whiteBackdropLum, 4.5f, autoContrast = true, isPrimary = true)
        )

        // Unreadable near-white text on white backdrop -> rescued to dark ink
        val paleText = 0xFFE5E7EB.toInt()
        val rescuedLight = ContrastGuard.ensureReadableTextColor(paleText, whiteBackdropLum, 4.5f, autoContrast = true, isPrimary = true)
        assertNotEquals(paleText, rescuedLight)
        assertTrue(ContrastGuard.contrastRatioFromLuminance(ContrastGuard.relativeLuminance(rescuedLight), whiteBackdropLum) >= 4.5f)

        // Unreadable dark text on dark backdrop -> rescued to bright ink
        val darkBackdropLum = 0.08f
        val rescuedDark = ContrastGuard.ensureReadableTextColor(darkText, darkBackdropLum, 4.5f, autoContrast = true, isPrimary = true)
        assertNotEquals(darkText, rescuedDark)
        assertTrue(ContrastGuard.contrastRatioFromLuminance(ContrastGuard.relativeLuminance(rescuedDark), darkBackdropLum) >= 4.5f)
    }
}
