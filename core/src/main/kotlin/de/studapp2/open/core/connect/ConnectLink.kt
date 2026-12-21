// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

import de.studapp2.open.core.connect.ConnectLinkResult.Reason
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.URLDecoder

/**
 * A request to connect to a Stud.IP instance, taken from a connect link, a
 * scanned landing page URL or a typed address.
 *
 * A request never connects on its own: the connect screen fetches the
 * instance's discovery, shows its name and host and waits for the user.
 *
 * @property host Lower-case host name of the instance, without scheme, user
 *   info, port or path.
 * @property port Port, only for the local test server of a debug build.
 * @property code Optional single-use pairing code, normalised to upper case.
 *   Secret: never logged, never persisted, and left out of [toString].
 * @property basePath The path Stud.IP is installed below (`/studip`), empty
 *   for the root of the host; see [ConnectLinkParser.isBasePath].
 */
class ConnectRequest(
    val host: String,
    val port: Int? = null,
    val code: String? = null,
    val basePath: String = "",
) {
    /** `host` or `host:port`. */
    val authority: String get() = if (port == null) host else "$host:$port"

    /**
     * `host[:port][/base/path]`: for display, and the id of the site. For the
     * root of a host it is the [authority], as before base paths existed.
     */
    val address: String get() = authority + basePath

    /** The same request without the pairing code. */
    fun withoutCode(): ConnectRequest = ConnectRequest(host, port, basePath = basePath)

    override fun equals(other: Any?): Boolean =
        other is ConnectRequest &&
            other.host == host &&
            other.port == port &&
            other.code == code &&
            other.basePath == basePath

    override fun hashCode(): Int =
        ((host.hashCode() * 31 + (port ?: 0)) * 31 + (code?.hashCode() ?: 0)) * 31 + basePath.hashCode()

    override fun toString(): String = "ConnectRequest(host=$address, code=${if (code == null) "none" else "***"})"
}

/** Outcome of the [ConnectLinkParser] functions. A rejection carries a reason, never the rejected value. */
sealed interface ConnectLinkResult {
    data class Accepted(val request: ConnectRequest) : ConnectLinkResult

    data class Rejected(val reason: Reason) : ConnectLinkResult

    /**
     * The first rule an input breaks – safe to log, it names no part of the
     * input. [wire] is the name the shared contract test vectors use.
     */
    enum class Reason(val wire: String) {
        Scheme("scheme"),
        Authority("authority"),
        Path("path"),
        HostMissing("hostMissing"),
        HostDuplicate("hostDuplicate"),
        Host("host"),
        Port("port"),
        Loopback("loopback"),
        Code("code"),
        CodeDuplicate("codeDuplicate"),
        Query("query"),
        BasePath("basePath"),
        BasePathDuplicate("basePathDuplicate"),
    }
}

/**
 * Strict parser for the two ways an instance hands its address – and
 * optionally a pairing code – to the app, as defined by the app-connect
 * connect-link contract:
 *
 *  - connect link `de.studapp2.open:/connect?host=<host>[&path=<base path>][&p=<code>]`
 *    ([parseConnectLink]),
 *  - landing page URL `https://<host><base path>/plugins.php/appconnect/get[#p=<code>]`,
 *    the content of the QR code on the Stud.IP profile page
 *    ([parseLandingPageUrl]).
 *
 * Host: a lower-case DNS name (Punycode for international names), labels of
 * 1–63 characters from `a–z0–9-`, at least two labels, at most 253 characters,
 * no IP literal, no user info, path or query. Code: exactly 26 characters of
 * Crockford Base32; lower case is accepted and normalised. Base path: optional,
 * see [isBasePath].
 *
 * `debugBuild` opens the one exception for a local test instance:
 * `localhost` and `127.0.0.1`, with or without a port, reached over plain
 * http. A port is accepted only there; release builds reject both.
 */
