// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.connect.SiteUrls
import de.studapp2.open.core.util.suspendCatching
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Requests a one-time **web-login ticket** from the app-connect plugin's
 * `webLogin` route, so a Stud.IP web deeplink opens already logged in – the
 * OAuth→web session handover. The app's OAuth bearer authenticates only the
 * JSON:API; this exchanges it server-side for a short-lived, single-use
 * web-login URL.
 *
 * Capability-gated + fail-soft: the caller passes the route the discovery
 * announced ([de.studapp2.open.core.domain.Organization.webLoginRoute]); if
 * the site does not offer it, or anything fails, [ticketUrl] returns `null`
 * and the caller falls back to opening the plain deeplink in the default
 * browser. The bearer token never leaves the device; only the returned
 * single-use URL is opened.
 *
 * The answer decides where the browser goes, so it is held against the site
 * the app is signed in to: https on exactly that origin (host and port) and
 * inside its installation path, nothing else. A site that answers with
 * somebody else's address gets no browser.
 */
class WebLoginTicketClient(
    private val jsonApiClient: JsonApiClient,
    private val jsonApiBaseUrl: String,
) {

    /**
     * @param route the plugin route from the discovery (`webLoginRoute`),
     *   relative to the JSON:API base.
     * @param returnTo path relative to the Stud.IP base URL, without a
     *   leading slash (e.g. `dispatch.php/course/details/index?cid=…`), or
     *   null for the start page. A leading slash is refused by the plugin.
     * @return the one-time login URL on the institution's own host, or null
     *   when unavailable or pointing somewhere else.
     */
    suspend fun ticketUrl(route: String, returnTo: String?): String? {
        val payload = buildJsonObject {
            if (returnTo != null) put("return_to", returnTo)
        }.toString()

        // Without a ticket the plain deeplink opens, so a failure is not reported.
        val obj = withoutProblemNotices {
            suspendCatching { jsonApiClient.postForJsonObject("/$route", payload) }.getOrNull()
        } ?: return null

        val url = ((obj["data"] as? JsonObject)?.get("url") as? JsonPrimitive)?.contentOrNull ?: return null
        // The discovery already holds the site's web root and its JSON:API to
        // the same origin, so the ticket can only name that one origin and a
        // page of that installation – not a neighbour on the same domain, not
        // another port on the same host.
        return url.takeIf { SiteUrls.isWebPageOfSite(it, jsonApiBaseUrl) }
    }
}
