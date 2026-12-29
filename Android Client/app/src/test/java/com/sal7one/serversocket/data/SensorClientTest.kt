package com.sal7one.serversocket.data

import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.SensorProtocol
import com.sal7one.protocol.SensorSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SensorClientTest {
    @Test
    fun burstConflatesToLatestSnapshotAndQuietSensorsStillSendHeartbeat() = runTest {
        val responses = ByteArrayOutputStream()
        val ack = DataOutputStream(responses)
        repeat(3) { SensorProtocol.acknowledge(ack) }
        val input = DataInputStream(responses.toByteArray().inputStream())
        val frames = ByteArrayOutputStream()
        val initial = SensorSnapshot(acceleration = Acceleration(-0.5f, 0f, 9.8f))
        val sensors = MutableStateFlow(initial)
        val stream = launch { streamSamples(sensors, input, DataOutputStream(frames)) }
        runCurrent()
        val size = frames.size()
        repeat(500) { sensors.value = initial.copy(light = it.toFloat()) }
        advanceTimeBy(49)
        assertEquals(size, frames.size())
        advanceTimeBy(2_100)
        stream.cancelAndJoin()

        val sent = DataInputStream(frames.toByteArray().inputStream())
        assertEquals(initial, SensorProtocol.readSample(sent))
        assertEquals(initial.copy(light = 499f), SensorProtocol.readSample(sent))
        assertEquals(initial.copy(light = 499f), SensorProtocol.readSample(sent))
        assertEquals(-1, sent.read())
    }

    @Test
    fun missingAckStopsAfterOneFrame() = runTest {
        val input = DataInputStream(ByteArray(0).inputStream())
        val frames = ByteArrayOutputStream()
        val sensors = MutableStateFlow(SensorSnapshot(light = 0f))
        assertFailsWith<EOFException> { streamSamples(sensors, input, DataOutputStream(frames)) }
        val sent = DataInputStream(frames.toByteArray().inputStream())
        assertEquals(sensors.value, SensorProtocol.readSample(sent))
        assertEquals(-1, sent.read())
    }

    @Test
    fun cancellationUnblocksAnUnresponsiveTlsPeer() = runBlocking {
        val host = "127.0.0.1"
        val code = checkNotNull(PairingCode.parse("0123456789abcdef01234567"))
        ServerSocket(0, 1, InetAddress.getByName(host)).use { listener ->
            listener.soTimeout = 5_000
            val endpoint = Endpoint(host, listener.localPort)
            val session = launch {
                streamSensors(endpoint, code, MutableStateFlow(SensorSnapshot())).collect()
            }
            withContext(Dispatchers.IO) {
                listener.accept().use { peer ->
                    peer.soTimeout = 5_000
                    val input = peer.getInputStream()
                    assertTrue(input.read() >= 0)
                    withTimeout(2_000) { session.cancelAndJoin() }
                    // Drain the remaining TLS ClientHello and verify that TCP closed.
                    input.copyTo(ByteArrayOutputStream())
                    assertEquals(-1, input.read())
                }
            }
        }
    }
}
