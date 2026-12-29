package com.sal7one.socketserver

import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorProtocol
import com.sal7one.protocol.SensorSnapshot
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.BindException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SocketServerRepositoryTest {
    private val identity = ServerIdentity.create()
    private val updates = LinkedBlockingQueue<ServerUpdate>()
    private val server = SocketServerRepository(identity, updates::add)
    private val port by lazy { server.start(0) }
    private val loopback = "127.0.0.1"

    @AfterTest
    fun shutdown() = server.close()

    @Test
    fun singleStreamPreservesSignedAxesAndMissingSensorsWhileAnotherClientIsBusy() {
        connect(port) { input, output ->
            assertEquals(PairingResult.ACCEPTED, SensorProtocol.pair(input, output, identity.code))
            assertEquals(ServerUpdate(loopback), nextUpdate())
            assertEquals(PairingResult.BUSY, tryPair())
            val samples = listOf(
                SensorSnapshot(0f, Acceleration(-9.81f, 0.00001f, 3f)),
                SensorSnapshot(light = 1024f),
                SensorSnapshot(acceleration = Acceleration(0f, -1f, -2f)),
            )
            for (sample in samples) {
                SensorProtocol.sendSample(output, sample)
                SensorProtocol.readAck(input)
                assertEquals(ServerUpdate(loopback, sample), nextUpdate())
            }
        }
        assertEquals(ServerUpdate(), nextUpdate())
        assertEquals(PairingResult.ACCEPTED, tryPair())
    }

    @Test
    fun malformedStreamAndIncorrectCodeDoNotStopTheListener() {
        assertEquals(PairingResult.REJECTED, tryPair(wrongCode()))
        connect(port) { input, output ->
            assertEquals(PairingResult.ACCEPTED, SensorProtocol.pair(input, output, identity.code))
            assertEquals(ServerUpdate(loopback), nextUpdate())
            output.write(ByteArray(32) { -1 })
            output.flush()
            assertEquals(ServerUpdate(), nextUpdate())
        }
        assertEquals(PairingResult.ACCEPTED, tryPair())
    }

    @Test
    fun repeatedRejectedCodesThrottleFurtherAttemptsFromTheSameAddress() {
        val wrong = wrongCode()
        repeat(5) { assertEquals(PairingResult.REJECTED, tryPair(wrong)) }
        assertEquals(PairingResult.REJECTED, tryPair())
        assertTrue(updates.isEmpty())
    }

    @Test
    fun stalledHandshakesAndPartialFramesExpireWithoutBlockingTheNextPhone() {
        SocketServerRepository(identity, 2_000, 500, updates::add).use { receiver ->
            val boundPort = receiver.start(0)
            rawSocket(boundPort).use { idle ->
                connect(boundPort) { input, output ->
                    assertEquals(PairingResult.ACCEPTED, SensorProtocol.pair(input, output, identity.code))
                    assertEquals(ServerUpdate(loopback), nextUpdate())
                    output.write(0x11) // Valid light frame header, but no payload.
                    output.flush()
                    assertEquals(ServerUpdate(), nextUpdate())
                }
                assertDisconnected(idle)
            }
            assertEquals(PairingResult.ACCEPTED, tryPair(port = boundPort))
        }
    }

    @Test
    fun closeInterruptsActiveAndPendingSocketsAndCanBeRepeated() {
        rawSocket(port).use { idle ->
            rawSocket(port).use { raw ->
                SensorProtocol.secureClient(raw, identity.code).use { tls ->
                    val input = DataInputStream(tls.inputStream)
                    val output = DataOutputStream(tls.outputStream)
                    assertEquals(PairingResult.ACCEPTED, SensorProtocol.pair(input, output, identity.code))
                    assertEquals(ServerUpdate(loopback), nextUpdate())
                    server.close()
                    server.close()
                    assertDisconnected(tls)
                    assertDisconnected(idle)
                }
            }
        }
    }

    @Test
    fun excessPendingHandshakesAreClosedInsteadOfQueued() {
        val pending = mutableListOf<Socket>()
        try {
            repeat(4) { pending += rawSocket(port) }
            rawSocket(port).use(::assertDisconnected)
        } finally {
            pending.forEach(Socket::close)
        }
    }

    @Test
    fun occupiedPortFailsSynchronously() {
        ServerSocket(0).use { occupied ->
            assertFailsWith<BindException> { server.start(occupied.localPort) }
        }
    }

    private fun nextUpdate() = assertNotNull(updates.poll(5, TimeUnit.SECONDS))

    private fun wrongCode(): PairingCode {
        val code = identity.pairingCode
        val different = if (code.last() == '0') '1' else '0'
        return assertNotNull(PairingCode.parse(code.dropLast(1) + different))
    }

    private fun tryPair(code: PairingCode = identity.code, port: Int = this.port) =
        connect(port) { input, output -> SensorProtocol.pair(input, output, code) }

    private fun rawSocket(port: Int) = Socket(loopback, port).apply { soTimeout = 5_000 }

    private fun <T> connect(port: Int, block: (DataInputStream, DataOutputStream) -> T): T =
        rawSocket(port).use { raw ->
            SensorProtocol.secureClient(raw, identity.code).use { tls ->
                block(DataInputStream(tls.inputStream), DataOutputStream(tls.outputStream))
            }
        }

    private fun assertDisconnected(socket: Socket) {
        try {
            assertEquals(-1, socket.inputStream.read())
        } catch (_: SocketException) {
            // Some platforms report a reset instead of EOF.
        } catch (_: SSLException) {
            // Forced shutdown may not send a TLS close_notify.
        }
    }
}
