// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi.discovery

import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.SiteIds
import de.studapp2.open.core.domain.ExternalLink
import de.studapp2.open.core.domain.ExternalLinkSanitizer
import de.studapp2.open.core.domain.ExternalLinkType
import de.studapp2.open.core.domain.MensaProvider
import de.studapp2.open.core.domain.MensaProviderKind
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationAttestation
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.core.domain.OrganizationPollIntervals
import de.studapp2.open.core.domain.SupportEmailSanitizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URI

/** The verdict on one discovery answer. */
sealed interface DiscoveryVerdict {
    data class Valid(val organization: Organization) : DiscoveryVerdict

    data object UpdateRequired : DiscoveryVerdict

    /** [reason] is a fixed rule name, never a value from the answer. */
    data class Invalid(val reason: String) : DiscoveryVerdict
}

/**
 * The origin the discovery was fetched from, and the base path Stud.IP is
 * installed below (empty for the root). Every endpoint the answer names must
 * share scheme, host and port, and stay below the base path.
 */
data class DiscoveryOrigin(val scheme: String, val host: String, val port: Int, val basePath: String = "") {
    val url: String get() = if (port == defaultPort(scheme)) "$scheme://$host" else "$scheme://$host:$port"

    /** [url] followed by the base path: the start of every address of the site. */
    val siteUrl: String get() = url + basePath

    companion object {
        /**
         * https for every public host; plain http only for the loopback test
         * server, which the connect-link parser admits in debug builds only.
         */
        fun of(request: ConnectRequest): DiscoveryOrigin {
            val scheme = if (isLoopback(request.host)) "http" else "https"
            return DiscoveryOrigin(scheme, request.host, request.port ?: defaultPort(scheme), request.basePath)
        }

        internal fun defaultPort(scheme: String): Int = if (scheme == "http") HTTP_PORT else HTTPS_PORT

        internal fun isLoopback(host: String) = host == "localhost" || host == "127.0.0.1"

        private const val HTTP_PORT = 80
        private const val HTTPS_PORT = 443
    }
}

/**
 * Validates a discovery answer against the app's data contract and turns it
 * into an [Organization]:
 *
 *  - `payloadVersion` 1; a higher one asks for an app update.
 *  - Required: `instance.name/baseUrl/jsonApiUrl/studipVersion` and
 *    `oauth2.clientId/authorizationEndpoint/tokenEndpoint/scopes/pkce`.
 *  - Same origin: `baseUrl`, `jsonApiUrl` and every OAuth endpoint (including
 *    the plugin's token endpoint and an optional revocation endpoint) share
 *    scheme, host and port with the discovery request, and stay below its
 *    base path when it names one. All sites share one redirect URI, so a code
 *    must only ever go back to the server it came from.
 *  - `pkce` is `S256`; a `redirectUri`, if named, is the app's own.
 *  - Optional blocks are taken value by value: an invalid value is dropped
 *    without failing the answer. Unknown fields are ignored.
 */
object DiscoveryParser {
    const val PAYLOAD_VERSION = 1
    const val REDIRECT_URI = "de.studapp2.open:/oauth2/callback"

    private const val NAME_MAX = 200
    private const val SHORT_NAME_MAX = 40
    private const val LABEL_MAX = 80
    private const val POLL_MIN = 5
    private const val POLL_MAX = 600
    private val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")
    private val VERSION = Regex("^[0-9]+\\.[0-9]+.*")
    private const val EVENT_PLACES_FEATURE = "eventPlaces"
    private const val USER_LANGUAGE_FEATURE = "userLanguage"

    /** `eventPlaces` is read in exactly version 1; its answer's shape is tied to it. */
    private val EVENT_PLACES_VERSIONS = 1..1

    /** `userLanguage` is read in exactly version 1; its answer's shape is tied to it. */
    private val USER_LANGUAGE_VERSIONS = 1..1
    private const val WEB_LOGIN_FEATURE = "webLogin"

    /** `webLogin` is read in exactly version 1; its answer's shape is tied to it. */
    private val WEB_LOGIN_VERSIONS = 1..1
    private const val ICAL_KEY_FEATURE = "icalKey"

    /** `icalKey` is read in exactly version 1; its answer's shape is tied to it. */
    private val ICAL_KEY_VERSIONS = 1..1
    private const val USER_EVENTS_FEATURE = "userEvents"

    /** `userEvents` is read in exactly version 1; its answer's shape is tied to it. */
    private val USER_EVENTS_VERSIONS = 1..1

    /** WorkManager does not run a periodic job more often than every 15 minutes. */
    private const val BACKGROUND_INTERVAL_MIN = 15
    private val ROUTE = Regex("^[a-z0-9]+(?:[-_][a-z0-9]+)*(?:/[a-z0-9]+(?:[-_][a-z0-9]+)*)*$")

