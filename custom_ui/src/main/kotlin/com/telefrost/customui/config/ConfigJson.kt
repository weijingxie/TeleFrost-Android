package com.telefrost.customui.config

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@OptIn(ExperimentalSerializationApi::class)
object ConfigJson {

    val instance: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
        explicitNulls = true
        isLenient = true
    }

    fun encodeSkinConfig(config: SkinConfig): String {
        return instance.encodeToString(SkinConfig.serializer(), config.sanitized())
    }

    fun decodeSkinConfigOrDefault(raw: String?): SkinConfig {
        if (raw.isNullOrBlank()) return SkinConfig()
        return try {
            instance.decodeFromString(SkinConfig.serializer(), raw).sanitized()
        } catch (_: SerializationException) {
            SkinConfig()
        } catch (_: IllegalArgumentException) {
            SkinConfig()
        }
    }

    fun encodeTranslationConfig(config: TranslationConfig): String {
        return instance.encodeToString(TranslationConfig.serializer(), config.sanitized())
    }

    fun decodeTranslationConfigOrDefault(raw: String?): TranslationConfig {
        if (raw.isNullOrBlank()) return TranslationConfig()
        return try {
            instance.decodeFromString(TranslationConfig.serializer(), raw).sanitized()
        } catch (_: SerializationException) {
            TranslationConfig()
        } catch (_: IllegalArgumentException) {
            TranslationConfig()
        }
    }

    fun encodeHardcoreModsConfig(config: HardcoreModsConfig): String {
        return instance.encodeToString(HardcoreModsConfig.serializer(), config.sanitized())
    }

    fun decodeHardcoreModsConfigOrDefault(raw: String?): HardcoreModsConfig {
        if (raw.isNullOrBlank()) return HardcoreModsConfig()
        return try {
            instance.decodeFromString(HardcoreModsConfig.serializer(), raw).sanitized()
        } catch (_: SerializationException) {
            HardcoreModsConfig()
        } catch (_: IllegalArgumentException) {
            HardcoreModsConfig()
        }
    }

    fun encodeIntelFeedConfig(config: IntelFeedConfig): String {
        return instance.encodeToString(IntelFeedConfig.serializer(), config.sanitized())
    }

    fun decodeIntelFeedConfigOrDefault(raw: String?): IntelFeedConfig {
        if (raw.isNullOrBlank()) return IntelFeedConfig()
        return try {
            instance.decodeFromString(IntelFeedConfig.serializer(), raw).sanitized()
        } catch (_: SerializationException) {
            IntelFeedConfig()
        } catch (_: IllegalArgumentException) {
            IntelFeedConfig()
        }
    }

    fun encodeDiscoverSearchConfig(config: DiscoverSearchConfig): String {
        return instance.encodeToString(DiscoverSearchConfig.serializer(), config.sanitized())
    }

    fun decodeDiscoverSearchConfigOrDefault(raw: String?): DiscoverSearchConfig {
        if (raw.isNullOrBlank()) return DiscoverSearchConfig()
        return try {
            instance.decodeFromString(DiscoverSearchConfig.serializer(), raw).sanitized()
        } catch (_: SerializationException) {
            DiscoverSearchConfig()
        } catch (_: IllegalArgumentException) {
            DiscoverSearchConfig()
        }
    }
}
