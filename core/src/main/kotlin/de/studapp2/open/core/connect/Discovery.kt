// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import de.studapp2.open.core.domain.Organization
import java.net.URI

/**
 * Reads the discovery of a Stud.IP instance
 * (`GET /jsonapi.php/v1/app-connect/discovery`), the only source of site data.
 */
interface InstanceDiscovery {
    /**
     * Fetches and validates the discovery of the instance [request] names.
     * With [knownEtag], an unchanged answer comes back as
     * [DiscoveryOutcome.NotModified].
     */
    suspend fun discover(request: ConnectRequest, knownEtag: String? = null): DiscoveryOutcome
}

/** What a discovery request came to. Failure cases carry no response content. */
sealed interface DiscoveryOutcome {
    /** A valid answer; [etag] validates it on the next request. */
    data class Found(val organization: Organization, val etag: String?) : DiscoveryOutcome

    /** The answer matches [InstanceDiscovery.discover]'s `knownEtag`. */
    data object NotModified : DiscoveryOutcome

    /** 404: the instance has no app-connect plugin, or it is switched off. */
    data object NotEnabled : DiscoveryOutcome

    /** The instance speaks a newer discovery version than this app. */
    data object UpdateRequired : DiscoveryOutcome

    /** The answer breaks the data contract; [reason] is a fixed rule name, safe to log. */
    data class Invalid(val reason: String) : DiscoveryOutcome

    /** No answer: network, TLS or timeout. */
    data object Unreachable : DiscoveryOutcome

    /** Any other HTTP status. */
    data class Failed(val status: Int) : DiscoveryOutcome
}

/**
 * Site ids: an instance is identified by host, port and base path
 * (`example.org`, `localhost:8032`, `example.org/studip`). For the root of a
 * host the id is the host (with a port) alone, so sites stored before base
 * paths existed keep their id.
 */
object SiteIds {
    /** The site id of [request]: its host, plus `:port` and the base path when it names them. */
    fun of(request: ConnectRequest): String = request.address

    /**
     * The host of the instance behind [jsonApiBaseUrl], plus the port when the
     * URL names one other than the scheme's default; without a base path.
     * Null when the URL has no host.
     */
    fun fromUrl(jsonApiBaseUrl: String): String? {
        val uri = runCatching { URI(jsonApiBaseUrl.trim()) }.getOrNull() ?: return null
        val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val defaultPort = if (uri.scheme.equals("http", ignoreCase = true)) HTTP_PORT else HTTPS_PORT
        return if (uri.port == -1 || uri.port == defaultPort) host else "$host:${uri.port}"
    }

    /**
     * The connect request for a site id (`host[:port][/base/path]`), without a
     * code. Null when the id has no host, a port that is no number or a base
     * path that breaks the rules.
     */
    fun toRequest(siteId: String): ConnectRequest? {
        val authority = siteId.substringBefore('/')
        val basePath = siteId.substring(authority.length)
        if (basePath.isNotEmpty() && !ConnectLinkParser.isBasePath(basePath)) return null
        val host = authority.substringBefore(':')
        val port = authority.substringAfter(':', "").takeIf { it.isNotEmpty() }?.let { it.toIntOrNull() ?: return null }
        return host.takeIf { it.isNotEmpty() }?.let { ConnectRequest(it, port, basePath = basePath) }
    }

    private const val HTTP_PORT = 80
    private const val HTTPS_PORT = 443
}
