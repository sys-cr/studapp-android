// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Stud.IP stores the midnight after the last visible day as the end. */
class AnnouncementExpiryTest {

    @Test
    fun `the end is shown as the last day the announcement is visible`() {
        val zone = ZoneId.of("Europe/Berlin")
        val lastDay = LocalDate.of(2026, 10, 24)
        val stored = lastDay.plusDays(1).atStartOfDay(zone).toEpochSecond()

        val shown = Instant.ofEpochSecond(lastVisibleSecond(stored)).atZone(zone).toLocalDate()

        assertEquals(lastDay, shown)
    }
}
