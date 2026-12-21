// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import kotlinx.serialization.Serializable

/**
 * A closed time window `[from, to]` of a channel's history, in epoch seconds.
 *
 * The locally known history of a channel is a set of such windows, not a page
 * number: two windows that do not touch enclose a gap the channel view renders
 * as "load older messages".
 *
 * @property from Start of the window, inclusive.
 * @property to End of the window, inclusive.
 */
@Serializable
data class BlubberRange(val from: Long, val to: Long) {
    /** Whether [seconds] lies inside the window, bounds included. */
    fun contains(seconds: Long): Boolean = seconds in from..to

    companion object {
        /** Creates a window, normalising reversed bounds. */
        fun of(from: Long, to: Long): BlubberRange = BlubberRange(minOf(from, to), maxOf(from, to))
    }
}

/**
 * Sorted, disjoint set of [BlubberRange] windows for one channel.
 *
 * Immutable: every change returns a new set, which keeps the sync state a
 * plain value that can be stored and compared.
 *
 * @property ranges Windows sorted oldest first; never overlapping.
 */
@Serializable
data class BlubberRangeSet(val ranges: List<BlubberRange> = emptyList()) {
    /** True when no history is known. */
    val isEmpty: Boolean get() = ranges.isEmpty()

    /** Start of the oldest window. */
    val oldest: Long? get() = ranges.firstOrNull()?.from

    /** End of the newest window. */
    val newest: Long? get() = ranges.lastOrNull()?.to

    /**
     * Inserts a window, merging every window it overlaps or touches.
     *
     * [toleranceSeconds] bridges the one-second seam a strict `before` filter
     * leaves between two adjacent server pages.
     */
    fun insert(range: BlubberRange, toleranceSeconds: Long = TOLERANCE_SECONDS): BlubberRangeSet {
        var merged = range
        val rest = mutableListOf<BlubberRange>()
        for (existing in ranges) {
            if (touches(existing, merged, toleranceSeconds)) {
                merged = BlubberRange(minOf(existing.from, merged.from), maxOf(existing.to, merged.to))
            } else {
                rest += existing
            }
        }
        rest += merged
        return BlubberRangeSet(rest.sortedBy { it.from })
    }

    /** The open intervals between consecutive windows. */
    fun gaps(): List<BlubberRange> = ranges.zipWithNext { earlier, later -> BlubberRange(earlier.to, later.from) }

    /** Whether some window contains [seconds]. */
    fun covers(seconds: Long): Boolean = ranges.any { it.contains(seconds) }

    /** Drops history older than [seconds]; a window straddling it is clipped. */
    fun trimOlderThan(seconds: Long): BlubberRangeSet = BlubberRangeSet(
        ranges.mapNotNull { range ->
            when {
                range.to < seconds -> null
                range.from < seconds -> BlubberRange(seconds, range.to)
                else -> range
            }
        },
    )

    /** Two windows touch when neither starts after the other ends, give or take [tolerance]. */
    private fun touches(lhs: BlubberRange, rhs: BlubberRange, tolerance: Long): Boolean {
        val startsBeforeOtherEnds = lhs.from <= rhs.to + tolerance
        val endsAfterOtherStarts = rhs.from <= lhs.to + tolerance
        return startsBeforeOtherEnds && endsAfterOtherStarts
    }

    companion object {
        /** Seconds two adjacent windows may be apart and still count as one. */
        const val TOLERANCE_SECONDS = 1L
    }
}
