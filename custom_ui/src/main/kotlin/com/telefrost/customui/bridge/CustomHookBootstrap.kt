package com.telefrost.customui.bridge

import android.app.Application
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.nav.FrostDialogsFilterController
import com.telefrost.customui.nav.FrostNavigationController
import com.telefrost.customui.skin.FrostThemeInterceptor
import com.telefrost.customui.skin.SkinDebugReceiver
import com.telefrost.customui.skin.WallpaperCacheManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.telegram.messenger.CustomHookBridge
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Process-wide bootstrap invoked once from :app_frost's ApplicationLoaderImpl.onCreate().
 * Initializes DataStore persistence, wallpaper cache & frosted theme engine, 4-tab navigation
 * shell + mode presets, Tab 1 dialogs filter, and binds all :custom_ui delegates into
 * :TMessagesProj's CustomHookBridge.
 */
object CustomHookBootstrap {

    private val installed = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var repository: ConfigRepository? = null

    @Volatile
    private var wallpaperCache: WallpaperCacheManager? = null

    @Volatile
    private var themeInterceptor: FrostThemeInterceptor? = null

    @Volatile
    private var navigationController: FrostNavigationController? = null

    @Volatile
    private var dialogsFilterController: FrostDialogsFilterController? = null

    private val _skinConfig = MutableStateFlow(SkinConfig())
    val skinConfig: StateFlow<SkinConfig> = _skinConfig.asStateFlow()

    private val _translationConfig = MutableStateFlow(TranslationConfig())
    val translationConfig: StateFlow<TranslationConfig> = _translationConfig.asStateFlow()

    @JvmStatic
    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) {
            return
        }

        val repo = ConfigRepository.create(application)
        repository = repo

        val cache = WallpaperCacheManager(application.applicationContext)
        wallpaperCache = cache

        val interceptor = FrostThemeInterceptor(cache)
        themeInterceptor = interceptor

        val navController = FrostNavigationController(repo, cache, scope)
        navigationController = navController

        val filterController = FrostDialogsFilterController { _skinConfig.value.appMode }
        dialogsFilterController = filterController

        var firstSkinEmission = true
        scope.launch {
            repo.skinConfigFlow.collect { config ->
                _skinConfig.value = config
                interceptor.onSkinConfigUpdated(
                    skin = config,
                    triggerNativeRefresh = !firstSkinEmission
                )
                navController.onSkinConfigUpdated(config)
                firstSkinEmission = false
            }
        }
        scope.launch {
            repo.translationConfigFlow.collect { config ->
                _translationConfig.value = config
            }
        }

        val appLifecycleDelegate = object : CustomHookBridge.AppLifecycleDelegate {
            override fun onAppCreated(app: Application) {
                SkinDebugReceiver.registerIfDebug(app.applicationContext, repo, scope)
            }

            override fun isInitialized(): Boolean = installed.get()
        }

        // Stage 3 activates NavigationShellDelegate and DialogsFilterDelegate alongside Stage 1/2 delegates.
        CustomHookBridge.register(
            appLifecycleDelegate,
            interceptor,
            navController,
            filterController,
            null,
            null
        )
        CustomHookBridge.getAppLifecycle().onAppCreated(application)
    }

    @JvmStatic
    fun isInstalled(): Boolean = installed.get()

    fun requireRepository(): ConfigRepository {
        return checkNotNull(repository) {
            "CustomHookBootstrap.install(application) must be called before accessing ConfigRepository."
        }
    }

    fun getWallpaperCache(): WallpaperCacheManager? = wallpaperCache

    fun getThemeInterceptor(): FrostThemeInterceptor? = themeInterceptor

    fun getNavigationController(): FrostNavigationController? = navigationController

    fun getDialogsFilterController(): FrostDialogsFilterController? = dialogsFilterController

    fun currentSkinConfig(): SkinConfig = _skinConfig.value

    fun currentTranslationConfig(): TranslationConfig = _translationConfig.value
}
