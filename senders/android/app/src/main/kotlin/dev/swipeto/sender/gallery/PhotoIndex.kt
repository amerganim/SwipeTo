package dev.swipeto.sender.gallery

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import java.util.concurrent.ConcurrentHashMap

/**
 * Fingerprints of the newest photos, made from the system's own thumbnails and kept in memory only,
 * so a screen frame can be matched against them in a few milliseconds.
 */
class PhotoIndex(private val context: Context) {
    private val prints = ConcurrentHashMap<Long, Fingerprint>()

    /** Fingerprints of the newest [limit] photos (new ones are added; known ones are reused). */
    fun refresh(limit: Int = LIMIT): Map<Long, Fingerprint> {
        if (Build.VERSION.SDK_INT < 29) return emptyMap()
        val ids = newestImageIds(limit)
        ids.forEach { id ->
            if (prints[id] == null) {
                val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                val thumb = runCatching { context.contentResolver.loadThumbnail(uri, Size(THUMB, THUMB), null) }.getOrNull() ?: return@forEach
                prints[id] = Fingerprint(thumb.width.toFloat() / thumb.height, thumb.grid(intArrayOf(0, 0, thumb.width, thumb.height)))
                thumb.recycle()
            }
        }
        prints.keys.retainAll(ids.toSet())
        return ids.mapNotNull { id -> prints[id]?.let { id to it } }.toMap()
    }

    private fun newestImageIds(limit: Int): List<Long> {
        val ids = ArrayList<Long>(limit)
        val order = "${MediaStore.MediaColumns.DATE_TAKEN} DESC, ${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
        context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID), null, null, order)?.use { c ->
            while (c.moveToNext() && ids.size < limit) ids += c.getLong(0)
        }
        return ids
    }

    companion object {
        /** How far back a swipe can recognise a photo. */
        const val LIMIT = 400
        private const val THUMB = 96
    }
}

/** The normalized brightness grid of [rect] (left, top, width, height) of this bitmap. */
fun Bitmap.grid(rect: IntArray): FloatArray {
    val (left, top, w, h) = rect.toList()
    val part = Bitmap.createBitmap(this, left.coerceIn(0, width - 1), top.coerceIn(0, height - 1), w.coerceIn(1, width - left), h.coerceIn(1, height - top))
    val small = Bitmap.createScaledBitmap(part, PhotoMatcher.GRID, PhotoMatcher.GRID, true)
    val pixels = IntArray(PhotoMatcher.GRID * PhotoMatcher.GRID)
    small.getPixels(pixels, 0, PhotoMatcher.GRID, 0, 0, PhotoMatcher.GRID, PhotoMatcher.GRID)
    if (part !== this) part.recycle()
    if (small !== part) small.recycle()
    return PhotoMatcher.normalize(FloatArray(pixels.size) { i ->
        val p = pixels[i]
        0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)
    })
}
