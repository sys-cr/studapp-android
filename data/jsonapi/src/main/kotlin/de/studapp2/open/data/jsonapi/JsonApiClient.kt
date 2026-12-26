// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import android.util.Log
import de.studapp2.open.core.connect.AccessRefusal
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.net.studAppHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.call.NoTransformationFoundException
import io.ktor.client.call.body
import io.ktor.client.plugins.DefaultRequest
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logger
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.ChannelProvider
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.ContentConvertException
import io.ktor.serialization.kotlinx.json.json
import io.ktor.util.AttributeKey
import io.ktor.utils.io.jvm.javaio.toByteReadChannel
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.io.readByteArray
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import java.io.File
import java.io.InputStream
import java.net.URI
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger

private const val VNDAPI = "application/vnd.api+json"

/** Runaway guard for paginated reads, e.g. a server whose `links.next` loops. */
private const val MAX_PAGES = 500

/** Page size asked for before an instance has refused it. */
private const val PREFERRED_PAGE_SIZE = 200

/** The size Stud.IP documents, and the fallback every instance accepts. */
private const val DOCUMENTED_PAGE_SIZE = 30

/**
 * A refused parameter comes back as one of these. Deliberately only these two:
 * 401/403/404 say something about the token or the route, never about the page
 * size, and lowering it for them would be a wrong diagnosis.
 */
private val PAGE_SIZE_REFUSAL_STATUSES = setOf(400, 422)

/**
 * Some instances answer an over-large mailbox page with a 500 after ~15 s rather
 * than a 4xx, so a server error counts as a refusal too.
 */
private val SERVER_ERROR_STATUSES = 500..504

/** The session a request was sent under, kept on the request itself. */
private val SESSION_STAMP = AttributeKey<Long>("SessionStamp")

/** True when the payload names the delta filter, i.e. the filter was refused. */
private fun JsonApiException.namesUpdatedSinceFilter(): Boolean = errors.any { e ->
    listOfNotNull(e.title, e.detail, e.code).any { it.contains("updated_since", ignoreCase = true) }
}

/**
 * A plain-JSON answer from [JsonApiClient.getJsonObjectOnce].
 *
 * @property status The HTTP status.
 * @property body The object a `2xx` carried; `null` for any other status or a
 *   body that is not a JSON object.
 * @property errorCode `errors[0].code` of a refusal ([AppConnectErrors]);
 *   `null` for a `2xx` or a refusal without one.
 */
data class JsonObjectAnswer(val status: Int, val body: JsonObject?, val errorCode: String? = null)

/** One page from [JsonApiClient.fetchListPage]: its resources and the document's `meta`. */
data class ListPage(val data: List<JsonApiResourceObject>, val meta: JsonObject?)

/**
 * Thin Ktor wrapper around the Stud.IP JSON:API.
 * Token injection and base-URL are per-organisation.
 */
