// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

/**
 * Remembers which pieces of work are running, so a second tap on the same
 * thing does not start it twice. For use from one thread, the main thread.
 */
class RunningKeys {
    private val running = mutableSetOf<String>()

    /** Runs [block] unless work for [key] is running; then it does nothing and returns null. */
    suspend fun <T> runOnce(key: String, block: suspend () -> T): T? {
        if (!running.add(key)) return null
        return try {
            block()
        } finally {
            running.remove(key)
        }
    }
}
