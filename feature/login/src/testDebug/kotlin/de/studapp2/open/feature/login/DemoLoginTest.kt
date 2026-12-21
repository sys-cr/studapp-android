// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.login

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.SessionState
import de.studapp2.open.core.repository.SessionStateRepository
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DemoLoginTest {
    @Test
    fun `the demo session is token-less and bound to the chosen org`() = runTest {
        var saved: SessionState? = null
        val repository = mockk<SessionStateRepository>(relaxed = true)
        coEvery { repository.save(any()) } answers { saved = firstArg() }
        val org = Organization(
            id = "campus",
            displayName = "Demo",
            shortTitle = "campus",
            host = "studip.example.org",
            jsonApiBaseUrl = "https://studip.example.org/jsonapi.php/v1",
            oauth2AuthorizeUrl = "https://studip.example.org/auth",
            oauth2TokenUrl = "https://studip.example.org/token",
            oauth2ClientId = "1",
            oauth2RedirectUri = "de.studapp2.open:/oauth2/callback",
            iconUrl = null,
            webHomeUrl = null,
        )

        repository.enterDemoSession(org, nowEpochSeconds = 42L)

        assertEquals("campus", saved?.orgId)
        assertEquals("https://studip.example.org/jsonapi.php/v1", saved?.jsonApiBaseUrl)
        assertEquals(42L, saved?.loggedInAt)
        assertNull(saved?.subClaim)
    }
}
