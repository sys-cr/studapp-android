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

    private val labels = CsvLabels(listOf("Name", "Rolle"), "E-Mail") { permission ->
        if (permission == "dozent") "Lehrende" else "Teilnehmende"
    }

    private fun nameCell(name: String): String {
        val member = CourseMember(id = "u", name = name, permission = "autor", email = null)
        return buildParticipantsCsv(listOf(member), includeEmails = false, labels)
            .removePrefix("\uFEFFName,Rolle\r\n").removeSuffix(",Teilnehmende\r\n")
    }

    @Test
    fun `separators and quotes in a name stay inside its cell`() {
        assertEquals("\"Lovelace, Ada\"", nameCell("Lovelace, Ada"))
        assertEquals("\"Ada \"\"Countess\"\" Lovelace\"", nameCell("Ada \"Countess\" Lovelace"))
        assertEquals("\"Ada\nLovelace\"", nameCell("Ada\nLovelace"))
    }

    @Test
    fun `a name never starts a formula`() {
        for (start in listOf("=", "+", "-", "@", "\t")) assertEquals("'${start}1", nameCell("${start}1"))
        assertEquals("\"'=1,2\"", nameCell("=1,2"))
    }

    @Test
    fun `a student's export carries names and roles but no addresses`() {
        val csv = buildParticipantsCsv(members, includeEmails = false, labels)

        assertEquals("\uFEFFName,Rolle\r\nAda Lovelace,Lehrende\r\nAlan Turing,Teilnehmende\r\n", csv)
        assertFalse(csv.contains("@uni.example"))
    }

    @Test
    fun `teaching staff get the address column`() {
        val csv = buildParticipantsCsv(members, includeEmails = true, labels)

        assertEquals(
            "\uFEFFName,Rolle,E-Mail\r\nAda Lovelace,Lehrende,ada@uni.example\r\n" +
                "Alan Turing,Teilnehmende,alan@uni.example\r\n",
            csv,
        )
    }
}
