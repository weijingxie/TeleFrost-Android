package com.telefrost.customui.skin

import com.telefrost.customui.config.GlassConfig
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostThemePaletteTest {

    private val testKeys = ThemeKeyIds(
        windowBackgroundWhite = 1,
        windowBackgroundGray = 2,
        actionBarDefault = 3,
        actionBarDefaultArchived = 4,
        chatMessagePanelBackground = 5,
        chatsPinnedOverlay = 6,
        dialogBackground = 7,
        dialogBackgroundGray = 8,
        actionBarDefaultSubmenuBackground = 9,
        windowBackgroundWhiteBlackText = 10,
        chatsName = 11,
        actionBarDefaultTitle = 12,
        windowBackgroundWhiteGrayText = 13,
        windowBackgroundWhiteGrayText2 = 14,
        chatsMessage = 15,
        actionBarDefaultIcon = 16
    )

    @Test
    fun solidTierOrDisabledGlass_neverInterceptsOfficialThemeColors() {
        val solidSkin = SkinConfig(performanceTier = PerformanceTier.TIER_SOLID)
        val solidPalette = FrostThemePalette.build(solidSkin, wallpaperLuminance = 0.7f, isDarkTheme = false, sdkInt = 37, keys = testKeys)
        assertFalse(solidPalette.active)
        assertNull(solidPalette.resolveOverride(testKeys.windowBackgroundWhite, 0xFFFFFFFF.toInt()))
        assertNull(solidPalette.resolveOverride(testKeys.actionBarDefault, 0xFF517DA2.toInt()))

        val disabledSkin = SkinConfig(
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            glass = GlassConfig(enabled = false)
        )
        val disabledPalette = FrostThemePalette.build(disabledSkin, wallpaperLuminance = 0.7f, isDarkTheme = false, sdkInt = 37, keys = testKeys)
        assertFalse(disabledPalette.active)
        assertNull(disabledPalette.resolveOverride(testKeys.windowBackgroundWhite, 0xFFFFFFFF.toInt()))
    }

    @Test
    fun glassTier_appliesLayeredTranslucencyAndProtectsModalReadability() {
        val skin = SkinConfig(
            performanceTier = PerformanceTier.TIER_REALTIME_GLASS,
            glass = GlassConfig(enabled = true, surfaceAlpha = 0.55f)
        )
        val palette = FrostThemePalette.build(skin, wallpaperLuminance = 0.75f, isDarkTheme = false, sdkInt = 37, keys = testKeys)
        assertTrue(palette.active)

        val windowBg = palette.resolveOverride(testKeys.windowBackgroundWhite, 0xFFFFFFFF.toInt())
        val grayBg = palette.resolveOverride(testKeys.windowBackgroundGray, 0xFFF0F0F0.toInt())
        val headerBg = palette.resolveOverride(testKeys.actionBarDefault, 0xFF517DA2.toInt())
        val dialogBg = palette.resolveOverride(testKeys.dialogBackground, 0xFFFFFFFF.toInt())

        assertNotNull(windowBg)
        assertNotNull(grayBg)
        assertNotNull(headerBg)
        assertNotNull(dialogBg)

        val windowAlpha = (windowBg!! ushr 24) and 0xFF
        val grayAlpha = (grayBg!! ushr 24) and 0xFF
        val headerAlpha = (headerBg!! ushr 24) and 0xFF
        val dialogAlpha = (dialogBg!! ushr 24) and 0xFF

        assertTrue("Expected grayAlpha($grayAlpha) < windowAlpha($windowAlpha)", grayAlpha < windowAlpha)
        assertTrue("Expected windowAlpha($windowAlpha) < headerAlpha($headerAlpha)", windowAlpha < headerAlpha)
        assertTrue("Expected headerAlpha($headerAlpha) < dialogAlpha($dialogAlpha)", headerAlpha < dialogAlpha)
        assertTrue("Expected modal dialog opacity >= 84%", dialogAlpha >= 214)

        // Unrelated key must not be intercepted
        assertNull(palette.resolveOverride(999, 0xFFEEFFDE.toInt()))
    }

    @Test
    fun darkGlassTier_rescuesUnreadableDarkText() {
        val skin = SkinConfig(performanceTier = PerformanceTier.TIER_REALTIME_GLASS)
        val darkPalette = FrostThemePalette.build(skin, wallpaperLuminance = 0.15f, isDarkTheme = true, sdkInt = 37, keys = testKeys)

        val overridden = darkPalette.resolveOverride(testKeys.windowBackgroundWhiteBlackText, 0xFF101010.toInt())
        assertNotNull(overridden)
        assertEquals(ContrastGuard.DARK_INK_PRIMARY, overridden)
    }
}
