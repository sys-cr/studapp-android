// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import de.studapp2.open.core.connect.ConnectLinkResult.Reason
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import kotlin.random.Random

class ConnectLinkParserTest {

    /**
     * The shared test vectors of the app-connect contract
     * (`contract/test-vectors/connect-link.json` in the plugin repository, copied
     * unchanged). The plugin and both apps must reach the same verdict for each.
     */
    @TestFactory
    fun `contract vectors`(): List<DynamicTest> {
        val text = requireNotNull(javaClass.getResource("/contract/connect-link.json")).readText()
        val vectors = Json.parseToJsonElement(text).jsonObject.getValue("vectors").jsonArray
        return vectors.map { element ->
            val vector = element.jsonObject
            DynamicTest.dynamicTest(vector.string("name")) { check(vector) }
        }
    }

    private fun check(vector: JsonObject) {
        val input = vector.string("input")
        val debug = vector.string("build") == "debug"
        val result = when (vector.string("kind")) {
            "connect" -> ConnectLinkParser.parseConnectLink(input, debug)
            else -> ConnectLinkParser.parseLandingPageUrl(input, debug)
        }
        // The QR code on the profile page holds a landing page URL; the scan dispatch must agree.
        if (vector.string("kind") == "landing") assertEquals(result, ConnectLinkParser.parseScanned(input, debug))
        if (vector["valid"]!!.jsonPrimitive.content.toBoolean()) {
            val request = (result as? ConnectLinkResult.Accepted)?.request
                ?: error("expected acceptance, got $result")
            assertEquals(vector.string("host"), request.host)
            assertEquals(vector["port"]?.jsonPrimitive?.int, request.port)
            assertEquals(vector["code"]?.jsonPrimitive?.content, request.code)
            assertEquals(vector["path"]?.jsonPrimitive?.content.orEmpty(), request.basePath)
        } else {
            val reason = (result as? ConnectLinkResult.Rejected)?.reason ?: error("expected rejection, got $result")
            assertEquals(vector.string("reason"), reason.wire)
        }
    }

    private fun JsonObject.string(key: String) = getValue(key).jsonPrimitive.content

    @Test
    fun `scanned content dispatches on the scheme and rejects foreign QR codes`() {
        val code = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"
        val landing = ConnectLinkParser.parseScanned(
            "  https://studip.example.org/plugins.php/appconnect/get#p=$code\n",
            debugBuild = false,
        )
        assertEquals(ConnectRequest("studip.example.org", code = code), (landing as ConnectLinkResult.Accepted).request)
        val link = ConnectLinkParser.parseScanned("de.studapp2.open:/connect?host=studip.example.org", false)
        assertEquals("studip.example.org", (link as ConnectLinkResult.Accepted).request.host)
        assertEquals(Reason.Scheme, reason(ConnectLinkParser.parseScanned("WIFI:S:campus;T:WPA;P:x;;", false)))
        assertEquals(Reason.Scheme, reason(ConnectLinkParser.parseScanned("mailto:someone@example.org", false)))
        assertEquals(Reason.Path, reason(ConnectLinkParser.parseScanned("https://www.example.org/", false)))
    }

