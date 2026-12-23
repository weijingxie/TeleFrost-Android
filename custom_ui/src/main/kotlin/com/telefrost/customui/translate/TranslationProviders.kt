package com.telefrost.customui.translate

import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.config.TranslationProviderType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.TLRPC
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlin.coroutines.resume

interface TranslationProvider {
    val type: TranslationProviderType
    suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int = 0
    ): Result<String>
}

internal object TranslationJsonParser {
    val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun parseGoogleResponse(body: String): String {
        val trimmed = body.trimStart()
        if (trimmed.startsWith("<")) {
            error("Google 翻译触发出口 IP 风控 (HTML/302)")
        }
        val root = json.parseToJsonElement(trimmed).jsonArray
        val segments = root.firstOrNull()?.jsonArray ?: error("Empty Google translation segments")
        val sb = StringBuilder()
        for (segment in segments) {
            val part = (segment as? JsonArray)?.firstOrNull()?.jsonPrimitive?.contentOrNull
            if (part != null) sb.append(part)
        }
        val out = sb.toString().trim()
        require(out.isNotEmpty()) { "Blank Google translation result" }
        return out
    }

    fun parseMyMemoryResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val status = root["responseStatus"]?.jsonPrimitive?.intOrNull
            ?: root["responseStatus"]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
            ?: 200
        if (status !in 200..299) {
            val details = root["responseDetails"]?.jsonPrimitive?.contentOrNull.orEmpty()
            error("MyMemory status $status: $details")
        }
        val quotaFinished = root["quotaFinished"]?.jsonPrimitive?.booleanOrNull == true
        if (quotaFinished) {
            error("MyMemory daily quota reached")
        }
        val translated = root["responseData"]?.jsonObject
            ?.get("translatedText")?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(
            translated.isNotEmpty() &&
                !translated.startsWith("INVALID LANGUAGE PAIR", ignoreCase = true) &&
                !translated.startsWith("MYMEMORY WARNING", ignoreCase = true)
        ) { "Invalid MyMemory translation output" }
        return translated
    }

    fun parseBingResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonArray
        val first = root.firstOrNull()?.jsonObject ?: error("Empty Bing response")
        val translations = first["translations"]?.jsonArray ?: error("Missing Bing translations array")
        val text = translations.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
        require(!text.isNullOrEmpty()) { "Blank Bing translation result" }
        return text
    }

    fun parseDeepLResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val translations = root["translations"]?.jsonArray ?: error("Missing DeepL translations array")
        val text = translations.firstOrNull()?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull?.trim()
        require(!text.isNullOrEmpty()) { "Blank DeepL translation result" }
        return text
    }

    fun parseOpenAiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val choices = root["choices"]?.jsonArray ?: error("Missing OpenAI choices")
        val message = choices.firstOrNull()?.jsonObject?.get("message")?.jsonObject
        val content = message?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
        require(!content.isNullOrEmpty()) { "Blank OpenAI translation content" }
        return content
    }

    fun parseGeminiResponse(body: String): String {
        val root = json.parseToJsonElement(body).jsonObject
        val candidates = root["candidates"]?.jsonArray ?: error("Missing Gemini candidates")
        val parts = candidates.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject
            ?.get("parts")?.jsonArray
            ?: error("Missing Gemini parts")
        val sb = StringBuilder()
        for (p in parts) {
            val t = (p as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull
            if (t != null) sb.append(t)
        }
        val out = sb.toString().trim()
        require(out.isNotEmpty()) { "Blank Gemini translation result" }
        return out
    }
}

class GoogleFreeProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.GOOGLE_FREE

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val encodedQ = URLEncoder.encode(text, StandardCharsets.UTF_8.name())
            val encodedTl = URLEncoder.encode(LanguageHeuristics.normalizeTargetLanguage(targetLang), StandardCharsets.UTF_8.name())
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$encodedTl&dt=t&q=$encodedQ"
            val resp = http.get(url)
            if (resp.statusCode !in 200..299) {
                error("Google Translate HTTP ${resp.statusCode}")
            }
            TranslationJsonParser.parseGoogleResponse(resp.body)
        }
    }
}

class BingFreeProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.BING_FREE

    @Volatile
    private var cachedToken: String? = null

    @Volatile
    private var tokenExpiresAtMs: Long = 0L

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getOrFetchToken()
            val bingTarget = mapToBingLang(targetLang)
            val url = "https://api-edge.cognitive.microsofttranslator.com/translate?api-version=3.0&to=$bingTarget"
            val payload = buildJsonArray {
                add(buildJsonObject { put("Text", text) })
            }.toString()
            val resp = http.post(
                url = url,
                body = payload,
                headers = mapOf("Authorization" to "Bearer $token")
            )
            if (resp.statusCode == 401 || resp.statusCode == 403) {
                cachedToken = null
                tokenExpiresAtMs = 0L
                val refreshed = getOrFetchToken()
                val retry = http.post(
                    url = url,
                    body = payload,
                    headers = mapOf("Authorization" to "Bearer $refreshed")
                )
                if (retry.statusCode !in 200..299) error("Bing Translate HTTP ${retry.statusCode}")
                return@runCatching TranslationJsonParser.parseBingResponse(retry.body)
            }
            if (resp.statusCode !in 200..299) {
                error("Bing Translate HTTP ${resp.statusCode}")
            }
            TranslationJsonParser.parseBingResponse(resp.body)
        }
    }

    private fun getOrFetchToken(): String {
        val now = System.currentTimeMillis()
        val existing = cachedToken
        if (!existing.isNullOrBlank() && now < tokenExpiresAtMs) {
            return existing
        }
        val authResp = http.get("https://edge.microsoft.com/translate/auth")
        if (authResp.statusCode !in 200..299 || authResp.body.isBlank()) {
            error("Bing auth HTTP ${authResp.statusCode}")
        }
        val token = authResp.body.trim()
        cachedToken = token
        tokenExpiresAtMs = now + 8 * 60 * 1000L
        return token
    }

    private fun mapToBingLang(lang: String): String {
        return when (LanguageHeuristics.normalizeTargetLanguage(lang).lowercase()) {
            "zh-cn" -> "zh-Hans"
            "zh-tw" -> "zh-Hant"
            else -> lang.trim().ifEmpty { "zh-Hans" }
        }
    }
}

class DeepLProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.DEEPL

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = config.customApiKey?.trim().orEmpty()
            require(apiKey.isNotEmpty()) { "DeepL API Key 未配置" }

            val endpoint = config.customApiEndpoint?.trim()?.takeIf { it.isNotEmpty() }
                ?: if (apiKey.endsWith(":fx")) {
                    "https://api-free.deepl.com/v2/translate"
                } else {
                    "https://api.deepl.com/v2/translate"
                }

            val mappedTarget = when (LanguageHeuristics.normalizeTargetLanguage(targetLang).lowercase()) {
                "zh-cn" -> "ZH-HANS"
                "zh-tw" -> "ZH-HANT"
                "en" -> "EN"
                else -> targetLang.trim().uppercase()
            }

            val payload = buildJsonObject {
                put("text", buildJsonArray { add(JsonPrimitive(text)) })
                put("target_lang", mappedTarget)
            }.toString()

            val resp = http.post(
                url = endpoint,
                body = payload,
                headers = mapOf("Authorization" to "DeepL-Auth-Key $apiKey")
            )
            if (resp.statusCode !in 200..299) {
                error("DeepL HTTP ${resp.statusCode}")
            }
            TranslationJsonParser.parseDeepLResponse(resp.body)
        }
    }
}

class OpenAiCompatibleProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.OPENAI_COMPATIBLE

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = config.customApiKey?.trim().orEmpty()
            require(apiKey.isNotEmpty()) { "OpenAI 兼容 API Key 未配置" }

            val rawEndpoint = config.customApiEndpoint?.trim()?.takeIf { it.isNotEmpty() }
                ?: "https://api.openai.com/v1/chat/completions"
            val endpoint = if (rawEndpoint.endsWith("/chat/completions")) {
                rawEndpoint
            } else {
                rawEndpoint.trimEnd('/') + "/chat/completions"
            }

            val langLabel = friendlyLangLabel(targetLang)
            val payload = buildJsonObject {
                put("model", "gpt-4o-mini")
                put("temperature", 0.1)
                put("messages", buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", "You are a concise, accurate translator. Translate the user's text naturally into $langLabel. Return ONLY the translated text without explanations or quotes.")
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", text)
                    })
                })
            }.toString()

            val resp = http.post(
                url = endpoint,
                body = payload,
                headers = mapOf("Authorization" to "Bearer $apiKey")
            )
            if (resp.statusCode !in 200..299) {
                error("OpenAI HTTP ${resp.statusCode}")
            }
            TranslationJsonParser.parseOpenAiResponse(resp.body)
        }
    }
}

class GeminiProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.GEMINI

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val apiKey = config.customApiKey?.trim().orEmpty()
            require(apiKey.isNotEmpty()) { "Gemini API Key 未配置" }

            val endpoint = config.customApiEndpoint?.trim()?.takeIf { it.isNotEmpty() }
                ?: "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"

            val langLabel = friendlyLangLabel(targetLang)
            val payload = buildJsonObject {
                put("contents", buildJsonArray {
                    add(buildJsonObject {
                        put("parts", buildJsonArray {
                            add(buildJsonObject {
                                put("text", "Translate the following text accurately and naturally into $langLabel. Output ONLY the translation without extra commentary:\n\n$text")
                            })
                        })
                    })
                })
            }.toString()

            val resp = http.post(
                url = endpoint,
                body = payload,
                headers = mapOf("x-goog-api-key" to apiKey)
            )
            if (resp.statusCode !in 200..299) {
                error("Gemini HTTP ${resp.statusCode}")
            }
            TranslationJsonParser.parseGeminiResponse(resp.body)
        }
    }
}

class MyMemoryFreeProvider(
    private val http: FrostHttpClient = TelegramProxyHttpClient
) : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.MYMEMORY_FREE

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val target = mapMyMemoryTarget(targetLang)
            val chunks = splitIntoChunks(text, MAX_CHUNK_CHARS)
            val out = StringBuilder(text.length)
            for ((idx, chunk) in chunks.withIndex()) {
                val clean = chunk.trim()
                if (clean.isEmpty()) {
                    out.append(chunk)
                    continue
                }
                val encodedQ = URLEncoder.encode(clean, StandardCharsets.UTF_8.name())
                val encodedPair = URLEncoder.encode("Autodetect|$target", StandardCharsets.UTF_8.name())
                val url = "https://api.mymemory.translated.net/get?q=$encodedQ&langpair=$encodedPair"
                val resp = http.get(url)
                if (resp.statusCode !in 200..299) {
                    error("MyMemory HTTP ${resp.statusCode}")
                }
                if (idx > 0 && out.isNotEmpty()) out.append('\n')
                out.append(TranslationJsonParser.parseMyMemoryResponse(resp.body))
            }
            val result = out.toString().trim()
            require(result.isNotEmpty()) { "Blank MyMemory result" }
            result
        }
    }

    private fun mapMyMemoryTarget(lang: String): String {
        val norm = LanguageHeuristics.normalizeTargetLanguage(lang)
        return when (norm.lowercase()) {
            "zh-cn", "zh" -> "zh-CN"
            "zh-tw" -> "zh-TW"
            else -> norm
        }
    }

    companion object {
        private const val MAX_CHUNK_CHARS = 420

        internal fun splitIntoChunks(text: String, maxLen: Int = MAX_CHUNK_CHARS): List<String> {
            val trimmed = text.trim()
            if (trimmed.length <= maxLen) return listOf(trimmed)
            val chunks = ArrayList<String>()
            val paragraphs = trimmed.split('\n')
            val current = StringBuilder()

            fun flush() {
                val s = current.toString().trim()
                if (s.isNotEmpty()) chunks.add(s)
                current.clear()
            }

            for (para in paragraphs) {
                val p = para.trim()
                if (p.isEmpty()) continue
                if (p.length <= maxLen) {
                    if (current.isNotEmpty() && current.length + 1 + p.length > maxLen) {
                        flush()
                    }
                    if (current.isNotEmpty()) current.append('\n')
                    current.append(p)
                } else {
                    flush()
                    var pos = 0
                    while (pos < p.length) {
                        var end = (pos + maxLen).coerceAtMost(p.length)
                        if (end < p.length) {
                            val breakIdx = p.lastIndexOfAny(charArrayOf('。', '.', '!', '！', '?', '？', ';', '；', ' '), end)
                            if (breakIdx > pos + maxLen / 2) {
                                end = breakIdx + 1
                            }
                        }
                        chunks.add(p.substring(pos, end).trim())
                        pos = end
                    }
                }
            }
            flush()
            return chunks.ifEmpty { listOf(trimmed.take(maxLen)) }
        }
    }
}

