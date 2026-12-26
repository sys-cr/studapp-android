// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.concurrent.CountDownLatch

/** A download ends when nobody waits for it any more. */
class CopyWhileActiveTest {
    @Test
    fun `everything is copied while someone waits`() = runBlocking {
        val sink = ByteArrayOutputStream()

        "Skript".byteInputStream().copyWhileActive(sink)

        assertEquals("Skript", sink.toString())
    }

    @Test
    fun `a cancelled caller ends an endless answer`() = runBlocking {
        val running = CountDownLatch(1)
        val endless = object : InputStream() {
            override fun read(): Int = 0

            override fun read(b: ByteArray, off: Int, len: Int): Int = len.also { running.countDown() }
        }
        val copy = launch(Dispatchers.IO) { endless.copyWhileActive(OutputStream.nullOutputStream()) }
        running.await()

        withTimeout(TIMEOUT_MILLIS) { copy.cancelAndJoin() }
    }

    private companion object {
        const val TIMEOUT_MILLIS = 5_000L
    }
}
