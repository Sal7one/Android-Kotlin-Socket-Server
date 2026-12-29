package com.sal7one.serversocket.data

import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.socketserver.ServerIdentity
import com.sal7one.socketserver.ServerUpdate
import com.sal7one.socketserver.SocketServerRepository
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Exercise the Android transport and desktop listener together over real loopback TLS. */
class StreamingIntegrationTest {
    @Test
    fun rejectsIncorrectCredentialsThenStreamsChangesUntilCancelled() = runBlocking {
        val identity = ServerIdentity.create()
        val updates = Channel<ServerUpdate>(capacity = 8)
        SocketServerRepository(identity) { updates.trySend(it) }.use { server ->
            val endpoint = Endpoint("127.0.0.1", server.start(0))
            val code = identity.pairingCode
            val wrong = code.dropLast(1) + if (code.last() == '0') '1' else '0'
            val sensors = MutableStateFlow(SensorSnapshot(45.5f))
            val rejected = streamSensors(endpoint, assertNotNull(PairingCode.parse(wrong)), sensors)
            assertEquals(PairingResult.REJECTED, rejected.single())
            val stream = launch {
                streamSensors(endpoint, assertNotNull(PairingCode.parse(code)), sensors).collect {
                    assertEquals(PairingResult.ACCEPTED, it)
                }
            }
            withTimeout(10_000) {
                assertEquals(ServerUpdate(endpoint.host), updates.receive())
                assertEquals(ServerUpdate(endpoint.host, sensors.value), updates.receive())
                sensors.value = SensorSnapshot(5f, Acceleration(-2.3f, 0f, 9.81f))
                assertEquals(ServerUpdate(endpoint.host, sensors.value), updates.receive())
                stream.cancelAndJoin()
                assertEquals(ServerUpdate(), updates.receive())
            }
        }
    }
}
