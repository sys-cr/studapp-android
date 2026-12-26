// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * Choice rules and WCAG 2.2 AA for every colour scheme, built-in and derived
 * from a school's accent: text 4.5:1 (1.4.3), 7:1 with increased contrast,
 * non-text 3:1 (1.4.11).
 */
class StudAppColorSchemeTest {

    private val school = StudAppColorScheme.location("#00509B")

    // ── Choice ──────────────────────────────────────────────────────────────

    @Test
    fun auroraIsTheDefaultWithoutASchoolScheme() {
        assertEquals("aurora", StudAppColorScheme.resolve(null, null).id)
    }

    @Test
    fun theSchoolSchemeIsTheDefaultWhenDelivered() {
        assertEquals(StudAppColorScheme.LOCATION_ID, StudAppColorScheme.resolve(null, school).id)
    }

    @Test
    fun theUsersChoiceWinsOverTheSchoolScheme() {
        assertEquals("forest", StudAppColorScheme.resolve("forest", school).id)
    }

    @Test
    fun aChoiceThatNoLongerExistsFallsBackToTheDefault() {
        assertEquals("aurora", StudAppColorScheme.resolve("gone", null).id)
        assertEquals("aurora", StudAppColorScheme.resolve(StudAppColorScheme.LOCATION_ID, null).id)
    }

    @Test
    fun pickerOrderPutsAuroraFirstAndTheSchoolNext() {
        assertEquals(
            listOf(
                "aurora", StudAppColorScheme.LOCATION_ID, "studip", "graphite", "lagoon", "glacier",
                "forest", "night", "sunset", "sunrise", "bonbon",
            ),
            StudAppColorScheme.choices(school).map { it.id },
        )
        assertEquals("aurora", StudAppColorScheme.choices(null).first().id)
    }

    @Test
    fun aSchoolAccentThatIsNoColourGivesNoScheme() {
        assertNull(StudAppColorScheme.location(null))
        assertNull(StudAppColorScheme.location("blue"))
        assertNull(StudAppColorScheme.location("#12345"))
    }

    @Test
    fun everySchemeHasNineCourseTonesAndABand() {
        allSchemes.forEach {
            assertEquals(9, it.palette.size, it.id)
            assertTrue(it.band.size >= 3, it.id)
        }
    }

    @Test
    fun aSeedThatAlreadyReadsStaysUnchanged() {
        val lagoon = StudAppColorScheme.BUILT_IN.first { it.id == "lagoon" }
        assertEquals(0x0B6E69, lagoon.text.light)
    }

    // ── WCAG 2.2 ────────────────────────────────────────────────────────────

    @Test
    fun accentTextMeetsTheTextMinimumOnPageAndCard() {
        allSchemes.forEach {
            assertAtLeast(it.text.light, Surface.light, 4.5, "${it.id} text light")
            assertAtLeast(it.text.dark, Surface.dark, 4.5, "${it.id} text dark")
        }
    }

    @Test
    fun increasedContrastReachesSevenToOne() {
        allSchemes.forEach {
            assertAtLeast(it.text.lightHigh, Surface.light, 7.0, "${it.id} text light, increased")
            assertAtLeast(it.text.darkHigh, Surface.dark, 7.0, "${it.id} text dark, increased")
        }
    }

    @Test
    fun accentGlyphsStandOutOnEverySurface() {
        allSchemes.forEach {
            assertAtLeast(it.text.light, Surface.light + Rgb.fromHex(0xE5E5EA), 3.0, "${it.id} glyph light")
            assertAtLeast(it.text.dark, Surface.dark + Rgb.fromHex(0x2A323D), 3.0, "${it.id} glyph dark")
        }
    }

    @Test
    fun accentTextIsReadableOnItsSoftTint() {
        allSchemes.forEach {
            assertAtLeast(it.text.light, listOf(Rgb.fromHex(it.soft.light)), 4.5, "${it.id} on soft light")
            assertAtLeast(it.text.dark, listOf(Rgb.fromHex(it.soft.dark)), 4.5, "${it.id} on soft dark")
        }
    }

    @Test
    fun whiteLetteringIsReadableOnTheFill() {
        val white = listOf(Rgb.WHITE)
        allSchemes.forEach {
            assertAtLeast(it.fill.light, white, 4.5, "${it.id} fill light")
            assertAtLeast(it.fill.dark, white, 4.5, "${it.id} fill dark")
            assertAtLeast(it.fill.lightHigh, white, 7.0, "${it.id} fill light, increased")
            assertAtLeast(it.fill.darkHigh, white, 7.0, "${it.id} fill dark, increased")
        }
    }

    @Test
    fun aColourlessAccentStillGivesNineCourseTones() {
        listOf("#000000", "#FFFFFF", "#808080").forEach { accent ->
            assertEquals(9, StudAppColorScheme.location(accent)?.palette?.distinct()?.size, accent)
        }
    }

    @Test
    fun aSignIsNoHexDigit() {
        assertNull(StudAppColorScheme.location("#-1a2b3"))
    }

    private val allSchemes: List<StudAppColorScheme>
        get() = StudAppColorScheme.BUILT_IN +
            listOf("#00509B", "#C8D317", "#101010", "#FFFFFF").mapNotNull(StudAppColorScheme::location)

    private fun assertAtLeast(colour: Int, surfaces: List<Rgb>, minimum: Double, what: String) {
        val value = Rgb.fromHex(colour).minimumContrast(surfaces)
        assertTrue(value >= minimum, "$what: ${"%.2f".format(value)}:1")
    }
}
