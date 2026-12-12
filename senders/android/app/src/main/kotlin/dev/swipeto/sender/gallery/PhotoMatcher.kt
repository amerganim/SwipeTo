package dev.swipeto.sender.gallery

import kotlin.math.abs
import kotlin.math.sqrt

/** A photo reduced to its shape (width / height) and a small normalized brightness grid. */
class Fingerprint(val aspect: Float, val cells: FloatArray)

/**
 * Which of the phone's photos is the one on screen. Gallery shows a photo fitted to the screen and
 * centred, so for each candidate we look at exactly where it would sit in the captured frame and
 * compare a [GRID]×[GRID] brightness grid of that area with the candidate's own. Grids are
 * normalized (zero mean, unit spread), so screen brightness and compression don't matter.
 * Everything here runs on the phone; nothing is kept.
 */
object PhotoMatcher {
    const val GRID = 16

    /** Below this mean difference it is the same picture (different pictures score about 1.1). */
    const val MATCH = 0.55f

    /** The best must also beat the runner-up by this factor, or it's a guess. */
    const val MARGIN = 0.75f

    /** Zero mean, unit spread; a flat grid stays flat (all zeros). */
    fun normalize(gray: FloatArray): FloatArray {
        val mean = gray.average().toFloat()
        val spread = sqrt(gray.fold(0f) { acc, v -> acc + (v - mean) * (v - mean) } / gray.size)
        return FloatArray(gray.size) { if (spread < 1e-3f) 0f else (gray[it] - mean) / spread }
    }

    fun distance(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size)
        var sum = 0f
        for (i in a.indices) sum += abs(a[i] - b[i])
        return sum / a.size
    }

    /** Where a picture of [aspect] (width / height) sits when fitted and centred in [width]×[height]: left, top, width, height. */
    fun fitRect(aspect: Float, width: Int, height: Int): IntArray {
        val screen = width.toFloat() / height
        return if (aspect >= screen) {
            val h = (width / aspect).toInt().coerceIn(1, height)
            intArrayOf(0, (height - h) / 2, width, h)
        } else {
            val w = (height * aspect).toInt().coerceIn(1, width)
            intArrayOf((width - w) / 2, 0, w, height)
        }
    }

    /**
     * The id of the photo on screen, or null if none is clearly it. [frameGrid] gives the normalized
     * grid of the captured frame inside a rectangle (from [fitRect]).
     */
    fun <K> best(candidates: Map<K, Fingerprint>, frameWidth: Int, frameHeight: Int, frameGrid: (IntArray) -> FloatArray): K? {
        val grids = HashMap<String, FloatArray>()
        val scored = candidates.map { (id, print) ->
            val rect = fitRect(print.aspect, frameWidth, frameHeight)
            val grid = grids.getOrPut(rect.joinToString(",")) { frameGrid(rect) }
            id to distance(grid, print.cells)
        }.sortedBy { it.second }
        val first = scored.firstOrNull() ?: return null
        val second = scored.getOrNull(1)?.second ?: Float.MAX_VALUE
        return first.first.takeIf { first.second < MATCH && first.second < second * MARGIN }
    }
}
