package com.telefrost.customui.discover

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.telefrost.customui.skin.FrostAccentPalette
import com.telefrost.customui.skin.FrostGlassCard
import dev.chrisbanes.haze.HazeState

enum class CuratedCategory(val labelZh: String, val badgeColorHex: Long) {
    AI_INTEL("AI 情报与模型", 0xFF0284C7),
    ACCOUNT_DEALS("账号合租比价", 0xFF7C3AED),
    FORUM_FREEBIES("白嫖与羊毛抽奖", 0xFF059669)
}

data class CuratedChannelItem(
    val username: String,
    val title: String,
    val description: String,
    val category: CuratedCategory,
    val tag: String
)

/**
 * Curated Chinese Telegram channels & quick search hot-keywords covering:
 * - Frontier AI intel (ChatGPT / Gemini / Claude / Muse / Open-Source LLMs)
 * - Account sharing, price comparison & VPS/digital service deals
 * - Forum freebies, Linux.do / NodeSeek deals & Telegram giveaways
 */
object CuratedChannelCatalog {

    val CHANNELS: List<CuratedChannelItem> = listOf(
        // 1. AI 情报与模型
        CuratedChannelItem(
            username = "aipluscn",
            title = "AI 中文社区｜AI 新闻与趋势",
            description = "ChatGPT、Gemini、Claude 等前沿大模型动态、工具实测与效率玩法",
            category = CuratedCategory.AI_INTEL,
            tag = "AI 资讯"
        ),
        CuratedChannelItem(
            username = "AIhaoqun",
            title = "全球 AI 大模型综合交流",
            description = "聚合讨论 OpenAI、Google Gemini、Anthropic Claude、DeepSeek 与开源模型",
            category = CuratedCategory.AI_INTEL,
            tag = "大模型"
        ),
        CuratedChannelItem(
            username = "openminds_one",
            title = "AI Coding 与模型 API 福利",
            description = "高频推送开源 AI 工具、开发额度限免、模型发布与自托管玩法",
            category = CuratedCategory.AI_INTEL,
            tag = "API/工具"
        ),
        CuratedChannelItem(
            username = "cnbeta_com",
            title = "cnBeta 科技业界快讯",
            description = "全天候同步全球 AI、芯片、数码与科技大厂一手动态",
            category = CuratedCategory.AI_INTEL,
            tag = "科技快讯"
        ),
        CuratedChannelItem(
            username = "tgcnz",
            title = "TG 中文圈优质频道导航",
            description = "收录人工智能、科技工具、开源项目等大量垂直公开频道索引",
            category = CuratedCategory.AI_INTEL,
            tag = "导航索引"
        ),

        // 2. 账号合租与比价
        CuratedChannelItem(
            username = "hezu2",
            title = "流媒体与 AI 拼车合租导航",
            description = "ChatGPT / Claude / Netflix / YouTube / Spotify 合租拼车参考与比价",
            category = CuratedCategory.ACCOUNT_DEALS,
            tag = "拼车比价"
        ),
        CuratedChannelItem(
            username = "nodeseekc",
            title = "NodeSeek 社区热门快讯",
            description = "高频聚合账号比价、AI 订阅拼车、VPS 特价与极客好价信息",
            category = CuratedCategory.ACCOUNT_DEALS,
            tag = "极客好价"
        ),
        CuratedChannelItem(
            username = "hostmonit",
            title = "云主机与数字服务低价监控",
            description = "实时监控主流云商、VPS 促销补货与独家折扣优惠线报",
            category = CuratedCategory.ACCOUNT_DEALS,
            tag = "低价监控"
        ),

        // 3. 论坛白嫖与羊毛抽奖
        CuratedChannelItem(
            username = "linux_do_channel",
            title = "LINUX DO 社区频道",
            description = "同步高活跃开发者论坛精选帖、AI 免费额度、白嫖福利与实用脚本",
            category = CuratedCategory.FORUM_FREEBIES,
            tag = "论坛精选"
        ),
        CuratedChannelItem(
            username = "nodeseekg",
            title = "NodeSeek 中文交流与线报",
            description = "极客社区一线白嫖活动、商家抽奖与实用资源交流",
            category = CuratedCategory.FORUM_FREEBIES,
            tag = "线报交流"
        ),
        CuratedChannelItem(
            username = "baipiaotg",
            title = "多论坛白嫖线报聚合",
            description = "汇总 Linux.do / NodeSeek / V2EX / HostLoc 各类免费羊毛与限时活动",
            category = CuratedCategory.FORUM_FREEBIES,
            tag = "白嫖聚合"
        ),
        CuratedChannelItem(
            username = "MyLuckyStar8_Bot",
            title = "幸运星抽奖聚合助手",
            description = "一键检索并参与 Telegram 各大社群正在进行的福利抽奖活动",
            category = CuratedCategory.FORUM_FREEBIES,
            tag = "抽奖助手"
        )
    )

