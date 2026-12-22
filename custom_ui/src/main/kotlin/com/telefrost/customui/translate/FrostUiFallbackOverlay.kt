package com.telefrost.customui.translate

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.telegram.ui.ActionBar.Theme
import kotlin.math.abs

data class BilingualUiLine(
    val original: String,
    val translated: String
)

/**
 * Layer 3 floating frosted bilingual helper for unlocalized or cold official Telegram pages
 * (e.g. English Settings / Privacy / Bot descriptions). Displays a discreet draggable "译"
 * pill on the right edge; tapping scans visible foreign TextViews and renders a frosted
 * bilingual overlay panel without breaking native layout or clicks.
 */
class FrostUiFallbackOverlay(
    context: Context,
    private val onRequestScanAndTranslate: (onReady: (List<BilingualUiLine>, String?) -> Unit) -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density
    private fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()

    private val floatingPill = TextView(context)
    private val panelScrim = View(context)
    private val panelContainer = LinearLayout(context)
    private val panelList = LinearLayout(context)
    private val panelStatusTv = TextView(context)

    private var pillVisible: Boolean = false
    private var panelOpen: Boolean = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    init {
        visibility = View.GONE
        isClickable = false
        isFocusable = false

        // Scrim when bilingual panel is expanded
        panelScrim.setBackgroundColor(Color.parseColor("#88000000"))
        panelScrim.visibility = View.GONE
        panelScrim.setOnClickListener { closePanel() }
        addView(panelScrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Draggable right-edge frosted "译" pill
        floatingPill.apply {
            text = "译"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            typeface = Typeface.DEFAULT_BOLD
            elevation = dp(8f)
            isClickable = true
            isFocusable = true
        }
        val pillLp = LayoutParams(dpInt(44f), dpInt(44f), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            marginEnd = dpInt(12f)
        }
        addView(floatingPill, pillLp)
        attachDragAndClick(floatingPill)

        // Expanded bilingual panel
        panelContainer.apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            elevation = dp(14f)
            isClickable = true
            setPadding(dpInt(18f), dpInt(16f), dpInt(18f), dpInt(22f))
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val headerTitle = TextView(context).apply {
            text = "页面双语对照翻译"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.DEFAULT_BOLD
        }
        val closeBtn = TextView(context).apply {
            text = "关闭"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dpInt(12f), dpInt(4f), dpInt(4f), dpInt(4f))
            setOnClickListener { closePanel() }
        }
        headerRow.addView(headerTitle, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        headerRow.addView(closeBtn)
        panelContainer.addView(headerRow)

        panelStatusTv.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setPadding(0, dpInt(4f), 0, dpInt(10f))
        }
        panelContainer.addView(panelStatusTv)

        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = false }
        panelList.orientation = LinearLayout.VERTICAL
        scroll.addView(panelList)
        val maxPanelH = (resources.displayMetrics.heightPixels * 0.56f).toInt()
        panelContainer.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxPanelH))

        addView(
            panelContainer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        )

        refreshTheme()
    }

    fun setFloatingButtonVisible(show: Boolean) {
        pillVisible = show
        if (!show) {
            closePanel()
            visibility = View.GONE
        } else {
            refreshTheme()
            visibility = View.VISIBLE
            floatingPill.visibility = if (panelOpen) View.GONE else View.VISIBLE
        }
    }

    fun isPanelOpen(): Boolean = panelOpen

    fun closePanel() {
        if (!panelOpen && panelContainer.visibility != View.VISIBLE) return
        panelOpen = false
        panelScrim.visibility = View.GONE
        panelContainer.visibility = View.GONE
        floatingPill.visibility = if (pillVisible) View.VISIBLE else View.GONE
        if (!pillVisible) {
            visibility = View.GONE
        }
    }

    fun refreshTheme() {
        val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
        val pillBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isDark) Color.parseColor("#E016293F") else Color.parseColor("#EEFFFFFF"))
            setStroke(dpInt(1.2f), if (isDark) Color.parseColor("#667DD3FC") else Color.parseColor("#442563EB"))
        }
        floatingPill.background = pillBg
        floatingPill.setTextColor(if (isDark) Color.parseColor("#BAE6FD") else Color.parseColor("#1D4ED8"))

        panelContainer.background = GradientDrawable().apply {
            setColor(if (isDark) Color.parseColor("#F4101B29") else Color.parseColor("#F7FAFF"))
            cornerRadii = floatArrayOf(dp(22f), dp(22f), dp(22f), dp(22f), 0f, 0f, 0f, 0f)
            setStroke(dpInt(1f), if (isDark) Color.parseColor("#2EFFFFFF") else Color.parseColor("#221E3A5F"))
        }
        val primary = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
        val secondary = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val accent = if (isDark) Color.parseColor("#7DD3FC") else Color.parseColor("#1D4ED8")
        val headerRow = panelContainer.getChildAt(0) as? LinearLayout
        (headerRow?.getChildAt(0) as? TextView)?.setTextColor(primary)
        (headerRow?.getChildAt(1) as? TextView)?.setTextColor(accent)
        panelStatusTv.setTextColor(secondary)
    }

    private fun openAndTranslate() {
        refreshTheme()
        panelOpen = true
        visibility = View.VISIBLE
        floatingPill.visibility = View.GONE
        panelScrim.visibility = View.VISIBLE
        panelContainer.visibility = View.VISIBLE
        panelList.removeAllViews()
        panelStatusTv.text = "正在识别当前页面外语文本并调用翻译引擎..."

        onRequestScanAndTranslate { lines, error ->
            if (!panelOpen) return@onRequestScanAndTranslate
            panelList.removeAllViews()
            val isDark = runCatching { Theme.isCurrentThemeDark() }.getOrDefault(true)
            val primary = if (isDark) Color.WHITE else Color.parseColor("#0F172A")
            val secondary = if (isDark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
            val cardColor = if (isDark) Color.parseColor("#18FFFFFF") else Color.parseColor("#0D1E3A5F")

            if (error != null) {
                panelStatusTv.text = "翻译失败：$error"
                return@onRequestScanAndTranslate
            }
            if (lines.isEmpty()) {
                panelStatusTv.text = "当前页面已为中文，未检测到需要翻译的外语文本。"
                return@onRequestScanAndTranslate
            }

            panelStatusTv.text = "已识别并对照翻译 ${lines.size} 条文本（点击任意条目可复制中文）"
            for (line in lines) {
                val card = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dpInt(14f), dpInt(11f), dpInt(14f), dpInt(11f))
                    background = GradientDrawable().apply {
                        setColor(cardColor)
                        cornerRadius = dp(13f)
                    }
                    setOnClickListener {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        cm?.setPrimaryClip(ClipData.newPlainText("translation", line.translated))
                        Toast.makeText(context, "已复制中文译文", Toast.LENGTH_SHORT).show()
                    }
                }
                card.addView(TextView(context).apply {
                    text = line.translated
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setTextColor(primary)
                })
                card.addView(TextView(context).apply {
                    text = line.original
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setTextColor(secondary)
                    setPadding(0, dpInt(3f), 0, 0)
                })
                panelList.addView(
                    card,
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dpInt(8f)
                    }
                )
            }
        }
    }

    private fun attachDragAndClick(target: View) {
        var downRawY = 0f
        var startTransY = 0f
        var dragged = false
        target.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = ev.rawY
                    startTransY = v.translationY
                    dragged = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.rawY - downRawY
                    if (abs(dy) > touchSlop) dragged = true
                    if (dragged) {
                        val maxShift = (height * 0.36f).coerceAtLeast(dp(120f))
                        v.translationY = (startTransY + dy).coerceIn(-maxShift, maxShift)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged) {
                        openAndTranslate()
                    }
                    true
                }
                else -> false
            }
        }
    }
}
