// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import androidx.room.Room
import de.studapp2.open.data.jsonapi.JsonApiClient
import de.studapp2.open.data.persistence.AppDatabase
import de.studapp2.open.data.persistence.clearAllTablesOffMain
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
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

/** The stored profile on a real SQLite: written by a successful read, kept by a failed one, separate per site. */
@RunWith(RobolectricTestRunner::class)
class StoredUserProfileTest {

    private lateinit var db: AppDatabase
    private var online = true

    private val usersMe = """
        {"data":{"type":"users","id":"deadbeef","attributes":{
            "username":"dev_student","formatted-name":"Dev Student","family-name":"Student",
            "given-name":"Dev","permission":"dozent","email":"dev_student@example.org"}}}
    """.trimIndent()

    private val client: JsonApiClient by lazy {
        val engine = MockEngine {
            if (online) {
                respond(usersMe, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/vnd.api+json"))
            } else {
                respondError(HttpStatusCode.ServiceUnavailable)
            }
        }
        val http = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
        }
        JsonApiClient("https://x.local", tokenProvider = { "t" }, httpClient = http)
    }

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun aSuccessfulReadIsStoredAndReadBackUnchanged() = runBlocking {
        val repo = UserRepositoryImpl(client, db.userProfileDao())

        val live = repo.fetchProfile(ORG, refresh = true)

        assertEquals(live, repo.storedProfile(ORG))
        assertEquals(setOf("dozent"), repo.storedProfile(ORG)?.roles)
        assertNull(repo.storedProfile("other-site"))
    }

    @Test
    fun aFailedReadKeepsTheStoredProfile() = runBlocking {
        val repo = UserRepositoryImpl(client, db.userProfileDao())
        val live = repo.fetchProfile(ORG, refresh = true)

        online = false
        assertNull(repo.fetchProfile(ORG, refresh = true))

        assertEquals(live, repo.storedProfile(ORG))
    }

    @Test
    fun theWipeRemovesTheStoredProfile() = runBlocking {
        val repo = UserRepositoryImpl(client, db.userProfileDao())
        repo.fetchProfile(ORG, refresh = true)

        db.clearAllTablesOffMain()

        assertNull(repo.storedProfile(ORG))
    }

    @Test
    fun withoutAStoreThereIsNoStoredProfile() = runBlocking {
        val repo = UserRepositoryImpl(client)
        repo.fetchProfile(ORG, refresh = true)

        assertNull(repo.storedProfile(ORG))
    }

    private companion object {
        const val ORG = "org"
    }
}
