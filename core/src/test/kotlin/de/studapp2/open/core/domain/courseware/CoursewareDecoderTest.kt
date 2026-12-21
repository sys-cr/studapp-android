// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class CoursewareDecoderTest {

    // ── Units ───────────────────────────────────────────────────────────────

    @Test
    fun `units come with their root page in position order`() {
        val units = CoursewareFixtures.units()

        assertEquals(listOf("1", "2"), units.map { it.id })
        assertEquals("Grundlagen der Informatik", units[0].title)
        assertEquals("1", units[0].rootId)
        assertEquals("12", units[1].rootId)
        assertTrue(units[0].description!!.startsWith("Einführung"))
        assertFalse(units[0].sequentialProgression)
        assertTrue(units[1].sequentialProgression)
        assertTrue(units[0].rootCanVisit)
    }

    @Test
    fun `units are sorted by position, not by answer order`() {
        val units = CoursewareFixtures.data("units.json").reversed()
        val decoded = CoursewareDecoder.units(units, CoursewareFixtures.included("units.json"))

        assertEquals(listOf("1", "2"), decoded.map { it.id })
    }

    @Test
    fun `a unit without its root page or with an unusable root id is left out`() {
        val unit = resource(
            """{"type":"courseware-units","id":"9","attributes":{"position":0},
               "relationships":{"structural-element":{"data":{"id":"../x"}}}}""",
        )
        assertTrue(CoursewareDecoder.units(listOf(unit), emptyList()).isEmpty())
        val unit2 = resource(
            """{"type":"courseware-units","id":"9","attributes":{"position":0},
               "relationships":{"structural-element":{"data":{"type":"courseware-structural-elements","id":"5"}}}}""",
        )
        assertTrue(CoursewareDecoder.units(listOf(unit2), emptyList()).isEmpty())
    }

    // ── Elements ────────────────────────────────────────────────────────────

    @Test
    fun `task pages and locked pages are recognised`() {
        val tree = CoursewareFixtures.tree()
        val homework = tree.order.single { it.title == "Hausaufgabe" }

        assertEquals(CoursewarePurpose.Task, homework.purpose)
        assertFalse(homework.canVisit)
        assertTrue(CoursewareFixtures.tree(1).order.drop(1).none { it.canVisit })
    }

    @Test
    fun `can-visit is also read from meta, and absent means visitable`() {
        val fromMeta = CoursewareDecoder.element(
            resource(
                """{"type":"courseware-structural-elements","id":"3","attributes":{},"meta":{"can-visit":false}}""",
            ),
        )!!
        val absent = CoursewareDecoder.element(
            resource("""{"type":"courseware-structural-elements","id":"3","attributes":{}}"""),
        )!!
        assertFalse(fromMeta.canVisit)
        assertTrue(absent.canVisit)
    }

    @Test
    fun `an element with an unusable id is dropped`() {
        assertNull(CoursewareDecoder.element(resource("""{"type":"courseware-structural-elements","id":"1/2"}""")))
        assertNull(CoursewareDecoder.element(resource("""{"type":"courseware-blocks","id":"1"}""")))
    }

    @Test
    fun `the locked page still decodes – hiding it is the caller's decision`() {
        val page = CoursewareFixtures.page("element-14-locked.json")
        assertFalse(page.element.canVisit)
    }

    // ── Page ────────────────────────────────────────────────────────────────

    @Test
    fun `a page with all native block types`() {
        val page = CoursewareFixtures.page("element-2.json")
        val types = page.blocks.map { it::class.simpleName }

        assertEquals(
            listOf("Headline", "Text", "KeyPoint", "Code", "WebLink", "WebLink", "Date", "Date", "Typewriter"),
            types,
        )
        val headline = page.blocks[0] as CoursewareBlock.Headline
        assertEquals("Was ist ein Algorithmus?", headline.heading)
        assertEquals("Begriffe und Beispiele", headline.subtitle)
        val date = page.blocks[6] as CoursewareBlock.Date
        assertEquals(1_793_523_600_000L, date.epochMillis)
        assertTrue(date.countdown)
        assertFalse((page.blocks[7] as CoursewareBlock.Date).countdown)
        val code = page.blocks[3] as CoursewareBlock.Code
        assertEquals("python", code.language)
    }

    @Test
    fun `files, media and links of the media page`() {
        val blocks = CoursewareFixtures.page("element-3.json").blocks

        val document = blocks[0] as CoursewareBlock.File
        assertEquals(CoursewareFileKind.Document, document.kind)
        assertEquals("99690e62ae1330ff96cf7b220b07939f", document.fileId)
        // downloadable "false": shown in the web instead.
        assertTrue(blocks[1] is CoursewareBlock.Unsupported)
        val download = blocks[2] as CoursewareBlock.File
        assertEquals("Abgabe bis Freitag", download.info)
        assertEquals(CoursewareFileKind.Audio, (blocks[3] as CoursewareBlock.File).kind)
        assertEquals(CoursewareWebKind.Audio, (blocks[4] as CoursewareBlock.WebLink).kind)
        assertEquals(CoursewareFileKind.Video, (blocks[5] as CoursewareBlock.File).kind)
        assertEquals(CoursewareWebKind.Video, (blocks[6] as CoursewareBlock.WebLink).kind)
        val folder = blocks[7] as CoursewareBlock.Folder
        assertTrue(folder.files.isNotEmpty())
        assertEquals("ansage.m4a", folder.files.first().name)
        assertEquals(18_551L, folder.files.first().size)
        assertTrue(blocks[8] is CoursewareBlock.Unsupported) // gallery
        val embed = blocks[9] as CoursewareBlock.WebLink
        assertEquals(CoursewareWebKind.Embed, embed.kind)
        assertEquals("youtube", embed.provider)
        assertEquals(CoursewareWebKind.Iframe, (blocks[10] as CoursewareBlock.WebLink).kind)
        // submit_user_id "true": the web only.
        assertTrue(blocks[11] is CoursewareBlock.Unsupported)
    }

    @Test
    fun `accordion and tabs keep their sections, hidden blocks are left out`() {
        val page = CoursewareFixtures.page("element-4.json")

        assertEquals(
            listOf(CoursewareLayout.Accordion, CoursewareLayout.Tabs, CoursewareLayout.List),
            page.containers.map { it.layout },
        )
        assertEquals(listOf("Grundbegriffe", "Beispiele"), page.containers[0].sections.map { it.name })
        assertEquals(listOf("Theorie", "Praxis"), page.containers[1].sections.map { it.name })
        val list = page.containers[2].sections.single().blocks
        assertEquals(9, list.size)
        assertTrue(list.none { it.id == "37" })
        val timeline = list[0] as CoursewareBlock.Timeline
        assertEquals(listOf("Turingmaschine", "Von-Neumann-Architektur"), timeline.items.map { it.title })
        assertTrue(list[1] is CoursewareBlock.Confirm)
        assertEquals(
            listOf("chart", "dialog-cards", "image-map", "before-after", "canvas", "lti"),
            list.subList(2, 8).map { (it as CoursewareBlock.Unsupported).type },
        )
        assertTrue(list[8] is CoursewareBlock.Blubber)
        assertNull((list[8] as CoursewareBlock.Blubber).threadId)
    }

    @Test
    fun `block order follows the sections, missing blocks follow by position`() {
        val page = CoursewareDecoder.page(
            resource("""{"type":"courseware-structural-elements","id":"1","attributes":{"title":"P"}}"""),
            listOf(
                resource(
                    """{"type":"courseware-containers","id":"1","attributes":{"position":0,"container-type":"list",
                       "payload":{"sections":[{"name":"","blocks":["3",1]}]}},
                       "relationships":{"structural-element":{"data":{"id":"1"}}}}""",
                ),
                block("1", position = 0),
                block("2", position = 5),
                block("3", position = 1),
                block("4", position = 2),
            ),
        )!!
        assertEquals(listOf("3", "1", "4", "2"), page.blocks.map { it.id })
    }

    @Test
    fun `more than 300 blocks are cut and counted`() {
        val blocks = (1..305).map { block(it.toString(), position = it) }
        val page = CoursewareDecoder.page(
            resource("""{"type":"courseware-structural-elements","id":"1","attributes":{}}"""),
            listOf(
                resource(
                    """{"type":"courseware-containers","id":"1","attributes":{"position":0},
                       "relationships":{"structural-element":{"data":{"id":"1"}}}}""",
                ),
            ) + blocks,
        )!!
        assertEquals(CoursewareDecoder.MAX_BLOCKS_PER_PAGE, page.blocks.size)
        assertEquals(5, page.omittedBlocks)
    }

    // ── Payload variants and fuzzing ────────────────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = ["true", "\"true\"", "1", "\"1\""])
    fun `boolean flags accept every spelling`(value: String) {
        val decoded = decode("iframe", """{"url":"https://x.example","submit_user_id":$value}""")
        assertTrue(decoded is CoursewareBlock.Unsupported)
    }

    @ParameterizedTest
    @ValueSource(strings = ["false", "\"false\"", "0", "\"0\""])
    fun `false flags in every spelling`(value: String) {
        assertTrue(decode("document", """{"file_id":"$FILE","downloadable":$value}""") is CoursewareBlock.Unsupported)
        val iframe = decode("iframe", """{"url":"https://x.example","submit_user_id":$value}""")
        assertTrue(iframe is CoursewareBlock.WebLink)
    }

    @Test
    fun `timestamp as a string of milliseconds`() {
        val date = decode("date", """{"timestamp":"1793523600000","style":"date"}""") as CoursewareBlock.Date
        assertEquals(1_793_523_600_000L, date.epochMillis)
    }

    @ParameterizedTest
    @ValueSource(
        strings = [
            "../users/me", "%2E%2E%2Fx", "abc", "99690E62AE1330FF96CF7B220B07939F",
            "99690e62ae1330ff96cf7b220b07939", "",
        ],
    )
    fun `unusable file ids make a fallback`(fileId: String) {
        assertTrue(decode("document", """{"file_id":"$fileId"}""") is CoursewareBlock.Unsupported)
        assertTrue(decode("download", """{"file_id":"$fileId"}""") is CoursewareBlock.Unsupported)
        assertTrue(decode("audio", """{"source":"studip_file","file_id":"$fileId"}""") is CoursewareBlock.Unsupported)
    }

    @Test
    fun `internal links need a numeric target`() {
        assertTrue(decode("link", """{"type":"internal","target":"5"}""") is CoursewareBlock.InternalLink)
        assertTrue(decode("link", """{"type":"internal","target":"5/../6"}""") is CoursewareBlock.Unsupported)
        assertTrue(decode("link", """{"type":"other","url":"https://x"}""") is CoursewareBlock.Unsupported)
    }

    @Test
    fun `homework folders and folder audio go to the web`() {
        assertTrue(decode("folder", """{"folder-type":"HomeworkFolder","files":[]}""") is CoursewareBlock.Unsupported)
        assertTrue(decode("audio", """{"source":"studip_folder","folder_id":"$FILE"}""") is CoursewareBlock.Unsupported)
    }

    @Test
    fun `unknown and error types become fallback rows`() {
        listOf("error", "plugin-quiz", "", "biography-goals").forEach {
            val block = decode(it, "{}")
            assertTrue(block is CoursewareBlock.Unsupported, it)
            assertEquals(it, block.type)
        }
    }

    @Test
    fun `swapped types and missing fields never throw`() {
        val swapped = """{"text":{"a":1},"file_id":[1],"items":"x","files":{}}"""
        val payloads = listOf("{}", "[]", "\"x\"", "42", "null", swapped)
        listOf(
            "text", "headline", "link", "document", "download", "audio", "video", "key-point", "code", "date",
            "typewriter", "table-of-contents", "timeline", "folder", "confirm", "blubber", "embed", "iframe",
        ).forEach { type ->
            payloads.forEach { payload -> decode(type, payload) }
        }
        val huge = "x".repeat(2_000_000)
        val text = decode("text", """{"text":"$huge"}""") as CoursewareBlock.Text
        assertEquals(huge.length, text.html.length)
    }

    @Test
    fun `timeline sort is respected`() {
        val desc = decode(
            "timeline",
            """{"sort":"desc","items":[{"date":"1936-01-01","title":"A"},{"date":"1945-01-01","title":"B"}]}""",
        ) as CoursewareBlock.Timeline
        assertEquals(listOf("B", "A"), desc.items.map { it.title })
    }

    @Test
    fun `blubber thread ids are validated`() {
        val ok = decode("blubber", """{"thread_id":"$FILE"}""") as CoursewareBlock.Blubber
        val bad = decode("blubber", """{"thread_id":"../x"}""") as CoursewareBlock.Blubber
        assertEquals(FILE, ok.threadId)
        assertNull(bad.threadId)
    }

    private fun decode(type: String, payload: String): CoursewareBlock = CoursewareDecoder.block(
        resource(
            """{"type":"courseware-blocks","id":"1",
               "attributes":{"block-type":"$type","title":"T","payload":$payload}}""",
        ),
    )

    private fun block(id: String, position: Int): JsonObject = resource(
        """{"type":"courseware-blocks","id":"$id","attributes":{"position":$position,"block-type":"text",
           "visible":true,"payload":{"text":"<p>$id</p>"}},"relationships":{"container":{"data":{"id":"1"}}}}""",
    )

    private fun resource(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

    private companion object {
        const val FILE = "99690e62ae1330ff96cf7b220b07939f"
    }
}
