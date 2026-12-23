package com.telefrost.customui.skin

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min

/**
 * Interactive system-gallery wallpaper cropper dialog:
 * - Decodes picked content:// URI at bounded resolution with EXIF orientation correction (zero OOM)
 * - Displays an interactive phone-aspect viewport supporting 1-finger pan drag + 2-finger pinch zoom (1x..3.5x)
 * - Exports cropped bitmap (<= 1440px longest edge) into private filesDir/wallpapers/ and cleans stale files
 */
object FrostWallpaperCropDialog {

    private const val MAX_PREVIEW_DIM = 2048
    private const val MAX_EXPORT_DIM = 1440

    fun show(
        activity: Activity,
        sourceUri: Uri,
        scope: CoroutineScope,
        titleText: String = "裁剪全局壁纸",
        filePrefix: String = "custom_global_",
        onSavedUri: (String) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val density = activity.resources.displayMetrics.density
        fun dp(v: Float): Float = v * density
        fun dpInt(v: Float): Int = (v * density + 0.5f).toInt()

        val screenAspect = (activity.resources.displayMetrics.widthPixels.toFloat() /
            max(1, activity.resources.displayMetrics.heightPixels).toFloat()).coerceIn(0.38f, 0.75f)

        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpInt(16f), dpInt(16f), dpInt(16f), dpInt(18f))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F50C1522"))
                cornerRadius = dp(22f)
                setStroke(dpInt(1f), Color.parseColor("#33FFFFFF"))
            }
        }

        val titleTv = TextView(activity).apply {
            text = titleText
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        }
        val hintTv = TextView(activity).apply {
            text = "单指拖动位置，双指缩放画面；预览框比例已自动匹配你的屏幕"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(0, dpInt(4f), 0, dpInt(12f))
        }
        root.addView(titleTv)
        root.addView(hintTv)

        val cropView = InteractiveCropCanvasView(activity, screenAspect)
        val previewFrame = FrameLayout(activity).apply {
            addView(
                cropView,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }
        val previewHeight = (activity.resources.displayMetrics.heightPixels * 0.52f).toInt()
        root.addView(
            previewFrame,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, previewHeight)
        )

        var saving = false
        val buttonsRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dpInt(14f), 0, 0)
        }

        fun makeActionBtn(label: String, primary: Boolean, onClick: () -> Unit): TextView {
            return TextView(activity).apply {
                text = label
                gravity = Gravity.CENTER
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                setPadding(dpInt(12f), dpInt(11f), dpInt(12f), dpInt(11f))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14f)
                    setColor(if (primary) Color.parseColor("#2563EB") else Color.parseColor("#24FFFFFF"))
                }
                isClickable = true
                isFocusable = true
                setOnClickListener { onClick() }
            }
        }

        val cancelBtn = makeActionBtn("取消", primary = false) { dialog.dismiss() }
        val resetBtn = makeActionBtn("重置", primary = false) { cropView.resetTransform() }
        val applyBtn = makeActionBtn("应用壁纸", primary = true) {
            if (saving) return@makeActionBtn
            val bmp = cropView.currentBitmap()
            if (bmp == null) {
                Toast.makeText(activity, "图片仍在加载中，请稍候", Toast.LENGTH_SHORT).show()
                return@makeActionBtn
            }
            saving = true
            Toast.makeText(activity, "正在裁剪保存壁纸...", Toast.LENGTH_SHORT).show()
            val cropped = cropView.renderCroppedBitmap(MAX_EXPORT_DIM)
            scope.launch {
                val savedUri = withContext(Dispatchers.IO) {
                    saveCroppedWallpaper(activity.applicationContext, cropped, filePrefix)
                }
                withContext(Dispatchers.Main) {
                    saving = false
                    if (cropped != null && !cropped.isRecycled) cropped.recycle()
                    if (savedUri != null) {
                        dialog.dismiss()
                        onSavedUri(savedUri)
                    } else {
                        Toast.makeText(activity, "保存壁纸失败，请重试", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }

        buttonsRow.addView(cancelBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dpInt(8f) })
        buttonsRow.addView(resetBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dpInt(8f) })
        buttonsRow.addView(applyBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f))
        root.addView(buttonsRow)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout((activity.resources.displayMetrics.widthPixels * 0.92f).toInt(), ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        dialog.setOnDismissListener {
            cropView.releaseBitmap()
        }
        dialog.show()

        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                decodeOrientedBitmap(activity.applicationContext, sourceUri, MAX_PREVIEW_DIM)
            }
            withContext(Dispatchers.Main) {
                if (!dialog.isShowing) {
                    loaded?.recycle()
                    return@withContext
                }
                if (loaded != null) {
                    cropView.setBitmap(loaded)
                } else {
                    Toast.makeText(activity, "无法读取所选图片，请换一张重试", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
        }
    }

    private fun decodeOrientedBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            val boundsStream = context.contentResolver.openInputStream(uri) ?: return null
            boundsStream.use {
                // decodeStream with inJustDecodeBounds=true always returns null; only inspect bounds.
                BitmapFactory.decodeStream(it, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            val longest = max(bounds.outWidth, bounds.outHeight)
            while (longest / sampleSize > maxDim) sampleSize *= 2

            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val raw = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null

            val rotation = readExifRotationDegrees(context, uri)
            if (rotation == 0f) {
                raw
            } else {
                val matrix = Matrix().apply { postRotate(rotation) }
                val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
                if (rotated !== raw) raw.recycle()
                rotated
            }
        }.getOrNull()
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Float {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return 0f
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
    }

    private fun saveCroppedWallpaper(context: Context, bitmap: Bitmap?, filePrefix: String): String? {
        if (bitmap == null || bitmap.isRecycled) return null
        return runCatching {
            val dir = File(context.filesDir, "wallpapers").apply { mkdirs() }
            // Prune superseded custom wallpapers of the same slot to keep storage compact
            dir.listFiles()?.forEach { old ->
                if (old.name.startsWith(filePrefix)) old.delete()
            }
            val outFile = File(dir, "${filePrefix}${System.currentTimeMillis()}.webp")
            FileOutputStream(outFile).use { fos ->
                val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    Bitmap.CompressFormat.WEBP_LOSSY
                } else {
                    @Suppress("DEPRECATION")
                    Bitmap.CompressFormat.WEBP
                }
                bitmap.compress(format, 90, fos)
                fos.flush()
            }
            "file://${outFile.absolutePath}"
        }.getOrNull()
    }

    private class InteractiveCropCanvasView(
        context: Context,
        private val targetAspect: Float
    ) : View(context) {

        private var bitmap: Bitmap? = null
        private val cropRect = RectF()
        private val drawMatrix = Matrix()
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#A6050A12") }
        private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = resources.displayMetrics.density * 1.6f
            color = Color.parseColor("#CC7DD3FC")
        }
        private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = resources.displayMetrics.density * 0.7f
            color = Color.parseColor("#38FFFFFF")
        }

        private var minScale = 1f
        private var currentScale = 1f
        private var offsetX = 0f
        private var offsetY = 0f
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var dragging = false

        private val scaleDetector = ScaleGestureDetector(
            context,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val prev = currentScale
                    val next = (currentScale * detector.scaleFactor).coerceIn(minScale, minScale * 3.5f)
                    val ratio = next / max(0.0001f, prev)
                    val cx = detector.focusX
                    val cy = detector.focusY
                    offsetX = cx - (cx - offsetX) * ratio
                    offsetY = cy - (cy - offsetY) * ratio
                    currentScale = next
                    clampOffsets()
                    invalidate()
                    return true
                }
            }
        )

        fun setBitmap(bmp: Bitmap) {
            bitmap?.takeIf { !it.isRecycled }?.recycle()
            bitmap = bmp
            resetTransform()
        }

        fun currentBitmap(): Bitmap? = bitmap?.takeIf { !it.isRecycled }

        fun releaseBitmap() {
            bitmap?.takeIf { !it.isRecycled }?.recycle()
            bitmap = null
        }

        fun resetTransform() {
            val bmp = bitmap ?: return
            if (cropRect.width() <= 0f || cropRect.height() <= 0f) return
            minScale = max(cropRect.width() / bmp.width.toFloat(), cropRect.height() / bmp.height.toFloat())
            currentScale = minScale
            offsetX = cropRect.centerX() - (bmp.width * currentScale) * 0.5f
            offsetY = cropRect.centerY() - (bmp.height * currentScale) * 0.5f
            clampOffsets()
            invalidate()
        }

        fun renderCroppedBitmap(maxLongestEdge: Int): Bitmap? {
            val bmp = currentBitmap() ?: return null
            if (cropRect.width() <= 1f || cropRect.height() <= 1f) return null

            val outH: Int
            val outW: Int
            if (targetAspect <= 1f) {
                outH = maxLongestEdge
                outW = max(1, (maxLongestEdge * targetAspect).toInt())
            } else {
                outW = maxLongestEdge
                outH = max(1, (maxLongestEdge / targetAspect).toInt())
            }

            val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val scaleToOut = outW.toFloat() / cropRect.width()
            val exportMatrix = Matrix().apply {
                postScale(currentScale, currentScale)
                postTranslate(offsetX - cropRect.left, offsetY - cropRect.top)
                postScale(scaleToOut, scaleToOut)
            }
            canvas.drawColor(Color.BLACK)
            canvas.drawBitmap(bmp, exportMatrix, bitmapPaint)
            return output
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            val pad = resources.displayMetrics.density * 10f
            val availW = max(1f, w - pad * 2f)
            val availH = max(1f, h - pad * 2f)
            val boxH = min(availH, availW / targetAspect)
            val boxW = boxH * targetAspect
            val left = (w - boxW) * 0.5f
            val top = (h - boxH) * 0.5f
            cropRect.set(left, top, left + boxW, top + boxH)
            resetTransform()
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(event)
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastTouchX = event.x
                    lastTouchY = event.y
                    dragging = true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (dragging && !scaleDetector.isInProgress && event.pointerCount == 1) {
                        offsetX += (event.x - lastTouchX)
                        offsetY += (event.y - lastTouchY)
                        lastTouchX = event.x
                        lastTouchY = event.y
                        clampOffsets()
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_POINTER_UP -> {
                    dragging = false
                }
            }
            return true
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawColor(Color.parseColor("#FF070C14"))
            val bmp = currentBitmap()
            if (bmp != null) {
                drawMatrix.reset()
                drawMatrix.postScale(currentScale, currentScale)
                drawMatrix.postTranslate(offsetX, offsetY)
                canvas.drawBitmap(bmp, drawMatrix, bitmapPaint)
            }

            // Dark vignette outside target phone viewport
            canvas.drawRect(0f, 0f, width.toFloat(), cropRect.top, maskPaint)
            canvas.drawRect(0f, cropRect.bottom, width.toFloat(), height.toFloat(), maskPaint)
            canvas.drawRect(0f, cropRect.top, cropRect.left, cropRect.bottom, maskPaint)
            canvas.drawRect(cropRect.right, cropRect.top, width.toFloat(), cropRect.bottom, maskPaint)

            // Subtle rule-of-thirds guides + bright phone frame
            val thirdW = cropRect.width() / 3f
            val thirdH = cropRect.height() / 3f
            canvas.drawLine(cropRect.left + thirdW, cropRect.top, cropRect.left + thirdW, cropRect.bottom, gridPaint)
            canvas.drawLine(cropRect.left + thirdW * 2f, cropRect.top, cropRect.left + thirdW * 2f, cropRect.bottom, gridPaint)
            canvas.drawLine(cropRect.left, cropRect.top + thirdH, cropRect.right, cropRect.top + thirdH, gridPaint)
            canvas.drawLine(cropRect.left, cropRect.top + thirdH * 2f, cropRect.right, cropRect.top + thirdH * 2f, gridPaint)
            canvas.drawRect(cropRect, framePaint)
        }

        private fun clampOffsets() {
            val bmp = currentBitmap() ?: return
            val scaledW = bmp.width * currentScale
            val scaledH = bmp.height * currentScale
            val minX = cropRect.right - scaledW
            val maxX = cropRect.left
            val minY = cropRect.bottom - scaledH
            val maxY = cropRect.top
            offsetX = if (minX <= maxX) offsetX.coerceIn(minX, maxX) else cropRect.centerX() - scaledW * 0.5f
            offsetY = if (minY <= maxY) offsetY.coerceIn(minY, maxY) else cropRect.centerY() - scaledH * 0.5f
        }
    }
}
