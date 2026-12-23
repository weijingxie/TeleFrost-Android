package com.telefrost.customui.skin

import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.ConfigJson
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.WallpaperConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearancePresetsTest {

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
        actionBarDefaultIcon = 16,
        windowBackgroundWhiteGrayText3 = 17,
        windowBackgroundWhiteGrayText4 = 18,
        chatsDate = 19
    )

    @Test
    fun applyThreePresets_preservesCustomWallpaperAndAppliesDistinctProfiles() {
        val customSkin = SkinConfig(
            wallpaper = WallpaperConfig(globalUri = "file:///data/user/0/custom.webp")
        )

        val deep = AppearancePresetPolicy.applyPreset(customSkin, AppearancePreset.DEEP_FROST)
        assertEquals(AppearancePreset.DEEP_FROST, deep.appearancePreset)
        assertEquals(PerformanceTier.TIER_REALTIME_GLASS, deep.performanceTier)
        assertTrue(deep.glass.enabled)
        assertTrue(deep.glass.borderHighlightEnabled)
        assertTrue(AppearancePresetPolicy.prefersDarkTheme(deep.appearancePreset))
        assertEquals("file:///data/user/0/custom.webp", deep.wallpaper.globalUri)

        val black = AppearancePresetPolicy.applyPreset(deep, AppearancePreset.PURE_BLACK_AMOLED)
        assertEquals(AppearancePreset.PURE_BLACK_AMOLED, black.appearancePreset)
        assertEquals(PerformanceTier.TIER_SOLID, black.performanceTier)
        assertFalse(black.glass.enabled)
        assertFalse(black.glass.borderHighlightEnabled)
        assertTrue(AppearancePresetPolicy.prefersDarkTheme(black.appearancePreset))
        // Preserves custom wallpaper URI so switching back restores user's photo
        assertEquals("file:///data/user/0/custom.webp", black.wallpaper.globalUri)

        val light = AppearancePresetPolicy.applyPreset(black, AppearancePreset.LIGHT_FROST)
        assertEquals(AppearancePreset.LIGHT_FROST, light.appearancePreset)
        assertEquals(PerformanceTier.TIER_REALTIME_GLASS, light.performanceTier)
        assertTrue(light.glass.enabled)
        assertFalse(AppearancePresetPolicy.prefersDarkTheme(light.appearancePreset))
        assertEquals("file:///data/user/0/custom.webp", light.wallpaper.globalUri)
    }

    @Test
    fun pureBlackAmoledPalette_overridesCanvasToTrueBlack() {
        val amoledSkin = AppearancePresetPolicy.applyPreset(SkinConfig(), AppearancePreset.PURE_BLACK_AMOLED)
        val palette = FrostThemePalette.build(amoledSkin, wallpaperLuminance = 0.5f, isDarkTheme = true, sdkInt = 37, keys = testKeys)
        assertTrue(palette.active)
        assertTrue(palette.isPureBlackAmoled)
        assertEquals(0xFF000000.toInt(), palette.resolveOverride(testKeys.windowBackgroundWhite, 0xFF1C2733.toInt()))
        assertEquals(0xFF000000.toInt(), palette.resolveOverride(testKeys.actionBarDefault, 0xFF1C2733.toInt()))
    }

    @Test
    fun deepFrostDarkPalette_remainsTranslucentNotOpaqueBlack() {
        val deepSkin = AppearancePresetPolicy.applyPreset(SkinConfig(), AppearancePreset.DEEP_FROST)
        val palette = FrostThemePalette.build(deepSkin, wallpaperLuminance = 0.22f, isDarkTheme = true, sdkInt = 37, keys = testKeys)
        assertTrue(palette.active)
        assertFalse(palette.isPureBlackAmoled)
        val windowBg = palette.resolveOverride(testKeys.windowBackgroundWhite, 0xFF1C2733.toInt())!!
        val alphaByte = (windowBg ushr 24) and 0xFF
        assertTrue("Dark frost window alpha ($alphaByte) must stay translucent (< 170) so wallpaper shines through", alphaByte in 40..169)
    }

    @Test
    fun layoutDensityPolicy_adjustsDialogRowHeightSafelyWithMinFloor() {
        val oneDp = 3 // xxhdpi
        val default72Dp = 72 * oneDp

        val comfortable = LayoutDensityPolicy.adjustDialogCellHeightPx(ListDensity.COMFORTABLE, default72Dp, oneDp)
        val compact = LayoutDensityPolicy.adjustDialogCellHeightPx(ListDensity.COMPACT, default72Dp, oneDp)
        assertTrue(comfortable > default72Dp)
        assertTrue(compact < default72Dp)
        assertEquals(60 * oneDp, compact)

        // Small rows must never shrink below 56dp floor
        val tinyCompact = LayoutDensityPolicy.adjustDialogCellHeightPx(ListDensity.COMPACT, 58 * oneDp, oneDp)
        assertEquals(LayoutDensityPolicy.MIN_COMPACT_DIALOG_HEIGHT_DP * oneDp, tinyCompact)

        assertTrue(LayoutDensityPolicy.cardPaddingDp(ListDensity.COMPACT) < LayoutDensityPolicy.cardPaddingDp(ListDensity.COMFORTABLE))
        assertTrue(LayoutDensityPolicy.listSpacingDp(ListDensity.COMPACT) < LayoutDensityPolicy.listSpacingDp(ListDensity.COMFORTABLE))
    }

    @Test
    fun skinConfig_v2PhaseBFieldsRoundTripAndSanitize() {
        val skin = SkinConfig(
            appearancePreset = AppearancePreset.LIGHT_FROST
        ).let {
            it.copy(
                glass = it.glass.copy(borderHighlightEnabled = false, cardBlurRadiusDp = 99),
                layout = it.layout.copy(cardCornerRadiusDp = 99, listDensity = ListDensity.COMPACT)
            )
        }.sanitized()

        assertEquals(64, skin.glass.cardBlurRadiusDp)
        assertEquals(28, skin.layout.cardCornerRadiusDp)
        assertFalse(skin.glass.borderHighlightEnabled)

        val encoded = ConfigJson.encodeSkinConfig(skin)
        val decoded = ConfigJson.decodeSkinConfigOrDefault(encoded)
        assertEquals(skin, decoded)
    }

    @Test
    fun customDarkPortraitPreset_appliesTextFirstReadabilityAndVisibleDualWallpapers() {
        val portrait = AppearancePresetPolicy.applyPreset(SkinConfig(), AppearancePreset.CUSTOM_DARK_PORTRAIT)
        assertEquals(AppearancePreset.CUSTOM_DARK_PORTRAIT, portrait.appearancePreset)
        assertEquals(FrostDefaultWallpaper.BUNDLED_GLOBAL_PORTRAIT_URI, portrait.wallpaper.globalUri)
        assertEquals(FrostDefaultWallpaper.BUNDLED_CHAT_PORTRAIT_URI, portrait.wallpaper.chatOverrideUri)
        assertEquals(0.30f, portrait.wallpaper.darkModeDimming, 0.001f)
        assertEquals(0.30f, portrait.wallpaper.chatDarkModeDimming, 0.001f)
        assertEquals(0.48f, portrait.glass.surfaceAlpha, 0.001f)
        assertEquals(0, portrait.glass.cardBlurRadiusDp)
        assertTrue(AppearancePresetPolicy.prefersDarkTheme(portrait.appearancePreset))

        // Dimming must NOT be attenuated on dark portrait backgrounds so bright shirts never bleed through text
        val profile = ContrastGuard.computeBackdropProfile(portrait, wallpaperLuminance = 0.20f, isDarkTheme = true, sdkInt = 37)
        assertEquals(0.30f, profile.effectiveDarkDimming, 0.001f)

        val palette = FrostThemePalette.build(portrait, wallpaperLuminance = 0.20f, isDarkTheme = true, sdkInt = 37, keys = testKeys)
        assertTrue(palette.active)
        assertTrue(palette.isPortraitTextFirst)

        // Anti-stacking translucency: windowBgWhite stays clearly visible (~38%) while gray canvas stays airy (~14%)
        val windowBg = palette.resolveOverride(testKeys.windowBackgroundWhite, 0xFF1C2733.toInt())!!
        val grayBg = palette.resolveOverride(testKeys.windowBackgroundGray, 0xFF151E27.toInt())!!
        val windowAlpha = (windowBg ushr 24) and 0xFF
        val grayAlpha = (grayBg ushr 24) and 0xFF
        assertTrue("Expected visible translucent windowAlpha ($windowAlpha) in 70..135", windowAlpha in 70..135)
        assertTrue("Expected airy Settings backdrop grayAlpha ($grayAlpha) in 20..65", grayAlpha in 20..65)

        // Text-first protection: enforces pure crisp white titles & bright frost silver subtitles/dates
        assertEquals(0xFFFFFFFF.toInt(), palette.resolveOverride(testKeys.chatsName, 0xFFE0E0E0.toInt()))
        assertEquals(0xFFE2ECF8.toInt(), palette.resolveOverride(testKeys.chatsMessage, 0xFF7D8B99.toInt()))
        assertEquals(0xFFE2ECF8.toInt(), palette.resolveOverride(testKeys.chatsDate, 0xFF7D8B99.toInt()))
    }
}
