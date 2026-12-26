// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.net

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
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
}
