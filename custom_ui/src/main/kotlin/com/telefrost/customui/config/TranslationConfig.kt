package com.telefrost.customui.config

import kotlinx.serialization.Serializable

@Serializable
enum class TranslationProviderType {
    GOOGLE_FREE,
    BING_FREE,
    MYMEMORY_FREE,
    TELEGRAM_NATIVE,
    DEEPL,
    OPENAI_COMPATIBLE,
    GEMINI
}

/**
 * Matches the TranslationConfig JSON schema specification.
 */
@Serializable
data class TranslationConfig(
    val defaultUiLocale: String = "zh-CN",
    val targetLanguage: String = "zh-CN",
    val inputTranslateTarget: String = "en",
    val provider: TranslationProviderType = TranslationProviderType.GOOGLE_FREE,
    val customApiEndpoint: String? = null,
    val customApiKey: String? = null,
    val showInlineTranslateButton: Boolean = true,
    val showUiFallbackTranslateButton: Boolean = false,
    val keepOriginalText: Boolean = true,
    val enableOpenCC: Boolean = false
) {
    fun sanitized(): TranslationConfig = copy(
        defaultUiLocale = defaultUiLocale.ifBlank { "zh-CN" },
        targetLanguage = targetLanguage.ifBlank { "zh-CN" },
        inputTranslateTarget = inputTranslateTarget.ifBlank { "en" },
        customApiEndpoint = customApiEndpoint?.trim()?.ifEmpty { null },
        customApiKey = customApiKey?.trim()?.ifEmpty { null }
    )
}
