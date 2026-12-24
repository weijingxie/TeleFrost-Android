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
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.settings.FrostAppearanceFragment
import com.telefrost.customui.settings.FrostHardcoreModsFragment
import com.telefrost.customui.skin.WallpaperCacheManager
import com.telefrost.customui.tabs.FrostDirectoryDiscoverFragment
import com.telefrost.customui.tabs.FrostIntelFeedFragment
import kotlinx.coroutines.CoroutineScope
import org.telegram.messenger.CustomHookBridge
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.Components.ViewPagerFixed
import org.telegram.ui.LaunchActivity
import org.telegram.ui.MainTabsActivity
import org.telegram.ui.SettingsActivity
import java.lang.ref.WeakReference

/**
 * Concrete [CustomHookBridge.NavigationShellDelegate] coordinating TeleFrost v2's
 * physical-isolation 4-Tab shell:
 * - Tab 0 (消息): Official DialogsActivity + Tab 1 6-category capsule bar & cloud folders
 * - Tab 1 (情报流): FrostIntelFeedFragment (channel feed + personal cloud & toolbox drawer)
 * - Tab 2 (发现): FrostDirectoryDiscoverFragment (native search-bot engine + categorized directory)
 * - Tab 3 (设置): Official native SettingsActivity (with only 2 native-styled secondary entries)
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
    private var nativeTabsWrapperRef: WeakReference<View>? = null
    private var nativeFadeViewRef: WeakReference<View>? = null
    private var viewPagerRef: WeakReference<ViewPagerFixed>? = null

    fun onSkinConfigUpdated(skin: SkinConfig) {
        currentSkin = skin
        mainHandler.post {
            val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
            nativeTabsWrapperRef?.get()?.let { wrapper ->
                wrapper.isClickable = false
                wrapper.visibility = View.INVISIBLE
            }
            nativeFadeViewRef?.get()?.visibility = View.VISIBLE
            dockViewRef?.get()?.applyState(skin, isDark)
            CustomHookBootstrap.getDialogsFilterController()?.refreshAllThemes()
        }
    }

    override fun isCustomShellEnabled(): Boolean = true

    override fun shouldShowBottomDock(): Boolean = true

    override fun shouldAllowNativeDrawer(): Boolean = false

    override fun getInitialTabIndex(): Int = FrostTab.CHATS.index

    override fun getChatsTabPosition(defaultPosition: Int): Int = FrostTab.CHATS.index

    override fun canSwipeTabs(): Boolean = true

    override fun createTabFragment(position: Int, currentAccount: Int): Any? {
        return when (position) {
            FrostTab.CHATS.index -> null // Let MainTabsActivity instantiate official DialogsActivity
            FrostTab.INTEL.index -> FrostIntelFeedFragment()
            FrostTab.DISCOVER.index -> FrostDirectoryDiscoverFragment()
            FrostTab.SETTINGS.index -> {
                val args = Bundle().apply { putBoolean("hasMainTabs", true) }
                SettingsActivity(args)
            }
            else -> null
        }
    }

    override fun attachBottomShell(activity: Activity, rootContainer: ViewGroup) {
        launchActivityRef = WeakReference(activity)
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

        nativeTabsWrapper.isClickable = false
        nativeTabsWrapper.visibility = View.INVISIBLE
        nativeFadeView?.visibility = View.VISIBLE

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
                if (index == FrostTab.SETTINGS.index || index == FrostTab.CHATS.index) {
                    mainTabsRef?.get()?.openAccountSelector(anchor)
                }
            }
        )

        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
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
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        dockViewRef?.get()?.refreshTheme(isDark)
        CustomHookBootstrap.getDialogsFilterController()?.refreshAllThemes()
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
        }
    }

    override fun handleBackPressed(activity: Activity): Boolean = false

    override fun openAccountSwitcher(anchor: View) {
        mainHandler.post {
            mainTabsRef?.get()?.openAccountSelector(anchor)
        }
    }

    fun switchToTab(targetIndex: Int) {
        mainHandler.post {
            val safe = targetIndex.coerceIn(0, FrostTab.COUNT - 1)
            val p = viewPagerRef?.get()
            if (p != null && !p.isManualScrolling && !p.isTouch) {
                p.scrollToPosition(safe)
            }
        }
    }

    override fun openAppearanceStudio(activity: Activity) {
        mainHandler.post {
            presentOnLaunchActivity(activity, FrostAppearanceFragment())
        }
    }

    override fun openHardcoreMods(activity: Activity) {
        mainHandler.post {
            presentOnLaunchActivity(activity, FrostHardcoreModsFragment())
        }
    }

    override fun openModeAndThemeStudio(activity: Activity) {
        openAppearanceStudio(activity)
    }

    private fun presentOnLaunchActivity(activity: Activity, fragment: BaseFragment) {
        val launch = (activity as? LaunchActivity) ?: (launchActivityRef?.get() as? LaunchActivity) ?: LaunchActivity.instance
        launch?.presentFragment(fragment)
    }
}
