// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi.discovery

import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.MensaProviderKind
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.core.domain.isSwitchedOff
import de.studapp2.open.core.domain.supportsFeature
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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

class DiscoveryParserTest {

    private val site = ConnectRequest("studip.example.org")

    /**
     * The discovery test vectors of the app-connect contract
     * (`contract/test-vectors/discovery/` in the plugin repository, copied
     * unchanged); `index.json` names the verdict the apps must reach.
     */
    @TestFactory
    fun `contract fixtures`(): List<DynamicTest> {
        val index = Json.parseToJsonElement(fixture("index.json")).jsonObject
        val host = index.getValue("host").jsonPrimitive.content
        return index.getValue("cases").jsonArray.map { it.jsonObject }.map { case ->
            val file = case.getValue("file").jsonPrimitive.content
            DynamicTest.dynamicTest(file) {
                val verdict = DiscoveryParser.parse(fixture(file), ConnectRequest(host))
                val expected = case.getValue("app").jsonPrimitive.content
                val actual = when (verdict) {
                    is DiscoveryVerdict.Valid -> "valid"
                    is DiscoveryVerdict.Invalid -> "invalid"
                    DiscoveryVerdict.UpdateRequired -> "updateRequired"
                }
                assertEquals(expected, actual, "verdict for $file: $verdict")
                case["attestation"]?.jsonPrimitive?.content?.let { attestation ->
                    val mode = (verdict as? DiscoveryVerdict.Valid)?.organization?.attestation?.mode ?: "ignored"
                    assertEquals(attestation, mode, "attestation for $file")
                }
            }
        }
    }

    @Test
    fun `the app check keeps its mode and challenge endpoint`() {
        val verdict = DiscoveryParser.parse(fixture("attestation-observe.json"), site)
        val org = (verdict as DiscoveryVerdict.Valid).organization
        assertEquals(
            OrganizationAttestation(
                OrganizationAttestation.OBSERVE,
                "https://studip.example.org/jsonapi.php/v1/app-connect/attestation/challenge",
            ),
            org.attestation,
        )
        val minimal = (DiscoveryParser.parse(fixture("minimal.json"), site) as DiscoveryVerdict.Valid).organization
        assertNull(minimal.attestation)
    }

    @Test
    fun `full answer becomes the site record`() {
        val org = (DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid).organization
        assertEquals("studip.example.org", org.id)
        assertEquals("studip.example.org", org.host)
        assertEquals("Universität Musterstadt", org.displayName)
        assertEquals("UMS", org.shortTitle)
        assertEquals("https://studip.example.org/jsonapi.php/v1", org.jsonApiBaseUrl)
        assertEquals("https://studip.example.org/jsonapi.php/v1/app-connect/token", org.oauth2TokenUrl)
        assertEquals("https://studip.example.org/dispatch.php/api/oauth2/authorize", org.oauth2AuthorizeUrl)
        assertEquals("7", org.oauth2ClientId)
        assertEquals(DiscoveryParser.REDIRECT_URI, org.oauth2RedirectUri)
        assertEquals(listOf("api"), org.oauth2Scopes)
        assertEquals("https://studip.example.org/", org.webHomeUrl)
        assertEquals(setOf("courses", "files", "de.example.quiz"), org.features)
        assertEquals("#28497C", org.accentColorHex)
        assertEquals("6.2.3", org.studipVersion)
        assertEquals("support@uni-muster.example", org.supportEmail)
        assertEquals("https://studip.example.org/assets/logo.svg", org.iconUrl)
        assertEquals(ExternalLinkType.PrivacyPolicy, org.externalLinks.single().type)
        assertEquals(MensaProviderKind.OpenMensa, org.mensaProvider?.kind)
        assertEquals(listOf(7, 8), org.mensaProvider?.canteenIds)
        assertEquals(10, org.pollIntervals?.blubberChannelSeconds)
        assertTrue(org.pairingAvailable)
    }

    @Test
    fun `minimal answer has no pairing and no optional data`() {
        val org = (DiscoveryParser.parse(fixture("minimal.json"), site) as DiscoveryVerdict.Valid).organization
        assertFalse(org.pairingAvailable)
        assertEquals("Universität Musterstadt", org.shortTitle)
        assertTrue(org.features.isEmpty())
        assertNull(org.mensaProvider)
        assertNull(org.pollIntervals)
    }

