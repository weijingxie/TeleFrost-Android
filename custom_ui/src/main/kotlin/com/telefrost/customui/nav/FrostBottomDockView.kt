package com.telefrost.customui.nav

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.DockStyle
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import com.telefrost.customui.skin.ContrastGuard
import com.telefrost.customui.skin.FrostAccentPalette
import com.telefrost.customui.skin.GlobalWallpaperView
import com.telefrost.customui.skin.WallpaperCacheManager
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Custom 4-Tab frosted bottom dock supporting both FLOATING_PILL and CLASSIC_BAR styles
 * across all three performance tiers:
 * - TIER_REALTIME_GLASS (API 31+): hardware BlurredBackgroundDrawable from MainTabsActivity + specular border
 * - TIER_STATIC_BLUR: downscaled FastStackBlur wallpaper coordinate-aligned crop + frosted tint
 * - TIER_SOLID: flat theme-native opaque bar with zero blur overhead
 */
class FrostBottomDockView(
    context: Context,
    private val wallpaperCache: WallpaperCacheManager,
    private val hardwareGlassBackground: Drawable?,
    private val onTabSelected: (Int) -> Unit,
    private val onTabReselected: (Int) -> Unit,
    private val onTabLongPressed: (Int, View) -> Unit
) : FrameLayout(context) {

    private val density = resources.displayMetrics.density
    private fun dp(value: Float): Float = value * density
    private fun dpInt(value: Float): Int = (value * density + 0.5f).toInt()

    private val surfaceView = DockSurfaceView(context)

    private var currentSkin: SkinConfig = SkinConfig()
    private var isDarkTheme: Boolean = false
    private var selectedIndex: Int = FrostTab.CHATS.index
    private var animatedPosition: Float = 0f
    private var unreadCount: Int = 0
    private var bottomInsetPx: Int = 0
    private var visibleByMode: Boolean = true
    private var visibleByTab: Boolean = true

    init {
        clipChildren = false
        clipToPadding = false
        isClickable = false
        isFocusable = false

        addView(
            surfaceView,
            LayoutParams(LayoutParams.MATCH_PARENT, dpInt(PILL_HEIGHT_DP), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        )

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val navBars = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            if (bottomInsetPx != navBars.bottom) {
                bottomInsetPx = navBars.bottom
                applyLayoutGeometry()
            }
            insets
        }

        applyLayoutGeometry()
    }

    fun applyState(skin: SkinConfig, isDark: Boolean) {
        currentSkin = skin
        isDarkTheme = isDark
        visibleByMode = true
        updateEffectiveVisibility(animated = false)
        applyLayoutGeometry()
        surfaceView.invalidate()
    }

    fun setSelectedTab(position: Int, animatedPos: Float = position.toFloat()) {
        val clamped = position.coerceIn(0, FrostTab.COUNT - 1)
        selectedIndex = clamped
        animatedPosition = animatedPos.coerceIn(0f, (FrostTab.COUNT - 1).toFloat())
        surfaceView.invalidate()
    }

    fun setAnimatedPosition(animatedPos: Float) {
        animatedPosition = animatedPos.coerceIn(0f, (FrostTab.COUNT - 1).toFloat())
        surfaceView.invalidate()
    }

    fun setUnreadCount(count: Int) {
        val safe = max(0, count)
        if (unreadCount != safe) {
            unreadCount = safe
            surfaceView.invalidate()
        }
    }

    fun setDockVisibleByTab(visible: Boolean) {
        if (visibleByTab != visible) {
            visibleByTab = visible
            updateEffectiveVisibility(animated = true)
        }
    }

    fun refreshTheme(isDark: Boolean) {
        isDarkTheme = isDark
        surfaceView.invalidate()
    }

    private fun updateEffectiveVisibility(animated: Boolean) {
        val show = visibleByMode && visibleByTab
        if (!show) {
            if (animated && visibility == View.VISIBLE) {
                animate().alpha(0f).translationY(dp(28f)).setDuration(180L).withEndAction {
                    if (!visibleByMode || !visibleByTab) {
                        visibility = View.GONE
                    }
                }.start()
            } else {
                animate().cancel()
                alpha = 0f
                translationY = dp(28f)
                visibility = View.GONE
            }
        } else {
            visibility = View.VISIBLE
            if (animated) {
                animate().alpha(1f).translationY(0f).setDuration(220L).start()
            } else {
                animate().cancel()
                alpha = 1f
                translationY = 0f
            }
        }
    }

    private fun applyLayoutGeometry() {
        val isPill = currentSkin.layout.dockStyle == DockStyle.FLOATING_PILL
        val lp = (surfaceView.layoutParams as? LayoutParams)
            ?: LayoutParams(LayoutParams.MATCH_PARENT, dpInt(PILL_HEIGHT_DP), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)

        if (isPill) {
            val sideMargin = dpInt(16f)
            val bottomMargin = bottomInsetPx + dpInt(10f)
            lp.width = LayoutParams.MATCH_PARENT
            lp.height = dpInt(PILL_HEIGHT_DP)
            lp.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            lp.setMargins(sideMargin, 0, sideMargin, bottomMargin)
            surfaceView.elevation = dp(8f)
        } else {
            lp.width = LayoutParams.MATCH_PARENT
            lp.height = dpInt(CLASSIC_HEIGHT_DP) + bottomInsetPx
            lp.gravity = Gravity.BOTTOM
            lp.setMargins(0, 0, 0, 0)
            surfaceView.elevation = dp(4f)
        }
        surfaceView.layoutParams = lp
        surfaceView.invalidate()
    }

    private inner class DockSurfaceView(context: Context) : View(context) {

        private val clipPath = Path()
        private val outerRect = RectF()
        private val indicatorRect = RectF()
        private val badgeRect = RectF()
        private val bmpSrcRect = Rect()
        private val bmpDstRect = RectF()
        private val windowLoc = IntArray(2)

        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#EF4444")
        }
        private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            textSize = dp(10f)
        }

        private var pressedIndex: Int = -1
        private var downX: Float = 0f
        private var downY: Float = 0f
        private var longPressTriggered: Boolean = false
        private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()

        private val longPressRunnable = Runnable {
            if (pressedIndex in 0 until FrostTab.COUNT) {
                longPressTriggered = true
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onTabLongPressed(pressedIndex, this)
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (!isEnabled || visibility != View.VISIBLE) return false
            val w = width.toFloat()
            if (w <= 0f) return false

            val tabWidth = w / FrostTab.COUNT
            val hitIndex = (event.x / tabWidth).toInt().coerceIn(0, FrostTab.COUNT - 1)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    pressedIndex = hitIndex
                    downX = event.x
                    downY = event.y
                    longPressTriggered = false
                    postDelayed(longPressRunnable, longPressTimeout)
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (abs(event.x - downX) > touchSlop || abs(event.y - downY) > touchSlop) {
                        removeCallbacks(longPressRunnable)
                    }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    removeCallbacks(longPressRunnable)
                    val target = pressedIndex
                    pressedIndex = -1
                    invalidate()
                    if (!longPressTriggered && target in 0 until FrostTab.COUNT) {
                        val movedFar = abs(event.x - downX) > touchSlop * 2 || abs(event.y - downY) > touchSlop * 2
                        if (!movedFar) {
                            if (target == selectedIndex) {
                                onTabReselected(target)
                            } else {
                                selectedIndex = target
                                animatedPosition = target.toFloat()
                                onTabSelected(target)
                            }
                        }
                    }
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    removeCallbacks(longPressRunnable)
                    pressedIndex = -1
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val isPill = currentSkin.layout.dockStyle == DockStyle.FLOATING_PILL
            val contentH = if (isPill) h else max(dp(CLASSIC_HEIGHT_DP), h - bottomInsetPx)
            val cornerRadius = if (isPill) h / 2f else 0f

            outerRect.set(0f, 0f, w, h)
            clipPath.reset()
            if (isPill) {
                clipPath.addRoundRect(outerRect, cornerRadius, cornerRadius, Path.Direction.CW)
            } else {
                clipPath.addRect(outerRect, Path.Direction.CW)
            }

            val isPureBlack = currentSkin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED
            val effectiveTier = if (isPureBlack) {
                PerformanceTier.TIER_SOLID
            } else {
                ContrastGuard.resolveEffectiveTier(
                    requestedTier = currentSkin.performanceTier,
                    glassEnabled = currentSkin.glass.enabled,
                    sdkInt = Build.VERSION.SDK_INT
                )
            }

            canvas.save()
            canvas.clipPath(clipPath)

            // 1) Draw backdrop material according to performance tier
            when (effectiveTier) {
                PerformanceTier.TIER_SOLID -> {
                    fillPaint.color = when {
                        isPureBlack -> Color.parseColor("#FF090C11")
                        isDarkTheme -> Color.parseColor("#FF16202A")
                        else -> Color.parseColor("#FFFCFDFF")
                    }
                    canvas.drawRect(outerRect, fillPaint)
                }
                PerformanceTier.TIER_STATIC_BLUR -> {
                    drawStaticBlurredWallpaperSlice(canvas)
                    val tintAlpha = (currentSkin.glass.surfaceAlpha + 0.14f).coerceIn(0.32f, 0.86f)
                    val tintBase = if (isDarkTheme) Color.parseColor("#101D2E") else Color.parseColor("#F5FAFF")
                    fillPaint.color = ContrastGuard.withAlpha(tintBase, tintAlpha)
                    canvas.drawRect(outerRect, fillPaint)
                }
                PerformanceTier.TIER_REALTIME_GLASS -> {
                    val hw = hardwareGlassBackground
                    if (hw != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        hw.setBounds(0, 0, width, height)
                        hw.draw(canvas)
                    } else {
                        drawStaticBlurredWallpaperSlice(canvas)
                    }
                    val tintAlpha = if (isDarkTheme) {
                        (currentSkin.glass.surfaceAlpha + 0.16f).coerceIn(0.36f, 0.84f)
                    } else {
                        (currentSkin.glass.surfaceAlpha + 0.22f).coerceIn(0.56f, 0.88f)
                    }
                    val tintBase = if (isDarkTheme) Color.parseColor("#101D2E") else Color.parseColor("#F5FAFF")
                    fillPaint.color = ContrastGuard.withAlpha(tintBase, tintAlpha)
                    canvas.drawRect(outerRect, fillPaint)
                }
            }

            // 2) Active indicator pill
            val accentColor = resolveAccentColor()
            val tabW = w / FrostTab.COUNT
            val pillCenterX = (animatedPosition + 0.5f) * tabW
            val indicatorW = min(tabW - dp(10f), dp(76f))
            val indicatorH = contentH - dp(10f)
            val indicatorTop = (contentH - indicatorH) / 2f
            indicatorRect.set(
                pillCenterX - indicatorW / 2f,
                indicatorTop,
                pillCenterX + indicatorW / 2f,
                indicatorTop + indicatorH
            )
            val indicatorAlpha = if (isDarkTheme) 0.24f else 0.14f
            fillPaint.color = ContrastGuard.withAlpha(resolveAccentPrimaryInt(), indicatorAlpha)
            canvas.drawRoundRect(indicatorRect, indicatorH / 2f, indicatorH / 2f, fillPaint)

            // 3) 1dp Specular inner border highlight (honors borderHighlightEnabled toggle)
            val showBorder = isPureBlack || (currentSkin.glass.borderHighlightEnabled && currentSkin.glass.borderHighlightAlpha > 0.01f)
            if (showBorder) {
                val borderAlpha = when {
                    isPureBlack -> 0.16f
                    effectiveTier == PerformanceTier.TIER_SOLID -> if (isDarkTheme) 0.12f else 0.10f
                    else -> currentSkin.glass.borderHighlightAlpha.coerceIn(0.10f, 0.50f)
                }
                val borderColor = if (isDarkTheme) {
                    ContrastGuard.withAlpha(Color.WHITE, borderAlpha)
                } else {
                    ContrastGuard.withAlpha(Color.parseColor("#1E3A5F"), borderAlpha * 0.75f)
                }
                strokePaint.color = borderColor
                strokePaint.strokeWidth = dp(1f)
                if (isPill) {
                    val halfStroke = strokePaint.strokeWidth / 2f
                    outerRect.inset(halfStroke, halfStroke)
                    canvas.drawRoundRect(outerRect, cornerRadius - halfStroke, cornerRadius - halfStroke, strokePaint)
                } else {
                    canvas.drawLine(0f, strokePaint.strokeWidth / 2f, w, strokePaint.strokeWidth / 2f, strokePaint)
                }
            }

            // 4) Draw 4 tabs (crisp icons + Chinese labels + unread badge)
            val inactiveColor = if (isDarkTheme) Color.parseColor("#B8C7D9") else Color.parseColor("#526377")
            labelPaint.textSize = dp(11f)

            for (i in 0 until FrostTab.COUNT) {
                val tab = FrostTab.fromIndex(i)
                val cx = (i + 0.5f) * tabW
                val selectionWeight = (1f - abs(i - animatedPosition)).coerceIn(0f, 1f)
                val isSelected = selectionWeight > 0.5f
                val itemColor = blendColors(inactiveColor, accentColor, selectionWeight)

                val iconCy = contentH * 0.37f
                val iconRadius = dp(9.5f)
                drawTabIcon(canvas, tab, cx, iconCy, iconRadius, itemColor, isSelected)

                labelPaint.color = itemColor
                labelPaint.typeface = if (isSelected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                val labelBaseline = contentH * 0.80f
                canvas.drawText(tab.labelZh, cx, labelBaseline, labelPaint)

                if (tab == FrostTab.CHATS && unreadCount > 0) {
                    drawUnreadBadge(canvas, cx + dp(13f), iconCy - dp(8f), unreadCount)
                }
            }

            canvas.restore()
        }

        private fun drawStaticBlurredWallpaperSlice(canvas: Canvas) {
            val state = wallpaperCache.currentState()
            val bmp = state.blurredBitmap ?: state.originalBitmap ?: return
            if (bmp.isRecycled) return

            val rootW = rootView?.width ?: width
            val rootH = rootView?.height ?: height
            if (rootW <= 0 || rootH <= 0) return

            getLocationInWindow(windowLoc)
            canvas.save()
            canvas.translate(-windowLoc[0].toFloat(), -windowLoc[1].toFloat())
            GlobalWallpaperView.drawCenterCrop(canvas, bmp, rootW, rootH, bmpSrcRect, bmpDstRect, bitmapPaint)
            canvas.restore()
        }

        private fun drawTabIcon(
            canvas: Canvas,
            tab: FrostTab,
            cx: Float,
            cy: Float,
            r: Float,
            color: Int,
            filled: Boolean
        ) {
            iconPaint.color = color
            iconPaint.strokeWidth = dp(if (filled) 2.0f else 1.75f)
            iconFillPaint.color = ContrastGuard.withAlpha(color, if (filled) 0.24f else 0f)

            when (tab) {
                FrostTab.CHATS -> {
                    // Clean chat speech bubble
                    val rect = RectF(cx - r, cy - r * 0.82f, cx + r, cy + r * 0.72f)
                    if (filled) canvas.drawRoundRect(rect, r * 0.45f, r * 0.45f, iconFillPaint)
                    canvas.drawRoundRect(rect, r * 0.45f, r * 0.45f, iconPaint)
                    val tailPath = Path().apply {
                        moveTo(cx - r * 0.45f, cy + r * 0.72f)
                        lineTo(cx - r * 0.75f, cy + r * 1.02f)
                        lineTo(cx - r * 0.08f, cy + r * 0.72f)
                    }
                    canvas.drawPath(tailPath, iconPaint)
                }
                FrostTab.INTEL -> {
                    // Rounded intel/news feed card with headline & content lines
                    val card = RectF(cx - r * 0.92f, cy - r * 0.85f, cx + r * 0.92f, cy + r * 0.85f)
                    if (filled) canvas.drawRoundRect(card, dp(3f), dp(3f), iconFillPaint)
                    canvas.drawRoundRect(card, dp(3f), dp(3f), iconPaint)
                    canvas.drawLine(cx - r * 0.50f, cy - r * 0.30f, cx + r * 0.50f, cy - r * 0.30f, iconPaint)
                    canvas.drawLine(cx - r * 0.50f, cy + r * 0.12f, cx + r * 0.45f, cy + r * 0.12f, iconPaint)
                    canvas.drawLine(cx - r * 0.50f, cy + r * 0.48f, cx + r * 0.12f, cy + r * 0.48f, iconPaint)
                }
                FrostTab.DISCOVER -> {
                    // Compass / channel & group discovery ring with needle
                    if (filled) canvas.drawCircle(cx, cy, r * 0.92f, iconFillPaint)
                    canvas.drawCircle(cx, cy, r * 0.92f, iconPaint)
                    val needle = Path().apply {
                        moveTo(cx + r * 0.42f, cy - r * 0.42f)
                        lineTo(cx + r * 0.12f, cy + r * 0.14f)
                        lineTo(cx - r * 0.42f, cy + r * 0.42f)
                        lineTo(cx - r * 0.12f, cy - r * 0.14f)
                        close()
                    }
                    iconFillPaint.color = color
                    canvas.drawPath(needle, iconFillPaint)
                }
                FrostTab.SETTINGS -> {
                    // Crisp minimal settings gear icon
                    val outerR = r * 0.66f
                    val innerR = r * 0.28f
                    if (filled) canvas.drawCircle(cx, cy, outerR, iconFillPaint)
                    canvas.drawCircle(cx, cy, outerR, iconPaint)
                    canvas.drawCircle(cx, cy, innerR, iconPaint)
                    for (step in 0 until 6) {
                        val angle = Math.toRadians(step * 60.0)
                        val cosA = kotlin.math.cos(angle).toFloat()
                        val sinA = kotlin.math.sin(angle).toFloat()
                        canvas.drawLine(
                            cx + cosA * outerR,
                            cy + sinA * outerR,
                            cx + cosA * (r * 0.96f),
                            cy + sinA * (r * 0.96f),
                            iconPaint
                        )
                    }
                }
            }
        }

        private fun drawUnreadBadge(canvas: Canvas, cx: Float, cy: Float, count: Int) {
            val text = if (count > 99) "99+" else count.toString()
            val textW = badgeTextPaint.measureText(text)
            val badgeH = dp(15f)
            val badgeW = max(badgeH, textW + dp(8f))
            badgeBgPaint.color = resolveAccentPrimaryInt()
            badgeRect.set(cx - badgeW / 2f, cy - badgeH / 2f, cx + badgeW / 2f, cy + badgeH / 2f)
            canvas.drawRoundRect(badgeRect, badgeH / 2f, badgeH / 2f, badgeBgPaint)
            val fm = badgeTextPaint.fontMetrics
            val baseline = cy - (fm.ascent + fm.descent) / 2f
            canvas.drawText(text, cx, baseline, badgeTextPaint)
        }

        private fun resolveAccentColor(): Int {
            return FrostAccentPalette.resolveInts(currentSkin.accent.primaryHex, isDarkTheme).foregroundTintInt
        }

        private fun resolveAccentPrimaryInt(): Int {
            return FrostAccentPalette.resolveInts(currentSkin.accent.primaryHex, isDarkTheme).primaryInt
        }

        private fun blendColors(from: Int, to: Int, ratio: Float): Int {
            val inv = 1f - ratio
            val a = ((from ushr 24) * inv + (to ushr 24) * ratio).toInt()
            val r = (((from shr 16) and 0xFF) * inv + ((to shr 16) and 0xFF) * ratio).toInt()
            val g = (((from shr 8) and 0xFF) * inv + ((to shr 8) and 0xFF) * ratio).toInt()
            val b = ((from and 0xFF) * inv + (to and 0xFF) * ratio).toInt()
            return Color.argb(a, r, g, b)
        }
    }

    companion object {
        const val PILL_HEIGHT_DP: Float = 58f
        const val CLASSIC_HEIGHT_DP: Float = 60f
    }
}
