package com.telefrost.customui.translate

import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.config.TranslationProviderType
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

data class TranslationOutcome(
    val translatedText: String,
    val providerUsed: TranslationProviderType,
    val fromCache: Boolean,
    val elapsedMs: Long
)

/**
 * Central translation orchestrator:
 * - Two-tier L1 LRU + L2 SQLite cache
 * - Optional OpenCC Traditional -> Simplified post-processing & shortcut
 * - Primary engine dispatch with Google, Microsoft, and Telegram fallback
 * - Fast concurrent memory cache for Bot Inline Keyboard in-place button labels
 */
class TranslationManager(
    private val cache: TranslationCache,
    private val providers: Map<TranslationProviderType, TranslationProvider> = defaultProviders()
) {

    // Synchronous O(1) lookup table read from ChatMessageBotButtons.layoutButtons on UI thread
    private val botButtonBySlot = ConcurrentHashMap<String, String>()
    private val botButtonByText = ConcurrentHashMap<String, String>()

    suspend fun translate(
        sourceText: String,
        config: TranslationConfig,
        targetLangOverride: String? = null,
        account: Int = 0
    ): Result<TranslationOutcome> {
        val startedAt = System.currentTimeMillis()
        val trimmed = sourceText.trim()
        if (trimmed.isEmpty()) {
            return Result.success(
                TranslationOutcome(
                    translatedText = sourceText,
                    providerUsed = config.provider,
                    fromCache = true,
                    elapsedMs = 0L
                )
            )
        }

        val effectiveTarget = LanguageHeuristics.normalizeTargetLanguage(
            targetLangOverride ?: config.targetLanguage
        )
        val isSimplifiedTarget = effectiveTarget.equals("zh-CN", ignoreCase = true)

        // OpenCC local shortcut: if text is predominantly Traditional Chinese and target is zh-CN
        if (config.enableOpenCC && isSimplifiedTarget && OpenCcConverter.containsTraditionalChars(trimmed)) {
            val hasForeign = trimmed.any { it in 'A'..'Z' || it in 'a'..'z' }
            if (!hasForeign) {
                val converted = OpenCcConverter.toSimplified(trimmed)
                return Result.success(
                    TranslationOutcome(
                        translatedText = converted,
                        providerUsed = config.provider,
                        fromCache = true,
                        elapsedMs = System.currentTimeMillis() - startedAt
                    )
                )
            }
        }

        // 1) Cache lookup
        val cacheKey = SqliteTranslationCacheStore.buildCacheKey(
            providerName = config.provider.name,
            targetLang = effectiveTarget,
            openCc = config.enableOpenCC,
            sourceText = trimmed
        )
        cache.get(cacheKey)?.let { cached ->
            return Result.success(
                TranslationOutcome(
                    translatedText = cached,
                    providerUsed = config.provider,
                    fromCache = true,
                    elapsedMs = System.currentTimeMillis() - startedAt
                )
            )
        }

        // The native route can still work on the existing Telegram connection when HTTPS providers fail.
        val attemptChain = LinkedHashSet<TranslationProviderType>().apply {
            add(config.provider)
            add(TranslationProviderType.GOOGLE_FREE)
            add(TranslationProviderType.BING_FREE)
            add(TranslationProviderType.TELEGRAM_NATIVE)
        }

        var lastError: Throwable? = null
        for (providerType in attemptChain) {
            val engine = providers[providerType] ?: continue
            val result = engine.translate(
                text = trimmed,
                targetLang = effectiveTarget,
                config = config,
                account = account
            )
            if (result.isSuccess) {
                var translated = result.getOrThrow().trim()
                if (config.enableOpenCC && isSimplifiedTarget) {
                    translated = OpenCcConverter.toSimplified(translated)
                }
                cache.put(
                    key = cacheKey,
                    provider = providerType.name,
                    targetLang = effectiveTarget,
                    translatedText = translated
                )
                return Result.success(
                    TranslationOutcome(
                        translatedText = translated,
                        providerUsed = providerType,
                        fromCache = false,
                        elapsedMs = System.currentTimeMillis() - startedAt
                    )
                )
            } else {
                lastError = result.exceptionOrNull()
            }
        }

        return Result.failure(lastError ?: IllegalStateException("所有翻译引擎均不可用，请检查网络或代理设置"))
    }

    suspend fun translateBatch(
        items: List<String>,
        config: TranslationConfig,
        targetLangOverride: String? = null,
        account: Int = 0,
        maxConcurrency: Int = 4
    ): Map<String, String> = coroutineScope {
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 8))
        val unique = items.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        unique.map { text ->
            async {
                semaphore.withPermit {
                    val outcome = translate(text, config, targetLangOverride, account).getOrNull()
                    if (outcome != null && outcome.translatedText.isNotBlank()) {
                        text to outcome.translatedText
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    fun putBotButtonTranslation(
        dialogId: Long,
        messageId: Int,
        row: Int,
        col: Int,
        originalText: String,
        translatedText: String
    ) {
        val cleanOrig = originalText.trim()
        val cleanTrans = translatedText.trim()
        if (cleanOrig.isEmpty() || cleanTrans.isEmpty()) return
        botButtonBySlot[slotKey(dialogId, messageId, row, col)] = cleanTrans
        botButtonByText[cleanOrig] = cleanTrans
    }

    fun getBotButtonTranslation(
        dialogId: Long,
        messageId: Int,
        row: Int,
        col: Int,
        originalText: CharSequence?
    ): String? {
        botButtonBySlot[slotKey(dialogId, messageId, row, col)]?.let { return it }
        val key = originalText?.toString()?.trim().orEmpty()
        if (key.isEmpty()) return null
        return botButtonByText[key]
    }

    fun cacheEntryCount(): Int = cache.count()

    fun clearAllCaches() {
        cache.clear()
        botButtonBySlot.clear()
        botButtonByText.clear()
    }

    private fun slotKey(dialogId: Long, messageId: Int, row: Int, col: Int): String {
        return "$dialogId:$messageId:$row:$col"
    }

    companion object {
        fun defaultProviders(http: FrostHttpClient = TelegramProxyHttpClient): Map<TranslationProviderType, TranslationProvider> {
            return mapOf(
                TranslationProviderType.GOOGLE_FREE to GoogleFreeProvider(http),
                TranslationProviderType.BING_FREE to BingFreeProvider(http),
                TranslationProviderType.TELEGRAM_NATIVE to TelegramNativeProvider(),
                TranslationProviderType.DEEPL to DeepLProvider(http),
                TranslationProviderType.OPENAI_COMPATIBLE to OpenAiCompatibleProvider(http),
                TranslationProviderType.GEMINI to GeminiProvider(http)
            )
        }
    }
}
