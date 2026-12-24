package com.telefrost.customui.tabs

import android.content.Context
import android.net.Uri
import com.telefrost.customui.safety.SafetyGuard
import kotlinx.coroutines.suspendCancellableCoroutine
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.ChatObject
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLRPC
import kotlin.coroutines.resume

internal data class FeedChannel(val chat: TLRPC.Chat, val dialog: TLRPC.Dialog)
internal data class FeedEntry(val channel: TLRPC.Chat, val message: MessageObject) {
    val key: String get() = "${message.dialogId}:${message.id}"
}

internal data class CachedFeedSnapshot(
    val sources: Set<String>,
    val entries: List<FeedEntry>,
    val incomplete: Boolean,
    val fetchedAtMs: Long,
    val floodWaitSeconds: Int? = null
)

internal class FeedData(context: Context, private val account: Int) {
    private val instance = AccountInstance.getInstance(account)
    private val selfId get() = instance.userConfig.clientUserId
    private val prefs = context.getSharedPreferences("frost_feed_$selfId", Context.MODE_PRIVATE)
    val controller: MessagesController get() = instance.messagesController

    @Volatile
    var lastFloodWaitSeconds: Int? = null
        private set

    fun clearFloodWait() {
        lastFloodWaitSeconds = null
    }

    fun channels(): List<FeedChannel> = ArrayList(controller.allDialogs).mapNotNull { dialog ->
        if (dialog.id >= 0) return@mapNotNull null
        val chat = controller.getChat(-dialog.id) ?: return@mapNotNull null
        FeedChannel(chat, dialog).takeIf { ChatObject.isChannelAndNotMegaGroup(chat) }
    }.distinctBy { it.chat.id }.sortedBy { it.chat.title.orEmpty().lowercase() }

    fun filters(): List<MessagesController.DialogFilter> =
        ArrayList(controller.dialogFilters).filterNot { it.isDefault }

    fun sources(): Set<String> = prefs.getStringSet("sources", emptySet()).orEmpty().toSet()

    fun cachedSnapshot(sources: Set<String>): CachedFeedSnapshot? {
        val snap = memoryCache[cacheKey()] ?: return null
        return snap.takeIf { it.sources == sources }
    }

    fun isSnapshotFresh(snapshot: CachedFeedSnapshot?, nowMs: Long = System.currentTimeMillis()): Boolean =
        snapshot != null && SafetyGuard.isCacheFresh(snapshot.fetchedAtMs, nowMs, SafetyGuard.DEFAULT_FEED_CACHE_TTL_MS)

    fun saveSnapshot(snapshot: CachedFeedSnapshot) {
        memoryCache[cacheKey()] = snapshot
    }

    fun resolveChannels(sources: Set<String>): List<TLRPC.Chat> {
        val folders = filters().filter { "folder:${it.id}" in sources }
        return channels().filter { item ->
            "channel:${item.chat.id}" in sources || folders.any {
                it.includesDialog(instance, item.dialog.id, item.dialog, true)
            }
        }.map { it.chat }
    }

    suspend fun resolvePublicChannel(recommendation: FeedRecommendation): TLRPC.Chat? {
        if (!recommendation.canAddToFeed) return null
        val key = recommendation.username.lowercase()
        val cachedId = prefs.getLong("pub_chat_$key", 0L)
        if (cachedId > 0L) {
            controller.getChat(cachedId)?.takeIf {
                ChatObject.isChannelAndNotMegaGroup(it) && ChatObject.isPublic(it)
            }?.let { return it }
        }
        return suspendCancellableCoroutine { completion ->
            val request = TLRPC.TL_contacts_resolveUsername().apply { username = recommendation.username }
            val connections = instance.connectionsManager
            val id = connections.sendRequest(request) { result, error ->
                val flood = SafetyGuard.parseFloodWaitSeconds(error?.text)
                AndroidUtilities.runOnUIThread {
                    if (flood != null) lastFloodWaitSeconds = flood
                    if (!completion.isActive) return@runOnUIThread
                    val resolved = result as? TLRPC.TL_contacts_resolvedPeer
                    val peer = resolved?.peer as? TLRPC.TL_peerChannel
                    val chat = resolved?.chats?.firstOrNull { it.id == peer?.channel_id }
                        ?.takeIf { ChatObject.isChannelAndNotMegaGroup(it) && ChatObject.isPublic(it) }
                    if (chat != null) {
                        controller.putChat(chat, false)
                        prefs.edit().putLong("pub_chat_$key", chat.id).apply()
                    }
                    completion.resume(chat)
                }
            }
            completion.invokeOnCancellation { connections.cancelRequest(id, true) }
        }
    }

