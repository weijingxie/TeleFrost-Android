package com.telefrost.customui.skin

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.widget.FrameLayout
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.Theme
import java.lang.ref.WeakReference

internal data class ThemeKeyIds(
    val windowBackgroundWhite: Int,
    val windowBackgroundGray: Int,
    val actionBarDefault: Int,
    val actionBarDefaultArchived: Int,
    val chatMessagePanelBackground: Int,
    val chatsPinnedOverlay: Int,
    val dialogBackground: Int,
    val dialogBackgroundGray: Int,
    val actionBarDefaultSubmenuBackground: Int,
    val windowBackgroundWhiteBlackText: Int,
    val chatsName: Int,
    val actionBarDefaultTitle: Int,
    val windowBackgroundWhiteGrayText: Int,
    val windowBackgroundWhiteGrayText2: Int,
    val chatsMessage: Int,
    val actionBarDefaultIcon: Int
) {
    companion object {
        fun fromTelegramTheme(): ThemeKeyIds = ThemeKeyIds(
            windowBackgroundWhite = Theme.key_windowBackgroundWhite,
            windowBackgroundGray = Theme.key_windowBackgroundGray,
            actionBarDefault = Theme.key_actionBarDefault,
            actionBarDefaultArchived = Theme.key_actionBarDefaultArchived,
            chatMessagePanelBackground = Theme.key_chat_messagePanelBackground,
            chatsPinnedOverlay = Theme.key_chats_pinnedOverlay,
            dialogBackground = Theme.key_dialogBackground,
            dialogBackgroundGray = Theme.key_dialogBackgroundGray,
            actionBarDefaultSubmenuBackground = Theme.key_actionBarDefaultSubmenuBackground,
            windowBackgroundWhiteBlackText = Theme.key_windowBackgroundWhiteBlackText,
            chatsName = Theme.key_chats_name,
            actionBarDefaultTitle = Theme.key_actionBarDefaultTitle,
            windowBackgroundWhiteGrayText = Theme.key_windowBackgroundWhiteGrayText,
            windowBackgroundWhiteGrayText2 = Theme.key_windowBackgroundWhiteGrayText2,
            chatsMessage = Theme.key_chats_message,
            actionBarDefaultIcon = Theme.key_actionBarDefaultIcon
        )
    }
}

/**
 * Immutable precomputed color table queried on the UI hot path inside Theme.getColor().
 * Contains ZERO calls back into Theme.* to guarantee zero recursion and zero per-frame allocations.
 */
