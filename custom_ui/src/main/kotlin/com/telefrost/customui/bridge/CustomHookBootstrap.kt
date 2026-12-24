package com.telefrost.customui.bridge

import android.app.Application
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.DiscoverSearchConfig
import com.telefrost.customui.config.HardcoreModsConfig
import com.telefrost.customui.config.IntelFeedConfig
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationConfig
import com.telefrost.customui.mods.FrostHardcoreModsController
import com.telefrost.customui.mods.SqliteRecalledMessageStore
import com.telefrost.customui.nav.FrostDialogsFilterController
import com.telefrost.customui.nav.FrostNavigationController
import com.telefrost.customui.skin.AppearancePresetPolicy
import com.telefrost.customui.skin.FrostDefaultWallpaper
import com.telefrost.customui.skin.FrostThemeInterceptor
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

    @Volatile
    private var hardcoreModsController: FrostHardcoreModsController? = null

    private val _skinConfig = MutableStateFlow(SkinConfig())
    val skinConfig: StateFlow<SkinConfig> = _skinConfig.asStateFlow()

    private val _translationConfig = MutableStateFlow(TranslationConfig())
    val translationConfig: StateFlow<TranslationConfig> = _translationConfig.asStateFlow()

    private val _hardcoreModsConfig = MutableStateFlow(HardcoreModsConfig())
    val hardcoreModsConfig: StateFlow<HardcoreModsConfig> = _hardcoreModsConfig.asStateFlow()

    private val _intelFeedConfig = MutableStateFlow(IntelFeedConfig())
    val intelFeedConfig: StateFlow<IntelFeedConfig> = _intelFeedConfig.asStateFlow()

    private val _discoverSearchConfig = MutableStateFlow(DiscoverSearchConfig())
    val discoverSearchConfig: StateFlow<DiscoverSearchConfig> = _discoverSearchConfig.asStateFlow()

    private val _pendingDiscoverQuery = MutableStateFlow<String?>(null)
    val pendingDiscoverQuery: StateFlow<String?> = _pendingDiscoverQuery.asStateFlow()

    fun dispatchDiscoverSearch(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        _pendingDiscoverQuery.value = clean
        navigationController?.switchToTab(com.telefrost.customui.nav.FrostTab.DISCOVER.index)
    }

    fun consumePendingDiscoverQuery(): String? {
        val q = _pendingDiscoverQuery.value
        _pendingDiscoverQuery.value = null
        return q
    }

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

        val filterController = FrostDialogsFilterController()
        dialogsFilterController = filterController

        val translationCache = SqliteTranslationCacheStore(application.applicationContext)
        val translationManager = TranslationManager(translationCache)
        val transController = FrostTranslationController(translationManager, scope)
        translationController = transController

        val recalledStore = SqliteRecalledMessageStore(application.applicationContext, scope)
        val modsController = FrostHardcoreModsController(recalledStore)
        hardcoreModsController = modsController

        scope.launch {
            if (FrostDefaultWallpaper.hasBundledPortraitWallpapers(application.applicationContext)) {
                val applied = repo.ensureBundledPortraitPresetApplied { cur ->
                    AppearancePresetPolicy.applyPreset(cur, AppearancePreset.CUSTOM_DARK_PORTRAIT)
                }
                if (applied) {
                    interceptor.requestDayNightTheme(wantDark = true)
                }
            }
            repo.skinConfigFlow.collect { config ->
                _skinConfig.value = config
                interceptor.onSkinConfigUpdated(
                    skin = config,
                    triggerNativeRefresh = true
                )
                navController.onSkinConfigUpdated(config)
            }
        }
        scope.launch {
            repo.translationConfigFlow.collect { config ->
                _translationConfig.value = config
                transController.onConfigUpdated(config)
            }
        }
        scope.launch {
            repo.hardcoreModsConfigFlow.collect { config ->
                _hardcoreModsConfig.value = config
                modsController.onConfigUpdated(config)
            }
        }
        scope.launch {
            repo.intelFeedConfigFlow.collect { config ->
                _intelFeedConfig.value = config
            }
        }
        scope.launch {
            repo.discoverSearchConfigFlow.collect { config ->
                _discoverSearchConfig.value = config
                filterController.updateManagedSearchBots(
                    hideEnabled = config.hideManagedBotsFromTab1,
                    dialogIds = config.managedBotUserIds(),
                    usernamesLower = config.managedBotUsernamesLower()
                )
            }
        }

        val appLifecycleDelegate = object : CustomHookBridge.AppLifecycleDelegate {
            override fun onAppCreated(app: Application) = Unit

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
        CustomHookBridge.setHardcoreMods(modsController)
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

    fun getHardcoreModsController(): FrostHardcoreModsController? = hardcoreModsController

    fun currentSkinConfig(): SkinConfig = _skinConfig.value

    fun currentTranslationConfig(): TranslationConfig = _translationConfig.value

    fun currentHardcoreModsConfig(): HardcoreModsConfig = _hardcoreModsConfig.value

    fun currentIntelFeedConfig(): IntelFeedConfig = _intelFeedConfig.value

    fun currentDiscoverSearchConfig(): DiscoverSearchConfig = _discoverSearchConfig.value
}
