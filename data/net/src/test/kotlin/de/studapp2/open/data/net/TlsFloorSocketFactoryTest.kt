// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.net

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.InetAddress
import java.net.Socket
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

class TlsFloorSocketFactoryTest {

    private fun socket(): SSLSocket {
        val factory = TlsFloorSocketFactory(SSLSocketFactory.getDefault() as SSLSocketFactory)
        // An unconnected socket already carries the protocol list, so the rule
        // is observable without touching the network.
        return factory.createSocket() as SSLSocket
    }

    @Test
    fun `TLS 1_3 and TLS 1_2 stay enabled`() {
        val enabled = this.socket().enabledProtocols.toSet()
        assertTrue(enabled.contains("TLSv1.3"), "TLS 1.3 must stay enabled")
        assertTrue(enabled.contains("TLSv1.2"), "TLS 1.2 must stay enabled")
    }

    @Test
    fun `every legacy protocol is dropped`() {
        val enabled = this.socket().enabledProtocols.toSet()
        setOf("SSLv2", "SSLv3", "TLSv1", "TLSv1.1").forEach { legacy ->
            assertFalse(enabled.contains(legacy), "$legacy must not be negotiable")
        }
    }

    /** Exactly the allowed protocols the platform supports are enabled. */
    @Test
    fun `only TLS 1_3 and TLS 1_2 are enabled`() {
        val socket = this.socket()
        val expected = socket.supportedProtocols
            .filter { it in TlsFloorSocketFactory.ALLOWED_PROTOCOLS }
            .toSet()
        assertTrue(
            socket.enabledProtocols.toSet() == expected,
            "expected $expected, got ${socket.enabledProtocols.toSet()}",
        )
    }

    /** A plain socket is not a TLS socket and must pass through untouched. */
    @Test
    fun `a non-TLS socket is left alone`() {
        val factory = TlsFloorSocketFactory(SSLSocketFactory.getDefault() as SSLSocketFactory)
        val plain = java.net.Socket()
        assertTrue(factory.harden(plain) === plain)
    }

    @Test
    fun `every way to open a socket applies the floor`() {
        val open = TlsFloorSocketFactory(LegacyFactory)
        val address = InetAddress.getLoopbackAddress()

        listOf(
            open.createSocket(),
            open.createSocket("studip.example.org", 443),
            open.createSocket("studip.example.org", 443, address, 0),
            open.createSocket(address, 443),
            open.createSocket(address, 443, address, 0),
            open.createSocket(Socket(), "studip.example.org", 443, true),
        ).forEach { socket ->
            val enabled = (socket as SSLSocket).enabledProtocols.toSet()
            assertEquals(TlsFloorSocketFactory.ALLOWED_PROTOCOLS, enabled)
        }
    }

    /** Hands out sockets, connected to nothing, that would also speak TLS 1.1. */
    private object LegacyFactory : SSLSocketFactory() {
        private val platform = getDefault() as SSLSocketFactory

        private fun legacy(): Socket = (platform.createSocket() as SSLSocket).apply {
            enabledProtocols = arrayOf("TLSv1.1", "TLSv1.2")
        }

        override fun getDefaultCipherSuites(): Array<String> = platform.defaultCipherSuites

        override fun getSupportedCipherSuites(): Array<String> = platform.supportedCipherSuites

        override fun createSocket(): Socket = legacy()

        override fun createSocket(host: String?, port: Int): Socket = legacy()

        override fun createSocket(host: String?, port: Int, localHost: InetAddress?, localPort: Int): Socket = legacy()

        override fun createSocket(host: InetAddress?, port: Int): Socket = legacy()

        override fun createSocket(
            address: InetAddress?,
            port: Int,
            localAddress: InetAddress?,
            localPort: Int,
        ): Socket = legacy()

        override fun createSocket(socket: Socket?, host: String?, port: Int, autoClose: Boolean): Socket = legacy()
    }
}
