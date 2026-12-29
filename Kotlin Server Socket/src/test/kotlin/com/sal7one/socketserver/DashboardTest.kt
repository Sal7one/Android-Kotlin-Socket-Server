package com.sal7one.socketserver

import com.sal7one.protocol.Acceleration
import com.sal7one.protocol.SensorSnapshot
import java.awt.Container
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DashboardTest {
    @Test
    fun initialAddressListDoesNotRequireANullSelection() {
        SwingUtilities.invokeAndWait {
            val ip = "192.168.1.50"
            val dashboard = Dashboard(35642, "example", java.util.List.of(ip))
            assertTrue(dashboard.widgets().filterIsInstance<JLabel>().any { it.text == ip })
        }
    }

    @Test
    fun pairingAndLiveReadingsNeverAppearTogether() {
        SwingUtilities.invokeAndWait {
            val code = "0000 0000 0000 0000 0000 0000"
            val dashboard = Dashboard(35642, code, emptyList())
            val addresses = listOf("192.168.1.2")
            fun texts() = dashboard.widgets().filterIsInstance<JLabel>().map { it.text }
            val copy = dashboard.widgets().filterIsInstance<JButton>().single { it.text == "Copy code" }

            assertTrue(code in texts())
            assertTrue(copy.isVisible)
            val sample = SensorSnapshot(acceleration = Acceleration(-9.25f, 0f, 2.5f))
            dashboard.render(addresses, ServerUpdate("192.168.1.3", sample))
            assertFalse(code in texts())
            assertFalse(copy.isVisible)
            assertTrue(texts().containsAll(listOf("192.168.1.2", "192.168.1.3", "—", "-9.25", "0", "2.5")))

            dashboard.render(addresses, ServerUpdate())
            assertEquals(4, texts().count { it == "—" })
            assertFalse("192.168.1.3" in texts())
            assertTrue(code in texts())
            assertTrue(copy.isVisible)
        }
    }

    private fun Container.widgets(): List<Container> =
        listOf(this) + components.filterIsInstance<Container>().flatMap { it.widgets() }
}
