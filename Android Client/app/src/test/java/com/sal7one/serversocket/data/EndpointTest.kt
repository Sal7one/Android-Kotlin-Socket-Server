package com.sal7one.serversocket.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EndpointTest {
    @Test
    fun acceptsLanEmulatorAndLoopbackAddresses() {
        for (host in listOf("1.2.3.4", "10.0.2.2", "127.0.0.1", "192.168.0.200", "169.254.1.2")) {
            assertTrue(isValidHost(host), host)
        }
    }

    @Test
    fun rejectsAmbiguousOrUnusableAddressesInsteadOfRewritingThem() {
        for (host in listOf(
            "", "example.com", "127.1", "127.0.0.", "192.168.1.1:80", "http://10.0.0.1",
            "1.2.3.4.5", "10..0.2", "10.01.1.2", "1.2.3.256", "10.0.-1.2", "1.2.3.٤",
            "0.0.0.0", "224.1.2.3", "255.255.255.255", "1".repeat(100_000)
        )) {
            assertFalse(isValidHost(host), host)
        }
    }

    @Test
    fun portIsBoundedAndDecimal() {
        assertEquals(1, parsePort("1"))
        assertEquals(65535, parsePort("65535"))
        for (port in listOf("", "0", "65536", "999999999999", "+80", "-1", "80a", "1 2", "８０")) {
            assertNull(parsePort(port), port)
        }
    }
}
