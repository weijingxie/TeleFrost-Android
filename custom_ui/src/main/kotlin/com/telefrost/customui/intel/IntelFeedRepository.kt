package com.telefrost.customui.intel

import android.content.ClipboardManager
import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import com.telefrost.customui.config.IntelFeedConfig
import com.telefrost.customui.config.IntelSourceMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.DialogObject
import org.telegram.messenger.FileLoader
import org.telegram.messenger.MediaController
import org.telegram.messenger.MessageObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import java.io.File
import kotlin.coroutines.resume

data class IntelChannelOption(
    val dialogId: Long,
    val title: String,
    val unreadCount: Int,
    val lastMessageDate: Int
)

data class IntelFolderOption(
    val folderId: Int,
    val name: String,
    val channelIds: Set<Long>
)

data class IntelFeedItem(
    val dialogId: Long,
    val channelId: Long,
    val channelTitle: String,
    val messageId: Int,
    val dateSec: Int,
    val bodyText: String,
    val mediaBadge: String?,
    val hasUnread: Boolean,
    val entityUrls: List<String>,
    val netdiskLinks: List<ExtractedNetdiskLink>,
    val messageObject: MessageObject
) {
    val uniqueKey: String get() = IntelFeedConfig.itemKey(dialogId, messageId)
}

data class CloudSavedItem(
    val messageId: Int,
    val dateSec: Int,
    val category: CloudFileCategory,
    val title: String,
    val subtitle: String,
    val fileSizeBytes: Long,
    val mimeType: String?,
    val fileName: String?,
    val localPath: String?,
    val entityUrls: List<String>,
    val messageObject: MessageObject
)

data class DownloadedFileItem(
    val name: String,
    val absolutePath: String,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val categoryLabel: String
)

data class CacheSummary(
    val imageBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val documentBytes: Long = 0L,
    val tempCacheBytes: Long = 0L,
    val downloadedFiles: List<DownloadedFileItem> = emptyList()
) {
    val totalBytes: Long get() = imageBytes + videoBytes + documentBytes + tempCacheBytes
}

/**
 * Telegram runtime data repository for Phase D:
 * - Aggregates subscribed channels / Cloud Folders into a reverse-chronological Intel Feed
 * - Loads & classifies Saved Messages into the 5 Personal Cloud categories
 * - Scans Saved Messages + Clipboard + Intel Feed for Netdisk links & extract codes
 * - Sends Quick Memos, saves files locally, scans & cleans media caches
 */
object IntelFeedRepository {

    private const val MAX_CONCURRENT_HISTORY_CALLS = 4
    private const val MAX_CHANNELS_NETWORK_REFRESH = 16
    private const val PER_CHANNEL_HISTORY_LIMIT = 8
    private const val SAVED_CLOUD_HISTORY_LIMIT = 100
    private val mainHandler = Handler(Looper.getMainLooper())

