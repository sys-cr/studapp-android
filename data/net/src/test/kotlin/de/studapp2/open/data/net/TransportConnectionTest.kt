// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.net

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/**
 * Plain HTTP only for the local test server on loopback, and only where the
 * platform policy allows it (debug network-security-config). Nothing here
 * connects: opening a URLConnection does not touch the network.
 */
class TransportConnectionTest {

    /** Release network-security-config: cleartext forbidden for every host. */
    private val releasePolicy: (String) -> Boolean = { false }

    /** Debug network-security-config: cleartext allowed for loopback only. */
    private val debugPolicy: (String) -> Boolean = { it == "localhost" || it == "127.0.0.1" }

    /** A (hypothetical) policy allowing cleartext everywhere – the host check must still hold. */
    private val permissivePolicy: (String) -> Boolean = { true }

    @Test
    fun `https always opens with the TLS floor`() {
        val connection = openTransportConnection(URL("https://studip.example.org/token"), releasePolicy)
        assertTrue(connection is HttpsURLConnection)
        assertSame(tlsFloorSocketFactory, (connection as HttpsURLConnection).sslSocketFactory)
    }

    @Test
    fun `release policy rejects plain http, even to loopback`() {
        assertNull(openTransportConnection(URL("http://localhost:8032/token"), releasePolicy))
        assertNull(openTransportConnection(URL("http://127.0.0.1:8032/token"), releasePolicy))
        assertNull(openTransportConnection(URL("http://studip.example.org/token"), releasePolicy))
    }

    @Test
    fun `debug policy accepts plain http to loopback`() {
        assertNotNull(openTransportConnection(URL("http://localhost:8032/token"), debugPolicy))
        assertNotNull(openTransportConnection(URL("http://127.0.0.1:8032/token"), debugPolicy))
    }

    @Test
    fun `plain http to a LAN address or any other host is rejected, whatever the policy says`() {
        assertNull(openTransportConnection(URL("http://192.168.1.10:8032/token"), permissivePolicy))
        assertNull(openTransportConnection(URL("http://10.0.2.2:8032/token"), permissivePolicy))
        assertNull(openTransportConnection(URL("http://studip.example.org/token"), permissivePolicy))
        // Look-alikes of loopback are other hosts.
        assertNull(openTransportConnection(URL("http://localhost.example.org/token"), permissivePolicy))
        assertNull(openTransportConnection(URL("http://127.0.0.1.nip.io/token"), permissivePolicy))
        assertNull(openTransportConnection(URL("http://localhost@studip.example.org/token"), permissivePolicy))
    }

    @Test
    fun `the platform policy is only asked about loopback hosts`() {
        var asked = false
        LoopbackCleartext.permits(URL("http://192.168.1.10/x")) {
            asked = true
            true
        }
        assertFalse(asked)
    }
}
