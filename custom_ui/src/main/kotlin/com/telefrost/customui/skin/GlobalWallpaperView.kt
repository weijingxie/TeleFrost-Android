package com.telefrost.customui.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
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

        if (profile.effectiveTier == PerformanceTier.TIER_SOLID) {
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
        wallpaperLayer.setBitmap(
            targetBitmap, skin.wallpaper.globalUri == FrostDefaultWallpaper.PERSONAL_GLOBAL_URI
        )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (useRealtime && skin.glass.cardBlurRadiusDp > 0) {
                // Soft ambient backdrop blur on the wallpaper itself so native translucent lists feel deeply frosted.
                val pxRadius = (skin.glass.cardBlurRadiusDp * resources.displayMetrics.density * 0.55f)
                    .coerceIn(1f, 36f)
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
        private var personalCrop = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val srcRect = Rect()
        private val dstRect = RectF()

        fun setBitmap(next: Bitmap?, nextPersonalCrop: Boolean) {
            if (bitmap !== next || personalCrop != nextPersonalCrop) {
                bitmap = next
                personalCrop = nextPersonalCrop
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            val bmp = bitmap ?: return
            if (bmp.isRecycled || width <= 0 || height <= 0) return
            drawWallpaper(
                canvas, bmp, width, height, srcRect, dstRect, paint,
                focusX = if (personalCrop) 0.48f else 0.5f,
                focusY = if (personalCrop) 0.38f else 0.5f
            )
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
            drawWallpaper(canvas, bitmap, viewW, viewH, srcRect, dstRect, paint)
        }

        internal fun drawWallpaper(
            canvas: Canvas,
            bitmap: Bitmap,
            viewW: Int,
            viewH: Int,
            srcRect: Rect,
            dstRect: RectF,
            paint: Paint,
            focusX: Float = 0.5f,
            focusY: Float = 0.5f,
            contain: Boolean = false
        ) {
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            if (bw <= 0f || bh <= 0f || viewW <= 0 || viewH <= 0) return

            val scale = if (contain) minOf(viewW / bw, viewH / bh) else max(viewW / bw, viewH / bh)
            val scaledW = bw * scale
            val scaledH = bh * scale
            val dx = if (contain) viewW - scaledW else (viewW * 0.5f - scaledW * focusX).coerceIn(minOf(0f, viewW - scaledW), 0f)
            val dy = if (contain) (viewH - scaledH) * 0.5f else (viewH * 0.5f - scaledH * focusY).coerceIn(minOf(0f, viewH - scaledH), 0f)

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
    private val containChatPortrait: () -> Boolean = { false },
    private val baseColorProvider: () -> Int = { 0xFF101927.toInt() }
) : Drawable() {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val srcRect = Rect()
    private val dstRect = RectF()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        canvas.save()
        canvas.clipRect(b)
        canvas.drawColor(baseColorProvider())
        val bmp = bitmapProvider()
        if (bmp != null && !bmp.isRecycled) {
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            GlobalWallpaperView.drawWallpaper(
                canvas, bmp, b.width(), b.height(), srcRect, dstRect, paint, contain = containChatPortrait()
            )
            val dim = darkDimmingProvider()
            if (dim > 0f) {
                canvas.drawColor(ContrastGuard.withAlpha(Color.BLACK, dim))
            }
            val scrim = scrimColorProvider()
            if ((scrim ushr 24) > 0) {
                canvas.drawColor(scrim)
            }
        }
        canvas.restore()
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
