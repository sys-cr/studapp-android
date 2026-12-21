// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.IcalKeyAnswer
import de.studapp2.open.core.repository.IcalKeyRepository
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.core.util.suspendCatching
import de.studapp2.open.data.jsonapi.IcalKeyClient

/**
 * Asks the site's calendar-key route – only when the stored discovery snapshot
 * names it – and keeps nothing: the key is persisted by the screen that asked
 * for it, next to the one the person may have typed in by hand.
 */
class IcalKeyRepositoryImpl(
    private val client: IcalKeyClient,
    private val organizations: OrganizationRepository,
    private val orgId: String,
) : IcalKeyRepository {

    override suspend fun isAvailable(): Boolean = route() != null

    override suspend fun subscription(): IcalKeyAnswer = suspendCatching {
        client.subscription(route() ?: return@suspendCatching IcalKeyAnswer.Unavailable)
    }.getOrDefault(IcalKeyAnswer.Unavailable)

    override suspend fun reset(): Boolean = suspendCatching {
        client.reset(route() ?: return@suspendCatching false)
    }.getOrDefault(false)

    private suspend fun route(): String? =
        suspendCatching { organizations.getOrganizationById(orgId)?.icalKeyRoute }.getOrNull()
}
