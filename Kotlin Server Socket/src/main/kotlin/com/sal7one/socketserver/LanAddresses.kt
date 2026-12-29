package com.sal7one.socketserver

import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.SocketException

/** The listener binds all interfaces. Prefer LAN addresses, but keep VPNs and other adapters selectable. */
internal fun lanAddresses(): List<String> = try {
    NetworkInterface.getNetworkInterfaces()?.asSequence().orEmpty()
        .flatMap { adapter ->
            try {
                if (adapter.isUp) adapter.inetAddresses.asSequence() else emptySequence()
            } catch (_: SocketException) {
                // An interface can disappear between enumeration and inspection.
                emptySequence()
            }
        }
        .filterIsInstance<Inet4Address>()
        .filterNot { it.isLoopbackAddress || it.isAnyLocalAddress || it.isMulticastAddress }
        .distinct()
        .sortedWith(compareBy({ !it.isSiteLocalAddress }, { it.isLinkLocalAddress }, { it.hostAddress }))
        .map { it.hostAddress }
        .toList()
} catch (_: SocketException) {
    emptyList()
}