    val HOT_SEARCH_KEYWORDS: Map<CuratedCategory, List<String>> = mapOf(
        CuratedCategory.AI_INTEL to listOf("ChatGPT", "Gemini", "Claude", "Muse AI", "AI 情报"),
        CuratedCategory.ACCOUNT_DEALS to listOf("账号比价", "ChatGPT 拼车", "Gemini 会员", "合租拼车"),
        CuratedCategory.FORUM_FREEBIES to listOf("羊毛抽奖", "白嫖线报", "API 免费额度", "V2EX")
    )

    fun byCategory(category: CuratedCategory): List<CuratedChannelItem> {
        return CHANNELS.filter { it.category == category }
    }
}

/**
 * Reusable Frosted-Glass Curated Channel Recommendations card for Tab 2 (empty state) and Tab 3 (Discover).
 */
@Composable
fun CuratedChannelsCard(
    title: String,
    subtitle: String,
    collapsible: Boolean,
    initiallyExpanded: Boolean,
    hazeState: HazeState,
    darkTheme: Boolean,
    accent: Color,
    primaryText: Color,
    secondaryText: Color,
    onOpenChannel: (CuratedChannelItem) -> Unit,
    onQuickSearchKeyword: ((String) -> Unit)? = null
) {
    val accentTint = remember(accent, darkTheme) {
        val hex = String.format("#%06X", (0xFFFFFF and android.graphics.Color.argb(
            255,
            (accent.red * 255).toInt(),
            (accent.green * 255).toInt(),
            (accent.blue * 255).toInt()
        )))
        FrostAccentPalette.resolveInts(hex, darkTheme).foregroundTint
    }
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    var selectedCategory by remember { mutableStateOf(CuratedCategory.AI_INTEL) }
    val activeItems = remember(selectedCategory) { CuratedChannelCatalog.byCategory(selectedCategory) }
    val hotKeywords = remember(selectedCategory) {
        CuratedChannelCatalog.HOT_SEARCH_KEYWORDS[selectedCategory].orEmpty()
    }

    FrostGlassCard(
        modifier = Modifier.fillMaxWidth(),
        hazeState = hazeState,
        darkTheme = darkTheme
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let { if (collapsible) it.clickable { expanded = !expanded } else it },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = accentTint,
                    modifier = Modifier.size(19.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryText
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.5.sp,
                        color = secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (collapsible) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "收起" else "展开",
                        tint = secondaryText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (expanded) {
                // Category Selector Pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    for (cat in CuratedCategory.entries) {
                        val active = cat == selectedCategory
                        val catIcon = when (cat) {
                            CuratedCategory.AI_INTEL -> Icons.Rounded.AutoAwesome
                            CuratedCategory.ACCOUNT_DEALS -> Icons.Rounded.LocalOffer
                            CuratedCategory.FORUM_FREEBIES -> Icons.Rounded.CardGiftcard
                        }
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (active) accent.copy(alpha = if (darkTheme) 0.42f else 0.22f)
                                    else if (darkTheme) Color(0x28FFFFFF) else Color(0x120F172A)
                                )
                                .border(
                                    1.dp,
                                    if (active) accent.copy(alpha = 0.72f) else Color.Transparent,
                                    CircleShape
                                )
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = catIcon,
                                contentDescription = null,
                                tint = if (active && !darkTheme) accent else primaryText,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = cat.labelZh,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = if (active && !darkTheme) accent else primaryText
                            )
                        }
                    }
                }

                // Channel list
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    for (item in activeItems) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (darkTheme) Color(0x380F172A) else Color(0x100F172A))
                                .border(
                                    1.dp,
                                    if (darkTheme) Color(0x22FFFFFF) else Color(0x140F172A),
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onOpenChannel(item) }
                                .padding(horizontal = 11.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(Color(item.category.badgeColorHex).copy(alpha = 0.85f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = item.tag,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = item.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "@${item.username} · ${item.description}",
                                    fontSize = 11.5.sp,
                                    color = secondaryText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accent.copy(alpha = if (darkTheme) 0.36f else 0.16f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "预览",
                                        tint = accentTint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = "预览",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (darkTheme) Color.White else accent
                                    )
                                }
                            }
                        }
                    }
                }

                // One-tap hot-keyword bot search chips (for Tab 3 live discovery of Muse/deals/giveaways)
                if (onQuickSearchKeyword != null && hotKeywords.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "一键直搜：",
                            fontSize = 11.sp,
                            color = secondaryText
                        )
                        for (kw in hotKeywords) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (darkTheme) Color(0x28FFFFFF) else Color(0x120F172A))
                                    .clickable { onQuickSearchKeyword(kw) }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = accentTint,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = kw,
                                    fontSize = 11.5.sp,
                                    color = primaryText
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
