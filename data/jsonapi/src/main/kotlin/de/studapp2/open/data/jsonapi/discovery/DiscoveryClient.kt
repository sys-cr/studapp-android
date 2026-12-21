// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi.discovery

import android.util.Log
import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.data.net.studAppHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlinx.io.readByteArray

/**
 * Fetches the discovery of a Stud.IP instance and validates it with
 * [DiscoveryParser].
 *
 * Hardened like every other request of the app ([studAppHttpClient]: TLS 1.2
 * minimum, https only except the debug build's loopback test server), plus:
 * no redirects (the answer must come from the host the user confirms), a
 * time limit for the whole request and a size limit for the body, and
 * `If-None-Match` with a known entity tag. [appVersion] goes along as
 * `X-App-Version`, as on the JSON:API requests, to the address the user named
 * and nowhere else; blank leaves it off.
 */
class DiscoveryClient(
    private val appVersion: String = "",
    httpClient: HttpClient? = null,
    private val timeoutMs: Long = TIMEOUT_MS,
    private val maxBytes: Long = MAX_BYTES,
    private val log: (String) -> Unit = { Log.w(TAG, it) },
) : InstanceDiscovery {

    private val client: HttpClient = httpClient ?: studAppHttpClient {
        engine {
            connectTimeout = CONNECT_TIMEOUT_MS
            socketTimeout = SOCKET_TIMEOUT_MS
        }
        followRedirects = false
        expectSuccess = false
    }

    // A cancelled caller must stay cancelled; every other failure is a
    // missing answer (the engine wraps TLS and socket errors in several types).
    @Suppress("TooGenericExceptionCaught")
    override suspend fun discover(request: ConnectRequest, knownEtag: String?): DiscoveryOutcome = try {
        withTimeout(timeoutMs) { fetch(request, knownEtag) }
    } catch (timeout: TimeoutCancellationException) {
        log("discovery timed out: ${timeout::class.simpleName}")
        DiscoveryOutcome.Unreachable
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        log("discovery unreachable: ${failure::class.simpleName}")
        DiscoveryOutcome.Unreachable
    }

    private suspend fun fetch(request: ConnectRequest, knownEtag: String?): DiscoveryOutcome {
        val url = discoveryUrl(request)
        return client.prepareGet(url) {
            header(HttpHeaders.Accept, "application/json")
            if (appVersion.isNotBlank()) header("X-App-Version", appVersion)
            knownEtag?.let { header(HttpHeaders.IfNoneMatch, it) }
        }.execute { response -> outcome(response, request) }
    }

    private suspend fun outcome(response: HttpResponse, request: ConnectRequest): DiscoveryOutcome =
        when (response.status) {
            HttpStatusCode.OK -> {
                val bytes = response.bodyAsChannel().readRemaining(maxBytes + 1).readByteArray()
                if (bytes.size > maxBytes) {
                    DiscoveryOutcome.Invalid("too-large")
                } else {
                    verdict(bytes.decodeToString(), request, response.headers[HttpHeaders.ETag])
                }
            }
            HttpStatusCode.NotModified -> DiscoveryOutcome.NotModified
            HttpStatusCode.NotFound -> DiscoveryOutcome.NotEnabled
            else -> DiscoveryOutcome.Failed(response.status.value)
        }

    private fun verdict(body: String, request: ConnectRequest, etag: String?): DiscoveryOutcome =
        when (val verdict = DiscoveryParser.parse(body, request)) {
            is DiscoveryVerdict.Valid ->
                DiscoveryOutcome.Found(verdict.organization, etag?.takeIf { it.length <= MAX_ETAG })
            DiscoveryVerdict.UpdateRequired -> DiscoveryOutcome.UpdateRequired
            is DiscoveryVerdict.Invalid -> {
                log("discovery rejected: ${verdict.reason}")
                DiscoveryOutcome.Invalid(verdict.reason)
            }
        }

    companion object {
        /** Path of the discovery below the site's base path. */
        const val PATH = "/jsonapi.php/v1/app-connect/discovery"

        /** `<scheme>://<host>[:<port>]<base path>/jsonapi.php/v1/app-connect/discovery` for [request]. */
        fun discoveryUrl(request: ConnectRequest): String = DiscoveryOrigin.of(request).siteUrl + PATH
        private const val TAG = "Discovery"
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val SOCKET_TIMEOUT_MS = 15_000
        private const val TIMEOUT_MS = 20_000L

        /** The plugin's answer is about 1 KiB; anything near this is not a discovery. */
        private const val MAX_BYTES = 64L * 1024
        private const val MAX_ETAG = 256
    }
}
