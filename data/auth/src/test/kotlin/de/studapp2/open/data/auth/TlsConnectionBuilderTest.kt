// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Token-endpoint transport: HTTPS, or plain HTTP to loopback only where the policy allows it. */
class TlsConnectionBuilderTest {

    private val releasePolicy: (String) -> Boolean = { false }
    private val debugPolicy: (String) -> Boolean = { it == "localhost" || it == "127.0.0.1" }

    @Test
    fun `https token endpoint opens without following redirects`() {
        val connection = TlsConnectionBuilder.openConnection(URL("https://studip.example.org/token"), releasePolicy)
        assertTrue(connection is HttpsURLConnection)
        assertFalse(connection.instanceFollowRedirects)
    }

    @Test
    fun `release policy refuses a plain http token endpoint, loopback included`() {
        assertThrows<IOException> {
            TlsConnectionBuilder.openConnection(URL("http://localhost:8032/token"), releasePolicy)
        }
    }

    @Test
    fun `debug policy allows the loopback test server but no LAN host`() {
        val connection = TlsConnectionBuilder.openConnection(URL("http://localhost:8032/token"), debugPolicy)
        assertFalse(connection.instanceFollowRedirects)
        assertThrows<IOException> {
            TlsConnectionBuilder.openConnection(URL("http://192.168.1.10:8032/token")) { true }
        }
    }
}
