package com.telefrost.customui.skin

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.telefrost.customui.config.SkinConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class LoadedWallpaperState(
    val cacheKey: String = "",
    val originalBitmap: Bitmap? = null,
    val blurredBitmap: Bitmap? = null,
    val chatOverrideBitmap: Bitmap? = null,
    val averageLuminance: Float = 0.72f,
    val isDarkTheme: Boolean = false
)

/**
 * Off-main-thread wallpaper loader, luminance estimator, and static StackBlur cache.
 * Releases superseded bitmaps safely when wallpaper URI, blur radius, or day/night changes.
 */
class WallpaperCacheManager(
    private val appContext: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loadJob: Job? = null

    private val _state = MutableStateFlow(LoadedWallpaperState())
    val state: StateFlow<LoadedWallpaperState> = _state.asStateFlow()

    @Volatile
    private var lastRequestedKey: String = ""

    fun ensureLoaded(
        skin: SkinConfig,
        isDarkTheme: Boolean,
        onUpdated: ((LoadedWallpaperState) -> Unit)? = null
    ) {
        val blurRadius = skin.glass.cardBlurRadiusDp.coerceIn(4, 48)
        val globalUri = skin.wallpaper.globalUri ?: FrostDefaultWallpaper.DEFAULT_URI
        val chatUri = skin.wallpaper.chatOverrideUri ?: ""
        val key = "$globalUri|$chatUri|$isDarkTheme|$blurRadius|${skin.glass.enabled}"

        if (key == lastRequestedKey && _state.value.originalBitmap != null) {
            return
        }
        lastRequestedKey = key

        loadJob?.cancel()
        loadJob = scope.launch {
            val original = FrostDefaultWallpaper.loadOrGenerate(
                context = appContext,
                uriString = globalUri,
                isDarkTheme = isDarkTheme
            )
            val blurred = FastStackBlur.blurBitmap(
                source = original,
                radius = blurRadius,
                downscaleFactor = 6
            )
            val luminance = estimateBitmapLuminance(blurred)

            val chatOverride = if (chatUri.isNotBlank()) {
                FrostDefaultWallpaper.loadOrGenerate(
                    context = appContext,
                    uriString = chatUri,
                    isDarkTheme = isDarkTheme
                )
            } else {
                null
            }

            val nextState = LoadedWallpaperState(
                cacheKey = key,
                originalBitmap = original,
                blurredBitmap = blurred,
                chatOverrideBitmap = chatOverride,
                averageLuminance = luminance,
                isDarkTheme = isDarkTheme
            )
            _state.value = nextState
            Log.i(
                "TeleFrostWallpaper",
                "Cache ready global=${original.width}x${original.height} chat=${chatOverride?.let { "${it.width}x${it.height}" } ?: "none"} lum=${"%.3f".format(luminance)} dark=$isDarkTheme"
            )
            onUpdated?.invoke(nextState)
        }
    }

    fun currentState(): LoadedWallpaperState = _state.value

    fun release() {
        loadJob?.cancel()
        loadJob = null
        lastRequestedKey = ""
        _state.value = LoadedWallpaperState()
    }

    private fun estimateBitmapLuminance(bitmap: Bitmap): Float {
        val sample = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val pixels = IntArray(24 * 24)
        sample.getPixels(pixels, 0, 24, 0, 0, 24, 24)
        if (sample !== bitmap) {
            sample.recycle()
        }
        return ContrastGuard.estimateAverageLuminance(pixels)
    }
}
