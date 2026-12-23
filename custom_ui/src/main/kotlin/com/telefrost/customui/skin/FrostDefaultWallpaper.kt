package com.telefrost.customui.skin

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.InputStream
import kotlin.math.max

/**
 * Loads user/bundled wallpapers safely (bounded resolution to prevent OOM) and
 * synthesizes the built-in "清透磨砂" glacier aurora wallpaper when using
 * default `local://wallpapers/bg_main.webp`.
 */
object FrostDefaultWallpaper {

    const val DEFAULT_URI: String = "local://wallpapers/bg_main.webp"
    const val BUNDLED_GLOBAL_PORTRAIT_URI: String = "local://wallpapers/bg_global_portrait.jpg"
    const val BUNDLED_CHAT_PORTRAIT_URI: String = "local://wallpapers/bg_chat_portrait.jpg"
    private const val TAG: String = "TeleFrostWallpaper"
    private const val MAX_DECODE_DIMENSION: Int = 2048

    fun hasBundledPortraitWallpapers(context: Context): Boolean {
        return runCatching {
            val files = context.assets.list("wallpapers")?.toSet().orEmpty()
            files.contains("bg_global_portrait.jpg") && files.contains("bg_chat_portrait.jpg")
        }.getOrDefault(false)
    }

    fun loadOrGenerate(
        context: Context,
        uriString: String?,
        isDarkTheme: Boolean,
        targetWidth: Int = 720,
        targetHeight: Int = 1560
    ): Bitmap {
        if (!uriString.isNullOrBlank()) {
            val loaded = tryLoadUri(context, uriString, MAX_DECODE_DIMENSION)
            if (loaded != null) {
                Log.i(TAG, "Decoded wallpaper uri=$uriString size=${loaded.width}x${loaded.height}")
                return loaded
            }
            Log.w(TAG, "Failed to decode wallpaper uri=$uriString, falling back to aurora")
        }
        return generateDefaultFrostAurora(
            width = targetWidth.coerceIn(360, 1080),
            height = targetHeight.coerceIn(640, 2340),
            isDarkTheme = isDarkTheme
        )
    }

    private fun tryLoadUri(context: Context, uriString: String, maxDim: Int): Bitmap? {
        return try {
            when {
                uriString.startsWith("local://") -> {
                    val assetPath = uriString.removePrefix("local://").trimStart('/')
                    decodeSampledStream(
                        openStream = { context.assets.open(assetPath) },
                        maxDim = maxDim
                    )
                }
                uriString.startsWith("file://") -> {
                    val path = Uri.parse(uriString).path ?: return null
                    val file = File(path)
                    if (!file.exists()) return null
                    decodeSampledStream(
                        openStream = { file.inputStream() },
                        maxDim = maxDim
                    )
                }
                uriString.startsWith("content://") -> {
                    val uri = Uri.parse(uriString)
                    decodeSampledStream(
                        openStream = { context.contentResolver.openInputStream(uri) },
                        maxDim = maxDim
                    )
                }
                else -> {
                    val file = File(uriString)
                    if (!file.exists()) return null
                    decodeSampledStream(
                        openStream = { file.inputStream() },
                        maxDim = maxDim
                    )
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "tryLoadUri error for $uriString: ${t.message}")
            null
        }
    }

    private fun decodeSampledStream(
        openStream: () -> InputStream?,
        maxDim: Int
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = openStream() ?: return null
        boundsStream.use { stream ->
            // Note: decodeStream with inJustDecodeBounds=true ALWAYS returns null by Android spec;
            // never chain `?: return null` on its return value.
            BitmapFactory.decodeStream(stream, null, bounds)
        }

        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sampleSize > maxDim) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decodeStream = openStream() ?: return null
        return decodeStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    /**
     * Synthesizes a smooth multi-layered glacier frost aurora backdrop with soft radial light
     * blooms so the frosted glass layers immediately showcase rich translucent depth.
     */
    fun generateDefaultFrostAurora(
        width: Int,
        height: Int,
        isDarkTheme: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = width.toFloat()
        val h = height.toFloat()

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        if (isDarkTheme) {
            basePaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.parseColor("#0B1628"),
                    Color.parseColor("#112642"),
                    Color.parseColor("#16213E"),
                    Color.parseColor("#0D1520")
                ),
                floatArrayOf(0f, 0.36f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, basePaint)

            drawBloom(canvas, w * 0.18f, h * 0.16f, w * 0.72f, Color.parseColor("#6638BDF8"))
            drawBloom(canvas, w * 0.85f, h * 0.34f, w * 0.68f, Color.parseColor("#59818CF8"))
            drawBloom(canvas, w * 0.25f, h * 0.78f, w * 0.78f, Color.parseColor("#522DD4BF"))
            drawBloom(canvas, w * 0.78f, h * 0.88f, w * 0.62f, Color.parseColor("#4D60A5FA"))
        } else {
            basePaint.shader = LinearGradient(
                0f, 0f, w, h,
                intArrayOf(
                    Color.parseColor("#CFE8FF"),
                    Color.parseColor("#E3F0FF"),
                    Color.parseColor("#DCEBFF"),
                    Color.parseColor("#C7E1FA")
                ),
                floatArrayOf(0f, 0.34f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, 0f, w, h, basePaint)

            drawBloom(canvas, w * 0.16f, h * 0.14f, w * 0.78f, Color.parseColor("#997DD3FC"))
            drawBloom(canvas, w * 0.88f, h * 0.28f, w * 0.74f, Color.parseColor("#88A5B4FC"))
            drawBloom(canvas, w * 0.22f, h * 0.72f, w * 0.80f, Color.parseColor("#8067E8F9"))
            drawBloom(canvas, w * 0.82f, h * 0.86f, w * 0.68f, Color.parseColor("#8093C5FD"))
        }
        return bitmap
    }

    private fun drawBloom(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        centerColor: Int
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            shader = RadialGradient(
                cx, cy, radius,
                intArrayOf(centerColor, centerColor and 0x00FFFFFF),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, radius, paint)
    }
}
