package com.isla2d.betablocker.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.HardwareBuffer
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.view.View
import com.isla2d.betablocker.data.CensorSettings
import com.isla2d.betablocker.data.PreferencesManager
import com.isla2d.betablocker.ml.DetectedObject
import com.isla2d.betablocker.ml.MLContentDetector
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class CensoringAccessibilityService : AccessibilityService() {
    companion object {
        private const val TAG = "CensorAccessibility"
        private const val SCAN_INTERVAL_MS = 1_200L
        private const val MISS_GRACE_MS = 3_600L
        private const val MAX_ANALYSIS_EDGE = 1_600
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferencesManager: PreferencesManager
    private lateinit var detector: MLContentDetector
    private lateinit var windowManager: WindowManager
    private var overlayRoot: FrameLayout? = null
    @Volatile
    private var settings = CensorSettings()
    @Volatile
    private var captureInProgress = false
    private var displayedBitmaps = emptyList<Bitmap>()
    private var lastNonEmptyDetectionAt = 0L

    private val scanLoop = object : Runnable {
        override fun run() {
            if (settings.detectionEnabled) {
                val powerManager = getSystemService(POWER_SERVICE) as PowerManager
                if (powerManager.isInteractive) captureAndDetect()
            } else {
                clearOverlay()
            }
            mainHandler.postDelayed(this, SCAN_INTERVAL_MS)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferencesManager = PreferencesManager(applicationContext)
        detector = MLContentDetector(applicationContext)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager

        serviceScope.launch {
            preferencesManager.settingsFlow.collect { latest ->
                settings = latest
                if (!latest.detectionEnabled) clearOverlay()
            }
        }
        mainHandler.removeCallbacks(scanLoop)
        mainHandler.post(scanLoop)
        Log.i(TAG, "Accessibility service connected; screen scanning waits for the in-app start button")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {
        clearOverlay()
    }

    override fun onDestroy() {
        mainHandler.removeCallbacks(scanLoop)
        clearOverlay()
        if (::detector.isInitialized) detector.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun captureAndDetect() {
        if (captureInProgress || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        captureInProgress = true
        takeScreenshot(
            android.view.Display.DEFAULT_DISPLAY,
            mainExecutor,
            object : TakeScreenshotCallback {
                override fun onSuccess(screenshot: ScreenshotResult) {
                    val buffer: HardwareBuffer = screenshot.hardwareBuffer
                    val bitmap = try {
                        Bitmap.wrapHardwareBuffer(buffer, screenshot.colorSpace)
                            ?.copy(Bitmap.Config.ARGB_8888, false)
                    } finally {
                        buffer.close()
                    }

                    val screenBitmap = bitmap
                    if (screenBitmap == null) {
                        captureInProgress = false
                        Log.w(TAG, "Could not convert the accessibility screenshot to a bitmap")
                        return
                    }

                    serviceScope.launch(Dispatchers.Default) {
                        try {
                            val detected = detectAtDisplayResolution(screenBitmap)
                            val visible = detected.filter(::meetsSensitivity)
                            val regions = visible.mapNotNull { item ->
                                createRegion(screenBitmap, item)
                            }
                            launch(Dispatchers.Main.immediate) {
                                captureInProgress = false
                                if (settings.detectionEnabled) {
                                    showRegions(regions)
                                } else {
                                    regions.forEach { it.bitmap?.recycle() }
                                    clearOverlay()
                                }
                            }
                        } catch (error: CancellationException) {
                            captureInProgress = false
                            throw error
                        } catch (error: Exception) {
                            captureInProgress = false
                            Log.e(TAG, "Screen content detection failed", error)
                        } finally {
                            screenBitmap.recycle()
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    captureInProgress = false
                    Log.w(TAG, "Accessibility screenshot failed with error code $errorCode")
                }
            }
        )
    }

    private suspend fun detectAtDisplayResolution(bitmap: Bitmap): List<DetectedObject> {
        val scale = minOf(1f, MAX_ANALYSIS_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val analysisBitmap = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).toInt().coerceAtLeast(1),
                (bitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else {
            bitmap
        }

        return try {
            val scaleX = bitmap.width.toFloat() / analysisBitmap.width
            val scaleY = bitmap.height.toFloat() / analysisBitmap.height
            detector.detectAllContent(analysisBitmap).map { item ->
                val bounds = item.boundingBox
                item.copy(
                    boundingBox = Rect(
                        (bounds.left * scaleX).toInt(),
                        (bounds.top * scaleY).toInt(),
                        (bounds.right * scaleX).toInt(),
                        (bounds.bottom * scaleY).toInt()
                    )
                )
            }
        } finally {
            if (analysisBitmap !== bitmap) analysisBitmap.recycle()
        }
    }

    private fun meetsSensitivity(item: DetectedObject): Boolean {
        if (item.type == MLContentDetector.FACE) {
            val minimumFaceSize = ((100f - settings.sensitivity.coerceIn(0f, 100f)) * 0.8f).toInt()
            return item.boundingBox.width() >= minimumFaceSize &&
                item.boundingBox.height() >= minimumFaceSize
        }
        val minimumConfidence = 0.9f - settings.sensitivity.coerceIn(0f, 100f) * 0.006f
        return item.confidence >= minimumConfidence
    }

    private fun createRegion(bitmap: Bitmap, item: DetectedObject): CensorRegion? {
        val bounds = Rect(item.boundingBox)
        if (!bounds.intersect(0, 0, bitmap.width, bitmap.height) ||
            bounds.width() < 2 || bounds.height() < 2
        ) {
            return null
        }

        val crop = Bitmap.createBitmap(bitmap, bounds.left, bounds.top, bounds.width(), bounds.height())
        val styledBitmap = when (settings.censorStyle) {
            "blur" -> blur(crop)
            "pixelate" -> pixelate(crop)
            else -> null
        }
        if (styledBitmap == null || styledBitmap !== crop) crop.recycle()
        return CensorRegion(bounds, styledBitmap, settings.censorColor)
    }

    private fun pixelate(source: Bitmap): Bitmap {
        val smallWidth = (source.width / 12).coerceAtLeast(1)
        val smallHeight = (source.height / 12).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, smallWidth, smallHeight, false)
        return Bitmap.createScaledBitmap(small, source.width, source.height, false).also {
            if (small !== source) small.recycle()
        }
    }

    private fun blur(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val radius = minOf(6, (minOf(width, height) / 8).coerceAtLeast(2))
        val original = IntArray(width * height)
        val horizontal = IntArray(original.size)
        val blurred = IntArray(original.size)
        source.getPixels(original, 0, width, 0, 0, width, height)

        for (y in 0 until height) {
            var red = 0
            var green = 0
            var blue = 0
            var alpha = 0
            for (sampleX in -radius..radius) {
                val color = original[y * width + sampleX.coerceIn(0, width - 1)]
                red += color shr 16 and 0xFF
                green += color shr 8 and 0xFF
                blue += color and 0xFF
                alpha += color ushr 24
            }
            val count = radius * 2 + 1
            for (x in 0 until width) {
                horizontal[y * width + x] =
                    (alpha / count shl 24) or (red / count shl 16) or
                        (green / count shl 8) or (blue / count)
                val removeX = (x - radius).coerceIn(0, width - 1)
                val addX = (x + radius + 1).coerceIn(0, width - 1)
                val removed = original[y * width + removeX]
                val added = original[y * width + addX]
                red += (added shr 16 and 0xFF) - (removed shr 16 and 0xFF)
                green += (added shr 8 and 0xFF) - (removed shr 8 and 0xFF)
                blue += (added and 0xFF) - (removed and 0xFF)
                alpha += (added ushr 24) - (removed ushr 24)
            }
        }

        for (x in 0 until width) {
            var red = 0
            var green = 0
            var blue = 0
            var alpha = 0
            for (sampleY in -radius..radius) {
                val color = horizontal[sampleY.coerceIn(0, height - 1) * width + x]
                red += color shr 16 and 0xFF
                green += color shr 8 and 0xFF
                blue += color and 0xFF
                alpha += color ushr 24
            }
            val count = radius * 2 + 1
            for (y in 0 until height) {
                blurred[y * width + x] =
                    (alpha / count shl 24) or (red / count shl 16) or
                        (green / count shl 8) or (blue / count)
                val removeY = (y - radius).coerceIn(0, height - 1)
                val addY = (y + radius + 1).coerceIn(0, height - 1)
                val removed = horizontal[removeY * width + x]
                val added = horizontal[addY * width + x]
                red += (added shr 16 and 0xFF) - (removed shr 16 and 0xFF)
                green += (added shr 8 and 0xFF) - (removed shr 8 and 0xFF)
                blue += (added and 0xFF) - (removed and 0xFF)
                alpha += (added ushr 24) - (removed ushr 24)
            }
        }

        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(blurred, 0, width, 0, 0, width, height)
        }
    }

    private fun showRegions(regions: List<CensorRegion>) {
        if (regions.isEmpty()) {
            val elapsed = SystemClock.elapsedRealtime() - lastNonEmptyDetectionAt
            if (overlayRoot == null || elapsed >= MISS_GRACE_MS) clearOverlay()
            return
        }
        lastNonEmptyDetectionAt = SystemClock.elapsedRealtime()

        val root = overlayRoot ?: FrameLayout(this).also { view ->
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = 0
                y = 0
            }
            windowManager.addView(view, params)
            overlayRoot = view
            view
        }

        root.removeAllViews()
        displayedBitmaps.forEach { it.recycle() }
        displayedBitmaps = regions.mapNotNull { it.bitmap }
        val rootLocation = IntArray(2)
        root.getLocationOnScreen(rootLocation)
        regions.forEach { region ->
            val view = if (region.bitmap == null) {
                View(this).apply { setBackgroundColor(region.color) }
            } else {
                ImageView(this).apply {
                    scaleType = ImageView.ScaleType.FIT_XY
                    setImageBitmap(region.bitmap)
                }
            }
            val layoutParams = FrameLayout.LayoutParams(region.bounds.width(), region.bounds.height()).apply {
                leftMargin = region.bounds.left - rootLocation[0]
                topMargin = region.bounds.top - rootLocation[1]
            }
            root.addView(view, layoutParams)
        }
    }

    private fun clearOverlay() {
        overlayRoot?.let { root ->
            root.removeAllViews()
            try {
                windowManager.removeView(root)
            } catch (error: IllegalArgumentException) {
                Log.w(TAG, "Overlay was already removed by the system", error)
            }
            overlayRoot = null
        }
        displayedBitmaps.forEach { it.recycle() }
        displayedBitmaps = emptyList()
        lastNonEmptyDetectionAt = 0L
    }

    private data class CensorRegion(
        val bounds: Rect,
        val bitmap: Bitmap?,
        val color: Int
    )
}
