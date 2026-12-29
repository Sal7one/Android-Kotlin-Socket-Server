package com.sal7one.serversocket

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.SensorSnapshot
import com.sal7one.serversocket.ui.ConnectionError
import com.sal7one.serversocket.ui.ConnectionStatus
import com.sal7one.serversocket.ui.SocketScreen
import com.sal7one.serversocket.ui.UiState
import com.sal7one.serversocket.ui.theme.ServerSocketTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.text.NumberFormat

class SocketScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(UiState())
    private var clicks = 0

    private fun showScreen(snapshot: SensorSnapshot = SensorSnapshot()) {
        compose.setContent {
            ServerSocketTheme {
                SocketScreen(
                    state = state,
                    readings = { snapshot },
                    onHostChange = { state = state.copy(host = it) },
                    onPortChange = { state = state.copy(port = it) },
                    onCodeChange = { state = state.copy(pairingCode = it) },
                    onToggle = { clicks++ },
                )
            }
        }
    }

    @Test
    fun requiresAtLeastOneWorkingSensor() {
        showScreen()
        compose.onNodeWithText("Connect").assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(hasLight = true) }
        compose.onNodeWithText("Connect").assertIsEnabled()
    }

    @Test
    fun editsEndpointAndShowsPairingError() {
        state = UiState(hasLight = true)
        showScreen()
        val fields = compose.onAllNodes(hasSetTextAction())
        fields[0].performTextReplacement("10.0.2.2")
        fields[1].performTextReplacement("5723")
        fields[2].performTextReplacement("1234")
        compose.onNodeWithContentDescription("Show pairing code").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Hide pairing code").assertExists()
        compose.onNodeWithText("Connect").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, clicks)
            assertEquals("10.0.2.2", state.host)
            assertEquals("5723", state.port)
            assertEquals("1234", state.pairingCode)
            state = state.copy(error = ConnectionError.INVALID_CODE)
        }
        compose.onNodeWithText("Enter all 24 characters", substring = true).assertExists()
    }

    @Test
    fun canCancelOrDisconnectWithSignedReadingsAndMissingLight() {
        state = UiState(host = "10.0.2.2", hasAccelerometer = true, status = ConnectionStatus.CONNECTING)
        showScreen(SensorSnapshot(acceleration = Acceleration(-2f, 0f, 9.81f)))
        compose.onNodeWithText("Cancel").performScrollTo().performClick()
        compose.runOnIdle { state = state.copy(status = ConnectionStatus.CONNECTED) }
        compose.onNodeWithText("Unavailable").assertExists()
        compose.onNodeWithText(NumberFormat.getNumberInstance().format(-2)).assertExists()
        compose.onNodeWithText("Streaming").assertExists()
        compose.onNodeWithText("Pairing code").assertDoesNotExist()
        compose.onNodeWithText("Disconnect").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(2, clicks) }
    }
}
