package com.sal7one.protocol

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.ProtocolException
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SensorProtocolTest {
    private val code = checkNotNull(PairingCode.parse("0123 4567 89AB CDEF 1020 3040"))

    @Test
    fun pairingAcceptsManualOrPastedHexButNeverRepairsMistakes() {
        assertEquals("0123 4567 89AB CDEF 1020 3040", code.display())
        assertEquals(code.display(), PairingCode.parse("0123456789abcdef10203040")?.display())
        assertEquals(code.display(), PairingCode.parse("0123-4567-89ab-cdef-1020-3040")?.display())
        listOf("", code.display().drop(1), code.display() + "0", code.display().replace("A", "G"),
            code.display().replace("0", "０"), " ".repeat(65) + code.display()).forEach {
            assertNull(PairingCode.parse(it))
        }
        assertFalse(code.toString().contains("1020"))
    }

    @Test
    fun pairingChecksTheProtocolVersionAndSecret() {
        val output = ByteArrayOutputStream()
        assertEquals(PairingResult.ACCEPTED, SensorProtocol.pair(input(1), DataOutputStream(output), code))
        val bytes = output.toByteArray()
        assertContentEquals(byteArrayOf(0x53, 0x53, 0x4B, 0x31, 0x10, 0x20, 0x30, 0x40), bytes)
        assertTrue(SensorProtocol.authenticate(DataInputStream(bytes.inputStream()), code))
        val wrong = assertNotNull(PairingCode.parse("0123456789abcdef10203041"))
        assertFalse(SensorProtocol.authenticate(DataInputStream(bytes.inputStream()), wrong))
        bytes[3]++
        assertFalse(SensorProtocol.authenticate(DataInputStream(bytes.inputStream()), code))
        assertFailsWith<EOFException> {
            SensorProtocol.authenticate(input(0x53, 0x53, 0x4b, 0x31, 0x10), code)
        }
        assertFailsWith<ProtocolException> {
            SensorProtocol.pair(input(0), DataOutputStream(output), code)
        }
        assertFailsWith<ProtocolException> { SensorProtocol.readAck(input(0)) }
    }

    @Test
    fun backToBackFramesPreserveSignsZerosSmallNumbersAndMissingValues() {
        val axes = Acceleration(-9.81f, -0f, 1e-7f)
        val samples = listOf(
            SensorSnapshot(), SensorSnapshot(0f), SensorSnapshot(acceleration = axes),
            SensorSnapshot(16_000.5f, axes),
        )
        val bytes = ByteArrayOutputStream()
        samples.forEach { SensorProtocol.sendSample(DataOutputStream(bytes), it) }
        assertEquals(1 + 5 + 13 + 17, bytes.size())
        val input = DataInputStream(bytes.toByteArray().inputStream())
        samples.forEach { assertEquals(it, SensorProtocol.readSample(input)) }
        assertEquals(-1, input.read())
    }

    @Test
    fun truncatedFramesAndUnknownTypesNeverBecomeSamples() {
        val full = ByteArrayOutputStream()
        SensorProtocol.sendSample(DataOutputStream(full), SensorSnapshot(4f, Acceleration(1f, 2f, 3f)))
        for (length in 0 until full.size()) {
            val input = DataInputStream(full.toByteArray().copyOf(length).inputStream())
            assertFailsWith<EOFException> { SensorProtocol.readSample(input) }
        }
        for (header in 0..255) {
            if (header !in 0x10..0x13) {
                assertFailsWith<ProtocolException> { SensorProtocol.readSample(input(header.toByte())) }
            }
        }
    }

    @Test
    fun invalidFloatsAreRejectedOnBothSides() {
        for (value in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -1f)) {
            val bytes = ByteArrayOutputStream()
            val output = DataOutputStream(bytes)
            assertFailsWith<ProtocolException> { SensorProtocol.sendSample(output, SensorSnapshot(value)) }
            assertEquals(0, bytes.size())
            output.writeByte(0x11)
            output.writeFloat(value)
            assertFailsWith<ProtocolException> {
                SensorProtocol.readSample(DataInputStream(bytes.toByteArray().inputStream()))
            }
            if (!value.isFinite()) {
                for (axis in 0..2) {
                    bytes.reset()
                    output.writeByte(0x12)
                    repeat(3) { output.writeFloat(if (it == axis) value else -1f) }
                    assertFailsWith<ProtocolException> {
                        SensorProtocol.readSample(DataInputStream(bytes.toByteArray().inputStream()))
                    }
                }
            }
        }
    }

    private fun input(vararg bytes: Byte) = DataInputStream(bytes.inputStream())
}
