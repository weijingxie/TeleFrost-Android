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
    CHATS(0, "消息", "所有会话"),
    DISCOVER(1, "情报流", "订阅频道精选"),
    SPACE(2, "联系人与发现", "联系人、群组与频道"),
    ME(3, "设置", "账号与应用设置");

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
            descriptionZh = "展示消息、情报流、联系人与发现和设置"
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
            descriptionZh = "收起底部栏，使用侧边栏访问其他页面"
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
            descriptionZh = "启动直达情报流，保留底部导航"
        )
    }
}
