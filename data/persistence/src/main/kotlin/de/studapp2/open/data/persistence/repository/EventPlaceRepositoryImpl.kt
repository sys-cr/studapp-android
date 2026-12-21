// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.repository.EventPlaceRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.EventPlacesClient

/**
 * Asks the site's places route for one course date – only when the stored
 * discovery snapshot names the route – and keeps nothing. Every failure
 * leaves the free-text room.
 */
class EventPlaceRepositoryImpl(
    private val client: EventPlacesClient,
    private val organizations: OrganizationRepository,
    private val orgId: String,
) : EventPlaceRepository {

    override suspend fun places(eventId: String): List<EventPlace> = suspendCatching {
        val route = organizations.getOrganizationById(orgId)?.eventPlacesRoute ?: return@suspendCatching emptyList()
        client.places(route, listOf(eventId))[eventId].orEmpty()
    }.getOrDefault(emptyList())
}
