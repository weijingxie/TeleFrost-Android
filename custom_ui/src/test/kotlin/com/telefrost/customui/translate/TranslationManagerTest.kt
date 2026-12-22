package com.telefrost.customui.translate

import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.config.TranslationProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationManagerTest {

    @Test
    fun cacheHit_preventsDuplicateProviderNetworkCalls() = runTest {
        var calls = 0
        val stubGoogle = object : TranslationProvider {
            override val type = TranslationProviderType.GOOGLE_FREE
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                calls++
                return Result.success("你好世界")
            }
        }
        val manager = TranslationManager(
            cache = InMemoryLruTranslationCache(),
            providers = mapOf(TranslationProviderType.GOOGLE_FREE to stubGoogle)
        )
        val config = TranslationConfig(provider = TranslationProviderType.GOOGLE_FREE)

        val first = manager.translate("Hello world", config).getOrThrow()
        assertFalse(first.fromCache)
        assertEquals("你好世界", first.translatedText)
        assertEquals(1, calls)

        val second = manager.translate("Hello world", config).getOrThrow()
        assertTrue(second.fromCache)
        assertEquals("你好世界", second.translatedText)
        assertEquals(1, calls)
    }

    @Test
    fun fallbackChain_recoversWhenPrimaryProviderFails() = runTest {
        val failingDeepL = object : TranslationProvider {
            override val type = TranslationProviderType.DEEPL
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                return Result.failure(IllegalStateException("Missing key"))
            }
        }
        val failingGoogle = object : TranslationProvider {
            override val type = TranslationProviderType.GOOGLE_FREE
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                return Result.failure(IllegalStateException("429 Rate limited"))
            }
        }
        val workingBing = object : TranslationProvider {
            override val type = TranslationProviderType.BING_FREE
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                return Result.success("必应兜底成功")
            }
        }

        val manager = TranslationManager(
            cache = InMemoryLruTranslationCache(),
            providers = mapOf(
                TranslationProviderType.DEEPL to failingDeepL,
                TranslationProviderType.GOOGLE_FREE to failingGoogle,
                TranslationProviderType.BING_FREE to workingBing
            )
        )
        val cfg = TranslationConfig(provider = TranslationProviderType.DEEPL)
        val outcome = manager.translate("Fallback test", cfg).getOrThrow()
        assertEquals(TranslationProviderType.BING_FREE, outcome.providerUsed)
        assertEquals("必应兜底成功", outcome.translatedText)
    }

    @Test
    fun botButtonCache_returnsSlotAndTextFallbackTranslations() {
        val manager = TranslationManager(cache = InMemoryLruTranslationCache(), providers = emptyMap())
        manager.putBotButtonTranslation(
            dialogId = 12345L,
            messageId = 88,
            row = 0,
            col = 1,
            originalText = "Buy Proxy",
            translatedText = "购买代理"
        )
        assertEquals("购买代理", manager.getBotButtonTranslation(12345L, 88, 0, 1, "Buy Proxy"))
        assertEquals("购买代理", manager.getBotButtonTranslation(99999L, 1, 2, 0, "Buy Proxy"))
    }
}