    fun saveSources(next: Set<String>) = prefs.edit().putStringSet("sources", next).apply()
    fun seen(): Set<String> = prefs.getStringSet("seen", emptySet()).orEmpty().toSet()
    fun markSeen(id: String) {
        prefs.edit().putStringSet("seen", (seen() + id).toList().takeLast(3000).toSet()).apply()
    }
    fun hideSeen(): Boolean = prefs.getBoolean("hide_seen", false)
    fun saveHideSeen(value: Boolean) = prefs.edit().putBoolean("hide_seen", value).apply()
    fun archivedLinks(): Set<String> = prefs.getStringSet("links", emptySet()).orEmpty().toSet()
    fun storeLinks(links: List<String>) = prefs.edit().putStringSet("links", archivedLinks() + links).apply()

    suspend fun history(dialogId: Long, offset: Int = 0, count: Int = 24): List<MessageObject>? =
        suspendCancellableCoroutine { completion ->
            val request = TLRPC.TL_messages_getHistory().apply {
                peer = controller.getInputPeer(dialogId)
                offset_id = offset
                limit = count
            }
            val connections = instance.connectionsManager
            val id = connections.sendRequest(request) { result, error ->
                val flood = SafetyGuard.parseFloodWaitSeconds(error?.text)
                val response = result as? TLRPC.messages_Messages
                AndroidUtilities.runOnUIThread {
                    if (flood != null) lastFloodWaitSeconds = flood
                    if (completion.isActive) {
                        val records = response?.let {
                            controller.putUsers(it.users, false)
                            controller.putChats(it.chats, false)
                            it.messages.filterIsInstance<TLRPC.TL_message>()
                                .map { message -> MessageObject(account, message, false, true) }
                        }
                        completion.resume(records)
                    }
                }
            }
            completion.invokeOnCancellation { connections.cancelRequest(id, true) }
        }

    private fun cacheKey(): String = "$account:$selfId"

    private companion object {
        val memoryCache = HashMap<String, CachedFeedSnapshot>()
    }
}

internal enum class SavedKind(val label: String) {
    PHOTO("图片"), VIDEO("视频"), DOCUMENT("文档"), APK("APK"), LINK("链接")
}

internal data class ResourceLink(val url: String, val provider: String, val passcode: String?)

internal object FeedLinks {
    private val urls = Regex("""(?:https?://|magnet:\?)[^\s<>，。；、）”]+""", RegexOption.IGNORE_CASE)
    private val code = Regex("""(?:提取码|访问码|密码)[:：\s]*([a-zA-Z0-9]{4,12})(?![a-zA-Z0-9])""")
    private val providers = mapOf(
        "pan.quark.cn" to "夸克网盘", "aliyundrive.com" to "阿里云盘", "alipan.com" to "阿里云盘",
        "pan.baidu.com" to "百度网盘", "115.com" to "115 网盘", "115cdn.com" to "115 网盘"
    )

    fun inText(text: String): List<ResourceLink> {
        val matches = urls.findAll(text).toList()
        return matches.mapIndexedNotNull { index, match ->
            val url = match.value.trimEnd('.', ',', ';', ')', ']')
            val uri = Uri.parse(url)
            val provider = if (uri.scheme.equals("magnet", true)) "磁力链接" else {
                val host = uri.host?.lowercase() ?: return@mapIndexedNotNull null
                providers.entries.firstOrNull { host == it.key || host.endsWith(".${it.key}") }?.value ?: "网页或直链"
            }
            val nextStart = matches.getOrNull(index + 1)?.range?.first ?: text.length
            val tail = text.substring(match.range.last + 1, minOf(nextStart, match.range.last + 125))
            ResourceLink(url, provider, code.find(tail)?.groupValues?.get(1))
        }.distinctBy { it.url }
    }

    fun inMessage(message: MessageObject): List<ResourceLink> {
        val text = message.feedText()
        val extra = message.messageOwner.entities.orEmpty()
            .filterIsInstance<TLRPC.TL_messageEntityTextUrl>().mapNotNull { it.url }
        val page = MessageObject.getMedia(message)?.webpage?.url
        return inText((listOf(text) + extra + listOfNotNull(page)).joinToString("\n"))
    }
}

internal fun MessageObject.feedText(): String = caption?.toString()?.takeIf { it.isNotBlank() }
    ?: messageText?.toString().orEmpty()

internal fun MessageObject.storageKind(): SavedKind? = when {
    isPhoto -> SavedKind.PHOTO
    isVideo -> SavedKind.VIDEO
    document != null && (FileLoader.getDocumentFileName(document).endsWith(".apk", ignoreCase = true) ||
            document.mime_type == "application/vnd.android.package-archive") -> SavedKind.APK
    document != null -> SavedKind.DOCUMENT
    FeedLinks.inMessage(this).isNotEmpty() -> SavedKind.LINK
    else -> null
}

internal fun MessageObject.previewLocation(): ImageLocation? {
    val media = MessageObject.getMedia(this)
    val photo = media?.photo ?: media?.webpage?.photo
    if (photo != null) {
        val size = FileLoader.getClosestPhotoSizeWithSize(photo.sizes, 480)
        return ImageLocation.getForPhoto(size, photo)
    }
    val selected = document ?: media?.webpage?.document ?: return null
    val size = FileLoader.getClosestPhotoSizeWithSize(selected.thumbs, 480)
    return ImageLocation.getForDocument(size, selected)
}