    private val json = Json { ignoreUnknownKeys = true }
    private val DOT_SEGMENTS = setOf(".", "..")

    /**
     * Encoded separators (`/`, `\`), an encoded percent sign (double encoding)
     * and path parameters (`;`), which end a segment for some servers. No
     * Stud.IP address needs any of them.
     */
    private val PATH_ESCAPES = Regex("%2f|%5c|%25|%3b|;", RegexOption.IGNORE_CASE)

    fun parse(body: String, request: ConnectRequest): DiscoveryVerdict {
        val root = runCatching { json.parseToJsonElement(body) }.getOrNull() as? JsonObject
            ?: return invalid("not-json")
        val version = (root["payloadVersion"] as? JsonPrimitive)?.takeIf { !it.isString }?.intOrNull
        when {
            version == null || version < PAYLOAD_VERSION -> return invalid("payload-version")
            version > PAYLOAD_VERSION -> return DiscoveryVerdict.UpdateRequired
        }
        val instance = root["instance"] as? JsonObject ?: return invalid("instance")
        val oauth = root["oauth2"] as? JsonObject ?: return invalid("oauth2")
        val origin = DiscoveryOrigin.of(request)
        required(instance, oauth, origin)?.let { return invalid(it) }
        val core = Required(
            name = instance.text("name").orEmpty().trim(),
            baseUrl = instance.text("baseUrl").orEmpty(),
            jsonApiUrl = instance.text("jsonApiUrl").orEmpty(),
            clientId = oauth.text("clientId").orEmpty(),
            authorizationEndpoint = oauth.text("authorizationEndpoint").orEmpty(),
            tokenEndpoint = oauth.text("tokenEndpoint").orEmpty(),
            scopes = scopes(oauth).orEmpty(),
            // Checked by [required]: absent, or on the discovery's origin.
            revocationEndpoint = oauth.text("revocationEndpoint"),
        )
        return DiscoveryVerdict.Valid(organization(root, instance, core, request, origin))
    }

    /** The required values, once [required] has found them all valid. */
    private class Required(
        val name: String,
        val baseUrl: String,
        val jsonApiUrl: String,
        val clientId: String,
        val authorizationEndpoint: String,
        val tokenEndpoint: String,
        val scopes: List<String>,
        val revocationEndpoint: String?,
    )

    /** The first required rule the answer breaks, or null. */
    private fun required(instance: JsonObject, oauth: JsonObject, origin: DiscoveryOrigin): String? {
        fun onOrigin(block: JsonObject, key: String) = sameOrigin(block.text(key), origin)
        fun absentOrOnOrigin(block: JsonObject, key: String) = key !in block || onOrigin(block, key)
        val rules: List<Pair<String, () -> Boolean>> = listOf(
            "instance.name" to { (instance.text("name")?.trim()?.length ?: 0) in 1..NAME_MAX },
            "instance.studipVersion" to { instance.text("studipVersion")?.let { VERSION.matches(it) } == true },
            "instance.baseUrl" to { onOrigin(instance, "baseUrl") },
            "instance.jsonApiUrl" to { onOrigin(instance, "jsonApiUrl") },
            "oauth2.clientId" to { !oauth.text("clientId").isNullOrEmpty() },
            "oauth2.authorizationEndpoint" to { onOrigin(oauth, "authorizationEndpoint") },
            "oauth2.tokenEndpoint" to { onOrigin(oauth, "tokenEndpoint") },
            "oauth2.revocationEndpoint" to { absentOrOnOrigin(oauth, "revocationEndpoint") },
            "oauth2.pkce" to { oauth.text("pkce") == "S256" },
            "oauth2.redirectUri" to { "redirectUri" !in oauth || oauth.text("redirectUri") == REDIRECT_URI },
            "oauth2.scopes" to { scopes(oauth) != null },
        )
        return rules.firstOrNull { (_, holds) -> !holds() }?.first
    }

