package dev.swipeto.sender.gallery

import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.random.Random

class PhotoMatcherTest {
    private val n = PhotoMatcher.GRID * PhotoMatcher.GRID

    private fun picture(seed: Int) = Random(seed).let { r -> FloatArray(n) { r.nextFloat() * 255 } }

    /** The same picture as the screen shows it: dimmer, with a little noise. */
    private fun onScreen(p: FloatArray, seed: Int) = Random(seed).let { r -> FloatArray(n) { p[it] * 0.8f + 10 + r.nextFloat() * 12 } }

    @Test
    fun `the photo on screen is found among many`() {
        val photos = (1..60).associateWith { picture(it) }
        val prints = photos.mapValues { Fingerprint(0.75f, PhotoMatcher.normalize(it.value)) }
        val shown = onScreen(photos.getValue(37), 99)

        assertEquals(37, PhotoMatcher.best(prints, 1080, 2340) { PhotoMatcher.normalize(shown) })
    }

    @Test
    fun `something that isn't one of them matches nothing`() {
        val prints = (1..60).associateWith { Fingerprint(0.75f, PhotoMatcher.normalize(picture(it))) }
        val other = picture(1000)

        assertNull(PhotoMatcher.best(prints, 1080, 2340) { PhotoMatcher.normalize(other) })
    }

    @Test
    fun `two near-identical candidates are a guess, not a match`() {
        val a = picture(5)
        val prints = mapOf(1 to Fingerprint(1f, PhotoMatcher.normalize(a)), 2 to Fingerprint(1f, PhotoMatcher.normalize(onScreen(a, 7))))

        assertNull(PhotoMatcher.best(prints, 1080, 2340) { PhotoMatcher.normalize(onScreen(a, 8)) })
    }

    @Test
    fun `a landscape photo sits in a band across the middle of a tall screen`() {
        assertArrayEquals(intArrayOf(0, 900, 1080, 540), PhotoMatcher.fitRect(2f, 1080, 2340))
        assertArrayEquals(intArrayOf(0, 0, 1080, 2340), PhotoMatcher.fitRect(1080f / 2340, 1080, 2340))
        assertArrayEquals(intArrayOf(270, 0, 540, 2340), PhotoMatcher.fitRect(540f / 2340, 1080, 2340))
    }

    @Test
    fun `a flat area normalizes to zeros`() {
        assertArrayEquals(FloatArray(n), PhotoMatcher.normalize(FloatArray(n) { 128f }))
    }
}
