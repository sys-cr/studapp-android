// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.jsonapi

import de.studapp2.open.core.connect.AccessRefusal
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The `errors[0].code` of app-connect answers and what the apps make of it. */
class AppConnectErrorsTest {

    private fun body(json: String) = Json.parseToJsonElement(json).jsonObject

    @Test
    fun `the first error's code is read`() {
        assertEquals(
            "app-connect-disabled",
            AppConnectErrors.code(
                body("""{"errors":[{"status":"404","code":"app-connect-disabled"},{"code":"other"}]}"""),
            ),
        )
        listOf(
            """{"errors":[]}""",
            """{"errors":[{"status":"404"}]}""",
            """{"errors":[{"code":42}]}""",
            """{"errors":[{"code":""}]}""",
            """{"errors":{"code":"app-connect-disabled"}}""",
            """{}""",
        ).forEach { assertNull(AppConnectErrors.code(body(it)), it) }
        assertNull(AppConnectErrors.code(null as kotlinx.serialization.json.JsonObject?))
    }

    @Test
    fun `the code of a refused request is read`() {
        val error = JsonApiException(404, listOf(JsonApiErrorObject(status = "404", code = "app-connect-feature-off")))
        assertEquals("app-connect-feature-off", AppConnectErrors.code(error))
        assertNull(AppConnectErrors.code(JsonApiException(404, emptyList())))
    }

    @Test
    fun `switched-off codes and a 404 without the plugin's code mean the route is gone`() {
        listOf(
            AppConnectErrors.DISABLED,
            AppConnectErrors.FEATURE_OFF,
            AppConnectErrors.ICAL_KEY_DISABLED,
        ).forEach { code ->
            assertTrue(AppConnectErrors.isSwitchedOff(code), code)
            assertTrue(AppConnectErrors.isRouteGone(404, code), code)
        }
        // The core's own 404: the plugin is not installed or not active.
        assertTrue(AppConnectErrors.isRouteGone(404, null))
        assertTrue(AppConnectErrors.isRouteGone(404, "not-found"))
    }

    @Test
    fun `other refusals are errors`() {
        assertFalse(AppConnectErrors.isRouteGone(403, AppConnectErrors.WRONG_CLIENT))
        assertFalse(AppConnectErrors.isRouteGone(401, "app-connect-token-required"))
        assertFalse(AppConnectErrors.isRouteGone(404, "app-connect-something-else"))
        assertFalse(AppConnectErrors.isRouteGone(500, null))
        assertFalse(AppConnectErrors.isSwitchedOff(AppConnectErrors.WRONG_CLIENT))
        assertFalse(AppConnectErrors.isSwitchedOff(null))
    }

    @Test
    fun `an access refusal is recognised only on a 403 with its code`() {
        assertEquals(AccessRefusal.BLOCKED, AppConnectErrors.accessRefusal(403, AccessRefusal.BLOCKED.code))
        assertEquals(AccessRefusal.PRIVILEGED, AppConnectErrors.accessRefusal(403, AccessRefusal.PRIVILEGED.code))
        // Not a refusal: another code, another status, or no code.
        assertNull(AppConnectErrors.accessRefusal(403, AppConnectErrors.WRONG_CLIENT))
        assertNull(AppConnectErrors.accessRefusal(403, null))
        assertNull(AppConnectErrors.accessRefusal(401, AccessRefusal.BLOCKED.code))
        assertNull(AppConnectErrors.accessRefusal(200, AccessRefusal.PRIVILEGED.code))
    }
}
