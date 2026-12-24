package com.telefrost.customui.tabs

internal data class FeedRecommendation(
    val username: String,
    val title: String,
    val description: String
) {
    val sourceKey: String get() = "public:$username"
    val url: String get() = "https://t.me/$username"
}

internal val feedRecommendations = linkedMapOf(
    "AI 情报" to listOf(
        FeedRecommendation("aiintelnews", "AI 情报收集与分析", "模型更新与 AI 工具动态"),
        FeedRecommendation("ai_news_cn", "ChatGPT / AI 新闻聚合", "中文 AI 快讯和服务状态")
    ),
    "免费福利" to listOf(
        FeedRecommendation("steamny", "你有一个打折需要了解", "Steam、Epic、GOG 的限免和折扣"),
        FeedRecommendation("ooapps", "App Store 限免应用", "App Store 应用限免与内购优惠")
    )
)
