// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import android.app.Application
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneOffset

/** The data-export PDF: sections as on iOS, nothing beyond the JSON, flowing pages, page progress. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, qualifiers = "de")
class DataExportPdfTest {

    private val context: Application = ApplicationProvider.getApplicationContext()

    private fun document(json: String = EXPORT_JSON) =
        buildExportPdfDocument(context, JSONObject(json), Instant.parse("2026-10-01T10:00:00Z"), ZoneOffset.UTC)

    @Test
    fun `sections come in the iOS order, then what only Android stores`() {
        assertEquals(
            listOf(
                "Profil", "Eingeschriebene Veranstaltungen", "Nachrichten", "Geöffnete Dateien", "Blubber-Chats",
                "Forumsbeiträge", "App-Einstellungen", "Ankündigungen", "Termine", "Stundenplan", "Dateien und Ordner",
                "Noch nicht gesendete Chat-Nachrichten", "Ausgeblendete Personen", "Offene Anmeldungen",
                "Anmeldung",
            ),
            document().sections.map { it.title },
        )
    }

    @Test
    fun `the cover names the university, counts each section and lists every exclusion`() {
        val doc = document()

        assertEquals(
            listOf("Hochschule" to "Uni Beispiel", "Hochschul-Kennung" to "org"),
            doc.cover.facts.map { it.label to it.value },
        )
        assertEquals(doc.sections.map { it.title to it.cards.size }, doc.cover.totals)
        assertEquals(2, doc.cover.totals.single { it.first == "Dateien und Ordner" }.second)
        assertEquals(EXPORT_PDF_EXCLUSIONS.size, doc.cover.exclusions.size)
    }

    @Test
    fun `long texts the JSON holds stay out of the PDF`() {
        val values = document().sections.flatMap { section ->
            section.cards.flatMap { card -> listOf(card.title) + card.rows.map { it.value } }
        }

        listOf("Worum es geht", "Der volle Text", "Raum und Ablauf", "Hallo zusammen", "Aufgabe 2b").forEach { text ->
            assertFalse("$text leaked into the PDF", values.any { text in it })
        }
    }

    @Test
    fun `entries are readable – localized times, weekdays, yes and no, sizes`() {
        val doc = document()
        fun card(section: String) = doc.sections.single { it.title == section }.cards.first()
        fun value(section: String, label: String) = card(section).rows.single { it.label == label }.value

        assertEquals("ja", value("Nachrichten", "Gelesen"))
        assertEquals("nicht gespeichert (nur in Stud.IP)", value("Nachrichten", "Inhalt"))
        assertTrue(value("Stundenplan", "Zeit").startsWith("Dienstag 08:15"))
        assertEquals("Privater Chat", value("Blubber-Chats", "Art"))
        assertEquals("1", value("Blubber-Chats", "Gespeicherte Nachrichten"))
        assertEquals("c1", value("Forumsbeiträge", "Veranstaltungs-ID"))
        assertEquals("1", value("Forumsbeiträge", "Gespeicherte Beiträge"))
        assertEquals("1", value("Forumsbeiträge", "Davon von dir"))
        assertEquals("nein", value("App-Einstellungen", "Mitteilungen"))
        assertEquals("c1", value("App-Einstellungen", "Angepinnte Veranstaltungen"))
        val opened = value("Geöffnete Dateien", "Zuletzt geöffnet")
        assertTrue(opened, opened.contains("2026"))
        val file = doc.sections.single { it.title == "Dateien und Ordner" }.cards[1]
        assertEquals("Datei", file.rows.single { it.label == "Art" }.value)
        assertTrue(file.rows.any { it.label == "Größe" })
    }

    @Test
    fun `the draft of a new chat stands with the unsent messages`() {
        val json = """{"chatDraft":{"text":"Treffen wir uns?","people":[{"id":"u2","title":"Lena Testfeld"}]}}"""

        val card = document(json).sections.single { it.title == "Noch nicht gesendete Chat-Nachrichten" }.cards.single()

        assertEquals("Treffen wir uns?", card.title)
        assertEquals(
            listOf("Status" to "Entwurf eines neuen Chats", "Personen" to "Lena Testfeld"),
            card.rows.map { it.label to it.value },
        )
    }

    @Test
    fun `an empty export still has every section and only the creation fact`() {
        val doc = document("{}")

        assertEquals(15, doc.sections.size)
        assertTrue(doc.sections.all { it.cards.isEmpty() })
        assertTrue(doc.cover.facts.isEmpty())
    }

    @Test
    fun `lines break between words and inside a word only when it is wider than the line`() {
        val paint = Paint().apply { textSize = 10f }
        val width = paint.measureText("Analysis und")

        assertEquals(
            listOf("Analysis und", "Lineare", "Algebra"),
            wrapText("Analysis und Lineare Algebra", paint, width),
        )
        val long = "x".repeat(200)
        val parts = wrapText(long, paint, width)
        assertTrue(parts.size > 1)
        assertEquals(long, parts.joinToString(""))
    }

    @Test
    fun `sections flow on and a page breaks only when the next block no longer fits`() {
        val header = ExportPdfBlock.SectionHeader("A", "a")
        val card = ExportPdfBlock.Card(ExportPdfCard("x", emptyList()))
        val blocks = listOf(header, card, ExportPdfBlock.SectionHeader("B", "b"), card, card)
        val heights = mapOf<ExportPdfBlock, Float>(header to 30f, card to 30f)

        val pages = paginate(blocks, budget = 160f) { heights[it] ?: 30f }

        // 30 + (6+30) = 66; heading B (14+30) follows on the same page, its card (6+30)
        // makes 146; the last card (182) no longer fits.
        assertEquals(listOf(4, 1), pages.map { it.size })
    }

    @Test
    fun `a heading does not end a page without the block after it`() {
        val card = ExportPdfBlock.Card(ExportPdfCard("x", emptyList()))
        val header = ExportPdfBlock.SectionHeader("B", "b")

        val pages = paginate(listOf(card, card, header, card), budget = 120f) { 30f }

        // card 30, card 36 = 66; header (14+30) fits alone at 110 but not with its card (146).
        assertEquals(listOf(listOf(card, card), listOf(header, card)), pages)
    }

    @Test
    fun `a block taller than a page gets a page of its own`() {
        val small = ExportPdfBlock.Card(ExportPdfCard("s", emptyList()))
        val big = ExportPdfBlock.Card(ExportPdfCard("b", emptyList()))

        val pages = paginate(listOf(small, big, small), budget = 100f) { if (it == big) 500f else 20f }

        assertEquals(listOf(listOf(small), listOf(big), listOf(small)), pages)
    }

    @Test
    fun `the cover starts the document and the sections start on a new page`() {
        val style = ExportPdfStyle(context)
        val pages = layoutExportPdf(context, document(), style)

        assertTrue(pages.first().first() is ExportPdfBlock.CoverTitle)
        val firstSection = pages.indexOfFirst { page -> page.any { it is ExportPdfBlock.SectionHeader } }
        assertTrue(pages[firstSection].first() is ExportPdfBlock.SectionHeader)
        assertTrue(pages.take(firstSection).flatten().none { it is ExportPdfBlock.SectionHeader })
        pages.forEach { page ->
            val used = page.foldIndexed(0f) { i, sum, block ->
                sum + gapBefore(block, page.getOrNull(i - 1)) + block.draw(null, 0f, style)
            }
            assertTrue("page overflows: $used", used <= PDF_CONTENT_BUDGET || page.size == 1)
        }
    }

    @Test
    fun `progress is reported after each page and ends at the whole`() = runBlocking {
        val drawn = mutableListOf<Int>()
        val progress = mutableListOf<Float>()

        forEachPageWithProgress(4, { progress += it }) { drawn += it }

        assertEquals(listOf(0, 1, 2, 3), drawn)
        assertEquals(listOf(0.25f, 0.5f, 0.75f, 1f), progress)
    }

    internal companion object {
        /** Shaped like the privacy view model's export. */
        val EXPORT_JSON = """
            {"export":"Local data export","organization":"org",
             "profile":{"username":"dev","fullName":"Dev Student","email":"dev@example.org"},
             "courses":[{"id":"c1","title":"Analysis I","detail":"Grundlagen","description":"Worum es geht"}],
             "announcements":[{"id":"a1","title":"Klausur","detail":"2026-09-01T08:00:00Z","content":"Der volle Text","courseId":"c1"}],
             "events":[{"id":"e1","title":"Vorlesung","detail":"HS 1","start":"2026-09-02T08:15:00Z","end":"2026-09-02T09:45:00Z","description":"Raum und Ablauf"}],
             "messages":[{"id":"m1","title":"Sprechstunde","detail":"Prof. Beispiel","receivedAt":"2026-09-03T12:00:00Z","read":"true"}],
             "openedFiles":[{"id":"d1","title":"Skript.pdf","detail":"2026-09-04T09:00:00Z · application/pdf"}],
             "folders":[{"id":"f1","title":"Skripte","courseId":"c1"}],
             "files":[{"id":"d1","title":"Skript.pdf","detail":"application/pdf · 1024 B · 2026-09-01T00:00:00Z","courseId":"c1","folderId":"f1"}],
             "schedule":[{"id":"s1","title":"Analysis I","detail":"tuesday 08:15–09:45","location":"HS 1"}],
             "unsentChatMessages":[{"id":"o1","title":"Mein eigener Text","detail":"2026-09-05T10:00:00Z · Pending","channel":"t1"}],
             "hiddenPeople":[{"id":"u-x","title":"Person X","detail":"2026-09-06T10:00:00Z"}],
             "pendingEnrolments":[{"id":"c9","title":"Warteliste Statistik","detail":"2026-09-20T08:00:00Z","lastCheckedAt":"2026-10-01T06:00:00Z"}],
             "session":{"organization":"org","organizationName":"Uni Beispiel","apiUrl":"https://uni.example/jsonapi.php/v1","signedInAt":"2026-09-01T07:00:00Z","lastForegroundAt":"2026-10-01T09:00:00Z"},
             "chats":[{"id":"t1","name":"Lerngruppe","kind":"private","readUpTo":1790000000,"messages":[{"id":"x","author":"A","createdAt":1,"text":"Hallo zusammen"}]}],
             "forum":[{"id":"d1","title":"Frage zu Blatt 3","courseId":"c1","createdAt":"2026-09-07T10:00:00Z","postings":[{"id":"p1","author":"Kim Beispiel","createdAt":"2026-09-07T10:00:00Z","own":true,"text":"Hat jemand Aufgabe 2b?"}]}],
             "settings":{"pinnedCourseIds":["c1"],"homeWidgets":["mensa:hidden"],"favoriteCanteenId":42,"theme":"System","colorScheme":"forest","followStudIpLanguage":false,"backgroundSyncEnabled":true,"notificationsEnabled":false,"sessionRemindersEnabled":true,"sessionReminderLeadMinutes":30,"lowBarrierMode":false},
             "notIncluded":["…"]}
        """.trimIndent()
    }
}