    @Test
    fun `the local test server is its own origin`() {
        val local = ConnectRequest("localhost", 8032)
        val body = fixture("full.json").replace("https://studip.example.org", "http://localhost:8032")
        val org = (DiscoveryParser.parse(body, local) as DiscoveryVerdict.Valid).organization
        assertEquals("localhost:8032", org.id)
        assertEquals("http://localhost:8032/jsonapi.php/v1/app-connect/token", org.oauth2TokenUrl)
        // Another port, plain http on a public host, or https for the http origin are not the same origin.
        assertInvalid(fixture("full.json").replace("https://studip.example.org", "http://localhost:8033"), local)
        assertInvalid(fixture("full.json").replace("https://", "http://"), site)
        assertInvalid(body.replace("http://localhost:8032", "https://localhost:8032"), local)
    }

    @Test
    fun `every endpoint of a site below a path must stay below its base path`() {
        val request = ConnectRequest("example.org", basePath = "/studip")
        val full = fixture("full.json").replace("https://studip.example.org", "https://example.org/studip")
        val org = (DiscoveryParser.parse(full, request) as DiscoveryVerdict.Valid).organization
        assertEquals("example.org/studip", org.id)
        assertEquals("https://example.org/studip/", org.webHomeUrl)
        // The root answer of a host is not the answer of the site below its path.
        assertInvalid(fixture("full.json").replace("https://studip.example.org", "https://example.org"), request)
        val cases = mapOf(
            "outside" to "\"tokenEndpoint\": \"https://example.org/jsonapi.php/v1/app-connect/token\"",
            "prefix" to "\"tokenEndpoint\": \"https://example.org/studip2/jsonapi.php/v1/app-connect/token\"",
            "case" to "\"tokenEndpoint\": \"https://example.org/StudIP/jsonapi.php/v1/app-connect/token\"",
            "dots" to "\"tokenEndpoint\": \"https://example.org/studip/../jsonapi.php/v1/app-connect/token\"",
            "encoded dots" to "\"tokenEndpoint\": \"https://example.org/studip/%2e%2e/jsonapi.php/v1/app-connect\"",
            "jsonApi" to "\"jsonApiUrl\": \"https://example.org/other/jsonapi.php/v1\"",
        )
        for ((name, replacement) in cases) {
            val key = replacement.substringBefore(':').trim('"')
            assertInvalid(full.replace(Regex("\"$key\": \"[^\"]*\""), replacement), request, name)
        }
        // The base URL may be written without its trailing slash.
        val bare = full.replace(Regex("\"baseUrl\": \"[^\"]*\""), "\"baseUrl\": \"https://example.org/studip\"")
        assertTrue(DiscoveryParser.parse(bare, request) is DiscoveryVerdict.Valid)
    }

    @Test
    fun `an encoded way out of the base path is refused on every endpoint`() {
        val request = ConnectRequest("example.org", basePath = "/studip")
        val full = fixture("full.json").replace("https://studip.example.org", "https://example.org/studip")
        val escapes = listOf(
            "..%2Fother", "..%2fother", "..%5Cother", "..%5cother", "%2E%2E%2Fother",
            "%252e%252e/other", "%25%32%65/other", "..%252Fother", "..;/other", "..;a=b/other", "x;y", "..%3B/other",
        )
        for (escape in escapes) {
            for (key in listOf("baseUrl", "jsonApiUrl", "authorizationEndpoint", "tokenEndpoint")) {
                val endpoint = "\"$key\": \"https://example.org/studip/$escape\""
                val body = full.replace(Regex("\"$key\": \"[^\"]*\""), endpoint)
                assertInvalid(body, request, "$key $escape")
            }
        }
    }

    @Test
    fun `a root site keeps the plain host as id and admits any path on its origin`() {
        val body = fixture("full.json").replace(
            "https://studip.example.org/jsonapi.php/v1\"",
            "https://studip.example.org/studip/jsonapi.php/v1\"",
        )
        val org = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        assertEquals("studip.example.org", org.id)
    }

    @Test
    fun `every endpoint must stay on the discovery origin`() {
        val cases = mapOf(
            "baseUrl" to "\"baseUrl\": \"https://www.example.org\"",
            "revocation" to "\"pkce\": \"S256\", \"revocationEndpoint\": \"https://other.example.org/revoke\"",
            "userinfo" to "\"tokenEndpoint\": \"https://x@studip.example.org/jsonapi.php/v1/app-connect/token\"",
            "port" to "\"authorizationEndpoint\": \"https://studip.example.org:8443/authorize\"",
        )
        val full = fixture("full.json")
        for ((name, replacement) in cases) {
            val key = replacement.substringBefore(':').trim('"')
            val body = if (name == "revocation") {
                full.replace("\"pkce\": \"S256\"", replacement)
            } else {
                full.replace(Regex("\"$key\": \"[^\"]*\""), replacement)
            }
            assertInvalid(body, site, name)
        }
    }

