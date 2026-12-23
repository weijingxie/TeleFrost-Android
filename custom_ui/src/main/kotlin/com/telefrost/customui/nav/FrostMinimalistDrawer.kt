package com.telefrost.customui.nav

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.telefrost.customui.config.AppMode
import com.telefrost.customui.skin.ContrastGuard
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.ui.ActionBar.Theme

/**
 * Restored slide-out left drawer exclusively active in MINIMALIST mode (when at root stack).
 * Provides left-edge drag opening, frosted glass surface, one-tap Mode & Theme Studio entry,
 * instant switch back to ALL_IN_ONE / READER modes, and quick native shortcuts.
 */
class FrostMinimalistDrawer(
    context: Context,
    private val onOpenModeStudio: () -> Unit,
    private val onSwitchMode: (AppMode) -> Unit,
    private val onOpenSavedMessages: () -> Unit,
    private val onOpenContacts: () -> Unit,
    private val onOpenCalls: () -> Unit,
    private val onOpenArchive: () -> Unit,
    private val onOpenNativeSettings: () -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()
    private fun dp(v: Float): Float = v * density

    private val drawerWidthPx = dpInt(296f)
    private var topInsetPx = 0
    private var bottomInsetPx = 0

    private var drawerEnabled: Boolean = false
    private var drawerOpen: Boolean = false
    private var isDragging: Boolean = false
    private var dragStartX: Float = 0f

    private val edgeHandle = View(context)
    private val scrimView = View(context)
    private val panelContainer = LinearLayout(context)
    private val userNameView = TextView(context)
    private val userSubView = TextView(context)
    private val itemsContainer = LinearLayout(context)

    init {
        visibility = View.GONE
        isClickable = false
        isFocusable = false

        // Scrim backdrop when drawer is open
        scrimView.setBackgroundColor(Color.parseColor("#99000000"))
        scrimView.alpha = 0f
        scrimView.visibility = View.GONE
        scrimView.setOnClickListener { close(animated = true) }
        addView(scrimView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Narrow left-edge swipe catcher (only visible when MINIMALIST & at root & closed)
        edgeHandle.setBackgroundColor(Color.TRANSPARENT)
        edgeHandle.setOnTouchListener { _, ev -> handleEdgeTouch(ev) }
        addView(edgeHandle, LayoutParams(dpInt(22f), LayoutParams.MATCH_PARENT, Gravity.START))

        // Frosted drawer panel
        panelContainer.orientation = LinearLayout.VERTICAL
        panelContainer.visibility = View.GONE
        panelContainer.translationX = -drawerWidthPx.toFloat()
        panelContainer.elevation = dp(12f)
        panelContainer.isClickable = true

        val scrollView = ScrollView(context).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        itemsContainer.orientation = LinearLayout.VERTICAL
        itemsContainer.setPadding(dpInt(16f), dpInt(18f), dpInt(16f), dpInt(24f))
        scrollView.addView(itemsContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        panelContainer.addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        addView(panelContainer, LayoutParams(drawerWidthPx, LayoutParams.MATCH_PARENT, Gravity.START))

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topInsetPx = bars.top
            bottomInsetPx = bars.bottom
            itemsContainer.setPadding(dpInt(16f), topInsetPx + dpInt(18f), dpInt(16f), bottomInsetPx + dpInt(24f))
            insets
        }

        rebuildPanelContent()
    }

    fun setDrawerEnabled(enabled: Boolean) {
        drawerEnabled = enabled
        if (!enabled) {
            close(animated = false)
            visibility = View.GONE
            edgeHandle.visibility = View.GONE
        } else {
            visibility = View.VISIBLE
            edgeHandle.visibility = if (drawerOpen) View.GONE else View.VISIBLE
            refreshUserInfoAndTheme()
        }
    }

    fun isDrawerOpen(): Boolean = drawerOpen

    fun open(animated: Boolean = true) {
        if (!drawerEnabled) {
            visibility = View.VISIBLE
        }
        refreshUserInfoAndTheme()
        drawerOpen = true
        edgeHandle.visibility = View.GONE
        scrimView.visibility = View.VISIBLE
        panelContainer.visibility = View.VISIBLE

        if (animated) {
            scrimView.animate().alpha(1f).setDuration(220L).start()
            panelContainer.animate().translationX(0f).setDuration(240L).start()
        } else {
            scrimView.alpha = 1f
            panelContainer.translationX = 0f
        }
    }

    fun close(animated: Boolean = true) {
        if (!drawerOpen && panelContainer.visibility != View.VISIBLE) return
        drawerOpen = false
        if (animated) {
            scrimView.animate().alpha(0f).setDuration(180L).withEndAction {
                if (!drawerOpen) scrimView.visibility = View.GONE
            }.start()
            panelContainer.animate().translationX(-drawerWidthPx.toFloat()).setDuration(200L).withEndAction {
                if (!drawerOpen) {
                    panelContainer.visibility = View.GONE
                    edgeHandle.visibility = if (drawerEnabled) View.VISIBLE else View.GONE
                    if (!drawerEnabled) visibility = View.GONE
                }
            }.start()
        } else {
            scrimView.animate().cancel()
            panelContainer.animate().cancel()
            scrimView.alpha = 0f
            scrimView.visibility = View.GONE
            panelContainer.translationX = -drawerWidthPx.toFloat()
            panelContainer.visibility = View.GONE
            edgeHandle.visibility = if (drawerEnabled) View.VISIBLE else View.GONE
            if (!drawerEnabled) visibility = View.GONE
        }
    }

    fun refreshUserInfoAndTheme() {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val panelBg = GradientDrawable().apply {
            setColor(if (isDark) Color.parseColor("#EC101B29") else Color.parseColor("#F2F6FC"))
            setStroke(dpInt(1f), if (isDark) Color.parseColor("#29FFFFFF") else Color.parseColor("#221E3A5F"))
        }
        panelContainer.background = panelBg

        val account = runCatching { UserConfig.selectedAccount }.getOrDefault(0)
        val user = runCatching { UserConfig.getInstance(account).currentUser }.getOrNull()
        val displayName = if (user != null) UserObject.getUserName(user) else "TeleFrost"
        val username = user?.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "极简克制模式"

        userNameView.text = displayName
        userNameView.setTextColor(if (isDark) Color.WHITE else Color.parseColor("#0F172A"))
        userSubView.text = "$username · 极简模式"
        userSubView.setTextColor(if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569"))

        rebuildPanelContent()
    }

    private fun handleEdgeTouch(ev: MotionEvent): Boolean {
        if (!drawerEnabled || drawerOpen) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                dragStartX = ev.rawX
                isDragging = true
                scrimView.visibility = View.VISIBLE
                panelContainer.visibility = View.VISIBLE
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging) return false
                val dx = (ev.rawX - dragStartX).coerceIn(0f, drawerWidthPx.toFloat())
                val fraction = dx / drawerWidthPx.toFloat()
                panelContainer.translationX = -drawerWidthPx + dx
                scrimView.alpha = fraction
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!isDragging) return false
                isDragging = false
                val dx = (ev.rawX - dragStartX).coerceAtLeast(0f)
                if (dx > drawerWidthPx * 0.28f) {
                    open(animated = true)
                } else {
                    close(animated = true)
                }
                return true
            }
        }
        return false
    }

    private fun rebuildPanelContent() {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val primaryText = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val secondaryText = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val cardBgColor = if (isDark) Color.parseColor("#1A38BDF8") else Color.parseColor("#182563EB")
        val itemBgColor = if (isDark) Color.parseColor("#14FFFFFF") else Color.parseColor("#0E0F172A")

        itemsContainer.removeAllViews()

        // Header
        userNameView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        userNameView.typeface = Typeface.DEFAULT_BOLD
        userNameView.setTextColor(primaryText)
        itemsContainer.addView(userNameView)

        userSubView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        userSubView.setTextColor(secondaryText)
        userSubView.setPadding(0, dpInt(4f), 0, dpInt(16f))
        itemsContainer.addView(userSubView)

        // Highlighted "模式与装扮中心" entry
        itemsContainer.addView(
            createActionRow(
                title = "✦ 模式与装扮中心",
                subtitle = "切换形态、磨砂档位与底部栏样式",
                bgColor = cardBgColor,
                titleColor = if (isDark) Color.parseColor("#7DD3FC") else Color.parseColor("#1D4ED8"),
                subColor = secondaryText
            ) {
                close(animated = true)
                onOpenModeStudio()
            }
        )

        addSectionHeader("一键切换形态", secondaryText)
        itemsContainer.addView(
            createActionRow("切回全能 4-Tab 模式", "恢复底部导航与发现 / 空间页", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onSwitchMode(AppMode.ALL_IN_ONE)
            }
        )
        itemsContainer.addView(
            createActionRow("切换沉浸阅读模式", "直达订阅频道阅读流", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onSwitchMode(AppMode.READER)
            }
        )

        addSectionHeader("常用入口", secondaryText)
        itemsContainer.addView(
            createActionRow("我的收藏", "私人云盘与收藏消息", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onOpenSavedMessages()
            }
        )
        itemsContainer.addView(
            createActionRow("联系人", "通讯录与好友列表", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onOpenContacts()
            }
        )
        itemsContainer.addView(
            createActionRow("通话记录", "语音与视频通话历史", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onOpenCalls()
            }
        )
        itemsContainer.addView(
            createActionRow("已归档对话", "查看已归档聊天与频道", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onOpenArchive()
            }
        )
        itemsContainer.addView(
            createActionRow("原生设置", "账号、隐私与代理设置", itemBgColor, primaryText, secondaryText) {
                close(animated = true)
                onOpenNativeSettings()
            }
        )
    }

    private fun addSectionHeader(title: String, color: Int) {
        val header = TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(color)
            setPadding(dpInt(4f), dpInt(16f), 0, dpInt(6f))
        }
        itemsContainer.addView(header)
    }

    private fun createActionRow(
        title: String,
        subtitle: String,
        bgColor: Int,
        titleColor: Int,
        subColor: Int,
        onClick: () -> Unit
    ): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpInt(14f), dpInt(11f), dpInt(14f), dpInt(11f))
            background = GradientDrawable().apply {
                setColor(bgColor)
                cornerRadius = dp(14f)
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }
        val titleTv = TextView(context).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(titleColor)
        }
        val subTv = TextView(context).apply {
            text = subtitle
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(subColor)
            setPadding(0, dpInt(2f), 0, 0)
        }
        box.addView(titleTv)
        box.addView(subTv)
        val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dpInt(8f)
        }
        box.layoutParams = lp
        return box
    }
}
