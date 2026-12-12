package dev.swipeto.sender.net

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress

class LocalLinksTest {
    private fun ip(s: String) = InetAddress.getByName(s)

    private val links = listOf(
        LocalLink("wlan0", ip("192.168.1.20"), 24),
        LocalLink("swlan0", ip("10.42.0.1"), 24),
    )

    @Test
    fun `a screen on the joined Wi-Fi is local`() {
        assertEquals("wlan0", LocalLinks.linkFor(ip("192.168.1.40"), links)?.iface)
    }

    @Test
    fun `a screen on the phone's own hotspot is local`() {
        assertEquals("swlan0", LocalLinks.linkFor(ip("10.42.0.57"), links)?.iface)
    }

    @Test
    fun `anything else is not`() {
        assertNull(LocalLinks.linkFor(ip("100.64.3.9"), links))
        assertNull(LocalLinks.linkFor(ip("8.8.8.8"), links))
    }

    @Test
    fun `subnet math respects odd prefixes`() {
        assertTrue(LocalLinks.sameSubnet(ip("172.20.10.14"), ip("172.20.10.1"), 28))
        assertFalse(LocalLinks.sameSubnet(ip("172.20.10.17"), ip("172.20.10.1"), 28))
        assertFalse(LocalLinks.sameSubnet(ip("10.0.0.1"), ip("fe80::1"), 24))
    }
}
