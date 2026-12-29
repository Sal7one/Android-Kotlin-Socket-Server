package com.sal7one.serversocket.data

import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorProtocol
import com.sal7one.protocol.SensorSnapshot
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket

private const val IO_TIMEOUT_MS = 5_000
private const val MIN_INTERVAL_MS = 50L
private const val HEARTBEAT_MS = 2_000L

/** Emits one pairing result. An accepted stream runs until collection stops or the peer drops. */
internal fun streamSensors(
    endpoint: Endpoint,
    code: PairingCode,
    sensors: StateFlow<SensorSnapshot>
): Flow<PairingResult> = flow {
    coroutineScope {
        Socket().use { socket ->
            // Cancelling a coroutine alone doesn't interrupt a blocking socket read or connect.
            // Close the underlying TCP socket from a different IO worker even during TLS setup.
            val closer = launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    socket.close()
                }
            }
            try {
                socket.tcpNoDelay = true
                socket.soTimeout = IO_TIMEOUT_MS
                socket.connect(InetSocketAddress(endpoint.host, endpoint.port), IO_TIMEOUT_MS)
                SensorProtocol.secureClient(socket, code).use { tls ->
                    val input = DataInputStream(tls.inputStream)
                    val output = DataOutputStream(tls.outputStream)
                    val result = SensorProtocol.pair(input, output, code)
                    emit(result)
                    if (result == PairingResult.ACCEPTED) streamSamples(sensors, input, output)
                }
            } catch (error: IOException) {
                // Closing a blocked socket reports an I/O error even on normal cancellation.
                ensureActive()
                throw error
            } finally {
                closer.cancel()
            }
        }
    }
}.flowOn(Dispatchers.IO)

/** Only one frame in flight. An idle device still checks the connection every two seconds. */
internal suspend fun streamSamples(
    sensors: StateFlow<SensorSnapshot>,
    input: DataInputStream,
    output: DataOutputStream
) {
    var previous: SensorSnapshot? = null
    while (true) {
        val latest = withTimeoutOrNull(HEARTBEAT_MS) {
            sensors.first { it != previous }
        } ?: sensors.value
        currentCoroutineContext().ensureActive()
        SensorProtocol.sendSample(output, latest)
        SensorProtocol.readAck(input)
        previous = latest
        delay(MIN_INTERVAL_MS)
    }
}