object ConnectLinkParser {
    const val SCHEME = "de.studapp2.open"
    const val PATH = "/connect"
    const val LANDING_PATH = "/plugins.php/appconnect/get"

    /** Query (connect link) and fragment (landing page) parameter carrying the pairing code. */
    const val CODE_PARAM = "p"
    const val HOST_PARAM = "host"
    const val PATH_PARAM = "path"

    const val CODE_LENGTH = 26
    const val CODE_ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    private const val MAX_HOST_LENGTH = 253
    private const val MAX_PORT = 65_535
    private val LABEL = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")
    private val DIGITS = Regex("^[0-9]{1,5}$")
    private val LOOPBACK_HOSTS = setOf("localhost", "127.0.0.1")
    private const val MAX_BASE_PATH_LENGTH = 200
    private const val MAX_BASE_PATH_SEGMENTS = 8
    private val BASE_PATH_SEGMENT = Regex("^[A-Za-z0-9._~-]{1,63}$")

    /** Parses a connect link (`de.studapp2.open:/connect?…`). */
    fun parseConnectLink(link: String, debugBuild: Boolean): ConnectLinkResult = parsing {
        val colon = link.indexOf(':')
        ensure(colon > 0 && link.substring(0, colon).equals(SCHEME, ignoreCase = true), Reason.Scheme)
        val rest = link.substring(colon + 1)
        ensure(!rest.startsWith("//"), Reason.Authority)
        val path = rest.substringBefore('?')
        ensure('#' !in rest && path == PATH, Reason.Path)
        val params = params(rest.substringAfter('?', missingDelimiterValue = ""))

        val hosts = params[HOST_PARAM].orEmpty()
        ensure(hosts.isNotEmpty(), Reason.HostMissing)
        ensure(hosts.size == 1, Reason.HostDuplicate)
        val rawHost = decode(hosts.single()) ?: reject(Reason.Host)
        ensure(rawHost.isNotEmpty(), Reason.HostMissing)
        val (host, port) = hostAndPort(rawHost, debugBuild)
        val paths = params[PATH_PARAM].orEmpty()
        ensure(paths.size <= 1, Reason.BasePathDuplicate)
        val basePath = paths.singleOrNull()?.let { decode(it)?.takeIf(::isBasePath) ?: reject(Reason.BasePath) }
        ConnectRequest(host, port, code(params[CODE_PARAM].orEmpty()), basePath.orEmpty())
    }

    /** Parses a landing page URL (`https://<host>[<base path>]/plugins.php/appconnect/get#p=…`). */
    fun parseLandingPageUrl(url: String, debugBuild: Boolean): ConnectLinkResult = parsing {
        val scheme = url.substringBefore("://", missingDelimiterValue = "").lowercase()
        ensure(scheme == "https" || scheme == "http", Reason.Scheme)
        val afterScheme = url.substringAfter("://")
        val authorityEnd = afterScheme.indexOfFirst { it == '/' || it == '?' || it == '#' }
            .let { if (it < 0) afterScheme.length else it }
        val authority = afterScheme.substring(0, authorityEnd)
        // Plain http is the debug build's loopback exception only; decided before
        // the host rules so a release build names the transport, not the host.
        ensure(scheme == "https" || debugBuild && isLoopback(authority.substringBefore(':')), Reason.Scheme)
        val (host, port) = hostAndPort(authority, debugBuild)

        val remainder = afterScheme.substring(authorityEnd)
        val beforeFragment = remainder.substringBefore('#')
        val path = beforeFragment.substringBefore('?')
        ensure(path.endsWith(LANDING_PATH), Reason.Path)
        // Taken as it stands: an encoded character is not part of a base path.
        val basePath = path.removeSuffix(LANDING_PATH)
        ensure(basePath.isEmpty() || isBasePath(basePath), Reason.BasePath)
        ensure('?' !in beforeFragment, Reason.Query)
        val fragment = remainder.substringAfter('#', missingDelimiterValue = "")
        ConnectRequest(host, port, code(params(fragment)[CODE_PARAM].orEmpty()), basePath)
    }

