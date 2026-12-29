package com.sal7one.protocol

import java.io.DataInputStream
import java.security.MessageDigest
import java.security.PublicKey
import java.security.SecureRandom

/**
 * The first 8 bytes identify the ephemeral server key. The final 4 bytes are a
 * separate random credential sent only inside the pinned TLS connection.
 * Never persist or log the display value.
 */
class PairingCode private constructor(private val bytes: ByteArray) {
    fun display(): String = bytes.toHexString(HexFormat.UpperCase).chunked(4).joinToString(" ")

    internal fun matchesKey(key: PublicKey): Boolean =
        MessageDigest.isEqual(bytes.copyOf(PIN_SIZE), pin(key))

    internal fun matchesSecret(input: DataInputStream): Boolean {
        val offered = ByteArray(SECRET_SIZE)
        input.readFully(offered)
        return MessageDigest.isEqual(secret(), offered)
    }

    internal fun secret(): ByteArray = bytes.copyOfRange(PIN_SIZE, bytes.size)

    companion object {
        private const val PIN_SIZE = 8
        private const val SECRET_SIZE = 4
        private const val DIGITS = (PIN_SIZE + SECRET_SIZE) * 2

        private fun pin(key: PublicKey) =
            MessageDigest.getInstance("SHA-256").digest(key.encoded).copyOf(PIN_SIZE)

        fun create(key: PublicKey): PairingCode {
            val secret = ByteArray(SECRET_SIZE)
            SecureRandom().nextBytes(secret)
            return PairingCode(pin(key) + secret)
        }

        fun parse(text: String): PairingCode? {
            if (text.length !in DIGITS..64) return null
            val hex = text.filterNot { it == ' ' || it == '-' }
            if (hex.length != DIGITS || hex.any { it !in "0123456789abcdefABCDEF" }) return null
            return PairingCode(hex.hexToByteArray())
        }
    }
}
