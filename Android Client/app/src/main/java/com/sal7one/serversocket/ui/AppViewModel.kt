package com.sal7one.serversocket.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.sal7one.protocol.PairingCode
import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorProtocol
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.serversocket.data.Endpoint
import com.sal7one.serversocket.data.EndpointStore
import com.sal7one.serversocket.data.SensorReadings
import com.sal7one.serversocket.data.isValidHost
import com.sal7one.serversocket.data.parsePort
import com.sal7one.serversocket.data.sensorReadings
import com.sal7one.serversocket.data.streamSensors
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException

enum class ConnectionStatus { DISCONNECTED, CONNECTING, CONNECTED }

enum class ConnectionError {
    INVALID_HOST, INVALID_PORT, INVALID_CODE, NO_SENSORS, UNREACHABLE, TIMEOUT,
    PAIRING_FAILED, BUSY, DISCONNECTED
}

data class UiState(
    val host: String = "",
    val port: String = SensorProtocol.DEFAULT_PORT.toString(),
    val pairingCode: String = "",
    val status: ConnectionStatus = ConnectionStatus.DISCONNECTED,
    val error: ConnectionError? = null,
    val hasLight: Boolean = false,
    val hasAccelerometer: Boolean = false
) {
    override fun toString() = "UiState(status=$status, error=$error)"
}

class AppViewModel internal constructor(
    private val readings: Flow<SensorReadings>,
    loadEndpoint: suspend () -> Endpoint?,
    private val saveEndpoint: suspend (Endpoint) -> Unit,
    private val stream: (Endpoint, PairingCode, StateFlow<SensorSnapshot>) -> Flow<PairingResult>
) : ViewModel() {
    private val _state = MutableStateFlow(UiState())
    val state = _state.asStateFlow()
    private val _sensors = MutableStateFlow(SensorSnapshot())
    val sensors = _sensors.asStateFlow()

    private var endpointEdited = false
    private var sensorJob: Job? = null
    private var connectionJob: Job? = null
    private val connectionLock = Mutex()

    init {
        viewModelScope.launch {
            val saved = loadEndpoint() ?: return@launch
            if (!endpointEdited) {
                _state.value = state.value.copy(host = saved.host, port = saved.port.toString())
            }
        }
    }

    fun onForeground() {
        if (sensorJob?.isActive == true) return
        sensorJob = viewModelScope.launch {
            readings.collect {
                val previous = state.value
                if (previous.hasLight != it.hasLight || previous.hasAccelerometer != it.hasAccelerometer) {
                    _state.value = previous.copy(
                        hasLight = it.hasLight,
                        hasAccelerometer = it.hasAccelerometer
                    )
                }
                _sensors.value = it.snapshot
            }
        }
    }

    fun onBackground() {
        sensorJob?.cancel()
        disconnect()
        _sensors.value = SensorSnapshot()
        _state.value = state.value.copy(hasLight = false, hasAccelerometer = false)
    }

    fun updateHost(value: String) {
        if (state.value.status != ConnectionStatus.DISCONNECTED) return
        endpointEdited = true
        _state.value = state.value.copy(host = value, error = null)
    }

    fun updatePort(value: String) {
        if (state.value.status != ConnectionStatus.DISCONNECTED) return
        endpointEdited = true
        _state.value = state.value.copy(port = value, error = null)
    }

    fun updatePairingCode(value: String) {
        if (state.value.status != ConnectionStatus.DISCONNECTED) return
        _state.value = state.value.copy(pairingCode = value, error = null)
    }

    fun toggleConnection() {
        val form = state.value
        if (form.status != ConnectionStatus.DISCONNECTED) {
            disconnect()
            return
        }

        val host = form.host.trim()
        if (!isValidHost(host)) return stopped(ConnectionError.INVALID_HOST)
        val port = parsePort(form.port.trim()) ?: return stopped(ConnectionError.INVALID_PORT)
        val code = PairingCode.parse(form.pairingCode) ?: return stopped(ConnectionError.INVALID_CODE)
        if (!form.hasLight && !form.hasAccelerometer) return stopped(ConnectionError.NO_SENSORS)

        _state.value = form.copy(status = ConnectionStatus.CONNECTING, error = null)
        connectionJob = viewModelScope.launch {
            // Rapid cancellation and reconnect must wait for the old socket's cleanup.
            connectionLock.withLock { connect(Endpoint(host, port), code) }
        }
    }

    private suspend fun connect(endpoint: Endpoint, code: PairingCode) {
        try {
            stream(endpoint, code, sensors).collect { result ->
                when (result) {
                    PairingResult.REJECTED -> stopped(ConnectionError.PAIRING_FAILED)
                    PairingResult.BUSY -> stopped(ConnectionError.BUSY)
                    PairingResult.ACCEPTED -> {
                        _state.value = state.value.copy(status = ConnectionStatus.CONNECTED)
                        viewModelScope.launch { saveEndpoint(endpoint) }
                    }
                }
            }
            if (state.value.status == ConnectionStatus.CONNECTED) stopped(ConnectionError.DISCONNECTED)
        } catch (error: IOException) {
            // Closing a cancelled socket also throws. It must never overwrite a new attempt.
            currentCoroutineContext().ensureActive()
            stopped(
                when {
                    error is SocketTimeoutException -> ConnectionError.TIMEOUT
                    error is SSLHandshakeException -> ConnectionError.PAIRING_FAILED
                    state.value.status == ConnectionStatus.CONNECTED -> ConnectionError.DISCONNECTED
                    else -> ConnectionError.UNREACHABLE
                }
            )
        } catch (_: SecurityException) {
            currentCoroutineContext().ensureActive()
            stopped(ConnectionError.UNREACHABLE)
        }
    }

    private fun disconnect() {
        connectionJob?.cancel()
        stopped(null)
    }

    private fun stopped(error: ConnectionError?) {
        _state.value = state.value.copy(status = ConnectionStatus.DISCONNECTED, error = error)
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val application = checkNotNull(this[APPLICATION_KEY])
                val store = EndpointStore(application)
                AppViewModel(sensorReadings(application), store::load, store::save, ::streamSensors)
            }
        }
    }
}
