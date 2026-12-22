package com.telefrost.customui.bridge

import android.app.Application
import com.telefrost.customui.config.ConfigRepository
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.config.TranslationConfig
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
 * Initializes DataStore persistence, maintains non-blocking in-memory config snapshots for
 * UI-thread hooks, and binds :custom_ui delegates into :TMessagesProj's CustomHookBridge.
 */
object CustomHookBootstrap {

    private val installed = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var repository: ConfigRepository? = null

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

        scope.launch {
            repo.skinConfigFlow.collect { config ->
                _skinConfig.value = config
            }
        }
        scope.launch {
            repo.translationConfigFlow.collect { config ->
                _translationConfig.value = config
            }
        }

        val appLifecycleDelegate = object : CustomHookBridge.AppLifecycleDelegate {
            override fun onAppCreated(app: Application) {
                // Reserved for post-super.onCreate hooks in later stages.
            }

            override fun isInitialized(): Boolean = installed.get()
        }

        // Stage 1 wires app lifecycle; Stages 2-4 attach theme, navigation, filter, translation & bot UI delegates.
        CustomHookBridge.register(
            appLifecycleDelegate,
            null,
            null,
            null,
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

    fun currentSkinConfig(): SkinConfig = _skinConfig.value

    fun currentTranslationConfig(): TranslationConfig = _translationConfig.value
}