    fun listSubscribedChannels(account: Int): List<IntelChannelOption> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val allDialogs = ArrayList(mc.getAllDialogs())
            val out = ArrayList<IntelChannelOption>()
            for (d in allDialogs) {
                if (d == null || !DialogObject.isChatDialog(d.id)) continue
                val chat = mc.getChat(-d.id) ?: continue
                if (!ChatObject.isChannelAndNotMegaGroup(chat)) continue
                out.add(
                    IntelChannelOption(
                        dialogId = d.id,
                        title = chat.title ?: "未命名频道",
                        unreadCount = d.unread_count,
                        lastMessageDate = d.last_message_date
                    )
                )
            }
            out.sortedByDescending { it.lastMessageDate }
        }.getOrDefault(emptyList())
    }

    fun listChannelFolders(account: Int, channels: List<IntelChannelOption>): List<IntelFolderOption> {
        return runCatching {
            val ai = AccountInstance.getInstance(account)
            val filters = ArrayList(ai.messagesController.getDialogFilters())
            val channelSet = channels.map { it.dialogId }.toSet()
            val out = ArrayList<IntelFolderOption>()
            for (f in filters) {
                if (f == null || f.id == 0) continue
                val matched = HashSet<Long>()
                for (cid in channelSet) {
                    if (f.includesDialog(ai, cid)) {
                        matched.add(cid)
                    }
                }
                if (matched.isNotEmpty()) {
                    out.add(
                        IntelFolderOption(
                            folderId = f.id,
                            name = f.name?.takeIf { it.isNotBlank() } ?: "文件夹 ${f.id}",
                            channelIds = matched
                        )
                    )
                }
            }
            out
        }.getOrDefault(emptyList())
    }

    fun resolveTargetChannels(
        config: IntelFeedConfig,
        allChannels: List<IntelChannelOption>,
        folders: List<IntelFolderOption>
    ): List<IntelChannelOption> {
        return when (config.sourceMode) {
            IntelSourceMode.ALL_CHANNELS -> allChannels
            IntelSourceMode.FOLDER -> {
                val folder = folders.firstOrNull { it.folderId == config.selectedFolderId }
                if (folder != null) {
                    allChannels.filter { it.dialogId in folder.channelIds }
                } else {
                    allChannels
                }
            }
            IntelSourceMode.SELECTED_CHANNELS -> {
                if (config.selectedChannelIds.isEmpty()) {
                    allChannels
                } else {
                    allChannels.filter { it.dialogId in config.selectedChannelIds }
                }
            }
        }
    }

    /**
     * Fast synchronous seed from MessagesController's in-memory dialogMessage cache.
     */
    fun loadCachedFeedItems(
        account: Int,
        channels: List<IntelChannelOption>
    ): List<IntelFeedItem> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val out = ArrayList<IntelFeedItem>()
            for (ch in channels) {
                val cached = mc.dialogMessage.get(ch.dialogId) ?: continue
                val dialog = mc.dialogs_dict.get(ch.dialogId)
                val readMax = dialog?.read_inbox_max_id ?: 0
                for (msgObj in cached) {
                    if (msgObj == null || msgObj.messageOwner == null) continue
                    buildIntelItem(ch, msgObj, readMax)?.let { out.add(it) }
                }
            }
            out.distinctBy { it.uniqueKey }.sortedByDescending { it.dateSec }
        }.getOrDefault(emptyList())
    }

    /**
     * Throttled concurrent incremental fetch of latest posts across selected channels.
     */
    suspend fun fetchFreshFeedItems(
        account: Int,
        channels: List<IntelChannelOption>
    ): List<IntelFeedItem> = coroutineScope {
        val targets = channels.take(MAX_CHANNELS_NETWORK_REFRESH)
        if (targets.isEmpty()) return@coroutineScope emptyList()

        val semaphore = Semaphore(MAX_CONCURRENT_HISTORY_CALLS)
        val mc = AccountInstance.getInstance(account).messagesController

        val batches = targets.map { ch ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val dialog = mc.dialogs_dict.get(ch.dialogId)
                    val readMax = dialog?.read_inbox_max_id ?: 0
                    val msgs = fetchDialogHistory(account, ch.dialogId, PER_CHANNEL_HISTORY_LIMIT)
                    msgs.mapNotNull { msgObj -> buildIntelItem(ch, msgObj, readMax) }
                }
            }
        }.awaitAll()

        batches.flatten()
            .distinctBy { it.uniqueKey }
            .sortedByDescending { it.dateSec }
    }

    suspend fun loadSavedCloudItems(account: Int): List<CloudSavedItem> = withContext(Dispatchers.IO) {
        val selfId = UserConfig.getInstance(account).clientUserId
        if (selfId == 0L) return@withContext emptyList()

        val fetched = fetchDialogHistory(account, selfId, SAVED_CLOUD_HISTORY_LIMIT)
        val messages = if (fetched.isNotEmpty()) {
            fetched
        } else {
            runCatching {
                ArrayList(AccountInstance.getInstance(account).messagesController.dialogMessage.get(selfId).orEmpty())
            }.getOrDefault(emptyList())
        }

        val fl = FileLoader.getInstance(account)
        val out = ArrayList<CloudSavedItem>(messages.size)
        for (msgObj in messages) {
            val owner = msgObj.messageOwner ?: continue
            val text = extractMessageText(msgObj)
            val entityUrls = extractEntityUrls(owner)
            val doc = msgObj.document
            val fileName = doc?.let { FileLoader.getDocumentFileName(it) }?.takeIf { it.isNotBlank() }
            val mimeType = doc?.mime_type?.takeIf { it.isNotBlank() }
            val isPhoto = msgObj.isPhoto || owner.media is TLRPC.TL_messageMediaPhoto
            val isVideo = msgObj.isVideo || msgObj.isRoundVideo
            val hasWebPage = owner.media is TLRPC.TL_messageMediaWebPage &&
                owner.media.webpage != null &&
                owner.media.webpage !is TLRPC.TL_webPageEmpty

            val category = NetdiskLinkParser.classifyCloudCategory(
                isPhoto = isPhoto,
                isVideo = isVideo,
                fileName = fileName,
                mimeType = mimeType,
                text = text,
                hasWebPage = hasWebPage,
                extraEntityUrls = entityUrls
            ) ?: continue

            val localFile = runCatching { fl.getPathToMessage(owner) }.getOrNull()
            val localPath = localFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath
            val sizeBytes = doc?.size ?: localFile?.takeIf { it.exists() }?.length() ?: 0L

            val title = when (category) {
                CloudFileCategory.APK,
                CloudFileCategory.DOCUMENT,
                CloudFileCategory.ALL -> fileName ?: text.ifBlank { "未命名文件" }
                CloudFileCategory.VIDEO -> fileName ?: text.ifBlank { "视频文件" }
                CloudFileCategory.PHOTO -> text.ifBlank { "图片 #${msgObj.id}" }
                CloudFileCategory.LINK -> {
                    val wpTitle = (owner.media as? TLRPC.TL_messageMediaWebPage)?.webpage?.title
                    wpTitle?.takeIf { it.isNotBlank() }
                        ?: text.lineSequence().firstOrNull { it.isNotBlank() }?.take(64)
                        ?: entityUrls.firstOrNull()
                        ?: "网页链接"
                }
            }

            val subtitleParts = ArrayList<String>(3)
            if (sizeBytes > 0L) subtitleParts.add(NetdiskLinkParser.formatFileSize(sizeBytes))
            if (localPath != null) subtitleParts.add("已缓存本地")
            subtitleParts.add(NetdiskLinkParser.formatRelativeTimeZh(owner.date))

            out.add(
                CloudSavedItem(
                    messageId = msgObj.id,
                    dateSec = owner.date,
                    category = category,
                    title = title,
                    subtitle = subtitleParts.filter { it.isNotBlank() }.joinToString(" · "),
                    fileSizeBytes = sizeBytes,
                    mimeType = mimeType,
                    fileName = fileName,
                    localPath = localPath,
                    entityUrls = entityUrls,
                    messageObject = msgObj
                )
            )
        }
        out.sortedByDescending { it.dateSec }
    }

    fun scanAllNetdiskLinks(
        context: Context,
        savedItems: List<CloudSavedItem>,
        intelItems: List<IntelFeedItem>
    ): List<ExtractedNetdiskLink> {
        val collected = ArrayList<ExtractedNetdiskLink>()

        // 1. Clipboard
        val clipText = runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
        }.getOrNull()
        if (!clipText.isNullOrBlank()) {
            collected.addAll(
                NetdiskLinkParser.extractFromText(
                    text = clipText,
                    source = NetdiskSource.CLIPBOARD,
                    sourceTitle = "系统剪贴板",
                    timestampSec = (System.currentTimeMillis() / 1000L).toInt()
                )
            )
        }

        // 2. Saved Messages
        val selfId = runCatching {
            UserConfig.getInstance(UserConfig.selectedAccount).clientUserId
        }.getOrDefault(0L)
        for (saved in savedItems) {
            val rawText = extractMessageText(saved.messageObject)
            if (rawText.isBlank() && saved.entityUrls.isEmpty()) continue
            collected.addAll(
                NetdiskLinkParser.extractFromText(
                    text = rawText,
                    source = NetdiskSource.SAVED_MESSAGES,
                    sourceTitle = "已保存消息",
                    dialogId = selfId,
                    messageId = saved.messageId,
                    timestampSec = saved.dateSec,
                    extraEntityUrls = saved.entityUrls
                )
            )
        }

        // 3. Intel Feed
        for (post in intelItems) {
            collected.addAll(post.netdiskLinks)
        }

        return NetdiskLinkParser.deduplicate(collected)
    }

    suspend fun scanDownloadsAndCache(): CacheSummary = withContext(Dispatchers.IO) {
        val files = ArrayList<DownloadedFileItem>()

        fun scanDir(dir: File?, categoryLabel: String, collectFiles: Boolean): Long {
            if (dir == null || !dir.exists() || !dir.isDirectory) return 0L
            var total = 0L
            val stack = ArrayDeque<File>()
            stack.add(dir)
            while (stack.isNotEmpty()) {
                val cur = stack.removeFirst()
                val children = cur.listFiles() ?: continue
                for (f in children) {
                    if (f.isDirectory) {
                        if (f.name != "." && f.name != "..") stack.add(f)
                    } else if (f.isFile) {
                        val len = f.length()
                        total += len
                        if (collectFiles && len > 0L && !f.name.startsWith(".")) {
                            files.add(
                                DownloadedFileItem(
                                    name = f.name,
                                    absolutePath = f.absolutePath,
                                    sizeBytes = len,
                                    modifiedMs = f.lastModified(),
                                    categoryLabel = categoryLabel
                                )
                            )
                        }
                    }
                }
            }
            return total
        }

        val imgBytes = scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_IMAGE) }.getOrNull(), "图片", true) +
            scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_IMAGE_PUBLIC) }.getOrNull(), "图片", true)
        val vidBytes = scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_VIDEO) }.getOrNull(), "视频", true) +
            scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_VIDEO_PUBLIC) }.getOrNull(), "视频", true)
        val docBytes = scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_DOCUMENT) }.getOrNull(), "文档", true) +
            scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_FILES) }.getOrNull(), "文件", true)
        val cacheBytes = scanDir(runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE) }.getOrNull(), "缓存", false)

        CacheSummary(
            imageBytes = imgBytes,
            videoBytes = vidBytes,
            documentBytes = docBytes,
            tempCacheBytes = cacheBytes,
            downloadedFiles = files.sortedByDescending { it.modifiedMs }.take(80)
        )
    }

    suspend fun clearMediaCache(): Long = withContext(Dispatchers.IO) {
        val dirs = listOfNotNull(
            runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_CACHE) }.getOrNull(),
            runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_IMAGE) }.getOrNull(),
            runCatching { FileLoader.checkDirectory(FileLoader.MEDIA_DIR_VIDEO) }.getOrNull()
        )
        var freed = 0L
        for (dir in dirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            dir.walkBottomUp().forEach { f ->
                if (f.isFile && !f.name.startsWith(".nomedia")) {
                    val len = f.length()
                    if (runCatching { f.delete() }.getOrDefault(false)) {
                        freed += len
                    }
                }
            }
        }
        freed
    }

    fun markIntelItemReadOnServer(account: Int, item: IntelFeedItem) {
        mainHandler.post {
            runCatching {
                CustomHookBridge.getHardcoreMods().grantExplicitReadOnce(account, item.dialogId)
                AccountInstance.getInstance(account).messagesController.markDialogAsRead(
                    item.dialogId,
                    item.messageId,
                    item.messageId,
                    item.dateSec,
                    false,
                    0L,
                    0,
                    true,
                    0
                )
            }
        }
    }

    fun saveMessageToSavedMessages(account: Int, messageObject: MessageObject): Boolean {
        val selfId = UserConfig.getInstance(account).clientUserId
        if (selfId == 0L) return false
        return runCatching {
            val list = ArrayList<MessageObject>(1).apply { add(messageObject) }
            // Preserve source channel jump link when saving to personal Saved Messages
            SendMessagesHelper.getInstance(account).sendMessage(
                list, selfId, false, false, true, 0, 0L
            )
            true
        }.getOrDefault(false)
    }

    fun sendQuickMemo(account: Int, memoText: String): Boolean {
        val cleaned = memoText.trim()
        val selfId = UserConfig.getInstance(account).clientUserId
        if (cleaned.isEmpty() || selfId == 0L) return false
        return runCatching {
            val params = SendMessagesHelper.SendMessageParams.of(
                cleaned, selfId, null, null, null, true, null, null, null, true, 0, 0, null, false
            )
            SendMessagesHelper.getInstance(account).sendMessage(params)
            true
        }.getOrDefault(false)
    }

    fun saveCloudItemLocally(context: Context, account: Int, item: CloudSavedItem): String {
        val owner = item.messageObject.messageOwner
        val fl = FileLoader.getInstance(account)
        val localFile = item.localPath?.let { File(it) }?.takeIf { it.exists() }
            ?: owner?.let { runCatching { fl.getPathToMessage(it) }.getOrNull() }?.takeIf { it.exists() }

        if (localFile != null) {
            val mediaType = when (item.category) {
                CloudFileCategory.PHOTO -> 0
                CloudFileCategory.VIDEO -> 1
                else -> 2
            }
            val savedOk = runCatching {
                MediaController.saveFile(
                    localFile.absolutePath,
                    context,
                    mediaType,
                    item.fileName ?: localFile.name,
                    item.mimeType
                )
                true
            }.getOrDefault(false)
            if (savedOk) return "已开始另存到系统下载/相册"

            return runCatching {
                val dstDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "TeleFrost"
                ).apply { mkdirs() }
                val dst = File(dstDir, item.fileName ?: localFile.name)
                localFile.copyTo(dst, overwrite = true)
                "已保存至 Download/TeleFrost/${dst.name}"
            }.getOrElse { "另存失败：${it.message ?: "请检查存储权限"}" }
        }

        // Trigger download via Telegram FileLoader if not yet cached locally
        val doc = item.messageObject.document
        if (doc != null) {
            runCatching { fl.loadFile(doc, item.messageObject, FileLoader.PRIORITY_HIGH, 0) }
            return "正在从云端下载文件，稍后可再次点击另存本地"
        }
        return "请点击「预览定位」在原消息中加载后保存"
    }

    private suspend fun fetchDialogHistory(
        account: Int,
        dialogId: Long,
        limit: Int
    ): List<MessageObject> {
        val ai = AccountInstance.getInstance(account)
        val inputPeer = runCatching { ai.messagesController.getInputPeer(dialogId) }.getOrNull()
            ?: return emptyList()
        if (inputPeer is TLRPC.TL_inputPeerEmpty) return emptyList()

        val req = TLRPC.TL_messages_getHistory().apply {
            peer = inputPeer
            this.limit = limit
            offset_id = 0
            offset_date = 0
            add_offset = 0
            max_id = 0
            min_id = 0
            hash = 0L
        }

        return withTimeoutOrNull(8_500L) {
            suspendCancellableCoroutine { cont ->
                val reqId = ai.connectionsManager.sendRequest(req) { response, error ->
                    if (!cont.isActive) return@sendRequest
                    if (error != null || response !is TLRPC.messages_Messages) {
                        cont.resume(emptyList())
                        return@sendRequest
                    }
                    mainHandler.post {
                        runCatching {
                            ai.messagesController.putUsers(response.users, false)
                            ai.messagesController.putChats(response.chats, false)
                        }
                    }
                    val list = ArrayList<MessageObject>(response.messages.size)
                    for (raw in response.messages) {
                        if (raw == null || raw is TLRPC.TL_messageService || raw is TLRPC.TL_messageEmpty) continue
                        list.add(MessageObject(account, raw, false, false))
                    }
                    cont.resume(list)
                }
                cont.invokeOnCancellation {
                    runCatching { ai.connectionsManager.cancelRequest(reqId, true) }
                }
            }
        } ?: emptyList()
    }

    private fun buildIntelItem(
        channel: IntelChannelOption,
        msgObj: MessageObject,
        readMaxId: Int
    ): IntelFeedItem? {
        val owner = msgObj.messageOwner ?: return null
        if (owner is TLRPC.TL_messageService || owner is TLRPC.TL_messageEmpty || msgObj.isSponsored) {
            return null
        }
        val text = extractMessageText(msgObj)
        val mediaBadge = resolveMediaBadge(msgObj, owner)
        if (text.isBlank() && mediaBadge == null) return null

        val entityUrls = extractEntityUrls(owner)
        val netdiskLinks = NetdiskLinkParser.extractFromText(
            text = text,
            source = NetdiskSource.INTEL_FEED,
            sourceTitle = channel.title,
            dialogId = channel.dialogId,
            messageId = msgObj.id,
            timestampSec = owner.date,
            extraEntityUrls = entityUrls
        )
        return IntelFeedItem(
            dialogId = channel.dialogId,
            channelId = -channel.dialogId,
            channelTitle = channel.title,
            messageId = msgObj.id,
            dateSec = owner.date,
            bodyText = text,
            mediaBadge = mediaBadge,
            hasUnread = readMaxId > 0 && msgObj.id > readMaxId,
            entityUrls = entityUrls,
            netdiskLinks = netdiskLinks,
            messageObject = msgObj
        )
    }

    private fun extractMessageText(msgObj: MessageObject): String {
        val raw = msgObj.messageOwner?.message?.trim()
        if (!raw.isNullOrEmpty()) return raw
        val caption = msgObj.caption?.toString()?.trim()
        if (!caption.isNullOrEmpty()) return caption
        return msgObj.messageText?.toString()?.trim().orEmpty()
    }

    private fun extractEntityUrls(owner: TLRPC.Message): List<String> {
        val urls = ArrayList<String>()
        val entities = owner.entities
        if (entities != null) {
            for (e in entities) {
                if (e is TLRPC.TL_messageEntityTextUrl && !e.url.isNullOrBlank()) {
                    urls.add(e.url)
                }
            }
        }
        val wp = (owner.media as? TLRPC.TL_messageMediaWebPage)?.webpage
        if (wp != null && !wp.url.isNullOrBlank()) {
            urls.add(wp.url)
        }
        return urls.distinct()
    }

    private fun resolveMediaBadge(msgObj: MessageObject, owner: TLRPC.Message): String? {
        val doc = msgObj.document
        return when {
            msgObj.isPhoto || owner.media is TLRPC.TL_messageMediaPhoto -> "图片"
            msgObj.isVideo || msgObj.isRoundVideo -> "视频"
            doc != null -> {
                val name = FileLoader.getDocumentFileName(doc).takeIf { it.isNotBlank() } ?: "附件"
                val size = if (doc.size > 0) " · ${NetdiskLinkParser.formatFileSize(doc.size)}" else ""
                "文档：$name$size"
            }
            owner.media is TLRPC.TL_messageMediaWebPage &&
                owner.media.webpage != null &&
                owner.media.webpage !is TLRPC.TL_webPageEmpty -> {
                val title = owner.media.webpage.title?.takeIf { it.isNotBlank() }
                    ?: owner.media.webpage.site_name?.takeIf { it.isNotBlank() }
                    ?: "网页预览"
                "链接：$title"
            }
            else -> null
        }
    }
}
