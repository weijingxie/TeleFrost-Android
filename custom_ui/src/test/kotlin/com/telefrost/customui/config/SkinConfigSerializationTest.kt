package com.telefrost.customui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinConfigSerializationTest {

    @Test
    fun specSampleJson_roundTripsExactly() {
        val specJson = """
            {
              "schemaVersion": 1,
              "id": "default_frost_glass",
              "name": "清透磨砂",
              "appMode": "ALL_IN_ONE",
              "performanceTier": "TIER_REALTIME_GLASS",
              "wallpaper": {
                "globalUri": "local://wallpapers/bg_main.webp",
                "chatOverrideUri": null,
                "darkModeDimming": 0.35,
                "scrimAlpha": 0.28,
                "autoContrastText": true
              },
              "glass": {
                "enabled": true,
                "navBlurRadiusDp": 24,
                "cardBlurRadiusDp": 12,
                "surfaceAlpha": 0.55,
                "borderHighlightAlpha": 0.25
              },
              "accent": {
                "useDynamicMaterialYou": true,
                "primaryHex": "#4A90E2"
              },
              "layout": {
                "dockStyle": "FLOATING_PILL",
                "bubbleStyle": "GLASS_ROUNDED",
                "bubbleCornerRadiusDp": 18,
                "bubbleMaxWidthRatio": 0.78,
                "avatarShape": "ROUNDED_SQUARE",
                "listDensity": "COMFORTABLE"
              },
              "assets": {
                "iconPackId": "default",
                "bubbleDecorationUri": null
              }
            }
        """.trimIndent()

        val decoded = ConfigJson.decodeSkinConfigOrDefault(specJson)
        assertEquals(SkinConfig(), decoded)
        assertEquals(1, decoded.schemaVersion)
        assertEquals("default_frost_glass", decoded.id)
        assertEquals("清透磨砂", decoded.name)
        assertEquals(AppMode.ALL_IN_ONE, decoded.appMode)
        assertEquals(PerformanceTier.TIER_REALTIME_GLASS, decoded.performanceTier)
        assertEquals("local://wallpapers/bg_main.webp", decoded.wallpaper.globalUri)
        assertNull(decoded.wallpaper.chatOverrideUri)
        assertEquals(0.35f, decoded.wallpaper.darkModeDimming, 0.0001f)
        assertEquals(0.28f, decoded.wallpaper.scrimAlpha, 0.0001f)
        assertTrue(decoded.wallpaper.autoContrastText)
        assertEquals(24, decoded.glass.navBlurRadiusDp)
        assertEquals(12, decoded.glass.cardBlurRadiusDp)
        assertEquals("#4A90E2", decoded.accent.primaryHex)
        assertEquals(DockStyle.FLOATING_PILL, decoded.layout.dockStyle)
        assertEquals(BubbleStyle.GLASS_ROUNDED, decoded.layout.bubbleStyle)
        assertEquals(18, decoded.layout.bubbleCornerRadiusDp)
        assertEquals(0.78f, decoded.layout.bubbleMaxWidthRatio, 0.0001f)
        assertEquals(AvatarShape.ROUNDED_SQUARE, decoded.layout.avatarShape)
        assertEquals(ListDensity.COMFORTABLE, decoded.layout.listDensity)
        assertEquals("default", decoded.assets.iconPackId)
        assertNull(decoded.assets.bubbleDecorationUri)

        val reEncoded = ConfigJson.encodeSkinConfig(decoded)
        assertEquals(decoded, ConfigJson.decodeSkinConfigOrDefault(reEncoded))
    }

    @Test
    fun unknownKeysAndFutureEnum_coerceSafelyWithoutCrash() {
        val futureJson = """
            {
              "schemaVersion": 2,
              "id": "custom_night",
              "name": "暗夜冰晶",
              "appMode": "UNKNOWN_FUTURE_MODE",
              "futureExtraField": {"nested": true},
              "glass": {
                "navBlurRadiusDp": 999,
                "surfaceAlpha": -0.5
              },
              "accent": {
                "primaryHex": "not-a-hex"
              }
            }
        """.trimIndent()

        val decoded = ConfigJson.decodeSkinConfigOrDefault(futureJson)
        assertEquals("custom_night", decoded.id)
        assertEquals(AppMode.ALL_IN_ONE, decoded.appMode)
        assertEquals(64, decoded.glass.navBlurRadiusDp)
        assertEquals(0f, decoded.glass.surfaceAlpha, 0.0001f)
        assertEquals("#4A90E2", decoded.accent.primaryHex)
    }

    @Test
    fun corruptedOrEmptyJson_fallsBackToDefault() {
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault(null))
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault(""))
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault("{broken json"))
    }

    @Test
    fun allSixAppearancePresets_applyAndRoundTripCleanly() {
        assertEquals(6, AppearancePreset.entries.size)
        for (preset in AppearancePreset.entries) {
            val applied = preset.applyTo(SkinConfig())
            assertEquals(preset, applied.appearancePreset)
            assertTrue(applied.frostUiV2Applied)
            assertEquals(false, applied.accent.useDynamicMaterialYou)
            assertEquals(preset.defaultAccentHex, applied.accent.primaryHex)
            val reEncoded = ConfigJson.encodeSkinConfig(applied)
            assertEquals(applied, ConfigJson.decodeSkinConfigOrDefault(reEncoded))
        }
    }
}
