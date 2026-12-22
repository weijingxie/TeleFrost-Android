package com.telefrost.customui.translate

import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.config.TranslationProviderType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslationProvidersParseTest {

    private class FakeHttpClient(
        private val onGet: (String, Map<String, String>) -> HttpResponseData = { _, _ -> HttpResponseData(404, "") },
        private val onPost: (String, String, Map<String, String>) -> HttpResponseData = { _, _, _ -> HttpResponseData(404, "") }
    ) : FrostHttpClient {
        override fun get(url: String, headers: Map<String, String>): HttpResponseData = onGet(url, headers)
        override fun post(url: String, body: String, contentType: String, headers: Map<String, String>): HttpResponseData =
            onPost(url, body, headers)
    }

    @Test
    fun googleFreeProvider_parsesMultiSegmentResponse() = runTest {
        val fake = FakeHttpClient(
            onGet = { _, _ ->
                HttpResponseData(
                    200,
                    """[[["你好，","Hello, ",null,null,10],["清霜电报！","TeleFrost!",null,null,10]],null,"en"]"""
                )
            }
        )
        val res = GoogleFreeProvider(fake).translate("Hello, TeleFrost!", "zh-CN", TranslationConfig())
        assertTrue(res.isSuccess)
        assertEquals("你好，清霜电报！", res.getOrThrow())
    }

    @Test
    fun bingFreeProvider_fetchesAuthTokenAndParsesTranslation() = runTest {
        val fake = FakeHttpClient(
            onGet = { url, _ ->
                if (url.contains("/translate/auth")) HttpResponseData(200, "jwt-token-123")
                else HttpResponseData(404, "")
            },
            onPost = { _, _, headers ->
                assertEquals("Bearer jwt-token-123", headers["Authorization"])
                HttpResponseData(200, """[{"translations":[{"text":"欢迎使用清霜电报","to":"zh-Hans"}]}]""")
            }
        )
        val res = BingFreeProvider(fake).translate("Welcome to TeleFrost", "zh-CN", TranslationConfig())
        assertTrue(res.isSuccess)
        assertEquals("欢迎使用清霜电报", res.getOrThrow())
    }

    @Test
    fun deepLProvider_usesFreeEndpointForFxKeysAndParsesResponse() = runTest {
        var capturedUrl = ""
        val fake = FakeHttpClient(
            onPost = { url, _, headers ->
                capturedUrl = url
                assertEquals("DeepL-Auth-Key secret-key:fx", headers["Authorization"])
                HttpResponseData(200, """{"translations":[{"text":"深度翻译结果"}]}""")
            }
        )
        val cfg = TranslationConfig(provider = TranslationProviderType.DEEPL, customApiKey = "secret-key:fx")
        val res = DeepLProvider(fake).translate("Deep translation", "zh-CN", cfg)
        assertTrue(res.isSuccess)
        assertTrue(capturedUrl.contains("api-free.deepl.com"))
        assertEquals("深度翻译结果", res.getOrThrow())
    }

    @Test
    fun openAiAndGeminiProviders_parseResponsesCleanly() = runTest {
        val openAiFake = FakeHttpClient(
            onPost = { _, _, headers ->
                assertEquals("Bearer sk-test", headers["Authorization"])
                HttpResponseData(200, """{"choices":[{"message":{"content":"模型翻译成功"}}]}""")
            }
        )
        val openAiRes = OpenAiCompatibleProvider(openAiFake).translate(
            "Model translation succeeded",
            "zh-CN",
            TranslationConfig(provider = TranslationProviderType.OPENAI_COMPATIBLE, customApiKey = "sk-test")
        )
        assertEquals("模型翻译成功", openAiRes.getOrThrow())

        val geminiFake = FakeHttpClient(
            onPost = { _, _, headers ->
                assertEquals("gem-key", headers["x-goog-api-key"])
                HttpResponseData(200, """{"candidates":[{"content":{"parts":[{"text":"双子星译文"}]}}]}""")
            }
        )
        val geminiRes = GeminiProvider(geminiFake).translate(
            "Gemini translation",
            "zh-CN",
            TranslationConfig(provider = TranslationProviderType.GEMINI, customApiKey = "gem-key")
        )
        assertEquals("双子星译文", geminiRes.getOrThrow())
    }
}
