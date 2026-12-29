package com.sal7one.socketserver

import com.sal7one.protocol.SensorSnapshot
import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.CardLayout
import java.awt.Color
import java.awt.Component
import java.awt.Font
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GridLayout
import java.awt.LayoutManager
import java.awt.RenderingHints
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import javax.swing.BorderFactory.createEmptyBorder
import javax.swing.DefaultComboBoxModel
import javax.swing.Icon
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JFrame
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.Timer
import kotlin.math.abs

private val ink = Color(0x112C38)
private val muted = Color(0x4D6671)
private val teal = Color(0x00796B)

internal class AppFrame(port: Int, pairingCode: String, addresses: List<String>) : JFrame("Sensor Socket") {
    private val dashboard = Dashboard(port, pairingCode, addresses)

    init {
        defaultCloseOperation = DO_NOTHING_ON_CLOSE
        contentPane = dashboard
        pack()
        minimumSize = size
        setLocationRelativeTo(null)
    }

    fun render(addresses: List<String>, update: ServerUpdate) = dashboard.render(addresses, update)
}

internal class Dashboard(port: Int, private val code: String, addresses: List<String>) : JPanel(BorderLayout(0, 16)) {
    private val status = label("", 14, teal, Font.BOLD)
    private val hint = label("", 14, muted)
    private val address = JComboBox<String>()
    private val singleAddress = label("", 21, style = Font.BOLD, family = Font.MONOSPACED)
    private val addressCards = CardLayout()
    private val addressField = JPanel(addressCards).apply {
        isOpaque = false
        add(singleAddress, "single")
        add(address, "multiple")
    }
    private val codeLabel = label("Pairing code", 14, muted)
    private val codeValue = label(code, 21, style = Font.BOLD, family = Font.MONOSPACED)
    private val copy = JButton("Copy code")
    private val resetCopy = Timer(2000) { copy.text = "Copy code" }.apply { isRepeats = false }
    private val readings = List(4) { label("—", 23, Color.WHITE, Font.BOLD, Font.MONOSPACED) }
    private val decimal = DecimalFormat("0.##", DecimalFormatSymbols(Locale.ROOT))
    private val integer = DecimalFormat("#,##0", DecimalFormatSymbols(Locale.ROOT))
    private val scientific = DecimalFormat("0.0E0", DecimalFormatSymbols(Locale.ROOT))

    private var previousAddresses: List<String>? = null
    private var previous: ServerUpdate? = null

    init {
        background = Color(0xF4F8F7)
        border = createEmptyBorder(24, 24, 24, 24)

        val header = row().apply {
            add(label("Sensor Socket", 23, style = Font.BOLD).apply {
                icon = Pulse
                iconTextGap = 12
            }, BorderLayout.WEST)
            add(status, BorderLayout.EAST)
        }
        add(header, BorderLayout.NORTH)

        address.font = Font(Font.MONOSPACED, Font.BOLD, 18)
        address.prototypeDisplayValue = "255.255.255.255"
        address.accessibleContext.accessibleName = "Server IP address"
        address.toolTipText = "Use the address on your phone’s network. The server listens on all interfaces."
        copy.addActionListener {
            try {
                Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(code), null)
                copy.text = "Copied"
            } catch (_: IllegalStateException) {
                copy.text = "Clipboard busy"
            } catch (_: SecurityException) {
                copy.text = "Copy blocked"
            }
            resetCopy.restart()
        }

        val settings = surface(Color.WHITE, BorderLayout(0, 20)).apply {
            add(hint, BorderLayout.NORTH)
            add(JPanel(GridLayout(1, 2, 28, 0)).apply {
                isOpaque = false
                add(field(label("Server IP", 14, muted), addressField))
                add(field(label("Port", 14, muted), label("$port", 21, style = Font.BOLD, family = Font.MONOSPACED)))
            }, BorderLayout.CENTER)
            add(field(codeLabel, row().apply {
                add(codeValue, BorderLayout.CENTER)
                add(copy, BorderLayout.EAST)
            }), BorderLayout.SOUTH)
        }
        add(settings, BorderLayout.CENTER)

