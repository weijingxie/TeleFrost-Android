package com.telefrost.customui.nav

import android.app.Activity
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.settings.AdvancedSettingsFragment
import com.telefrost.customui.settings.AppearanceSettingsFragment
import com.telefrost.customui.skin.WallpaperCacheManager
import com.telefrost.customui.tabs.FrostDiscoverFragment
import com.telefrost.customui.tabs.FrostMeFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.UserConfig
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.CallLogActivity
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.ViewPagerFixed
import org.telegram.ui.ContactsActivity
import org.telegram.ui.DialogsActivity
import org.telegram.ui.LaunchActivity
import org.telegram.ui.MainTabsActivity
import org.telegram.ui.SettingsActivity
import java.lang.ref.WeakReference

/**
 * Concrete [CustomHookBridge.NavigationShellDelegate] coordinating:
 * - 4-Tab MainTabsActivity hijacking (Chats / Discover / Space / Me)
 * - Custom frosted bottom dock (FLOATING_PILL & CLASSIC_BAR) with auto-hide on MINIMALIST & secondary pages
 * - Restored frosted slide-out left drawer exclusively in MINIMALIST mode
 * - Live reactive synchronization with DataStore SkinConfig (appMode, dockStyle, performanceTier)
 */
class FrostNavigationController(
    private val repository: ConfigRepository,
    private val wallpaperCache: WallpaperCacheManager,
    private val scope: CoroutineScope
) : CustomHookBridge.NavigationShellDelegate {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentSkin: SkinConfig = SkinConfig()

    @Volatile
    private var currentStackSize: Int = 1

    private var launchActivityRef: WeakReference<Activity>? = null
    private var mainTabsRef: WeakReference<MainTabsActivity>? = null
    private var dockViewRef: WeakReference<FrostBottomDockView>? = null
    private var drawerViewRef: WeakReference<FrostMinimalistDrawer>? = null
    private var nativeTabsWrapperRef: WeakReference<View>? = null
    private var nativeFadeViewRef: WeakReference<View>? = null
    private var viewPagerRef: WeakReference<ViewPagerFixed>? = null

    fun onSkinConfigUpdated(skin: SkinConfig) {
        val prevMode = currentSkin.appMode
        currentSkin = skin
        val modeChanged = prevMode != skin.appMode
        val prevFilter = AppModePolicy.resolve(prevMode).filterTab1ChannelsAndBots
        val nextFilter = AppModePolicy.resolve(skin.appMode).filterTab1ChannelsAndBots

        mainHandler.post {
            val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(false)
            val behavior = AppModePolicy.resolve(skin.appMode)

            nativeTabsWrapperRef?.get()?.let { wrapper ->
                wrapper.isClickable = false
                wrapper.visibility = if (behavior.showBottomDock) View.INVISIBLE else View.GONE
            }
            nativeFadeViewRef?.get()?.visibility = if (behavior.showBottomDock) View.VISIBLE else View.GONE
            dockViewRef?.get()?.applyState(skin, isDark)
            updateDrawerAvailability()

            if (modeChanged) {
                val pager = viewPagerRef?.get()
                if (pager != null) {
                    when (skin.appMode) {
                        AppMode.MINIMALIST -> {
                            pager.setPosition(FrostTab.CHATS.index)
                            dockViewRef?.get()?.setSelectedTab(FrostTab.CHATS.index)
                        }
                        AppMode.READER -> {
                            pager.scrollToPosition(FrostTab.DISCOVER.index)
                            dockViewRef?.get()?.setSelectedTab(FrostTab.DISCOVER.index)
                        }
                        AppMode.ALL_IN_ONE -> Unit
                    }
                }
            }

            if (prevFilter != nextFilter) {
                reloadDialogsAcrossAccounts()
            }
        }
    }

    override fun isCustomShellEnabled(): Boolean = true

    override fun createFrostSettingsPage(advanced: Boolean): BaseFragment =
        if (advanced) AdvancedSettingsFragment() else AppearanceSettingsFragment()

    override fun shouldShowBottomDock(): Boolean = AppModePolicy.resolve(currentSkin.appMode).showBottomDock

    override fun shouldAllowNativeDrawer(): Boolean = AppModePolicy.resolve(currentSkin.appMode).allowMinimalistDrawer

    override fun getInitialTabIndex(): Int = AppModePolicy.resolve(currentSkin.appMode).initialTabIndex

    override fun getChatsTabPosition(defaultPosition: Int): Int = FrostTab.CHATS.index

    override fun canSwipeTabs(): Boolean = AppModePolicy.resolve(currentSkin.appMode).allowTabSwipe

    override fun createTabFragment(position: Int, currentAccount: Int): Any? {
        return when (position) {
            FrostTab.CHATS.index -> null // Let MainTabsActivity instantiate native DialogsActivity
            FrostTab.DISCOVER.index -> FrostDiscoverFragment()
            FrostTab.SPACE.index -> ContactsActivity(Bundle().apply {
                putBoolean("hasMainTabs", true)
                putBoolean("needPhonebook", true)
                putBoolean("needFinishFragment", false)
            })
            FrostTab.ME.index -> SettingsActivity(Bundle().apply { putBoolean("hasMainTabs", true) })
            else -> null
        }
    }

    override fun attachBottomShell(activity: Activity, rootContainer: ViewGroup) {
        launchActivityRef = WeakReference(activity)
        val existing = drawerViewRef?.get()
        if (existing != null && existing.parent === rootContainer) {
            updateDrawerAvailability()
            return
        }

        val drawer = FrostMinimalistDrawer(
            context = activity,
            onOpenModeStudio = { openModeAndThemeStudio(activity) },
            onSwitchMode = { mode ->
                scope.launch {
                    repository.updateSkinConfig { it.copy(appMode = mode) }
                }
            },
            onOpenSavedMessages = {
                val account = runCatching { UserConfig.selectedAccount }.getOrDefault(0)
                val args = Bundle().apply {
                    putLong("user_id", UserConfig.getInstance(account).clientUserId)
                }
                presentOnLaunchActivity(activity, ChatActivity(args))
            },
            onOpenContacts = {
                presentOnLaunchActivity(activity, ContactsActivity(null))
            },
            onOpenCalls = {
                presentOnLaunchActivity(activity, CallLogActivity())
            },
            onOpenArchive = {
                val args = Bundle().apply { putInt("folderId", 1) }
                presentOnLaunchActivity(activity, DialogsActivity(args))
            },
            onOpenNativeSettings = {
                presentOnLaunchActivity(activity, SettingsActivity())
            }
        )
        rootContainer.addView(
            drawer,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        drawerViewRef = WeakReference(drawer)
        updateDrawerAvailability()
    }

    override fun attachMainTabsDock(
        activity: Activity,
        mainTabsFragment: Any,
        contentView: ViewGroup,
        nativeTabsWrapper: View,
        nativeFadeView: View?,
        viewPager: View?,
        glassBackground: Drawable?
    ) {
        val mainTabs = mainTabsFragment as? MainTabsActivity
        mainTabsRef = mainTabs?.let { WeakReference(it) }
        nativeTabsWrapperRef = WeakReference(nativeTabsWrapper)
        nativeFadeViewRef = nativeFadeView?.let { WeakReference(it) }
        val pager = viewPager as? ViewPagerFixed
        viewPagerRef = pager?.let { WeakReference(it) }

        // Keep upstream wrapper invisible (non-touchable) when dock is active so ViewPositionWatcher
        // continues feeding live hardware blur bounds into glassBackground, and hide it completely in MINIMALIST.
        val behavior = AppModePolicy.resolve(currentSkin.appMode)
        nativeTabsWrapper.isClickable = false
        nativeTabsWrapper.visibility = if (behavior.showBottomDock) View.INVISIBLE else View.GONE
        nativeFadeView?.visibility = if (behavior.showBottomDock) View.VISIBLE else View.GONE

        val dock = FrostBottomDockView(
            context = activity,
            wallpaperCache = wallpaperCache,
            hardwareGlassBackground = glassBackground,
            onTabSelected = { targetIndex ->
                val p = viewPagerRef?.get()
                if (p != null && !p.isManualScrolling && !p.isTouch) {
                    p.scrollToPosition(targetIndex)
                }
            },
            onTabReselected = {
                val current = mainTabsRef?.get()?.currentVisibleFragment
                if (current is MainTabsActivity.TabFragmentDelegate) {
                    current.onParentScrollToTop()
                }
            },
            onTabLongPressed = { index, anchor ->
                if (index == FrostTab.ME.index) {
                    mainTabsRef?.get()?.openAccountSelector(anchor)
                }
            }
        )

        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(false)
        dock.applyState(currentSkin, isDark)
        val initialPos = pager?.currentPosition ?: getInitialTabIndex()
        dock.setSelectedTab(initialPos, initialPos.toFloat())

        contentView.addView(
            dock,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
            )
        )
        dockViewRef = WeakReference(dock)
    }

    override fun onNavigationStackChanged(stackSize: Int, topFragmentClassName: String?) {
        currentStackSize = stackSize
        mainHandler.post {
            updateDrawerAvailability()
        }
    }

    override fun onMainTabsPositionChanged(position: Int, animatedPosition: Float) {
        dockViewRef?.get()?.setSelectedTab(position, animatedPosition)
    }

    override fun onMainTabsUnreadCountChanged(unreadCount: Int) {
        dockViewRef?.get()?.setUnreadCount(unreadCount)
    }

    override fun onMainTabsVisibilityChanged(visible: Boolean) {
        dockViewRef?.get()?.setDockVisibleByTab(visible)
    }

    override fun onMainTabsThemeUpdated() {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(false)
        dockViewRef?.get()?.refreshTheme(isDark)
        drawerViewRef?.get()?.refreshUserInfoAndTheme()
    }

    override fun onMainTabsDestroyed(mainTabsFragment: Any) {
        if (mainTabsRef?.get() === mainTabsFragment) {
            mainTabsRef = null
            dockViewRef = null
            nativeTabsWrapperRef = null
            nativeFadeViewRef = null
            viewPagerRef = null
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (launchActivityRef?.get() === activity) {
            launchActivityRef = null
            drawerViewRef = null
        }
    }

    override fun handleBackPressed(activity: Activity): Boolean {
        val drawer = drawerViewRef?.get() ?: return false
        if (drawer.isDrawerOpen()) {
            drawer.close(animated = true)
            return true
        }
        return false
    }

    override fun openMinimalistDrawer(activity: Activity) {
        mainHandler.post {
            drawerViewRef?.get()?.open(animated = true)
        }
    }

    override fun openModeAndThemeStudio(activity: Activity) {
        mainHandler.post {
            val behavior = AppModePolicy.resolve(currentSkin.appMode)
            val pager = viewPagerRef?.get()
            if (behavior.showBottomDock && pager != null && currentStackSize <= 1) {
                pager.scrollToPosition(FrostTab.ME.index)
                dockViewRef?.get()?.setSelectedTab(FrostTab.ME.index)
            } else {
                presentOnLaunchActivity(activity, FrostMeFragment.newInstance(standalone = true))
            }
        }
    }

    private fun updateDrawerAvailability() {
        val allow = AppModePolicy.resolve(currentSkin.appMode).allowMinimalistDrawer && currentStackSize <= 1
        drawerViewRef?.get()?.setDrawerEnabled(allow)
    }

    private fun presentOnLaunchActivity(activity: Activity, fragment: BaseFragment) {
        val launch = (activity as? LaunchActivity) ?: (launchActivityRef?.get() as? LaunchActivity) ?: LaunchActivity.instance
        launch?.presentFragment(fragment)
    }

    private fun reloadDialogsAcrossAccounts() {
        for (a in 0 until UserConfig.MAX_ACCOUNT_COUNT) {
            if (UserConfig.getInstance(a).isClientActivated) {
                NotificationCenter.getInstance(a).postNotificationName(NotificationCenter.dialogsNeedReload)
            }
        }
    }
}
