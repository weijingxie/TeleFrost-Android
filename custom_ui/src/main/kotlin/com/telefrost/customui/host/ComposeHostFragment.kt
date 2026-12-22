package com.telefrost.customui.host

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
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
import com.telefrost.customui.theme.FrostComposeTheme
import org.telegram.ui.ActionBar.BaseFragment

/**
 * Bridges Telegram's non-AndroidX BaseFragment (hosted inside plain Activity LaunchActivity)
 * to Jetpack Compose by providing ViewTree LifecycleOwner, ViewModelStoreOwner, and
 * SavedStateRegistryOwner.
 */
abstract class ComposeHostFragment @JvmOverloads constructor(
    args: Bundle? = null
) : BaseFragment(args), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    private val fragmentViewModelStore = ViewModelStore()
    private var lifecycleCreated = false
    private var lifecycleDestroyed = false

    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    override val viewModelStore: ViewModelStore
        get() = fragmentViewModelStore

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    /**
     * Override to return true only if a screen explicitly wants Telegram's legacy ActionBar.
     */
    protected open fun shouldShowNativeActionBar(): Boolean = false

    @Composable
    protected abstract fun Content()

    override fun onFragmentCreate(): Boolean {
        hasOwnBackground = true
        ensureLifecycleCreated()
        return super.onFragmentCreate()
    }

    override fun createView(context: Context): View {
        hasOwnBackground = true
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
                FrostComposeTheme {
                    Content()
                }
            }
        }

        root.addView(composeView)
        fragmentView = root
        return root
    }

    override fun onResume() {
        super.onResume()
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
    }

    override fun onPause() {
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
}