    /**
     * Parses the content of a scanned QR code: a landing page URL or a connect
     * link. Anything else – another app's QR code, a plain web link – is
     * rejected.
     */
    fun parseScanned(content: String, debugBuild: Boolean): ConnectLinkResult {
        val text = content.trim()
        return if (text.startsWith("$SCHEME:", ignoreCase = true)) {
            parseConnectLink(text, debugBuild)
        } else {
            parseLandingPageUrl(text, debugBuild)
        }
    }

    /**
     * Parses an address the user typed: a host name (`studip.example.org`),
     * optionally followed by a base path (`example.org/studip`), optionally
     * written as `https://…[/]`, or a pasted connect link or landing page URL.
     * Typed host names are lower-cased first, the base path keeps its case;
     * everything else follows the same rules as a link.
     */
    fun parseTypedAddress(input: String, debugBuild: Boolean): ConnectLinkResult {
        val text = input.trim()
        if (text.startsWith("$SCHEME:", ignoreCase = true) || LANDING_PATH in text) {
            return parseScanned(text, debugBuild)
        }
        return parsing {
            val insecure = text.startsWith("http://", ignoreCase = true)
            val address = text.removePrefixIgnoringCase("https://").removePrefixIgnoringCase("http://").trimEnd('/')
            val authority = address.substringBefore('/')
            ensure(!insecure || debugBuild && isLoopback(authority.substringBefore(':')), Reason.Scheme)
            ensure(authority.isNotEmpty(), Reason.HostMissing)
            val (host, port) = hostAndPort(authority.lowercase(), debugBuild)
            val basePath = address.substring(authority.length)
            ensure(basePath.isEmpty() || isBasePath(basePath), Reason.BasePath)
            ConnectRequest(host, port, basePath = basePath)
        }
    }

    /**
     * Whether [path] is a base path: starts with `/`, does not end with `/`,
     * one to eight segments of 1–63 characters from `A–Z a–z 0–9 - . _ ~`, no
     * segment `.` or `..`, at most 200 characters. The empty root is not a
     * base path; callers treat it apart.
     */
    fun isBasePath(path: String): Boolean {
        if (path.length > MAX_BASE_PATH_LENGTH || !path.startsWith('/')) return false
        val segments = path.substring(1).split('/')
        return segments.size <= MAX_BASE_PATH_SEGMENTS &&
            segments.all { BASE_PATH_SEGMENT.matches(it) && it != "." && it != ".." }
    }

    /** True for `localhost` / `127.0.0.1`. */
    fun isLoopback(host: String): Boolean = host.lowercase() in LOOPBACK_HOSTS

    /**
     * Normalises a pairing code: upper case, exactly [CODE_LENGTH] characters
     * of [CODE_ALPHABET]; null for anything else. Only ASCII letters are
     * upper-cased, so no other script can fold into the alphabet.
     */
    fun normalizeCode(code: String): String? {
        if (code.length != CODE_LENGTH) return null
        val upper = buildString { code.forEach { append(if (it in 'a'..'z') it.uppercaseChar() else it) } }
        return upper.takeIf { it.all { c -> c in CODE_ALPHABET } }
    }

    /** Splits and validates `host[:port]`; rejects with the first broken rule. */
    private fun hostAndPort(raw: String, debugBuild: Boolean): Pair<String, Int?> {
        ensure(raw.none { it.code > ASCII_MAX || it in FORBIDDEN_HOST_CHARS }, Reason.Host)
        val parts = raw.split(':')
        ensure(parts.size <= 2, Reason.Host)
        val host = parts[0]
        val rawPort = parts.getOrNull(1)
        if (isLoopback(host)) {
            ensure(host == host.lowercase(), Reason.Host)
            ensure(debugBuild, Reason.Loopback)
            return host to rawPort?.let { parsePort(it) ?: reject(Reason.Port) }
        }
        ensure(isDnsHost(host), Reason.Host)
        ensure(rawPort == null, Reason.Port)
        return host to null
    }

