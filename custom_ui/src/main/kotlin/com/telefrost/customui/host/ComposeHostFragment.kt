package com.telefrost.customui.host

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.telefrost.customui.bridge.CustomHookBootstrap
import com.telefrost.customui.theme.FrostComposeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.telegram.messenger.CustomHookBridge
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.ActionBar.EdgeToEdgeSupportMode
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.MainTabsActivity

/**
 * Bridges Telegram's non-AndroidX BaseFragment (hosted inside plain Activity LaunchActivity
 * or MainTabsActivity's ViewPager) to Jetpack Compose by providing ViewTree LifecycleOwner,
 * ViewModelStoreOwner, SavedStateRegistryOwner, edge-to-edge support, and tab scroll/refresh hooks.
 */
abstract class ComposeHostFragment @JvmOverloads constructor(
    args: Bundle? = null
) : BaseFragment(args),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner,
    MainTabsActivity.TabFragmentDelegate {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val fragmentViewModelStore = ViewModelStore()
    private var lifecycleCreated = false
    private var lifecycleDestroyed = false
    private var activeComposeView: ComposeView? = null

    protected var isTelegramDarkTheme: Boolean by mutableStateOf(resolveTelegramDark())
        private set

    private val _scrollToTopTick = MutableStateFlow(0)
    protected val scrollToTopTick: StateFlow<Int> = _scrollToTopTick.asStateFlow()

    private val _tabAppearTick = MutableStateFlow(0)
    protected val tabAppearTick: StateFlow<Int> = _tabAppearTick.asStateFlow()

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = fragmentViewModelStore

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    protected open fun shouldShowNativeActionBar(): Boolean = false

    @Composable
    protected abstract fun Content()

    override fun isSupportEdgeToEdge(): Boolean = true

    override fun getEdgeToEdgeSupportMode(): EdgeToEdgeSupportMode = EdgeToEdgeSupportMode.FULL

    override fun isLightStatusBar(): Boolean = !resolveTelegramDark()

    override fun canParentTabsSlide(ev: MotionEvent?, forward: Boolean): Boolean {
        return CustomHookBridge.getNavigationShell().canSwipeTabs()
    }

    override fun onParentScrollToTop() {
        _scrollToTopTick.value = _scrollToTopTick.value + 1
    }

    override fun onParentTabAppear() {
        isTelegramDarkTheme = resolveTelegramDark()
        _tabAppearTick.value = _tabAppearTick.value + 1
    }

    override fun onThemeColorsChanged() {
        super.onThemeColorsChanged()
        isTelegramDarkTheme = resolveTelegramDark()
    }

    override fun onFragmentCreate(): Boolean {
        hasOwnBackground = true
        ensureLifecycleCreated()
        return super.onFragmentCreate()
    }

    override fun createView(context: Context): View {
        hasOwnBackground = true
        isTelegramDarkTheme = resolveTelegramDark()
        ensureLifecycleCreated()

        if (!shouldShowNativeActionBar()) {
            actionBar?.setAddToContainer(false)
        }

        val root = FrameLayout(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(Color.TRANSPARENT)
            setViewTreeLifecycleOwner(this@ComposeHostFragment)
            setViewTreeViewModelStoreOwner(this@ComposeHostFragment)
            setViewTreeSavedStateRegistryOwner(this@ComposeHostFragment)
        }

        val composeView = ComposeView(context).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                FrostComposeTheme(darkTheme = isTelegramDarkTheme) {
                    // Explicit receiver required: unqualified Content() inside ComposeView.apply resolves to ComposeView.Content() and loops infinitely.
                    this@ComposeHostFragment.Content()
                }
            }
        }
        activeComposeView = composeView

        root.addView(composeView)
        fragmentView = root
        return root
    }

    override fun clearViews() {
        activeComposeView?.disposeComposition()
        activeComposeView = null
        super.clearViews()
    }

    override fun onResume() {
        super.onResume()
        isTelegramDarkTheme = resolveTelegramDark()
        _tabAppearTick.value = _tabAppearTick.value + 1
        ensureLifecycleCreated()
        if (lifecycleDestroyed) return
        when (lifecycleRegistry.currentState) {
            Lifecycle.State.CREATED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            Lifecycle.State.STARTED -> {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
            }
            else -> Unit
        }
        if (shouldSuppressTranslateOverlay()) {
            CustomHookBootstrap.getTranslationController()?.onFrostCustomPageResumed(this)
        }
    }

    protected open fun shouldSuppressTranslateOverlay(): Boolean = false

    override fun onPause() {
        CustomHookBootstrap.getTranslationController()?.onFrostCustomPagePaused(this)
        if (!lifecycleDestroyed) {
            when (lifecycleRegistry.currentState) {
                Lifecycle.State.RESUMED -> {
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                }
                Lifecycle.State.STARTED -> {
                    lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                }
                else -> Unit
            }
        }
        super.onPause()
    }

    override fun onFragmentDestroy() {
        CustomHookBootstrap.getTranslationController()?.onFrostCustomPagePaused(this)
        activeComposeView?.disposeComposition()
        activeComposeView = null
        if (!lifecycleDestroyed) {
            lifecycleDestroyed = true
            if (lifecycleCreated && lifecycleRegistry.currentState.isAtLeast(Lifecycle.State.CREATED)) {
                lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            fragmentViewModelStore.clear()
        }
        super.onFragmentDestroy()
    }

    private fun ensureLifecycleCreated() {
        if (lifecycleCreated || lifecycleDestroyed) return
        lifecycleCreated = true
        savedStateRegistryController.performAttach()
        savedStateRegistryController.performRestore(arguments)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    private fun resolveTelegramDark(): Boolean {
        return runCatching { Theme.isCurrentThemeDark() }.getOrDefault(false)
    }
}
