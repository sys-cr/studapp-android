// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import kotlinx.serialization.json.Json
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BlubberRangeSetTest {
    @Test
    fun `reversed bounds are normalised`() {
        val range = BlubberRange.of(START + 100, START)
        assertEquals(START, range.from)
        assertEquals(START + 100, range.to)
    }

    @Test
    fun `disjoint windows stay sorted oldest first`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START + 500, START + 600))
            .insert(BlubberRange(START, START + 100))
        assertEquals(listOf(START, START + 500), set.ranges.map { it.from })
        assertEquals(START, set.oldest)
        assertEquals(START + 600, set.newest)
    }

    @Test
    fun `overlapping windows merge into one`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 100))
            .insert(BlubberRange(START + 50, START + 200))
        assertEquals(1, set.ranges.size)
        assertEquals(BlubberRange(START, START + 200), set.ranges.single())
    }

    @Test
    fun `windows one second apart merge within the tolerance`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 100))
            .insert(BlubberRange(START + 101, START + 200))
        assertEquals(BlubberRange(START, START + 200), set.ranges.single())
    }

    @Test
    fun `a window spanning several others bridges them all`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 10))
            .insert(BlubberRange(START + 100, START + 110))
            .insert(BlubberRange(START + 200, START + 210))
            .insert(BlubberRange(START + 5, START + 205))
        assertEquals(BlubberRange(START, START + 210), set.ranges.single())
    }

    @Test
    fun `gaps are the open intervals between windows`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 10))
            .insert(BlubberRange(START + 100, START + 110))
        assertEquals(listOf(BlubberRange(START + 10, START + 100)), set.gaps())
    }

    @Test
    fun `covers includes both bounds`() {
        val set = BlubberRangeSet().insert(BlubberRange(START, START + 10))
        assertTrue(set.covers(START))
        assertTrue(set.covers(START + 10))
        assertFalse(set.covers(START + 11))
    }

    @Test
    fun `trimming clips a window that straddles the cut`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 100))
            .insert(BlubberRange(START + 500, START + 600))
            .trimOlderThan(START + 50)
        assertEquals(listOf(BlubberRange(START + 50, START + 100), BlubberRange(START + 500, START + 600)), set.ranges)
    }

    @Test
    fun `serialisation round trip keeps every window`() {
        val set = BlubberRangeSet()
            .insert(BlubberRange(START, START + 10))
            .insert(BlubberRange(START + 100, START + 110))
        val restored = Json.decodeFromString<BlubberRangeSet>(Json.encodeToString(set))
        assertEquals(set, restored)
    }
}
