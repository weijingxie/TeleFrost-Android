package com.telefrost.customui.tabs

import android.content.Context
import com.telefrost.customui.safety.AdFilterEngine
import com.telefrost.customui.safety.SafetyGuard
import com.telefrost.customui.settings.HardcorePreferences
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessageObject
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SendMessagesHelper
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_keyboard
import kotlin.coroutines.resume

internal data class BotSearchResult(val title: String, val url: String, val category: String)
internal data class BotNextPage(val messageId: Int, val data: ByteArray)
internal data class BotResultPage(
    val botId: Long,
    val results: List<BotSearchResult>,
    val next: BotNextPage?,
    val blockedCount: Int = 0
)

internal data class BuiltinSearchBot(
    val username: String,
    val title: String,
    val description: String,
    val displayHandle: String = username
)

internal object DefaultSearchBots {
    val entries: List<BuiltinSearchBot> = listOf(
        BuiltinSearchBot("soso", "SOSO搜搜", "中文综合搜群与频道"),
        BuiltinSearchBot("kuai", "快搜", "群组、频道与资源索引"),
        BuiltinSearchBot("smss", "神马搜索", "全功能中文资源搜索"),
        BuiltinSearchBot("cjsy", "超级索引", "群组频道极速检索", displayHandle = "CJSY")
    )

    val hotKeywords: List<String> = listOf("AI", "限免", "羊毛", "抽奖", "VPS", "NodeSeek", "Linux.do")

    private val byUsernameLower: Map<String, BuiltinSearchBot> = entries.associateBy { it.username.lowercase(Locale.ROOT) }

    fun displayHandle(username: String): String = byUsernameLower[username.lowercase(Locale.ROOT)]?.displayHandle ?: username
    fun displayTitle(username: String): String = byUsernameLower[username.lowercase(Locale.ROOT)]?.title ?: "@$username"
    fun displayDescription(username: String): String = byUsernameLower[username.lowercase(Locale.ROOT)]?.description.orEmpty()
    fun usernames(): List<String> = entries.map { it.username }

    val defaultAdFilters: List<String> = AdFilterEngine.allDefaultKeywords

    /**
     * Accepts 4..32 character Telegram usernames (legacy/collectible 4-char search bots such as
     * @soso, @kuai, @smss, @CJSY as well as standard 5..32 char usernames), with or without @ or t.me/ prefix.
     */
    fun normalizeUsername(input: String): String? {
        var raw = input.trim()
        for (prefix in listOf("https://t.me/", "http://t.me/", "https://telegram.me/", "http://telegram.me/", "t.me/", "telegram.me/")) {
            if (raw.startsWith(prefix, ignoreCase = true)) {
                raw = raw.substring(prefix.length)
                break
            }
        }
        val name = raw.substringBefore('?').substringBefore('/').trim().removePrefix("@").lowercase(Locale.ROOT)
        return name.takeIf { it.matches(Regex("[a-z][a-z0-9_]{3,31}")) }
    }
}

internal object BotResultParser {
    private val urlPattern = Regex("""(?<![A-Za-z0-9_./@:-])(?:https?://)?(?:t\.me|telegram\.me)/[a-zA-Z0-9_+/?=&%-]+""", RegexOption.IGNORE_CASE)
    private val publicName = Regex("[a-zA-Z0-9_]{4,32}")
    private val invite = Regex("[a-zA-Z0-9_-]{8,128}")

    fun isAd(text: String, filters: Set<String>, url: String = ""): Boolean =
        AdFilterEngine.isBlocked(text, url, filters)

    fun normalizeUrl(text: String): String? {
        val source = text.trim()
        val uri = runCatching { URI(if (source.startsWith("https://", true) || source.startsWith("http://", true)) source else "https://$source") }
            .getOrNull() ?: return null
        if (uri.host?.lowercase(Locale.ROOT) !in setOf("t.me", "telegram.me") ||
            uri.userInfo != null || uri.port != -1) return null
        val parts = uri.rawPath.orEmpty().split('/').filter { it.isNotBlank() }
        val path = when {
            parts.size == 1 && parts[0].startsWith("+") && invite.matches(parts[0].drop(1)) ->
                parts[0]
            parts.size == 2 && parts[0].equals("joinchat", true) && invite.matches(parts[1]) ->
                "joinchat/${parts[1]}"
            parts.size == 3 && parts[0].equals("c", true) && parts[1].isTelegramNumber() && parts[2].isTelegramNumber() ->
                parts.joinToString("/")
            parts.size == 3 && parts[0].equals("s", true) && publicName.matches(parts[1]) && parts[2].isTelegramNumber() ->
                "${parts[1].lowercase(Locale.ROOT)}/${parts[2]}"
            parts.size in 1..2 && publicName.matches(parts[0]) && (parts.size == 1 || parts[1].isTelegramNumber()) ->
                listOf(parts[0].lowercase(Locale.ROOT)).plus(parts.drop(1)).joinToString("/")
            else -> return null
        }
        val args = uri.rawQuery.orEmpty().split('&').filter { it.matches(Regex("""(?:thread|comment)=\d{1,20}""")) }
        return "https://t.me/$path" + if (args.isEmpty()) "" else args.joinToString("&", prefix = "?")
    }