class TelegramNativeProvider : TranslationProvider {

    override val type: TranslationProviderType = TranslationProviderType.TELEGRAM_NATIVE

    override suspend fun translate(
        text: String,
        targetLang: String,
        config: TranslationConfig,
        account: Int
    ): Result<String> {
        val outcome = withTimeoutOrNull(6_500L) {
            suspendCancellableCoroutine<Result<String>> { cont ->
                try {
                    val req = TLRPC.TL_messages_translateText().apply {
                        flags = flags or 2
                        val entityText = TLRPC.TL_textWithEntities().apply { this.text = text }
                        this.text.add(entityText)
                        to_lang = mapTelegramLangCode(targetLang)
                    }
                    val reqId = ConnectionsManager.getInstance(account).sendRequest(req) { response, error ->
                        if (!cont.isActive) return@sendRequest
                        if (response is TLRPC.TL_messages_translateResult && response.result.isNotEmpty()) {
                            val out = response.result[0]?.text?.trim()
                            if (!out.isNullOrEmpty()) {
                                cont.resume(Result.success(out))
                            } else {
                                cont.resume(Result.failure(IllegalStateException("Empty Telegram translation result")))
                            }
                        } else {
                            cont.resume(Result.failure(IllegalStateException(error?.text ?: "Telegram native translate failed")))
                        }
                    }
                    cont.invokeOnCancellation {
                        runCatching { ConnectionsManager.getInstance(account).cancelRequest(reqId, true) }
                    }
                } catch (t: Throwable) {
                    if (cont.isActive) {
                        cont.resume(Result.failure(t))
                    }
                }
            }
        }
        return outcome ?: Result.failure(IllegalStateException("Telegram 原生翻译超时"))
    }

    private fun mapTelegramLangCode(lang: String): String {
        val norm = LanguageHeuristics.normalizeTargetLanguage(lang).lowercase()
        return when {
            norm.startsWith("zh") -> "zh"
            norm.contains("-") -> norm.substringBefore("-")
            else -> norm
        }
    }
}

private fun friendlyLangLabel(lang: String): String {
    return when (LanguageHeuristics.normalizeTargetLanguage(lang).lowercase()) {
        "zh-cn" -> "Simplified Chinese (简体中文)"
        "zh-tw" -> "Traditional Chinese (繁體中文)"
        "en" -> "English"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "ru" -> "Russian"
        "es" -> "Spanish"
        else -> lang
    }
}
