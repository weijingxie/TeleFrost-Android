package com.telefrost.customui.skin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import com.telefrost.customui.BuildConfig
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.PerformanceTier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Debug-only ADB broadcast receiver to live-test Stage 2 performance tiers & scrim/alpha
 * parameters over USB without adding temporary clutter to the production UI.
 *
 * Example:
 *   adb shell am broadcast -a com.telefrost.DEBUG_SKIN --es tier TIER_STATIC_BLUR --ef surfaceAlpha 0.45
 */
internal class SkinDebugReceiver(
    private val repository: ConfigRepository,
    private val scope: CoroutineScope
) : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (!BuildConfig.DEBUG || intent?.action != ACTION_DEBUG_SKIN) return

        val tierName = intent.getStringExtra(EXTRA_TIER)
        val modeName = intent.getStringExtra(EXTRA_MODE)
        val dockStyleName = intent.getStringExtra(EXTRA_DOCK_STYLE)
        val hasGlassEnabled = intent.hasExtra(EXTRA_GLASS_ENABLED)
        val glassEnabled = intent.getBooleanExtra(EXTRA_GLASS_ENABLED, true)
        val hasScrim = intent.hasExtra(EXTRA_SCRIM_ALPHA)
        val scrimAlpha = intent.getFloatExtra(EXTRA_SCRIM_ALPHA, -1f)
        val hasSurface = intent.hasExtra(EXTRA_SURFACE_ALPHA)
        val surfaceAlpha = intent.getFloatExtra(EXTRA_SURFACE_ALPHA, -1f)
        val hasDimming = intent.hasExtra(EXTRA_DARK_DIMMING)
        val darkDimming = intent.getFloatExtra(EXTRA_DARK_DIMMING, -1f)

        scope.launch {
            repository.updateSkinConfig { current ->
                val nextTier = tierName?.let {
                    runCatching { PerformanceTier.valueOf(it) }.getOrNull()
                } ?: current.performanceTier
                val nextMode = modeName?.let {
                    runCatching { AppMode.valueOf(it) }.getOrNull()
                } ?: current.appMode
                val nextDockStyle = dockStyleName?.let {
                    runCatching { DockStyle.valueOf(it) }.getOrNull()
                } ?: current.layout.dockStyle
                current.copy(
                    appMode = nextMode,
                    performanceTier = nextTier,
                    glass = current.glass.copy(
                        enabled = if (hasGlassEnabled) glassEnabled else current.glass.enabled,
                        surfaceAlpha = if (hasSurface && surfaceAlpha >= 0f) surfaceAlpha else current.glass.surfaceAlpha
                    ),
                    wallpaper = current.wallpaper.copy(
                        scrimAlpha = if (hasScrim && scrimAlpha >= 0f) scrimAlpha else current.wallpaper.scrimAlpha,
                        darkModeDimming = if (hasDimming && darkDimming >= 0f) darkDimming else current.wallpaper.darkModeDimming
                    ),
                    layout = current.layout.copy(
                        dockStyle = nextDockStyle
                    )
                )
            }
            Log.i(TAG, "Updated live SkinConfig via ADB broadcast: tier=$tierName mode=$modeName dockStyle=$dockStyleName")
        }
    }

    companion object {
        private const val TAG = "TeleFrostSkinDebug"
        const val ACTION_DEBUG_SKIN = "com.telefrost.DEBUG_SKIN"
        const val EXTRA_TIER = "tier"
        const val EXTRA_MODE = "mode"
        const val EXTRA_DOCK_STYLE = "dockStyle"
        const val EXTRA_GLASS_ENABLED = "glassEnabled"
        const val EXTRA_SCRIM_ALPHA = "scrimAlpha"
        const val EXTRA_SURFACE_ALPHA = "surfaceAlpha"
        const val EXTRA_DARK_DIMMING = "darkModeDimming"

        fun registerIfDebug(context: Context, repository: ConfigRepository, scope: CoroutineScope) {
            if (!BuildConfig.DEBUG) return
            val receiver = SkinDebugReceiver(repository, scope)
            val filter = IntentFilter(ACTION_DEBUG_SKIN)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                context.registerReceiver(receiver, filter)
            }
        }
    }
}
