// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * iCal subscribe URL builders – parity with the iOS CalendarSubscribeViewModel.
 * The Android `Uri.parse` calls are JVM-stubbed by Robolectric-free unit tests via
 * the standard `android.net.Uri` shim, so we keep assertions to the pure helpers
 * that do not require the Android framework (key validation) plus URL composition
 * where `Uri.parse` is available.
 */
class CalendarSubscribeTest {

    @Test
    fun `valid key is six to thirty-two alphanumeric chars`() {
        assertTrue(isValidIcalKey("Ab3xY9p2"))
        assertTrue(isValidIcalKey("12345678"))
        assertTrue(isValidIcalKey("abc123"))
        assertTrue(isValidIcalKey("k3v9q0x7m2c8w1z5r6t4y8u0i2o3p9a1"))
        assertFalse(isValidIcalKey("short"))
        assertFalse(isValidIcalKey("k3v9q0x7m2c8w1z5r6t4y8u0i2o3p9a1b"))
        assertFalse(isValidIcalKey("abcd efg"))
        assertFalse(isValidIcalKey("abcd-efg"))
    }

    @Test
    fun `key rejects non-ascii letters and digits`() {
        assertFalse(isValidIcalKey("abcdefgä"))
        assertFalse(isValidIcalKey("1234567٣"))
        assertFalse(isValidIcalKey("ＡＢＣＤＥＦＧＨ"))
    }

    @Test
    fun `webcal url keeps the path the instance is served under`() {
        assertEquals(
            "webcal://uni.example/studip/dispatch.php/ical/index/Ab3xY9p2",
            icalWebcalUrl("https://uni.example/studip/jsonapi.php/v1/", "Ab3xY9p2"),
        )
        assertEquals(
            "https://uni.example/studip/dispatch.php/calendar/calendar/publish",
            icalProfileUrl("https://uni.example/studip/jsonapi.php/v1/"),
        )
    }

    @Test
    fun `webcal url for an instance at the root keeps host and port`() {
        assertEquals(
            "webcal://hs.example:8443/dispatch.php/ical/index/Ab3xY9p2",
            icalWebcalUrl("https://hs.example:8443/jsonapi.php/v1/", "Ab3xY9p2"),
        )
        assertNull(icalProfileUrl("not a url"))
    }

    @Test
    fun `webcal url is null for an invalid key`() {
        assertNull(icalWebcalUrl("https://hs.example/jsonapi.php/v1/", "bad"))
    }
}
