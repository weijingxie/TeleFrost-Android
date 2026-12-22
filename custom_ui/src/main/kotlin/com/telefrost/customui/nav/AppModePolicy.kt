package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode

/**
 * Fixed 4-Tab slot definition for TeleFrost's WeChat/QQ-inspired navigation shell.
 */
enum class FrostTab(
    val index: Int,
    val labelZh: String,
    val subtitleZh: String
) {
    CHATS(0, "消息", "私聊与核心群组"),
    DISCOVER(1, "发现", "订阅频道精选"),
    SPACE(2, "空间", "云盘收藏与百宝箱"),
    ME(3, "我", "账号、形态与装扮中心");

    companion object {
        const val COUNT: Int = 4

        fun fromIndex(index: Int): FrostTab = entries.getOrElse(index) { CHATS }
    }
}

/**
 * Pure-Kotlin navigation & filtering behavior resolved from [AppMode].
 */
data class AppModeBehavior(
    val mode: AppMode,
    val showBottomDock: Boolean,
    val allowMinimalistDrawer: Boolean,
    val allowTabSwipe: Boolean,
    val initialTabIndex: Int,
    val filterTab1ChannelsAndBots: Boolean,
    val reduceExtraTransitions: Boolean,
    val displayNameZh: String,
    val descriptionZh: String
)

object AppModePolicy {

    fun resolve(mode: AppMode): AppModeBehavior = when (mode) {
        AppMode.ALL_IN_ONE -> AppModeBehavior(
            mode = AppMode.ALL_IN_ONE,
            showBottomDock = true,
            allowMinimalistDrawer = false,
            allowTabSwipe = true,
            initialTabIndex = FrostTab.CHATS.index,
            filterTab1ChannelsAndBots = true,
            reduceExtraTransitions = false,
            displayNameZh = "全能 4-Tab 模式",
            descriptionZh = "完整展示消息 / 发现 / 空间 / 我四标签，自动剥离主列表频道与机器人"
        )

        AppMode.MINIMALIST -> AppModeBehavior(
            mode = AppMode.MINIMALIST,
            showBottomDock = false,
            allowMinimalistDrawer = true,
            allowTabSwipe = false,
            initialTabIndex = FrostTab.CHATS.index,
            filterTab1ChannelsAndBots = false,
            reduceExtraTransitions = true,
            displayNameZh = "极简克制模式",
            descriptionZh = "收起底部栏并恢复左侧毛玻璃抽屉，自动放开频道与机器人显示，回归纯净聊天"
        )

        AppMode.READER -> AppModeBehavior(
            mode = AppMode.READER,
            showBottomDock = true,
            allowMinimalistDrawer = false,
            allowTabSwipe = true,
            initialTabIndex = FrostTab.DISCOVER.index,
            filterTab1ChannelsAndBots = true,
            reduceExtraTransitions = false,
            displayNameZh = "沉浸阅读模式",
            descriptionZh = "启动直达「发现 / 频道」阅读流，同时保留完整 4-Tab 悬浮毛玻璃导航"
        )
    }
}
