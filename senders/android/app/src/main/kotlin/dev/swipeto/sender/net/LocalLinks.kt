package dev.swipeto.sender.net

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.NetworkInterface

/** An address range the phone is directly attached to: interface name, its address, prefix length. */
data class LocalLink(val iface: String, val address: InetAddress, val prefixLength: Int)

/**
 * Which local network a screen is on: the Wi-Fi the phone joined, or the phone's own hotspot (then
 * the phone is not a Wi-Fi client at all, but the screen is just as local). Cellular interfaces
 * never count: a screen is never reached over mobile data.
 */
object LocalLinks {
    /** The phone's link that [host] sits on, or null when it is not on any directly attached network. */
    fun linkFor(host: InetAddress, links: List<LocalLink> = current()): LocalLink? {
        if (host is Inet6Address && host.isLinkLocalAddress) {
            // fe80:: addresses carry their interface as the scope.
            val scope = host.scopedInterface?.name ?: return links.firstOrNull { it.address is Inet6Address }
            return links.firstOrNull { it.iface == scope }
        }
        return links.firstOrNull { sameSubnet(host, it.address, it.prefixLength) }
    }

    fun sameSubnet(a: InetAddress, b: InetAddress, prefixLength: Int): Boolean {
        if ((a is Inet4Address) != (b is Inet4Address)) return false
        val x = a.address
        val y = b.address
        var bits = prefixLength.coerceIn(0, x.size * 8)
        var i = 0
        while (bits > 0) {
            val mask = if (bits >= 8) 0xFF else (0xFF shl (8 - bits)) and 0xFF
            if ((x[i].toInt() and mask) != (y[i].toInt() and mask)) return false
            bits -= 8
            i++
        }
        return true
    }

    /** Interfaces that are up, not loopback and not cellular (rmnet, ccmni, pdp...). */
    fun current(): List<LocalLink> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && CELLULAR.none { prefix -> it.name.startsWith(prefix) } }
            .flatMap { nif -> nif.interfaceAddresses.mapNotNull { a -> a.address?.let { LocalLink(nif.name, it, a.networkPrefixLength.toInt()) } } }
    }.getOrDefault(emptyList())

    private val CELLULAR = listOf("rmnet", "ccmni", "pdp", "v4-rmnet", "clat", "dummy", "tun", "ppp")
}
