package com.telefrost.customui.nav

/**
 * Fixed 4-Tab physical-isolation slot definition for FrostGram:
 * - Tab 0: 消息 (Native DialogsActivity + 6 sub-category pills & cloud folders)
 * - Tab 1: 情报流 (Channel intel feed + 羊毛/白嫖/抽奖 filters + Personal Cloud & Toolbox drawer)
 * - Tab 2: 发现 (Native search-bot engine + categorized Contacts/Groups/Channels/Bots directory)
 * - Tab 3: 设置 (100% official SettingsActivity + 2 native-styled secondary entries)
 */
enum class FrostTab(
    val index: Int,
    val labelZh: String,
    val subtitleZh: String
) {
    CHATS(0, "消息", "全部、私信、群组、频道、机器人与收藏"),
    INTEL(1, "情报流", "频道资讯、羊毛白嫖抽奖与个人云盘"),
    DISCOVER(2, "发现", "原生搜群引擎与联系人/群组/频道目录"),
    SETTINGS(3, "设置", "官方设置与 FrostGram 扩展入口");

    companion object {
        const val COUNT: Int = 4

        fun fromIndex(index: Int): FrostTab = entries.getOrElse(index) { CHATS }
    }
}
