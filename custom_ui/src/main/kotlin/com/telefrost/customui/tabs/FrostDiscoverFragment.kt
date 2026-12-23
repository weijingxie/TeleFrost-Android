package com.telefrost.customui.tabs

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.nav.AppModePolicy
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.rememberFrostHazeState
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.ui.ChatActivity

private data class ChannelPreviewItem(
    val chatId: Long,
    val title: String,
    val username: String?,
    val latestText: String,
    val unreadCount: Int
)

/**
 * Tab 2 · 发现 / 频道 (Stage 3 Foundation).
 * Lists the user's real subscribed broadcast channels stripped from Tab 1 in frosted glass cards
 * with instant search and native ChatActivity handoff. Stage 5 upgrades this into the full
 * multi-channel waterfall article feed & immersive reader.
 */
class FrostDiscoverFragment : ComposeHostFragment() {

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val appearTick by tabAppearTick.collectAsState()
        val scrollTick by scrollToTopTick.collectAsState()
        val dark = isTelegramDarkTheme
        val listState = rememberLazyListState()
        val hazeState = rememberFrostHazeState()

        var query by remember { mutableStateOf("") }
        var channels by remember { mutableStateOf<List<ChannelPreviewItem>>(emptyList()) }

        LaunchedEffect(appearTick, currentAccount) {
            channels = loadSubscribedChannels(currentAccount)
        }

        LaunchedEffect(scrollTick) {
            if (scrollTick > 0) {
                listState.animateScrollToItem(0)
            }
        }

        val filtered = remember(channels, query) {
            val q = query.trim()
            if (q.isEmpty()) channels
            else channels.filter {
                it.title.contains(q, ignoreCase = true) ||
                    (it.username?.contains(q, ignoreCase = true) == true) ||
                    it.latestText.contains(q, ignoreCase = true)
            }
        }

        val primaryText = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
        val accent = MaterialTheme.colorScheme.primary
        val modeInfo = AppModePolicy.resolve(skin.appMode)
        val compactCards = skin.layout.listDensity == ListDensity.COMPACT

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 14.dp,
                bottom = 94.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (compactCards) 6.dp else 12.dp)
        ) {
            item(key = "header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "发现 · 频道",
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Text(
                                text = "已订阅 ${channels.size} 个频道 · 原 Tab 1 频道自动归集至此",
                                fontSize = 13.sp,
                                color = secondaryText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(accent.copy(alpha = if (dark) 0.24f else 0.14f))
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (skin.appMode == AppMode.READER) "沉浸阅读" else modeInfo.displayNameZh.take(4),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                color = if (dark) Color(0xFF93C5FD) else accent
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,

                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "搜索频道",
                                tint = secondaryText,
                                modifier = Modifier.size(19.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = "搜索已订阅频道或最新摘要...",
                                        color = secondaryText,
                                        fontSize = 14.sp
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    singleLine = true,
                                    textStyle = TextStyle(color = primaryText, fontSize = 14.sp),
                                    cursorBrush = SolidColor(accent),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item(key = "empty") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,

                        darkTheme = dark
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Campaign,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (query.isBlank()) "暂无已订阅广播频道" else "未找到匹配「$query」的频道",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "当你订阅任意 Telegram 频道后，频道内容将自动聚合在此处，避免打扰「消息」页日常沟通。",
                                fontSize = 13.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            } else {
                items(filtered, key = { it.chatId }) { channel ->
                    FrostGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openChannel(channel.chatId) },
                        hazeState = hazeState,

                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = if (compactCards) 7.dp else 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accent.copy(alpha = if (dark) 0.25f else 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = channel.title.take(1).uppercase(),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (dark) Color(0xFFBAE6FD) else accent
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = channel.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (!channel.username.isNullOrBlank()) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "@${channel.username}",
                                            fontSize = 12.sp,
                                            color = secondaryText,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = channel.latestText.ifBlank { "点击进入频道查看最新内容" },
                                    fontSize = 13.sp,
                                    color = secondaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (channel.unreadCount > 0) {
                                Spacer(modifier = Modifier.width(10.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accent)
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = if (channel.unreadCount > 99) "99+" else channel.unreadCount.toString(),
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "stage5_hint") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,

                    darkTheme = dark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Stage 5 将在此页升级完整多频道图文瀑布流、沉浸长文阅读器与单卡一键翻译。",
                            fontSize = 12.sp,
                            color = secondaryText
                        )
                    }
                }
            }
        }
    }

    private fun openChannel(chatId: Long) {
        val args = Bundle().apply { putLong("chat_id", chatId) }
        presentFragment(ChatActivity(args))
    }

    private fun loadSubscribedChannels(account: Int): List<ChannelPreviewItem> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val rawDialogs = ArrayList(mc.getAllDialogs())
            val seen = HashSet<Long>()
            val result = ArrayList<ChannelPreviewItem>()
            for (dialog in rawDialogs) {
                val chatId = -dialog.id
                if (chatId <= 0L || !seen.add(chatId)) continue
                val chat = mc.getChat(chatId) ?: continue
                if (!ChatObject.isChannelAndNotMegaGroup(chat)) continue
                val topMsg = mc.dialogMessage.get(dialog.id)?.firstOrNull()
                val snippet = topMsg?.messageText?.toString()?.trim().orEmpty()
                result.add(
                    ChannelPreviewItem(
                        chatId = chatId,
                        title = chat.title ?: "未命名频道",
                        username = ChatObject.getPublicUsername(chat),
                        latestText = snippet,
                        unreadCount = mc.getDialogUnreadCount(dialog)
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }
}
