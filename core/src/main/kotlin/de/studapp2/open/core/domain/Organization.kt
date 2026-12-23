// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

import kotlinx.serialization.Serializable

/**
 * A Stud.IP instance accessible to the user, built from the discovery of its
 * app-connect plugin.
 *
 * @property id Identifier of the site: its host, plus `:port` for the local
 *   test server of a debug build. Also the key of its token store.
 * @property displayName Full institution name.
 * @property shortTitle Abbreviated institution name.
 * @property host Host name of the Stud.IP instance.
 * @property oauth2AuthorizeUrl OAuth 2.0 authorization endpoint.
 * @property oauth2TokenUrl OAuth 2.0 token endpoint.
 * @property oauth2ClientId Public OAuth 2.0 client id registered for the app.
 * @property oauth2RedirectUri Redirect URI registered for the app.
 * @property iconUrl Institution logo URL, if any.
 * @property webHomeUrl Web start page of the Stud.IP instance, if any.
 * @property accentColorHex Institution accent color as hex string, if any.
 * @property pollIntervals Server-configurable polling intervals, if any.
 * @property oauth2Scopes OAuth scopes the app requests.
 * @property pairingAvailable Whether the instance redeems pairing codes.
 */
@Serializable
data class Organization(
    val id: String,
    val displayName: String,
    val shortTitle: String,
    val host: String,
    /** Base URL for JSON:API requests, e.g. https://studip.example.org/jsonapi.php/v1 */
    val jsonApiBaseUrl: String = "",
    val oauth2AuthorizeUrl: String,
    val oauth2TokenUrl: String,
    val oauth2ClientId: String,
    val oauth2RedirectUri: String,
    val iconUrl: String?,
    val webHomeUrl: String?,
    /** Raw feature keys reported by this Stud.IP instance. */
    val features: Set<String> = emptySet(),
    val accentColorHex: String? = null,
    /** Maintainer-curated typed external links. Additive, optional. */
    val externalLinks: List<ExternalLink> = emptyList(),
    /** Optional mensa data-source descriptor. Additive, optional. */
    val mensaProvider: MensaProvider? = null,
    /**
     * Support address of the institution's e-learning / Stud.IP service.
     * Already validated by [SupportEmailSanitizer] on the way in; `null` when
     * the org record carries none or an unusable one.
     */
    val supportEmail: String? = null,
    /**
     * Server-configurable polling intervals; null means the app defaults
     * apply. Additive, optional – older org records omit it.
     */
    val pollIntervals: OrganizationPollIntervals? = null,
    /** OAuth scopes to request; Stud.IP knows the single scope `api`. */
    val oauth2Scopes: List<String> = listOf("api"),
    /** Whether the instance accepts pairing codes from its profile page. */
    val pairingAvailable: Boolean = false,
    /**
     * Route of the places of course dates, relative to the JSON:API base, when
     * the discovery announces the `eventPlaces` feature in version 1; `null`
     * keeps the free-text room.
     */
    val eventPlacesRoute: String? = null,
    /**
     * Route of the signed-in person's Stud.IP profile language, relative to the
     * JSON:API base, when the discovery announces the `userLanguage` feature in
     * version 1; `null` means the site cannot tell the app its language.
     */
    val userLanguageRoute: String? = null,
    /**
     * Route of the one-time web-login ticket, relative to the JSON:API base,
     * when the discovery announces the `webLogin` feature in version 1; `null`
     * means web deeplinks open signed out and the person signs in there.
     */
    val webLoginRoute: String? = null,
    /**
     * Route of the person's own calendar key, relative to the JSON:API base,
     * when the discovery announces the `icalKey` feature in version 1; `null`
     * means the key has to be fetched by hand on the Stud.IP publish page.
     */
    val icalKeyRoute: String? = null,
    /**
     * Route of the person's whole calendar (personal entries, the dates of the
     * courses shown in the calendar, their colour groups), relative to the
     * JSON:API base, when the discovery announces the `userEvents` feature in
     * version 1; `null` means the calendar is put together from
     * `users/{id}/events` and the per-course feeds.
     */
    val userEventsRoute: String? = null,
    /**
     * Feature ids the discovery announces as `false`: the site has the feature
     * and its operator switched it off. A feature the site does not name at
     * all is not in here, so the app keeps its own behaviour for it.
     */
    val switchedOff: Set<String> = emptySet(),
    /**
     * Interval of the periodic background sync the site asks for, in minutes
     * (at least 15, the WorkManager floor); `null` keeps the app's default.
     */
    val backgroundSyncIntervalMinutes: Int? = null,
    /**
     * RFC 7009 token revocation endpoint on the instance's own origin, if the
     * site announces one; sign-out then revokes the refresh token there.
     */
    val oauth2RevocationUrl: String? = null,
    /**
     * The operator notice the site announced (`instance.disclaimer`): shown
     * once after connecting and confirmed, re-shown when its version changes.
     * `null` when the operator configured none, and for older org records.
     * Additive, optional.
     */
    val disclaimer: OrganizationDisclaimer? = null,
    /**
     * Stud.IP version of the instance (`instance.studipVersion`), e.g. "6.2.3".
     * Decides between web addresses that changed with a release; `null` for
     * older org records. Additive, optional.
     */
    val studipVersion: String? = null,
    /**
     * The app check the site announced (discovery `attestation`); `null` when
     * it is off, and for older org records. Additive, optional.
     */
    val attestation: OrganizationAttestation? = null,
)

