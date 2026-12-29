package com.sal7one.serversocket.data

internal data class Endpoint(val host: String, val port: Int)

/** Require an unambiguous dotted-decimal unicast address. Never resolve arbitrary input as DNS. */
internal fun isValidHost(host: String): Boolean {
    if (host.length !in 7..15) return false
    val octets = host.split('.')
    return octets.size == 4 && octets.all {
        it.length in 1..3 && (it.length == 1 || it.first() != '0') &&
            it.all { c -> c in '0'..'9' } && it.toInt() <= 255
    } && octets.first().toInt() in 1..223
}

internal fun parsePort(value: String): Int? {
    if (value.length !in 1..5 || value.any { it !in '0'..'9' }) return null
    return value.toInt().takeIf { it in 1..65535 }
}
