package com.telefrost.customui.config

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ConfigRepositoryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun emptyStore_emitsSpecDefaults() = runTest {
        val store = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "defaults.preferences_pb") }
        )
        val repo = ConfigRepository(store)

        assertEquals(SkinConfig(), repo.skinConfigFlow.first())
        assertEquals(TranslationConfig(), repo.translationConfigFlow.first())
        assertEquals(HardcoreModsConfig(), repo.hardcoreModsConfigFlow.first())
        assertEquals(DiscoverSearchConfig(), repo.discoverSearchConfigFlow.first())
    }

    @Test
    fun updateAndReset_persistsChangesAndSanitizesValues() = runTest {
        val store = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "updates.preferences_pb") }
        )
        val repo = ConfigRepository(store)

        repo.updateSkinConfig { current ->
            current.copy(
                performanceTier = PerformanceTier.TIER_STATIC_BLUR,
                accent = current.accent.copy(primaryHex = "#EC4899", useDynamicMaterialYou = false),
                glass = current.glass.copy(navBlurRadiusDp = 128, surfaceAlpha = 2.0f)
            )
        }
        repo.updateTranslationConfig { current ->
            current.copy(
                provider = TranslationProviderType.DEEPL,
                enableOpenCC = true
            )
        }
        repo.updateHardcoreModsConfig { current ->
            current.copy(
                ghostHideReadReceipt = true,
                ghostHideOnlineStatus = true,
                forwardWithoutQuoteByDefault = false
            )
        }
        repo.updateDiscoverSearchConfig { current ->
            current.withAddedBot("@custom_find_bot", "自定义")
                .copy(hideManagedBotsFromTab1 = false, directorySortMode = DirectorySortMode.ACTIVITY)
        }

        val updatedSkin = repo.skinConfigFlow.first()
        assertEquals("#EC4899", updatedSkin.accent.primaryHex)
        assertEquals(PerformanceTier.TIER_STATIC_BLUR, updatedSkin.performanceTier)
        assertEquals(64, updatedSkin.glass.navBlurRadiusDp)
        assertEquals(1.0f, updatedSkin.glass.surfaceAlpha, 0.0001f)

        val updatedTranslation = repo.translationConfigFlow.first()
        assertEquals(TranslationProviderType.DEEPL, updatedTranslation.provider)
        assertTrue(updatedTranslation.enableOpenCC)

        val updatedMods = repo.hardcoreModsConfigFlow.first()
        assertTrue(updatedMods.ghostHideReadReceipt)
        assertTrue(updatedMods.ghostHideOnlineStatus)
        assertEquals(false, updatedMods.forwardWithoutQuoteByDefault)

        val updatedDiscover = repo.discoverSearchConfigFlow.first()
        assertEquals("custom_find_bot", updatedDiscover.activeBotUsername)
        assertEquals(false, updatedDiscover.hideManagedBotsFromTab1)
        assertEquals(DirectorySortMode.ACTIVITY, updatedDiscover.directorySortMode)

        repo.resetToDefaults()
        assertEquals(SkinConfig(), repo.skinConfigFlow.first())
        assertEquals(TranslationConfig(), repo.translationConfigFlow.first())
        assertEquals(HardcoreModsConfig(), repo.hardcoreModsConfigFlow.first())
        assertEquals(DiscoverSearchConfig(), repo.discoverSearchConfigFlow.first())
    }

    @Test
    fun corruptedDiskPayload_recoversToDefaults() = runTest {
        val store = PreferenceDataStoreFactory.create(
            scope = backgroundScope,
            produceFile = { File(tempFolder.root, "corrupted.preferences_pb") }
        )
        store.edit { prefs ->
            prefs[ConfigRepository.KEY_SKIN_CONFIG_JSON] = "{{corrupted"
            prefs[ConfigRepository.KEY_TRANSLATION_CONFIG_JSON] = "null[]"
            prefs[ConfigRepository.KEY_HARDCORE_MODS_JSON] = "broken{"
            prefs[ConfigRepository.KEY_DISCOVER_SEARCH_JSON] = "broken["
        }

        val repo = ConfigRepository(store)
        assertEquals(SkinConfig(), repo.skinConfigFlow.first())
        assertEquals(TranslationConfig(), repo.translationConfigFlow.first())
        assertEquals(HardcoreModsConfig(), repo.hardcoreModsConfigFlow.first())
        assertEquals(DiscoverSearchConfig(), repo.discoverSearchConfigFlow.first())
    }
}