    fun parseTextWithStats(
        text: String,
        filters: Set<String>,
        filterEnabled: Boolean = true
    ): Pair<List<BotSearchResult>, Int> {
        var blocked = 0
        val kept = ArrayList<BotSearchResult>()
        for (line in text.lineSequence()) {
            val matches = urlPattern.findAll(line).toList()
            if (matches.isEmpty()) continue
            if (filterEnabled && isAd(line, filters)) {
                blocked += matches.size
                continue
            }
            for (candidate in matches) {
                val title = line.replace(candidate.value, "").trim(' ', '·', '-', ':', '：', '|', '。')
                val parsed = result(title, candidate.value, if (filterEnabled) filters else emptySet(), filterEnabled)
                if (parsed != null) {
                    kept.add(parsed)
                } else if (filterEnabled && isAd(title, filters, candidate.value)) {
                    blocked++
                }
            }
        }
        return kept.distinctBy { it.url } to blocked
    }

    fun parseText(text: String, filters: Set<String>): List<BotSearchResult> =
        parseTextWithStats(text, filters, filterEnabled = true).first

    fun result(
        title: String,
        url: String,
        filters: Set<String>,
        filterEnabled: Boolean = true
    ): BotSearchResult? {
        if (filterEnabled && isAd(title, filters, url)) return null
        val target = normalizeUrl(url) ?: return null
        val path = URI(target).path
        val name = title.trim().ifBlank { path.removePrefix("/") }.take(125)
        val category = when {
            path.startsWith("/+") || path.startsWith("/joinchat/") -> "群组或频道邀请"
            path.substringAfter('/').contains('/') -> "消息"
            name.contains("群") || name.contains("group", true) -> "群组"
            name.contains("频道") || name.contains("channel", true) -> "频道"
            else -> "Telegram 链接"
        }
        return BotSearchResult(name, target, category)
    }

    fun isNext(text: String): Boolean {
        val label = text.trim().lowercase(Locale.ROOT)
        return label in setOf("▶", "▶️", "→", "›", "»", ">", "next") ||
            label.startsWith("下一页") || label.startsWith("下页") ||
            label.startsWith("加载更多") || label.startsWith("next page")
    }

    private fun String.isTelegramNumber(): Boolean =
        length in 1..20 && all { it in '0'..'9' } && any { it != '0' }
}

private data class RpcOutcome(val response: TLObject?, val errorText: String?)

internal class BotDirectoryData(context: Context, private val account: Int) {
    private val instance = AccountInstance.getInstance(account)
    private val feed = FeedData(context, account)
    private val prefs = context.getSharedPreferences("frost_bot_search_${instance.userConfig.clientUserId}", Context.MODE_PRIVATE)

    init {
        if (!prefs.getBoolean(KEY_SEEDED, false)) {
            val existing = prefs.getStringSet("bots", emptySet()).orEmpty()
            val merged = (existing + DefaultSearchBots.usernames()).map { it.lowercase(Locale.ROOT) }.toSet()
            prefs.edit()
                .putStringSet("bots", merged)
                .putString("selected", prefs.getString("selected", null)?.lowercase(Locale.ROOT) ?: DefaultSearchBots.usernames().first())
                .putBoolean("archive", prefs.getBoolean("archive", true))
                .putBoolean(KEY_SEEDED, true)
                .apply()
        }
        // One-time sync of legacy bot-local blocked words into shared HardcorePreferences ad filter store
        if (!prefs.getBoolean(KEY_FILTERS_MIGRATED, false)) {
            val legacy = prefs.getStringSet("blocked", emptySet()).orEmpty()
            if (legacy.isNotEmpty()) {
                HardcorePreferences.setCustomAdWords(HardcorePreferences.customAdWords() + legacy)
            }
            prefs.edit().putBoolean(KEY_FILTERS_MIGRATED, true).apply()
        }
    }

