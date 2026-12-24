package com.telefrost.customui.translate

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import com.telefrost.customui.config.TranslationConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.telegram.messenger.BotInlineKeyboard
import org.telegram.messenger.CustomHookBridge
import org.telegram.messenger.LocaleController
import org.telegram.messenger.MessagesController
import org.telegram.ui.ActionBar.Theme
import org.telegram.ui.ChatActivity
import org.telegram.ui.Components.ChatActivityEnterView
import org.telegram.ui.LaunchActivity
import java.lang.ref.WeakReference

/**
 * Concrete implementation of BOTH [CustomHookBridge.TranslationHookDelegate] and
 * [CustomHookBridge.BotUiHookDelegate] powering Stage 4:
 * - First-launch Simplified Chinese langpack activation via LocaleController
 * - Multi-engine translation pipeline for TranslateController & TranslateAlert2
 * - Chat composer bidirectional "译" quick button (Chinese <-> target language + one-tap undo)
 * - Bot Inline Keyboard in-place Chinese replacement + clickable FrostBotMirrorSheet
 * - Layer 3 floating "译" bilingual overlay for unlocalized official pages
 */
class FrostTranslationController(
    private val manager: TranslationManager,
    private val scope: CoroutineScope
) : CustomHookBridge.TranslationHookDelegate, CustomHookBridge.BotUiHookDelegate {

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var currentConfig: TranslationConfig = TranslationConfig()

    @Volatile
    private var currentStackSize: Int = 1

    @Volatile
    private var currentTopClassName: String? = null

    private val activeFrostPages = java.util.Collections.newSetFromMap(java.util.WeakHashMap<Any, Boolean>())

    fun onFrostCustomPageResumed(page: Any) {
        activeFrostPages.add(page)
        mainHandler.post { updateFallbackOverlayVisibility() }
    }

    fun onFrostCustomPagePaused(page: Any) {
        activeFrostPages.remove(page)
        mainHandler.post { updateFallbackOverlayVisibility() }
    }

    private var launchActivityRef: WeakReference<Activity>? = null
    private var fallbackOverlayRef: WeakReference<FrostUiFallbackOverlay>? = null

    private val chatBadges = HashMap<Int, WeakReference<View>>()

    fun onConfigUpdated(config: TranslationConfig) {
        currentConfig = config
        mainHandler.post {
            updateFallbackOverlayVisibility()
        }
    }

    fun getManager(): TranslationManager = manager

    // --- TranslationHookDelegate ---

    override fun resolveInitialLocale(): String = currentConfig.defaultUiLocale

    override fun isCustomTranslationEnabled(): Boolean = com.telefrost.customui.settings.HardcorePreferences.enabled("quick_translation")

    override fun shouldUnlockAutoTranslate(): Boolean = isCustomTranslationEnabled()

    override fun shouldForceShowManualTranslate(): Boolean = isCustomTranslationEnabled()

    override fun resolveMessageTranslationTarget(): String? = currentConfig.targetLanguage
        .takeIf { isCustomTranslationEnabled() }
        ?.let(LanguageHeuristics::normalizeTargetLanguage)

    override fun shouldKeepOriginalText(): Boolean = currentConfig.keepOriginalText

    override fun convertScriptIfNeeded(text: CharSequence?): CharSequence? {
        if (text == null || !currentConfig.enableOpenCC) return text
        return OpenCcConverter.toSimplified(text.toString())
    }

    override fun onRemoteLanguagesLoaded(currentAccount: Int) {
        val desired = currentConfig.defaultUiLocale
        if (!desired.startsWith("zh", ignoreCase = true)) return

        mainHandler.post {
            runCatching {
                val prefs = MessagesController.getGlobalMainSettings()
                if (prefs.getString("language", null) != null) {
                    return@runCatching // Respect user's explicit language selection
                }
                val lc = LocaleController.getInstance()
                val currentCode = lc.getCurrentLocaleInfo()?.shortName.orEmpty()
                if (currentCode.startsWith("zh", ignoreCase = true)) {
                    return@runCatching // Already Chinese
                }

                val candidates = ArrayList<LocaleController.LocaleInfo>().apply {
                    addAll(lc.remoteLanguages)
                    addAll(lc.languages)
                }
                val zhTarget = candidates.firstOrNull {
                    val key = it.shortName.orEmpty().lowercase()
                    key == "zh-hans-raw" || key == "zh-hans-beta" || key == "zh-hans" || key == "zh_cn"
                } ?: candidates.firstOrNull {
                    it.shortName.orEmpty().lowercase().startsWith("zh")
                }

                if (zhTarget != null) {
                    lc.applyLanguage(zhTarget, true, false, currentAccount)
                }
            }
        }
    }

    override fun translateTextAsync(
        currentAccount: Int,
        sourceText: String,
        targetLang: String?,
        formatBilingual: Boolean,
        callback: CustomHookBridge.TranslationResultCallback
    ) {
        val cfg = currentConfig
        scope.launch {
            val result = manager.translate(
                sourceText = sourceText,
                config = cfg,
                targetLangOverride = targetLang?.takeIf { it.isNotBlank() } ?: cfg.targetLanguage,
                account = currentAccount
            )
            withContext(Dispatchers.Main) {
                result.fold(
                    onSuccess = { outcome ->
                        val finalText = if (formatBilingual) {
                            LanguageHeuristics.formatBilingual(sourceText, outcome.translatedText, cfg.keepOriginalText)
                        } else {
                            outcome.translatedText
                        }
                        callback.onSuccess(finalText)
                    },
                    onFailure = { err ->
                        callback.onError(err.message ?: "翻译失败")
                    }
                )
            }
        }
    }

    // --- BotUiHookDelegate ---

    override fun getTranslatedButtonText(
        currentAccount: Int,
        dialogId: Long,
        messageId: Int,
        row: Int,
        col: Int,
        originalText: CharSequence?
    ): CharSequence? {
        if (!currentConfig.showInlineTranslateButton) return null
        return manager.getBotButtonTranslation(dialogId, messageId, row, col, originalText)
    }

    override fun isInlineTranslateButtonEnabled(): Boolean = isCustomTranslationEnabled() && currentConfig.showInlineTranslateButton

    override fun isUiFallbackTranslateButtonEnabled(): Boolean = isCustomTranslationEnabled() && currentConfig.showUiFallbackTranslateButton

    override fun attachChatTranslateUi(
        activity: Activity,
        chatActivity: Any,
        contentView: ViewGroup,
        enterView: View?
    ) {
        val chat = chatActivity as? ChatActivity ?: return
        val composer = (enterView as? ChatActivityEnterView) ?: chat.getChatActivityEnterView() ?: return
        val editField = composer.editField ?: return

        val density = activity.resources.displayMetrics.density
        fun dp(v: Float): Float = v * density
        fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()

        var originalBeforeTranslate: String? = null
        var translatedSnapshot: String? = null
        var busy = false

        val badge = TextView(activity).apply {
            text = "译"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            typeface = Typeface.DEFAULT_BOLD
            elevation = dp(6f)
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }

        fun styleBadge(isUndo: Boolean) {
            val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
            badge.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(
                    when {
                        isUndo -> Color.parseColor("#E62563EB")
                        isDark -> Color.parseColor("#E6162A42")
                        else -> Color.parseColor("#F2FFFFFF")
                    }
                )
                setStroke(dpInt(1.2f), if (isDark) Color.parseColor("#667DD3FC") else Color.parseColor("#442563EB"))
            }
            badge.setTextColor(
                when {
                    isUndo -> Color.WHITE
                    isDark -> Color.parseColor("#BAE6FD")
                    else -> Color.parseColor("#1D4ED8")
                }
            )
            badge.text = if (busy) "…" else if (isUndo) "原" else "译"
        }
        styleBadge(isUndo = false)

        badge.setOnClickListener {
            if (busy) return@setOnClickListener
            val currentText = editField.text?.toString().orEmpty()
            if (currentText.isBlank()) return@setOnClickListener

            // Second tap restores original pre-translation text cleanly
            if (originalBeforeTranslate != null && currentText == translatedSnapshot) {
                val restore = originalBeforeTranslate!!
                originalBeforeTranslate = null
                translatedSnapshot = null
                editField.setText(restore)
                editField.setSelection(restore.length)
                styleBadge(isUndo = false)
                return@setOnClickListener
            }

            val cfg = currentConfig
            val targetLang = LanguageHeuristics.resolveInputBidirectionalTarget(
                inputText = currentText,
                configuredInputTarget = cfg.inputTranslateTarget,
                targetUiLanguage = cfg.targetLanguage
            )
            busy = true
            styleBadge(isUndo = false)

            scope.launch {
                val res = manager.translate(
                    sourceText = currentText,
                    config = cfg,
                    targetLangOverride = targetLang,
                    account = chat.getCurrentAccount()
                )
                withContext(Dispatchers.Main) {
                    busy = false
                    res.fold(
                        onSuccess = { outcome ->
                            originalBeforeTranslate = currentText
                            translatedSnapshot = outcome.translatedText
                            editField.setText(outcome.translatedText)
                            editField.setSelection(outcome.translatedText.length)
                            styleBadge(isUndo = true)
                        },
                        onFailure = { err ->
                            styleBadge(isUndo = false)
                            Toast.makeText(activity, "输入翻译失败：${err.message ?: "网络异常"}", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        editField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString().orEmpty()
                if (text != translatedSnapshot) {
                    originalBeforeTranslate = null
                    translatedSnapshot = null
                }
                val shouldShow = currentConfig.showInlineTranslateButton && text.trim().isNotEmpty()
                badge.visibility = if (shouldShow) View.VISIBLE else View.GONE
                if (shouldShow) {
                    styleBadge(isUndo = originalBeforeTranslate != null && text == translatedSnapshot)
                }
            }
        })

        val lp = FrameLayout.LayoutParams(dpInt(38f), dpInt(38f), Gravity.BOTTOM or Gravity.END).apply {
            marginEnd = dpInt(16f)
            bottomMargin = dpInt(72f)
        }
        contentView.addView(badge, lp)
        chatBadges[System.identityHashCode(chatActivity)] = WeakReference(badge)
    }

    override fun onChatDestroyed(chatActivity: Any) {
        chatBadges.remove(System.identityHashCode(chatActivity))
    }

    override fun onChatTranslateBotAction(
        activity: Activity,
        chatActivity: Any,
        openMirrorSheet: Boolean
    ) {
        val chat = chatActivity as? ChatActivity ?: return
        val entries = collectBotButtons(chat)
        if (entries.isEmpty()) {
            Toast.makeText(activity, "当前聊天记录中未发现 Bot 内联按钮", Toast.LENGTH_SHORT).show()
            return
        }

        val cfg = currentConfig
        Toast.makeText(activity, "正在翻译 ${entries.size} 个 Bot 按钮...", Toast.LENGTH_SHORT).show()

        scope.launch {
            val textsToTranslate = entries.map { it.originalText }
            val translatedMap = manager.translateBatch(
                items = textsToTranslate,
                config = cfg,
                targetLangOverride = cfg.targetLanguage,
                account = chat.currentAccount
            )

            val enriched = entries.map { entry ->
                val zh = translatedMap[entry.originalText.trim()]
                if (!zh.isNullOrBlank()) {
                    manager.putBotButtonTranslation(
                        dialogId = chat.getDialogId(),
                        messageId = entry.messageObject.id,
                        row = entry.row,
                        col = entry.col,
                        originalText = entry.originalText,
                        translatedText = zh
                    )
                }
                entry.copy(translatedText = zh ?: entry.translatedText)
            }

            withContext(Dispatchers.Main) {
                runCatching { chat.updateVisibleRows() }
                if (openMirrorSheet) {
                    FrostBotMirrorSheet.show(activity, enriched) { selected ->
                        chat.getChatActivityEnterView()?.didPressedBotButton(
                            selected.button,
                            selected.messageObject,
                            selected.messageObject
                        )
                    }
                } else {
                    Toast.makeText(activity, "已完成 ${translatedMap.size} 个 Bot 按钮原地汉化", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun attachUiFallbackOverlay(activity: Activity, rootContainer: ViewGroup) {
        launchActivityRef = WeakReference(activity)
        val existing = fallbackOverlayRef?.get()
        if (existing != null && existing.parent === rootContainer) {
            updateFallbackOverlayVisibility()
            return
        }

        val overlay = FrostUiFallbackOverlay(activity) { onReady ->
            scanAndTranslateActiveScreen(onReady)
        }
        rootContainer.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        fallbackOverlayRef = WeakReference(overlay)
        updateFallbackOverlayVisibility()
    }

    override fun onActiveFragmentChanged(stackSize: Int, topFragmentClassName: String?) {
        currentStackSize = stackSize
        currentTopClassName = topFragmentClassName
        mainHandler.post {
            updateFallbackOverlayVisibility()
        }
    }

    override fun onActivityDestroyed(activity: Activity) {
        if (launchActivityRef?.get() === activity) {
            launchActivityRef = null
            fallbackOverlayRef = null
        }
    }

    override fun handleBackPressed(activity: Activity): Boolean {
        val overlay = fallbackOverlayRef?.get() ?: return false
        if (overlay.isPanelOpen()) {
            overlay.closePanel()
            return true
        }
        return false
    }

    private fun updateFallbackOverlayVisibility() {
        val top = currentTopClassName.orEmpty()
        val simpleName = top.substringAfterLast('.')
        val isFrostCustomPage = activeFrostPages.isNotEmpty() ||
            top.contains("com.telefrost.customui.") ||
            simpleName in FROST_CHINESE_PAGES
        val isSecondaryOfficialPage = currentStackSize >= 2 &&
            !top.endsWith("ChatActivity") &&
            !top.endsWith("MainTabsActivity") &&
            !isFrostCustomPage
        val show = currentConfig.showUiFallbackTranslateButton && isSecondaryOfficialPage
        fallbackOverlayRef?.get()?.setFloatingButtonVisible(show)
    }

    private companion object {
        val FROST_CHINESE_PAGES = setOf(
            "AppearanceSettingsFragment",
            "AdvancedSettingsFragment",
            "FrostDirectoryFragment",
            "FrostDiscoverFragment",
            "FrostMeFragment",
            "FrostSpaceFragment",
            "ComposeHostFragment"
        )
    }

    private fun scanAndTranslateActiveScreen(onReady: (List<BilingualUiLine>, String?) -> Unit) {
        val topFragment = runCatching { LaunchActivity.getLastFragment() }.getOrNull()
        val rootView = topFragment?.getFragmentView()
        if (rootView == null) {
            onReady(emptyList(), "无法获取当前页面内容")
            return
        }

        val cfg = currentConfig
        val found = LinkedHashSet<String>()
        collectForeignTextViews(rootView, cfg.enableOpenCC, found, limit = 40)
        if (found.isEmpty()) {
            onReady(emptyList(), null)
            return
        }

        val items = found.toList()
        scope.launch {
            val map = manager.translateBatch(
                items = items,
                config = cfg,
                targetLangOverride = cfg.targetLanguage,
                account = topFragment.getCurrentAccount()
            )
            val lines = items.mapNotNull { orig ->
                val zh = map[orig]
                if (!zh.isNullOrBlank()) BilingualUiLine(orig, zh) else null
            }
            withContext(Dispatchers.Main) {
                onReady(lines, null)
            }
        }
    }

    private fun collectForeignTextViews(
        view: View,
        enableOpenCC: Boolean,
        out: MutableSet<String>,
        limit: Int
    ) {
        if (out.size >= limit || view.visibility != View.VISIBLE) return
        if (view is TextView) {
            val text = view.text?.toString()?.trim().orEmpty()
            if (text.length in 2..280 && LanguageHeuristics.needsTranslationToChinese(text, enableOpenCC)) {
                out.add(text)
            }
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectForeignTextViews(view.getChildAt(i), enableOpenCC, out, limit)
                if (out.size >= limit) break
            }
        }
    }

    private fun collectBotButtons(chat: ChatActivity): List<BotMirrorButtonEntry> {
        val result = ArrayList<BotMirrorButtonEntry>()
        val snapshot = runCatching { ArrayList(chat.messages) }.getOrDefault(emptyList())
        // Collect from most recent messages with inline keyboards (up to 4 latest Bot keyboard messages)
        var keyboardMessagesFound = 0
        for (msg in snapshot) {
            val source = msg?.inlineBotButtons ?: continue
            val rows = source.rowsCount
            if (rows <= 0) continue
            keyboardMessagesFound++
            for (row in 0 until rows) {
                val cols = source.getColumnsCount(row)
                for (col in 0 until cols) {
                    val btn = source.getButton(row, col) as? BotInlineKeyboard.ButtonBot ?: continue
                    val rawText = btn.text?.trim().orEmpty()
                    if (rawText.isEmpty()) continue
                    val cached = manager.getBotButtonTranslation(chat.getDialogId(), msg.id, row, col, rawText)
                    result.add(
                        BotMirrorButtonEntry(
                            messageObject = msg,
                            button = btn.button,
                            row = row,
                            col = col,
                            originalText = rawText,
                            translatedText = cached
                        )
                    )
                }
            }
            if (keyboardMessagesFound >= 4) break
        }
        return result
    }
}