class JsonApiClient(
    val baseUrl: String,
    private val tokenProvider: suspend () -> String?,
    // Called once when a request comes back 401 to obtain a freshly-refreshed
    // token; the request is then retried a single time. Null = no retry.
    private val onUnauthorized: (suspend () -> String?)? = null,
    // Called when the plugin refuses the person's app access outright (a 403
    // with the block or privileged code), so the app can end the session and
    // tell them. Gets the [sessionStamp] the request was sent under. The
    // request still fails as usual. Null = ignored.
    private val onAccessRefused: (suspend (refusal: AccessRefusal, stamp: Long) -> Unit)? = null,
    // Called once when a request fails with a reportable problem (a server
    // error, or a plugin answer that says the app sent something wrong), so the
    // app can show a note the person can hand to support. Gets the
    // [sessionStamp] the request was sent under. The request still fails as
    // usual. Null = ignored. See [AppConnectErrors.reportableProblem]; a caller
    // that recovers from the failure wraps its requests in
    // [holdingProblemNotices] or [withoutProblemNotices].
    private val onProblem: (suspend (problem: JsonApiServerProblem, stamp: Long) -> Unit)? = null,
    // Names the session a request belongs to, read when it is sent, so a late
    // answer can be told from one of the session signed in by then.
    private val sessionStamp: () -> Long = { 0L },
    // The app's own version, sent anonymously as `X-App-Version` on every
    // request so the plugin can record it in its error log. Injected via DI
    // from BuildConfig.VERSION_NAME; blank leaves the header off.
    private val appVersion: String = "",
    httpClient: HttpClient? = null,
    // Backs off and retries when the instance answers 429.
    private val rateLimitRetry: RateLimitRetry = RateLimitRetry(),
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val client: HttpClient = (httpClient ?: defaultHttpClient()).let { base ->
        // Every request announces the app version, anonymously: the plugin
        // keeps it only in its error log. Applied here (not at each call site)
        // so it covers every request, and via `config` so it also reaches an
        // injected client in tests. Nothing else about the build or device
        // travels along; the session stamp stays on the device.
        base.config {
            install(DefaultRequest) {
                if (appVersion.isNotBlank()) header("X-App-Version", appVersion)
                attributes.put(SESSION_STAMP, sessionStamp())
            }
        }
    }

    private fun defaultHttpClient(): HttpClient = studAppHttpClient {
        engine {
            // Hard timeouts – prevents coroutine hangs against slow Stud.IP instances
            connectTimeout = 15_000
            socketTimeout = 30_000
        }
        install(ContentNegotiation) { json(json) }
        // Debug builds only, so request logging cannot be switched on in a
        // release build via a system property.
        if (BuildConfig.DEBUG) {
            install(Logging) {
                logger = object : Logger {
                    override fun log(message: String) {
                        // Redact the whole Authorization header value (not just a
                        // Bearer-shaped token) so no credential can leak via logs, and
                        // strip user-typed search terms from the logged request URL
                        // (filter[search]/filter[q] carry people/catalogue queries).
                        val sanitised = message
                            .replace(Regex("(?i)Authorization: .*"), "Authorization: [REDACTED]")
                            .replace(Regex("Bearer \\S+"), "Bearer [REDACTED]")
                            .replace(Regex("""filter(\[|%5B)[^=&\s]*(]|%5D)=[^&\s]*"""), "filter[…]=[REDACTED]")
                        Log.d("JsonApiClient", sanitised)
                    }
                }
                level = if (Log.isLoggable("JsonApiClient", Log.DEBUG)) {
                    LogLevel.HEADERS
                } else {
                    LogLevel.NONE
                }
            }
        }
    }

    /**
     * Fetches a paginated resource list as a [Flow].
     * Emits one item per page. Caller collects and flattens.
     *
     * @param path Relative path, e.g. "/users/{id}/courses"
     * @param pageSize Default 30 – Stud.IP default pagination.
     * @param extraParams Additional query parameters.
     */
    fun <T> paginate(
        path: String,
        pageSize: Int = 30,
        extraParams: Map<String, String> = emptyMap(),
        decoder: (JsonApiResourceObject) -> T?,
    ): Flow<List<T>> = flow {
        var nextUrl: String? = "$baseUrl$path"
        var pageNumber = 1

        while (nextUrl != null) {
            val response = authedGet(nextUrl!!) {
                header("Accept", VNDAPI)
                if (pageNumber == 1) {
                    // Only add pagination params on the first request
                    parameter("page[limit]", pageSize)
                    for ((k, v) in extraParams) parameter(k, v)
                }
                contentType(ContentType.parse(VNDAPI))
            }

            val envelope = response.readListEnvelope()

            val items = envelope.data
                ?.mapNotNull { el ->
                    val res = el.toResource(response.status.value)
                    decoder(res)
                }
                ?: emptyList()

            emit(items)

            nextUrl = nextPage(envelope, pageNumber)
            pageNumber++
        }
    }

    /**
     * The page after [pageNumber], or null after the last one. A list that goes
     * on where the app cannot follow is an error: callers delete stored rows
     * that a complete list no longer names.
     */
    private fun nextPage(envelope: JsonApiResponse<JsonArray>, pageNumber: Int): String? {
        val link = envelope.links?.next ?: return null
        if (pageNumber >= MAX_PAGES) throw IncompleteListException("more than $MAX_PAGES pages")
        return resolveLink(link) ?: throw IncompleteListException("next page on another origin")
    }

    private val baseUri: URI = URI(baseUrl)

    /** Scheme + host[:port] of [baseUrl] (e.g. "https://studip.example.org"). */
    private val origin: String = "${baseUri.scheme}://${baseUri.authority}"

    /**
     * Resolves a JSON:API `links.next` value to an absolute URL. Stud.IP returns
     * pagination links **server-root-relative** (e.g.
     * "/jsonapi.php/v1/users/…/events?page[offset]=30"), so a leading-slash link
     * must be appended to the [origin], NOT to [baseUrl] – the latter already
     * ends in "/jsonapi.php/v1", and concatenating doubled the path into a 404,
     * silently truncating every >1-page list (events, news, inbox) to 30 items.
     *
     * An absolute link to any other origin yields null and is not followed:
     * the next request carries the bearer token, which must never leave the
     * configured instance.
     */
    private fun resolveLink(link: String): String? = when {
        link.startsWith("http") -> link.takeIf(::isSameOrigin)
        link.startsWith("/") -> "$origin$link"
        else -> "$baseUrl/$link"
    }

    private fun isSameOrigin(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme.equals(baseUri.scheme, ignoreCase = true) &&
            uri.host != null &&
            uri.host.equals(baseUri.host, ignoreCase = true) &&
            effectivePort(uri) == effectivePort(baseUri)
    }

    private fun effectivePort(uri: URI): Int = when {
        uri.port != -1 -> uri.port
        uri.scheme.equals("https", ignoreCase = true) -> 443
        else -> 80
    }

    /**
     * Fetches all pages of a list resource **together with** the compound-
     * document `included` resources (e.g. `?include=user`). Returns the
     * primary resources and the merged, de-duplicated included resources, so
     * a caller can resolve relationship targets (names, e-mails) without a
     * second round-trip per item. A list longer than [MAX_PAGES] pages is an error.
     *
     * [stopAfterPage] ends the walk after the page it is given – for a route
     * whose newest rows come first, a page holding nothing the caller does not
     * already have means there is nothing newer behind it. The caller is the
     * only one that can judge that, and it has to remember that it stopped:
     * the result is then the newest rows, not the whole collection.
     */
    suspend fun fetchAllWithIncluded(
        path: String,
        pageSize: Int = 200,
        extraParams: Map<String, String> = emptyMap(),
        stopAfterPage: ((page: List<JsonApiResourceObject>) -> Boolean)? = null,
    ): Pair<List<JsonApiResourceObject>, List<JsonApiResourceObject>> {
        val primary = mutableListOf<JsonApiResourceObject>()
        val included = LinkedHashMap<String, JsonApiResourceObject>()
        var nextUrl: String? = "$baseUrl$path"
        var pageNumber = 1
        while (nextUrl != null) {
            val response = authedGet(nextUrl!!) {
                header("Accept", VNDAPI)
                if (pageNumber == 1) {
                    parameter("page[limit]", pageSize)
                    for ((k, v) in extraParams) parameter(k, v)
                }
                contentType(ContentType.parse(VNDAPI))
            }
            val envelope = response.readListEnvelope()
            val page = envelope.data?.map { it.toResource(response.status.value) }.orEmpty()
            primary.addAll(page)
            envelope.included?.forEach { inc -> included.putIfAbsent("${inc.type}:${inc.id}", inc) }
            if (stopAfterPage?.invoke(page) == true) break
            nextUrl = nextPage(envelope, pageNumber)
            pageNumber++
        }
        return primary to included.values.toList()
    }

    /**
     * Fetches a **non-paginated** list resource in a single GET. Some Stud.IP
     * collections reject the `page[limit]` parameter with a 400
     * ("Page parameter limit is not allowed."), most notably
     * `/users/{id}/schedule`, so they must not go through [paginate] – which
     * always injects `page[limit]` on the first request.
     */
    suspend fun <T> fetchList(
        path: String,
        extraParams: Map<String, String> = emptyMap(),
        decoder: (JsonApiResourceObject) -> T?,
    ): List<T> {
        val response = authedGet("$baseUrl$path") {
            header("Accept", VNDAPI)
            for ((k, v) in extraParams) parameter(k, v)
            contentType(ContentType.parse(VNDAPI))
        }
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        val envelope = response.document<JsonApiResponse<JsonArray>>()
        envelope.errors?.let { throw JsonApiException(response.status.value, it) }
        return envelope.data
            ?.mapNotNull { el -> decoder(el.toResource(response.status.value)) }
            ?: emptyList()
    }

    /** Returns the current access token (refreshed if the provider does so). */
    suspend fun currentToken(): String? = tokenProvider()

    /**
     * The `/users/me` resource of the authenticated user, resolved at most once
     * per client instance.
     *
     * Stud.IP 6.2 has **no** `/users/me/<rel>` aliases: the per-user
     * collections (`courses`, `events`, `inbox`, `news` …) all need the real
     * id, so nearly every repository has to resolve it before its first call,
     * and several screens want the attributes. Resolving it once saves
     * identical roundtrips on a cold start; callers decode the cached resource
     * instead.
     *
     * Deliberately not persisted: a new client (token refresh, org switch)
     * resolves it again, so it can never outlive its session. Returns null when
     * the lookup fails; failures are not cached, so a later call retries.
     * Pass `refresh = true` where the user expects live data (profile reload).
     */
    suspend fun currentUser(refresh: Boolean = false): JsonApiResourceObject? {
        if (!refresh) cachedUser?.let { return it }
        return userMutex.withLock {
            // Another caller may have resolved it while we waited for the lock.
            if (!refresh) cachedUser?.let { return@withLock it }
            suspendCatching { fetchOne("/users/me") { it } }
                .getOrNull()
                ?.also { cachedUser = it }
        }
    }

    /** The Stud.IP database id of the authenticated user, from [currentUser]. */
    suspend fun currentUserId(): String? = currentUser()?.id

    @Volatile
    private var cachedUser: JsonApiResourceObject? = null
    private val userMutex = Mutex()

    // ----------------------------------------------------------------------
    // Negotiated page size
    // ----------------------------------------------------------------------

    /**
     * How many rows the client asks for per page until the instance refuses.
     * Stud.IP documents 30; the 6.2 reference instance accepted 1 000. A
     * larger page turns a deep folder tree from dozens of serial round-trips
     * into a handful, because every `links.next` has to be read before the
     * following one can be requested.
     *
     * Negotiated once per organisation, not per route: it is the instance that
     * sets the ceiling, so a refusal lowers the size for every service sharing
     * this client. [withNegotiatedPageSize] is the only intended entry point.
     */
    private val negotiatedPageSize = AtomicInteger(PREFERRED_PAGE_SIZE)

    /** The page size to ask for right now. */
    fun pageSize(): Int = negotiatedPageSize.get()

    /**
     * Runs [block] with the negotiated page size and, if the instance refuses
     * it, once more with the lowered one.
     *
     * [cap] is for a route that cannot carry the negotiated size even where the
     * instance accepts it elsewhere – an instance may serve 200 file-refs happily and
     * answers a 200-message mailbox page with a 500. The decision to retry is
     * made on the **capped** size, so a route sitting at its cap does not keep
     * re-running against a size that never changed for it.
     *
     * The retry therefore also covers the case where a *parallel* branch did
     * the lowering, which [demotePageSize] reports as `false` to everyone but
     * the first caller: without that, the loser of the race would give up and
     * its branch would silently yield nothing.
     *
     * A refused page size is no problem to report: only what is left after the
     * retry is.
     */
    suspend fun <T> withNegotiatedPageSize(cap: Int = Int.MAX_VALUE, block: suspend (pageSize: Int) -> T): T =
        holdingProblemNotices {
            val attempted = minOf(pageSize(), cap)
            // Every failure is a candidate, because only demotePageSize() can tell
            // whether this one was about the page size. Cancellation propagates.
            val first = suspendCatching { block(attempted) }
            val failure = first.exceptionOrNull() ?: return@holdingProblemNotices first.getOrThrow()
            demotePageSize(failure)
            val lowered = minOf(pageSize(), cap)
            if (lowered == attempted) throw failure
            block(lowered)
        }

    /**
     * Lowers the page size to the documented default, at most once per client.
     * Returns true only for the caller that actually changed it.
     *
     * A 400 that *names* the delta filter is not a page-size refusal: treating
     * it as one would cost every service its page size on every instance that
     * lacks `filter[updated_since]`. A 400 without a readable body stays
     * attributable here, because lowering the page size is the cheaper of the
     * two guesses and is retried immediately.
     */
    fun demotePageSize(error: Throwable): Boolean {
        val api = error as? JsonApiException ?: return false
        if (api.namesUpdatedSinceFilter()) return false
        val refused = api.httpStatus in PAGE_SIZE_REFUSAL_STATUSES ||
            api.httpStatus in SERVER_ERROR_STATUSES
        if (!refused) return false
        return negotiatedPageSize.compareAndSet(PREFERRED_PAGE_SIZE, DOCUMENTED_PAGE_SIZE)
    }

    /**
     * Fetches a single resource by path.
     */
    suspend fun <T> fetchOne(path: String, decoder: (JsonApiResourceObject) -> T?): T? {
        val response = authedGet("$baseUrl$path") {
            header("Accept", VNDAPI)
        }
        if (!response.status.isSuccess()) {
            throw response.toJsonApiException()
        }
        val envelope = response.document<JsonApiResponse<JsonObject>>()
        val obj = envelope.data?.let { it.toResource(response.status.value) }
        return obj?.let(decoder)
    }

    /**
     * Fetches a **non-JSON:API** endpoint that returns a plain JSON object
     * (e.g. Stud.IP `GET /tree-node/{id}/courseinfo`).
     * Returns the parsed [kotlinx.serialization.json.JsonObject], or null on a
     * non-2xx / parse failure. Uses the same auth + 401-retry as other reads.
     */
    suspend fun getJsonObject(path: String, params: Map<String, String> = emptyMap()): JsonObject? {
        val response = authedGet("$baseUrl$path") {
            header("Accept", "application/json")
            params.forEach { (k, v) -> parameter(k, v) }
        }
        if (response.isRefusal()) return null
        val text = response.body<String>()
        return runCatching { json.parseToJsonElement(text) as? JsonObject }
            .getOrNull()
    }

    /**
     * Like [getJsonObject], sent once and with the status kept: a `429` comes
     * back as it is instead of being retried. For routes whose limit lasts
     * longer than anyone waits in front of a screen.
     */
    suspend fun getJsonObjectOnce(path: String): JsonObjectAnswer {
        val response = authed(retryRateLimit = false) { token ->
            client.get("$baseUrl$path") {
                if (token != null) header("Authorization", "Bearer $token")
                header("Accept", "application/json")
            }
        }
        if (!response.status.isSuccess()) {
            val errorCode = AppConnectErrors.code(response.toJsonApiException())
            return JsonObjectAnswer(response.status.value, body = null, errorCode = errorCode)
        }
        val parsed = runCatching { json.parseToJsonElement(response.body<String>()) as? JsonObject }.getOrNull()
        return JsonObjectAnswer(response.status.value, parsed)
    }

    /**
     * Sends a sparse JSON:API PATCH updating a single resource's attributes
     * (e.g. `messages/{id}` with `{ "is-read": true }`). Returns on 2xx,
     * throws [JsonApiException] otherwise.
     */
    suspend fun patchAttributes(path: String, type: String, id: String, attributes: Map<String, Boolean>) {
        patchAttributeValues(path, type, id, attributes.mapValues { (_, value) -> JsonPrimitive(value) })
    }

    /**
     * Sends a sparse JSON:API PATCH whose attribute values are arbitrary JSON
     * (a chat message's new text, a follow flag). Returns on 2xx, throws
     * [JsonApiException] otherwise.
     */
    suspend fun patchAttributeValues(path: String, type: String, id: String, attributes: Map<String, JsonElement>) {
        val response = sendPatch(path, type, id, attributes)
        if (!response.status.isSuccess()) {
            throw response.toJsonApiException()
        }
        response.rejectForeignPage()
    }

    /**
     * Sends a sparse JSON:API PATCH like [patchAttributeValues] and decodes the
     * updated resource the server answers with. Throws [JsonApiException] on a
     * non-2xx and [UnreadableResponseException] for a portal page. Returns null
     * when Stud.IP accepted the change but its body cannot be read: the write
     * happened, only the confirmation copy is missing.
     */
    suspend fun <T> patchForResource(
        path: String,
        type: String,
        id: String,
        attributes: Map<String, JsonElement>,
        decoder: (JsonApiResourceObject) -> T?,
    ): T? {
        val response = sendPatch(path, type, id, attributes)
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        response.rejectForeignPage()
        return try {
            response.document<JsonApiResponse<JsonObject>>().data
                ?.let { it.toResource(response.status.value) }
                ?.let(decoder)
        } catch (_: UnreadableResponseException) {
            null
        }
    }

    private suspend fun sendPatch(
        path: String,
        type: String,
        id: String,
        attributes: Map<String, JsonElement>,
    ): HttpResponse {
        // Built via the JSON serializer (not string interpolation) so `type`,
        // `id` and attribute keys are correctly escaped regardless of caller.
        val payload = buildJsonObject {
            putJsonObject("data") {
                put("type", type)
                put("id", id)
                putJsonObject("attributes") {
                    attributes.forEach { (key, value) -> put(key, value) }
                }
            }
        }.toString()
        return authed { token ->
            client.patch("$baseUrl$path") {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
                setBody(payload)
            }
        }
    }

    /**
     * Performs an authenticated GET. Injects the current bearer token; on a 401
     * it asks [onUnauthorized] for a freshly-refreshed token and retries exactly
     * once. The caller-supplied [block] configures headers/params (but must not
     * set Authorization – this method owns it).
     */
    private suspend fun authedGet(url: String, block: HttpRequestBuilder.() -> Unit): HttpResponse = authed { token ->
        client.get(url) {
            if (token != null) header("Authorization", "Bearer $token")
            block()
        }
    }

    /**
     * Runs an authenticated request via [send] (which receives the current bearer
     * token to set on the request). On a 401 it asks [onUnauthorized] for a
     * freshly-refreshed token and retries exactly once. A 429 is retried with
     * backoff by [rateLimitRetry] unless [retryRateLimit] is false. Shared by GET
     * and all write methods so writes self-heal after a token revoke, like reads do.
     */
    private suspend fun authed(
        retryRateLimit: Boolean = true,
        send: suspend (token: String?) -> HttpResponse,
    ): HttpResponse {
        val attempt: suspend (String?) -> HttpResponse =
            if (retryRateLimit) { token -> rateLimitRetry.run { send(token) } } else send
        var token = tokenProvider()
        var response = attempt(token)
        if (response.status == HttpStatusCode.Unauthorized && onUnauthorized != null) {
            token = onUnauthorized.invoke()
            if (token != null) response = attempt(token)
        }
        noteServerClock(response)
        return response
    }

    /** [serverClockOffset] as far as an answer has told it; `null` before. */
    @Volatile
    var measuredClockOffset: Long? = null
        private set

    /**
     * How many seconds the server's clock is ahead of the device's (negative
     * when behind), from the latest answer. Compares a time noted on the device
     * with one the server set. Sends a request when nothing was answered yet;
     * zero when the server does not tell its time.
     */
    suspend fun serverClockOffset(): Long {
        if (measuredClockOffset == null) currentUser(refresh = true)
        return measuredClockOffset ?: 0L
    }

    private fun noteServerClock(response: HttpResponse) {
        val date = response.headers[HttpHeaders.Date] ?: return
        val serverTime = runCatching { ZonedDateTime.parse(date, DateTimeFormatter.RFC_1123_DATE_TIME) }.getOrNull()
        if (serverTime != null) measuredClockOffset = serverTime.toEpochSecond() - System.currentTimeMillis() / 1000
    }

    /**
     * Sends a raw JSON:API POST (already-serialised body) to [path]. Returns on
     * 2xx, throws [JsonApiException] otherwise. Used for write operations whose
     * payload is hand-built (e.g. creating a message).
     */
    suspend fun postJson(path: String, payload: String) {
        val response = authed { token ->
            client.post("$baseUrl$path") {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
                setBody(payload)
            }
        }
        if (!response.status.isSuccess()) {
            throw response.toJsonApiException()
        }
        response.rejectForeignPage()
    }

    /**
     * Authenticated POST whose response body is a single JSON:API resource –
     * the created object. Unlike [postForJsonObject] this throws on a non-2xx,
     * because the caller needs to tell a rejection from a lost connection.
     */
    suspend fun <T> postForResource(path: String, payload: String, decoder: (JsonApiResourceObject) -> T?): T? {
        val response = authed { token ->
            client.post("$baseUrl$path") {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
                setBody(payload)
            }
        }
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        val envelope = response.document<JsonApiResponse<JsonObject>>()
        val obj = envelope.data?.let { it.toResource(response.status.value) }
        return obj?.let(decoder)
    }

    /** Authenticated DELETE. Returns on 2xx, throws [JsonApiException] otherwise. */
    suspend fun delete(path: String) {
        val response = authed { token ->
            client.delete("$baseUrl$path") {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
            }
        }
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        response.rejectForeignPage()
    }

    /**
     * Adds or removes members of a to-many relationship, e.g. the participants
     * of a private chat. [method] is `POST` to add and `DELETE` to remove.
     */
    suspend fun writeRelationship(method: String, path: String, type: String, ids: List<String>) {
        val payload = buildJsonObject {
            put(
                "data",
                buildJsonArray {
                    ids.forEach { id ->
                        add(
                            buildJsonObject {
                                put("type", type)
                                put("id", id)
                            },
                        )
                    }
                },
            )
        }.toString()
        val response = authed { token ->
            client.request("$baseUrl$path") {
                this.method = HttpMethod.parse(method)
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
                setBody(payload)
            }
        }
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        response.rejectForeignPage()
    }

    /**
     * Fetches a single resource together with its `included` resources, e.g. a
     * chat channel with the people taking part in it.
     */
    suspend fun fetchOneWithIncluded(
        path: String,
        extraParams: Map<String, String> = emptyMap(),
    ): Pair<JsonApiResourceObject?, List<JsonApiResourceObject>> {
        val response = authedGet("$baseUrl$path") {
            header("Accept", VNDAPI)
            for ((k, v) in extraParams) parameter(k, v)
            contentType(ContentType.parse(VNDAPI))
        }
        if (!response.status.isSuccess()) throw response.toJsonApiException()
        val envelope = response.document<JsonApiResponse<JsonObject>>()
        envelope.errors?.let { throw JsonApiException(response.status.value, it) }
        val primary = envelope.data?.let { it.toResource(response.status.value) }
        return primary to envelope.included.orEmpty()
    }

    /**
     * Fetches **one** page of a list resource together with its `included`
     * resources. [fetchAllWithIncluded] follows `links.next` to the end, which
     * is wrong where the page size is the point – a chat window asks for the
     * newest fifty messages, not for the whole channel.
     */
    suspend fun fetchPageWithIncluded(
        path: String,
        pageSize: Int,
        extraParams: Map<String, String> = emptyMap(),
    ): Pair<List<JsonApiResourceObject>, List<JsonApiResourceObject>> {
        val response = authedGet("$baseUrl$path") {
            header("Accept", VNDAPI)
            parameter("page[limit]", pageSize)
            for ((k, v) in extraParams) parameter(k, v)
            contentType(ContentType.parse(VNDAPI))
        }
        val envelope = response.readListEnvelope()
        val primary = envelope.data.orEmpty().map { it.toResource(response.status.value) }
        return primary to envelope.included.orEmpty()
    }

    /**
     * Fetches **one** page of a list resource with the document's `meta`, for
     * routes that page by `page[offset]` and report `meta.page.total` instead
     * of sending `links.next`. [params] carry the page parameters as well.
     */
    suspend fun fetchListPage(path: String, params: Map<String, String>): ListPage {
        val response = authedGet("$baseUrl$path") {
            header("Accept", VNDAPI)
            for ((k, v) in params) parameter(k, v)
            contentType(ContentType.parse(VNDAPI))
        }
        val envelope = response.readListEnvelope()
        return ListPage(envelope.data.orEmpty().map { it.toResource(response.status.value) }, envelope.meta)
    }

    /**
     * Authenticated POST that returns the parsed JSON object on 2xx, or `null`
     * on any non-2xx (incl. 404 = endpoint/capability absent) or parse failure.
     * Fail-soft by design so optional/capability-gated endpoints degrade
     * gracefully instead of throwing.
     */
    suspend fun postForJsonObject(path: String, payload: String): JsonObject? {
        val response = authed { token ->
            client.post("$baseUrl$path") {
                header("Accept", "application/json")
                if (token != null) header("Authorization", "Bearer $token")
                contentType(ContentType.parse(VNDAPI))
                setBody(payload)
            }
        }
        if (response.isRefusal()) return null
        return suspendCatching {
            json.parseToJsonElement(response.body<String>()) as? JsonObject
        }.getOrNull()
    }

    /**
     * Uploads a file to [path] as multipart/form-data (the `file` part). Returns
     * true on 2xx. Used for course/folder file uploads.
     *
     * The content is streamed from [openStream] rather than buffered, so a large
     * document never has to fit in memory. [openStream] is invoked once per
     * attempt – the authentication retry needs an unread stream – and [size], when
     * the source knows it, sets the part's content length.
     */
    suspend fun uploadMultipart(
        path: String,
        fileName: String,
        mimeType: String,
        size: Long?,
        openStream: () -> InputStream,
    ): Boolean {
        // Strip path components + quote/CR/LF/control chars to avoid path traversal
        // and Content-Disposition header injection.
        val safeName = File(fileName).name
            .replace(Regex("[\\\\/\\u0000-\\u001F\"]"), "_")
            .ifBlank { "upload" }
        val response = authed { token ->
            client.post("$baseUrl$path") {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append(
                                "file",
                                ChannelProvider(size) { openStream().toByteReadChannel() },
                                Headers.build {
                                    append(HttpHeaders.ContentType, mimeType)
                                    append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                                },
                            )
                        },
                    ),
                )
            }
        }
        return !response.isRefusal() && !response.isForeignPage()
    }

    // ----------------------------------------------------------------------
    // Bounded documents (conditional, size-limited, redirect-aware)
    // ----------------------------------------------------------------------

    /**
     * Reads one JSON:API document from [path] (relative to [baseUrl]) with at
     * most [maxBytes] of body, streamed so a larger answer is never held in
     * memory. With [ifNoneMatch] the request is conditional and a `304`
     * yields [BoundedDocument.NotModified].
     *
     * Throws [JsonApiException] for a non-2xx (after the one token refresh on
     * `401` and the `429` backoff), [ResponseTooLargeException] above the
     * limit, [RedirectedResponseException] when the answer came from another
     * address than asked (a login page), [UnreadableResponseException] for a
     * body that is not a JSON:API document and [java.io.IOException] for the
     * transport.
     */
    suspend fun fetchBoundedDocument(
        path: String,
        params: Map<String, String> = emptyMap(),
        ifNoneMatch: String? = null,
        maxBytes: Long,
    ): BoundedDocument = boundedGet("$baseUrl$path", params, ifNoneMatch, maxBytes)

    /**
     * Follows a `links.next` of a bounded document. Null when the link leaves
     * the instance's origin: the request would carry the token.
     */
    suspend fun fetchBoundedNext(link: String, maxBytes: Long): BoundedDocument? {
        val url = resolveLink(link) ?: return null
        return boundedGet(url, emptyMap(), null, maxBytes)
    }

    private suspend fun boundedGet(
        url: String,
        params: Map<String, String>,
        ifNoneMatch: String?,
        maxBytes: Long,
    ): BoundedDocument {
        var token = tokenProvider()
        var refreshed = false
        var retry = 0
        while (true) {
            val outcome = client.prepareGet(url) {
                header("Accept", VNDAPI)
                if (token != null) header("Authorization", "Bearer $token")
                if (ifNoneMatch != null) header(HttpHeaders.IfNoneMatch, ifNoneMatch)
                for ((k, v) in params) parameter(k, v)
            }.execute { response -> boundedOutcome(response, url, ifNoneMatch != null, maxBytes) }
            when (outcome) {
                is BoundedOutcome.Done -> return outcome.document
                BoundedOutcome.Unauthorized -> {
                    token = renewedToken(refreshed)
                    refreshed = true
                }
                is BoundedOutcome.RateLimited -> awaitRateLimit(retry++, outcome.retryAfter)
            }
        }
    }

    /** The token after the one refresh a `401` earns; a second `401` is final. */
    private suspend fun renewedToken(alreadyRefreshed: Boolean): String =
        onUnauthorized?.takeIf { !alreadyRefreshed }?.invoke()
            ?: throw JsonApiException(HttpStatusCode.Unauthorized.value, emptyList())

    private suspend fun awaitRateLimit(retry: Int, retryAfter: String?) {
        if (!rateLimitRetry.awaitRetry(retry, retryAfter)) {
            throw JsonApiException(HttpStatusCode.TooManyRequests.value, emptyList())
        }
    }

    private suspend fun boundedOutcome(
        response: HttpResponse,
        url: String,
        conditional: Boolean,
        maxBytes: Long,
    ): BoundedOutcome = when (response.status) {
        HttpStatusCode.Unauthorized -> BoundedOutcome.Unauthorized
        HttpStatusCode.TooManyRequests -> BoundedOutcome.RateLimited(response.headers[HttpHeaders.RetryAfter])
        else -> BoundedOutcome.Done(boundedBody(response, url, conditional, maxBytes))
    }

    private suspend fun boundedBody(
        response: HttpResponse,
        url: String,
        conditional: Boolean,
        maxBytes: Long,
    ): BoundedDocument {
        val status = response.status
        if (!isSameAddress(response, url)) throw RedirectedResponseException(status.value)
        if (status == HttpStatusCode.NotModified && conditional) return BoundedDocument.NotModified
        val element = readBounded(response, maxBytes)
        if (!status.isSuccess()) throw boundedError(status.value, element).also { announce(it, response) }
        return boundedDocument(response, element)
    }

    /** The body as JSON (null when it is none), refusing more than [maxBytes]. */
    private suspend fun readBounded(response: HttpResponse, maxBytes: Long): JsonElement? {
        val length = response.headers[HttpHeaders.ContentLength]?.toLongOrNull()
        val tooLarge = length != null && length > maxBytes
        val bytes = if (tooLarge) null else response.bodyAsChannel().readRemaining(maxBytes + 1).readByteArray()
        if (bytes == null || bytes.size > maxBytes) throw ResponseTooLargeException(response.status.value)
        return runCatching { json.parseToJsonElement(bytes.decodeToString()) }.getOrNull()
    }

    private fun boundedDocument(response: HttpResponse, element: JsonElement?): BoundedDocument {
        val status = response.status.value
        val document = (element as? JsonObject)?.takeUnless { response.isForeignPage() }
            ?: throw UnreadableResponseException(status)
        if (document["errors"] is JsonArray) throw boundedError(status, document)
        return BoundedDocument.Body(document, response.headers[HttpHeaders.ETag])
    }

    private fun boundedError(status: Int, element: JsonElement?): JsonApiException {
        val errors = runCatching {
            json.decodeFromJsonElement<List<JsonApiErrorObject>>((element as JsonObject)["errors"]!!)
        }.getOrNull()
        return JsonApiException(status, errors ?: emptyList())
    }

    /** False when the answer came from another address than [url] – a followed redirect. */
    private fun isSameAddress(response: HttpResponse, url: String): Boolean {
        val asked = runCatching { URI(url) }.getOrNull() ?: return false
        val answered = response.call.request.url
        return answered.host.equals(asked.host, ignoreCase = true) &&
            answered.encodedPath == asked.rawPath
    }

    private sealed interface BoundedOutcome {
        data class Done(val document: BoundedDocument) : BoundedOutcome

        data object Unauthorized : BoundedOutcome

        data class RateLimited(val retryAfter: String?) : BoundedOutcome
    }

    /**
     * Reads a list envelope, throwing [JsonApiException] for a non-success status
     * or an `errors` member. The status is checked first so a non-JSON error body
     * (nginx 502 HTML, empty 500) surfaces as a typed exception instead of an
     * opaque kotlinx.serialization crash.
     */
    private suspend fun HttpResponse.readListEnvelope(): JsonApiResponse<JsonArray> {
        if (!status.isSuccess()) throw toJsonApiException()
        val envelope = document<JsonApiResponse<JsonArray>>()
        envelope.errors?.let { throw JsonApiException(status.value, it) }
        return envelope
    }

    /**
     * Decodes the body of a 2xx answer. A body that is not the document it
     * should be – empty, cut off mid-transfer, a captive portal's login page –
     * surfaces as [UnreadableResponseException] instead of Ktor's own
     * converter exceptions: those are neither [JsonApiException] nor
     * [java.io.IOException], so they would escape the catches of the sync services
     * and crash the screen that started the sync.
     */
    private suspend inline fun <reified T> HttpResponse.document(): T = try {
        body<T>()
    } catch (e: ContentConvertException) {
        throw UnreadableResponseException(status.value, e)
    } catch (e: NoTransformationFoundException) {
        throw UnreadableResponseException(status.value, e)
    } catch (e: SerializationException) {
        throw UnreadableResponseException(status.value, e)
    }

    /** One resource of a decoded document; a malformed one makes the whole answer unreadable. */
    private fun JsonElement.toResource(status: Int): JsonApiResourceObject = try {
        json.decodeFromJsonElement<JsonApiResourceObject>(this)
    } catch (e: SerializationException) {
        throw UnreadableResponseException(status, e)
    }

    /**
     * True for a 2xx HTML page. Stud.IP answers JSON:API routes with JSON or no
     * body at all, so an HTML page comes from something in between – typically
     * a captive portal that answers every request with its login form.
     */
    private fun HttpResponse.isForeignPage(): Boolean =
        contentType()?.match(ContentType.Text.Html) == true

    /**
     * For writes that ignore the body: a portal page is not a confirmation. Taken
     * for one, a sent message or a left chat was reported done although the
     * request never reached Stud.IP.
     */
    private fun HttpResponse.rejectForeignPage() {
        if (isForeignPage()) throw UnreadableResponseException(status.value)
    }

    /**
     * Builds a typed [JsonApiException] from a non-success response. Tries to
     * parse a JSON:API error envelope; falls back to a bare status exception
     * if the body is not parseable (e.g. an nginx HTML error page).
     */
    private suspend fun HttpResponse.toJsonApiException(): JsonApiException {
        // Parsed from the text: the plain-JSON routes send error documents too,
        // whatever content type the answer carries.
        val errors = suspendCatching {
            json.decodeFromString<JsonApiResponse<JsonArray>>(bodyAsText()).errors
        }.getOrNull()
        val exception = JsonApiException(
            httpStatus = status.value,
            errors = errors ?: listOf(
                JsonApiErrorObject(status = status.value.toString(), title = status.description),
            ),
        )
        announce(exception, this)
        return exception
    }

    /** True for a non-2xx answer, evaluated like one that throws; for callers that degrade instead. */
    private suspend fun HttpResponse.isRefusal(): Boolean {
        if (status.isSuccess()) return false
        toJsonApiException()
        return true
    }

    /**
     * Every non-2xx answer passes here once. Tells the app when the plugin
     * refused the person's app access outright, and surfaces a failed call the
     * app would otherwise swallow, so the person gets a note they can report
     * instead of a silent nothing. Correct rejections and the route fallback
     * are excluded by [AppConnectErrors.reportableProblem]; the request still
     * fails as the caller maps it.
     */
    private suspend fun announce(error: JsonApiException, response: HttpResponse) {
        val stamp = response.call.request.attributes.getOrNull(SESSION_STAMP) ?: sessionStamp()
        AppConnectErrors.accessRefusal(error.httpStatus, AppConnectErrors.code(error))
            ?.let { onAccessRefused?.invoke(it, stamp) }
        val report = onProblem ?: return
        AppConnectErrors.reportableProblem(error)?.let { problem -> reportProblem { report(problem, stamp) } }
    }
}