    fun bots(): List<String> {
        val raw = prefs.getStringSet("bots", emptySet()).orEmpty().map { it.lowercase(Locale.ROOT) }.distinct()
        val builtinOrder = DefaultSearchBots.usernames().withIndex().associate { (i, u) -> u to i }
        return raw.sortedWith(compareBy({ builtinOrder[it] ?: Int.MAX_VALUE }, { it }))
    }

    fun writeBots(bots: List<String>) = prefs.edit().putStringSet("bots", bots.map { it.lowercase(Locale.ROOT) }.toSet()).apply()

    fun restoreDefaultBots(): List<String> {
        val defaults = DefaultSearchBots.usernames()
        val merged = (bots() + defaults).distinct()
        writeBots(merged)
        if (selected() !in merged) writeSelected(defaults.first())
        return bots()
    }

    fun selected(): String? = prefs.getString("selected", null)?.lowercase(Locale.ROOT)
    fun writeSelected(bot: String?) = prefs.edit().putString("selected", bot?.lowercase(Locale.ROOT)).apply()
    fun blocked(): Set<String> = HardcorePreferences.customAdWords()
    fun writeBlocked(words: Set<String>) = HardcorePreferences.setCustomAdWords(words)
    fun archive(): Boolean = prefs.getBoolean("archive", true)
    fun writeArchive(enabled: Boolean) = prefs.edit().putBoolean("archive", enabled).apply()
    fun normalizeUsername(input: String): String? = DefaultSearchBots.normalizeUsername(input)

    fun remainingCooldownSeconds(nowMs: Long = System.currentTimeMillis()): Int =
        SafetyGuard.remainingCooldownSeconds(
            lastSearchAtMs = prefs.getLong(KEY_LAST_SEARCH_MS, 0L),
            floodLockUntilMs = prefs.getLong(KEY_FLOOD_LOCK_UNTIL_MS, 0L),
            nowMs = nowMs,
            cooldownMs = SafetyGuard.DEFAULT_SEARCH_COOLDOWN_MS,
            cooldownEnabled = HardcorePreferences.enabled(HardcorePreferences.KEY_SEARCH_COOLDOWN)
        )

