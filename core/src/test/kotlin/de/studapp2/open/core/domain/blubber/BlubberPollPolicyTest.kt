// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BlubberPollPolicyTest {
    @Test
    fun `a record without intervals falls back to the app defaults`() {
        assertEquals(
            BlubberPollIntervals.defaults,
            BlubberPollIntervals.validating(channelOpenSeconds = null, listSeconds = null),
        )
    }

    @Test
    fun `each interval is validated on its own`() {
        val intervals = BlubberPollIntervals.validating(channelOpenSeconds = 1, listSeconds = 120)
        assertEquals(BlubberPollIntervals.defaults.channelOpenSeconds, intervals.channelOpenSeconds)
        assertEquals(120, intervals.listSeconds)
    }

    @Test
    fun `an interval beyond the upper bound is refused`() {
        val intervals = BlubberPollIntervals.validating(channelOpenSeconds = 20, listSeconds = 6_000)
        assertEquals(20, intervals.channelOpenSeconds)
        assertEquals(BlubberPollIntervals.defaults.listSeconds, intervals.listSeconds)
    }

    @Test
    fun `repeated failures back off up to the cap`() {
        assertEquals(
            10.0,
            BlubberPollBackoff.delaySeconds(baseSeconds = 10, consecutiveFailures = 0, jitter = 0.5),
            TOLERANCE,
        )
        assertEquals(
            40.0,
            BlubberPollBackoff.delaySeconds(baseSeconds = 10, consecutiveFailures = 2, jitter = 0.5),
            TOLERANCE,
        )
        assertEquals(
            BlubberPollBackoff.MAX_DELAY_SECONDS,
            BlubberPollBackoff.delaySeconds(baseSeconds = 10, consecutiveFailures = 20, jitter = 0.5),
            TOLERANCE,
        )
    }

    @Test
    fun `the site's longest backoff caps the wait`() {
        val intervals = BlubberPollIntervals.validating(
            channelOpenSeconds = null,
            listSeconds = null,
            maxBackoffSeconds = 120,
        )
        assertEquals(120, intervals.maxBackoffSeconds)
        assertEquals(
            120.0,
            BlubberPollBackoff.delaySeconds(10, consecutiveFailures = 20, jitter = 0.5, maxSeconds = 120),
            TOLERANCE,
        )
        // A cap below the interval itself does not make the poll faster.
        assertEquals(
            30.0,
            BlubberPollBackoff.delaySeconds(30, consecutiveFailures = 3, jitter = 0.5, maxSeconds = 5),
            TOLERANCE,
        )
    }

    @Test
    fun `a longest backoff outside the bounds keeps the default`() {
        listOf(null, 4, 601).forEach { value ->
            val intervals = BlubberPollIntervals.validating(null, null, maxBackoffSeconds = value)
            assertEquals(BlubberPollIntervals.defaults.maxBackoffSeconds, intervals.maxBackoffSeconds, "$value")
        }
    }

    @Test
    fun `the backoff is spread by at most a fifth`() {
        val low = BlubberPollBackoff.delaySeconds(baseSeconds = 10, consecutiveFailures = 1, jitter = 0.0)
        val high = BlubberPollBackoff.delaySeconds(baseSeconds = 10, consecutiveFailures = 1, jitter = 1.0)
        assertEquals(16.0, low, TOLERANCE)
        assertEquals(24.0, high, TOLERANCE)
    }

    private companion object {
        /** Comparing seconds computed through powers of two needs a little slack. */
        const val TOLERANCE = 1e-9
    }
}
