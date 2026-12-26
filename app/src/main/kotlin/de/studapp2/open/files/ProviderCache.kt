// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.files

import android.os.CancellationSignal
import android.os.OperationCanceledException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import java.io.File
import java.io.OutputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap

/**
 * Downloads into [dir]/[name] so that nobody ever sees a half-written file.
 *
 * The Files app may open the same document twice at once (preview + open).
 * Writing both into the same cache file would mix the second's bytes into the
 * first one's reader, and a failed download would leave a truncated file behind
 * that looks complete. So each download writes its own temporary file and
 * only a complete one is moved over [name] – atomically, so a reader holding
 * the previous copy keeps reading it undisturbed. A failure removes its
 * temporary file and leaves the previous copy, if any, alone.
 *
 * @param write Streams the content; returns false (or throws) on failure.
 * @return The complete file, or null when the download failed.
 */
internal suspend fun downloadAtomically(dir: File, name: String, write: suspend (OutputStream) -> Boolean): File? {
    dir.mkdirs()
    val target = File(dir, name)
    val part = File.createTempFile("download", PART_SUFFIX, dir)
    var moved = false
    try {
        if (!part.outputStream().use { write(it) }) return null
        try {
            Files.move(
                part.toPath(),
                target.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(part.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        moved = true
        return target
    } finally {
        // Whatever ended the download early – a false, an exception, a
        // cancellation – its temporary file goes.
        if (!moved) part.delete()
    }
}

/**
 * Runs [block] on the calling binder thread until it is done or [signal] is
 * cancelled, which ends it with an [OperationCanceledException].
 */
internal fun <T> runUntilCancelled(signal: CancellationSignal?, block: suspend () -> T): T = try {
    runBlocking {
        signal?.setOnCancelListener { cancel() }
        block()
    }
} catch (_: CancellationException) {
    throw OperationCanceledException()
} finally {
    signal?.setOnCancelListener(null)
}

/** Suffix of downloads still in progress; the teardown wipes the directory as a whole. */
internal const val PART_SUFFIX = ".part"

/**
 * Decides when a listing in the Files app may trigger a network refresh.
 *
 * Listing a folder answers from the cache at once and refreshes in the
 * background; the refresh then tells the Files app to list again. Without a
 * pause between refreshes of the same folder that second listing would start
 * the next refresh, and so on for ever.
 */
internal class RefreshThrottle(
    private val minIntervalMillis: Long,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val last = ConcurrentHashMap<String, Long>()

    /** True when [key] was not refreshed within the interval; records the refresh. */
    fun tryAcquire(key: String): Boolean {
        val at = now()
        var acquired = false
        last.compute(key) { _, previous ->
            if (previous == null || at - previous >= minIntervalMillis) {
                acquired = true
                at
            } else {
                previous
            }
        }
        return acquired
    }
}
