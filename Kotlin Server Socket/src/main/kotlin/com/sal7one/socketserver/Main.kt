package com.sal7one.socketserver

import com.sal7one.protocol.SensorProtocol.DEFAULT_PORT
import java.awt.GraphicsEnvironment
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.net.BindException
import java.security.GeneralSecurityException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import javax.swing.Timer

fun main() {
    if (GraphicsEnvironment.isHeadless()) {
        System.err.println("Sensor Socket needs a graphical session to display the pairing code.")
        return
    }

    try {
        runReceiver()
    } catch (error: Exception) {
        val message = when (error) {
            is BindException -> "Port $DEFAULT_PORT is in use. Close the other server and try again."
            is GeneralSecurityException -> "Could not create a TLS identity. Check your Java installation."
            else -> "Could not start the receiver. Check your network settings and try again."
        }
        SwingUtilities.invokeAndWait {
            JOptionPane.showMessageDialog(null, message, "Sensor Socket", JOptionPane.ERROR_MESSAGE)
        }
    }
}

private fun runReceiver() {
    val identity = ServerIdentity.create()
    val latest = AtomicReference(ServerUpdate())
    SocketServerRepository(identity, latest::set).use { receiver ->
        val port = receiver.start(DEFAULT_PORT)
        val addresses = AtomicReference(lanAddresses())
        val closed = CountDownLatch(1)

        SwingUtilities.invokeAndWait {
            val frame = AppFrame(port, identity.pairingCode, addresses.get())

            // One slot for the most recent sample. Never enqueue a Swing task per network frame.
            val refresh = Timer(100) {
                val update = latest.get()
                if (update.failure != null) {
                    (it.source as Timer).stop()
                    JOptionPane.showMessageDialog(
                        frame, "The listener stopped. Check your network and reopen Sensor Socket.",
                        "Server stopped", JOptionPane.ERROR_MESSAGE,
                    )
                    frame.dispose()
                } else {
                    frame.render(addresses.get(), update)
                }
            }
            frame.addWindowListener(object : WindowAdapter() {
                override fun windowClosing(event: WindowEvent) {
                    if (latest.get().peer == null || JOptionPane.showConfirmDialog(
                            frame, "Disconnect the phone and close Sensor Socket?", "Stop streaming?",
                            JOptionPane.YES_NO_OPTION,
                        ) == JOptionPane.YES_OPTION
                    ) {
                        frame.dispose()
                    }
                }

                override fun windowClosed(event: WindowEvent) {
                    refresh.stop()
                    closed.countDown()
                }
            })
            frame.isVisible = true
            refresh.start()
        }

        // Keep interface enumeration and server shutdown off the event dispatch thread.
        while (!closed.await(10, TimeUnit.SECONDS)) {
            addresses.set(lanAddresses())
        }
    }
}
