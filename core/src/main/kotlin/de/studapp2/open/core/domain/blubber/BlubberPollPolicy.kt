// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.blubber

import de.studapp2.open.core.domain.Organization
import de.studapp2.open.core.domain.supportsFeature
import kotlin.math.min
import kotlin.math.pow

/**
 * Foreground polling intervals, validated against hard bounds.
 *
 * Stud.IP has no push, so the chat stays current by polling. An institution
 * may tune the intervals through its directory record without an app update,
 * but never outside the bounds below.
 *
 * @property channelOpenSeconds Seconds between deltas while a channel is open.
 * @property listSeconds Seconds between deltas while the conversation list is visible.
 * @property maxBackoffSeconds Longest wait between polls that keep failing.
 */
data class BlubberPollIntervals(
    val channelOpenSeconds: Int,
    val listSeconds: Int,
    val maxBackoffSeconds: Int = MAXIMUM_SECONDS,
) {
    companion object {
        /** Lowest interval an institution may configure. */
        const val MINIMUM_SECONDS = 5

        /** Highest interval an institution may configure. */
        const val MAXIMUM_SECONDS = 600

        /** App defaults: 10 s while a channel is open, 30 s for the list, backoff up to 600 s. */
        val defaults = BlubberPollIntervals(channelOpenSeconds = 10, listSeconds = 30, maxBackoffSeconds = 600)

        /**
         * Validates each value on its own; anything missing or outside the
         * bounds falls back to the default for that value.
         */
        fun validating(
            channelOpenSeconds: Int?,
            listSeconds: Int?,
            maxBackoffSeconds: Int? = null,
        ): BlubberPollIntervals = BlubberPollIntervals(
            channelOpenSeconds = accepted(channelOpenSeconds) ?: defaults.channelOpenSeconds,
            listSeconds = accepted(listSeconds) ?: defaults.listSeconds,
            maxBackoffSeconds = accepted(maxBackoffSeconds) ?: defaults.maxBackoffSeconds,
        )

        /** Intervals for an institution, from its directory record. */
        fun of(organization: Organization): BlubberPollIntervals = validating(
            channelOpenSeconds = organization.pollIntervals?.blubberChannelSeconds,
            listSeconds = organization.pollIntervals?.blubberListSeconds,
            maxBackoffSeconds = organization.pollIntervals?.blubberMaxBackoffSeconds,
        )

        private fun accepted(value: Int?): Int? = value?.takeIf { it in MINIMUM_SECONDS..MAXIMUM_SECONDS }
    }
}

/** Backoff for a channel or list whose polls keep failing. */
object BlubberPollBackoff {
    /** Upper bound of the backed-off interval in seconds. */
    const val MAX_DELAY_SECONDS = 600.0

    /**
     * `base · 2^failures`, capped at [maxSeconds] (the site's
     * [BlubberPollIntervals.maxBackoffSeconds]; never below the base itself),
     * spread by ±20 %; [jitter] is a uniform value in `0..1`.
     */
    fun delaySeconds(
        baseSeconds: Int,
        consecutiveFailures: Int,
        jitter: Double,
        maxSeconds: Int = MAX_DELAY_SECONDS.toInt(),
    ): Double {
        val cap = maxOf(maxSeconds, baseSeconds).toDouble()
        val raw = min(cap, baseSeconds * 2.0.pow(maxOf(0, consecutiveFailures)))
        return raw * (0.8 + 0.4 * jitter.coerceIn(0.0, 1.0))
    }
}

/** Whether the chat exists for an institution at all. */
object BlubberCapability {
    /** Feature key in the institution's directory record. */
    const val FEATURE_KEY = "blubber"

    /** True when the directory lists the chat for the institution. */
    fun isEnabled(organization: Organization): Boolean = organization.supportsFeature(FEATURE_KEY)
}
