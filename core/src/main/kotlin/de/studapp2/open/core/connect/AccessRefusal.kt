// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.connect

/**
 * Why a site's app-connect plugin refuses the person's app access altogether.
 * The plugin names it with the same [code] on a JSON:API answer
 * (`errors[0].code`) and on a refusal of its token endpoint
 * (`app_connect_code`). Stud.IP in the browser stays usable either way.
 */
enum class AccessRefusal(val code: String) {
    /** root blocked the person for the app. */
    BLOCKED("app-connect-access-blocked"),

    /** The operator keeps accounts with the admin or root role out of the app. */
    PRIVILEGED("app-connect-access-privileged"),

    /**
     * The site requires the app check and the request carried no proof: the
     * app is too old, or the device could not attest. Named only by the token
     * endpoint, as the OAuth `error`.
     */
    ATTESTATION_REQUIRED("app_connect_attestation_required"),

    /** The proof of the app or the device did not hold: not the store app, or a key the site refuses. */
    ATTESTATION_INVALID("app_connect_attestation_invalid"),
    ;

    companion object {
        private val APP_ACCESS = setOf(BLOCKED, PRIVILEGED)
        private val ATTESTATION = setOf(ATTESTATION_REQUIRED, ATTESTATION_INVALID)

        /** The refusal behind the plugin code [code] (`app_connect_code`, `errors[0].code`), `null` for any other. */
        fun fromCode(code: String?): AccessRefusal? = APP_ACCESS.firstOrNull { it.code == code }

        /** The refused app check behind the OAuth `error` of a token answer, `null` for any other. */
        fun fromTokenError(error: String?): AccessRefusal? = ATTESTATION.firstOrNull { it.code == error }
    }
}

/** Connecting failed because the site refuses the person's app access; trying again does not help. */
class AccessRefusedException(val refusal: AccessRefusal) : Exception("App access refused: $refusal")
