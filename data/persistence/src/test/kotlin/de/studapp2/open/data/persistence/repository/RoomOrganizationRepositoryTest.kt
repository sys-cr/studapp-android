// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import androidx.room.Room
import de.studapp2.open.core.connect.ConnectRequest
import de.studapp2.open.core.connect.DiscoveryOutcome
import de.studapp2.open.core.connect.DiscoveryOutcome.NotModified
import de.studapp2.open.core.connect.InstanceDiscovery
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.OrganizationDisclaimer
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.entity.OrganizationEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The site table on a real SQLite: snapshots, entity tags and the refresh rules. */
@RunWith(RobolectricTestRunner::class)
class RoomOrganizationRepositoryTest {

    private lateinit var db: AppDatabase
    private val asked = mutableListOf<Pair<ConnectRequest, String?>>()
    private var answer: DiscoveryOutcome = NotModified
    private var answerFor: ((etag: String?) -> DiscoveryOutcome)? = null

    private var whileAsked: suspend () -> Unit = {}

    private val discovery = object : InstanceDiscovery {
        override suspend fun discover(request: ConnectRequest, knownEtag: String?): DiscoveryOutcome {
            asked += request to knownEtag
            whileAsked()
            return answerFor?.invoke(knownEtag) ?: answer
        }
    }

    private lateinit var repository: RoomOrganizationRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = repository(appVersion = "15")
    }

    private fun repository(appVersion: String) =
        RoomOrganizationRepository(db.organizationDao(), discovery, appVersion, now = { NOW })

    @After
    fun tearDown() = db.close()

    @Test
    fun savedSiteRoundTripsWithItsEntityTag() = runBlocking {
        repository.save(site("studip.example.org"), "\"e1\"")

        assertEquals(site("studip.example.org"), repository.getOrganizationById("studip.example.org"))
        assertEquals(listOf(site("studip.example.org")), repository.getOrganizations().first())
        val row = db.organizationDao().get("studip.example.org")
        assertEquals("\"e1\"", row?.etag)
        assertEquals(NOW, row?.fetchedAt)
    }

    @Test
    fun refreshAsksWithTheEntityTagAndKeepsTheSnapshotUnlessANewValidOneArrives() = runBlocking {
        repository.save(site("localhost:8032", name = "Old"), "\"e1\"")

        answer = DiscoveryOutcome.NotModified
        repository.refreshOrganizations()
        assertEquals(ConnectRequest("localhost", 8032) to "\"e1\"", asked.single())
        assertEquals("Old", repository.getOrganizationById("localhost:8032")?.displayName)

        val failures = listOf(DiscoveryOutcome.Unreachable, DiscoveryOutcome.NotEnabled, DiscoveryOutcome.Invalid("x"))
        for (failure in failures) {
            answer = failure
            repository.refreshOrganizations()
            assertEquals("Old", repository.getOrganizationById("localhost:8032")?.displayName)
        }

        // An answer for another site never replaces this one.
        answer = DiscoveryOutcome.Found(site("other.example.org"), "\"x\"")
        repository.refreshOrganizations()
        assertNull(repository.getOrganizationById("other.example.org"))

        answer = DiscoveryOutcome.Found(site("localhost:8032", name = "New"), "\"e2\"")
        repository.refreshOrganizations()
        assertEquals("New", repository.getOrganizationById("localhost:8032")?.displayName)
        assertEquals("\"e2\"", db.organizationDao().get("localhost:8032")?.etag)
    }

    @Test
    fun anAnswerAfterTheSignOutStoresNothing() = runBlocking {
        repository.save(site("studip.example.org"), "\"e1\"")
        answer = DiscoveryOutcome.Found(site("studip.example.org", name = "New"), "\"e2\"")
        whileAsked = { db.organizationDao().delete("studip.example.org") }

        repository.refreshOrganizations()

        assertNull(repository.getOrganizationById("studip.example.org"))
    }

    @Test
    fun anUnmarkedSnapshotIsAskedForOnceWithoutItsEntityTag() = runBlocking {
        val id = "studip.example.org"
        // Without a version, holding the entity tag of an answer whose notice it lacks.
        val old = Json.encodeToString(Organization.serializer(), site(id))
        db.organizationDao().upsert(OrganizationEntity(id, old, "\"e1\"", 0))
        val withNotice = site(id).copy(disclaimer = OrganizationDisclaimer("Hinweis", "Notice", "v1"))
        // The server would answer 304 to the stored tag; without it the answer comes in full.
        answerFor = { etag -> if (etag == "\"e1\"") NotModified else DiscoveryOutcome.Found(withNotice, "\"e1\"") }
        repository.refreshOrganizations()
        assertEquals(withNotice, repository.getOrganizationById(id))

        repository.refreshOrganizations()
        assertEquals(listOf(null, "\"e1\""), asked.map { it.second })
    }

    @Test
    fun aSnapshotOfAnotherAppVersionIsAskedForWithoutItsEntityTagUntilItIsAnswered() = runBlocking {
        repository.save(site("studip.example.org"), "\"e1\"")
        val updated = repository(appVersion = "16")

        answer = DiscoveryOutcome.Unreachable
        updated.refreshOrganizations()
        answer = DiscoveryOutcome.Found(site("studip.example.org", name = "New"), "\"e2\"")
        updated.refreshOrganizations()
        answer = NotModified
        updated.refreshOrganizations()

        assertEquals(listOf(null, null, "\"e2\""), asked.map { it.second })
        assertEquals("New", updated.getOrganizationById("studip.example.org")?.displayName)
    }

    @Test
    fun unreadableSnapshotCountsAsAbsentAndDeleteForgets() = runBlocking {
        db.organizationDao().upsert(OrganizationEntity("broken.example.org", "{not json", null, 0))
        assertNull(repository.getOrganizationById("broken.example.org"))
        assertEquals(emptyList<Organization>(), repository.getOrganizations().first())

        repository.save(site("studip.example.org"), null)
        repository.delete("studip.example.org")
        assertNull(repository.getOrganizationById("studip.example.org"))
    }

    private fun site(id: String, name: String = "Universität Musterstadt") = Organization(
        id = id,
        displayName = name,
        shortTitle = name,
        host = id.substringBefore(':'),
        jsonApiBaseUrl = "https://$id/jsonapi.php/v1",
        oauth2AuthorizeUrl = "https://$id/dispatch.php/api/oauth2/authorize",
        oauth2TokenUrl = "https://$id/jsonapi.php/v1/app-connect/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = "https://$id/",
        features = setOf("courses"),
        pairingAvailable = true,
    )

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