internal data class FrostThemePalette(
    val active: Boolean,
    val isPureBlackAmoled: Boolean,
    val profile: BackdropReadabilityProfile,
    val keys: ThemeKeyIds,
    val autoContrastText: Boolean,
    val windowBgWhite: Int,
    val windowBgGray: Int,
    val actionBarBg: Int,
    val chatComposeBg: Int,
    val pinnedOverlayBg: Int,
    val modalBg: Int,
    val modalGrayBg: Int
) {
    fun resolveOverride(colorKey: Int, originalColor: Int): Int? {
        if (!active) return null

        return when (colorKey) {
            keys.windowBackgroundWhite -> windowBgWhite
            keys.windowBackgroundGray -> windowBgGray
            keys.actionBarDefault,
            keys.actionBarDefaultArchived -> actionBarBg
            keys.chatMessagePanelBackground -> chatComposeBg
            keys.chatsPinnedOverlay -> pinnedOverlayBg
            keys.dialogBackground,
            keys.actionBarDefaultSubmenuBackground -> modalBg
            keys.dialogBackgroundGray -> modalGrayBg

            // Auto-contrast readability protection for primary text/titles
            keys.windowBackgroundWhiteBlackText,
            keys.chatsName,
            keys.actionBarDefaultTitle -> {
                val adjusted = ContrastGuard.ensureReadableTextColor(
                    originalColor = originalColor,
                    backdropLuminance = if (isPureBlackAmoled) 0f else profile.backdropLuminance,
                    minRatio = ContrastGuard.MIN_PRIMARY_TEXT_CONTRAST,
                    autoContrast = autoContrastText,
                    isPrimary = true
                )
                if (adjusted == originalColor) null else adjusted
            }

            // Auto-contrast readability protection for secondary subtitles/icons
            keys.windowBackgroundWhiteGrayText,
            keys.windowBackgroundWhiteGrayText2,
            keys.chatsMessage,
            keys.actionBarDefaultIcon -> {
                val adjusted = ContrastGuard.ensureReadableTextColor(
                    originalColor = originalColor,
                    backdropLuminance = if (isPureBlackAmoled) 0f else profile.backdropLuminance,
                    minRatio = ContrastGuard.MIN_SECONDARY_TEXT_CONTRAST,
                    autoContrast = autoContrastText,
                    isPrimary = false
                )
                if (adjusted == originalColor) null else adjusted
            }

            else -> null
        }
    }

    companion object {
        fun build(
            skin: SkinConfig,
            wallpaperLuminance: Float,
            isDarkTheme: Boolean,
            sdkInt: Int = Build.VERSION.SDK_INT,
            keys: ThemeKeyIds = ThemeKeyIds.fromTelegramTheme()
        ): FrostThemePalette {
            val profile = ContrastGuard.computeBackdropProfile(
                skin = skin,
                wallpaperLuminance = wallpaperLuminance,
                isDarkTheme = isDarkTheme,
                sdkInt = sdkInt
            )

            // Pure Black AMOLED preset: wallpaper disabled, crisp pure-black canvas + elevated cards
            if (skin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED) {
                return FrostThemePalette(
                    active = true,
                    isPureBlackAmoled = true,
                    profile = profile.copy(effectiveTier = PerformanceTier.TIER_SOLID, backdropLuminance = 0f),
                    keys = keys,
                    autoContrastText = true,
                    windowBgWhite = 0xFF000000.toInt(),
                    windowBgGray = 0xFF0A0D12.toInt(),
                    actionBarBg = 0xFF000000.toInt(),
                    chatComposeBg = 0xFF090C11.toInt(),
                    pinnedOverlayBg = 0xFF0E131B.toInt(),
                    modalBg = 0xFF10151E.toInt(),
                    modalGrayBg = 0xFF0B0F16.toInt()
                )
            }

            val active = profile.effectiveTier != PerformanceTier.TIER_SOLID
            val isPortraitTextFirst = isDarkTheme && skin.appearancePreset == AppearancePreset.CUSTOM_DARK_PORTRAIT
            val base = when {
                isPortraitTextFirst -> 0xFF0A111D.toInt()
                isDarkTheme -> 0xFF0F1B2B.toInt()
                else -> profile.surfaceBaseColor
            }
            val sa = profile.effectiveSurfaceAlpha

            // Layered alpha hierarchy:
            // - CUSTOM_DARK_PORTRAIT enforces text-first readability over bright white shirts / stage highlights.
            // - DEEP_FROST / LIGHT_FROST keep lighter airy translucency over abstract wallpapers.
            val windowAlpha = when {
                isPortraitTextFirst -> (sa * 0.90f).coerceIn(0.56f, 0.84f)
                isDarkTheme -> (sa * 0.62f).coerceIn(0.16f, 0.64f)
                else -> (sa * 0.72f).coerceIn(0.24f, 0.68f)
            }
            val grayAlpha = when {
                isPortraitTextFirst -> (sa * 0.66f).coerceIn(0.38f, 0.66f)
                isDarkTheme -> (sa * 0.30f).coerceIn(0.10f, 0.34f)
                else -> (sa * 0.36f).coerceIn(0.12f, 0.38f)
            }
            val headerAlpha = when {
                isPortraitTextFirst -> (sa * 0.96f + 0.08f).coerceIn(0.68f, 0.90f)
                isDarkTheme -> (sa * 0.84f + 0.04f).coerceIn(0.32f, 0.74f)
                else -> (sa * 0.90f + 0.04f).coerceIn(0.42f, 0.78f)
            }
            val composeAlpha = if (isPortraitTextFirst) {
                (sa + 0.14f).coerceIn(0.76f, 0.92f)
            } else {
                (sa * 0.92f + 0.06f).coerceIn(0.42f, 0.82f)
            }
            val modalAlpha = (sa + 0.30f).coerceIn(0.84f, 0.95f)
            val modalGrayAlpha = (modalAlpha - 0.06f).coerceIn(0.76f, 0.90f)
            val pinnedAlpha = if (isPortraitTextFirst) 0.24f else if (isDarkTheme) 0.16f else 0.18f

            return FrostThemePalette(
                active = active,
                isPureBlackAmoled = false,
                profile = profile,
                keys = keys,
                autoContrastText = skin.wallpaper.autoContrastText,
                windowBgWhite = ContrastGuard.withAlpha(base, windowAlpha),
                windowBgGray = ContrastGuard.withAlpha(base, grayAlpha),
                actionBarBg = ContrastGuard.withAlpha(base, headerAlpha),
                chatComposeBg = ContrastGuard.withAlpha(base, composeAlpha),
                pinnedOverlayBg = ContrastGuard.withAlpha(base, pinnedAlpha),
                modalBg = ContrastGuard.withAlpha(base, modalAlpha),
                modalGrayBg = ContrastGuard.withAlpha(base, modalGrayAlpha)
            )
        }
    }
}

