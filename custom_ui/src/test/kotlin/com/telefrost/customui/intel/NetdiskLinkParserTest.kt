package com.telefrost.customui.intel

import com.telefrost.customui.config.ConfigJson
import com.telefrost.customui.config.IntelFeedConfig
import com.telefrost.customui.config.IntelSourceMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetdiskLinkParserTest {

    @Test
    fun detectsAllMajorChineseNetdisksMagnetAndDirectLinksWithExtractCodes() {
        val sample = """
            【4K电影合集】
            夸克网盘：https://pan.quark.cn/s/abc123def456 提取码：qK92
            阿里云盘：https://www.alipan.com/s/xyZ98765432 密码: a8B9
            百度网盘：https://pan.baidu.com/s/1AbCdEfGhIjK?pwd=7788
            115分享：https://115cdn.com/s/sw3abcd1234 访问码：f3d2
            PikPak：https://mypikpak.com/s/VOaBcDeFgHiJ
            磁力：magnet:?xt=urn:btih:0123456789ABCDEF0123456789ABCDEF01234567
            安装包直链：https://example.com/releases/TeleFrost-v2.apk
        """.trimIndent()

        val extracted = NetdiskLinkParser.extractFromText(
            text = sample,
            source = NetdiskSource.INTEL_FEED,
            sourceTitle = "资源频道",
            dialogId = -1001L,
            messageId = 42,
            timestampSec = 1700000000
        )

        val byProvider = extracted.associateBy { it.provider }
        assertEquals(7, byProvider.size)

        assertEquals("qK92", byProvider[NetdiskProvider.QUARK]?.extractCode)
        assertEquals("a8B9", byProvider[NetdiskProvider.ALIYUN]?.extractCode)
        assertEquals("7788", byProvider[NetdiskProvider.BAIDU]?.extractCode)
        assertEquals("f3d2", byProvider[NetdiskProvider.CLOUD_115]?.extractCode)
        assertNull(byProvider[NetdiskProvider.PIKPAK]?.extractCode)
        assertTrue(byProvider.containsKey(NetdiskProvider.MAGNET))
        assertTrue(byProvider.containsKey(NetdiskProvider.DIRECT))
    }

    @Test
    fun deduplicatesUrlsKeepingRicherExtractCodeAndSupportsEntityHyperlinks() {
        val noCode = NetdiskLinkParser.extractFromText(
            text = "点击这里获取资源",
            source = NetdiskSource.SAVED_MESSAGES,
            sourceTitle = "已保存消息",
            timestampSec = 100,
            extraEntityUrls = listOf("https://pan.quark.cn/s/same123456/")
        )
        val withCode = NetdiskLinkParser.extractFromText(
            text = "备份：https://pan.quark.cn/s/same123456 提取码: 9527",
            source = NetdiskSource.CLIPBOARD,
            sourceTitle = "剪贴板",
            timestampSec = 90
        )

        val merged = NetdiskLinkParser.deduplicate(noCode + withCode)
        assertEquals(1, merged.size)
        assertEquals("9527", merged[0].extractCode)
    }

    @Test
    fun classifiesSavedMessagesIntoExactFivePersonalCloudCategories() {
        assertEquals(
            CloudFileCategory.APK,
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = false,
                isVideo = false,
                fileName = "TeleFrost-release.apk",
                mimeType = "application/vnd.android.package-archive",
                text = null,
                hasWebPage = false
            )
        )
        assertEquals(
            CloudFileCategory.PHOTO,
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = true,
                isVideo = false,
                fileName = null,
                mimeType = null,
                text = "风景照",
                hasWebPage = false
            )
        )
        assertEquals(
            CloudFileCategory.VIDEO,
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = false,
                isVideo = true,
                fileName = "clip.mp4",
                mimeType = "video/mp4",
                text = null,
                hasWebPage = false
            )
        )
        assertEquals(
            CloudFileCategory.DOCUMENT,
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = false,
                isVideo = false,
                fileName = "handbook.pdf",
                mimeType = "application/pdf",
                text = null,
                hasWebPage = false
            )
        )
        assertEquals(
            CloudFileCategory.LINK,
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = false,
                isVideo = false,
                fileName = null,
                mimeType = null,
                text = "收藏文章 https://github.com/weijingxie/TeleFrost-Android",
                hasWebPage = false
            )
        )
        assertNull(
            NetdiskLinkParser.classifyCloudCategory(
                isPhoto = false,
                isVideo = false,
                fileName = null,
                mimeType = null,
                text = "纯文字备忘录没有链接",
                hasWebPage = false
            )
        )
    }

    @Test
    fun intelFeedConfig_roundTripsAndCapsReadHistorySafely() {
        val cfg = IntelFeedConfig(
            sourceMode = IntelSourceMode.SELECTED_CHANNELS,
            selectedChannelIds = setOf(-101L, -202L),
            hideReadItems = true
        ).markItemRead(-101L, 55)

        assertTrue(cfg.isItemRead(-101L, 55))
        assertFalse(cfg.isItemRead(-101L, 56))

        val decoded = ConfigJson.decodeIntelFeedConfigOrDefault(ConfigJson.encodeIntelFeedConfig(cfg))
        assertEquals(cfg, decoded)

        // Ensure readItemKeys stays bounded at MAX_STORED_READ_KEYS
        val pairs = (1..(IntelFeedConfig.MAX_STORED_READ_KEYS + 50)).map { -101L to it }
        val bounded = cfg.markItemsRead(pairs)
        assertEquals(IntelFeedConfig.MAX_STORED_READ_KEYS, bounded.readItemKeys.size)
        assertTrue(bounded.isItemRead(-101L, IntelFeedConfig.MAX_STORED_READ_KEYS + 50))
        assertFalse(bounded.isItemRead(-101L, 1))
    }

    @Test
    fun resolveTargetChannels_handlesAllFolderAndSelectedModes() {
        val channels = listOf(
            IntelChannelOption(-1L, "Tech", 2, 300),
            IntelChannelOption(-2L, "News", 0, 200),
            IntelChannelOption(-3L, "Design", 1, 100)
        )
        val folders = listOf(
            IntelFolderOption(10, "科技", setOf(-1L, -3L))
        )

        val all = IntelFeedRepository.resolveTargetChannels(IntelFeedConfig(), channels, folders)
        assertEquals(3, all.size)

        val byFolder = IntelFeedRepository.resolveTargetChannels(
            IntelFeedConfig(sourceMode = IntelSourceMode.FOLDER, selectedFolderId = 10),
            channels,
            folders
        )
        assertEquals(listOf(-1L, -3L), byFolder.map { it.dialogId })

        val bySelected = IntelFeedRepository.resolveTargetChannels(
            IntelFeedConfig(sourceMode = IntelSourceMode.SELECTED_CHANNELS, selectedChannelIds = setOf(-2L)),
            channels,
            folders
        )
        assertEquals(listOf(-2L), bySelected.map { it.dialogId })
    }
}
