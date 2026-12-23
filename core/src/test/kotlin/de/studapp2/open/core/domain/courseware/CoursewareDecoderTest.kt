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
        assertEquals(HeadlineStyle.BigIconBefore, headline.style)
        assertEquals(HeadlineBackground.Solid("#28497c"), headline.background)
        assertEquals("learnmodule", headline.icon)
        val keyPoint = page.blocks[2] as CoursewareBlock.KeyPoint
        assertEquals("#d60000", keyPoint.color, "legacy name `red`")
        assertEquals("exclaim-circle", keyPoint.icon)
        val typewriter = page.blocks[8] as CoursewareBlock.Typewriter
        assertEquals(TypewriterFont.Typewriter, typewriter.font)
        assertEquals(100, typewriter.characterDelayMillis)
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
        assertTrue(blocks[8] is CoursewareBlock.Gallery)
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
        assertEquals(TimelineDateFormat.Date, timeline.dateFormat)
        assertEquals("#28497c", timeline.items.first().color)
        assertEquals("info", timeline.items.first().icon)
        assertTrue(list[1] is CoursewareBlock.Confirm)
        assertEquals(
            listOf("Chart", "DialogCards", "ImageMap", "Comparison", "Canvas", "Unsupported"),
            list.subList(2, 8).map { it::class.simpleName },
        )
        assertEquals("lti", list[7].type)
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
    fun `a timeline without sort keeps the author's order`() {
        val kept = decode(
            "timeline",
            """{"items":[{"date":"1945-01-01","title":"B"},{"date":"1936-01-01","title":"A"}]}""",
        ) as CoursewareBlock.Timeline
        assertEquals(listOf("B", "A"), kept.items.map { it.title })
    }

    @Test
    fun `headline backgrounds`() {
        fun background(payload: String) = (decode("headline", payload) as CoursewareBlock.Headline).background
        assertEquals(
            HeadlineBackground.Picture(FILE, "#aabbcc"),
            background(
                """{"title":"T","background_type":"image","background_image_id":"$FILE","background_color":"#ABC"}""",
            ),
        )
        assertEquals(
            HeadlineBackground.Solid("#28497c"),
            background(
                """{"title":"T","background_type":"image","background_image_id":"$FILE",
                   "background_image_type":"stock-images"}""",
            ),
        )
        assertEquals(
            HeadlineBackground.Solid("#28497c"),
            background("""{"title":"T","background_type":"image","background_image_id":"../x"}"""),
        )
        assertEquals(
            HeadlineBackground.Gradient("color-blue"),
            background("""{"title":"T","background_type":"gradient","gradient":""}"""),
        )
        assertEquals(HeadlineBackground.Solid("#28497c"), background("""{"title":"T","background_color":"url(x)"}"""))
    }

    @Test
    fun `unknown headline values fall back to the defaults`() {
        val headline = decode(
            "headline",
            """{"title":"T","style":"spiral","height":"huge","text_color":"red; x","icon":"../../etc/passwd"}""",
        )
        assertEquals(CoursewareBlock.Headline("1", "T", "T", "", ""), headline)
    }

    @Test
    fun `key point colours from the palette, legacy names and unknown ones`() {
        fun color(value: String) =
            (decode("key-point", """{"text":"x","color":"$value"}""") as CoursewareBlock.KeyPoint).color
        assertEquals("#008512", color("studip-green"))
        assertEquals("#636a71", color("grey"))
        assertEquals("#f26e00", color("pumpkin"))
        assertEquals("#000000", color("nonsense"), "the web shows unknown colours black")
    }

    @Test
    fun `typewriter speeds and sizes`() {
        fun typewriter(payload: String) = decode("typewriter", payload) as CoursewareBlock.Typewriter
        assertEquals(200, typewriter("""{"text":"x","speed":"0"}""").characterDelayMillis)
        assertEquals(25, typewriter("""{"text":"x","speed":"9"}""").characterDelayMillis)
        assertEquals(2f, typewriter("""{"text":"x","size":"size-huge"}""").scale)
        assertEquals(TypewriterFont.Georgia, typewriter("""{"text":"x","font":"font-georgia"}""").font)
        assertEquals(TypewriterFont.Standard, typewriter("""{"text":"x","font":"comic-sans"}""").font)
    }

    @Test
    fun `charts keep kind, colours and numbers, and drop values that are none`() {
        val chart = decode(
            "chart",
            """{"label":"Wahl","type":"doughnut","content":[{"label":"SPD","value":"25.7","color":"red"},
               {"label":"CDU","value":-8.8,"color":"black"},{"label":"x","value":"viel","color":"red"},
               {"label":"y","value":"1","color":"pink"}]}""",
        ) as CoursewareBlock.Chart
        assertEquals("Wahl", chart.heading)
        assertEquals(ChartKind.Doughnut, chart.kind)
        assertEquals(
            listOf(
                ChartEntry("SPD", 25.7, "#c0392b"),
                ChartEntry("CDU", -8.8, "#000000"),
                ChartEntry("y", 1.0, "#3498db"),
            ),
            chart.entries,
        )
        assertTrue(decode("chart", """{"content":[]}""") is CoursewareBlock.Unsupported)
    }

    @Test
    fun `a gallery keeps only pictures with valid ids`() {
        val gallery = decode(
            "gallery",
            """{"layout":"grid","show_filenames":"true","files":[
               {"id":"$FILE","attributes":{"name":"mond.jpg","mime-type":"image/jpeg","description":"Vollmond"}},
               {"id":"../x","attributes":{"name":"x.jpg","mime-type":"image/jpeg"}},
               {"id":"${"c".repeat(32)}","attributes":{"name":"a.pdf","mime-type":"application/pdf"}}]}""",
        ) as CoursewareBlock.Gallery
        assertTrue(gallery.grid)
        assertTrue(gallery.showsNames)
        assertEquals(listOf(GalleryPicture(FILE, "mond.jpg", "Vollmond")), gallery.pictures)
        assertTrue(decode("gallery", """{"folder_id":"x"}""") is CoursewareBlock.Unsupported)
    }

    @Test
    fun `before and after compare only pictures from the file store`() {
        assertEquals(
            CoursewareBlock.Comparison("1", "T", FILE, FILE),
            decode(
                "before-after",
                """{"before_source":"studip","before_file_id":"$FILE",
                   "after_source":"studip","after_file_id":"$FILE"}""",
            ),
        )
        assertTrue(
            decode(
                "before-after",
                """{"before_source":"web","before_web_url":"https://x.example/a.jpg","after_source":"web"}""",
            ) is CoursewareBlock.Unsupported,
        )
    }

    @Test
    fun `image map areas, targets and colours`() {
        val map = decode(
            "image-map",
            """{"file_id":"$FILE","shapes":[
               {"type":"rect","data":{"X":"526","Y":953,"width":"100","height":"30","color":"white",
                "text":"Antarktis","textcolor":"purple"},"title":"Antarktis","link_type":"external",
                "target_external":"https://de.wikipedia.org/wiki/Antarktis"},
               {"type":"arc","data":{"centerX":10,"centerY":20,"radius":5,"color":"black","text":"A"},
                "title":"Seite","link_type":"internal","target_internal":"12"},
               {"type":"ellipse","data":{"X":1,"Y":2,"radiusX":3,"radiusY":4,"color":"transparent","text":"weg"},
                "title":"Unsicher","link_type":"external","target_external":"javascript:alert(1)"},
               {"type":"rect","data":{"X":"x"},"title":"kaputt"},
               {"type":"polygon","data":{},"title":"unbekannt"}]}""",
        ) as CoursewareBlock.ImageMap
        assertEquals(
            listOf(
                ImageMapArea(
                    AreaOutline.Rect(526.0, 953.0, 100.0, 30.0),
                    "#ffffff",
                    "Antarktis",
                    "#9b59b6",
                    "Antarktis",
                    AreaTarget.External("https://de.wikipedia.org/wiki/Antarktis"),
                ),
                ImageMapArea(
                    AreaOutline.Circle(10.0, 20.0, 5.0),
                    "#000000",
                    "A",
                    "#ffffff",
                    "Seite",
                    AreaTarget.Page("12"),
                ),
                ImageMapArea(AreaOutline.Ellipse(1.0, 2.0, 3.0, 4.0), null, "", "#000000", "Unsicher", AreaTarget.None),
            ),
            map.areas,
        )
    }

    @Test
    fun `dialog cards and canvas`() {
        val cards = decode(
            "dialog-cards",
            """{"cards":[{"front_text":"Welche Mondphase?","front_file_id":"$FILE","back_text":"Halbmond",
               "back_file_id":"x"},{"front_text":"","back_text":""}]}""",
        ) as CoursewareBlock.DialogCards
        assertEquals(listOf(DialogCard("Welche Mondphase?", "Halbmond", frontImage = FILE)), cards.cards)
        assertEquals(
            CoursewareBlock.Canvas("1", "T", "Sterne", FILE),
            decode("canvas", """{"title":"Sterne","image":"true","file_id":"$FILE"}"""),
        )
        assertEquals(
            CoursewareBlock.Canvas("1", "T", "", null),
            decode("canvas", """{"image":"false","file_id":"$FILE"}"""),
        )
    }

    @Test
    fun `half-width containers pair up, every other container has its own row`() {
        fun container(id: String, width: CoursewareWidth) =
            CoursewareContainer(id, 0, CoursewareLayout.List, emptyList(), width)
        val rows = CoursewareContainer.rows(
            listOf(
                container("a", CoursewareWidth.Half),
                container("b", CoursewareWidth.Half),
                container("c", CoursewareWidth.Half),
                container("d", CoursewareWidth.Full),
                container("e", CoursewareWidth.Half),
                container("f", CoursewareWidth.HalfCenter),
                container("g", CoursewareWidth.Half),
            ),
        )
        assertEquals(
            listOf(listOf("a", "b"), listOf("c"), listOf("d"), listOf("e"), listOf("f"), listOf("g")),
            rows.map { row -> row.map { it.id } },
        )
        assertEquals(CoursewareWidth.HalfCenter, CoursewareWidth.of("half-center"))
        assertEquals(CoursewareWidth.Full, CoursewareWidth.of("third"))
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
