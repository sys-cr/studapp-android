// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/** The languages the app ships resources for (`values/` = German, `values-en/`). */
object AppLanguage {
    /** Language tags the app can switch to. */
    val SHIPPED: Set<String> = setOf("de", "en")

    /**
     * The shipped app language for a Stud.IP locale such as `de_DE`, `en_GB`
     * or `en-US`: the part before the first `_` or `-`, lower-cased. `null`
     * for a blank value or a language the app does not ship.
     */
    fun fromStudIpLocale(locale: String?): String? {
        val base = locale?.trim()?.split('_', '-')?.firstOrNull()?.lowercase() ?: return null
        return base.takeIf { it in SHIPPED }
    }
}
