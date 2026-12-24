package com.telefrost.customui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.telefrost.customui.config.DiscoverSearchConfig
import com.telefrost.customui.config.SearchBotProfile
import com.telefrost.customui.skin.FrostAccentPalette

/**
 * Full-featured modal overlay for managing Tab 3 search @bots, Tab 1 zero-pollution toggles,
 * one-tap access to raw bot chats, and the customizable ad-filter keyword blacklist.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FrostSearchBotManagerModal(
    config: DiscoverSearchConfig,
    darkTheme: Boolean,
    accent: Color,
    onDismiss: () -> Unit,
    onSelectDefaultBot: (String) -> Unit,
    onAddBot: (username: String, displayName: String) -> Unit,
    onRemoveBot: (String) -> Unit,
    onOpenOriginalBotChat: (SearchBotProfile) -> Unit,
    onToggleAutoMute: (Boolean) -> Unit,
    onToggleHideInTab1: (Boolean) -> Unit,
    onAddBlacklistWord: (String) -> Unit,
    onRemoveBlacklistWord: (String) -> Unit,
    onResetBlacklist: () -> Unit
) {
    val sheetBg = if (darkTheme) Color(0xF0111827) else Color(0xF5F8FAFC)
    val cardBg = if (darkTheme) Color(0xCC1E293B) else Color(0xFFFFFFFF)
    val inputBg = if (darkTheme) Color(0x990F172A) else Color(0xFFEFF4F9)
    val borderCol = if (darkTheme) Color(0x38FFFFFF) else Color(0x220F172A)
    val primaryText = if (darkTheme) Color.White else Color(0xFF0F172A)
    val secondaryText = if (darkTheme) Color(0xFFCBD5E1) else Color(0xFF475569)
    val accentTint = remember(accent, darkTheme) {
        val hex = String.format("#%06X", (0xFFFFFF and android.graphics.Color.argb(
            255,
            (accent.red * 255).toInt(),
            (accent.green * 255).toInt(),
            (accent.blue * 255).toInt()
        )))
        FrostAccentPalette.resolveInts(hex, darkTheme).foregroundTint
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Bots, 1 = Ad Blacklist
    var newBotUsername by remember { mutableStateOf("") }
    var newBotAlias by remember { mutableStateOf("") }
    var newAdKeyword by remember { mutableStateOf("") }
    var inputError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(onClick = onDismiss)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(sheetBg)
                .border(1.dp, borderCol, RoundedCornerShape(22.dp))
                .clickable(enabled = false) {}
                .padding(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "搜群引擎与广告拦截",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = primaryText,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = primaryText
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 2-Segment Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(inputBg)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val tabs = listOf(
                    "搜群 Bot (${config.bots.size})",
                    "广告黑名单 (${config.adKeywordBlacklist.size})"
                )
                tabs.forEachIndexed { idx, label ->
                    val active = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (active) accent.copy(alpha = if (darkTheme) 0.42f else 0.2f) else Color.Transparent)
                            .clickable {
                                selectedTab = idx
                                inputError = null
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                            color = if (active && !darkTheme) accent else primaryText
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Zero-pollution toggles
                    item(key = "zero_pollution_switches") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "搜索时自动静音代理 Bot",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText
                                    )
                                    Text(
                                        text = "发起查询前自动静默通知，零响铃零弹窗",
                                        fontSize = 11.5.sp,
                                        color = secondaryText
                                    )
                                }
                                Switch(
                                    checked = config.autoMuteManagedBots,
                                    onCheckedChange = onToggleAutoMute
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Tab 1 隐藏托管搜群 Bot",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText
                                    )
                                    Text(
                                        text = "保持主消息列表与机器人页清爽，下方可随时进原会话",
                                        fontSize = 11.5.sp,
                                        color = secondaryText
                                    )
                                }
                                Switch(
                                    checked = config.hideManagedBotsFromTab1,
                                    onCheckedChange = onToggleHideInTab1
                                )
                            }
                        }
                    }

                    // Add new custom @bot
                    item(key = "add_custom_bot") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(cardBg)
                                .border(1.dp, borderCol, RoundedCornerShape(14.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "添加自定义搜群 @bot",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = primaryText
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(inputBg)
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    if (newBotUsername.isEmpty()) {
                                        Text(
                                            text = "@bot_username 或 t.me/...",
                                            fontSize = 12.5.sp,
                                            color = secondaryText.copy(alpha = 0.7f)
                                        )
                                    }
                                    BasicTextField(
                                        value = newBotUsername,
                                        onValueChange = {
                                            newBotUsername = it
                                            inputError = null
                                        },
                                        singleLine = true,
                                        textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
                                        cursorBrush = SolidColor(accent),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(inputBg)
                                        .padding(horizontal = 10.dp, vertical = 9.dp)
                                ) {
                                    if (newBotAlias.isEmpty()) {
                                        Text(
                                            text = "备注名（可选）",
                                            fontSize = 12.5.sp,
                                            color = secondaryText.copy(alpha = 0.7f)
                                        )
                                    }
                                    BasicTextField(
                                        value = newBotAlias,
                                        onValueChange = { newBotAlias = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
                                        cursorBrush = SolidColor(accent),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            if (inputError != null) {
                                Text(
                                    text = inputError!!,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFFF87171)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(accent.copy(alpha = if (darkTheme) 0.45f else 0.85f))
                                    .clickable {
                                        val clean = SearchBotProfile.normalizeBotUsername(newBotUsername)
                                        if (clean.length < 3) {
                                            inputError = "请输入至少 3 位有效 @bot 用户名"
                                        } else {
                                            onAddBot(clean, newBotAlias.trim())
                                            newBotUsername = ""
                                            newBotAlias = ""
                                            inputError = null
                                        }
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.Add,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "添加并设为默认引擎",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Existing bot list
                    items(config.bots, key = { it.username.lowercase() }) { bot ->
                        val isDefault = bot.username.equals(config.activeBotUsername, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isDefault) accent.copy(alpha = if (darkTheme) 0.24f else 0.12f)
                                    else cardBg
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isDefault) accent.copy(alpha = 0.7f) else borderCol,
                                    shape = RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectDefaultBot(bot.username) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isDefault) Icons.Rounded.CheckCircle else Icons.Rounded.SmartToy,
                                contentDescription = null,
                                tint = if (isDefault) accentTint else secondaryText,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = bot.displayName,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "@${bot.username}",
                                        fontSize = 12.sp,
                                        color = accentTint,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (bot.description.isNotBlank()) {
                                    Text(
                                        text = bot.description,
                                        fontSize = 11.sp,
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            // Open original bot chat directly
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (darkTheme) Color(0x28FFFFFF) else Color(0x140F172A))
                                    .clickable { onOpenOriginalBotChat(bot) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "原会话",
                                        tint = primaryText,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "原会话",
                                        fontSize = 11.sp,
                                        color = primaryText
                                    )
                                }
                            }
                            if (config.bots.size > 1) {
                                Spacer(modifier = Modifier.width(4.dp))
                                IconButton(
                                    onClick = { onRemoveBot(bot.username) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "删除",
                                        tint = secondaryText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Ad Keyword Blacklist Manager
                Column(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "包含下列任意关键词的搜群结果行、置顶推广或按钮将被自动屏蔽（不区分大小写）：",
                        fontSize = 12.sp,
                        color = secondaryText
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(inputBg)
                                .padding(horizontal = 10.dp, vertical = 9.dp)
                        ) {
                            if (newAdKeyword.isEmpty()) {
                                Text(
                                    text = "输入自定义广告词，如 推广 / 买粉",
                                    fontSize = 12.5.sp,
                                    color = secondaryText.copy(alpha = 0.7f)
                                )
                            }
                            BasicTextField(
                                value = newAdKeyword,
                                onValueChange = { newAdKeyword = it },
                                singleLine = true,
                                textStyle = TextStyle(color = primaryText, fontSize = 13.sp),
                                cursorBrush = SolidColor(accent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(accent.copy(alpha = if (darkTheme) 0.45f else 0.85f))
                                .clickable {
                                    val w = newAdKeyword.trim()
                                    if (w.isNotEmpty()) {
                                        onAddBlacklistWord(w)
                                        newAdKeyword = ""
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                text = "添加",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onResetBlacklist)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = secondaryText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "恢复默认黑名单",
                                fontSize = 12.sp,
                                color = secondaryText
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    ) {
                        item(key = "blacklist_chips") {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                for (kw in config.adKeywordBlacklist) {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(cardBg)
                                            .border(1.dp, borderCol, CircleShape)
                                            .clickable { onRemoveBlacklistWord(kw) }
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Block,
                                            contentDescription = null,
                                            tint = Color(0xFFF87171),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = kw,
                                            fontSize = 12.sp,
                                            color = primaryText
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "移除",
                                            tint = secondaryText,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
