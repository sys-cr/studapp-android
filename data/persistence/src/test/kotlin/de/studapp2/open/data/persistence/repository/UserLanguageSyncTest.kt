// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.OrganizationRepository
import de.studapp2.open.data.jsonapi.UserLanguageClient
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.io.IOException

/** The profile language is asked only when the site's discovery names the route, and stored on success. */
class UserLanguageSyncTest {

    private val client = mockk<UserLanguageClient>()
    private val preferences = mockk<AppPreferences>(relaxed = true)

    private fun sync(route: String?): UserLanguageSync {
        val organizations = mockk<OrganizationRepository> {
            coEvery { getOrganizationById(ORG) } returns organization(route)
        }
        return UserLanguageSync(client, organizations, preferences, ORG)
    }

    @Test
    fun `a language read from the profile is stored`() = runTest {
        coEvery { client.appLanguage(ROUTE) } returns "en"

        assertEquals("en", sync(ROUTE).refresh())

        coVerify(exactly = 1) { preferences.setStudIpLanguage("en") }
    }

    @Test
    fun `without the feature nothing is asked or stored`() = runTest {
        assertNull(sync(route = null).refresh())

        coVerify(exactly = 0) { client.appLanguage(any()) }
        coVerify(exactly = 0) { preferences.setStudIpLanguage(any()) }
    }

    @Test
    fun `no answer and a failing request keep the stored language`() = runTest {
        coEvery { client.appLanguage(ROUTE) } returns null
        assertNull(sync(ROUTE).refresh())

        coEvery { client.appLanguage(ROUTE) } throws IOException("offline")
        assertNull(sync(ROUTE).refresh())

        coVerify(exactly = 0) { preferences.setStudIpLanguage(any()) }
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
        userLanguageRoute = route,
    )

    private companion object {
        const val ORG = "studip.example.org"
        const val ROUTE = "app-connect/user-language"
    }
}
