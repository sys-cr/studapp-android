// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Turns Courseware JSON:API documents into the domain types.
 *
 * The decoder is lenient about shapes and strict about ids: a field of the
 * wrong type reads as missing, a boolean may come as `true`, `"true"`, `1`
 * or `"1"`, and a block whose payload cannot be used safely becomes
 * [CoursewareBlock.Unsupported]. Visibility and release dates are not
 * recomputed here; the instance decides (`can-visit`, `visible`).
 */
object CoursewareDecoder {
    /** Most blocks shown on one page; the rest is reached in the web. */
    const val MAX_BLOCKS_PER_PAGE = 300

    /** Most pages read for one tree. */
    const val MAX_TREE_PAGES = 2_000

    private const val TYPE_ELEMENT = "courseware-structural-elements"
    private const val TYPE_CONTAINER = "courseware-containers"
    private const val TYPE_BLOCK = "courseware-blocks"
    private const val TYPE_UNIT = "courseware-units"

    /** Longest gradient name kept from a payload. */
    private const val MAX_NAME = 40

    // ── Units ───────────────────────────────────────────────────────────────

    /**
     * The units of [data] with their root pages from [included], sorted by
     * `position` (the instance does not sort). A unit without a valid root
     * page in the document is left out.
     */
    fun units(data: List<JsonObject>, included: List<JsonObject>): List<CoursewareUnit> {
        val roots = included.filter { it.type == TYPE_ELEMENT }.associateBy { it.id }
        return data.filter { it.type == TYPE_UNIT && CoursewareIds.isElementId(it.id) }.mapNotNull { unit ->
            val attributes = unit.attributes
            val rootId = unit.relationId("structural-element")?.let(CoursewareIds::elementIdOrNull)
                ?: return@mapNotNull null
            val root = roots[rootId] ?: return@mapNotNull null
            val rootAttributes = root.attributes
            CoursewareUnit(
                id = unit.id!!,
                position = attributes.int("position") ?: Int.MAX_VALUE,
                rootId = rootId,
                title = rootAttributes.string("title").orEmpty().trim(),
                description = rootAttributes.obj("payload").string("description")?.trim()?.takeIf { it.isNotEmpty() },
                sequentialProgression = attributes.obj("config").flag("sequential_progression") ?: false,
                rootCanVisit = canVisit(root),
            )
        }.sortedWith(compareBy({ it.position }, { it.id.toLong() }))
    }

    // ── Tree ────────────────────────────────────────────────────────────────

    /** One page of a tree document (root or descendant), or null when its id is unusable. */
    fun element(resource: JsonObject): CoursewareElement? {
        if (resource.type != TYPE_ELEMENT) return null
        val id = CoursewareIds.elementIdOrNull(resource.id) ?: return null
        val attributes = resource.attributes
        return CoursewareElement(
            id = id,
            title = attributes.string("title").orEmpty().trim(),
            position = attributes.int("position") ?: Int.MAX_VALUE,
            parentId = resource.relationId("parent")?.let(CoursewareIds::elementIdOrNull),
            canVisit = canVisit(resource),
            purpose = when (attributes.string("purpose")) {
                "content", null -> CoursewarePurpose.Content
                "task" -> CoursewarePurpose.Task
                else -> CoursewarePurpose.Other
            },
            isLink = attributes.flag("is-link") ?: false,
        )
    }

    /**
     * The tree of [unitId] from its [root] and the `descendants` resources,
     * at most [MAX_TREE_PAGES] of them.
     */
    fun tree(unitId: String, root: CoursewareElement, descendants: List<JsonObject>, more: Boolean): CoursewareTree {
        val pages = descendants.mapNotNull(::element)
        val truncated = more || pages.size > MAX_TREE_PAGES
        return CoursewareTree(unitId, root, pages.take(MAX_TREE_PAGES), truncated)
    }

    // ── Page ────────────────────────────────────────────────────────────────

