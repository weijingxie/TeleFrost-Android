package com.telefrost.customui.discover

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.DiscoverSearchConfig
import com.telefrost.customui.config.SearchBotProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessageObject
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.browser.Browser
import org.telegram.tgnet.ConnectionsManager
import org.telegram.tgnet.RequestDelegate
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_keyboard
import org.telegram.ui.ActionBar.BaseFragment
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume

sealed class BotSearchOutcome {
    data class Success(
        val botUsername: String,
        val botUserId: Long,
        val page: ParsedBotSearchPage,
        val rawNotice: String? = null
    ) : BotSearchOutcome()

    data class Failure(
        val reason: String,
        val botUsername: String,
        val botUserId: Long = 0L,
        val rawNotice: String? = null
    ) : BotSearchOutcome()
}

/**
 * Runtime Telegram search-bot proxy engine for Phase E (Tab 3):
 * - Resolves @bot_username on demand & persists resolvedUserId for Tab 1 zero-pollution hiding
 * - Silently mutes the proxy bot before querying when autoMuteManagedBots is enabled
 * - Strictly rate-limited (1 query / 1 callback per explicit user tap; ZERO auto-polling)
 * - Captures reply via NotificationCenter (didReceiveNewMessages + replaceMessagesObjects),
 *   skipping transient "searching..." placeholders and feeding replies to SearchBotResultParser
 * - Silently triggers TL_messages_getBotCallbackAnswer for pagination & category callbacks
 */
object FrostSearchBotEngine {

    private const val MIN_REQUEST_INTERVAL_MS = 1_100L
    private const val SEARCH_TIMEOUT_MS = 14_000L
    private const val CALLBACK_TIMEOUT_MS = 12_000L

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var lastRequestElapsedMs: Long = 0L

    /**
     * Resolves a bot username to its numeric Telegram user ID and mutes its notifications if enabled.
     */
    suspend fun resolveBotUserId(
        account: Int,
        rawUsername: String,
        autoMute: Boolean
    ): Pair<Long, String?> {
        val clean = SearchBotProfile.normalizeBotUsername(rawUsername)
        if (clean.length < 3) return 0L to "无效的机器人用户名"

        val ai = AccountInstance.getInstance(account)
        val mc = ai.messagesController

        // 1. Check in-memory user cache first
        val cached = runCatching { mc.getUserOrChat(clean) }.getOrNull()
        if (cached is TLRPC.User && cached.id > 0L) {
            if (autoMute) muteBotSilently(account, cached.id)
            persistResolvedUserId(clean, cached.id)
            return cached.id to null
        }

        // 2. Single on-demand resolveUsername RPC
        val req = TLRPC.TL_contacts_resolveUsername().apply {
            username = clean
        }
        val resolved = withTimeoutOrNull(9_000L) {
            suspendCancellableCoroutine<Pair<Long, String?>> { cont ->
                val reqId = ai.connectionsManager.sendRequest(req) { response, error ->
                    if (!cont.isActive) return@sendRequest
                    if (error != null) {
                        val msg = when {
                            error.text?.contains("USERNAME_NOT_OCCUPIED", ignoreCase = true) == true ->
                                "未找到机器人 @$clean，请检查用户名或在管理中更换 Bot"
                            error.text?.contains("FLOOD_WAIT", ignoreCase = true) == true ->
                                "请求较频繁，请稍后再试"
                            else -> "解析 @$clean 失败：${error.text ?: error.code}"
                        }
                        cont.resume(0L to msg)
                        return@sendRequest
                    }
                    val peerRes = response as? TLRPC.TL_contacts_resolvedPeer
                    if (peerRes == null) {
                        cont.resume(0L to "未能解析 @$clean")
                        return@sendRequest
                    }
                    mainHandler.post {
                        runCatching {
                            mc.putUsers(peerRes.users, false)
                            mc.putChats(peerRes.chats, false)
                        }
                    }
                    val uid = peerRes.peer?.user_id ?: peerRes.users.firstOrNull()?.id ?: 0L
                    if (uid <= 0L) {
                        cont.resume(0L to "@$clean 不是机器人账号，请填写有效的搜群 Bot")
                    } else {
                        cont.resume(uid to null)
                    }
                }
                cont.invokeOnCancellation {
                    runCatching { ai.connectionsManager.cancelRequest(reqId, true) }
                }
            }
        } ?: (0L to "解析 @$clean 超时，请检查网络连接")

        if (resolved.first > 0L) {
            if (autoMute) muteBotSilently(account, resolved.first)
            persistResolvedUserId(clean, resolved.first)
        }
        return resolved
    }

