package com.telefrost.customui.tabs

import android.content.Context
import java.net.URI
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessageObject
import org.telegram.messenger.SendMessagesHelper
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_keyboard
import kotlin.coroutines.resume

internal data class BotSearchResult(val title: String, val url: String, val category: String)
internal data class BotNextPage(val messageId: Int, val data: ByteArray)
internal data class BotResultPage(val botId: Long, val results: List<BotSearchResult>, val next: BotNextPage?)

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

    val defaultAdFilters: List<String> = listOf(
        "广告", "推广", "赞助", "商务合作", "置顶推广", "付费推广",
        "博彩", "棋牌", "菠菜", "赌博", "刷单", "兼职日结",
        "ad:", "sponsored", "[ad]", "【广告】"
    )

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

    fun isAd(text: String, filters: Set<String>): Boolean =
        (DefaultSearchBots.defaultAdFilters + filters).any { it.isNotBlank() && text.contains(it, ignoreCase = true) }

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

    fun parseText(text: String, filters: Set<String>): List<BotSearchResult> = text.lineSequence().flatMap { line ->
        if (isAd(line, filters)) return@flatMap emptySequence()
        urlPattern.findAll(line).mapNotNull { candidate ->
            val title = line.replace(candidate.value, "").trim(' ', '·', '-', ':', '：', '|', '。')
            result(title, candidate.value, filters)
        }
    }.distinctBy { it.url }.toList()

    fun result(title: String, url: String, filters: Set<String>): BotSearchResult? {
        if (isAd(title, filters) || filters.any { it.isNotBlank() && url.contains(it, ignoreCase = true) }) return null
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
    fun blocked(): Set<String> = prefs.getStringSet("blocked", emptySet()).orEmpty().toSet()
    fun writeBlocked(words: Set<String>) = prefs.edit().putStringSet("blocked", words).apply()
    fun archive(): Boolean = prefs.getBoolean("archive", true)
    fun writeArchive(enabled: Boolean) = prefs.edit().putBoolean("archive", enabled).apply()

    fun normalizeUsername(input: String): String? = DefaultSearchBots.normalizeUsername(input)

    suspend fun search(username: String, keyword: String): BotResultPage {
        val user = resolveBot(username) ?: error("未找到此 Bot")
        val previous = readExisting(user.id, "暂时无法读取 Bot 会话")
        SendMessagesHelper.getInstance(account).sendMessage(
            SendMessagesHelper.SendMessageParams.of(keyword, user.id, null, null, null, false, null, null, null, false, 0, 0, null, false)
        )
        val page = waitForPage(user.id, previous)
        if (archive()) instance.messagesController.addDialogToFolder(user.id, 1, -1, 0L)
        return page
    }

    suspend fun next(botId: Long, page: BotNextPage): BotResultPage {
        val bot = instance.messagesController.getUser(botId)
        if (bot == null || !bot.bot) error("当前 Bot 已不可用")
        val previous = readExisting(botId, "暂时无法读取 Bot 会话")
        val request = TLRPC.TL_messages_getBotCallbackAnswer().apply {
            peer = instance.messagesController.getInputPeer(botId)
            msg_id = page.messageId
            flags = 1
            data = page.data
        }
        if (withTimeoutOrNull(12_000) { rpc(request) } !is TLRPC.TL_messages_botCallbackAnswer) {
            error("翻页请求失败，请重试")
        }
        return waitForPage(botId, previous, page.messageId)
    }

    private suspend fun resolveBot(username: String): TLRPC.User? {
        instance.messagesController.getUser(username)?.takeIf { it.bot }?.let { return it }
        val request = TLRPC.TL_contacts_resolveUsername().apply { this.username = username }
        val response = withTimeoutOrNull(12_000) { rpc(request) } as? TLRPC.TL_contacts_resolvedPeer ?: return null
        instance.messagesController.putUsers(response.users, false)
        instance.messagesController.putChats(response.chats, false)
        val id = (response.peer as? TLRPC.TL_peerUser)?.user_id ?: return null
        return response.users.firstOrNull { it.id == id && it.bot }
    }

    private suspend fun readExisting(botId: Long, failure: String): Map<Int, Int> =
        (withTimeoutOrNull(12_000) { feed.history(botId, count = 18) } ?: error(failure)).associate { it.id to signature(it) }

    private suspend fun waitForPage(botId: Long, before: Map<Int, Int>, editedId: Int? = null): BotResultPage {
        val latestBefore = before.keys.maxOrNull() ?: 0
        var sawReply = false
        val page = withTimeoutOrNull(23_000) {
            repeat(10) {
                delay(1_650)
                val recent = withTimeoutOrNull(5_000) { feed.history(botId, count = 20) }.orEmpty()
                val changed = recent.filter { message ->
                    !message.messageOwner.out && (
                        message.id > latestBefore ||
                            (editedId == null || message.id == editedId) &&
                            before[message.id]?.let { it != signature(message) } == true
                    )
                }
                if (changed.isNotEmpty()) {
                    sawReply = true
                    val parsed = parsePage(botId, changed)
                    if (parsed.results.isNotEmpty() || parsed.next != null) return@withTimeoutOrNull parsed
                }
            }
            null
        }
        return page ?: if (sawReply) BotResultPage(botId, emptyList(), null) else error("Bot 暂未回复，请稍后重试")
    }

    private fun parsePage(botId: Long, messages: List<MessageObject>): BotResultPage {
        val filters = blocked()
        val results = ArrayList<BotSearchResult>()
        var next: BotNextPage? = null
        for (message in messages.sortedBy { it.id }) {
            val text = message.messageOwner.message.orEmpty()
            results.addAll(BotResultParser.parseText(text, filters))
            val entities = message.messageOwner.entities.orEmpty()
            for (entity in entities.filterIsInstance<TLRPC.TL_messageEntityTextUrl>()) {
                if (entity.offset < 0 || entity.length < 0 || entity.offset > text.length ||
                    entity.length > text.length - entity.offset) continue
                BotResultParser.result(text.substring(entity.offset, entity.offset + entity.length), entity.url.orEmpty(), filters)
                    ?.let { results.add(it) }
            }
            for (button in buttons(message)) {
                val label = button.text.orEmpty()
                when (val type = button.type) {
                    is TL_keyboard.TL_inlineButtonTypeUrl ->
                        BotResultParser.result(label, type.url.orEmpty(), filters)?.let { results.add(it) }
                    is TL_keyboard.TL_inlineButtonTypeCallback ->
                        if (!type.requires_password && BotResultParser.isNext(label) && !BotResultParser.isAd(label, filters)) {
                            type.data?.takeIf { it.isNotEmpty() && it.size <= 64 }?.let {
                                next = BotNextPage(message.id, it.copyOf())
                            }
                        }
                }
            }
        }
        return BotResultPage(botId, results.distinctBy { it.url }, next)
    }

    private fun buttons(message: MessageObject): List<TL_keyboard.KeyboardInlineButton> =
        (message.messageOwner.reply_markup as? TLRPC.TL_replyInlineMarkup)?.rows.orEmpty().flatMap { it.buttons }

    private fun signature(message: MessageObject): Int =
        31 * message.messageOwner.message.orEmpty().hashCode() + message.messageOwner.edit_date +
            buttons(message).fold(0) { value, button ->
                31 * value + (button.text?.hashCode() ?: 0) +
                    ((button.type as? TL_keyboard.TL_inlineButtonTypeCallback)?.data?.contentHashCode() ?: 0)
            }

    private suspend fun rpc(request: TLObject): TLObject? = suspendCancellableCoroutine { continuation ->
        val connections = instance.connectionsManager
        val id = connections.sendRequest(request) { response, _ ->
            AndroidUtilities.runOnUIThread { if (continuation.isActive) continuation.resume(response) }
        }
        continuation.invokeOnCancellation { connections.cancelRequest(id, true) }
    }

    private companion object {
        const val KEY_SEEDED = "builtin_bots_v2_seeded"
    }
}
