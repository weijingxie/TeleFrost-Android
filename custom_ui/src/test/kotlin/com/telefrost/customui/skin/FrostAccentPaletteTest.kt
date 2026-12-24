package com.telefrost.customui.skin

import com.telefrost.customui.config.AccentConfig
import com.telefrost.customui.config.SkinConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FrostAccentPaletteTest {

    @Test
    fun allSevenAccentPresets_haveUniqueHexAndChineseLabels() {
        assertEquals(7, FrostAccentPreset.entries.size)
        val hexes = FrostAccentPreset.entries.map { it.primaryHex.uppercase() }.distinct()
        assertEquals(7, hexes.size)
        assertTrue(FrostAccentPreset.entries.all { it.labelZh.isNotBlank() })

        // Verify required user-requested colors are present: 蓝 / 青 / 紫 / 粉 / 红
        val labels = FrostAccentPreset.entries.map { it.labelZh }
        assertTrue(labels.any { it.contains("蓝") })
        assertTrue(labels.any { it.contains("青") })
        assertTrue(labels.any { it.contains("紫") })
        assertTrue(labels.any { it.contains("粉") })
        assertTrue(labels.any { it.contains("红") })
    }

    @Test
    fun fromHex_mapsEveryPresetAndFallsBackToBlueForInvalidInput() {
        for (preset in FrostAccentPreset.entries) {
            assertEquals(preset, FrostAccentPreset.fromHex(preset.primaryHex))
            assertEquals(preset, FrostAccentPreset.fromHex(preset.primaryHex.lowercase()))
        }
        assertEquals(FrostAccentPreset.BLUE, FrostAccentPreset.fromHex("invalid"))
        assertEquals(FrostAccentPreset.BLUE, FrostAccentPreset.fromHex(null))
    }

    @Test
    fun themePalette_propagatesSelectedAccentToNativeTelegramKeys() {
        val pinkSkin = SkinConfig(accent = AccentConfig(useDynamicMaterialYou = false, primaryHex = FrostAccentPreset.PINK.primaryHex))
        val keys = ThemeKeyIds(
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
            chatsUnreadCounter = 20,
            switchTrackChecked = 21,
            windowBackgroundWhiteBlueHeader = 22,
            chatMessageLinkIn = 23
        )
        val palette = FrostThemePalette.build(pinkSkin, wallpaperLuminance = 0.2f, isDarkTheme = true, sdkInt = 35, keys = keys)
        val counter = palette.resolveOverride(keys.chatsUnreadCounter, 0xFF4A90E2.toInt())
        val switchCol = palette.resolveOverride(keys.switchTrackChecked, 0xFF4A90E2.toInt())
        val headerCol = palette.resolveOverride(keys.windowBackgroundWhiteBlueHeader, 0xFF4A90E2.toInt())
        val linkCol = palette.resolveOverride(keys.chatMessageLinkIn, 0xFF4A90E2.toInt())

        assertEquals(0xFFEC4899.toInt(), counter)
        assertEquals(0xFFEC4899.toInt(), switchCol)
        assertEquals(0xFFF9A8D4.toInt(), headerCol)
        assertEquals(0xFFF9A8D4.toInt(), linkCol)
        assertNotEquals(0xFF4A90E2.toInt(), counter)
    }
}
