// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth

import android.net.Uri
import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URLEncoder

/** Status and body of a token endpoint's answer, and the server's time (epoch millis) if it told it. */
internal data class TokenAnswer(val status: Int, val body: String, val serverTimeMs: Long? = null) {
    val isSuccess: Boolean get() = status in 200..299
}

/**
 * Sends the form posts of the OAuth requests (token grants, revocation) to the
 * endpoints a site's discovery names. Same transport rules for all of them:
 * [TlsConnectionBuilder] (HTTPS only, TLS floor, no redirects), so a request
 * never leaves the site. [appVersion] goes along as `X-App-Version`, as on the
 * JSON:API requests; blank leaves it off.
 */
internal class TokenEndpoint(
    private val appVersion: String = "",
    private val open: (url: String) -> HttpURLConnection = { TlsConnectionBuilder.openConnection(Uri.parse(it)) },
) {
    /** Posts [form]; an [java.io.IOException] means there was no answer. Blocking. */
    fun post(url: String, form: String): TokenAnswer {
        val connection = open(url)
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            connection.setRequestProperty("Accept", "application/json")
            if (appVersion.isNotBlank()) connection.setRequestProperty("X-App-Version", appVersion)
            connection.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val body = stream?.use { input ->
                // A few KiB at most; anything beyond the limit is no token answer.
                input.readNBytes(MAX_BODY_BYTES).toString(Charsets.UTF_8)
            }.orEmpty()
            return TokenAnswer(status, body, connection.date.takeIf { it > 0 })
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val MAX_BODY_BYTES = 256 * 1024
    }
}

/** `key=value` pairs as an `application/x-www-form-urlencoded` body. */
internal fun formBody(fields: Iterable<Pair<String, String>>): String =
    fields.joinToString("&") { (key, value) -> "$key=${URLEncoder.encode(value, "UTF-8")}" }

/** The JSON document of a token endpoint's answer (RFC 6749 §§ 5.1, 5.2). */
internal class TokenDocument private constructor(private val json: JsonObject?) {

    /** A string member; `null` when it is absent, empty or of another type. */
    fun text(key: String): String? =
        (json?.get(key) as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotEmpty() }

    /** When the access token runs out, from `expires_in`. */
    fun expiresAtMs(nowMs: Long): Long? =
        (json?.get("expires_in") as? JsonPrimitive)?.longOrNull?.let { nowMs + it * MILLIS_PER_SECOND }

    /**
     * The plugin's reason when the refusal is about the person's app access or
     * the app check; unknown values count as none.
     */
    val accessRefusal: AccessRefusal?
        get() = AccessRefusal.fromCode(text("app_connect_code")) ?: AccessRefusal.fromTokenError(text("error"))

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L
        private val parser = Json { ignoreUnknownKeys = true }

        /** Reads [body]; anything that is not a JSON object has no members. */
        fun parse(body: String): TokenDocument =
            TokenDocument(runCatching { parser.parseToJsonElement(body) as? JsonObject }.getOrNull())
    }
}
