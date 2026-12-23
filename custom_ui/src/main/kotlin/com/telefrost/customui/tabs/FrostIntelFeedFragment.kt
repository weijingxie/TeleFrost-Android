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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.LayoutDensityPolicy
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.DialogsActivity
import org.telegram.ui.MainTabsActivity

private data class IntelChannelPreview(
    val dialogId: Long,
    val title: String,
    val snippet: String,
    val unreadCount: Int
)

/**
 * Tab 2 (情报流): Dedicated channel intelligence feed + Personal Cloud & Toolbox drawer entry.
 * Phase A establishes the new 4-Tab slot with live subscribed channel cards and quick Cloud Space jump;
 * Phase D will deliver the full aggregated message stream, read/save/forward/translate actions,
 * and the top-corner Personal Cloud & Netdisk Extractor drawer.
 */
class FrostIntelFeedFragment : ComposeHostFragment(), MainTabsActivity.TabFragmentDelegate {

    private var scrollToTopRequest by mutableStateOf(0)

    override fun onParentScrollToTop() {
        scrollToTopRequest++
    }

    @Composable
    override fun Content() {
        val skin by CustomHookBootstrap.skinConfig.collectAsState()
        val dark = remember(skin) { runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true) }
        val primaryText = if (dark) Color.White else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFFBAC8DA) else Color(0xFF475569)
        val accent = remember(skin.accent.primaryHex) {
            runCatching { Color(android.graphics.Color.parseColor(skin.accent.primaryHex)) }
                .getOrDefault(Color(0xFF4A90E2))
        }

        val hazeState = remember { HazeState() }
        val listState = rememberLazyListState()
        var channels by remember { mutableStateOf<List<IntelChannelPreview>>(emptyList()) }

        LaunchedEffect(scrollToTopRequest) {
            if (scrollToTopRequest > 0) {
                listState.animateScrollToItem(0)
            }
        }

        LaunchedEffect(currentAccount) {
            channels = loadSubscribedChannels(currentAccount)
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(LayoutDensityPolicy.listSpacingDp(skin.layout.listDensity).dp)
        ) {
            item(key = "intel_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "情报流",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = primaryText
                        )
                        Text(
                            text = "聚合已订阅的 ${channels.size} 个频道资讯 · Phase D 将接入全文卡片流",
                            fontSize = 12.5.sp,
                            color = secondaryText
                        )
                    }
                    // Top-corner Personal Cloud & Toolbox Drawer trigger
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(accent.copy(alpha = if (dark) 0.28f else 0.16f))
                            .clickable {
                                val selfId = UserConfig.getInstance(currentAccount).clientUserId
                                if (selfId != 0L) {
                                    val args = Bundle().apply { putLong("user_id", selfId) }
                                    presentFragment(ChatActivity(args))
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudQueue,
                            contentDescription = "个人云盘工具箱",
                            tint = if (dark) Color(0xFF7DD3FC) else accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "云盘抽屉",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = primaryText
                        )
                    }
                }
            }

            if (channels.isEmpty()) {
                item(key = "intel_empty") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        darkTheme = dark
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RssFeed,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(34.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "暂未发现已订阅的广播频道",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "前往 Tab 3「发现」订阅感兴趣的频道后，这里将自动聚合成清爽情报流",
                                fontSize = 12.5.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            } else {
                items(channels, key = { it.dialogId }) { item ->
                    FrostGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val args = Bundle().apply { putLong("chat_id", -item.dialogId) }
                                presentFragment(ChatActivity(args))
                            },
                        hazeState = hazeState,
                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (dark) 0.24f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = null,
                                    tint = if (dark) Color(0xFF7DD3FC) else accent,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Text(
                                    text = item.snippet,
                                    fontSize = 12.5.sp,
                                    color = secondaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (item.unreadCount > 0) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(accent)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = if (item.unreadCount > 99) "99+" else item.unreadCount.toString(),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadSubscribedChannels(account: Int): List<IntelChannelPreview> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val allDialogs = ArrayList(mc.getAllDialogs())
            val out = ArrayList<IntelChannelPreview>()
            for (d in allDialogs) {
                if (d == null || !DialogObject.isChatDialog(d.id)) continue
                val chat = mc.getChat(-d.id) ?: continue
                if (!ChatObject.isChannelAndNotMegaGroup(chat)) continue
                val msgs = mc.dialogMessage.get(d.id)
                val latest = msgs?.firstOrNull()
                val snippet = latest?.messageText?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: latest?.caption?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "点击进入频道查看最新消息"
                out.add(
                    IntelChannelPreview(
                        dialogId = d.id,
                        title = chat.title ?: "未命名频道",
                        snippet = snippet,
                        unreadCount = d.unread_count
                    )
                )
            }
            out
        }.getOrDefault(emptyList())
    }
}
