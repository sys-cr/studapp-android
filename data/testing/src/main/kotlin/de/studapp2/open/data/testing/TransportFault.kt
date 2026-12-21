// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLHandshakeException

private const val HTML = "text/html; charset=utf-8"
private const val VND_API = "application/vnd.api+json"
private val SUCCESS = 200..299

/**
 * The ways a request to Stud.IP goes wrong in the field, as one list a test can
 * run a service against (`@EnumSource(TransportFault::class)`).
 *
 * Why an enum and not ad-hoc stubs: a fake that only knows the happy path and
 * [de.studapp2.open.data.jsonapi.JsonApiException] misses the other rows,
 * where the failures sit – an `IOException` crashing a view model,
 * an unreadable 200 leaving an outbox item in `Sending`, a maintenance page
 * read as a dead login. A service test that iterates this enum meets all of
 * them, including rows added later.
 *
 * A fault is either a transport failure ([exception] is set: there is no HTTP
 * answer at all) or an HTTP answer the client has to survive ([status],
 * [contentType], [body], [headers]).
 */
enum class TransportFault(
    val status: Int? = null,
    val contentType: String = HTML,
    val body: String = "",
    val headers: Map<String, String> = emptyMap(),
    private val failure: (() -> IOException)? = null,
) {
    /** No network: DNS lookup fails, as in flight mode. */
    OFFLINE(failure = { UnknownHostException("studip.test") }),

    /** The server accepted the connection but never answered in time. */
    TIMEOUT(failure = { SocketTimeoutException("Read timed out") }),

    /** A proxy or load balancer dropped the connection mid-answer. */
    CONNECTION_RESET(failure = { SocketException("Connection reset") }),

    /** Certificate or protocol mismatch, e.g. an intercepting network. */
    TLS_FAILURE(failure = { SSLHandshakeException("Handshake failed") }),

    /** PHP fatal error: Stud.IP's own HTML error page. */
    HTML_500(status = 500, body = "<html><body><h1>Houston, we have a problem</h1></body></html>"),

    /** The web server in front of Stud.IP could not reach it. */
    HTML_502(status = 502, body = "<html><head><title>502 Bad Gateway</title></head><body>nginx</body></html>"),

    /** Planned maintenance window. Must never read as a dead login. */
    MAINTENANCE_503(
        status = 503,
        body = "<html><body><h1>Wartungsarbeiten</h1><p>Stud.IP ist gleich wieder da.</p></body></html>",
        headers = mapOf("Retry-After" to "3600"),
    ),

    /** A 200 without a body, e.g. from a misbehaving proxy. */
    EMPTY_BODY_200(status = 200, contentType = VND_API),

    /** A 200 whose JSON stops halfway, e.g. a connection cut after the headers. */
    TRUNCATED_JSON_200(status = 200, contentType = VND_API, body = """{"meta":{"page":{"offset":0,"limit":30,"to"""),

    /** A captive portal (hotel, train Wi-Fi) answering every request with its login page. */
    CAPTIVE_PORTAL_200(status = 200, body = "<html><body><form action=\"/login\">WLAN-Anmeldung</form></body></html>"),

    /** Rate limited with a `Retry-After` no caller may actually wait for. */
    HUGE_RETRY_AFTER_429(
        status = 429,
        contentType = VND_API,
        body = """{"errors":[{"status":"429","title":"Too Many Requests"}]}""",
        headers = mapOf("Retry-After" to Int.MAX_VALUE.toString()),
    ),

    /** The token is rejected, and so is the refreshed one. */
    UNAUTHORIZED_401(
        status = 401,
        contentType = VND_API,
        body = """{"errors":[{"status":"401","title":"Unauthorized"}]}""",
    ),
    ;

    /**
     * True when Stud.IP itself answered 2xx and only the body is unusable. A
     * write that ignores the body may count as done; a read has nothing to show.
     */
    val acceptedByServer: Boolean get() = status in SUCCESS && contentType == VND_API

    /** True when the request never got an HTTP answer. */
    val isTransport: Boolean get() = failure != null

    /** A fresh instance of the exception the HTTP engine throws, or null for an HTTP answer. */
    fun exception(): IOException? = failure?.invoke()
}