    /**
     * Sends a single search query to the selected @bot and returns the scrubbed, structured results.
     */
    suspend fun search(
        account: Int,
        botUsername: String,
        query: String,
        config: DiscoverSearchConfig
    ): BotSearchOutcome = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        val cleanBot = SearchBotProfile.normalizeBotUsername(botUsername)
        if (cleanQuery.isEmpty()) {
            return@withContext BotSearchOutcome.Failure("请输入搜索关键词", cleanBot)
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastRequestElapsedMs < MIN_REQUEST_INTERVAL_MS) {
            return@withContext BotSearchOutcome.Failure("操作过快，请稍等 1 秒再搜", cleanBot)
        }
        lastRequestElapsedMs = now

        val (botUserId, resolveErr) = resolveBotUserId(account, cleanBot, config.autoMuteManagedBots)
        if (botUserId <= 0L) {
            return@withContext BotSearchOutcome.Failure(resolveErr ?: "无法连接 @$cleanBot", cleanBot)
        }

        val ai = AccountInstance.getInstance(account)
        val baselineTopMsgId = runCatching {
            val cachedMsgs = ai.messagesController.dialogMessage.get(botUserId)
            cachedMsgs?.maxOfOrNull { it.id } ?: 0
        }.getOrDefault(0)

        val rawReply = awaitBotMessage(
            account = account,
            botUserId = botUserId,
            timeoutMs = SEARCH_TIMEOUT_MS,
            previousFingerprint = null,
            minMessageIdExclusive = baselineTopMsgId,
            triggerAction = {
                mainHandler.post {
                    runCatching {
                        val params = SendMessagesHelper.SendMessageParams.of(cleanQuery, botUserId)
                        ai.sendMessagesHelper.sendMessage(params)
                    }
                }
            }
        )

        if (rawReply == null) {
            return@withContext BotSearchOutcome.Failure(
                reason = "@$cleanBot 在 14 秒内未返回结果（部分搜群 Bot 首次使用需打开原会话点一次「开始/验证」）",
                botUsername = cleanBot,
                botUserId = botUserId
            )
        }

