package com.telefrost.customui.skin

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.NotificationCenter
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
    val amoled: Boolean,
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
        if (amoled) {
            return when (colorKey) {
                keys.windowBackgroundWhite, keys.windowBackgroundGray, keys.actionBarDefault,
                keys.actionBarDefaultArchived, keys.chatMessagePanelBackground -> Color.BLACK
                else -> null
            }
        }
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
                    backdropLuminance = profile.backdropLuminance,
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
                    backdropLuminance = profile.backdropLuminance,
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
            val active = profile.effectiveTier != PerformanceTier.TIER_SOLID
            val base = profile.surfaceBaseColor
            val sa = profile.effectiveSurfaceAlpha

            // Layered alpha hierarchy: main canvas breathes clearly over the aurora, header & modal stay denser.
            val windowAlpha = (sa * 0.72f).coerceIn(0.24f, 0.68f)
            val grayAlpha = (sa * 0.36f).coerceIn(0.12f, 0.38f)
            val headerAlpha = (sa * 0.90f + 0.04f).coerceIn(0.42f, 0.78f)
            val composeAlpha = (sa * 0.94f + 0.06f).coerceIn(0.46f, 0.82f)
            val modalAlpha = (sa + 0.30f).coerceIn(0.84f, 0.94f)
            val modalGrayAlpha = (modalAlpha - 0.06f).coerceIn(0.76f, 0.90f)
            val pinnedAlpha = if (isDarkTheme) 0.14f else 0.18f

            return FrostThemePalette(
                active = active,
                amoled = isDarkTheme && skin.appearancePreset == AppearancePreset.AMOLED,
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
 * Stage 2 ThemeHookDelegate implementation:
 * - Mounts Layer 0 GlobalWallpaperView behind LaunchActivity's DrawerLayoutContainer
 * - Intercepts Theme.getColor() keys via a precomputed zero-allocation FrostThemePalette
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
    private var currentDarkTheme: Boolean = false

    @Volatile
    private var activePalette: FrostThemePalette? = null

    @Volatile
    private var cachedChatDrawable: GlobalWallpaperChatDrawable? = null

    private var wallpaperViewRef: WeakReference<GlobalWallpaperView>? = null
    private var hostActivityRef: WeakReference<Activity>? = null
    private val settingsWallpapers = ArrayList<WeakReference<GlobalWallpaperView>>()

    override fun showSettingsWallpaper(): Boolean =
        currentSkin.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI && ensurePalette().active

    override fun attachSettingsWallpaper(settingsContainer: ViewGroup) {
        val backdrop = GlobalWallpaperView(settingsContainer.context)
        settingsContainer.addView(
            backdrop, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        settingsWallpapers.add(WeakReference(backdrop))
        syncWallpaperView()
    }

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
        currentSkin = skin
        wallpaperCache.ensureLoaded(skin, currentDarkTheme) { loaded ->
            if (cachedKeys != null) {
                recomputePalette(loaded, triggerNativeRefresh = true)
            }
        }
        if (cachedKeys != null) {
            recomputePalette(wallpaperCache.currentState(), triggerNativeRefresh = triggerNativeRefresh)
        }
    }

    override fun isGlassModeEnabled(): Boolean = ensurePalette().active

    override fun overrideThemeColor(colorKey: Int, originalColor: Int): Int? {
        if (currentDarkTheme && currentSkin.glass.enabled) {
            if (currentSkin.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI) {
                when (colorKey) {
                    Theme.key_windowBackgroundWhiteBlackText, Theme.key_chats_name,
                    Theme.key_chats_nameArchived, Theme.key_actionBarDefaultTitle ->
                        return ContrastGuard.DARK_INK_PRIMARY
                    Theme.key_windowBackgroundWhiteGrayText, Theme.key_windowBackgroundWhiteGrayText2,
                    Theme.key_chats_message, Theme.key_chats_messageArchived,
                    Theme.key_chats_message_threeLines, Theme.key_chats_date, Theme.key_chats_date_bold,
                    Theme.key_actionBarDefaultIcon -> return ContrastGuard.DARK_INK_SECONDARY
                }
            }
            if (currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI) {
                when (colorKey) {
                    Theme.key_chat_messageTextIn, Theme.key_chat_messageTextOut ->
                        return ContrastGuard.DARK_INK_PRIMARY
                    Theme.key_chat_inTimeText, Theme.key_chat_outTimeText ->
                        return ContrastGuard.DARK_INK_SECONDARY
                    Theme.key_chat_inBubble, Theme.key_chat_messagePanelBackground -> return 0xFF17283D.toInt()
                    Theme.key_chat_outBubble -> return 0xFF1B3655.toInt()
                    Theme.key_chat_inBubbleSelected -> return 0xFF223B57.toInt()
                    Theme.key_chat_outBubbleSelected -> return 0xFF28496B.toInt()
                    Theme.key_chat_outBubbleGradient1, Theme.key_chat_outBubbleGradient2,
                    Theme.key_chat_outBubbleGradient3 -> return 0
                }
            }
        }
        return ensurePalette().resolveOverride(colorKey, originalColor)
    }

    override fun attachRootWallpaper(activity: Activity, rootContainer: ViewGroup) {
        val isDark = try {
            Theme.isCurrentThemeDark()
        } catch (_: Throwable) {
            false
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

        wallpaperCache.ensureLoaded(currentSkin, isDark) { loaded ->
            recomputePalette(loaded, triggerNativeRefresh = true)
        }
        recomputePalette(wallpaperCache.currentState(), triggerNativeRefresh = false)
        syncWallpaperView()
    }

    override fun onDayNightChanged(isDark: Boolean) {
        if (currentDarkTheme == isDark && wallpaperCache.currentState().isDarkTheme == isDark && activePalette != null) {
            syncWallpaperView()
            return
        }
        currentDarkTheme = isDark
        wallpaperCache.ensureLoaded(currentSkin, isDark) { loaded ->
            recomputePalette(loaded, triggerNativeRefresh = true)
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

        val state = wallpaperCache.currentState()
        val hasBitmap = state.chatOverrideBitmap != null ||
            state.originalBitmap != null ||
            state.blurredBitmap != null
        val personalChat = currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI
        if (!hasBitmap && !personalChat) return null

        cachedChatDrawable?.let { return it }
        return createChatDrawable().also { cachedChatDrawable = it }
    }

    private fun createChatDrawable(): GlobalWallpaperChatDrawable {
        return GlobalWallpaperChatDrawable(
            bitmapProvider = {
                val latest = wallpaperCache.currentState()
                val latestProfile = ensurePalette().profile
                if (currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI) {
                    latest.chatOverrideBitmap
                } else latest.chatOverrideBitmap ?: when (latestProfile.effectiveTier) {
                    PerformanceTier.TIER_STATIC_BLUR -> latest.blurredBitmap ?: latest.originalBitmap
                    else -> latest.originalBitmap ?: latest.blurredBitmap
                }
            },
            darkDimmingProvider = {
                val profile = ensurePalette().profile
                if (currentDarkTheme && currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI) {
                    maxOf(profile.effectiveDarkDimming, 0.52f)
                } else profile.effectiveDarkDimming
            },
            scrimColorProvider = {
                val p = ensurePalette().profile
                val personalChat = currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI
                val alpha = if (personalChat) {
                    if (currentDarkTheme) maxOf(0.32f, p.effectiveScrimAlpha) else maxOf(0.70f, p.effectiveScrimAlpha)
                } else (p.effectiveScrimAlpha * 0.60f).coerceIn(0f, 0.55f)
                ContrastGuard.withAlpha(p.scrimBaseColor, alpha)
            },
            containChatPortrait = { currentSkin.wallpaper.chatOverrideUri == FrostDefaultWallpaper.PERSONAL_CHAT_URI },
            baseColorProvider = { ensurePalette().profile.surfaceBaseColor }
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
        // Rotate cached Drawable identity so SizeNotifierFrameLayout.getNewDrawable() picks up changes cleanly.
        cachedChatDrawable = if (nextPalette.active) createChatDrawable() else null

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
        val current = wallpaperCache.currentState()
        val profile = ensurePalette().profile
        wallpaperViewRef?.get()?.applyState(currentSkin, current, profile)
        val showSettings = showSettingsWallpaper()
        val iterator = settingsWallpapers.iterator()
        while (iterator.hasNext()) {
            val backdrop = iterator.next().get()
            if (backdrop == null) {
                iterator.remove()
            } else if (showSettings) {
                backdrop.applyState(currentSkin, current, profile)
            } else {
                backdrop.visibility = View.GONE
            }
        }
    }
}