/**
 * Polling intervals an institution may set in its directory record, in
 * seconds. The client validates every value against its own hard bounds
 * before using it, so a record cannot ask the app to hammer the server.
 *
 * @property blubberChannelSeconds Interval while a chat channel is open in the foreground.
 * @property blubberListSeconds Interval while the conversation list is in the foreground.
 * @property blubberMaxBackoffSeconds Longest wait between two polls once the
 *   chat has been quiet for a while or the server keeps failing.
 */
@Serializable
data class OrganizationPollIntervals(
    val blubberChannelSeconds: Int? = null,
    val blubberListSeconds: Int? = null,
    val blubberMaxBackoffSeconds: Int? = null,
)

/** Returns true if the given JSON:API resource type is available on this org. */
fun Organization.supportsFeature(key: String): Boolean = key in features

/**
 * True when the discovery announces [key] as `false`. Only an explicit `false`
 * counts: a feature the site does not name keeps the app's own behaviour.
 */
fun Organization.isSwitchedOff(key: String): Boolean = key in switchedOff

/**
 * The institution's logo (`branding.logoUrl`) when it may be loaded: https,
 * without credentials, on the instance's own host – the host of the JSON:API
 * base, or [Organization.host] while that is unknown. A picture from anywhere
 * else would tell a third party when the app was opened; `null` keeps the
 * generic institution symbol.
 */
val Organization.institutionLogoUrl: String?
    get() {
        val url = iconUrl ?: return null
        val logo = runCatching { java.net.URI(url) }.getOrNull() ?: return null
        val instance = ExternalLinkSanitizer.hostOf(jsonApiBaseUrl) ?: host
        val sameHost = logo.host != null && logo.host.equals(instance, ignoreCase = true)
        return url.takeIf { logo.scheme.equals("https", ignoreCase = true) && logo.rawUserInfo == null && sameHost }
    }

/**
 * The institution's own host used as the allowlist anchor for external links
 * and mensa `link` URLs ([ExternalLinkSanitizer]). Prefers the web home host,
 * falling back to the JSON:API host.
 */
val Organization.primaryHost: String
    get() = ExternalLinkSanitizer.hostOf(webHomeUrl)
        ?: ExternalLinkSanitizer.hostOf(jsonApiBaseUrl)
        ?: host
