// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.data.jsonapi.EventPlacesClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

/** The places route is asked only when the site's discovery names it. */
class EventPlaceRepositoryTest {

    private val client = mockk<EventPlacesClient>()
    private val place = EventPlace(name = "A310", latitude = 52.38, longitude = 9.71)

    private fun repository(route: String?): EventPlaceRepositoryImpl {
        val organizations = mockk<OrganizationRepository> {
            coEvery { getOrganizationById(ORG) } returns organization(route)
        }
        return EventPlaceRepositoryImpl(client, organizations, ORG)
    }

    @Test
    fun `a site that announces the route is asked for the one date`() = runTest {
        coEvery { client.places(ROUTE, listOf("d1")) } returns mapOf("d1" to listOf(place))

        assertEquals(listOf(place), repository(ROUTE).places("d1"))
    }

    @Test
    fun `without the feature nothing is asked`() = runTest {
        assertTrue(repository(route = null).places("d1").isEmpty())

        coVerify(exactly = 0) { client.places(any(), any()) }
    }

    @Test
    fun `a failing request keeps the free-text room`() = runTest {
        coEvery { client.places(any(), any()) } throws IOException("offline")

        assertTrue(repository(ROUTE).places("d1").isEmpty())
    }

    private fun organization(route: String?) = Organization(
        id = ORG,
        displayName = "Uni",
        shortTitle = "Uni",
        host = "studip.example.org",
        oauth2AuthorizeUrl = "https://studip.example.org/authorize",
        oauth2TokenUrl = "https://studip.example.org/token",
        oauth2ClientId = "7",
        oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
        iconUrl = null,
        webHomeUrl = null,
        eventPlacesRoute = route,
    )

    private companion object {
        const val ORG = "studip.example.org"
        const val ROUTE = "app-connect/course-dates/places"
    }
}
