// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.connect.SiteIds
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.data.persistence.dao.OrganizationDao
import de.studapp2.open.data.persistence.entity.OrganizationEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/**
 * The sites the user confirmed, each stored as the snapshot of its last valid
 * discovery answer (Room table `organization`, id = host). Nothing about a site
 * is compiled into the app.
 *
 * [refreshOrganizations] asks each stored site's discovery again, with its
 * entity tag. Only a valid answer from the same site replaces the snapshot; an
 * outage, a switched-off plugin or an invalid answer keeps the last one, and
 * the site's endpoints can never move to another host (same-origin rule of the
 * discovery).
 *
 * @param appVersion Written into each snapshot. An app version may read more of
 *   the discovery than the one before it, which a `304` would hide: the
 *   snapshot of another version is asked for once without its entity tag.
 */
class RoomOrganizationRepository(
    private val dao: OrganizationDao,
    private val discovery: InstanceDiscovery,
    private val appVersion: String,
    private val now: () -> Long = System::currentTimeMillis,
) : OrganizationRepository {

    override fun getOrganizations(): Flow<List<Organization>> =
        dao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun refreshOrganizations() {
        for (row in dao.getAll()) {
            val request = SiteIds.toRequest(row.id) ?: continue
            val outcome = discovery.discover(request, row.etag.takeIf { row.isFromThisVersion() })
            if (outcome is DiscoveryOutcome.Found && outcome.organization.id == row.id) {
                dao.update(entityOf(outcome.organization, outcome.etag))
            }
        }
    }

    override suspend fun getOrganizationById(id: String): Organization? = dao.get(id)?.toDomain()

    override suspend fun save(organization: Organization, etag: String?) = dao.upsert(entityOf(organization, etag))

    private fun entityOf(organization: Organization, etag: String?) = OrganizationEntity(
        id = organization.id,
        snapshot = snapshotOf(organization),
        etag = etag,
        fetchedAt = now(),
    )

    override suspend fun delete(id: String) = dao.delete(id)

    private fun snapshotOf(organization: Organization): String {
        val fields = json.encodeToJsonElement(Organization.serializer(), organization).jsonObject
        return JsonObject(fields + (KEY_APP_VERSION to JsonPrimitive(appVersion))).toString()
    }

    /** False as well for a snapshot without a version, as earlier app versions wrote it. */
    private fun OrganizationEntity.isFromThisVersion(): Boolean {
        val fields = runCatching { json.parseToJsonElement(snapshot) as? JsonObject }.getOrNull()
        return (fields?.get(KEY_APP_VERSION) as? JsonPrimitive)?.contentOrNull == appVersion
    }

    /** A snapshot an older or newer app version cannot read counts as absent. */
    private fun OrganizationEntity.toDomain(): Organization? = try {
        json.decodeFromString(Organization.serializer(), snapshot).takeIf { it.id == id }
    } catch (_: IllegalArgumentException) {
        // SerializationException included.
        null
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }

        /** Beside the fields of [Organization], which ignores it on reading. */
        const val KEY_APP_VERSION = "snapshotAppVersion"
    }
}
