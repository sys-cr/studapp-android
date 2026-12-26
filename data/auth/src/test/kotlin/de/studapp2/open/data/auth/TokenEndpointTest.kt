// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import com.sun.net.httpserver.HttpServer
import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URL

/** The grants against a real HTTP server: what goes out and how each answer is read. */
class TokenEndpointTest {

    private lateinit var server: HttpServer
    private var status = 200
    private var body = ""
    private var sentBody = ""
    private var sentVersion: String? = null
    private val url get() = "http://127.0.0.1:${server.address.port}/token"

    @BeforeEach
    fun setUp() {
        server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        server.createContext("/token") { exchange ->
            sentBody = exchange.requestBody.readBytes().decodeToString()
            sentVersion = exchange.requestHeaders.getFirst("X-App-Version")
            val bytes = body.toByteArray()
            exchange.sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
    }

    @AfterEach
    fun tearDown() = server.stop(0)

    private fun endpoint(version: String = "1.4.0") =
        TokenEndpoint(version) { URL(it).openConnection() as HttpURLConnection }

    private suspend fun refreshed(status: Int, body: String): RefreshResult {
        this.status = status
        this.body = body
        return RefreshTokenClient(endpoint()).refresh(url, "7", "a+b")
    }

    @Test
    fun `a refresh sends the grant and the app version and reads the tokens`() = runTest {
        val result = refreshed(200, """{"access_token":"a","refresh_token":"r"}""")

        assertEquals(RefreshResult.Success("a", "r", null), result)
        assertEquals("grant_type=refresh_token&refresh_token=a%2Bb&client_id=7", sentBody)
        assertEquals("1.4.0", sentVersion)
    }

    @Test
    fun `a refresh carries the device's proof after the grant`() = runTest {
        body = """{"access_token":"a"}"""
        RefreshTokenClient(endpoint()).refresh(url, "7", "r", listOf("device_proof_format" to "android-key"))
        assertEquals("grant_type=refresh_token&refresh_token=r&client_id=7&device_proof_format=android-key", sentBody)
    }

    @Test
    fun `a refused app check ends the session with its reason`() = runTest {
        val refused = refreshed(400, """{"error":"app_connect_attestation_invalid"}""")
        refused as RefreshResult.Dead
        assertEquals(AccessRefusal.ATTESTATION_INVALID, refused.refusal)
        assertTrue(refused.clockOffset in -2L..2L, "the server's Date header: ${refused.clockOffset}")
    }

    @Test
    fun `a blank app version is left out`() = runTest {
        body = "{}"
        endpoint(version = "").post(url, "a=b")
        assertNull(sentVersion)
    }

    @Test
    fun `a dead refresh token with and without the plugin's reason`() = runTest {
        val dead = """"error":"invalid_request","error_description":"The refresh token is invalid.""""
        assertEquals(RefreshResult.Dead(401), refreshed(401, "{$dead}"))
        assertEquals(
            RefreshResult.Dead(401, AccessRefusal.BLOCKED),
            refreshed(401, """{$dead,"app_connect_code":"app-connect-access-blocked"}"""),
        )
        assertEquals(
            RefreshResult.Dead(401, AccessRefusal.PRIVILEGED),
            refreshed(401, """{$dead,"app_connect_code":"app-connect-access-privileged"}"""),
        )
        // An unknown value counts as absent.
        assertEquals(RefreshResult.Dead(401), refreshed(401, """{$dead,"app_connect_code":"app-connect-new"}"""))
        assertEquals(RefreshResult.Dead(401), refreshed(401, """{$dead,"app_connect_code":7}"""))
    }

    @Test
    fun `an outage and an unreadable answer keep the session`() = runTest {
        assertEquals(RefreshResult.Transient, refreshed(503, "<html>Wartung</html>"))
        assertEquals(RefreshResult.Transient, refreshed(200, "<html>Portal</html>"))
        server.stop(0)
        assertEquals(RefreshResult.Transient, RefreshTokenClient(endpoint()).refresh(url, "7", "r"))
    }

    @Test
    fun `the code exchange tells tokens, refusal and rejection apart`() = runTest {
        val client = CodeExchangeClient(endpoint())
        body = """{"access_token":"a","refresh_token":"r"}"""
        assertEquals(CodeExchangeResult.Success("a", "r", null), client.exchange(url, mapOf("code" to "x")))
        assertEquals("code=x", sentBody)

        status = 400
        body = """{"error":"invalid_grant","app_connect_code":"app-connect-access-blocked"}"""
        assertEquals(CodeExchangeResult.Refused(AccessRefusal.BLOCKED), client.exchange(url, emptyMap()))
        body = """{"error":"invalid_grant"}"""
        assertEquals(CodeExchangeResult.Rejected("invalid_grant"), client.exchange(url, emptyMap()))
        status = 500
        body = ""
        assertEquals(CodeExchangeResult.Rejected(null), client.exchange(url, emptyMap()))
    }

    @Test
    fun `a revocation is confirmed by a 2xx only`() = runTest {
        assertTrue(RevocationClient(endpoint()).revoke(url, "7", "r"))
        status = 503
        assertTrue(!RevocationClient(endpoint()).revoke(url, "7", "r"))
    }
}
