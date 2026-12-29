package com.sal7one.serversocket.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.serversocket.R
import com.sal7one.serversocket.ui.theme.ServerSocketTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model: AppViewModel = viewModel(factory = AppViewModel.Factory)
            LifecycleStartEffect(model) {
                model.onForeground()
                onStopOrDispose {
                    if (!isChangingConfigurations) model.onBackground()
                }
            }
            val state by model.state.collectAsStateWithLifecycle()
            val sensors by model.sensors.collectAsStateWithLifecycle()
            ServerSocketTheme {
                SocketScreen(
                    state = state,
                    readings = { sensors },
                    onHostChange = model::updateHost,
                    onPortChange = model::updatePort,
                    onCodeChange = model::updatePairingCode,
                    onToggle = model::toggleConnection,
                )
            }
        }
    }
}

@Composable
internal fun SocketScreen(
    state: UiState,
    readings: () -> SensorSnapshot,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onToggle: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 24.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            val wide = maxWidth >= 700.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Column(
                modifier = Modifier.widthIn(max = if (wide) 960.dp else 500.dp).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Header(state.status)
                val dashboard = @Composable { modifier: Modifier ->
                    SensorDashboard(state.hasLight, state.hasAccelerometer, readings, modifier)
                }
                val controls = @Composable { modifier: Modifier ->
                    ConnectionPanel(state, onHostChange, onPortChange, onCodeChange, onToggle, modifier)
                }
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        dashboard(Modifier.weight(1f))
                        controls(Modifier.weight(1f))
                    }
                } else {
                    dashboard(Modifier.fillMaxWidth())
                    controls(Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Header(status: ConnectionStatus) {
    val label = when (status) {
        ConnectionStatus.DISCONNECTED -> R.string.local_only
        ConnectionStatus.CONNECTING -> R.string.connecting
        ConnectionStatus.CONNECTED -> R.string.streaming
    }
    val tint = if (status == ConnectionStatus.DISCONNECTED) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        MaterialTheme.colorScheme.primary
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(painterResource(R.drawable.ic_signal), null, Modifier.size(36.dp))
        Text(
            stringResource(R.string.app_name), Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
        )
        Box(Modifier.size(8.dp).background(tint, CircleShape))
        Text(
            stringResource(label), Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = tint, style = MaterialTheme.typography.labelLarge,
        )
    }
}

@PreviewLightDark
@Composable
private fun SocketScreenPreview() {
    ServerSocketTheme {
        SocketScreen(
            state = UiState(hasLight = true, hasAccelerometer = true),
            readings = { SensorSnapshot(364.8f, Acceleration(-1.25f, 0.13f, 9.76f)) },
            onHostChange = {}, onPortChange = {}, onCodeChange = {}, onToggle = {},
        )
    }
}