    @Test
    fun `typed addresses accept a host with or without https and a trailing slash`() {
        for (input in listOf("studip.example.org", " StudIP.Example.org ", "https://studip.example.org/")) {
            val result = ConnectLinkParser.parseTypedAddress(input, debugBuild = false)
            assertEquals(ConnectRequest("studip.example.org"), (result as ConnectLinkResult.Accepted).request)
        }
        assertEquals(Reason.Scheme, reason(ConnectLinkParser.parseTypedAddress("http://studip.example.org", false)))
        assertEquals(Reason.BasePath, reason(ConnectLinkParser.parseTypedAddress("studip.example.org/st udip", false)))
        assertEquals(Reason.HostMissing, reason(ConnectLinkParser.parseTypedAddress("https://", false)))
        assertEquals(Reason.Loopback, reason(ConnectLinkParser.parseTypedAddress("localhost:8032", false)))
        val local = ConnectLinkParser.parseTypedAddress("http://localhost:8032", debugBuild = true)
        assertEquals(ConnectRequest("localhost", 8032), (local as ConnectLinkResult.Accepted).request)
        // A pasted link keeps its code.
        val pasted = ConnectLinkParser.parseTypedAddress(
            "de.studapp2.open:/connect?host=studip.example.org&p=7K2M9QX4T8WZ3RBN6FJ5HCDV0A",
            debugBuild = false,
        )
        assertEquals("7K2M9QX4T8WZ3RBN6FJ5HCDV0A", (pasted as ConnectLinkResult.Accepted).request.code)
    }

    @Test
    fun `typed addresses may name a base path, which keeps its case`() {
        val studip = ConnectRequest("example.org", basePath = "/studip")
        for (input in listOf("example.org/studip", "https://example.org/studip/", " Example.ORG/studip ")) {
            val result = ConnectLinkParser.parseTypedAddress(input, debugBuild = false)
            assertEquals(studip, (result as ConnectLinkResult.Accepted).request, input)
        }
        val nested = ConnectLinkParser.parseTypedAddress("https://example.org/lehre/Stud.IP_6", false)
        val nestedRequest = (nested as ConnectLinkResult.Accepted).request
        assertEquals(ConnectRequest("example.org", basePath = "/lehre/Stud.IP_6"), nestedRequest)
        assertEquals("example.org/lehre/Stud.IP_6", nestedRequest.address)
        for (bad in listOf("example.org//studip", "example.org/a/../b", "example.org/stud%20ip", "example.org/s?x=1")) {
            assertEquals(Reason.BasePath, reason(ConnectLinkParser.parseTypedAddress(bad, false)), bad)
        }
        assertEquals(Reason.HostMissing, reason(ConnectLinkParser.parseTypedAddress("https:///studip", false)))
        val local = ConnectLinkParser.parseTypedAddress("http://localhost:8032/studip", debugBuild = true)
        val localRequest = (local as ConnectLinkResult.Accepted).request
        assertEquals(ConnectRequest("localhost", 8032, basePath = "/studip"), localRequest)
        // A pasted landing page URL below a path keeps it.
        val pasted = ConnectLinkParser.parseTypedAddress("https://example.org/studip/plugins.php/appconnect/get", false)
        assertEquals(studip, (pasted as ConnectLinkResult.Accepted).request)
    }

    @Test
    fun `base path rules`() {
        assertTrue(ConnectLinkParser.isBasePath("/studip"))
        assertTrue(ConnectLinkParser.isBasePath("/a/b/c/d/e/f/g/h"))
        assertTrue(ConnectLinkParser.isBasePath("/" + "a".repeat(63)))
        assertTrue(ConnectLinkParser.isBasePath("/.well~known_-x"))
        assertFalse(ConnectLinkParser.isBasePath(""))
        assertFalse(ConnectLinkParser.isBasePath("/"))
        assertFalse(ConnectLinkParser.isBasePath("/a/b/c/d/e/f/g/h/i"))
        assertFalse(ConnectLinkParser.isBasePath("/" + "a".repeat(64)))
        assertFalse(ConnectLinkParser.isBasePath(List(4) { "/" + "a".repeat(50) }.joinToString("")))
        assertFalse(ConnectLinkParser.isBasePath("/."))
        assertFalse(ConnectLinkParser.isBasePath("/studip/.."))
        assertFalse(ConnectLinkParser.isBasePath("/stüdip"))
        assertFalse(ConnectLinkParser.isBasePath("/stud+ip"))
    }

