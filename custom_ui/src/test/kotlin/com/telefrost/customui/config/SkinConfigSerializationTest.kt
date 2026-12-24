package com.telefrost.customui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SkinConfigSerializationTest {

    @Test
    fun legacyJsonWithRemovedV1Fields_migratesSilentlyWithoutCrash() {
        val legacyJson = """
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
                "useDynamicMaterialYou": false,
                "primaryHex": "#EC4899"
              },
              "layout": {
                "dockStyle": "FLOATING_PILL",
                "bubbleStyle": "GLASS_ROUNDED",
                "bubbleCornerRadiusDp": 18,
                "cardCornerRadiusDp": 20,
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

        val decoded = ConfigJson.decodeSkinConfigOrDefault(legacyJson)
        assertEquals(1, decoded.schemaVersion)
        assertEquals("default_frost_glass", decoded.id)
        assertEquals("清透磨砂", decoded.name)
        assertEquals(PerformanceTier.TIER_REALTIME_GLASS, decoded.performanceTier)
        assertEquals("local://wallpapers/bg_main.webp", decoded.wallpaper.globalUri)
        assertNull(decoded.wallpaper.chatOverrideUri)
        assertEquals(0.35f, decoded.wallpaper.darkModeDimming, 0.0001f)
        assertTrue(decoded.wallpaper.autoContrastText)
        assertFalse(decoded.accent.useDynamicMaterialYou)
        assertEquals("#EC4899", decoded.accent.primaryHex)
        assertEquals(DockStyle.FLOATING_PILL, decoded.layout.dockStyle)
        assertEquals(20, decoded.layout.cardCornerRadiusDp)
        assertEquals(ListDensity.COMFORTABLE, decoded.layout.listDensity)

        val reEncoded = ConfigJson.encodeSkinConfig(decoded)
        assertEquals(decoded, ConfigJson.decodeSkinConfigOrDefault(reEncoded))
    }

    @Test
    fun unknownKeysAndInvalidValues_coerceSafelyWithoutCrash() {
        val futureJson = """
            {
              "schemaVersion": 2,
              "id": "custom_night",
              "name": "暗夜冰晶",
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
        assertEquals(64, decoded.glass.navBlurRadiusDp)
        assertEquals(0f, decoded.glass.surfaceAlpha, 0.0001f)
        assertEquals("#4A90E2", decoded.accent.primaryHex)
        assertFalse(decoded.accent.useDynamicMaterialYou)
    }

    @Test
    fun corruptedOrEmptyJson_fallsBackToDefault() {
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault(null))
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault(""))
        assertEquals(SkinConfig(), ConfigJson.decodeSkinConfigOrDefault("{broken json"))
    }
}
