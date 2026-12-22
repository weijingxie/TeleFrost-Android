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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.rememberFrostHazeState
import org.telegram.messenger.AccountInstance
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.ui.CallLogActivity
import org.telegram.ui.ChatActivity
import org.telegram.ui.ContactsActivity
import org.telegram.ui.DialogsActivity
import org.telegram.ui.GroupCreateActivity
import org.telegram.ui.ProfileActivity
import org.telegram.ui.SettingsActivity

private data class BotShortcutItem(
    val userId: Long,
    val name: String,
    val username: String?
)

private data class SpaceToolEntry(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val onClick: () -> Unit
)

/**
 * Tab 3 · 空间 / 百宝箱 (Stage 3 Foundation).
 * Provides instant access to Saved Messages cloud space, native utility matrix
 * (Contacts, Archive, Call Log, New Group, Profile, Settings), and all Bot conversations
 * stripped from Tab 1. Stage 5 expands Saved Messages into media/file/link/note views & #tags.
 */
class FrostSpaceFragment : ComposeHostFragment() {

    @Composable
    override fun Content() {
        val appearTick by tabAppearTick.collectAsState()
        val scrollTick by scrollToTopTick.collectAsState()
        val dark = isTelegramDarkTheme
        val listState = rememberLazyListState()
        val hazeState = rememberFrostHazeState()

        var bots by remember { mutableStateOf<List<BotShortcutItem>>(emptyList()) }

        LaunchedEffect(appearTick, currentAccount) {
            bots = loadBotDialogs(currentAccount)
        }

        LaunchedEffect(scrollTick) {
            if (scrollTick > 0) {
                listState.animateScrollToItem(0)
            }
        }

        val primaryText = if (dark) Color(0xFFF8FAFC) else Color(0xFF0F172A)
        val secondaryText = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
        val accent = MaterialTheme.colorScheme.primary

        val tools = remember(currentAccount) {
            listOf(
                SpaceToolEntry("联系人", "通讯录与好友", Icons.Rounded.Contacts) {
                    presentFragment(ContactsActivity(null))
                },
                SpaceToolEntry("已归档对话", "收纳与低打扰会话", Icons.Rounded.Archive) {
                    val args = Bundle().apply { putInt("folderId", 1) }
                    presentFragment(DialogsActivity(args))
                },
                SpaceToolEntry("通话记录", "语音与视频通话", Icons.Rounded.Call) {
                    presentFragment(CallLogActivity())
                },
                SpaceToolEntry("新建群组", "创建核心讨论群", Icons.Rounded.GroupAdd) {
                    presentFragment(GroupCreateActivity(Bundle()))
                },
                SpaceToolEntry("个人主页", "头像与公开资料", Icons.Rounded.Person) {
                    val args = Bundle().apply {
                        putLong("user_id", UserConfig.getInstance(currentAccount).clientUserId)
                        putBoolean("my_profile", true)
                    }
                    presentFragment(ProfileActivity(args))
                },
                SpaceToolEntry("原生设置", "隐私、代理与通知", Icons.Rounded.Settings) {
                    presentFragment(SettingsActivity())
                }
            )
        }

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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Column {
                    Text(
                        text = "空间 · 百宝箱",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = "私人云盘收藏、快捷工具与我的机器人",
                        fontSize = 13.sp,
                        color = secondaryText
                    )
                }
            }

            item(key = "saved_messages_hero") {
                FrostGlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { openSavedMessages() },
                    hazeState = hazeState,
                    cornerRadius = 22.dp,
                    darkTheme = dark
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accent.copy(alpha = if (dark) 0.28f else 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bookmark,
                                contentDescription = "我的收藏",
                                tint = if (dark) Color(0xFF93C5FD) else accent,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "我的收藏 · 私人云盘",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = primaryText
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "点击直达原生 Saved Messages；Stage 5 将升级图片/文件/链接/备忘分类视图与 #标签检索。",
                                fontSize = 12.5.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            }

            item(key = "tools_title") {
                Text(
                    text = "常用工具矩阵",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondaryText,
                    modifier = Modifier.padding(top = 4.dp, start = 2.dp)
                )
            }

            val rows = tools.chunked(2)
            items(rows.indices.toList(), key = { "tool_row_$it" }) { rowIdx ->
                val pair = rows[rowIdx]
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    for (tool in pair) {
                        FrostGlassCard(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { tool.onClick() },
                            hazeState = hazeState,
                            cornerRadius = 18.dp,
                            darkTheme = dark
                        ) {
                            Column(modifier = Modifier.padding(15.dp)) {
                                Icon(
                                    imageVector = tool.icon,
                                    contentDescription = tool.title,
                                    tint = if (dark) Color(0xFF7DD3FC) else accent,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = tool.title,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = tool.subtitle,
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

            item(key = "bots_title") {
                Text(
                    text = "我的机器人 (${bots.size}) · 已从消息页自动收纳",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = secondaryText,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp)
                )
            }

            if (bots.isEmpty()) {
                item(key = "bots_empty") {
                    FrostGlassCard(
                        modifier = Modifier.fillMaxWidth(),
                        hazeState = hazeState,
                        cornerRadius = 18.dp,
                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SmartToy,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "暂未启用机器人对话，添加的机器人将自动归集于此。",
                                fontSize = 13.sp,
                                color = secondaryText
                            )
                        }
                    }
                }
            } else {
                items(bots, key = { "bot_${it.userId}" }) { bot ->
                    FrostGlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { openUserChat(bot.userId) },
                        hazeState = hazeState,
                        cornerRadius = 16.dp,
                        darkTheme = dark
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 15.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accent.copy(alpha = if (dark) 0.24f else 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SmartToy,
                                    contentDescription = null,
                                    tint = if (dark) Color(0xFF93C5FD) else accent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bot.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = primaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!bot.username.isNullOrBlank()) {
                                    Text(
                                        text = "@${bot.username}",
                                        fontSize = 12.sp,
                                        color = secondaryText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun openSavedMessages() {
        val selfId = UserConfig.getInstance(currentAccount).clientUserId
        openUserChat(selfId)
    }

    private fun openUserChat(userId: Long) {
        val args = Bundle().apply { putLong("user_id", userId) }
        presentFragment(ChatActivity(args))
    }

    private fun loadBotDialogs(account: Int): List<BotShortcutItem> {
        return runCatching {
            val mc = AccountInstance.getInstance(account).messagesController
            val rawDialogs = ArrayList(mc.getAllDialogs())
            val seen = HashSet<Long>()
            val result = ArrayList<BotShortcutItem>()
            for (dialog in rawDialogs) {
                if (dialog.id <= 0L || !seen.add(dialog.id)) continue
                val user = mc.getUser(dialog.id) ?: continue
                if (!user.bot) continue
                result.add(
                    BotShortcutItem(
                        userId = user.id,
                        name = UserObject.getUserName(user),
                        username = user.username
                    )
                )
            }
            result
        }.getOrDefault(emptyList())
    }
}