    @Test
    fun `loopback needs lower case and a valid port`() {
        assertEquals(Reason.Host, reason(ConnectLinkParser.parseConnectLink(link("LOCALHOST"), true)))
        assertEquals(Reason.Port, reason(ConnectLinkParser.parseConnectLink(link("localhost%3A0"), true)))
        assertEquals(Reason.Port, reason(ConnectLinkParser.parseConnectLink(link("localhost%3A70000"), true)))
        assertEquals(Reason.Port, reason(ConnectLinkParser.parseConnectLink(link("localhost%3A80a"), true)))
        assertEquals(Reason.Host, reason(ConnectLinkParser.parseConnectLink(link("10.0.2.2%3A8032"), true)))
        val plain = ConnectLinkParser.parseConnectLink(link("127.0.0.1"), true)
        assertEquals(ConnectRequest("127.0.0.1"), (plain as ConnectLinkResult.Accepted).request)
    }

    @Test
    fun `undecodable or empty host and a fragment are rejected`() {
        assertEquals(Reason.Host, reason(ConnectLinkParser.parseConnectLink(link("%zz"), false)))
        assertEquals(Reason.HostMissing, reason(ConnectLinkParser.parseConnectLink(link(""), false)))
        assertEquals(Reason.Path, reason(ConnectLinkParser.parseConnectLink(link("studip.example.org") + "#x", false)))
        val relative = "de.studapp2.open:connect?host=a.example.org"
        assertEquals(Reason.Path, reason(ConnectLinkParser.parseConnectLink(relative, false)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["ſ", "ı", "Ａ", "O", "L", " "])
    fun `no character outside the alphabet folds into a code`(bad: String) {
        val code = bad + "K2M9QX4T8WZ3RBN6FJ5HCDV0A"
        assertNull(ConnectLinkParser.normalizeCode(code))
    }

    @Test
    fun `toString never reveals the pairing code`() {
        val request = ConnectRequest("studip.example.org", code = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A")
        assertFalse(request.toString().contains("7K2M9QX4T8WZ3RBN6FJ5HCDV0A"))
        assertNull(request.withoutCode().code)
    }

    @Test
    fun `random input never crashes the parsers`() {
        val random = Random(SEED)
        val alphabet = "de.studapp2.open:/connect?host=&p#%:@[]htps/plugins.php/appconnect/getA7-ü "
        repeat(FUZZ_ROUNDS) {
            val length = random.nextInt(0, MAX_FUZZ_LENGTH)
            val input = String(CharArray(length) { alphabet[random.nextInt(alphabet.length)] })
            for (debug in listOf(false, true)) {
                ConnectLinkParser.parseScanned(input, debug)
                ConnectLinkParser.parseTypedAddress(input, debug)
                val result = ConnectLinkParser.parseConnectLink(input, debug)
                if (result is ConnectLinkResult.Accepted) {
                    val code = result.request.code
                    assertTrue(code == null || ConnectLinkParser.normalizeCode(code) == code)
                }
            }
        }
    }

    @Test
    fun `pending holder keeps the latest request until consumed and suggests without a code`() {
        val pending = PendingConnectRequests()
        pending.offer(ConnectRequest("a.example.org"))
        pending.offer(ConnectRequest("b.example.org"))
        assertEquals("b.example.org", pending.request.value?.host)
        pending.consume()
        assertNull(pending.request.value)
        pending.suggest(ConnectRequest("c.example.org", code = "7K2M9QX4T8WZ3RBN6FJ5HCDV0A"))
        assertEquals(ConnectRequest("c.example.org"), pending.suggestedHost.value)
        pending.consumeSuggestion()
        assertNull(pending.suggestedHost.value)
    }

    private fun link(host: String) = "de.studapp2.open:/connect?host=$host"

    private fun reason(result: ConnectLinkResult): Reason = (result as ConnectLinkResult.Rejected).reason

    private companion object {
        const val SEED = 42
        const val FUZZ_ROUNDS = 5_000
        const val MAX_FUZZ_LENGTH = 80
    }
}
