// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Reads the `errors[0].code` of an app-connect answer. The plugin names every
 * refusal with a fixed code (`app-connect-…`); a route that a site switched
 * off after the app cached its discovery answers `404` with one of
 * [SWITCHED_OFF], and a site without the plugin answers the core's `404`
 * without such a code. Both mean: take the core way, not an error.
 */
object AppConnectErrors {
    const val DISABLED = "app-connect-disabled"
    const val FEATURE_OFF = "app-connect-feature-off"
    const val ICAL_KEY_DISABLED = "app-connect-ical-key-disabled"
    const val WRONG_CLIENT = "app-connect-wrong-client"

    /** `403` at the device registration: the site wants the app check and the code exchange carried no proof. */
    const val ATTESTATION_REQUIRED = "app-connect-attestation-required"

    /** `409`: the sign-in is bound to a device already, which is what the app wanted. */
    const val ALREADY_REGISTERED = "app-connect-already-registered"

    private const val PREFIX = "app-connect-"
    private const val HTTP_NOT_FOUND = 404
    private const val HTTP_FORBIDDEN = 403
    private const val REFERENCE_PATTERN = "[0-9a-fA-F]{10}"

    /** Codes that say the app connection or the feature is switched off. */
    val SWITCHED_OFF = setOf(DISABLED, FEATURE_OFF, ICAL_KEY_DISABLED)

    /**
     * The `code` values the contract counts as a correct rejection rather than
     * a real problem (its `refused` category). Such an answer is expected and
     * already handled, so it is never surfaced as a reportable problem.
     */
    val POLICY_REJECTIONS = setOf(
        FEATURE_OFF, DISABLED, AccessRefusal.BLOCKED.code, AccessRefusal.PRIVILEGED.code, WRONG_CLIENT,
        ATTESTATION_REQUIRED, ICAL_KEY_DISABLED,
        "app-connect-sign-in-required", "app-connect-web-login-disabled",
        "app-connect-no-logo", "app-connect-too-many-requests", "app-connect-token-required",
    )

    private val referenceRegex = Regex(REFERENCE_PATTERN)

    /** A plugin code as it may be shown: the prefix and a short lower-case name. */
    private val shownCodeRegex = Regex("^$PREFIX[a-z0-9-]{1,60}$")

    /** Maintenance, an overloaded server or a proxy, unless the plugin itself answered. */
    private val OUTAGE_STATUSES = 502..504

    /** The first error's code of a JSON:API error document, or `null`. */
    fun code(body: JsonObject?): String? {
        val first = (body?.get("errors") as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        return (first["code"] as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }
    }

    /** The first error's code of a refused request, or `null`. */
    fun code(error: JsonApiException): String? = error.errors.firstOrNull()?.code?.takeIf { it.isNotBlank() }

    /** Whether [code] says the app connection or the feature is switched off. */
    fun isSwitchedOff(code: String?): Boolean = code in SWITCHED_OFF

    /**
     * Whether an answer with [status] and [code] means the route is not there
     * for the app: a switched-off code, or a `404` that is not the plugin's
     * own (the plugin is gone). Any other app-connect code is a real error.
     */
    fun isRouteGone(status: Int, code: String?): Boolean =
        isSwitchedOff(code) || (status == HTTP_NOT_FOUND && (code == null || !code.startsWith(PREFIX)))

    /**
     * The access refusal behind a `403` with the block or privileged code,
     * `null` for any other answer. Lets the app end the session and tell the
     * person instead of showing a bare connection error. The web stays usable.
     */
    fun accessRefusal(status: Int, code: String?): AccessRefusal? =
        if (status == HTTP_FORBIDDEN) AccessRefusal.fromCode(code) else null

    /**
     * The error reference from `errors[0].id`: the plugin writes a 10-char hex
     * token there for an error of its own category. Anything else (a resource
     * id, a differently shaped id, or none) is not a reference and is dropped,
     * so the app only ever shows the operator a token it can find in the log.
     */
    fun reference(error: JsonApiException): String? =
        error.errors.firstOrNull()?.id?.takeIf { referenceRegex.matches(it) }

    /**
     * The reportable problem behind a failed request, or `null` when the answer
     * is expected and already handled elsewhere. Mirrors the plugin contract's
     * `error` category: any `5xx`, or a plugin `4xx` whose code is not a correct
     * rejection (the app sent something wrong). A `401` (token refresh), a `429`
     * (rate limit), the `403` app-access refusals (handled with a teardown), a
     * switched-off / missing route (core fallback), an already registered
     * device, an outage (`502`–`504` without a plugin code) and a bare core
     * `4xx` (`unclear`, judged only by the route) are excluded, so the app does
     * not nag the person over an answer it already knows how to take. Only a
     * plugin code is carried along; anything else in that field stays out.
     */
    fun reportableProblem(error: JsonApiException): JsonApiServerProblem? {
        val status = error.httpStatus
        val code = code(error)
        if (isHandledElsewhere(status, code)) return null
        val serverError = status in 500..599
        if (!serverError && !isPluginAppError(code)) return null
        val shownCode = code?.takeIf { shownCodeRegex.matches(it) }
        return JsonApiServerProblem(status = status, code = shownCode, reference = reference(error))
    }

    /** The answers the app already knows how to take, so they are never a problem. */
    private fun isHandledElsewhere(status: Int, code: String?): Boolean = when {
        status < 400 || status >= 600 -> true
        status == 401 || status == 429 -> true
        accessRefusal(status, code) != null || code == ALREADY_REGISTERED -> true
        status in OUTAGE_STATUSES -> !isPluginCode(code)
        else -> isRouteGone(status, code)
    }

    /** A plugin `4xx` that is not a correct rejection: the app sent something wrong. */
    private fun isPluginAppError(code: String?): Boolean = isPluginCode(code) && code !in POLICY_REJECTIONS

    private fun isPluginCode(code: String?): Boolean = code != null && code.startsWith(PREFIX)
}
