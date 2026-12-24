package com.telefrost.customui.tabs

internal enum class RecommendationKind {
    PUBLIC_CHANNEL,
    OPEN_ONLY
}

internal data class FeedRecommendation(
    val username: String,
    val title: String,
    val description: String,
    val kind: RecommendationKind = RecommendationKind.PUBLIC_CHANNEL,
    val tags: List<String> = emptyList(),
    val subscriberHint: String = ""
) {
    val sourceKey: String get() = "public:$username"
    val url: String get() = "https://t.me/$username"
    val canAddToFeed: Boolean get() = kind == RecommendationKind.PUBLIC_CHANNEL
}

internal val feedRecommendations: LinkedHashMap<String, List<FeedRecommendation>> = linkedMapOf(
    "好羊毛" to listOf(
        FeedRecommendation(
            username = "sunpojie",
            title = "线报｜羊毛福利频道",
            description = "白菜价商品、电商优惠券与实用软件线报",
            tags = listOf("线报", "电商"),
            subscriberHint = "19.1k 订阅"
        ),
        FeedRecommendation(
            username = "superbuffg",
            title = "超级薅羊毛党",
            description = "0 元购、捡漏活动与全网实时羊毛推送",
            tags = listOf("羊毛", "捡漏"),
            subscriberHint = "6.3k 订阅"
        ),
        FeedRecommendation(
            username = "hostmonit",
            title = "HostMonit 全球主机补货",
            description = "热门 VPS 特价、限量补货与云主机监控提醒",
            tags = listOf("VPS", "补货"),
            subscriberHint = "12.1k 订阅"
        ),
        FeedRecommendation(
            username = "nodeseekc",
            title = "NodeSeek 官方频道",
            description = "社区情报、VPS 好价、测评与不定期福利抽奖",
            tags = listOf("含抽奖", "情报"),
            subscriberHint = "45.5k 订阅"
        )
    ),
    "白嫖福利" to listOf(
        FeedRecommendation(
            username = "baipiaotg",
            title = "白嫖推送",
            description = "聚合 LINUX DO 与 NodeSeek 白嫖活动（情报流只读拉取不加群，防退出永封）",
            tags = listOf("只读防封", "含抽奖"),
            subscriberHint = "8.5k 订阅"
        ),
        FeedRecommendation(
            username = "linux_do_channel",
            title = "LINUX DO Channel",
            description = "开发者论坛热帖同步、AI 免费额度与社区福利抽奖",
            tags = listOf("含抽奖", "社区"),
            subscriberHint = "43.2k 订阅"
        ),
        FeedRecommendation(
            username = "steamny",
            title = "你有一个打折需要了解",
            description = "Steam、Epic、GOG 限免喜加一与史低折扣速递",
            tags = listOf("限免", "游戏"),
            subscriberHint = "16.2k 订阅"
        ),
        FeedRecommendation(
            username = "ooapps",
            title = "App Store 限免应用",
            description = "iOS 限免应用、效率工具与内购优惠提醒",
            tags = listOf("限免", "iOS"),
            subscriberHint = "13.9k 订阅"
        ),
        FeedRecommendation(
            username = "epicfreegames",
            title = "Epic Free Games",
            description = "Epic 每周免费游戏自动更新推送",
            tags = listOf("喜加一", "自动"),
            subscriberHint = "22.6k 订阅"
        ),
        FeedRecommendation(
            username = "nodeselect",
            title = "NS 严选",
            description = "NodeSeek 优质精华文章、评测与重要活动通知",
            tags = listOf("精选", "技术"),
            subscriberHint = "12.0k 订阅"
        )
    ),
    "抽奖活动" to listOf(
        FeedRecommendation(
            username = "MyLuckyStar8_Bot",
            title = "LuckyStar 抽奖机器人",
            description = "Telegram 社群抽奖、红包与活动聚合助手（Bot 入口，点击打开参与）",
            kind = RecommendationKind.OPEN_ONLY,
            tags = listOf("Bot", "抽奖"),
            subscriberHint = "抽奖助手"
        ),
        FeedRecommendation(
            username = "LuckyStar9988",
            title = "LuckyStar 官方群",
            description = "高频 Telegram 抽奖与福利互动群（群组入口，点击打开参与）",
            kind = RecommendationKind.OPEN_ONLY,
            tags = listOf("群组", "活跃"),
            subscriberHint = "7.6k 成员"
        )
    ),
    "AI 情报" to listOf(
        FeedRecommendation(
            username = "aiintelnews",
            title = "AI 情报收集与分析",
            description = "大模型更新、价格异动与前沿渠道动态",
            tags = listOf("情报", "模型"),
            subscriberHint = "1.4k 订阅"
        ),
        FeedRecommendation(
            username = "ai_news_cn",
            title = "ChatGPT / AI 新闻聚合",
            description = "中文 AI 快讯与主流大模型服务状态页通知",
            tags = listOf("快讯", "状态"),
            subscriberHint = "24.9k 订阅"
        ),
        FeedRecommendation(
            username = "aipluscn",
            title = "AI 中文社区｜新闻聚合",
            description = "OpenAI、Gemini、Claude 工具实测与趋势资讯",
            tags = listOf("资讯", "工具"),
            subscriberHint = "1.7k 订阅"
        ),
        FeedRecommendation(
            username = "openminds_one",
            title = "OpenMinds 公益站",
            description = "每日免费模型额度与频道福利兑换码发放",
            tags = listOf("免费额度", "兑换码"),
            subscriberHint = "7.6k 订阅"
        )
    )
)

internal fun feedChannelRecommendations(): List<FeedRecommendation> =
    feedRecommendations.values.flatten().filter { it.canAddToFeed }
