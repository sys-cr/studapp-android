// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

import kotlinx.coroutines.CancellationException

/**
 * Like [runCatching], but lets coroutine cancellation propagate instead of
 * turning it into a failure result. Use it around suspend calls.
 */
@Suppress("TooGenericExceptionCaught")
inline fun <T> suspendCatching(block: () -> T): Result<T> = try {
    Result.success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Result.failure(e)
}
