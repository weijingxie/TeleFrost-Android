package com.telefrost.customui.settings

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.ListDensity
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationProviderType
import com.telefrost.customui.host.ComposeHostFragment
import com.telefrost.customui.skin.ContrastGuard
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostGlassCard
import com.telefrost.customui.skin.GlobalWallpaperView
import com.telefrost.customui.skin.LoadedWallpaperState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.SharedConfig
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.PhotoCropActivity
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt

class AppearanceSettingsFragment : ComposeHostFragment() {
    private val repository get() = CustomHookBootstrap.requireRepository()

    @Composable
    override fun Content() {
        val config by CustomHookBootstrap.skinConfig.collectAsState()
        val scope = rememberCoroutineScope()
        val update: ((SkinConfig) -> SkinConfig) -> Unit = { transform ->
            scope.launch { repository.updateSkinConfig(transform) }
        }
        val background = if (config.appearancePreset == AppearancePreset.AMOLED) {
            Color.Black
        } else {
            val alpha = if (config.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI) 0.55f else 1f
            MaterialTheme.colorScheme.background.copy(alpha = alpha)
        }

        Column(
            Modifier.fillMaxSize().background(background).statusBarsPadding().navigationBarsPadding()
        ) {
            SettingsPageTitle("外观与布局", ::finishSettingsPage)
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppearancePreview(config)
                Text("外观预设", style = MaterialTheme.typography.titleMedium)
                for (preset in AppearancePreset.entries) {
                    FilterChip(
                        modifier = Modifier.fillMaxWidth(),
                        selected = config.appearancePreset == preset && preset.dark == isTelegramDarkTheme,
                        onClick = {
                            scope.launch {
                                repository.updateSkinConfig(preset::applyTo)
                                val theme = Theme.getTheme(preset.telegramTheme)
                                if (theme != null && Theme.getActiveTheme() !== theme) {
                                    NotificationCenter.getGlobalInstance().postNotificationName(
                                        NotificationCenter.needSetDayNightTheme, theme, false, null, -1
                                    )
                                }
                            }
                        },
                        label = { Text(preset.label) }
                    )
                }
                Text("布局预设", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((density, label) in listOf(
                        ListDensity.COMFORTABLE to "舒适宽松版",
                        ListDensity.COMPACT to "高密度效率版"
                    )) {
                        FilterChip(
                            modifier = Modifier.weight(1f),
                            selected = config.layout.listDensity == density,
                            onClick = {
                                scope.launch {
                                    repository.updateSkinConfig { it.copy(layout = it.layout.copy(listDensity = density)) }
                                    SharedConfig.setUseThreeLinesLayout(density != ListDensity.COMPACT)
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }
                Text("全局壁纸", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = ::selectWallpaper, enabled = config.glass.enabled) {
                        Text("从相册选择")
                    }
                    TextButton(enabled = config.glass.enabled, onClick = {
                        val context = parentActivity ?: return@TextButton
                        val uri = if (FrostDefaultWallpaper.hasPersonalWallpapers(context)) {
                            FrostDefaultWallpaper.PERSONAL_GLOBAL_URI
                        } else FrostDefaultWallpaper.DEFAULT_URI
                        update { it.copy(wallpaper = it.wallpaper.copy(globalUri = uri)) }
                    }) {
                        Text("恢复默认壁纸")
                    }
                }
                if (config.glass.enabled) {
                    PercentSlider("壁纸压暗", config.wallpaper.darkModeDimming) { dimming ->
                        update { it.copy(wallpaper = it.wallpaper.copy(darkModeDimming = dimming)) }
                    }
                    PercentSlider("壁纸遮罩", config.wallpaper.scrimAlpha) { alpha ->
                        update { it.copy(wallpaper = it.wallpaper.copy(scrimAlpha = alpha)) }
                    }
                    Text("磨砂玻璃", style = MaterialTheme.typography.titleMedium)
                    PercentSlider("玻璃透明度", 1f - config.glass.surfaceAlpha) { transparency ->
                        update { it.copy(glass = it.glass.copy(surfaceAlpha = 1f - transparency)) }
                    }
                    DpSlider("模糊强度", config.glass.cardBlurRadiusDp, 0f..48f) { radius ->
                        update { it.copy(glass = it.glass.copy(cardBlurRadiusDp = radius, navBlurRadiusDp = radius)) }
                    }
                    DpSlider("圆角半径", config.glass.cornerRadiusDp, 0f..36f) { radius ->
                        update { it.copy(glass = it.glass.copy(cornerRadiusDp = radius)) }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("边缘高光描边", Modifier.weight(1f))
                        Switch(
                            modifier = Modifier.semantics { contentDescription = "边缘高光描边" },
                            checked = config.glass.borderHighlightAlpha > 0f,
                            onCheckedChange = { enabled ->
                                update { it.copy(glass = it.glass.copy(borderHighlightAlpha = if (enabled) 0.25f else 0f)) }
                            }
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun AppearancePreview(config: SkinConfig) {
        val wallpaperFlow = CustomHookBootstrap.getWallpaperCache()?.state
        val state = wallpaperFlow?.collectAsState()?.value ?: LoadedWallpaperState()
        val dark = isTelegramDarkTheme
        val profile = remember(config, state.averageLuminance, dark) {
            ContrastGuard.computeBackdropProfile(config, state.averageLuminance, dark, Build.VERSION.SDK_INT)
        }
        Box(Modifier.fillMaxWidth().height(98.dp), contentAlignment = Alignment.Center) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = ::GlobalWallpaperView,
                update = { it.applyState(config, state, profile) }
            )
            FrostGlassCard(Modifier.fillMaxWidth(0.78f), darkTheme = dark) {
                Text("外观预览", Modifier.padding(18.dp), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }

    private fun finishSettingsPage() = finishFragment()

    private fun selectWallpaper() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivityForResult(picker, PICK_WALLPAPER)
        } catch (_: android.content.ActivityNotFoundException) {
            showWallpaperError("找不到可用的相册")
        }
    }

    override fun onActivityResultFragment(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResultFragment(requestCode, resultCode, data)
        if (requestCode != PICK_WALLPAPER || resultCode != Activity.RESULT_OK) return
        val source = data?.data ?: return
        val crop = PhotoCropActivity(Bundle().apply {
            putParcelable("photoUri", source)
            putBoolean("freeform", true)
        })
        crop.setDelegate { bitmap ->
            if (bitmap != null) saveWallpaper(bitmap) else showWallpaperError("未能裁剪这张图片")
        }
        if (!presentFragment(crop)) showWallpaperError("未能打开这张图片")
    }

    private fun saveWallpaper(bitmap: Bitmap) {
        val context = parentActivity?.applicationContext ?: return
        lifecycleScope.launch {
            val directory = File(context.filesDir, "frost_wallpapers")
            var output: File? = null
            var previous: String? = null
            try {
                val uri = withContext(Dispatchers.IO) {
                    if (!directory.isDirectory && !directory.mkdirs()) throw IOException("wallpaper directory")
                    val image = File.createTempFile("wallpaper-", ".jpg", directory)
                    output = image
                    image.outputStream().use {
                        if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, it)) throw IOException("wallpaper image")
                    }
                    Uri.fromFile(image).toString()
                }
                repository.updateSkinConfig {
                    previous = it.wallpaper.globalUri
                    it.copy(wallpaper = it.wallpaper.copy(globalUri = uri))
                }
                output = null
                withContext(Dispatchers.IO) {
                    previous?.let { Uri.parse(it).path }?.let(::File)?.takeIf {
                        it.parentFile == directory && it.name.startsWith("wallpaper-")
                    }?.delete()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                showWallpaperError("未能保存壁纸")
            } finally {
                output?.delete()
            }
        }
    }

    private fun showWallpaperError(text: String) {
        parentActivity?.let { Toast.makeText(it, text, Toast.LENGTH_SHORT).show() }
    }

    private companion object {
        const val PICK_WALLPAPER = 13812
    }
}

class AdvancedSettingsFragment : ComposeHostFragment() {
    @Composable
    override fun Content() {
        val config by CustomHookBootstrap.skinConfig.collectAsState()
        val alpha = if (config.glass.enabled && config.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI) 0.55f else 1f
        Column(
            Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = alpha))
                .statusBarsPadding().navigationBarsPadding()
        ) {
            SettingsPageTitle("硬核魔改") { finishFragment() }
            val translation by CustomHookBootstrap.translationConfig.collectAsState()
            val scope = rememberCoroutineScope()
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                HardcoreSwitch("防撤回", "已缓存的普通来信可保留并标记。阅后即焚、受保护内容和私密聊天照常处理。", "retain_recalled")
                Text("幽灵模式", style = MaterialTheme.typography.titleMedium)
                HardcoreSwitch("隐藏已读回执", "普通会话的历史读取仅在本机更新。", "hide_read")
                HardcoreSwitch("隐藏输入状态", "普通会话中关闭正在输入、录音和上传提示。", "hide_typing")
                HardcoreSwitch("隐藏在线更新", "关闭此客户端主动上报在线状态。", "hide_online")
                HardcoreSwitch("隐藏频道赞助广告", "重新打开频道后生效。", "hide_sponsored")
                HardcoreSwitch("一键翻译", "默认译为简体中文。首选服务不可用时，会尝试其他翻译服务和 Telegram。", "quick_translation")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((provider, title) in listOf(
                        TranslationProviderType.GOOGLE_FREE to "Google",
                        TranslationProviderType.BING_FREE to "微软"
                    )) {
                        FilterChip(
                            selected = translation.provider == provider,
                            onClick = {
                                scope.launch {
                                    CustomHookBootstrap.requireRepository().updateTranslationConfig { it.copy(provider = provider) }
                                }
                            },
                            label = { Text(title) }
                        )
                    }
                }
                HardcoreSwitch("默认无来源转发", "转发预览中仍可调整是否保留来源。", "hide_forward_source")
                Text("账号容量", style = MaterialTheme.typography.titleMedium)
                Text("最多可添加 20 个账号", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun HardcoreSwitch(title: String, description: String, key: String) {
    var checked by remember(key) { mutableStateOf(HardcorePreferences.enabled(key)) }
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            modifier = Modifier.semantics { contentDescription = title },
            onCheckedChange = { enabled ->
                HardcorePreferences.set(key, enabled)
                checked = enabled
            }
        )
    }
}

@Composable
private fun SettingsPageTitle(title: String, back: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = back) { Text("返回") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun PercentSlider(label: String, value: Float, onCommit: (Float) -> Unit) {
    SettingSlider(label, value, 0f..1f, { "${(it * 100).roundToInt()}%" }, onCommit)
}

@Composable
private fun DpSlider(label: String, value: Int, range: ClosedFloatingPointRange<Float>, onCommit: (Int) -> Unit) {
    SettingSlider(label, value.toFloat(), range, { "${it.roundToInt()} dp" }) { onCommit(it.roundToInt()) }
}

@Composable
private fun SettingSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String, onCommit: (Float) -> Unit
) {
    var draft by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label)
            Text(format(draft), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(
            modifier = Modifier.semantics { contentDescription = label },
            value = draft,
            valueRange = range,
            onValueChange = { draft = it },
            onValueChangeFinished = { onCommit(draft) }
        )
    }
}
