// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Whether the course catalogue (search and browse tree) is offered.
 * `courseCatalogue` is a plain flag in the app-connect discovery. The catalogue
 * reads the core JSON:API only, so it stays on unless the site switches it off
 * explicitly: a site whose discovery names no `courseCatalogue` – an older
 * plugin, or a record without discovery data – keeps it.
 */
object CourseCatalogueCapability {
    /** Feature id in the app-connect discovery. */
    const val FEATURE_KEY = "courseCatalogue"

    /** `false` only when the discovery announced the feature as `false`; `true` for an unknown site. */
    fun isAvailable(organization: Organization?): Boolean = organization?.isSwitchedOff(FEATURE_KEY) != true
}
