package dev.swipeto.sender.gallery

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.Looper
import android.view.WindowManager
import kotlinx.coroutines.delay

/**
 * One small frame of the screen, after the user agreed (Android's "Start" prompt). The projection
 * is stopped right after, the frame lives only in memory, and is used only to recognise the photo.
 */
object ScreenGrab {
    /** The user's consent (from [CaptureActivity]); used once. */
    suspend fun frame(context: Context, resultCode: Int, data: Intent): Bitmap? {
        val manager = context.getSystemService(MediaProjectionManager::class.java)
        val projection = manager.getMediaProjection(resultCode, data) ?: return null
        val handler = Handler(Looper.getMainLooper())
        projection.registerCallback(object : MediaProjection.Callback() {}, handler)
        val bounds = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
        val width = bounds.width() / SCALE
        val height = bounds.height() / SCALE
        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        val display = projection.createVirtualDisplay(
            "SwipeTo photo match", width, height, context.resources.displayMetrics.densityDpi / SCALE,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.surface, null, handler,
        )
        try {
            // Let the consent prompt finish closing, then take the newest frame.
            delay(SETTLE_MS)
            repeat(20) {
                reader.acquireLatestImage()?.use { image ->
                    val plane = image.planes[0]
                    val rowPixels = plane.rowStride / plane.pixelStride
                    val padded = Bitmap.createBitmap(rowPixels, height, Bitmap.Config.ARGB_8888)
                    padded.copyPixelsFromBuffer(plane.buffer)
                    return Bitmap.createBitmap(padded, 0, 0, width, height).also { if (it !== padded) padded.recycle() }
                }
                delay(50)
            }
            return null
        } finally {
            display?.release()
            reader.close()
            projection.stop()
        }
    }

    private const val SCALE = 4
    private const val SETTLE_MS = 450L
}
