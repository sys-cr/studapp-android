// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.announcements

import de.studapp2.open.core.domain.Announcement
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class AnnouncementClustersTest {

    private val titles = mapOf("c1" to "Logik", "c2" to "Analysis")

    @Test
    fun `university-wide news come first, then courses by their newest post`() {
        val clusters = cluster(
            news("g1", courseId = null, mkdate = 10),
            news("a1", courseId = "c1", mkdate = 50),
            news("b1", courseId = "c2", mkdate = 80),
        )

        assertEquals(listOf("global", "course:c2", "course:c1"), clusters.map { it.id })
        assertEquals(listOf("Hochschulweit", "Analysis", "Logik"), clusters.map { it.title })
        assertTrue(clusters.first().isGlobal)
    }

    @Test
    fun `a course with an old unread post still ranks by its newest post`() {
        // Rows put unread first; ranking by the first row ranked this busy
        // course below a quiet one.
        val clusters = cluster(
            news("old-unread", courseId = "c1", mkdate = 10, isRead = false),
            news("new-read", courseId = "c1", mkdate = 100, isRead = true),
            news("mid", courseId = "c2", mkdate = 50, isRead = true),
        )

        assertEquals(listOf("course:c1", "course:c2"), clusters.map { it.id })
        assertEquals(listOf("old-unread", "new-read"), clusters.first().items.map { it.id })
    }

    @Test
    fun `inside a cluster unread comes first, then newest first`() {
        val clusters = cluster(
            news("read-new", courseId = null, mkdate = 30, isRead = true),
            news("unread-old", courseId = null, mkdate = 10, isRead = false),
            news("unread-new", courseId = null, mkdate = 20, isRead = false),
        )

        assertEquals(listOf("unread-new", "unread-old", "read-new"), clusters.single().items.map { it.id })
    }

    @Test
    fun `an unknown course gets the fallback title and a blank course id counts as global`() {
        val clusters = cluster(
            news("x", courseId = "gone", mkdate = 5),
            news("y", courseId = " ", mkdate = 1),
        )

        assertEquals(listOf("global", "course:gone"), clusters.map { it.id })
        assertEquals("Unbekannt", clusters[1].title)
    }

    @Test
    fun `search matches title, body and course title, ignoring case`() {
        val items = listOf(
            news("t", courseId = null, mkdate = 1).copy(title = "Raumänderung"),
            news("b", courseId = null, mkdate = 1).copy(content = "Die Klausur fällt aus"),
            news("c", courseId = "c1", mkdate = 1),
            news("none", courseId = "c2", mkdate = 1),
        )

        assertEquals(listOf("t"), filterAnnouncements(items, "RAUM", titles).map { it.id })
        assertEquals(listOf("b"), filterAnnouncements(items, "klausur", titles).map { it.id })
        assertEquals(listOf("c"), filterAnnouncements(items, "logik", titles).map { it.id })
        assertEquals(items, filterAnnouncements(items, "", titles))
    }

    @Test
    fun `search reads the body as its reader sees it, not as markup`() {
        val items = listOf(
            news("html", courseId = null, mkdate = 1)
                .copy(content = "<p>Die <strong>Klausur</strong>&nbsp;f&auml;llt aus &amp; wird verlegt</p>"),
        )

        assertEquals(emptyList<Announcement>(), filterAnnouncements(items, "strong", titles))
        assertEquals(emptyList<Announcement>(), filterAnnouncements(items, "nbsp", titles))
        assertEquals(listOf("html"), filterAnnouncements(items, "Klausur fällt", titles).map { it.id })
        assertEquals(listOf("html"), filterAnnouncements(items, "aus & wird", titles).map { it.id })
    }

    /**
     * Property: clustering neither loses nor duplicates an announcement, every
     * cluster holds one course only, and cluster ids are unique (they are
     * LazyColumn keys). Fixed seed.
     */
    @Test
    fun `clustering is a partition with unique keys`() {
        val random = Random(SEED)
        repeat(ROUNDS) { round ->
            val items = List(random.nextInt(0, 30)) { i ->
                news(
                    "r$round-$i",
                    courseId = listOf(null, "", "c1", "c2", "c3").random(random),
                    mkdate = random.nextLong(0, 20),
                    isRead = random.nextBoolean(),
                )
            }
            val clusters = cluster(*items.toTypedArray())

            assertEquals(items.map { it.id }.sorted(), clusters.flatMap { it.items }.map { it.id }.sorted())
            assertEquals(clusters.size, clusters.map { it.id }.toSet().size)
            clusters.forEach { c -> assertEquals(1, c.items.map { it.courseId?.ifBlank { null } }.toSet().size) }
            val newest = clusters.filterNot { it.isGlobal }.map { c -> c.items.maxOf { it.mkdate } }
            assertEquals(newest.sortedDescending(), newest)
        }
    }

    @Test
    @Timeout(value = 20, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun `the visible text of a never-closed tag soup is found in linear time`() {
        listOf("<", "<a", "<p class=\"x").forEach { unit ->
            val body = unit.repeat(HOSTILE_SIZE / unit.length)
            val started = System.nanoTime()
            visibleText(body)
            val millis = (System.nanoTime() - started) / 1_000_000
            assertTrue(millis < 1_000, "'$unit' took $millis ms")
        }
    }

    @Test
    fun `the search sees the text a reader sees`() {
        assertEquals("Raum „A“ …", visibleText("<!-- HTML --><style>p{}</style><p>Raum &bdquo;A&ldquo; &hellip;</p>"))
    }

    @Test
    fun `the search uses the precomputed body text`() {
        val items = listOf(news("a", courseId = null, mkdate = 1).copy(content = "<p>Raum</p>"))

        assertEquals(mapOf("a" to "Raum"), searchableBodies(items))
        assertEquals(listOf("a"), filterAnnouncements(items, "Klausur", titles, mapOf("a" to "Klausur")).map { it.id })
        assertEquals(emptyList<Announcement>(), filterAnnouncements(items, "Raum", titles, mapOf("a" to "")))
    }

    private fun cluster(vararg items: Announcement) =
        clusterAnnouncements(items.toList(), titles, globalTitle = "Hochschulweit", unknownTitle = "Unbekannt")

    private fun news(
        id: String,
        courseId: String?,
        mkdate: Long,
        isRead: Boolean = false,
    ) = Announcement(
        id = id,
        title = "Titel",
        content = "Text",
        mkdate = mkdate,
        expire = null,
        authorId = null,
        courseId = courseId,
        orgId = "org",
        isRead = isRead,
    )

    private companion object {
        const val SEED = 20_260_926L
        const val ROUNDS = 500
        const val HOSTILE_SIZE = 64 * 1_024
    }
}
