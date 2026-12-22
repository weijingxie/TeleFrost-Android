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
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.UserObject
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.MainTabsActivity

private enum class DirectorySection(val label: String) {
    CONTACTS("联系人"),
    GROUPS("群组"),
    CHANNELS("频道")
}

private data class DirectoryItem(
    val id: Long,
    val isUser: Boolean,
    val title: String,
    val subtitle: String
)

/**
 * Tab 3 (联系人与发现): Top native search-bot engine bar + categorized Contacts/Groups/Channels directory.
 * Phase A mounts the new 4-Tab slot with live Contacts/Groups/Channels categorization;
 * Phase E will activate the full silent search-bot proxy, ad-filter engine, pagination takeover,
 * and Chinese Pinyin / activity directory sorting.
 */
class FrostDirectoryDiscoverFragment : ComposeHostFragment(), MainTabsActivity.TabFragmentDelegate {

    private var scrollToTopRequest by mutableIntStateOf(0)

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
        var section by remember { mutableStateOf(DirectorySection.CONTACTS) }
        var contacts by remember { mutableStateOf<List<DirectoryItem>>(emptyList()) }
        var groups by remember { mutableStateOf<List<DirectoryItem>>(emptyList()) }
        var channels by remember { mutableStateOf<List<DirectoryItem>>(emptyList()) }

        LaunchedEffect(scrollToTopRequest) {
            if (scrollToTopRequest > 0) {
                listState.animateScrollToItem(0)
            }
        }

        LaunchedEffect(currentAccount) {
            val loaded = loadDirectory(currentAccount)
            contacts = loaded.first
            groups = loaded.second
            channels = loaded.third
        }

        val activeList = when (section) {
            DirectorySection.CONTACTS -> contacts
            DirectorySection.GROUPS -> groups
            DirectorySection.CHANNELS -> channels
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "discover_header") {
                Text(
                    text = "发现与目录",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText
                )
            }

            // Native Search-Group / Search-Channel Engine Bar (Phase E interactive takeover)
            item(key = "search_bot_bar") {
                FrostGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    hazeState = hazeState,
                    cornerRadius = 18.dp,
                    darkTheme = dark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = if (dark) Color(0xFF7DD3FC) else accent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "全网中文搜群 / 搜频道引擎",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Text(
                                text = "Phase E 将接入静默 @bot 代理、广告清洗与原生翻页",
                                fontSize = 11.5.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            }

            // Categorized Directory Selector
            item(key = "directory_tabs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val counts = mapOf(
                        DirectorySection.CONTACTS to contacts.size,
                        DirectorySection.GROUPS to groups.size,
                        DirectorySection.CHANNELS to channels.size
                    )
                    for (sec in DirectorySection.entries) {
                        val selected = sec == section
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (selected) accent.copy(alpha = if (dark) 0.34f else 0.18f)
                                    else if (dark) Color(0x33FFFFFF) else Color(0x140F172A)
                                )
                                .clickable { section = sec }
                                .padding(vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "${sec.label} (${counts[sec] ?: 0})",
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected && !dark) accent else primaryText
                            )
                        }
                    }
                }
            }

            if (activeList.isEmpty()) {
                item(key = "directory_empty") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        cornerRadius = 18.dp,
                        darkTheme = dark
                    ) {
                        Text(
                            text = "当前分类下暂无条目",
                            fontSize = 13.5.sp,
                            color = secondaryText,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(activeList, key = { "${it.isUser}_${it.id}" }) { entry ->
                    FrostGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val args = Bundle().apply {
                                    if (entry.isUser) putLong("user_id", entry.id)
                                    else putLong("chat_id", entry.id)
                                }
                                presentFragment(ChatActivity(args))
                            },
                        hazeState = hazeState,
                        cornerRadius = 16.dp,
                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = if (dark) 0.24f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = when (section) {
                                        DirectorySection.CONTACTS -> Icons.Rounded.Person
                                        DirectorySection.GROUPS -> Icons.Rounded.Groups
                                        DirectorySection.CHANNELS -> Icons.Rounded.Campaign
                                    },
                                    contentDescription = null,
                                    tint = if (dark) Color(0xFF7DD3FC) else accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.title,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (entry.subtitle.isNotBlank()) {
                                    Text(
                                        text = entry.subtitle,
                                        fontSize = 12.sp,
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadDirectory(account: Int): Triple<List<DirectoryItem>, List<DirectoryItem>, List<DirectoryItem>> {
        return runCatching {
            val inst = AccountInstance.getInstance(account)
            val mc = inst.messagesController
            val cc = inst.contactsController

            val contactMap = LinkedHashMap<Long, DirectoryItem>()
            for (c in cc.contacts) {
                val user = mc.getUser(c.user_id) ?: continue
                if (user.bot || user.self) continue
                val name = UserObject.getUserName(user).ifBlank { "用户 ${user.id}" }
                val handle = user.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "联系人"
                contactMap[user.id] = DirectoryItem(user.id, true, name, handle)
            }

            val groupList = ArrayList<DirectoryItem>()
            val channelList = ArrayList<DirectoryItem>()
            for (d in ArrayList(mc.getAllDialogs())) {
                if (d == null) continue
                if (DialogObject.isUserDialog(d.id)) {
                    val user = mc.getUser(d.id) ?: continue
                    if (!user.bot && !user.self && !contactMap.containsKey(user.id)) {
                        val name = UserObject.getUserName(user).ifBlank { "用户 ${user.id}" }
                        val handle = user.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "私聊会话"
                        contactMap[user.id] = DirectoryItem(user.id, true, name, handle)
                    }
                } else if (DialogObject.isChatDialog(d.id)) {
                    val chat = mc.getChat(-d.id) ?: continue
                    val title = chat.title ?: "未命名"
                    val sub = chat.username?.takeIf { it.isNotBlank() }?.let { "@$it" }
                        ?: if (chat.participants_count > 0) "${chat.participants_count} 位成员" else ""
                    if (ChatObject.isChannelAndNotMegaGroup(chat)) {
                        channelList.add(DirectoryItem(chat.id, false, title, sub))
                    } else {
                        groupList.add(DirectoryItem(chat.id, false, title, sub))
                    }
                }
            }

            Triple(contactMap.values.toList(), groupList, channelList)
        }.getOrDefault(Triple(emptyList(), emptyList(), emptyList()))
    }
}