    /**
     * The page of an `include=containers,containers.blocks` document: its
     * sections by `position`, each section's blocks in the order of
     * `payload.sections[].blocks`, blocks missing there after them by
     * `position`, hidden blocks (`visible: false`) left out and at most
     * [MAX_BLOCKS_PER_PAGE] blocks in all.
     */
    fun page(data: JsonObject, included: List<JsonObject>): CoursewarePage? {
        val element = element(data) ?: return null
        val listed = data.relationIds("containers").toSet()
        val blocks = included.filter { it.type == TYPE_BLOCK && CoursewareIds.isElementId(it.id) }
        val containers = included
            .filter { it.type == TYPE_CONTAINER && CoursewareIds.isElementId(it.id) }
            .filter { it.id in listed || it.relationId("structural-element") == element.id }
            .sortedWith(compareBy({ it.attributes.int("position") ?: Int.MAX_VALUE }, { it.id!!.toLong() }))
            .map { container(it, blocks) }
        return capped(element, containers)
    }

    private fun container(resource: JsonObject, allBlocks: List<JsonObject>): CoursewareContainer {
        val id = resource.id!!
        val attributes = resource.attributes
        val own = resource.relationIds("blocks").toSet()
        val mine = allBlocks
            .filter { it.id in own || it.relationId("container") == id }
            .associateBy { it.id!! }
        val sections = attributes.obj("payload").array("sections").mapNotNull { it as? JsonObject }
        val used = HashSet<String>()
        val built = sections.map { section ->
            val ids = section.array("blocks").mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            val resources = ids.mapNotNull { blockId -> mine[blockId]?.takeIf { used.add(blockId) } }
            section.string("name").orEmpty().trim() to resources
        }.toMutableList()
        val rest = mine.values.filter { it.id !in used }
            .sortedWith(compareBy({ it.attributes.int("position") ?: Int.MAX_VALUE }, { it.id!!.toLong() }))
        if (rest.isNotEmpty()) {
            if (built.isEmpty()) {
                built += "" to rest
            } else {
                val (name, last) = built.last()
                built[built.lastIndex] = name to (last + rest)
            }
        }
        val layout = when (attributes.string("container-type")) {
            "accordion" -> CoursewareLayout.Accordion
            "tabs" -> CoursewareLayout.Tabs
            else -> CoursewareLayout.List
        }
        return CoursewareContainer(
            id = id,
            position = attributes.int("position") ?: Int.MAX_VALUE,
            layout = layout,
            sections = built.map { (name, resources) ->
                CoursewareSection(name, resources.filter { it.attributes.flag("visible") != false }.map(::block))
            },
            width = CoursewareWidth.of(attributes.obj("payload").string("colspan")),
        )
    }

    private fun capped(element: CoursewareElement, containers: List<CoursewareContainer>): CoursewarePage {
        var budget = MAX_BLOCKS_PER_PAGE
        var omitted = 0
        val kept = containers.map { container ->
            container.copy(
                sections = container.sections.map { section ->
                    val take = section.blocks.size.coerceAtMost(budget)
                    omitted += section.blocks.size - take
                    budget -= take
                    section.copy(blocks = section.blocks.take(take))
                },
            )
        }
        return CoursewarePage(element, kept, omitted)
    }

    // ── Blocks ──────────────────────────────────────────────────────────────

    /** One block resource; anything unusable becomes [CoursewareBlock.Unsupported]. */
    fun block(resource: JsonObject): CoursewareBlock {
        val id = resource.id.orEmpty()
        val attributes = resource.attributes
        val type = attributes.string("block-type").orEmpty()
        val title = attributes.string("title").orEmpty().trim()
        val payload = attributes.obj("payload")
        val unsupported = CoursewareBlock.Unsupported(id, type, title)
        return BLOCKS[type]?.invoke(BlockInput(id, type, title, payload)) ?: unsupported
    }

    private class BlockInput(val id: String, val type: String, val title: String, val payload: JsonObject)

