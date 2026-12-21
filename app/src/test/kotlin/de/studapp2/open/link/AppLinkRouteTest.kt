// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.link

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class AppLinkRouteTest {

    @Test
    fun `routes by exact path of the app scheme`() {
        assertEquals(AppLinkRoute.OAuthCallback, AppLinkRoute.of("de.studapp2.open", null, "/oauth2/callback"))
        assertEquals(AppLinkRoute.Connect, AppLinkRoute.of("de.studapp2.open", null, "/connect"))
    }

    @Test
    fun `anything else is unknown`() {
        // The device-search links of earlier versions lead nowhere.
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", null, "/item/course-1"))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", null, "/item/"))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", null, "/item/course-1/extra"))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", null, "/oauth2/callback/"))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", null, null))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("de.studapp2.open", "connect", ""))
        assertEquals(AppLinkRoute.Unknown, AppLinkRoute.of("https", null, "/connect"))
    }
}
