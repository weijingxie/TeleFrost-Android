package com.telefrost.customui.tabs

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.settings.HardcorePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessageObject
import org.telegram.messenger.SendMessagesHelper
import org.telegram.messenger.UserConfig
import org.telegram.messenger.browser.Browser
import org.telegram.ui.CacheControlActivity
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.AvatarDrawable
import org.telegram.ui.Components.BackupImageView
import org.telegram.ui.Components.ShareAlert
import org.telegram.ui.DialogsActivity
import java.io.IOException
import java.text.DateFormat
import java.util.Date

class FrostDiscoverFragment : ComposeHostFragment() {
    private val selfId get() = UserConfig.getInstance(currentAccount).clientUserId
    private var exportMessage: MessageObject? = null

    @Composable
    override fun Content() {
        val context = LocalContext.current
        val repo = remember(currentAccount, selfId) { FeedData(context.applicationContext, currentAccount) }
        val appearance by CustomHookBootstrap.skinConfig.collectAsState()
        val appearanceTick by tabAppearTick.collectAsState()
        val compact = appearance.layout.listDensity == ListDensity.COMPACT
        var sources by remember(repo) { mutableStateOf(repo.sources()) }
        var read by remember(repo) { mutableStateOf(repo.seen()) }
        var hideRead by remember(repo) { mutableStateOf(repo.hideSeen()) }
        var showRecommendations by remember(repo) { mutableStateOf(sources.isEmpty()) }
        var sourceEditor by remember { mutableStateOf(false) }
        var toolbox by remember { mutableStateOf(false) }
        var refresh by remember { mutableIntStateOf(0) }
        var loading by remember { mutableStateOf(false) }
        var incomplete by remember { mutableStateOf(false) }
        var feed by remember(repo) { mutableStateOf(emptyList<FeedEntry>()) }
        var loadedSources by remember(repo) { mutableStateOf(emptySet<String>()) }
        val translations = remember(repo) { androidx.compose.runtime.mutableStateMapOf<String, String>() }
        val translating = remember(repo) { androidx.compose.runtime.mutableStateMapOf<String, Boolean>() }

        LaunchedEffect(repo, sources, refresh, appearanceTick) {
            if (sources.isEmpty()) {
                feed = emptyList()
                loadedSources = emptySet()
                incomplete = false
                loading = false
                return@LaunchedEffect
            }
            loading = true
            val recommended = feedRecommendations.values.flatten().filter { it.sourceKey in sources }
            val publicChannels = coroutineScope {
                recommended.map { entry ->
                    async { withTimeoutOrNull(10_000) { repo.resolvePublicChannel(entry) } }
                }.awaitAll()
            }
            val selected = (repo.resolveChannels(sources) + publicChannels.filterNotNull()).distinctBy { it.id }
            val queue = Semaphore(4)
            val response = coroutineScope {
                selected.map { channel ->
                    async {
                        queue.withPermit {
                            val dialogId = -channel.id
                            val messages = withTimeoutOrNull(15_000) { repo.history(dialogId, count = 12) }
                            val cached = repo.controller.dialogMessage[dialogId].orEmpty()
                            (messages ?: cached).filter { !it.isSponsored && it.id > 0 }.map { FeedEntry(channel, it) } to
                                (messages == null)
                        }
                    }
                }.awaitAll()
            }
            incomplete = publicChannels.any { it == null } || response.any { it.second }
            feed = response.flatMap { it.first }.distinctBy { it.key }.sortedByDescending { it.message.messageOwner.date }
            loadedSources = sources
            loading = false
        }

        val visibleFeed = if (loadedSources == sources) feed.filter { !hideRead || it.key !in read } else emptyList()
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            FrostTabPanel(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FrostTabTitle("情报流", Modifier.weight(1f))
                    TextButton(onClick = { toolbox = true }) { Text("工具箱") }
                    FilledTonalButton(onClick = { sourceEditor = true }) { Text("来源") }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("隐藏已读", Modifier.weight(1f))
                    Switch(
                        checked = hideRead,
                        onCheckedChange = { hideRead = it; repo.saveHideSeen(it) },
                        modifier = Modifier.semantics { contentDescription = "隐藏已读情报" }
                    )
                    TextButton(onClick = { refresh++ }, enabled = !loading && sources.isNotEmpty()) { Text("刷新") }
                }
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 100.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 12.dp)
            ) {
                item {
                    RecommendationPanel(showRecommendations, sources, { showRecommendations = !showRecommendations }) { recommendation ->
                        val key = recommendation.sourceKey
                        val next = if (key in sources) sources - key else sources + key
                        repo.saveSources(next)
                        sources = next
                    }
                }
                val status = when {
                    sources.isEmpty() -> null
                    loading -> "正在更新情报…"
                    incomplete && visibleFeed.isEmpty() -> "推荐频道或其他来源暂不可用，可点「刷新」重试。"
                    incomplete -> "部分来源暂不可用。"
                    feed.isEmpty() -> "所选来源暂无新消息。"
                    visibleFeed.isEmpty() -> "已隐藏全部已读情报。"
                    else -> null
                }
                if (status != null) item {
                    FrostTabPanel {
                        Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(visibleFeed, key = { it.key }) { entry ->
                    val message = entry.message
                    val body = message.feedText()
                    val canShare = canShare(message)
                    FrostTabPanel(padding = PaddingValues(horizontal = 13.dp, vertical = if (compact) 8.dp else 13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AndroidView(
                                modifier = Modifier.size(34.dp),
                                factory = { BackupImageView(it).apply { setRoundRadius(org.telegram.messenger.AndroidUtilities.dp(17f)) } },
                                update = { image ->
                                    val avatar = AvatarDrawable().apply { setInfo(entry.channel) }
                                    image.setForUserOrChat(entry.channel, avatar)
                                }
                            )
                            Text(entry.channel.title.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text(
                                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                                    .format(Date(message.messageOwner.date.toLong() * 1000)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(Modifier.fillMaxWidth().clickable { openOriginal(message) }.padding(top = 8.dp)) {
                            MessagePreview(message)
                            if (body.isNotBlank()) Text(body, maxLines = if (compact) 3 else 7, overflow = TextOverflow.Ellipsis)
                        }
                        translations[entry.key]?.let { Text(it, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.primary) }
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            TextButton(onClick = {
                                repo.markSeen(entry.key)
                                read = repo.seen()
                            }, enabled = entry.key !in read) { Text(if (entry.key in read) "已读" else "标为已读") }
                            TextButton({ saveToSelf(message) }, enabled = canShare) { Text("收藏") }
                            TextButton({ forward(message) }, enabled = canShare) { Text("转发") }
                            if (HardcorePreferences.enabled("quick_translation")) {
                                TextButton(onClick = {
                                    translating[entry.key] = true
                                    CustomHookBridge.getTranslationHook().translateTextAsync(
                                        currentAccount, body, null, false,
                                        object : CustomHookBridge.TranslationResultCallback {
                                            override fun onSuccess(translatedText: String) {
                                                translating.remove(entry.key)
                                                translations[entry.key] = translatedText
                                            }
                                            override fun onError(reason: String) {
                                                translating.remove(entry.key)
                                                toast("翻译暂不可用")
                                            }
                                        }
                                    )
                                }, enabled = body.isNotBlank() && translating[entry.key] != true) {
                                    Text(if (translating[entry.key] == true) "翻译中" else "翻译")
                                }
                            }
                        }
                    }
                }
            }
        }

        if (sourceEditor) SourceEditor(repo, sources, { sourceEditor = false }) {
            sources = it
            repo.saveSources(it)
            sourceEditor = false
        }
        if (toolbox) Toolbox(repo) { toolbox = false }
    }

    @Composable
    private fun RecommendationPanel(
        expanded: Boolean,
        selected: Set<String>,
        toggleExpanded: () -> Unit,
        toggleSource: (FeedRecommendation) -> Unit
    ) {
        FrostTabPanel {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("推荐频道", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = toggleExpanded) { Text(if (expanded) "收起" else "展开") }
            }
            if (expanded) {
                feedRecommendations.forEach { (category, recommendations) ->
                    Text(category, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                    recommendations.forEach { recommendation ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f).clickable {
                                parentActivity?.let { Browser.openUrl(it, recommendation.url) }
                            }.padding(vertical = 8.dp)) {
                                Text(recommendation.title, style = MaterialTheme.typography.titleSmall)
                                Text(recommendation.description, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            if (recommendation.sourceKey in selected) {
                                TextButton(onClick = { toggleSource(recommendation) }) { Text("移除") }
                            } else {
                                FilledTonalButton(onClick = { toggleSource(recommendation) }) { Text("添加") }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun SourceEditor(repo: FeedData, current: Set<String>, dismiss: () -> Unit, save: (Set<String>) -> Unit) {
        var selected by remember { mutableStateOf(current) }
        val folders = repo.filters().map { "folder:${it.id}" to it.name }
        val channels = repo.channels().map { "channel:${it.chat.id}" to it.chat.title }
        val recommendations = feedRecommendations.values.flatten()
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("情报来源") },
            text = {
                LazyColumn(Modifier.height(360.dp)) {
                    if (folders.isNotEmpty()) item { Text("文件夹", style = MaterialTheme.typography.titleSmall) }
                    items(folders) { (id, title) -> SourceRow(title.orEmpty(), id in selected) {
                        selected = if (id in selected) selected - id else selected + id
                    } }
                    if (channels.isNotEmpty()) item { Text("频道", style = MaterialTheme.typography.titleSmall) }
                    items(channels) { (id, title) -> SourceRow(title.orEmpty(), id in selected) {
                        selected = if (id in selected) selected - id else selected + id
                    } }
                    item { Text("推荐频道", style = MaterialTheme.typography.titleSmall) }
                    items(recommendations) { recommendation ->
                        val key = recommendation.sourceKey
                        SourceRow(recommendation.title, key in selected) {
                            selected = if (key in selected) selected - key else selected + key
                        }
                    }
                }
            },
            confirmButton = { TextButton({ save(selected) }) { Text("保存") } },
            dismissButton = { TextButton(dismiss) { Text("取消") } }
        )
    }

    @Composable
    private fun SourceRow(title: String, selected: Boolean, toggle: () -> Unit) {
        Row(Modifier.fillMaxWidth().clickable(onClick = toggle), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(selected, null, Modifier.padding(12.dp))
            Text(title)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun Toolbox(repo: FeedData, dismiss: () -> Unit) {
        var panel by remember { mutableStateOf("个人云盘") }
        var category by remember { mutableStateOf(SavedKind.PHOTO) }
        var query by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf(emptyList<MessageObject>()) }
        var clipboardLinks by remember { mutableStateOf(emptyList<ResourceLink>()) }
        var archived by remember { mutableStateOf(repo.archivedLinks()) }
        var page by remember { mutableIntStateOf(0) }
        var fetchError by remember { mutableStateOf(false) }
        var loading by remember { mutableStateOf(false) }
        var end by remember { mutableStateOf(false) }

        LaunchedEffect(page, repo) {
            loading = true
            val offset = if (page == 0) 0 else saved.lastOrNull()?.id ?: 0
            val result = withTimeoutOrNull(15_000) { repo.history(selfId, offset, 50) }
            fetchError = result == null
            if (result != null) {
                val next = if (page == 0) result else (saved + result).distinctBy { it.id }
                end = result.size < 50 || next.size == saved.size
                saved = next
            }
            loading = false
        }

        ModalBottomSheet(onDismissRequest = dismiss) {
            LazyColumn(
                Modifier.fillMaxWidth().height(510.dp).navigationBarsPadding(),
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        for (tab in listOf("个人云盘", "资源链接", "快捷备忘", "下载与缓存")) {
                            FilterChip(panel == tab, { panel = tab }, { Text(tab) }, Modifier.padding(end = 7.dp))
                        }
                    }
                }
                when (panel) {
                    "个人云盘" -> {
                        item {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                SavedKind.entries.forEach { item ->
                                    FilterChip(category == item, { category = item }, { Text(item.label) }, Modifier.padding(end = 6.dp))
                                }
                            }
                            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("分类内搜索") }, singleLine = true)
                        }
                        val matching = saved.filter {
                            val fileName = it.document?.let { doc -> FileLoader.getDocumentFileName(doc) }.orEmpty()
                            it.storageKind() == category && (it.feedText().contains(query, true) || fileName.contains(query, true))
                        }
                        if (matching.isEmpty() && !loading) item { Text("当前分类未找到内容。") }
                        items(matching, key = { it.id }) { message ->
                            val name = message.document?.let { FileLoader.getDocumentFileName(it) }.orEmpty()
                            val desc = name.ifBlank { message.feedText().ifBlank { category.label } }
                            Text(desc, Modifier.fillMaxWidth().clickable { dismiss(); openOriginal(message) },
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                TextButton({ dismiss(); openOriginal(message) }) { Text("打开") }
                                TextButton({ dismiss(); forward(message) }, enabled = canShare(message)) { Text("转发") }
                                TextButton({ export(message) }, enabled = canShare(message) && category != SavedKind.LINK) { Text("保存到本地") }
                            }
                        }
                    }
                    "资源链接" -> {
                        item {
                            TextButton({
                                val clipboard = parentActivity?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString().orEmpty()
                                clipboardLinks = FeedLinks.inText(text)
                                if (clipboardLinks.isEmpty()) toast("剪贴板中未找到资源链接")
                            }) { Text("从剪贴板提取") }
                            if (clipboardLinks.isNotEmpty()) TextButton({
                                repo.storeLinks(clipboardLinks.map { if (it.passcode == null) it.url else "${it.url} 提取码：${it.passcode}" })
                                archived = repo.archivedLinks()
                            }) { Text("归档提取结果") }
                        }
                        val links = (clipboardLinks + saved.flatMap(FeedLinks::inMessage) +
                            archived.flatMap { FeedLinks.inText(it) }).distinctBy { it.url }
                        links.groupBy { it.provider }.forEach { (provider, group) ->
                            item { Text(provider, style = MaterialTheme.typography.titleSmall) }
                            items(group, key = { it.url }) { link ->
                                Text(link.url, Modifier.fillMaxWidth().clickable { openLink(link) }, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                link.passcode?.let { code ->
                                    TextButton({ copyCode(code) }) { Text("复制提取码") }
                                }
                            }
                        }
                        if (links.isEmpty() && !loading) item { Text("还没有找到链接。") }
                    }
                    "快捷备忘" -> {
                        item {
                            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("备忘或待办") }, maxLines = 5)
                            TextButton({
                                val text = note.trim()
                                SendMessagesHelper.getInstance(currentAccount).sendMessage(
                                    SendMessagesHelper.SendMessageParams.of(text, selfId, null, null, null, false, null, null, null, true, 0, 0, null, false)
                                )
                                note = ""
                                toast("已提交到「已保存消息」")
                            }, enabled = note.isNotBlank() && selfId != 0L) { Text("保存备忘") }
                        }
                    }
                    else -> item {
                        TextButton({
                            dismiss()
                            presentFragment(DialogsActivity(Bundle().apply { putBoolean("frost_open_downloads", true) })
                                .also { it.setCurrentAccount(currentAccount) })
                        }) { Text("打开下载管理") }
                        TextButton({
                            dismiss()
                            presentFragment(CacheControlActivity().also { it.setCurrentAccount(currentAccount) })
                        }) { Text("查看与清理缓存") }
                    }
                }
                if (panel == "个人云盘" || panel == "资源链接") {
                    item {
                        if (loading) Text("正在读取已保存消息")
                        if (fetchError) Text("暂时无法读取已保存消息。")
                        if (!end && !loading) TextButton({ page++ }) { Text(if (fetchError) "重试" else "加载更多") }
                    }
                }
            }
        }
    }

    @Composable
    private fun MessagePreview(message: MessageObject) {
        val location = remember(message) { message.previewLocation() } ?: return
        AndroidView(modifier = Modifier.fillMaxWidth().height(138.dp), factory = { BackupImageView(it) }, update = {
            it.setImage(location, "480_260", null as Drawable?, message)
        })
    }

    private fun canShare(message: MessageObject): Boolean =
        !message.messageOwner.noforwards && message.messageOwner.ttl_period == 0 &&
            (MessageObject.getMedia(message)?.ttl_seconds ?: 0) == 0 &&
            !AccountInstance.getInstance(currentAccount).messagesController.isPeerNoForwards(message.dialogId)

    private fun openOriginal(message: MessageObject) {
        val args = Bundle().apply {
            if (message.dialogId < 0) putLong("chat_id", -message.dialogId) else putLong("user_id", message.dialogId)
            putInt("message_id", message.id)
        }
        if (AccountInstance.getInstance(currentAccount).messagesController.checkCanOpenChat(args, this)) {
            presentFragment(ChatActivity(args).also { it.setCurrentAccount(currentAccount) })
        }
    }

    private fun saveToSelf(message: MessageObject) {
        if (selfId == 0L || !canShare(message)) return
        val result = SendMessagesHelper.getInstance(currentAccount).sendMessage(arrayListOf(message), selfId, false, false, true, 0, 0L)
        toast(if (result == 0) "已提交到「已保存消息」" else "此消息暂时无法收藏")
    }

    private fun forward(message: MessageObject) {
        val context = parentActivity ?: return
        if (!canShare(message)) return
        showDialog(ShareAlert(context, arrayListOf(message), null, message.dialogId < 0, null, false))
    }

    private fun openLink(link: ResourceLink) {
        parentActivity?.let { Browser.openUrl(it, link.url) }
    }

    private fun copyCode(code: String) {
        val manager = parentActivity?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        manager.setPrimaryClip(ClipData.newPlainText("提取码", code))
        toast("已复制提取码")
    }

    private fun export(message: MessageObject) {
        if (!canShare(message)) return
        val document = message.document
        val suggested = document?.let { FileLoader.getDocumentFileName(it) }.orEmpty().ifBlank { "TeleFrost-${message.id}.jpg" }
        exportMessage = message
        try {
            startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = document?.mime_type ?: "image/jpeg"
                putExtra(Intent.EXTRA_TITLE, suggested)
            }, EXPORT_REQUEST)
        } catch (_: android.content.ActivityNotFoundException) {
            exportMessage = null
            toast("系统文件选择器不可用")
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode != EXPORT_REQUEST) return
        val message = exportMessage.also { exportMessage = null } ?: return
        if (resultCode != Activity.RESULT_OK || !canShare(message)) return
        val uri = data?.data ?: return
        val resolver = parentActivity?.contentResolver ?: return
        val loader = AccountInstance.getInstance(currentAccount).fileLoader
        lifecycleScope.launch {
            val existing = withContext(Dispatchers.IO) { loader.getPathToMessage(message.messageOwner) }
            if (!existing.isFile) {
                val document = message.document
                if (document != null) {
                    loader.loadFile(document, message, FileLoader.PRIORITY_NORMAL, 0)
                } else {
                    val photo = MessageObject.getMedia(message)?.photo
                    val size = photo?.let { FileLoader.getClosestPhotoSizeWithSize(it.sizes, 1600) }
                    val location = ImageLocation.getForPhoto(size, photo)
                    if (location != null) loader.loadFile(location, message, "jpg", FileLoader.PRIORITY_NORMAL, 0)
                }
                toast("正在下载文件")
            }
            val written = withContext(Dispatchers.IO) {
                withTimeoutOrNull(120_000) {
                    var file = loader.getPathToMessage(message.messageOwner)
                    while (!file.isFile) {
                        delay(600)
                        file = loader.getPathToMessage(message.messageOwner)
                    }
                    try {
                        resolver.openOutputStream(uri, "w")?.use { out -> file.inputStream().use { it.copyTo(out) } } != null
                    } catch (_: IOException) {
                        false
                    } catch (_: SecurityException) {
                        false
                    }
                } == true
            }
            toast(if (written) "文件已保存" else "未能保存文件")
        }
    }

    private fun toast(text: String) {
        parentActivity?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        const val EXPORT_REQUEST = 13828
    }
}
