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
    ;

    companion object {
        /** The refusal behind [code], `null` for any other value or none. */
        fun fromCode(code: String?): AccessRefusal? = entries.firstOrNull { it.code == code }
    }
}

/** Connecting failed because the site refuses the person's app access; trying again does not help. */
class AccessRefusedException(val refusal: AccessRefusal) : Exception("App access refused: $refusal")
