// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.persistence.repository

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File
import kotlin.random.Random

/**
 * Property tests for the name a server-supplied file is stored under. Fixed
 * seed; names are built from fragments that carry the known attacks (dot
 * segments, both separators, control characters, quotes, huge and multi-byte
 * names) mixed with ordinary text.
 */
class SafeFileNamePropertyTest {

    private val dir = File("/data/cache/files/f1")

    @Test
    fun `any server name stays a single harmless file inside the target directory`() {
        val random = Random(SEED)
        repeat(ROUNDS) {
            val raw = randomName(random)
            val safe = safeFileName(raw)
            val why = "raw=${raw.take(80)} safe=${safe.take(80)}"

            assertTrue(safe.isNotBlank(), why)
            assertTrue(safe != "." && safe != "..", why)
            assertTrue(safe.none { it == '/' || it == '\\' || it == '"' || it.code < 0x20 || it.code == 0x7F }, why)
            assertTrue(safe.toByteArray(Charsets.UTF_8).size <= MAX_FILE_NAME_BYTES, why)
            assertEquals(dir, File(dir, safe).normalize().parentFile, why)
            // No half surrogate pair survives a cut.
            assertEquals(safe, String(safe.toByteArray(Charsets.UTF_8), Charsets.UTF_8), why)
            // Sanitising twice changes nothing.
            assertEquals(safe, safeFileName(safe), why)
        }
    }

    @Test
    fun `ordinary names are kept as they are`() {
        listOf("Skript 1.pdf", "Übungsblatt_03 (Lösung).docx", "a.b.c.tar.gz", "...hidden", "Folien – Woche 2.pptx")
            .forEach { assertEquals(it, safeFileName(it)) }
    }

    @Test
    fun `dot segments and bare separators become the fallback name`() {
        listOf(".", "..", "../", "a/..", "/", "", "   ", "\u0000", "...").forEach {
            val safe = safeFileName(it)
            assertTrue(safe == "download" || safe == "_", "$it -> $safe")
        }
        assertEquals("passwd", safeFileName("../../etc/passwd"))
        assertEquals("x_y", safeFileName("x\\y"))
    }

    @Test
    fun `a name too long for the file system keeps its extension`() {
        val safe = safeFileName("ä".repeat(400) + ".pdf")

        assertTrue(safe.endsWith(".pdf"))
        assertTrue(safe.toByteArray(Charsets.UTF_8).size <= MAX_FILE_NAME_BYTES)
        assertEquals(safe, safeFileName(safe))
    }

    private fun randomName(random: Random): String = buildString {
        repeat(random.nextInt(1, 8)) { append(FRAGMENTS.random(random).invoke(random)) }
    }

    private companion object {
        const val SEED = 20_260_926L
        const val ROUNDS = 5_000

        val FRAGMENTS: List<(Random) -> String> = listOf(
            { "." },
            { ".." },
            { "/" },
            { "\\" },
            { "\"" },
            { " " },
            { "report" },
            { ".pdf" },
            { "Ü" },
            { "😀" },
            { r -> r.nextInt(0, 0x20).toChar().toString() },
            { "\u007F" },
            { r -> "x".repeat(r.nextInt(0, 300)) },
            { r -> "é".repeat(r.nextInt(0, 200)) },
            { r -> "😀".repeat(r.nextInt(0, 100)) },
        )
    }
}