    private fun organization(
        root: JsonObject,
        instance: JsonObject,
        core: Required,
        request: ConnectRequest,
        origin: DiscoveryOrigin,
    ): Organization {
        val branding = root["branding"] as? JsonObject
        val links = root["links"] as? JsonObject
        return Organization(
            id = SiteIds.of(request),
            displayName = core.name,
            shortTitle = instance.text("shortName")?.trim()?.takeIf { it.length in 1..SHORT_NAME_MAX } ?: core.name,
            host = request.host,
            jsonApiBaseUrl = core.jsonApiUrl.trimEnd('/'),
            oauth2AuthorizeUrl = core.authorizationEndpoint,
            oauth2TokenUrl = core.tokenEndpoint,
            oauth2ClientId = core.clientId,
            oauth2RedirectUri = REDIRECT_URI,
            iconUrl = branding?.text("logoUrl")?.takeIf(ExternalLinkSanitizer::isSafe),
            webHomeUrl = core.baseUrl.trimEnd('/') + "/",
            features = features(root["features"]),
            accentColorHex = branding?.text("accentColor")?.takeIf { HEX_COLOR.matches(it) },
            supportEmail = SupportEmailSanitizer.sanitized(instance.text("supportEmail")),
            externalLinks = externalLinks(links?.get("external")),
            mensaProvider = mensa(links?.get("mensa")),
            pollIntervals = pollIntervals(root["pollIntervals"]),
            oauth2Scopes = core.scopes,
            pairingAvailable = version(root["pairing"]) == 1,
            eventPlacesRoute = featureRoute(root["features"], EVENT_PLACES_FEATURE, EVENT_PLACES_VERSIONS),
            userLanguageRoute = featureRoute(root["features"], USER_LANGUAGE_FEATURE, USER_LANGUAGE_VERSIONS),
            webLoginRoute = featureRoute(root["features"], WEB_LOGIN_FEATURE, WEB_LOGIN_VERSIONS),
            icalKeyRoute = featureRoute(root["features"], ICAL_KEY_FEATURE, ICAL_KEY_VERSIONS),
            userEventsRoute = featureRoute(root["features"], USER_EVENTS_FEATURE, USER_EVENTS_VERSIONS),
            switchedOff = switchedOff(root["features"]),
            backgroundSyncIntervalMinutes = backgroundInterval(root["sync"]),
            oauth2RevocationUrl = core.revocationEndpoint,
            disclaimer = disclaimer(instance["disclaimer"]),
            studipVersion = instance.text("studipVersion"),
            attestation = attestation(root["attestation"], origin),
        )
    }

    /**
     * The app check (`attestation`): version 1, a known mode and a challenge
     * endpoint on the discovery's own origin. Anything else drops the block,
     * so the app sends no proof and never a challenge request elsewhere.
     */
    private fun attestation(element: JsonElement?, origin: DiscoveryOrigin): OrganizationAttestation? {
        val block = element as? JsonObject ?: return null
        val mode = block.text("mode")?.takeIf { it in OrganizationAttestation.MODES } ?: return null
        val url = block.text("challengeEndpoint")?.takeIf { sameOrigin(it, origin) } ?: return null
        return OrganizationAttestation(mode, url).takeIf { version(block) == 1 }
    }

    /**
     * The operator notice (`instance.disclaimer`): all three texts required, so
     * a partial block is dropped. The operator's words are kept unchanged; an
     * empty English text falls back to German, the plugin's server-side rule.
     * A notice without a base (German) text or a version is dropped.
     */
    private fun disclaimer(element: JsonElement?): OrganizationDisclaimer? {
        val block = element as? JsonObject ?: return null
        // All three texts are required by the contract; a partial block drops.
        val de = block.text("de")?.takeIf { it.trim().isNotEmpty() } ?: return null
        val en = block.text("en") ?: return null
        val version = block.text("version")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        // Empty English falls back to German, the plugin's server-side rule.
        val enText = if (en.isBlank()) de else en
        return OrganizationDisclaimer(de = de, en = enText, version = version)
    }

    private fun sameOrigin(url: String?, origin: DiscoveryOrigin): Boolean {
        if (url == null || url.any { it.isWhitespace() }) return false
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return sameAuthority(uri, origin) && belowBasePath(uri, origin.basePath)
    }

    private fun sameAuthority(uri: URI, origin: DiscoveryOrigin): Boolean {
        val scheme = uri.scheme?.lowercase() ?: return false
        return uri.rawUserInfo == null &&
            uri.rawFragment == null &&
            scheme == origin.scheme &&
            uri.host?.lowercase() == origin.host &&
            (if (uri.port == -1) DiscoveryOrigin.defaultPort(scheme) else uri.port) == origin.port
    }

    /**
     * Whether [uri]'s path lies at or below [basePath], compared as written
     * (case-sensitive, not decoded) and without anything that could step out of
     * it: dot segments, and what a server or proxy may turn into one ([PATH_ESCAPES]).
     * The root admits every path.
     */
    private fun belowBasePath(uri: URI, basePath: String): Boolean {
        if (basePath.isEmpty()) return true
        val path = uri.rawPath.orEmpty()
        if (PATH_ESCAPES.containsMatchIn(path)) return false
        // Also a percent-encoded dot segment: a browser would step out with it.
        val dotSegment = path.split('/').any { it.replace("%2e", ".", ignoreCase = true) in DOT_SEGMENTS }
        return !dotSegment && (path == basePath || path.startsWith("$basePath/"))
    }

