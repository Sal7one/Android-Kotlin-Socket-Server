package com.sal7one.socketserver

import com.sal7one.protocol.PairingResult
import com.sal7one.protocol.SensorProtocol
import com.sal7one.protocol.SensorSnapshot
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import kotlin.concurrent.thread

data class ServerUpdate(
    val peer: String? = null,
    val snapshot: SensorSnapshot = SensorSnapshot(),
    val failure: IOException? = null,
)

/** A single-use listener. Updates are serialized on background threads and should return promptly. */
class SocketServerRepository internal constructor(
    private val identity: ServerIdentity,
    private val handshakeTimeoutMs: Long,
    private val sampleTimeoutMs: Long,
    private val onUpdate: (ServerUpdate) -> Unit,
) : AutoCloseable {
    constructor(identity: ServerIdentity, onUpdate: (ServerUpdate) -> Unit) :
        this(identity, handshakeTimeoutMs = 8_000, sampleTimeoutMs = 10_000, onUpdate)

    private val listener = ServerSocket()
    private val workers = ThreadPoolExecutor(
        0, 4, 30, TimeUnit.SECONDS, SynchronousQueue(),
        { task -> Thread(task, "sensor-client").apply { isDaemon = true } },
    )
    private val watchdog = Executors.newSingleThreadScheduledExecutor { task ->
        Thread(task, "sensor-timeouts").apply { isDaemon = true }
    }

    // Guarded by this server's monitor. Never hold it across a network read or write.
    private val deadlines = mutableMapOf<Socket, Long>()
    private val failures = linkedMapOf<InetAddress, MutableList<Long>>()
    private var streaming = false

    /** Bind synchronously so the caller can handle an unavailable port before showing 'ready'. */
    @Synchronized
    fun start(port: Int): Int {
        check(!listener.isClosed && !listener.isBound) { "Server already started or closed" }
        try {
            listener.bind(InetSocketAddress(port))
        } catch (error: IOException) {
            close()
            throw error
        }
        watchdog.scheduleWithFixedDelay(::expireClients, 250, 250, TimeUnit.MILLISECONDS)
        thread(name = "sensor-listener", isDaemon = true) {
            try {
                while (!listener.isClosed) dispatch(listener.accept())
            } catch (error: IOException) {
                synchronized(this) {
                    if (!listener.isClosed) {
                        close()
                        onUpdate(ServerUpdate(failure = error))
                    }
                }
            }
        }
        return listener.localPort
    }

    @Synchronized
    private fun dispatch(socket: Socket) {
        deadlines[socket] = deadline(handshakeTimeoutMs)
        try {
            workers.execute { serve(socket) }
        } catch (_: RejectedExecutionException) {
            // No backlog of open sockets when all workers are busy or shutdown won the race.
            removeClient(socket)
        }
    }

    private fun serve(socket: Socket) {
        try {
            socket.tcpNoDelay = true
            val peer = socket.inetAddress.hostAddress
            val factory = identity.context.socketFactory
            (factory.createSocket(socket, peer, socket.port, true) as SSLSocket).use { tls ->
                tls.useClientMode = false
                tls.enabledProtocols = arrayOf("TLSv1.3", "TLSv1.2")
                tls.startHandshake()
                val input = DataInputStream(tls.inputStream.buffered())
                val output = DataOutputStream(tls.outputStream.buffered())
                val result = reserve(socket.inetAddress, SensorProtocol.authenticate(input, identity.code))
                if (result != PairingResult.ACCEPTED) {
                    SensorProtocol.respond(output, result)
                    return
                }

                try {
                    SensorProtocol.respond(output, result)
                    publish(socket, ServerUpdate(peer))
                    while (!socket.isClosed) {
                        val snapshot = SensorProtocol.readSample(input)
                        SensorProtocol.acknowledge(output)
                        publish(socket, ServerUpdate(peer, snapshot))
                    }
                } finally {
                    synchronized(this) {
                        streaming = false
                        if (!listener.isClosed) onUpdate(ServerUpdate())
                    }
                }
            }
        } catch (_: IOException) {
            // EOF, invalid frames, TLS failures and timeouts only end this client's session.
        } finally {
            removeClient(socket)
        }
    }

    @Synchronized
    private fun reserve(address: InetAddress, authenticated: Boolean): PairingResult {
        val now = System.nanoTime()
        val attempts = failures[address]
        attempts?.removeIf { now - it >= TimeUnit.SECONDS.toNanos(30) }
        if (attempts != null && attempts.size >= 5) return PairingResult.REJECTED
        if (!authenticated) {
            // Bound even the bookkeeping for unsuccessful pairing attempts.
            if (attempts == null && failures.size >= 64) failures.remove(failures.keys.first())
            failures.getOrPut(address) { mutableListOf() }.add(now)
            return PairingResult.REJECTED
        }
        failures.remove(address)
        if (streaming) return PairingResult.BUSY
        streaming = true
        return PairingResult.ACCEPTED
    }

    @Synchronized
    private fun publish(socket: Socket, update: ServerUpdate) {
        if (socket.isClosed) return
        deadlines[socket] = deadline(sampleTimeoutMs)
        onUpdate(update)
    }

    private fun deadline(timeoutMs: Long) = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMs)

    // SO_TIMEOUT alone restarts on partial reads and cannot interrupt a blocked TLS write.
    // Close the underlying TCP socket if a whole handshake or sample hasn't finished in time.
    @Synchronized
    private fun expireClients() {
        val now = System.nanoTime()
        deadlines.forEach { (socket, deadline) ->
            if (now - deadline >= 0) socket.closeQuietly()
        }
    }

    @Synchronized
    private fun removeClient(socket: Socket) {
        deadlines.remove(socket)
        socket.closeQuietly()
    }

    @Synchronized
    override fun close() {
        listener.closeQuietly()
        watchdog.shutdownNow()
        workers.shutdownNow()
        deadlines.keys.forEach { it.closeQuietly() }
    }

    private fun Closeable.closeQuietly() {
        try {
            close()
        } catch (_: IOException) {
            // Continue closing the other sockets.
        }
    }
}
