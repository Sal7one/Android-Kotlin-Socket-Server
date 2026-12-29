package com.sal7one.serversocket.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.sal7one.serversocket.R

@Composable
internal fun ConnectionPanel(
    state: UiState,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val disconnected = state.status == ConnectionStatus.DISCONNECTED
    val noSensors = !state.hasLight && !state.hasAccelerometer
    val focus = LocalFocusManager.current
    val submit = {
        focus.clearFocus()
        onToggle()
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (disconnected) stringResource(R.string.connect_to_desktop)
                    else stringResource(R.string.endpoint, state.host.trim(), state.port.trim()),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(
                    when (state.status) {
                        ConnectionStatus.DISCONNECTED -> R.string.connection_hint
                        ConnectionStatus.CONNECTING -> R.string.connecting_hint
                        ConnectionStatus.CONNECTED -> R.string.streaming_hint
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (disconnected) {
            AddressFields(state, onHostChange, onPortChange)
            PairingField(state, onCodeChange) { if (!noSensors) submit() }
            val error = if (noSensors) ConnectionError.NO_SENSORS else state.error
            if (error != null) {
                Text(
                    stringResource(error.messageId()),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else if (state.status == ConnectionStatus.CONNECTING) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        Button(
            onClick = submit, enabled = !disconnected || !noSensors,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            shape = RoundedCornerShape(14.dp),
        ) {
            val action = when (state.status) {
                ConnectionStatus.DISCONNECTED -> R.string.connect
                ConnectionStatus.CONNECTING -> R.string.cancel
                ConnectionStatus.CONNECTED -> R.string.disconnect
            }
            Text(stringResource(action), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun AddressFields(state: UiState, onHostChange: (String) -> Unit, onPortChange: (String) -> Unit) {
    val host = @Composable { modifier: Modifier ->
        OutlinedTextField(
            value = state.host, onValueChange = onHostChange,
            modifier = modifier, singleLine = true, shape = RoundedCornerShape(12.dp),
            label = { Text(stringResource(R.string.ip_address)) },
            placeholder = { Text(stringResource(R.string.example_address)) },
            isError = state.error == ConnectionError.INVALID_HOST,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
        )
    }
    val port = @Composable { modifier: Modifier ->
        OutlinedTextField(
            value = state.port, onValueChange = onPortChange,
            modifier = modifier, singleLine = true, shape = RoundedCornerShape(12.dp),
            label = { Text(stringResource(R.string.port)) },
            isError = state.error == ConnectionError.INVALID_PORT,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 290.dp * LocalDensity.current.fontScale) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                host(Modifier.weight(2f))
                port(Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                host(Modifier.fillMaxWidth())
                port(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PairingField(state: UiState, onCodeChange: (String) -> Unit, onDone: () -> Unit) {
    var visible by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { visible = false }
    OutlinedTextField(
        value = state.pairingCode, onValueChange = onCodeChange,
        modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(12.dp),
        label = { Text(stringResource(R.string.pairing_code)) },
        textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        isError = state.error == ConnectionError.INVALID_CODE || state.error == ConnectionError.PAIRING_FAILED,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    painterResource(if (visible) R.drawable.ic_hide else R.drawable.ic_show),
                    stringResource(if (visible) R.string.hide_code else R.string.show_code),
                )
            }
        },
    )
}

private fun ConnectionError.messageId() = when (this) {
    ConnectionError.INVALID_HOST -> R.string.invalid_host
    ConnectionError.INVALID_PORT -> R.string.invalid_port
    ConnectionError.INVALID_CODE -> R.string.invalid_code
    ConnectionError.NO_SENSORS -> R.string.no_sensors
    ConnectionError.UNREACHABLE -> R.string.unreachable
    ConnectionError.TIMEOUT -> R.string.timeout
    ConnectionError.PAIRING_FAILED -> R.string.pairing_failed
    ConnectionError.BUSY -> R.string.busy
    ConnectionError.DISCONNECTED -> R.string.disconnected
}