        val parsed = SearchBotResultParser.parse(
            reply = rawReply,
            adBlacklist = config.adKeywordBlacklist,
            selfBotUsername = cleanBot
        )
        val rawNotice = if (parsed.items.isEmpty()) {
            rawReply.text.trim().take(220).takeIf { it.isNotEmpty() }
        } else {
            null
        }
        BotSearchOutcome.Success(
            botUsername = cleanBot,
            botUserId = botUserId,
            page = parsed,
            rawNotice = rawNotice
        )
    }

    /**
     * Silently clicks an Inline Keyboard callback button (pagination or filter) via TL_messages_getBotCallbackAnswer.
     */
    suspend fun triggerCallback(
        account: Int,
        botUsername: String,
        botUserId: Long,
        messageId: Int,
        callbackData: ByteArray,
        previousReplyFingerprint: String?,
        config: DiscoverSearchConfig
    ): BotSearchOutcome = withContext(Dispatchers.IO) {
        val cleanBot = SearchBotProfile.normalizeBotUsername(botUsername)
        if (botUserId <= 0L || messageId <= 0 || callbackData.isEmpty()) {
            return@withContext BotSearchOutcome.Failure("翻页上下文已失效，请重新搜索", cleanBot, botUserId)
        }

        val now = SystemClock.elapsedRealtime()
        if (now - lastRequestElapsedMs < MIN_REQUEST_INTERVAL_MS) {
            return@withContext BotSearchOutcome.Failure("翻页过快，请稍等 1 秒", cleanBot, botUserId)
        }
        lastRequestElapsedMs = now

        val ai = AccountInstance.getInstance(account)
        val inputPeer = runCatching { ai.messagesController.getInputPeer(botUserId) }.getOrNull()
        if (inputPeer == null || inputPeer is TLRPC.TL_inputPeerEmpty) {
            return@withContext BotSearchOutcome.Failure("未找到机器人会话信息", cleanBot, botUserId)
        }

        val callbackAnswerAlert = AtomicReference<String?>(null)

        val rawReply = awaitBotMessage(
            account = account,
            botUserId = botUserId,
            timeoutMs = CALLBACK_TIMEOUT_MS,
            previousFingerprint = previousReplyFingerprint,
            minMessageIdExclusive = -1, // Allow in-place edit on same messageId!
            triggerAction = {
                val req = TLRPC.TL_messages_getBotCallbackAnswer().apply {
                    peer = inputPeer
                    msg_id = messageId
                    game = false
                    flags = flags or 1
                    data = callbackData
                }
                ai.connectionsManager.sendRequest(
                    req,
                    RequestDelegate { response, _ ->
                        val ans = response as? TLRPC.TL_messages_botCallbackAnswer
                        val msg = ans?.message?.trim()
                        if (!msg.isNullOrEmpty()) {
                            callbackAnswerAlert.set(msg)
                        }
                    },
                    ConnectionsManager.RequestFlagFailOnServerErrors
                )
            }
        )

        if (rawReply == null) {
            val alertMsg = callbackAnswerAlert.get()
            return@withContext BotSearchOutcome.Failure(
                reason = alertMsg ?: "未收到新一页内容（可能已到达最后一页）",
                botUsername = cleanBot,
                botUserId = botUserId,
                rawNotice = alertMsg
            )
        }

        val parsed = SearchBotResultParser.parse(
            reply = rawReply,
            adBlacklist = config.adKeywordBlacklist,
            selfBotUsername = cleanBot
        )
        BotSearchOutcome.Success(
            botUsername = cleanBot,
            botUserId = botUserId,
            page = parsed,
            rawNotice = callbackAnswerAlert.get()
        )
    }

    /**
     * Opens a parsed search result using Telegram's native preview/join flow.
     */
    fun openResult(
        context: Context,
        fragment: BaseFragment,
        account: Int,
        item: ParsedSearchItem
    ) {
        val url = item.url.trim()
        val username = item.username
        // Direct t.me/username (without message ID or invite hash) opens cleanly via MessagesController
        val isPlainUsernameLink = username != null &&
            !url.contains("/+") &&
            !url.contains("joinchat", ignoreCase = true) &&
            item.type != SearchResultType.MESSAGE &&
            !url.contains('?')

        if (isPlainUsernameLink && username != null) {
            runCatching {
                AccountInstance.getInstance(account).messagesController.openByUserName(username, fragment, 0)
            }.onFailure {
                runCatching { Browser.openUrl(context, url) }
            }
        } else {
            runCatching { Browser.openUrl(context, url) }
        }
    }

    fun fingerprint(page: ParsedBotSearchPage): String {
        val sb = StringBuilder()
        sb.append(page.sourceMessageId).append('|')
        sb.append(page.pageHint.orEmpty()).append('|')
        for (item in page.items.take(8)) {
            sb.append(item.url).append(';')
        }
        return sb.toString()
    }

    fun rawFingerprint(reply: RawBotReply): String {
        val sb = StringBuilder()
        sb.append(reply.messageId).append('|')
        sb.append(reply.text.hashCode()).append('|')
        sb.append(reply.entities.size).append('|')
        sb.append(reply.buttons.size)
        for (b in reply.buttons.take(6)) {
            sb.append(':').append(b.text)
        }
        return sb.toString()
    }

    private suspend fun awaitBotMessage(
        account: Int,
        botUserId: Long,
        timeoutMs: Long,
        previousFingerprint: String?,
        minMessageIdExclusive: Int,
        triggerAction: () -> Unit
    ): RawBotReply? {
        val nc = NotificationCenter.getInstance(account)
        return withTimeoutOrNull(timeoutMs) {
            suspendCancellableCoroutine { cont ->
                var lastTransientReply: RawBotReply? = null

                lateinit var observer: NotificationCenter.NotificationCenterDelegate
                fun cleanup() {
                    mainHandler.post {
                        runCatching {
                            nc.removeObserver(observer, NotificationCenter.didReceiveNewMessages)
                            nc.removeObserver(observer, NotificationCenter.replaceMessagesObjects)
                        }
                    }
                }

                fun handleCandidate(msgObj: MessageObject) {
                    if (!cont.isActive) return
                    val owner = msgObj.messageOwner ?: return
                    if (owner.out || msgObj.isOut) return
                    if (owner is TLRPC.TL_messageService || owner is TLRPC.TL_messageEmpty) return
                    if (minMessageIdExclusive >= 0 && owner.id <= minMessageIdExclusive) return

                    val raw = extractRawBotReply(owner)
                    if (previousFingerprint != null && rawFingerprint(raw) == previousFingerprint) {
                        return
                    }
                    if (SearchBotResultParser.isTransientLoadingReply(raw)) {
                        lastTransientReply = raw
                        return
                    }
                    cleanup()
                    if (cont.isActive) {
                        cont.resume(raw)
                    }
                }

                observer = NotificationCenter.NotificationCenterDelegate { id, _, args ->
                    if (!cont.isActive || args == null || args.size < 2) return@NotificationCenterDelegate
                    val dialogId = (args[0] as? Number)?.toLong() ?: return@NotificationCenterDelegate
                    if (dialogId != botUserId) return@NotificationCenterDelegate
                    @Suppress("UNCHECKED_CAST")
                    val list = args[1] as? ArrayList<MessageObject> ?: return@NotificationCenterDelegate
                    if (id == NotificationCenter.didReceiveNewMessages || id == NotificationCenter.replaceMessagesObjects) {
                        for (msg in list) {
                            if (msg != null) handleCandidate(msg)
                        }
                    }
                }

                mainHandler.post {
                    if (!cont.isActive) return@post
                    nc.addObserver(observer, NotificationCenter.didReceiveNewMessages)
                    nc.addObserver(observer, NotificationCenter.replaceMessagesObjects)
                    triggerAction()
                }

                cont.invokeOnCancellation {
                    cleanup()
                    @Suppress("UNUSED_VARIABLE")
                    val unused = lastTransientReply
                }
            }
        }
    }

    private fun extractRawBotReply(message: TLRPC.Message): RawBotReply {
        val text = message.message ?: ""
        val entities = ArrayList<RawTextEntity>()
        val rawEntities = message.entities
        if (rawEntities != null) {
            for (e in rawEntities) {
                when (e) {
                    is TLRPC.TL_messageEntityTextUrl -> {
                        if (!e.url.isNullOrBlank()) {
                            entities.add(RawTextEntity(offset = e.offset, length = e.length, url = e.url))
                        }
                    }
                    is TLRPC.TL_messageEntityUrl -> {
                        val s = e.offset.coerceIn(0, text.length)
                        val end = (e.offset + e.length).coerceIn(s, text.length)
                        val slice = text.substring(s, end).trim()
                        if (slice.isNotEmpty()) {
                            entities.add(RawTextEntity(offset = e.offset, length = e.length, url = slice))
                        }
                    }
                }
            }
        }

        val buttons = ArrayList<RawInlineButton>()
        val markup = message.reply_markup
        if (markup is TLRPC.TL_replyInlineMarkup) {
            val rows = markup.rows
            if (rows != null) {
                for (rIdx in 0 until rows.size) {
                    val row = rows[rIdx] ?: continue
                    val rowBtns = row.buttons ?: continue
                    for (btn in rowBtns) {
                        if (btn == null) continue
                        val label = btn.text ?: continue
                        val btnType = btn.type
                        when (btnType) {
                            is TL_keyboard.TL_inlineButtonTypeCallback -> {
                                buttons.add(
                                    RawInlineButton(
                                        text = label,
                                        url = null,
                                        callbackData = btnType.data,
                                        rowIndex = rIdx
                                    )
                                )
                            }
                            is TL_keyboard.TL_inlineButtonTypeUrl -> {
                                buttons.add(
                                    RawInlineButton(
                                        text = label,
                                        url = btnType.url,
                                        callbackData = null,
                                        rowIndex = rIdx
                                    )
                                )
                            }
                            is TL_keyboard.TL_inlineButtonTypeUrlAuth -> {
                                buttons.add(
                                    RawInlineButton(
                                        text = label,
                                        url = btnType.url,
                                        callbackData = null,
                                        rowIndex = rIdx
                                    )
                                )
                            }
                            is TL_keyboard.TL_inlineButtonTypeWebView -> {
                                buttons.add(
                                    RawInlineButton(
                                        text = label,
                                        url = btnType.url,
                                        callbackData = null,
                                        rowIndex = rIdx
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        return RawBotReply(
            messageId = message.id,
            text = text,
            entities = entities,
            buttons = buttons
        )
    }

    private fun muteBotSilently(account: Int, botUserId: Long) {
        mainHandler.post {
            runCatching {
                AccountInstance.getInstance(account).notificationsController.muteDialog(botUserId, 0L, true)
            }
        }
    }

    private suspend fun persistResolvedUserId(cleanUsername: String, userId: Long) {
        runCatching {
            val repo = CustomHookBootstrap.requireRepository()
            repo.updateDiscoverSearchConfig { cur -> cur.withResolvedUserId(cleanUsername, userId) }
        }
    }

    @Suppress("unused")
    private fun peerDialogId(peer: TLRPC.Peer?): Long {
        return if (peer != null) DialogObject.getPeerDialogId(peer) else 0L
    }
}
