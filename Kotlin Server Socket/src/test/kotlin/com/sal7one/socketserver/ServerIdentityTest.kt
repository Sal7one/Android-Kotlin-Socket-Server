package com.sal7one.socketserver

import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.SensorProtocol
import java.net.Socket
import javax.net.ssl.SSLHandshakeException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class ServerIdentityTest {
    @Test
    fun restartRotatesTheKeyAndOnlyTheDisplayedPinIsTrusted() {
        val old = ServerIdentity.create()
        val current = ServerIdentity.create()
        assertNotEquals(old.pairingCode, current.pairingCode)
        SocketServerRepository(current) {}.use { server ->
            val port = server.start(0)
            Socket("127.0.0.1", port).use { raw ->
                raw.soTimeout = 5_000
                assertFailsWith<SSLHandshakeException> {
                    SensorProtocol.secureClient(raw, old.code)
                }
                assertTrue(raw.isClosed)
            }
            Socket("127.0.0.1", port).use { raw ->
                raw.soTimeout = 5_000
                val copied = assertNotNull(PairingCode.parse(current.pairingCode))
                SensorProtocol.secureClient(raw, copied).use { tls ->
                    assertTrue(tls.session.protocol in setOf("TLSv1.2", "TLSv1.3"))
                }
            }
        }
    }
}