    /** The normalised code from the code parameter's values, null when there is none. */
    private fun code(values: List<String>): String? {
        ensure(values.size <= 1, Reason.CodeDuplicate)
        return values.singleOrNull()?.let { decode(it)?.let(::normalizeCode) ?: reject(Reason.Code) }
    }

    private fun isDnsHost(host: String): Boolean {
        val labels = host.split('.')
        // A plain host name has a domain; the last label is never all digits (no IPv4 literal).
        return host.length <= MAX_HOST_LENGTH &&
            labels.size >= 2 &&
            !labels.last().all { it.isDigit() } &&
            labels.all { LABEL.matches(it) }
    }

    /** A written-out port, 1–65535, digits only; null otherwise. */
    private fun parsePort(raw: String): Int? = raw.takeIf { DIGITS.matches(it) }?.toInt()?.takeIf { it in 1..MAX_PORT }

    /**
     * Splits `a=1&b=2` into raw values per decoded key. Values stay encoded
     * until they are used, so an undecodable unknown parameter does no harm.
     */
    private fun params(raw: String): Map<String, List<String>> = raw.split('&')
        .filter { it.isNotEmpty() }
        .mapNotNull { pair -> decode(pair.substringBefore('='))?.let { it to pair.substringAfter('=', "") } }
        .groupBy({ it.first }, { it.second })

    private fun decode(part: String): String? =
        runCatching { URLDecoder.decode(part, Charsets.UTF_8.name()) }.getOrNull()

    private fun String.removePrefixIgnoringCase(prefix: String): String =
        if (startsWith(prefix, ignoreCase = true)) substring(prefix.length) else this

    /** Runs [block]; a [reject] inside it becomes the result. */
    private inline fun parsing(block: () -> ConnectRequest): ConnectLinkResult = try {
        ConnectLinkResult.Accepted(block())
    } catch (rejection: Rejection) {
        ConnectLinkResult.Rejected(rejection.reason)
    }

    private fun ensure(condition: Boolean, reason: Reason) {
        if (!condition) reject(reason)
    }

    private fun reject(reason: Reason): Nothing = throw Rejection(reason)

    /** Internal control flow of the parser; carries the reason only, and no stack trace. */
    private class Rejection(val reason: Reason) : RuntimeException(reason.wire) {
        override fun fillInStackTrace(): Throwable = this
    }

    private const val ASCII_MAX = 0x7F

    /** Characters that make a value more than a host name: scheme, user info, path, query, IPv6 literal. */
    private const val FORBIDDEN_HOST_CHARS = "/?#@[] \\%"
}

/**
 * Hand-over point between the link dispatcher and the connect screen: the
 * latest accepted connect request, until the connect screen takes it, and a
 * host to suggest when the screen opens without one (after the device was
 * removed, or a session from an older app version was retired). Kept in
 * memory only – the pairing code is not written anywhere.
 */
class PendingConnectRequests {
    private val state = MutableStateFlow<ConnectRequest?>(null)
    private val suggestion = MutableStateFlow<ConnectRequest?>(null)

    /** The request waiting for the connect screen, or null. */
    val request: StateFlow<ConnectRequest?> = state.asStateFlow()

    /** A host to prefill on the connect screen, never carrying a code. */
    val suggestedHost: StateFlow<ConnectRequest?> = suggestion.asStateFlow()

    /** Stores [request]; a newer link replaces an unconfirmed older one. */
    fun offer(request: ConnectRequest) {
        state.value = request
    }

    /** Drops the pending request (taken over or dismissed). */
    fun consume() {
        state.value = null
    }

    /** Suggests [request]'s host for the address field (its code is dropped). */
    fun suggest(request: ConnectRequest) {
        suggestion.value = request.withoutCode()
    }

    /** The suggestion was shown. */
    fun consumeSuggestion() {
        suggestion.value = null
    }
}
