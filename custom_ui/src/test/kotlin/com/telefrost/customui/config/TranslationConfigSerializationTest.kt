package com.telefrost.customui.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationConfigSerializationTest {

    @Test
    fun specSampleJson_roundTripsExactly() {
        val specJson = """
            {
              "defaultUiLocale": "zh-CN",
              "targetLanguage": "zh-CN",
              "inputTranslateTarget": "en",
              "provider": "GOOGLE_FREE",
              "customApiEndpoint": null,
              "customApiKey": null,
              "showInlineTranslateButton": true,
              "showUiFallbackTranslateButton": false,
              "keepOriginalText": true,
              "enableOpenCC": false
            }
        """.trimIndent()

        val decoded = ConfigJson.decodeTranslationConfigOrDefault(specJson)
        assertEquals(TranslationConfig(), decoded)
        assertEquals("zh-CN", decoded.defaultUiLocale)
        assertEquals("zh-CN", decoded.targetLanguage)
        assertEquals("en", decoded.inputTranslateTarget)
        assertEquals(TranslationProviderType.GOOGLE_FREE, decoded.provider)
        assertNull(decoded.customApiEndpoint)
        assertNull(decoded.customApiKey)
        assertTrue(decoded.showInlineTranslateButton)
        assertFalse(decoded.showUiFallbackTranslateButton)
        assertTrue(decoded.keepOriginalText)
        assertFalse(decoded.enableOpenCC)

        val reEncoded = ConfigJson.encodeTranslationConfig(decoded)
        assertEquals(decoded, ConfigJson.decodeTranslationConfigOrDefault(reEncoded))
    }

    @Test
    fun corruptedOrUnknownProvider_fallsBackGracefully() {
        val badProviderJson = """
            {
              "provider": "NON_EXISTENT_ENGINE",
              "defaultUiLocale": "   ",
              "customApiEndpoint": "  https://api.example.com/v1  ",
              "customApiKey": "   ",
              "enableOpenCC": true
            }
        """.trimIndent()

        val decoded = ConfigJson.decodeTranslationConfigOrDefault(badProviderJson)
        assertEquals(TranslationProviderType.GOOGLE_FREE, decoded.provider)
        assertEquals("zh-CN", decoded.defaultUiLocale)
        assertEquals("https://api.example.com/v1", decoded.customApiEndpoint)
        assertNull(decoded.customApiKey)
        assertTrue(decoded.enableOpenCC)

        assertEquals(TranslationConfig(), ConfigJson.decodeTranslationConfigOrDefault("not-json"))
    }
}
