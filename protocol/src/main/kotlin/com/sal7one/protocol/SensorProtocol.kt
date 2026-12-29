package com.sal7one.protocol

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.ProtocolException
import java.net.Socket
import java.nio.ByteBuffer
import javax.net.ssl.SSLSocket

data class Acceleration(val x: Float, val y: Float, val z: Float)

data class SensorSnapshot(val light: Float? = null, val acceleration: Acceleration? = null)

enum class PairingResult(internal val id: Int) { ACCEPTED(1), REJECTED(2), BUSY(3) }

/**
 * Version 1. All multibyte values are big-endian. No peer controls a buffer
 * size, and each frame is sent as one write to avoid fragmenting TLS records.
 */
object SensorProtocol {
    const val DEFAULT_PORT = 35642
    private const val MAGIC = 0x53534B31 // SSK1
    private const val ACK = 0x06
    private const val SAMPLE = 0x10
    private const val LIGHT = 1
    private const val MOTION = 2
    private const val MAX_FRAME = 1 + 4 * Float.SIZE_BYTES

    fun secureClient(connected: Socket, code: PairingCode): SSLSocket = connectTls(connected, code)

    fun pair(input: DataInputStream, output: DataOutputStream, code: PairingCode): PairingResult {
        val secret = code.secret()
        output.write(ByteBuffer.allocate(Int.SIZE_BYTES + secret.size).putInt(MAGIC).put(secret).array())
        output.flush()
        val id = input.readUnsignedByte()
        return PairingResult.entries.firstOrNull { it.id == id }
            ?: throw ProtocolException("Unknown pairing response")
    }

    fun authenticate(input: DataInputStream, code: PairingCode): Boolean =
        input.readInt() == MAGIC && code.matchesSecret(input)

    fun respond(output: DataOutputStream, result: PairingResult) {
        output.writeByte(result.id)
        output.flush()
    }

    fun sendSample(output: DataOutputStream, sample: SensorSnapshot) {
        validate(sample)
        val frame = ByteBuffer.allocate(MAX_FRAME)
        var header = SAMPLE
        frame.position(1)
        sample.light?.let {
            header = header or LIGHT
            frame.putFloat(it)
        }
        sample.acceleration?.let {
            header = header or MOTION
            frame.putFloat(it.x).putFloat(it.y).putFloat(it.z)
        }
        frame.put(0, header.toByte())
        output.write(frame.array(), 0, frame.position())
        output.flush()
    }

    fun readSample(input: DataInputStream): SensorSnapshot {
        val header = input.readUnsignedByte()
        if (header !in SAMPLE..(SAMPLE or LIGHT or MOTION)) throw ProtocolException("Invalid sample header")
        val light = if (header and LIGHT != 0) input.readFloat() else null
        val motion = if (header and MOTION != 0) {
            Acceleration(input.readFloat(), input.readFloat(), input.readFloat())
        } else null
        return SensorSnapshot(light, motion).also(::validate)
    }

    private fun validate(sample: SensorSnapshot) {
        sample.light?.let {
            if (!it.isFinite() || it < 0) throw ProtocolException("Invalid light level")
        }
        sample.acceleration?.let {
            if (!it.x.isFinite() || !it.y.isFinite() || !it.z.isFinite()) {
                throw ProtocolException("Invalid acceleration")
            }
        }
    }

    fun acknowledge(output: DataOutputStream) {
        output.writeByte(ACK)
        output.flush()
    }

    fun readAck(input: DataInputStream) {
        if (input.readUnsignedByte() != ACK) throw ProtocolException("Expected acknowledgement")
    }
}
