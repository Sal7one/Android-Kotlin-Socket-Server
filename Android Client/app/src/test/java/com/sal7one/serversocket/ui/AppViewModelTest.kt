package com.sal7one.serversocket.ui

import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.serversocket.data.Endpoint
import com.sal7one.serversocket.data.SensorReadings
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import java.io.EOFException
import java.net.ConnectException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val readings = MutableStateFlow(SensorReadings(true, true))
    private val saved = mutableListOf<Endpoint>()
    private val endpoint = Endpoint("10.0.2.2", 35642)
    private val code = "0123-4567-89ab-cdef-0123-4567"

    @BeforeTest fun setUp() = Dispatchers.setMain(StandardTestDispatcher())
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(
        load: suspend () -> Endpoint? = { endpoint },
        connect: () -> Flow<PairingResult> = { error("Unexpected connection") }
    ) = AppViewModel(readings, load, { saved.add(it) }) { _, _, _ -> connect() }.apply {
        updatePairingCode(code)
        onForeground()
    }

    @Test
    fun latePreferencesNeverReplaceEdits() = runTest {
        val pending = CompletableDeferred<Endpoint>()
        val model = viewModel(load = { pending.await() })
        runCurrent()
        model.updateHost("192.168.1.5")
        model.updatePort("4567")
        pending.complete(endpoint)
        runCurrent()
        assertEquals("192.168.1.5", model.state.value.host)
        assertEquals("4567", model.state.value.port)
        model.onBackground()
    }

    @Test
    fun formErrorsPreventOpeningSockets() = runTest {
        readings.value = SensorReadings(false, false)
        val model = viewModel()
        runCurrent()
        model.updateHost("127.1")
        model.toggleConnection()
        assertEquals(ConnectionError.INVALID_HOST, model.state.value.error)
        model.updateHost("127.0.0.1")
        model.updatePort("65536")
        model.toggleConnection()
        assertEquals(ConnectionError.INVALID_PORT, model.state.value.error)
        model.updatePort("65535")
        model.updatePairingCode("bad")
        model.toggleConnection()
        assertEquals(ConnectionError.INVALID_CODE, model.state.value.error)
        model.updatePairingCode(code)
        model.toggleConnection()
        assertEquals(ConnectionError.NO_SENSORS, model.state.value.error)
        assertTrue(saved.isEmpty())
        model.onBackground()
    }

    @Test
    fun foregroundPreviewAndStreamingHaveOneRegistrationAndEndTogether() = runTest {
        var closed = false
        val model = viewModel {
            flow {
                emit(PairingResult.ACCEPTED)
                try {
                    awaitCancellation()
                } finally {
                    closed = true
                }
            }
        }
        model.onForeground()
        runCurrent()
        assertEquals(1, readings.subscriptionCount.value)
        val snapshot = SensorSnapshot(acceleration = Acceleration(-0.75f, 0f, 9.81f))
        readings.value = SensorReadings(false, true, snapshot)
        runCurrent()
        assertEquals(snapshot, model.sensors.value)
        model.toggleConnection()
        assertEquals(ConnectionStatus.CONNECTING, model.state.value.status)
        runCurrent()
        assertEquals(ConnectionStatus.CONNECTED, model.state.value.status)
        model.updateHost("1.2.3.4")
        assertEquals(endpoint.host, model.state.value.host)
        assertEquals(listOf(endpoint), saved)
        model.onBackground()
        runCurrent()
        assertTrue(closed)
        assertEquals(0, readings.subscriptionCount.value)
        assertEquals(ConnectionStatus.DISCONNECTED, model.state.value.status)
        assertEquals(SensorSnapshot(), model.sensors.value)
        model.onForeground()
        runCurrent()
        assertEquals(1, readings.subscriptionCount.value)
        assertEquals(ConnectionStatus.DISCONNECTED, model.state.value.status)
        model.onBackground()
    }

    @Test
    fun rapidReconnectWaitsForCancelledSessionCleanup() = runTest {
        var attempts = 0
        val model = viewModel {
            flow {
                if (++attempts == 1) {
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) { delay(500) }
                    }
                }
                emit(PairingResult.ACCEPTED)
                awaitCancellation()
            }
        }
        runCurrent()
        model.toggleConnection()
        runCurrent()
        model.toggleConnection()
        model.toggleConnection()
        runCurrent()
        assertEquals(1, attempts)
        assertEquals(ConnectionStatus.CONNECTING, model.state.value.status)
        advanceTimeBy(501)
        assertEquals(2, attempts)
        assertEquals(ConnectionStatus.CONNECTED, model.state.value.status)
        assertNull(model.state.value.error)
        model.onBackground()
    }

    @Test
    fun failuresAreActionableAndOnlyAcceptedEndpointsPersist() = runTest {
        val outcomes = listOf(
            flowOf(PairingResult.REJECTED) to ConnectionError.PAIRING_FAILED,
            flowOf(PairingResult.BUSY) to ConnectionError.BUSY,
            flow<Nothing> { throw SSLHandshakeException("pin") } to ConnectionError.PAIRING_FAILED,
            flow<Nothing> { throw ConnectException() } to ConnectionError.UNREACHABLE,
            flow<Nothing> { throw SocketTimeoutException() } to ConnectionError.TIMEOUT,
            flow { emit(PairingResult.ACCEPTED); throw EOFException() } to ConnectionError.DISCONNECTED
        )
        for ((result, expected) in outcomes) {
            val model = viewModel { result }
            runCurrent()
            model.toggleConnection()
            runCurrent()
            assertEquals(ConnectionStatus.DISCONNECTED, model.state.value.status)
            assertEquals(expected, model.state.value.error)
            model.onBackground()
        }
        assertEquals(listOf(endpoint), saved)
    }
}