/**
 * Stage 2 / Phase B ThemeHookDelegate implementation:
 * - Mounts Layer 0 GlobalWallpaperView behind LaunchActivity's DrawerLayoutContainer
 * - Intercepts Theme.getColor() keys via a precomputed zero-allocation FrostThemePalette
 *   (translucent deep/light frosted glass + true pure-black AMOLED mode)
 * - Applies Layout Density row-height presets to official DialogCell
 * - Provides seamless global wallpaper continuation into ChatActivity
 */
class FrostThemeInterceptor(
    private val wallpaperCache: WallpaperCacheManager,
    private val sdkInt: Int = Build.VERSION.SDK_INT
) : CustomHookBridge.ThemeHookDelegate {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var cachedKeys: ThemeKeyIds? = null

    @Volatile
    private var currentSkin: SkinConfig = SkinConfig()

    @Volatile
    private var currentDarkTheme: Boolean = true

    @Volatile
    private var activePalette: FrostThemePalette? = null

    @Volatile
    private var cachedChatDrawable: GlobalWallpaperChatDrawable? = null

    private var wallpaperViewRef: WeakReference<GlobalWallpaperView>? = null
    private var hostActivityRef: WeakReference<Activity>? = null

    private fun resolveKeys(): ThemeKeyIds {
        return cachedKeys ?: ThemeKeyIds.fromTelegramTheme().also { cachedKeys = it }
    }

    private fun ensurePalette(): FrostThemePalette {
        return activePalette ?: FrostThemePalette.build(
            skin = currentSkin,
            wallpaperLuminance = wallpaperCache.currentState().averageLuminance,
            isDarkTheme = currentDarkTheme,
            sdkInt = sdkInt,
            keys = resolveKeys()
        ).also { activePalette = it }
    }

    fun onSkinConfigUpdated(skin: SkinConfig, triggerNativeRefresh: Boolean = true) {
        val densityChanged = currentSkin.layout.listDensity != skin.layout.listDensity
        currentSkin = skin
        if (skin.appearancePreset != AppearancePreset.PURE_BLACK_AMOLED) {
            wallpaperCache.ensureLoaded(skin, currentDarkTheme) { loaded ->
                if (cachedKeys != null) {
                    recomputePalette(loaded, triggerNativeRefresh = true)
                }
            }
        }
        if (cachedKeys != null) {
            recomputePalette(wallpaperCache.currentState(), triggerNativeRefresh = triggerNativeRefresh)
        }
        if (densityChanged && triggerNativeRefresh) {
            mainHandler.post {
                for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
                    if (UserConfig.getInstance(a).isClientActivated) {
                        NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload)
                    }
                }
            }
        }
    }

    fun requestDayNightTheme(wantDark: Boolean) {
        mainHandler.post {
            runCatching {
                val currentlyDark = Theme.isCurrentThemeDark()
                if (currentlyDark == wantDark) return@runCatching
                val targetTheme = if (wantDark) Theme.getCurrentNightTheme() else Theme.getCurrentTheme()
                if (targetTheme != null) {
                    NotificationCenter.getGlobalInstance().postNotificationName(
                        NotificationCenter.needSetDayNightTheme,
                        targetTheme,
                        false,
                        null,
                        -1,
                        wantDark,
                        null
                    )
                }
            }
        }
    }

    override fun isGlassModeEnabled(): Boolean {
        val p = ensurePalette()
        return p.active && !p.isPureBlackAmoled
    }

    override fun overrideThemeColor(colorKey: Int, originalColor: Int): Int? {
        return ensurePalette().resolveOverride(colorKey, originalColor)
    }

    override fun adjustDialogCellHeightPx(defaultHeightPx: Int, oneDpPx: Int): Int {
        return LayoutDensityPolicy.adjustDialogCellHeightPx(
            density = currentSkin.layout.listDensity,
            defaultHeightPx = defaultHeightPx,
            oneDpPx = oneDpPx
        )
    }

    override fun attachRootWallpaper(activity: Activity, rootContainer: ViewGroup) {
        val isDark = try {
            Theme.isCurrentThemeDark()
        } catch (_: Throwable) {
            true
        }
        currentDarkTheme = isDark
        hostActivityRef = WeakReference(activity)

        val existing = wallpaperViewRef?.get()
        if (existing != null && existing.parent === rootContainer) {
            syncWallpaperView()
            return
        }

        val wallpaperView = GlobalWallpaperView(activity)
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT
        )
        rootContainer.addView(wallpaperView, 0, lp)
        wallpaperViewRef = WeakReference(wallpaperView)

        if (currentSkin.appearancePreset != AppearancePreset.PURE_BLACK_AMOLED) {
            wallpaperCache.ensureLoaded(currentSkin, isDark) { loaded ->
                recomputePalette(loaded, triggerNativeRefresh = true)
            }
        }
        recomputePalette(wallpaperCache.currentState(), triggerNativeRefresh = false)
        syncWallpaperView()
        if (currentSkin.appearancePreset == AppearancePreset.CUSTOM_DARK_PORTRAIT && !isDark) {
            requestDayNightTheme(wantDark = true)
        }
    }

    override fun onDayNightChanged(isDark: Boolean) {
        if (currentDarkTheme == isDark && wallpaperCache.currentState().isDarkTheme == isDark && activePalette != null) {
            syncWallpaperView()
            return
        }
        currentDarkTheme = isDark
        if (currentSkin.appearancePreset != AppearancePreset.PURE_BLACK_AMOLED) {
            wallpaperCache.ensureLoaded(currentSkin, isDark) { loaded ->
                recomputePalette(loaded, triggerNativeRefresh = true)
            }
        }
        recomputePalette(wallpaperCache.currentState(), triggerNativeRefresh = false)
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (hostActivityRef?.get() === activity) {
            wallpaperViewRef = null
            hostActivityRef = null
        }
    }

    override fun resolveChatBackgroundDrawable(context: Context): Drawable? {
        val palette = ensurePalette()
        if (!palette.active) {
            cachedChatDrawable = null
            return null
        }
        if (palette.isPureBlackAmoled) {
            return android.graphics.drawable.ColorDrawable(Color.BLACK)
        }

        val state = wallpaperCache.currentState()
        val hasBitmap = state.chatOverrideBitmap != null ||
            state.originalBitmap != null ||
            state.blurredBitmap != null
        if (!hasBitmap) return null

        cachedChatDrawable?.let { return it }
        return createChatDrawable().also { cachedChatDrawable = it }
    }

    private fun createChatDrawable(): GlobalWallpaperChatDrawable {
        return GlobalWallpaperChatDrawable(
            bitmapProvider = {
                val latest = wallpaperCache.currentState()
                val latestProfile = ensurePalette().profile
                latest.chatOverrideBitmap ?: when (latestProfile.effectiveTier) {
                    PerformanceTier.TIER_STATIC_BLUR -> latest.blurredBitmap ?: latest.originalBitmap
                    else -> latest.originalBitmap ?: latest.blurredBitmap
                }
            },
            darkDimmingProvider = {
                val hasChatOverride = wallpaperCache.currentState().chatOverrideBitmap != null
                if (hasChatOverride) {
                    if (currentDarkTheme) currentSkin.wallpaper.chatDarkModeDimming.coerceIn(0f, 0.88f)
                    else (currentSkin.wallpaper.chatDarkModeDimming * 0.35f).coerceIn(0f, 0.45f)
                } else {
                    ensurePalette().profile.effectiveDarkDimming
                }
            },
            scrimColorProvider = {
                val p = ensurePalette().profile
                val hasChatOverride = wallpaperCache.currentState().chatOverrideBitmap != null
                val alphaFactor = if (hasChatOverride) 0.40f else 0.58f
                ContrastGuard.withAlpha(p.scrimBaseColor, (p.effectiveScrimAlpha * alphaFactor).coerceIn(0f, 0.55f))
            },
            enableEdgeGradientProvider = {
                currentDarkTheme && (
                    wallpaperCache.currentState().chatOverrideBitmap != null ||
                        currentSkin.appearancePreset == AppearancePreset.CUSTOM_DARK_PORTRAIT
                )
            }
        )
    }

    private fun recomputePalette(
        wallpaperState: LoadedWallpaperState,
        triggerNativeRefresh: Boolean
    ) {
        val nextPalette = FrostThemePalette.build(
            skin = currentSkin,
            wallpaperLuminance = wallpaperState.averageLuminance,
            isDarkTheme = currentDarkTheme,
            sdkInt = sdkInt,
            keys = resolveKeys()
        )
        val changed = nextPalette != activePalette
        activePalette = nextPalette
        cachedChatDrawable = if (nextPalette.active && !nextPalette.isPureBlackAmoled) createChatDrawable() else null

        mainHandler.post {
            syncWallpaperView()
            if (triggerNativeRefresh && changed) {
                try {
                    NotificationCenter.getGlobalInstance().postNotificationName(
                        NotificationCenter.didSetNewTheme,
                        currentDarkTheme
                    )
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun syncWallpaperView() {
        val view = wallpaperViewRef?.get() ?: return
        view.applyState(
            skin = currentSkin,
            wallpaperState = wallpaperCache.currentState(),
            profile = ensurePalette().profile
        )
    }
}
