package com.telefrost.customui.config

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * Local DataStore repository for TeleFrost SkinConfig and TranslationConfig.
 * Corrupted payloads or I/O read failures gracefully fall back to defaults.
 */
class ConfigRepository(
    private val dataStore: DataStore<Preferences>
) {

    private val safePreferences: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    val skinConfigFlow: Flow<SkinConfig> = safePreferences.map { prefs ->
        ConfigJson.decodeSkinConfigOrDefault(prefs[KEY_SKIN_CONFIG_JSON])
    }

    val translationConfigFlow: Flow<TranslationConfig> = safePreferences.map { prefs ->
        ConfigJson.decodeTranslationConfigOrDefault(prefs[KEY_TRANSLATION_CONFIG_JSON])
    }

    val hardcoreModsConfigFlow: Flow<HardcoreModsConfig> = safePreferences.map { prefs ->
        ConfigJson.decodeHardcoreModsConfigOrDefault(prefs[KEY_HARDCORE_MODS_JSON])
    }

    val intelFeedConfigFlow: Flow<IntelFeedConfig> = safePreferences.map { prefs ->
        ConfigJson.decodeIntelFeedConfigOrDefault(prefs[KEY_INTEL_FEED_JSON])
    }

    val discoverSearchConfigFlow: Flow<DiscoverSearchConfig> = safePreferences.map { prefs ->
        ConfigJson.decodeDiscoverSearchConfigOrDefault(prefs[KEY_DISCOVER_SEARCH_JSON])
    }

    suspend fun saveSkinConfig(config: SkinConfig) {
        val sanitized = config.sanitized()
        dataStore.edit { prefs ->
            prefs[KEY_SKIN_CONFIG_JSON] = ConfigJson.encodeSkinConfig(sanitized)
        }
    }

    suspend fun updateSkinConfig(transform: (SkinConfig) -> SkinConfig) {
        dataStore.edit { prefs ->
            val current = ConfigJson.decodeSkinConfigOrDefault(prefs[KEY_SKIN_CONFIG_JSON])
            val updated = transform(current).sanitized()
            prefs[KEY_SKIN_CONFIG_JSON] = ConfigJson.encodeSkinConfig(updated)
        }
    }

    suspend fun saveTranslationConfig(config: TranslationConfig) {
        val sanitized = config.sanitized()
        dataStore.edit { prefs ->
            prefs[KEY_TRANSLATION_CONFIG_JSON] = ConfigJson.encodeTranslationConfig(sanitized)
        }
    }

    suspend fun updateTranslationConfig(transform: (TranslationConfig) -> TranslationConfig) {
        dataStore.edit { prefs ->
            val current = ConfigJson.decodeTranslationConfigOrDefault(prefs[KEY_TRANSLATION_CONFIG_JSON])
            val updated = transform(current).sanitized()
            prefs[KEY_TRANSLATION_CONFIG_JSON] = ConfigJson.encodeTranslationConfig(updated)
        }
    }

    suspend fun saveHardcoreModsConfig(config: HardcoreModsConfig) {
        val sanitized = config.sanitized()
        dataStore.edit { prefs ->
            prefs[KEY_HARDCORE_MODS_JSON] = ConfigJson.encodeHardcoreModsConfig(sanitized)
        }
    }

    suspend fun updateHardcoreModsConfig(transform: (HardcoreModsConfig) -> HardcoreModsConfig) {
        dataStore.edit { prefs ->
            val current = ConfigJson.decodeHardcoreModsConfigOrDefault(prefs[KEY_HARDCORE_MODS_JSON])
            val updated = transform(current).sanitized()
            prefs[KEY_HARDCORE_MODS_JSON] = ConfigJson.encodeHardcoreModsConfig(updated)
        }
    }

    suspend fun updateIntelFeedConfig(transform: (IntelFeedConfig) -> IntelFeedConfig) {
        dataStore.edit { prefs ->
            val current = ConfigJson.decodeIntelFeedConfigOrDefault(prefs[KEY_INTEL_FEED_JSON])
            val updated = transform(current).sanitized()
            prefs[KEY_INTEL_FEED_JSON] = ConfigJson.encodeIntelFeedConfig(updated)
        }
    }

    suspend fun updateDiscoverSearchConfig(transform: (DiscoverSearchConfig) -> DiscoverSearchConfig) {
        dataStore.edit { prefs ->
            val current = ConfigJson.decodeDiscoverSearchConfigOrDefault(prefs[KEY_DISCOVER_SEARCH_JSON])
            val updated = transform(current).sanitized()
            prefs[KEY_DISCOVER_SEARCH_JSON] = ConfigJson.encodeDiscoverSearchConfig(updated)
        }
    }

    suspend fun resetToDefaults() {
        dataStore.edit { prefs ->
            prefs[KEY_SKIN_CONFIG_JSON] = ConfigJson.encodeSkinConfig(SkinConfig())
            prefs[KEY_TRANSLATION_CONFIG_JSON] = ConfigJson.encodeTranslationConfig(TranslationConfig())
            prefs[KEY_HARDCORE_MODS_JSON] = ConfigJson.encodeHardcoreModsConfig(HardcoreModsConfig())
            prefs[KEY_INTEL_FEED_JSON] = ConfigJson.encodeIntelFeedConfig(IntelFeedConfig())
            prefs[KEY_DISCOVER_SEARCH_JSON] = ConfigJson.encodeDiscoverSearchConfig(DiscoverSearchConfig())
        }
    }

    /**
     * One-time activation of bundled personal portrait preset when running a private build
     * carrying both private portrait wallpapers. Never overwrites subsequent user customizations.
     */
    suspend fun ensureBundledPortraitPresetApplied(
        applyTransform: (SkinConfig) -> SkinConfig
    ): Boolean {
        var applied = false
        dataStore.edit { prefs ->
            if (prefs[KEY_BUNDLED_PORTRAIT_APPLIED] != true) {
                val current = ConfigJson.decodeSkinConfigOrDefault(prefs[KEY_SKIN_CONFIG_JSON])
                val updated = applyTransform(current).sanitized()
                prefs[KEY_SKIN_CONFIG_JSON] = ConfigJson.encodeSkinConfig(updated)
                prefs[KEY_BUNDLED_PORTRAIT_APPLIED] = true
                applied = true
            }
        }
        return applied
    }

    companion object {
        private const val DATASTORE_NAME = "telefrost_config"
        internal val KEY_SKIN_CONFIG_JSON = stringPreferencesKey("skin_config_json")
        internal val KEY_TRANSLATION_CONFIG_JSON = stringPreferencesKey("translation_config_json")
        internal val KEY_HARDCORE_MODS_JSON = stringPreferencesKey("hardcore_mods_config_json")
        internal val KEY_INTEL_FEED_JSON = stringPreferencesKey("intel_feed_config_json")
        internal val KEY_DISCOVER_SEARCH_JSON = stringPreferencesKey("discover_search_config_json")
        internal val KEY_BUNDLED_PORTRAIT_APPLIED = booleanPreferencesKey("bundled_portrait_v2_applied")

        fun create(context: Context): ConfigRepository {
            val appContext = context.applicationContext
            val store = PreferenceDataStoreFactory.create(
                produceFile = { appContext.preferencesDataStoreFile(DATASTORE_NAME) }
            )
            return ConfigRepository(store)
        }
    }
}
