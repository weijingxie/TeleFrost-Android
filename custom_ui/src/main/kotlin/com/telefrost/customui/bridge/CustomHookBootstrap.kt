package com.telefrost.customui.bridge

import android.app.Application
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.nav.FrostDialogsFilterController
import com.telefrost.customui.nav.FrostNavigationController
import com.telefrost.customui.settings.HardcorePreferences
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostThemeInterceptor
import com.telefrost.customui.skin.SkinDebugReceiver
import com.telefrost.customui.skin.WallpaperCacheManager
import com.telefrost.customui.translate.FrostTranslationController
import com.telefrost.customui.translate.SqliteTranslationCacheStore
import com.telefrost.customui.translate.TranslationManager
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

    @Volatile
    private var translationController: FrostTranslationController? = null

    private val _skinConfig = MutableStateFlow(SkinConfig())
    val skinConfig: StateFlow<SkinConfig> = _skinConfig.asStateFlow()

    private val _translationConfig = MutableStateFlow(TranslationConfig())
    val translationConfig: StateFlow<TranslationConfig> = _translationConfig.asStateFlow()

    @JvmStatic
    fun install(application: Application) {
        if (!installed.compareAndSet(false, true)) {
            return
        }

        CustomHookBridge.setHardcoreSettings(HardcorePreferences)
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

        val translationCache = SqliteTranslationCacheStore(application.applicationContext)
        val translationManager = TranslationManager(translationCache)
        val transController = FrostTranslationController(translationManager, scope)
        translationController = transController

        var firstSkinEmission = true
        scope.launch {
            if (FrostDefaultWallpaper.hasPersonalWallpapers(application)) {
                repo.updateSkinConfig { current ->
                    when {
                        !current.personalWallpapersApplied -> {
                            val dark = AppearancePreset.FROST_DARK.applyTo(current)
                            dark.copy(
                                personalWallpapersApplied = true,
                                frostUiV2Applied = true,
                                wallpaper = dark.wallpaper.copy(
                                    globalUri = FrostDefaultWallpaper.PERSONAL_GLOBAL_URI,
                                    chatOverrideUri = FrostDefaultWallpaper.PERSONAL_CHAT_URI,
                                    darkModeDimming = 0.42f,
                                    scrimAlpha = 0.30f
                                ),
                                glass = dark.glass.copy(
                                    surfaceAlpha = 0.56f,
                                    cardBlurRadiusDp = 12,
                                    borderHighlightAlpha = 0.30f,
                                    cornerRadiusDp = 20
                                ),
                                accent = dark.accent.copy(
                                    useDynamicMaterialYou = false,
                                    primaryHex = "#38BDF8"
                                )
                            )
                        }
                        !current.frostUiV2Applied -> {
                            current.copy(
                                frostUiV2Applied = true,
                                accent = current.accent.copy(
                                    useDynamicMaterialYou = false,
                                    primaryHex = if (current.accent.primaryHex == "#4A90E2") "#38BDF8" else current.accent.primaryHex
                                ),
                                glass = current.glass.copy(
                                    surfaceAlpha = current.glass.surfaceAlpha.coerceAtMost(0.58f),
                                    borderHighlightAlpha = maxOf(current.glass.borderHighlightAlpha, 0.28f),
                                    cornerRadiusDp = if (current.glass.cornerRadiusDp <= 18) 20 else current.glass.cornerRadiusDp
                                )
                            )
                        }
                        else -> current
                    }
                }
            } else {
                repo.updateSkinConfig { current ->
                    if (current.frostUiV2Applied) current
                    else current.copy(
                        frostUiV2Applied = true,
                        accent = current.accent.copy(
                            useDynamicMaterialYou = false,
                            primaryHex = if (current.accent.primaryHex == "#4A90E2") "#38BDF8" else current.accent.primaryHex
                        )
                    )
                }
            }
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
                transController.onConfigUpdated(config)
            }
        }

        val appLifecycleDelegate = object : CustomHookBridge.AppLifecycleDelegate {
            override fun onAppCreated(app: Application) {
                SkinDebugReceiver.registerIfDebug(app.applicationContext, repo, scope)
            }

            override fun isInitialized(): Boolean = installed.get()
        }

        // Stage 4 activates TranslationHookDelegate and BotUiHookDelegate alongside Stages 1-3.
        CustomHookBridge.register(
            appLifecycleDelegate,
            interceptor,
            navController,
            filterController,
            transController,
            transController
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

    fun getTranslationController(): FrostTranslationController? = translationController

    fun currentSkinConfig(): SkinConfig = _skinConfig.value

    fun currentTranslationConfig(): TranslationConfig = _translationConfig.value
}
