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

    @Test
    fun cooldownBreaker_deprioritizesBlockedGoogleAndUsesMyMemoryImmediately() = runTest {
        var googleCalls = 0
        var myMemoryCalls = 0
        var fakeNow = 1_000_000L

        val blockedGoogle = object : TranslationProvider {
            override val type = TranslationProviderType.GOOGLE_FREE
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                googleCalls++
                return Result.failure(IllegalStateException("Google 翻译触发出口 IP 风控 (HTML/302)"))
            }
        }
        val workingMyMemory = object : TranslationProvider {
            override val type = TranslationProviderType.MYMEMORY_FREE
            override suspend fun translate(text: String, targetLang: String, config: TranslationConfig, account: Int): Result<String> {
                myMemoryCalls++
                return Result.success("已翻译:$text")
            }
        }

        val manager = TranslationManager(
            cache = InMemoryLruTranslationCache(),
            providers = mapOf(
                TranslationProviderType.GOOGLE_FREE to blockedGoogle,
                TranslationProviderType.MYMEMORY_FREE to workingMyMemory
            ),
            nowMsProvider = { fakeNow }
        )
        val cfg = TranslationConfig(provider = TranslationProviderType.GOOGLE_FREE)

        // First call tries Google (fails -> enters cooldown) then falls back to MyMemory
        val first = manager.translate("Hello 1", cfg).getOrThrow()
        assertEquals(TranslationProviderType.MYMEMORY_FREE, first.providerUsed)
        assertEquals("已翻译:Hello 1", first.translatedText)
        assertEquals(1, googleCalls)
        assertEquals(1, myMemoryCalls)

        // Second call within cooldown skips blocked Google and hits MyMemory directly
        fakeNow += 5_000L
        val second = manager.translate("Hello 2", cfg).getOrThrow()
        assertEquals(TranslationProviderType.MYMEMORY_FREE, second.providerUsed)
        assertEquals("已翻译:Hello 2", second.translatedText)
        assertEquals(1, googleCalls)
        assertEquals(2, myMemoryCalls)
    }

    @Test
    fun myMemoryProvider_parsesJsonAndSplitsLongTextIntoBoundedChunks() = runTest {
        val sampleJson = """{"responseData":{"translatedText":"您好，世界！","match":0.85},"quotaFinished":false,"responseStatus":200}"""
        assertEquals("您好，世界！", TranslationJsonParser.parseMyMemoryResponse(sampleJson))

        val longText = buildString {
            repeat(12) { idx ->
                append("Sentence number $idx explains how FrostGram translates long foreign channel posts cleanly without truncation. ")
            }
        }
        val chunks = MyMemoryFreeProvider.splitIntoChunks(longText, maxLen = 200)
        assertTrue("Long text should split into multiple chunks", chunks.size >= 4)
        assertTrue("All chunks must stay within maxLen", chunks.all { it.length <= 200 })

        val stubHttp = object : FrostHttpClient {
            override fun get(url: String, headers: Map<String, String>): HttpResponseData {
                return HttpResponseData(200, sampleJson)
            }
            override fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponseData {
                error("unexpected POST")
            }
        }
        val provider = MyMemoryFreeProvider(stubHttp)
        val translated = provider.translate("Hello world", "zh-CN", TranslationConfig()).getOrThrow()
        assertEquals("您好，世界！", translated)
    }
}
