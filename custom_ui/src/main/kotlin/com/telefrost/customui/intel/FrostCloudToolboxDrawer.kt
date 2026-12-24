package com.telefrost.customui.intel

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Forward
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.skin.FrostAccentPalette
import kotlinx.coroutines.launch
import org.telegram.messenger.AndroidUtilities
import org.telegram.messenger.MessageObject
import java.io.File
import java.util.Locale

private enum class ToolboxTab(val labelZh: String) {
    PERSONAL_CLOUD("个人云盘"),
    NETDISK_EXTRACTOR("网盘提取"),
    QUICK_MEMO("快捷备忘"),
    DOWNLOADS_CACHE("下载清理")
}

/**
 * Top-right slide-over frosted drawer for Tab 2「情报流」:
 * 1. Personal Cloud (Saved Messages refactored into 5 categories: Photo / Video / Document / APK / Link)
 * 2. Netdisk & Extract-Code Extractor (scans Saved Messages + Clipboard + Intel Feed)
 * 3. Quick Memo (1-step send text/todo directly to Saved Messages)
 * 4. Downloads Manager & One-Tap Cache Clean (+ official CacheControlActivity jump)
 */
@Composable
internal fun FrostCloudToolboxDrawer(
    currentAccount: Int,
    activity: Activity?,
    intelItems: List<IntelFeedItem>,
    dark: Boolean,
    accent: Color,
    onDismiss: () -> Unit,
    onOpenSavedMessages: (messageId: Int?) -> Unit,
    onForwardMessage: (MessageObject) -> Unit,
    onOpenOfficialCacheControl: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val primaryText = if (dark) Color.White else Color(0xFF0F172A)
    val secondaryText = if (dark) Color(0xFFD2E0F0) else Color(0xFF475569)
    val panelBg = if (dark) Color(0xEE0B1320) else Color(0xF5F8FAFC)
    val cardBg = if (dark) Color(0x22FFFFFF) else Color(0x100F172A)
    val borderCol = if (dark) Color(0x30FFFFFF) else Color(0x200F172A)

    var activeTab by remember { mutableStateOf(ToolboxTab.PERSONAL_CLOUD) }
    var cloudLoading by remember { mutableStateOf(false) }
    var savedItems by remember { mutableStateOf<List<CloudSavedItem>>(emptyList()) }
    var selectedCategory by remember { mutableStateOf(CloudFileCategory.ALL) }
    var cloudQuery by remember { mutableStateOf("") }

    var netdiskLinks by remember { mutableStateOf<List<ExtractedNetdiskLink>>(emptyList()) }
    var selectedSourceFilter by remember { mutableStateOf<NetdiskSource?>(null) }
    var selectedProviderFilter by remember { mutableStateOf<NetdiskProvider?>(null) }

    var memoDraft by remember { mutableStateOf("") }
    var memoStatus by remember { mutableStateOf<String?>(null) }

    var cacheSummary by remember { mutableStateOf(CacheSummary()) }
    var cacheLoading by remember { mutableStateOf(false) }

    fun refreshCloudAndNetdisk() {
        scope.launch {
            cloudLoading = true
            val loaded = IntelFeedRepository.loadSavedCloudItems(currentAccount)
            savedItems = loaded
            netdiskLinks = IntelFeedRepository.scanAllNetdiskLinks(context, loaded, intelItems)
            cloudLoading = false
        }
    }

    fun refreshCache() {
        scope.launch {
            cacheLoading = true
            cacheSummary = IntelFeedRepository.scanDownloadsAndCache()
            cacheLoading = false
        }
    }

    LaunchedEffect(currentAccount, intelItems.size) {
        refreshCloudAndNetdisk()
    }

    LaunchedEffect(activeTab) {
        if (activeTab == ToolboxTab.DOWNLOADS_CACHE && cacheSummary.totalBytes == 0L && !cacheLoading) {
            refreshCache()
        } else if (activeTab == ToolboxTab.NETDISK_EXTRACTOR) {
            netdiskLinks = IntelFeedRepository.scanAllNetdiskLinks(context, savedItems, intelItems)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim backdrop
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x88040810))
                .clickable(onClick = onDismiss)
        )

        // Right-aligned full-height frosted panel
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .fillMaxHeight()
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp))
                .background(panelBg)
                .border(
                    width = 1.dp,
                    color = borderCol,
                    shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
                )
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Drawer Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloudQueue,
                    contentDescription = null,
                    tint = frostDrawerAccentTint(accent, dark),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "个人云盘 & 工具箱",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = "重构「已保存消息」· 提码 / 备忘 / 缓存一站直达",
                        fontSize = 11.5.sp,
                        color = secondaryText
                    )
                }
                IconButton(onClick = { onOpenSavedMessages(null) }) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "打开已保存消息",
                        tint = secondaryText,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = primaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 4-Tab Segmented Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cardBg)
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                for (tab in ToolboxTab.entries) {
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) accent.copy(alpha = if (dark) 0.42f else 0.22f) else Color.Transparent)
                            .clickable { activeTab = tab }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.labelZh,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) primaryText else secondaryText,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (activeTab) {
                ToolboxTab.PERSONAL_CLOUD -> {
                    PersonalCloudPane(
                        items = savedItems,
                        loading = cloudLoading,
                        selectedCategory = selectedCategory,
                        query = cloudQuery,
                        dark = dark,
                        accent = accent,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        cardBg = cardBg,
                        onSelectCategory = { selectedCategory = it },
                        onQueryChange = { cloudQuery = it },
                        onRefresh = ::refreshCloudAndNetdisk,
                        onPreviewItem = { onOpenSavedMessages(it.messageId) },
                        onForwardItem = { onForwardMessage(it.messageObject) },
                        onSaveLocalItem = { item ->
                            val msg = IntelFeedRepository.saveCloudItemLocally(context, currentAccount, item)
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    )
                }

                ToolboxTab.NETDISK_EXTRACTOR -> {
                    NetdiskExtractorPane(
                        links = netdiskLinks,
                        selectedSource = selectedSourceFilter,
                        selectedProvider = selectedProviderFilter,
                        dark = dark,
                        accent = accent,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        cardBg = cardBg,
                        onSelectSource = { selectedSourceFilter = it },
                        onSelectProvider = { selectedProviderFilter = it },
                        onRescan = {
                            netdiskLinks = IntelFeedRepository.scanAllNetdiskLinks(context, savedItems, intelItems)
                            Toast.makeText(context, "已重新扫描剪贴板、已保存消息与情报流", Toast.LENGTH_SHORT).show()
                        },
                        onCopyText = { label, text ->
                            copyToClipboard(context, label, text)
                            Toast.makeText(context, "已复制：$label", Toast.LENGTH_SHORT).show()
                        },
                        onOpenUrl = { url ->
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                                context.startActivity(intent)
                            }.onFailure {
                                copyToClipboard(context, "资源链接", url)
                                Toast.makeText(context, "未找到可直接打开的应用，链接已复制", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }

                ToolboxTab.QUICK_MEMO -> {
                    QuickMemoPane(
                        draft = memoDraft,
                        statusText = memoStatus,
                        dark = dark,
                        accent = accent,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        cardBg = cardBg,
                        onDraftChange = { memoDraft = it },
                        onSendMemo = {
                            if (memoDraft.isBlank()) {
                                memoStatus = "请先输入备忘或待办内容"
                            } else {
                                val ok = IntelFeedRepository.sendQuickMemo(currentAccount, memoDraft)
                                if (ok) {
                                    memoDraft = ""
                                    memoStatus = "已发送至「已保存消息」云端同步"
                                    refreshCloudAndNetdisk()
                                } else {
                                    memoStatus = "发送失败，请检查账号登录状态"
                                }
                            }
                        },
                        onOpenSaved = { onOpenSavedMessages(null) }
                    )
                }

                ToolboxTab.DOWNLOADS_CACHE -> {
                    DownloadsAndCachePane(
                        summary = cacheSummary,
                        loading = cacheLoading,
                        dark = dark,
                        accent = accent,
                        primaryText = primaryText,
                        secondaryText = secondaryText,
                        cardBg = cardBg,
                        onRefresh = ::refreshCache,
                        onCleanCache = {
                            scope.launch {
                                cacheLoading = true
                                val freed = IntelFeedRepository.clearMediaCache()
                                cacheSummary = IntelFeedRepository.scanDownloadsAndCache()
                                cacheLoading = false
                                Toast.makeText(
                                    context,
                                    "已清理缓存 ${NetdiskLinkParser.formatFileSize(freed)}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        onOpenOfficialCache = onOpenOfficialCacheControl,
                        onOpenFile = { fileItem ->
                            val f = File(fileItem.absolutePath)
                            if (activity != null && f.exists()) {
                                val ext = f.extension.lowercase(Locale.ROOT)
                                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                                    ?: "application/octet-stream"
                                runCatching {
                                    AndroidUtilities.openForView(f, f.name, mime, activity, null, false)
                                }.onFailure {
                                    Toast.makeText(context, "无法打开该文件：${it.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PersonalCloudPane(
    items: List<CloudSavedItem>,
    loading: Boolean,
    selectedCategory: CloudFileCategory,
    query: String,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    cardBg: Color,
    onSelectCategory: (CloudFileCategory) -> Unit,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onPreviewItem: (CloudSavedItem) -> Unit,
    onForwardItem: (CloudSavedItem) -> Unit,
    onSaveLocalItem: (CloudSavedItem) -> Unit
) {
    val filtered = remember(items, selectedCategory, query) {
        val q = query.trim().lowercase(Locale.ROOT)
        items.filter { item ->
            val catOk = selectedCategory == CloudFileCategory.ALL || item.category == selectedCategory
            val qOk = q.isEmpty() ||
                item.title.lowercase(Locale.ROOT).contains(q) ||
                item.subtitle.lowercase(Locale.ROOT).contains(q) ||
                item.entityUrls.any { it.lowercase(Locale.ROOT).contains(q) }
            catOk && qOk
        }
    }

    // 5-Category Horizontal Pills
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        for (cat in CloudFileCategory.entries) {
            val count = if (cat == CloudFileCategory.ALL) items.size else items.count { it.category == cat }
            val selected = selectedCategory == cat
            SmallPill(
                label = "${cat.labelZh} ($count)",
                selected = selected,
                dark = dark,
                accent = accent,
                primaryText = primaryText,
                secondaryText = secondaryText
            ) { onSelectCategory(cat) }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Search + Refresh row
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(cardBg)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = secondaryText,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    Text(text = "搜索文件名、APK 或链接关键词...", fontSize = 12.5.sp, color = secondaryText.copy(alpha = 0.7f))
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = TextStyle(color = primaryText, fontSize = 12.5.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        IconButton(onClick = onRefresh, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = "刷新云盘",
                tint = frostDrawerAccentTint(accent, dark),
                modifier = Modifier.size(19.dp)
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (loading && items.isEmpty()) {
            item(key = "cloud_loading") {
                EmptyBox("正在扫描「已保存消息」云端文件...", secondaryText, cardBg)
            }
        } else if (filtered.isEmpty()) {
            item(key = "cloud_empty") {
                EmptyBox("该分类暂无匹配文件，可在聊天中把图片/文档/APK/链接转发至「已保存消息」", secondaryText, cardBg)
            }
        } else {
            items(filtered, key = { it.messageId }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .clickable { onPreviewItem(item) }
                        .padding(11.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = categoryIcon(item.category),
                            contentDescription = null,
                            tint = frostDrawerAccentTint(accent, dark),
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.category.labelZh} · ${item.subtitle}",
                                fontSize = 11.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MiniActionChip("预览定位", Icons.AutoMirrored.Rounded.OpenInNew, dark, accent, primaryText) {
                            onPreviewItem(item)
                        }
                        MiniActionChip("转发", Icons.AutoMirrored.Rounded.Forward, dark, accent, primaryText) {
                            onForwardItem(item)
                        }
                        if (item.category != CloudFileCategory.LINK) {
                            MiniActionChip("另存本地", Icons.Rounded.Download, dark, accent, primaryText) {
                                onSaveLocalItem(item)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetdiskExtractorPane(
    links: List<ExtractedNetdiskLink>,
    selectedSource: NetdiskSource?,
    selectedProvider: NetdiskProvider?,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    cardBg: Color,
    onSelectSource: (NetdiskSource?) -> Unit,
    onSelectProvider: (NetdiskProvider?) -> Unit,
    onRescan: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onOpenUrl: (String) -> Unit
) {
    val filtered = remember(links, selectedSource, selectedProvider) {
        links.filter { item ->
            (selectedSource == null || item.source == selectedSource) &&
                (selectedProvider == null || item.provider == selectedProvider)
        }
    }

    // Source Filter Row
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmallPill("全部来源 (${links.size})", selectedSource == null, dark, accent, primaryText, secondaryText) {
            onSelectSource(null)
        }
        for (src in NetdiskSource.entries) {
            val cnt = links.count { it.source == src }
            SmallPill("${src.labelZh} ($cnt)", selectedSource == src, dark, accent, primaryText, secondaryText) {
                onSelectSource(src)
            }
        }
        SmallPill("重扫剪贴板", false, dark, accent, primaryText, secondaryText, onClick = onRescan)
    }

    Spacer(modifier = Modifier.height(6.dp))

    // Provider Filter Row
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SmallPill("全部网盘", selectedProvider == null, dark, accent, primaryText, secondaryText) {
            onSelectProvider(null)
        }
        for (prov in NetdiskProvider.entries) {
            val cnt = links.count { it.provider == prov }
            if (cnt > 0 || selectedProvider == prov) {
                SmallPill("${prov.shortTag} ($cnt)", selectedProvider == prov, dark, accent, primaryText, secondaryText) {
                    onSelectProvider(prov)
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (filtered.isEmpty()) {
            item(key = "netdisk_empty") {
                EmptyBox(
                    "暂未扫描到夸克 / 阿里 / 百度 / 115 / PikPak / 磁力或直链。\n复制一条带提取码的网盘分享到剪贴板，点上方「重扫剪贴板」即可秒识别！",
                    secondaryText,
                    cardBg
                )
            }
        } else {
            items(filtered, key = { it.id }) { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cardBg)
                        .padding(11.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = if (dark) 0.34f else 0.18f))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = item.provider.labelZh,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = frostDrawerAccentTint(accent, dark)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${item.source.labelZh} · ${item.sourceTitle}",
                            fontSize = 11.sp,
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    Text(
                        text = item.titleSnippet,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = item.url,
                        fontSize = 11.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!item.extractCode.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(5.dp))
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x3022C55E))
                                .clickable { onCopyText("提取码 ${item.extractCode}", item.extractCode) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "提取码：${item.extractCode}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (dark) Color(0xFF86EFAC) else Color(0xFF15803D)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "点此复制",
                                fontSize = 10.5.sp,
                                color = primaryText.copy(alpha = 0.85f)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!item.extractCode.isNullOrBlank()) {
                            MiniActionChip("复制提取码", Icons.Rounded.ContentCopy, dark, accent, primaryText) {
                                onCopyText("提取码 ${item.extractCode}", item.extractCode)
                            }
                            MiniActionChip("复制链+码", Icons.Rounded.Link, dark, accent, primaryText) {
                                onCopyText("链接与提取码", "${item.url}\n提取码：${item.extractCode}")
                            }
                        } else {
                            MiniActionChip("复制链接", Icons.Rounded.ContentCopy, dark, accent, primaryText) {
                                onCopyText("资源链接", item.url)
                            }
                        }
                        MiniActionChip("打开", Icons.AutoMirrored.Rounded.OpenInNew, dark, accent, primaryText) {
                            onOpenUrl(item.url)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickMemoPane(
    draft: String,
    statusText: String?,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    cardBg: Color,
    onDraftChange: (String) -> Unit,
    onSendMemo: () -> Unit,
    onOpenSaved: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.EditNote,
                contentDescription = null,
                tint = frostDrawerAccentTint(accent, dark),
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "快捷备忘 → 直存「已保存消息」",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (dark) Color(0x1CFFFFFF) else Color(0x0E0F172A))
                .padding(12.dp)
        ) {
            if (draft.isEmpty()) {
                Text(
                    text = "随手记一段灵感、临时链接或待办事项，一键直发至云端「已保存消息」...",
                    fontSize = 13.sp,
                    color = secondaryText.copy(alpha = 0.7f)
                )
            }
            BasicTextField(
                value = draft,
                onValueChange = onDraftChange,
                textStyle = TextStyle(color = primaryText, fontSize = 13.5.sp, lineHeight = 20.sp),
                cursorBrush = SolidColor(accent),
                modifier = Modifier.fillMaxSize()
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (dark) Color(0x1EFFFFFF) else Color(0x120F172A))
                    .clickable {
                        val prefix = if (draft.isEmpty() || draft.endsWith("\n")) "- [ ] " else "\n- [ ] "
                        onDraftChange(draft + prefix)
                    }
                    .padding(horizontal = 11.dp, vertical = 10.dp)
            ) {
                Text(text = "+ 待办项", fontSize = 12.5.sp, color = primaryText)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = if (dark) 0.44f else 0.24f))
                    .clickable(onClick = onSendMemo)
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "发送到已保存消息",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText
                )
            }
        }
        if (!statusText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = statusText,
                fontSize = 12.sp,
                color = if (dark) Color(0xFF86EFAC) else accent
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "查看全部历史备忘 →",
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = frostDrawerAccentTint(accent, dark),
            modifier = Modifier.clickable(onClick = onOpenSaved)
        )
    }
}

@Composable
private fun DownloadsAndCachePane(
    summary: CacheSummary,
    loading: Boolean,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    cardBg: Color,
    onRefresh: () -> Unit,
    onCleanCache: () -> Unit,
    onOpenOfficialCache: () -> Unit,
    onOpenFile: (DownloadedFileItem) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.CleaningServices,
                contentDescription = null,
                tint = frostDrawerAccentTint(accent, dark),
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (loading) "正在统计缓存占用..." else "本地缓存占用：${NetdiskLinkParser.formatFileSize(summary.totalBytes)}",
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = primaryText,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRefresh, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新", tint = secondaryText, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "图片 ${NetdiskLinkParser.formatFileSize(summary.imageBytes)} · 视频 ${NetdiskLinkParser.formatFileSize(summary.videoBytes)} · 文档 ${NetdiskLinkParser.formatFileSize(summary.documentBytes)} · 临时 ${NetdiskLinkParser.formatFileSize(summary.tempCacheBytes)}",
            fontSize = 11.5.sp,
            color = secondaryText
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = if (dark) 0.42f else 0.22f))
                    .clickable(enabled = !loading, onClick = onCleanCache)
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "一键清理临时缓存", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = primaryText)
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (dark) Color(0x1EFFFFFF) else Color(0x100F172A))
                    .clickable(onClick = onOpenOfficialCache)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(text = "官方存储页", fontSize = 12.5.sp, color = primaryText)
            }
        }
    }

    Spacer(modifier = Modifier.height(10.dp))
    Text(
        text = "本地已下载文件（${summary.downloadedFiles.size}）",
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold,
        color = secondaryText
    )
    Spacer(modifier = Modifier.height(6.dp))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(7.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        if (summary.downloadedFiles.isEmpty()) {
            item(key = "dl_empty") {
                EmptyBox("当前媒体目录暂无本地下载文件", secondaryText, cardBg)
            }
        } else {
            items(summary.downloadedFiles, key = { it.absolutePath }) { f ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(cardBg)
                        .clickable { onOpenFile(f) }
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = f.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${f.categoryLabel} · ${NetdiskLinkParser.formatFileSize(f.sizeBytes)}",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "打开",
                        tint = secondaryText,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SmallPill(
    label: String,
    selected: Boolean,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) accent.copy(alpha = if (dark) 0.40f else 0.22f)
                else if (dark) Color(0x1CFFFFFF) else Color(0x0E0F172A)
            )
            .border(
                width = 1.dp,
                color = if (selected) accent else Color.Transparent,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) primaryText else secondaryText
        )
    }
}

@Composable
private fun MiniActionChip(
    label: String,
    icon: ImageVector,
    dark: Boolean,
    accent: Color,
    primaryText: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(accent.copy(alpha = if (dark) 0.24f else 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = primaryText, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = primaryText)
    }
}

@Composable
private fun EmptyBox(text: String, secondaryText: Color, cardBg: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .padding(18.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text = text, fontSize = 12.5.sp, color = secondaryText, lineHeight = 18.sp)
    }
}

private fun categoryIcon(cat: CloudFileCategory): ImageVector = when (cat) {
    CloudFileCategory.PHOTO -> Icons.Rounded.Image
    CloudFileCategory.VIDEO -> Icons.Rounded.VideoLibrary
    CloudFileCategory.DOCUMENT -> Icons.Rounded.Description
    CloudFileCategory.APK -> Icons.Rounded.Android
    CloudFileCategory.LINK -> Icons.Rounded.Link
    CloudFileCategory.ALL -> Icons.Rounded.CloudQueue
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun frostDrawerAccentTint(accent: Color, dark: Boolean): Color {
    val hex = String.format(
        "#%06X",
        0xFFFFFF and android.graphics.Color.argb(
            255,
            (accent.red * 255).toInt(),
            (accent.green * 255).toInt(),
            (accent.blue * 255).toInt()
        )
    )
    return FrostAccentPalette.resolveInts(hex, dark).foregroundTint
}
