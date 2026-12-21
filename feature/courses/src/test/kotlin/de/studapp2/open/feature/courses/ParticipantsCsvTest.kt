// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import de.studapp2.open.core.domain.CourseMember
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

/** Other participants' e-mail addresses leave the device only for teaching staff. */
class ParticipantsCsvTest {

    private val members = listOf(
        CourseMember(id = "u1", name = "Ada Lovelace", permission = "dozent", email = "ada@uni.example"),
        CourseMember(id = "u2", name = "Alan Turing", permission = "autor", email = "alan@uni.example"),
    )

    @Test
    fun `a student's export carries names and roles but no addresses`() {
        val csv = buildParticipantsCsv(members, includeEmails = false)

        assertEquals("Name,Role\r\nAda Lovelace,dozent\r\nAlan Turing,autor\r\n", csv)
        assertFalse(csv.contains("@uni.example"))
    }

    @Test
    fun `teaching staff get the address column`() {
        val csv = buildParticipantsCsv(members, includeEmails = true)

        assertEquals(
            "Name,Role,Email\r\nAda Lovelace,dozent,ada@uni.example\r\nAlan Turing,autor,alan@uni.example\r\n",
            csv,
        )
    }
}
