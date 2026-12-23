package com.telefrost.customui.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.widget.FrameLayout
import com.telefrost.customui.config.AppearancePreset
import com.telefrost.customui.config.PerformanceTier
import com.telefrost.customui.config.SkinConfig
import kotlin.math.max

/**
 * Layer 0 root wallpaper container mounted behind LaunchActivity's DrawerLayoutContainer.
 * Renders the global wallpaper across all screens with hardware RenderEffect (API 31+),
 * static pre-blurred cache (API < 31 or TIER_STATIC_BLUR), dark-mode dimming, and dynamic Scrim.
 */
class GlobalWallpaperView(context: Context) : FrameLayout(context) {

    private val wallpaperLayer = WallpaperBitmapView(context)
    private val scrimLayer = ScrimOverlayView(context)

    private var currentSkin: SkinConfig = SkinConfig()
    private var currentProfile: BackdropReadabilityProfile? = null
    private var currentWallpaperState: LoadedWallpaperState = LoadedWallpaperState()

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS

        addView(
            wallpaperLayer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
        addView(
            scrimLayer,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun applyState(
        skin: SkinConfig,
        wallpaperState: LoadedWallpaperState,
        profile: BackdropReadabilityProfile
    ) {
        currentSkin = skin
        currentWallpaperState = wallpaperState
        currentProfile = profile

        if (skin.appearancePreset == AppearancePreset.PURE_BLACK_AMOLED || profile.effectiveTier == PerformanceTier.TIER_SOLID) {
            visibility = View.GONE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                wallpaperLayer.setRenderEffect(null)
            }
            return
        }

        visibility = View.VISIBLE

        val useRealtime = profile.effectiveTier == PerformanceTier.TIER_REALTIME_GLASS &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

        val targetBitmap = if (useRealtime) {
            wallpaperState.originalBitmap ?: wallpaperState.blurredBitmap
        } else {
            wallpaperState.blurredBitmap ?: wallpaperState.originalBitmap
        }
        wallpaperLayer.setBitmap(targetBitmap)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (useRealtime && skin.glass.cardBlurRadiusDp >= 4) {
                // Soft ambient backdrop blur scaled directly from the user's Blur Radius slider.
                // Values 0..3dp stay crisp so portrait wallpapers keep sharp recognizable details.
                val pxRadius = (skin.glass.cardBlurRadiusDp * resources.displayMetrics.density * 0.55f)
                    .coerceIn(2f, 44f)
                wallpaperLayer.setRenderEffect(
                    RenderEffect.createBlurEffect(pxRadius, pxRadius, Shader.TileMode.CLAMP)
                )
            } else {
                wallpaperLayer.setRenderEffect(null)
            }
        }

        scrimLayer.setOverlays(
            darkDimming = profile.effectiveDarkDimming,
            scrimColor = ContrastGuard.withAlpha(profile.scrimBaseColor, profile.effectiveScrimAlpha)
        )
    }

    private class WallpaperBitmapView(context: Context) : View(context) {
        private var bitmap: Bitmap? = null
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val srcRect = Rect()
        private val dstRect = RectF()

        fun setBitmap(next: Bitmap?) {
            if (bitmap !== next) {
                bitmap = next
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val bmp = bitmap ?: return
            if (bmp.isRecycled || width <= 0 || height <= 0) return
            drawCenterCrop(canvas, bmp, width, height, srcRect, dstRect, paint)
        }
    }

    private class ScrimOverlayView(context: Context) : View(context) {
        private var darkDimColor: Int = Color.TRANSPARENT
        private var scrimColor: Int = Color.TRANSPARENT

        fun setOverlays(darkDimming: Float, scrimColor: Int) {
            val nextDim = ContrastGuard.withAlpha(Color.BLACK, darkDimming)
            if (this.darkDimColor != nextDim || this.scrimColor != scrimColor) {
                this.darkDimColor = nextDim
                this.scrimColor = scrimColor
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            if ((darkDimColor ushr 24) > 0) {
                canvas.drawColor(darkDimColor)
            }
            if ((scrimColor ushr 24) > 0) {
                canvas.drawColor(scrimColor)
            }
        }
    }

    companion object {
        internal fun drawCenterCrop(
            canvas: Canvas,
            bitmap: Bitmap,
            viewW: Int,
            viewH: Int,
            srcRect: Rect,
            dstRect: RectF,
            paint: Paint
        ) {
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            if (bw <= 0f || bh <= 0f || viewW <= 0 || viewH <= 0) return

            val scale = max(viewW / bw, viewH / bh)
            val scaledW = bw * scale
            val scaledH = bh * scale
            val dx = (viewW - scaledW) * 0.5f
            val dy = (viewH - scaledH) * 0.5f

            srcRect.set(0, 0, bitmap.width, bitmap.height)
            dstRect.set(dx, dy, dx + scaledW, dy + scaledH)
            canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
        }
    }
}

/**
 * Opaque screen-aligned wallpaper drawable for ChatActivity's SizeNotifierFrameLayout.
 * Guarantees pixel-identical global wallpaper continuity into ChatActivity while preventing
 * DialogsActivity text ghosting during swipe-back gestures and keeping native real-time blur intact.
 */
class GlobalWallpaperChatDrawable(
    private val bitmapProvider: () -> Bitmap?,
    private val darkDimmingProvider: () -> Float,
    private val scrimColorProvider: () -> Int,
    private val enableEdgeGradientProvider: () -> Boolean = { false }
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val edgeGradientPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var lastGradientHeight: Int = -1
    private val srcRect = Rect()
    private val dstRect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        val bmp = bitmapProvider()
        if (bmp != null && !bmp.isRecycled) {
            canvas.save()
            canvas.clipRect(b)
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            GlobalWallpaperView.drawCenterCrop(canvas, bmp, b.width(), b.height(), srcRect, dstRect, paint)
            val dim = darkDimmingProvider()
            if (dim > 0f) {
                canvas.drawColor(ContrastGuard.withAlpha(Color.BLACK, dim))
            }
            val scrim = scrimColorProvider()
            if ((scrim ushr 24) > 0) {
                canvas.drawColor(scrim)
            }
            if (enableEdgeGradientProvider()) {
                val h = b.height()
                if (h != lastGradientHeight) {
                    lastGradientHeight = h
                    // Gently tames bright stage LED / sky highlights behind chat ActionBar & composer while keeping portrait crisp.
                    edgeGradientPaint.shader = LinearGradient(
                        0f, 0f, 0f, h.toFloat(),
                        intArrayOf(
                            Color.parseColor("#8C070D17"),
                            Color.parseColor("#2E070D17"),
                            Color.TRANSPARENT,
                            Color.TRANSPARENT,
                            Color.parseColor("#4D070D17")
                        ),
                        floatArrayOf(0f, 0.14f, 0.25f, 0.88f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawRect(0f, 0f, b.width().toFloat(), h.toFloat(), edgeGradientPaint)
            }
            canvas.restore()
        } else {
            // Brief dark base while async bitmap decode completes (preventing list ghosting on open).
            canvas.drawColor(Color.parseColor("#0A111D"))
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