    private val BLOCKS: Map<String, (BlockInput) -> CoursewareBlock?> = mapOf(
        "text" to { b -> b.payload.string("text")?.let { CoursewareBlock.Text(b.id, b.title, it) } },
        "headline" to ::headline,
        "link" to ::link,
        "document" to { b ->
            // Viewers on the phone always offer sharing and saving; a document the
            // lecturers marked as not downloadable is shown in the web instead.
            if (b.payload.flag("downloadable") == false) null else file(b, CoursewareFileKind.Document, "")
        },
        "download" to { b -> file(b, CoursewareFileKind.Download, b.payload.string("info").orEmpty()) },
        "audio" to { b ->
            when (b.payload.string("source")) {
                "studip_file" -> file(b, CoursewareFileKind.Audio, "")
                "web" -> web(b, CoursewareWebKind.Audio, b.payload.string("web_url"))
                else -> null
            }
        },
        "video" to { b ->
            when (b.payload.string("source")) {
                "studip" -> file(b, CoursewareFileKind.Video, "")
                "web" -> web(b, CoursewareWebKind.Video, b.payload.string("web_url"))
                else -> null
            }
        },
        "key-point" to { b ->
            b.payload.string("text")?.let {
                CoursewareBlock.KeyPoint(
                    b.id,
                    b.title,
                    it.trim(),
                    icon = CoursewareIcon.name(b.payload.string("icon")),
                    color = paletteColor(b.payload.string("color")) ?: "#000000",
                )
            }
        },
        "code" to { b ->
            b.payload.string("content")?.let {
                CoursewareBlock.Code(b.id, b.title, it, b.payload.string("lang").orEmpty().trim())
            }
        },
        "date" to { b ->
            b.payload.long("timestamp")?.let {
                CoursewareBlock.Date(b.id, b.title, it, countdown = b.payload.string("style") == "countdown")
            }
        },
        "typewriter" to ::typewriter,
        "table-of-contents" to { b ->
            CoursewareBlock.TableOfContents(b.id, b.title, b.payload.string("title").orEmpty().trim())
        },
        "timeline" to ::timeline,
        "chart" to { b -> CoursewareInteractiveDecoder.chart(b.id, b.title, b.payload) },
        "gallery" to { b -> CoursewareInteractiveDecoder.gallery(b.id, b.title, b.payload) },
        "dialog-cards" to { b -> CoursewareInteractiveDecoder.dialogCards(b.id, b.title, b.payload) },
        "before-after" to { b -> CoursewareInteractiveDecoder.beforeAfter(b.id, b.title, b.payload) },
        "image-map" to { b -> CoursewareInteractiveDecoder.imageMap(b.id, b.title, b.payload) },
        "canvas" to { b -> CoursewareInteractiveDecoder.canvas(b.id, b.title, b.payload) },
        "folder" to ::folder,
        "confirm" to { b -> CoursewareBlock.Confirm(b.id, b.title, b.payload.string("text").orEmpty().trim()) },
        "blubber" to { b ->
            CoursewareBlock.Blubber(b.id, b.title, b.payload.string("thread_id")?.takeIf(CoursewareIds::isFileId))
        },
        "embed" to { b ->
            web(b, CoursewareWebKind.Embed, b.payload.string("url"), b.payload.string("source")?.trim())
        },
        "iframe" to { b ->
            // With the person's id appended the page would learn who reads; the
            // web does that with the person's consent, the app does not.
            b.takeUnless { it.payload.flag("submit_user_id") == true }
                ?.let { web(it, CoursewareWebKind.Iframe, it.payload.string("url")) }
        },
    )

    private fun link(b: BlockInput): CoursewareBlock? {
        val label = b.payload.string("title").orEmpty().trim()
        return when (b.payload.string("type")) {
            "internal" -> CoursewareIds.elementIdOrNull(b.payload.string("target"))
                ?.let { CoursewareBlock.InternalLink(b.id, b.title, label, it) }
            "external" -> web(b, CoursewareWebKind.Link, b.payload.string("url"))
            else -> null
        }
    }