    private fun scopes(oauth: JsonObject): List<String>? {
        val values = (oauth["scopes"] as? JsonArray)?.map { scope ->
            (scope as? JsonPrimitive)?.takeIf { it.isString }?.content
        }
        return values?.takeIf { list -> list.isNotEmpty() && list.all { !it.isNullOrEmpty() } }
            ?.filterNotNull()?.distinct()
    }

    /** The ids of the enabled features: `{ "version": n ≥ 1 }`; `false` and anything else means off. */
    private fun features(element: JsonElement?): Set<String> = (element as? JsonObject).orEmpty()
        .filter { (_, value) -> version(value).let { it != null && it >= 1 } }
        .keys

    /**
     * The ids of the features announced as `false`: switched off by the site's
     * operator. Kept apart from features the site does not name at all, which
     * leave the app's own behaviour in place.
     */
    private fun switchedOff(element: JsonElement?): Set<String> = (element as? JsonObject).orEmpty()
        .filter { (_, value) -> (value as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull == false }
        .keys

    /** `sync.backgroundIntervalMinutes`, an integer of at least [BACKGROUND_INTERVAL_MIN]. */
    private fun backgroundInterval(element: JsonElement?): Int? =
        ((element as? JsonObject)?.get("backgroundIntervalMinutes") as? JsonPrimitive)
            ?.takeIf { !it.isString }?.intOrNull
            ?.takeIf { it >= BACKGROUND_INTERVAL_MIN }

    /**
     * The route of a plugin feature that names one (`eventPlaces`: the places
     * of course dates; `userLanguage`: the profile language; `userEvents`: the
     * person's calendar): the feature in one of [versions] with a relative path
     * below the JSON:API base (lower-case segments, no dots, no leading slash).
     * Anything else means the site does not offer it.
     */
    private fun featureRoute(features: JsonElement?, key: String, versions: IntRange): String? {
        val feature = (features as? JsonObject)?.get(key) as? JsonObject ?: return null
        if (version(feature)?.let { it in versions } != true) return null
        return feature.text("route")?.takeIf { ROUTE.matches(it) }
    }

    private fun version(value: JsonElement?): Int? =
        ((value as? JsonObject)?.get("version") as? JsonPrimitive)?.intOrNull

    private fun externalLinks(element: JsonElement?): List<ExternalLink> = (element as? JsonArray).orEmpty()
        .mapNotNull { it as? JsonObject }
        .mapNotNull { link ->
            val type = link.text("type")?.let(ExternalLinkType::fromWire) ?: return@mapNotNull null
            val url = link.text("url")?.takeIf(ExternalLinkSanitizer::isSafe) ?: return@mapNotNull null
            val label = link.text("label")?.trim()?.takeIf { it.length in 1..LABEL_MAX }
            ExternalLink(type = type, label = label, url = url)
        }

    private fun mensa(element: JsonElement?): MensaProvider? {
        val mensa = element as? JsonObject ?: return null
        return when (MensaProviderKind.fromWire(mensa.text("provider"))) {
            MensaProviderKind.OpenMensa -> {
                val ids = (mensa["canteenIds"] as? JsonArray)?.map { (it as? JsonPrimitive)?.intOrNull }
                ids?.takeIf { list -> list.isNotEmpty() && list.all { it != null && it >= 0 } }
                    ?.let { MensaProvider(MensaProviderKind.OpenMensa, canteenIds = it.filterNotNull()) }
            }
            MensaProviderKind.Link -> mensa.text("url")?.takeIf(ExternalLinkSanitizer::isSafe)
                ?.let { MensaProvider(MensaProviderKind.Link, url = it) }
            MensaProviderKind.None -> null
        }
    }

    private fun pollIntervals(element: JsonElement?): OrganizationPollIntervals? {
        val block = element as? JsonObject ?: return null
        fun seconds(key: String) = (block[key] as? JsonPrimitive)?.intOrNull?.takeIf { it in POLL_MIN..POLL_MAX }
        val intervals = OrganizationPollIntervals(
            blubberChannelSeconds = seconds("blubberChannel"),
            blubberListSeconds = seconds("blubberList"),
            blubberMaxBackoffSeconds = seconds("blubberMaxBackoff"),
        )
        return intervals.takeIf { it != OrganizationPollIntervals() }
    }

    /** A string value; numbers and booleans are not strings. */
    private fun JsonObject.text(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content

    private fun invalid(reason: String) = DiscoveryVerdict.Invalid(reason)
}
