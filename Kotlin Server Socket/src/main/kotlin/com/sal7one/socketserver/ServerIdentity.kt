package com.sal7one.socketserver

import com.sal7one.protocol.PairingCode
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.temporal.ChronoUnit.DAYS
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** In-memory TLS credentials. Restarting the receiver invalidates the previous pairing code. */
class ServerIdentity private constructor(val context: SSLContext, val code: PairingCode) {
    val pairingCode: String get() = code.display()

    companion object {
        fun create(): ServerIdentity {
            val keys = KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"))
            }.generateKeyPair()
            val name = X500Name("CN=Sensor Socket")
            val now = Instant.now()
            val certificate = JcaX509v3CertificateBuilder(
                name, BigInteger(128, SecureRandom()).add(BigInteger.ONE),
                Date.from(now.minus(1, DAYS)), Date.from(now.plus(365, DAYS)),
                name, keys.public,
            ).addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
                .build(JcaContentSignerBuilder("SHA256withECDSA").build(keys.private))
            val leaf = JcaX509CertificateConverter().getCertificate(certificate)

            // This keystore is never serialized.
            val password = CharArray(0)
            val store = KeyStore.getInstance("PKCS12").apply {
                load(null, null)
                setKeyEntry("receiver", keys.private, password, arrayOf(leaf))
            }
            val managers = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            managers.init(store, password)
            val context = SSLContext.getInstance("TLS").apply {
                init(managers.keyManagers, null, null)
            }
            return ServerIdentity(context, PairingCode.create(keys.public))
        }
    }
}