        val sensors = surface(ink, GridLayout(1, 4, 16, 0)).apply {
            val colors = listOf(0xFFD78A, 0x72E2C6, 0x99D1FF, 0xFFC990)
            val titles = listOf("Light · lx", "Accel X · m/s²", "Accel Y · m/s²", "Accel Z · m/s²")
            titles.forEachIndexed { index, title ->
                add(field(label(title, 14, Color(colors[index]), Font.BOLD), readings[index]))
            }
        }
        add(sensors, BorderLayout.SOUTH)
        render(addresses, ServerUpdate())
    }

    fun render(addresses: List<String>, update: ServerUpdate) {
        if (previousAddresses != addresses) {
            val selected = address.selectedItem
            address.model = DefaultComboBoxModel(addresses.toTypedArray())
            if (selected != null && selected in addresses) address.selectedItem = selected
            singleAddress.text = addresses.firstOrNull() ?: "No LAN address"
            addressCards.show(addressField, if (addresses.size > 1) "multiple" else "single")
        }

        if (previousAddresses != addresses || previous?.peer != update.peer) {
            val connected = update.peer != null
            status.text = if (connected) "●  Connected" else "Waiting for phone"
            hint.text = when {
                connected -> "Streaming over TLS. Disconnect on the phone to pair another device."
                addresses.isEmpty() -> "Join your phone’s Wi-Fi network. Addresses refresh automatically."
                else -> "Join the same Wi-Fi network, then enter these details in the Android app."
            }
            codeLabel.text = if (connected) "Connected phone" else "Pairing code"
            codeValue.text = update.peer ?: code
            copy.isVisible = !connected
        }
        if (previous?.snapshot != update.snapshot) renderSensors(update.snapshot)
        previous = update
        previousAddresses = addresses
    }

    private fun renderSensors(snapshot: SensorSnapshot) {
        val accel = snapshot.acceleration
        listOf(snapshot.light, accel?.x, accel?.y, accel?.z).forEachIndexed { index, value ->
            readings[index].text = when {
                value == null -> "—"
                abs(value) >= 1_000_000 -> scientific.format(value)
                abs(value) >= 10_000 -> integer.format(value)
                else -> decimal.format(value)
            }
        }
    }
}

private fun label(
    value: String,
    size: Int,
    color: Color = ink,
    style: Int = Font.PLAIN,
    family: String = Font.SANS_SERIF,
) = JLabel(value).apply {
    font = Font(family, style, size)
    foreground = color
}

private fun row() = JPanel(BorderLayout(12, 0)).apply { isOpaque = false }

private fun field(title: JLabel, value: Component) = JPanel(BorderLayout(0, 6)).apply {
    isOpaque = false
    title.labelFor = value
    add(title, BorderLayout.NORTH)
    add(value, BorderLayout.CENTER)
}

private fun surface(color: Color, layout: LayoutManager) = object : JPanel(layout) {
    init {
        isOpaque = false
        border = createEmptyBorder(22, 24, 22, 24)
    }

    override fun paintComponent(g: Graphics) {
        super.paintComponent(g)
        val graphics = g.create() as Graphics2D
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.color = color
        graphics.fillRoundRect(0, 0, width, height, 30, 30)
        graphics.dispose()
    }
}

private object Pulse : Icon {
    override fun getIconWidth() = 40
    override fun getIconHeight() = 40

    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) {
        val graphics = g.create() as Graphics2D
        graphics.translate(x, y)
        graphics.scale(1.25, 1.25)
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        graphics.color = teal
        graphics.fillRoundRect(0, 0, 32, 32, 18, 18)
        graphics.color = Color.WHITE
        graphics.stroke = BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        graphics.drawPolyline(intArrayOf(5, 10, 13, 18, 21, 27), intArrayOf(16, 16, 8, 24, 16, 16), 6)
        graphics.dispose()
    }
}
