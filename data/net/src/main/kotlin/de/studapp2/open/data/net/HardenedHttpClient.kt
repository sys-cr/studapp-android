// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.net

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.android.Android
import io.ktor.client.engine.android.AndroidEngineConfig
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Builds an HTTP client that speaks TLS 1.3 or TLS 1.2 only.
 *
 * Transport rule: TLS 1.3 preferred, TLS 1.2 minimum; TLS 1.1, TLS 1.0 and SSL
 * are never negotiated. No certificate pinning – the platform trust store
 * decides, for every host.
 *
 * The app's Ktor clients go through here; connections that need a raw
 * [javax.net.ssl.HttpsURLConnection] use [tlsFloorSocketFactory] instead, so
 * the transport rule stays one decision. Android's network-security-config
 * cannot express a protocol version, so the rule lives on the socket factory.
 *
 * The rule applies to every host, including the Stud.IP instance of whichever
 * institution the user signs in to; those hosts are not known at build time.
 *
 * This client does not decide about plain HTTP: the TLS rule only applies once
 * a handshake starts. Whether cleartext is allowed at all is the network
 * security config's call – forbidden everywhere in release, and in debug builds
 * allowed only to a local test server on the device's loopback.
 */
public fun studAppHttpClient(
    block: HttpClientConfig<AndroidEngineConfig>.() -> Unit = {},
): HttpClient = HttpClient(Android) {
    engine {
        sslManager = { connection -> connection.sslSocketFactory = tlsFloorSocketFactory }
    }
    block()
}

/**
 * The transport rule (TLS 1.3 preferred, TLS 1.2 minimum) as a plain socket
 * factory, for the few connections that cannot go through [studAppHttpClient]
 * (AppAuth's token endpoint, file downloads). Stateless and safe to share.
 */
public val tlsFloorSocketFactory: SSLSocketFactory =
    TlsFloorSocketFactory(SSLSocketFactory.getDefault() as SSLSocketFactory)

/**
 * Wraps a socket factory and enables only TLS 1.3 and TLS 1.2 on the sockets
 * it hands out. The handshake negotiates the highest version both sides
 * support, so TLS 1.3 is used whenever the server offers it.
 */
internal class TlsFloorSocketFactory(
    private val delegate: SSLSocketFactory,
) : SSLSocketFactory() {

    override fun getDefaultCipherSuites(): Array<String> = delegate.defaultCipherSuites

    override fun getSupportedCipherSuites(): Array<String> = delegate.supportedCipherSuites

    override fun createSocket(): Socket = harden(delegate.createSocket())

    override fun createSocket(host: String?, port: Int): Socket = harden(delegate.createSocket(host, port))

    override fun createSocket(
        host: String?,
        port: Int,
        localHost: InetAddress?,
        localPort: Int,
    ): Socket = harden(delegate.createSocket(host, port, localHost, localPort))

    override fun createSocket(host: InetAddress?, port: Int): Socket = harden(delegate.createSocket(host, port))

    override fun createSocket(
        address: InetAddress?,
        port: Int,
        localAddress: InetAddress?,
        localPort: Int,
    ): Socket = harden(delegate.createSocket(address, port, localAddress, localPort))

    override fun createSocket(
        socket: Socket?,
        host: String?,
        port: Int,
        autoClose: Boolean,
    ): Socket = harden(delegate.createSocket(socket, host, port, autoClose))

    /** Enables the [ALLOWED_PROTOCOLS] the platform supports, and nothing else. */
    internal fun harden(socket: Socket): Socket {
        if (socket !is SSLSocket) return socket
        val allowed = socket.supportedProtocols.filter { it in ALLOWED_PROTOCOLS }
        // Never leave a socket with no protocol at all: an empty list throws on
        // assignment. A platform without TLS 1.2 or 1.3 fails the handshake.
        if (allowed.isNotEmpty()) {
            socket.enabledProtocols = allowed.toTypedArray()
        }
        return socket
    }

    internal companion object {
        /** TLS 1.3 (preferred) and TLS 1.2 (minimum). */
        val ALLOWED_PROTOCOLS: Set<String> = setOf("TLSv1.3", "TLSv1.2")

        /** Never negotiated. */
        val LEGACY_PROTOCOLS: Set<String> = setOf("SSLv2", "SSLv3", "TLSv1", "TLSv1.1")
    }
}
