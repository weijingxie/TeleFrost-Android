package com.telefrost.customui.nav

import com.telefrost.customui.config.AppMode

/**
 * Fixed 4-Tab physical-isolation slot definition for TeleFrost v2:
 * - Tab 1: 消息 (Native DialogsActivity + 6 sub-category pills & cloud folders)
 * - Tab 2: 情报流 (Channel intel feed + Personal Cloud & Toolbox drawer)
 * - Tab 3: 发现 (Native search-bot engine + categorized Contacts/Groups/Channels directory)
 * - Tab 4: 设置 (100% official SettingsActivity + 2 native-styled secondary entries)
 */
enum class FrostTab(
    val index: Int,
    val labelZh: String,
    val subtitleZh: String
) {
    CHATS(0, "消息", "全部、私信、群组、频道、机器人与收藏"),
    INTEL(1, "情报流", "订阅频道资讯流与个人云盘工具箱"),
    DISCOVER(2, "发现", "原生搜群引擎与联系人/群组/频道目录"),
    SETTINGS(3, "设置", "官方设置与清霜扩展入口");

    companion object {
        const val COUNT: Int = 4

        fun fromIndex(index: Int): FrostTab = entries.getOrElse(index) { CHATS }
    }
}

/**
 * Unified 4-Tab shell behavior. Legacy [AppMode] enum values are preserved in DataStore
 * for zero-migration upgrade safety and map cleanly into the unified 4-Tab architecture.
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

    fun resolve(mode: AppMode): AppModeBehavior = AppModeBehavior(
        mode = mode,
        showBottomDock = true,
        allowMinimalistDrawer = false,
        allowTabSwipe = true,
        initialTabIndex = FrostTab.CHATS.index,
        filterTab1ChannelsAndBots = false,
        reduceExtraTransitions = false,
        displayNameZh = "清霜 4-Tab 隔离架构",
        descriptionZh = "底部固定 消息 / 情报流 / 发现 / 设置 四标签，Tab 1 由顶部 6 分类胶囊精准筛选"
    )
}