    @Test
    fun `broken required values are rejected, broken optional values dropped`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        assertInvalid(edit(full, "instance", "name", JsonPrimitive("")), site)
        assertInvalid(edit(full, "oauth2", "clientId", JsonPrimitive(7)), site)
        assertInvalid(edit(full, "oauth2", "scopes", Json.parseToJsonElement("[]")), site)
        assertInvalid(edit(full, "instance", "studipVersion", JsonPrimitive("six")), site)
        assertInvalid("""{"payloadVersion":"1"}""", site)
        assertInvalid("[]", site)
        assertInvalid("<html>maintenance</html>", site)

        val relaxed = edit(
            Json.parseToJsonElement(edit(full, "branding", "accentColor", JsonPrimitive("red"))).jsonObject,
            "pollIntervals",
            "blubberChannel",
            JsonPrimitive(1),
        )
        val org = (DiscoveryParser.parse(relaxed, site) as DiscoveryVerdict.Valid).organization
        assertNull(org.accentColorHex)
        assertNull(org.pollIntervals?.blubberChannelSeconds)
        assertEquals(30, org.pollIntervals?.blubberListSeconds)
    }

    @Test
    fun `external links need https and a known type`() {
        val body = fixture("full.json").replace(
            "\"url\": \"https://www.example.org/datenschutz\"",
            "\"url\": \"http://www.example.org/datenschutz\"",
        )
        val org = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        assertTrue(org.externalLinks.isEmpty())
    }

    @Test
    fun `the places route is taken from the eventPlaces feature in version 1 only`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun routeWith(feature: String): String? {
            val body = edit(full, "features", "eventPlaces", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization.eventPlacesRoute
        }

        assertEquals(
            "app-connect/course-dates/places",
            routeWith("""{"version": 1, "route": "app-connect/course-dates/places"}"""),
        )
        assertNull(routeWith("""{"version": 2, "route": "app-connect/course-dates/places"}"""))
        assertNull(routeWith("""{"version": 1}"""))
        assertNull(routeWith("false"))
        listOf("/app-connect/places", "../users", "https://evil.example/places", "app-connect/Places", "a//b", "")
            .forEach { route -> assertNull(routeWith("""{"version": 1, "route": "$route"}"""), route) }
        val withoutFeature = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(withoutFeature.organization.eventPlacesRoute)
    }

    @Test
    fun `the calendar-key route is taken from the icalKey feature in version 1`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun organizationWith(feature: String): Organization {
            val body = edit(full, "features", "icalKey", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        }

        val announced = organizationWith("""{"version": 1, "route": "app-connect/me/ical-key"}""")
        assertEquals("app-connect/me/ical-key", announced.icalKeyRoute)
        assertTrue(announced.supportsFeature("icalKey"))
        listOf(
            """{"version": 0, "route": "app-connect/me/ical-key"}""",
            """{"version": 2, "route": "app-connect/me/ical-key"}""",
            """{"version": 1}""",
            """{"version": 1, "route": "/app-connect/me/ical-key"}""",
            """{"version": 1, "route": "https://evil.example/ical-key"}""",
            "false",
        ).forEach { feature -> assertNull(organizationWith(feature).icalKeyRoute, feature) }
        // Without the feature the manual way remains: the publish page in the browser.
        val withoutFeature = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(withoutFeature.organization.icalKeyRoute)
    }

    @Test
    fun `the language route is taken from the userLanguage feature in version 1`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun organizationWith(feature: String): Organization {
            val body = edit(full, "features", "userLanguage", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        }

        val announced = organizationWith("""{"version": 1, "route": "app-connect/user-language"}""")
        assertEquals("app-connect/user-language", announced.userLanguageRoute)
        assertTrue(announced.supportsFeature("userLanguage"))
        listOf(
            """{"version": 0, "route": "app-connect/user-language"}""",
            """{"version": 2, "route": "app-connect/user-language"}""",
            """{"version": 1}""",
            """{"version": 1, "route": "/app-connect/user-language"}""",
            """{"version": 1, "route": "https://evil.example/language"}""",
            "false",
        ).forEach { feature -> assertNull(organizationWith(feature).userLanguageRoute, feature) }
        val withoutFeature = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(withoutFeature.organization.userLanguageRoute)
    }

    @Test
    fun `the web-login route is taken from the webLogin feature in version 1`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun organizationWith(feature: String): Organization {
            val body = edit(full, "features", "webLogin", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        }

        val announced = organizationWith("""{"version": 1, "route": "app-connect/web-login"}""")
        assertEquals("app-connect/web-login", announced.webLoginRoute)
        assertTrue(announced.supportsFeature("webLogin"))
        listOf(
            """{"version": 0, "route": "app-connect/web-login"}""",
            """{"version": 2, "route": "app-connect/web-login"}""",
            """{"version": 1}""",
            """{"version": 1, "route": "/app-connect/web-login"}""",
            """{"version": 1, "route": "https://evil.example/web-login"}""",
            "false",
        ).forEach { feature -> assertNull(organizationWith(feature).webLoginRoute, feature) }
        val withoutFeature = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(withoutFeature.organization.webLoginRoute)
    }

    @Test
    fun `the calendar route is taken from the userEvents feature in version 1`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun organizationWith(feature: String): Organization {
            val body = edit(full, "features", "userEvents", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        }

        val announced = organizationWith("""{"version": 1, "route": "app-connect/user-events"}""")
        assertEquals("app-connect/user-events", announced.userEventsRoute)
        assertTrue(announced.supportsFeature("userEvents"))
        listOf(
            """{"version": 0, "route": "app-connect/user-events"}""",
            """{"version": 2, "route": "app-connect/user-events"}""",
            """{"version": 1}""",
            """{"version": 1, "route": "/app-connect/user-events"}""",
            """{"version": 1, "route": "https://evil.example/user-events"}""",
            "false",
        ).forEach { feature -> assertNull(organizationWith(feature).userEventsRoute, feature) }
        // Without the feature the calendar is put together from the core routes.
        val withoutFeature = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(withoutFeature.organization.userEventsRoute)
    }

    @Test
    fun `only features announced as false count as switched off`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun organizationWith(feature: String): Organization {
            val body = edit(full, "features", "courseCatalogue", Json.parseToJsonElement(feature))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        }

        val off = organizationWith("false")
        assertTrue(off.isSwitchedOff("courseCatalogue"))
        assertFalse(off.supportsFeature("courseCatalogue"))
        // The fixture's own `"blubber": false`.
        assertTrue(off.isSwitchedOff("blubber"))
        listOf("""{"version": 1}""", "true", "\"false\"", "0", "null").forEach { feature ->
            assertFalse(organizationWith(feature).isSwitchedOff("courseCatalogue"), feature)
        }
        // A feature the site does not name is not switched off.
        val minimal = (DiscoveryParser.parse(fixture("minimal.json"), site) as DiscoveryVerdict.Valid).organization
        assertTrue(minimal.switchedOff.isEmpty())
    }

    @Test
    fun `the background interval is taken from 15 minutes on`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun intervalOf(value: String): Int? {
            val body = edit(full, "sync", "backgroundIntervalMinutes", Json.parseToJsonElement(value))
            val organization = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
            return organization.backgroundSyncIntervalMinutes
        }

        assertEquals(30, intervalOf("30"))
        assertEquals(15, intervalOf("15"))
        listOf("14", "0", "-30", "\"30\"", "30.5", "null").forEach { assertNull(intervalOf(it), it) }
        val minimal = (DiscoveryParser.parse(fixture("minimal.json"), site) as DiscoveryVerdict.Valid).organization
        assertNull(minimal.backgroundSyncIntervalMinutes)
    }

    @Test
    fun `the longest blubber backoff is read within the poll bounds`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        val org = (DiscoveryParser.parse(full.toString(), site) as DiscoveryVerdict.Valid).organization
        assertEquals(300, org.pollIntervals?.blubberMaxBackoffSeconds)
        listOf("4", "601", "true").forEach { value ->
            val body = edit(full, "pollIntervals", "blubberMaxBackoff", Json.parseToJsonElement(value))
            val parsed = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
            assertNull(parsed.pollIntervals?.blubberMaxBackoffSeconds, value)
        }
        // Only the backoff named: the block still counts.
        val backoffOnly = Json.parseToJsonElement("""{"blubberMaxBackoff": 60}""")
        val onlyBackoff = JsonObject(full + ("pollIntervals" to backoffOnly))
        val parsed = (DiscoveryParser.parse(onlyBackoff.toString(), site) as DiscoveryVerdict.Valid).organization
        assertEquals(60, parsed.pollIntervals?.blubberMaxBackoffSeconds)
    }

    @Test
    fun `the revocation endpoint is kept when it is on the origin`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        val revoke = "https://studip.example.org/jsonapi.php/v1/app-connect/revoke"
        val body = edit(full, "oauth2", "revocationEndpoint", JsonPrimitive(revoke))
        val announced = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
        assertEquals(revoke, announced.oauth2RevocationUrl)
        val without = (DiscoveryParser.parse(full.toString(), site) as DiscoveryVerdict.Valid).organization
        assertNull(without.oauth2RevocationUrl)
    }

    /**
     * The route shape is the whole defence against a path injection: Android
     * takes the plugin routes from the discovery answer and builds URLs below
     * the JSON:API base from them, while iOS writes them into the code. Whoever
     * loosens `DiscoveryParser.ROUTE` opens a way out of that base – into
     * another path, another host or a query of the site's choosing. This test
     * is the guard on that regex, for every feature that names a route.
     *
     * Keep it as the standing rule: a route the site sends is a relative path
     * in lower case, nothing else.
     */
    @Test
    fun `a route that is not a plain relative path is dropped, for every feature`() {
        val refused = listOf(
            // Out of the JSON:API base, upwards or sideways
            "/app-connect/x", "../users", "app-connect/../../x", "//evil.example/x",
            // Another address altogether
            "https://evil.example/x", "http://evil.example/x", "app-connect:x",
            // Carries more than a path
            "app-connect/x?who=me", "app-connect/x#here", "app-connect/x;y",
            // Shapes the plugin never serves
            "app-connect/x.php", "app-connect/.hidden", "app-connect/X", "app-connect/",
            "a//b", "", " ", "app connect/x", "app-connect/ x", "app-connect\\x",
            "app-connect/ü", "app-connect/%2e%2e", "app-connect/-x", "app-connect/x-",
        )
        val accepted = listOf(
            "app-connect/me/ical-key",
            "app-connect/web-login",
            "app-connect/course-dates/places",
            "a",
            "a1/b_2/c-3",
        )
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun routeOf(feature: String, route: String): String? {
            val value = Json.parseToJsonElement("""{"version": 1, "route": ${JsonPrimitive(route)}}""")
            val body = edit(full, "features", feature, value)
            val organization = (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization
            return ROUTE_READERS.getValue(feature)(organization)
        }

        for (feature in ROUTE_READERS.keys) {
            refused.forEach { route -> assertNull(routeOf(feature, route), "$feature: $route") }
            accepted.forEach { route -> assertEquals(route, routeOf(feature, route), "$feature: $route") }
        }
    }

    @Test
    fun `disclaimer is mapped and tolerant`() {
        val full = Json.parseToJsonElement(fixture("full.json")).jsonObject
        fun disclaimer(block: String): OrganizationDisclaimer? {
            val body = edit(full, "instance", "disclaimer", Json.parseToJsonElement(block))
            return (DiscoveryParser.parse(body, site) as DiscoveryVerdict.Valid).organization.disclaimer
        }
        // A full block maps through, the operator's words unchanged.
        assertEquals(
            OrganizationDisclaimer("Deutscher Hinweis", "English notice", "a1b2c3"),
            disclaimer("""{"de":"Deutscher Hinweis","en":"English notice","version":"a1b2c3"}"""),
        )
        // Empty English falls back to German (the plugin's server-side rule).
        assertEquals("Nur Deutsch", disclaimer("""{"de":"Nur Deutsch","en":"","version":"v1"}""")?.en)
        // A partial block is dropped, never fatal.
        assertNull(disclaimer("""{"de":"x","version":"v1"}"""))
        // An empty base text is dropped.
        assertNull(disclaimer("""{"de":"","en":"x","version":"v1"}"""))
        // No disclaimer announced (full.json names none).
        val record = DiscoveryParser.parse(fixture("full.json"), site) as DiscoveryVerdict.Valid
        assertNull(record.organization.disclaimer)
    }

    private fun assertInvalid(body: String, request: ConnectRequest, name: String = "") {
        val verdict = DiscoveryParser.parse(body, request)
        assertTrue(verdict is DiscoveryVerdict.Invalid, "expected invalid ($name), got $verdict")
    }

    private fun edit(root: JsonObject, block: String, key: String, value: JsonElement): String {
        val inner = JsonObject(root.getValue(block).jsonObject + (key to value))
        return JsonObject(root + (block to inner)).toString()
    }

    private fun fixture(name: String): String =
        requireNotNull(javaClass.getResource("/contract/discovery/$name")) { name }.readText()

    private companion object {
        /** Every discovery feature that names its own route, and where it lands. */
        val ROUTE_READERS: Map<String, (Organization) -> String?> = mapOf(
            "eventPlaces" to { org -> org.eventPlacesRoute },
            "icalKey" to { org -> org.icalKeyRoute },
            "userLanguage" to { org -> org.userLanguageRoute },
            "webLogin" to { org -> org.webLoginRoute },
            "userEvents" to { org -> org.userEventsRoute },
        )
    }
}
