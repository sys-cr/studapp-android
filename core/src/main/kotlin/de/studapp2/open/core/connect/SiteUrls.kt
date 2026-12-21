// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import java.net.URI

/**
 * Addresses on the Stud.IP site the app is signed in to, derived from its
 * JSON:API base URL (`https://host/studip/jsonapi.php/v1`).
 *
 * A site may be served below a path (`/studip/`), so web pages are resolved
 * against the installation root, never against the host alone. Addresses a
 * site hands back are held against that site: the same origin (scheme, host,
 * effective port) and, for web pages, a path inside the installation.
 */
object SiteUrls {

    /**
     * The Stud.IP installation root of a JSON:API base URL: everything before
     * `jsonapi.php`, ending in a slash, so a site served below a path keeps it.
     * Null when the URL has no host.
     */
    fun root(jsonApiBaseUrl: String): URI? {
        val uri = runCatching { URI(jsonApiBaseUrl.trim()) }.getOrNull() ?: return null
        if (uri.host.isNullOrEmpty()) return null
        val path = uri.rawPath.orEmpty()
        val marker = path.indexOf(JSON_API_SEGMENT)
        val root = if (marker >= 0) path.substring(0, marker) else "/"
        return runCatching { uri.resolve(if (root.endsWith("/")) root else "$root/") }.getOrNull()
    }

    /**
     * [relativePath] (e.g. `dispatch.php/course/details/index?cid=…`, without
     * a leading slash) resolved against the site's [root]; null when the base
     * URL has no host.
     */
    fun webUrl(jsonApiBaseUrl: String, relativePath: String): String? {
        val base = root(jsonApiBaseUrl) ?: return null
        return runCatching { base.resolve(relativePath.removePrefix("/")).toString() }.getOrNull()
    }

    /** Scheme, host and effective port of [url], lower case; null if it has no usable authority. */
    fun origin(url: String): String? {
        val uri = parse(url) ?: return null
        val scheme = uri.scheme?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
        val port = if (uri.port == -1) defaultPort(scheme) ?: return null else uri.port
        return "$scheme://$host:$port"
    }

    /**
     * Whether [url] is a web page of the site behind [jsonApiBaseUrl]: https,
     * the same origin as the site, and a path inside its installation root.
     */
    fun isWebPageOfSite(url: String, jsonApiBaseUrl: String): Boolean {
        val site = root(jsonApiBaseUrl) ?: return false
        val uri = parse(url) ?: return false
        if (uri.scheme?.lowercase() != HTTPS) return false
        val expected = origin(site.toString()) ?: return false
        if (origin(url) != expected) return false
        val normalized = uri.normalize()
        // A dot segment left after normalising, also a percent-encoded one,
        // would let a browser step out of the installation.
        if (normalized.path.orEmpty().split('/').any { it == ".." || it == "." }) return false
        val path = normalized.rawPath?.takeIf { it.isNotEmpty() } ?: "/"
        val prefix = site.rawPath.orEmpty()
        return path.startsWith(prefix) || "$path/" == prefix
    }

    /**
     * Whether [url] is a calendar subscription of the site behind
     * [jsonApiBaseUrl]: a `webcal` address on the site's host, on the default
     * port. Calendar apps fetch `webcal` over https on port 443, so any other
     * port would not reach the site.
     */
    fun isWebcalOfSite(url: String, jsonApiBaseUrl: String): Boolean {
        val uri = parse(url) ?: return false
        if (uri.scheme?.lowercase() !in WEBCAL_SCHEMES) return false
        if (uri.port != -1 && uri.port != HTTPS_PORT) return false
        val host = uri.host?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        val site = root(jsonApiBaseUrl)?.host?.lowercase() ?: return false
        return host == site
    }

    /** [url] as an absolute URI without embedded credentials or whitespace, or null. */
    private fun parse(url: String): URI? {
        val trimmed = url.trim()
        if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (uri.rawUserInfo != null) return null
        return uri
    }

    private fun defaultPort(scheme: String): Int? = when (scheme) {
        HTTPS -> HTTPS_PORT
        "http" -> HTTP_PORT
        else -> null
    }

    private const val JSON_API_SEGMENT = "jsonapi.php"
    private const val HTTPS = "https"
    private val WEBCAL_SCHEMES = setOf("webcal", "webcals")
    private const val HTTP_PORT = 80
    private const val HTTPS_PORT = 443
}