    private fun file(b: BlockInput, kind: CoursewareFileKind, info: String): CoursewareBlock? {
        val fileId = CoursewareIds.fileIdOrNull(b.payload.string("file_id")) ?: return null
        val label = b.payload.string("title").orEmpty().trim()
        return CoursewareBlock.File(b.id, b.type, b.title, kind, label, info.trim(), fileId)
    }

    private fun web(b: BlockInput, kind: CoursewareWebKind, url: String?, provider: String? = null): CoursewareBlock? {
        val address = url?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val label = b.payload.string("title").orEmpty().trim()
        val name = provider?.takeIf { it.isNotEmpty() }
        return CoursewareBlock.WebLink(b.id, b.type, b.title, kind, label, address, name)
    }

    private fun headline(b: BlockInput): CoursewareBlock? {
        val background = headlineBackground(b.payload)
        return CoursewareBlock.Headline(
            b.id,
            b.title,
            heading = b.payload.string("title").orEmpty().trim(),
            subtitle = b.payload.string("subtitle").orEmpty().trim(),
            secondSubtitle = b.payload.string("second_subtitle").orEmpty().trim(),
            style = HeadlineStyle.of(b.payload.string("style")),
            height = HeadlineHeight.of(b.payload.string("height")),
            background = background,
            textColor = CoursewarePalette.hex(b.payload.string("text_color")) ?: "#ffffff",
            textBackgroundColor = CoursewarePalette.hex(b.payload.string("text_background_color")) ?: "#000000",
            icon = CoursewareIcon.name(b.payload.string("icon")),
        ).takeIf { it.heading.isNotEmpty() || it.subtitle.isNotEmpty() || it.secondSubtitle.isNotEmpty() }
    }

    private fun headlineBackground(payload: JsonObject): HeadlineBackground {
        val color = CoursewarePalette.hex(payload.string("background_color")) ?: CoursewarePalette.STUDIP_BLUE
        // Stock images are no file refs; they keep the colour.
        val picture = CoursewareIds.fileIdOrNull(payload.string("background_image_id"))
            ?.takeIf { payload.string("background_image_type") != "stock-images" }
        val gradient = payload.string("gradient")?.trim()?.takeIf { it.isNotEmpty() }?.take(MAX_NAME)
        return when (payload.string("background_type")) {
            "gradient" -> HeadlineBackground.Gradient(gradient ?: "color-blue")
            "image" -> picture?.let { HeadlineBackground.Picture(it, color) } ?: HeadlineBackground.Solid(color)
            "structural-element-image" -> HeadlineBackground.Solid(CoursewarePalette.STUDIP_BLUE)
            else -> HeadlineBackground.Solid(color)
        }
    }

    private fun typewriter(b: BlockInput): CoursewareBlock? {
        val text = b.payload.string("text") ?: return null
        val speed = b.payload.string("speed")?.trim()?.toIntOrNull() ?: 1
        return CoursewareBlock.Typewriter(
            b.id,
            b.title,
            text.trim(),
            font = TypewriterFont.of(b.payload.string("font")),
            scale = TypewriterFont.SCALES[b.payload.string("size")] ?: 1f,
            characterDelayMillis = TypewriterFont.DELAYS[speed.coerceIn(0, TypewriterFont.DELAYS.lastIndex)],
        )
    }

