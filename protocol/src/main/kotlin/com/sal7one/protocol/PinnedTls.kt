package com.sal7one.protocol

import java.net.Socket
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

/** The code obtained directly from the desktop is the trust anchor for this one connection. */
private class ServerPin(private val code: PairingCode) : X509TrustManager {
    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()

    override fun checkClientTrusted(chain: Array<out X509Certificate>, authType: String) {
        throw CertificateException("Client certificates are not supported")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>, authType: String) {
        val leaf = chain.firstOrNull() ?: throw CertificateException("Missing server certificate")
        if (!code.matchesKey(leaf.publicKey)) throw CertificateException("Unexpected server key")
        leaf.checkValidity()
    }
}

internal fun connectTls(connected: Socket, code: PairingCode): SSLSocket {
    val context = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(ServerPin(code)), null)
    }
    val tls = context.socketFactory.createSocket(
        connected, connected.inetAddress.hostAddress, connected.port, true
    ) as SSLSocket
    try {
        tls.soTimeout = connected.soTimeout
        tls.enabledProtocols = tls.supportedProtocols.filter {
            it == "TLSv1.2" || it == "TLSv1.3"
        }.toTypedArray()
        tls.startHandshake()
        return tls
    } catch (error: Exception) {
        connected.close()
        throw error
    }
}
