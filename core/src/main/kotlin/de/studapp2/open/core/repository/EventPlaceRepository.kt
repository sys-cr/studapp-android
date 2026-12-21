// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.repository

import de.studapp2.open.core.domain.EventPlace

/**
 * The places of course dates, asked live and never stored. Empty when the
 * site does not offer them, the date has none or the request fails.
 */
fun interface EventPlaceRepository {
    /** The rooms of the course date [eventId]. */
    suspend fun places(eventId: String): List<EventPlace>
}