    fun recordSearchAttempt(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_SEARCH_MS, nowMs).apply()
    }

    fun cachedResult(username: String): Pair<String, BotResultPage>? =
        sessionResultCache["${instance.userConfig.clientUserId}:${username.lowercase(Locale.ROOT)}"]

    fun cacheResult(username: String, keyword: String, page: BotResultPage) {
        sessionResultCache["${instance.userConfig.clientUserId}:${username.lowercase(Locale.ROOT)}"] = keyword to page
    }

    fun clearCachedResult(username: String) {
        sessionResultCache.remove("${instance.userConfig.clientUserId}:${username.lowercase(Locale.ROOT)}")
    }

    private fun recordFloodWaitIfAny(errorText: String?) {
        val waitSec = SafetyGuard.parseFloodWaitSeconds(errorText) ?: return
        val lockUntil = System.currentTimeMillis() + waitSec * 1000L
        prefs.edit().putLong(KEY_FLOOD_LOCK_UNTIL_MS, lockUntil).apply()
        error("触发 Telegram 频控保护，已自动暂停搜索 ${waitSec} 秒")
    }

    suspend fun search(username: String, keyword: String): BotResultPage {
        val remaining = remainingCooldownSeconds()
        if (remaining > 0) error("安全冷却中，请 ${remaining} 秒后再搜索")

        val user = resolveBot(username) ?: error("未找到此 Bot（可能已注销或网络异常）")
        val previous = readLocalSnapshot(user.id)
        recordSearchAttempt()

        SendMessagesHelper.getInstance(account).sendMessage(
            SendMessagesHelper.SendMessageParams.of(keyword, user.id, null, null, null, false, null, null, null, false, 0, 0, null, false)
        )
        val page = waitForReplyLowRpc(user.id, previous)
        cacheResult(username, keyword, page)
        if (archive()) instance.messagesController.addDialogToFolder(user.id, 1, -1, 0L)
        return page
    }

    suspend fun next(username: String, botId: Long, keyword: String, page: BotNextPage): BotResultPage {
        val remaining = remainingCooldownSeconds()
        if (remaining > 0) error("安全冷却中，请 ${remaining} 秒后再翻页")

        val bot = instance.messagesController.getUser(botId)
        if (bot == null || !bot.bot) error("当前 Bot 已不可用")
        val previous = readLocalSnapshot(botId)
        recordSearchAttempt()

        val request = TLRPC.TL_messages_getBotCallbackAnswer().apply {
            peer = instance.messagesController.getInputPeer(botId)
            msg_id = page.messageId
            flags = 1
            data = page.data
        }
        val outcome = withTimeoutOrNull(12_000) { rpc(request) }
        recordFloodWaitIfAny(outcome?.errorText)
        if (outcome?.response !is TLRPC.TL_messages_botCallbackAnswer) {
            error("翻页请求失败，请稍后重试")
        }
        val loaded = waitForReplyLowRpc(botId, previous, page.messageId)
        cacheResult(username, keyword, loaded)
        return loaded
    }

    private suspend fun resolveBot(username: String): TLRPC.User? {
        val lower = username.lowercase(Locale.ROOT)
        instance.messagesController.getUser(lower)?.takeIf { it.bot }?.let { return it }
        val cachedId = prefs.getLong("bot_id_$lower", 0L)
        if (cachedId > 0L) {
            instance.messagesController.getUser(cachedId)?.takeIf { it.bot }?.let { return it }
        }
        val request = TLRPC.TL_contacts_resolveUsername().apply { this.username = lower }
        val outcome = withTimeoutOrNull(12_000) { rpc(request) }
        recordFloodWaitIfAny(outcome?.errorText)
        val response = outcome?.response as? TLRPC.TL_contacts_resolvedPeer ?: return null
        instance.messagesController.putUsers(response.users, false)
        instance.messagesController.putChats(response.chats, false)
        val id = (response.peer as? TLRPC.TL_peerUser)?.user_id ?: return null
        return response.users.firstOrNull { it.id == id && it.bot }?.also {
            prefs.edit().putLong("bot_id_$lower", it.id).apply()
        }
    }

    private fun readLocalMessages(botId: Long): List<MessageObject> =
        instance.messagesController.dialogMessage[botId].orEmpty().takeLast(20)

    private fun readLocalSnapshot(botId: Long): Map<Int, Int> =
        readLocalMessages(botId).associate { it.id to signature(it) }

    /**
     * Event-driven reply listener to dramatically cut RPC traffic:
     * waits on NotificationCenter push events and reads in-memory dialogMessage first,
     * falling back to at most 2 getHistory RPCs if push didn't deliver within 5s / 11s.
     */
    private suspend fun waitForReplyLowRpc(
        botId: Long,
        before: Map<Int, Int>,
        editedId: Int? = null
    ): BotResultPage {
        val latestBefore = before.keys.maxOrNull() ?: 0
        val center = NotificationCenter.getInstance(account)
        val wakeups = Channel<Unit>(Channel.CONFLATED)
        val delegate = NotificationCenter.NotificationCenterDelegate { _, _, _ ->
            wakeups.trySend(Unit)
        }
        center.addObserver(delegate, NotificationCenter.didReceiveNewMessages)
        center.addObserver(delegate, NotificationCenter.replaceMessagesObjects)
        center.addObserver(delegate, NotificationCenter.messagesDidLoad)

        var sawReply = false
        var fallbackCalls = 0
        val deadlineMs = System.currentTimeMillis() + 18_000L
        val nextFallbackAtMs = longArrayOf(
            System.currentTimeMillis() + 5_000L,
            System.currentTimeMillis() + 11_000L
        )
        try {
            while (System.currentTimeMillis() < deadlineMs) {
                val now = System.currentTimeMillis()
                val localCandidates = extractChanged(readLocalMessages(botId), latestBefore, before, editedId)
                if (localCandidates.isNotEmpty()) {
                    sawReply = true
                    val parsed = parsePage(botId, localCandidates)
                    if (parsed.results.isNotEmpty() || parsed.next != null) return parsed
                }
                if (fallbackCalls < nextFallbackAtMs.size && now >= nextFallbackAtMs[fallbackCalls]) {
                    fallbackCalls++
                    val remote = withTimeoutOrNull(6_000) { feed.history(botId, count = 15) }.orEmpty()
                    val remoteCandidates = extractChanged(remote, latestBefore, before, editedId)
                    if (remoteCandidates.isNotEmpty()) {
                        sawReply = true
                        val parsed = parsePage(botId, remoteCandidates)
                        if (parsed.results.isNotEmpty() || parsed.next != null) return parsed
                    }
                }
                withTimeoutOrNull(1_200L) { wakeups.receive() } ?: delay(200L)
            }
        } finally {
            center.removeObserver(delegate, NotificationCenter.didReceiveNewMessages)
            center.removeObserver(delegate, NotificationCenter.replaceMessagesObjects)
            center.removeObserver(delegate, NotificationCenter.messagesDidLoad)
            wakeups.close()
        }
        return if (sawReply) BotResultPage(botId, emptyList(), null) else error("Bot 暂未回复，请稍后再试")
    }

    private fun extractChanged(
        messages: List<MessageObject>,
        latestBefore: Int,
        before: Map<Int, Int>,
        editedId: Int?
    ): List<MessageObject> = messages.filter { message ->
        !message.messageOwner.out && (
            message.id > latestBefore ||
                (editedId == null || message.id == editedId) &&
                before[message.id]?.let { it != signature(message) } == true
            )
    }

    private fun parsePage(botId: Long, messages: List<MessageObject>): BotResultPage {
        val filterEnabled = HardcorePreferences.enabled(HardcorePreferences.KEY_AD_FILTER_ENABLED)
        val filters = if (filterEnabled) blocked() else emptySet()
        val results = ArrayList<BotSearchResult>()
        var blockedCount = 0
        var next: BotNextPage? = null
        for (message in messages.sortedBy { it.id }) {
            val text = message.messageOwner.message.orEmpty()
            val (parsedLines, lineBlocked) = BotResultParser.parseTextWithStats(text, filters, filterEnabled)
            results.addAll(parsedLines)
            blockedCount += lineBlocked

            val entities = message.messageOwner.entities.orEmpty()
            for (entity in entities.filterIsInstance<TLRPC.TL_messageEntityTextUrl>()) {
                if (entity.offset < 0 || entity.length < 0 || entity.offset > text.length ||
                    entity.length > text.length - entity.offset) continue
                val label = text.substring(entity.offset, entity.offset + entity.length)
                val url = entity.url.orEmpty()
                val res = BotResultParser.result(label, url, filters, filterEnabled)
                if (res != null) results.add(res) else if (filterEnabled && BotResultParser.isAd(label, filters, url)) blockedCount++
            }
            for (button in buttons(message)) {
                val label = button.text.orEmpty()
                when (val type = button.type) {
                    is TL_keyboard.TL_inlineButtonTypeUrl -> {
                        val url = type.url.orEmpty()
                        val res = BotResultParser.result(label, url, filters, filterEnabled)
                        if (res != null) results.add(res) else if (filterEnabled && BotResultParser.isAd(label, filters, url)) blockedCount++
                    }
                    is TL_keyboard.TL_inlineButtonTypeCallback ->
                        if (!type.requires_password && BotResultParser.isNext(label) && !(filterEnabled && BotResultParser.isAd(label, filters))) {
                            type.data?.takeIf { it.isNotEmpty() && it.size <= 64 }?.let {
                                next = BotNextPage(message.id, it.copyOf())
                            }
                        }
                }
            }
        }
        return BotResultPage(botId, results.distinctBy { it.url }, next, blockedCount)
    }

    private fun buttons(message: MessageObject): List<TL_keyboard.KeyboardInlineButton> =
        (message.messageOwner.reply_markup as? TLRPC.TL_replyInlineMarkup)?.rows.orEmpty().flatMap { it.buttons }

    private fun signature(message: MessageObject): Int =
        31 * message.messageOwner.message.orEmpty().hashCode() + message.messageOwner.edit_date +
            buttons(message).fold(0) { value, button ->
                31 * value + (button.text?.hashCode() ?: 0) +
                    ((button.type as? TL_keyboard.TL_inlineButtonTypeCallback)?.data?.contentHashCode() ?: 0)
            }

    private suspend fun rpc(request: TLObject): RpcOutcome = suspendCancellableCoroutine { continuation ->
        val connections = instance.connectionsManager
        val id = connections.sendRequest(request) { response, error ->
            val errText = error?.text
            AndroidUtilities.runOnUIThread {
                if (continuation.isActive) continuation.resume(RpcOutcome(response, errText))
            }
        }
        continuation.invokeOnCancellation { connections.cancelRequest(id, true) }
    }

    private companion object {
        const val KEY_SEEDED = "builtin_bots_v2_seeded"
        const val KEY_FILTERS_MIGRATED = "shared_ad_filters_migrated_v1"
        const val KEY_LAST_SEARCH_MS = "last_search_at_ms"
        const val KEY_FLOOD_LOCK_UNTIL_MS = "flood_lock_until_ms"
        val sessionResultCache = HashMap<String, Pair<String, BotResultPage>>()
    }
}