    private fun timeline(b: BlockInput): CoursewareBlock {
        val items = b.payload.array("items").mapNotNull { it as? JsonObject }.map { item ->
            CoursewareTimelineItem(
                date = item.string("date").orEmpty().trim(),
                time = item.string("time").orEmpty().trim(),
                title = item.string("title").orEmpty().trim(),
                description = item.string("description").orEmpty().trim(),
                color = paletteColor(item.string("color")) ?: CoursewarePalette.STUDIP_BLUE,
                icon = CoursewareIcon.name(item.string("icon")),
            )
        }
        val ascending = items.sortedWith(compareBy({ it.date }, { it.time }))
        // `none` keeps the order the author entered, as in the web.
        val sorted = when (b.payload.string("sort")) {
            "asc" -> ascending
            "desc" -> ascending.asReversed()
            else -> items
        }
        return CoursewareBlock.Timeline(b.id, b.title, sorted, TimelineDateFormat.of(b.payload.string("dateformat")))
    }

    /** A palette class name or a hex value as `#rrggbb`, or null. */
    private fun paletteColor(value: String?): String? = CoursewarePalette.named(value) ?: CoursewarePalette.hex(value)

    private fun folder(b: BlockInput): CoursewareBlock? {
        // Homework folders collect submissions; handing one in happens in the web.
        if (b.payload.string("folder-type") == "HomeworkFolder") return null
        val files = b.payload.array("files").mapNotNull { it as? JsonObject }.mapNotNull { file ->
            val id = CoursewareIds.fileIdOrNull(file.string("id")) ?: return@mapNotNull null
            val attributes = file.obj("attributes")
            CoursewareFolderFile(
                id = id,
                name = attributes.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null,
                mimeType = attributes.string("mime-type"),
                size = attributes.long("filesize"),
            )
        }
        return CoursewareBlock.Folder(b.id, b.title, b.payload.string("title").orEmpty().trim(), files)
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    /** `can-visit` from the attributes or, as older answers carry it, from `meta`; absent means visitable. */
    private fun canVisit(resource: JsonObject): Boolean =
        resource.attributes.flag("can-visit") ?: (resource["meta"] as? JsonObject).flag("can-visit") ?: true

    private val JsonObject.type: String? get() = (this["type"] as? JsonPrimitive)?.contentOrNull
    private val JsonObject.id: String? get() = (this["id"] as? JsonPrimitive)?.contentOrNull
    private val JsonObject.attributes: JsonObject get() = obj("attributes")

    private fun JsonObject.relation(name: String): JsonElement? =
        ((this["relationships"] as? JsonObject)?.get(name) as? JsonObject)?.get("data")

    private fun JsonObject.relationId(name: String): String? =
        ((relation(name) as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.relationIds(name: String): List<String> = (relation(name) as? JsonArray).orEmpty()
        .mapNotNull { ((it as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull }

    private fun JsonObject?.obj(key: String): JsonObject = (this?.get(key) as? JsonObject) ?: EMPTY

    private fun JsonObject?.array(key: String): JsonArray = (this?.get(key) as? JsonArray) ?: JsonArray(emptyList())

    /** A string value; numbers count as their text, objects, arrays and null do not. */
    private fun JsonObject?.string(key: String): String? {
        val value = this?.get(key) as? JsonPrimitive ?: return null
        return if (value is JsonNull) null else value.contentOrNull
    }

    private fun JsonObject?.long(key: String): Long? {
        val value = this?.get(key) as? JsonPrimitive ?: return null
        return value.longOrNull ?: value.doubleOrNull?.takeIf { it.isFinite() }?.toLong()
    }

    private fun JsonObject?.int(key: String): Int? = long(key)?.takeIf { it in Int.MIN_VALUE..Int.MAX_VALUE }?.toInt()

    /** `true`/`false`, `"true"`/`"false"`, `1`/`0` and `"1"`/`"0"`; anything else is unknown. */
    private fun JsonObject?.flag(key: String): Boolean? {
        val value = this?.get(key) as? JsonPrimitive ?: return null
        if (value is JsonNull) return null
        value.booleanOrNull?.let { return it }
        return when (value.contentOrNull?.trim()?.lowercase()) {
            "true", "1" -> true
            "false", "0" -> false
            else -> null
        }
    }

    private val EMPTY = JsonObject(emptyMap())
}
