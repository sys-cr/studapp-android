// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain.courseware

import de.studapp2.open.core.domain.ExternalLinkSanitizer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.math.abs

/*
 * The blocks that show pictures or data in their own way: chart, gallery,
 * dialog cards, before/after comparison, image map and the canvas's
 * background. Values follow the block types' payloads (`getPayload()` of
 * Gallery and DialogCards adds the folder's files and the cards' files).
 * Pictures are file refs of the instance; anything on another server stays
 * a link and is never loaded. Same rules as the iOS `CoursewareInteractive`.
 */

/** How a chart draws its values. */
enum class ChartKind(val key: String) {
    Bar("bar"),
    HorizontalBar("horizontalBar"),
    Line("line"),
    Pie("pie"),
    Doughnut("doughnut"),
    PolarArea("polarArea"),
    ;

    /** Whether the chart is round (sectors and a legend). */
    val isRound: Boolean get() = this == Pie || this == Doughnut || this == PolarArea

    companion object {
        fun of(key: String?): ChartKind = entries.firstOrNull { it.key == key } ?: Bar
    }
}

/** One value of a chart with its label and colour (`#rrggbb`). */
data class ChartEntry(val label: String, val value: Double, val color: String)

/** One picture of a gallery; [id] is a file-ref id. */
data class GalleryPicture(val id: String, val name: String, val description: String = "")

/** One dialog card; images are file-ref ids or null. */
data class DialogCard(
    val frontText: String,
    val backText: String,
    val frontImage: String? = null,
    val backImage: String? = null,
)

/** The outline of an image-map area in the editor's canvas space ([ImageMapLayout.CANVAS_WIDTH] wide). */
sealed interface AreaOutline {
    data class Rect(val x: Double, val y: Double, val width: Double, val height: Double) : AreaOutline

    data class Circle(val centerX: Double, val centerY: Double, val radius: Double) : AreaOutline

    data class Ellipse(val centerX: Double, val centerY: Double, val radiusX: Double, val radiusY: Double) : AreaOutline
}

/** Where an image-map area leads. */
sealed interface AreaTarget {
    /** A safe https address. */
    data class External(val url: String) : AreaTarget

    /** A page of the same unit. */
    data class Page(val id: String) : AreaTarget

    /** Nowhere the app can open. */
    data object None : AreaTarget
}

/** One area of an image map; colours are `#rrggbb`, [fill] null for transparent. */
data class ImageMapArea(
    val outline: AreaOutline,
    val fill: String?,
    val text: String,
    val textColor: String,
    val title: String,
    val target: AreaTarget,
)

/** Layout constants of the web's image map. */
object ImageMapLayout {
    /** Width the editor lays the picture out at; areas use this space. */
    const val CANVAS_WIDTH = 1085.0
}

/** Decoding of the blocks above; a block the app cannot show returns null and opens the web. */
internal object CoursewareInteractiveDecoder {
    private const val MAX_ENTRIES = 100
    private const val MAX_AREAS = 200
    private const val MAX_TEXT = 200
    private const val MAX_COORDINATE = 100_000.0

    private val CHART_COLORS = mapOf(
        "red" to "#c0392b",
        "blue" to "#3498db",
        "yellow" to "#f1c40f",
        "green" to "#2ecc71",
        "purple" to "#9b59b6",
        "orange" to "#e67e22",
        "turquoise" to "#1abc9c",
        "grey" to "#34495e",
        "lightgrey" to "#95a5a6",
        "black" to "#000000",
    )

    private val MAP_COLORS = mapOf(
        "white" to "#ffffff",
        "blue" to "#3498db",
        "green" to "#2ecc71",
        "purple" to "#9b59b6",
        "red" to "#e74c3c",
        "yellow" to "#fed330",
        "orange" to "#f39c12",
        "grey" to "#ecf0f1",
        "darkgrey" to "#34495e",
        "black" to "#000000",
    )

    /** The data keys of each area type, in the order the outline takes them. */
    private val OUTLINE_KEYS = mapOf(
        "rect" to listOf("X", "Y", "width", "height"),
        "arc" to listOf("centerX", "centerY", "radius"),
        "ellipse" to listOf("X", "Y", "radiusX", "radiusY"),
    )

    /** Fills on which the web writes white text. */
    private val DARK_FILLS = setOf("black", "darkgrey", "purple")

    fun chart(id: String, title: String, payload: JsonObject): CoursewareBlock? {
        val entries = payload.objects("content").take(MAX_ENTRIES).mapNotNull { item ->
            val value = item.number("value") ?: return@mapNotNull null
            ChartEntry(
                label = item.text("label").take(MAX_TEXT),
                value = value,
                color = CHART_COLORS[item.text("color").lowercase()] ?: CHART_COLORS.getValue("blue"),
            )
        }
        if (entries.isEmpty()) return null
        return CoursewareBlock.Chart(id, title, payload.text("label"), ChartKind.of(payload.text("type")), entries)
    }

    /** Pictures the instance listed with the block; hidden folders list none. */
    fun gallery(id: String, title: String, payload: JsonObject): CoursewareBlock? {
        val pictures = payload.objects("files").mapNotNull { file ->
            val fileId = CoursewareIds.fileIdOrNull(file.text("id")) ?: return@mapNotNull null
            val attributes = file["attributes"] as? JsonObject ?: JsonObject(emptyMap())
            val mime = attributes.text("mime-type").lowercase()
            if (mime.isNotEmpty() && !mime.startsWith("image/")) return@mapNotNull null
            GalleryPicture(fileId, attributes.text("name"), attributes.text("description"))
        }
        if (pictures.isEmpty()) return null
        return CoursewareBlock.Gallery(
            id,
            title,
            grid = payload.text("layout") == "grid",
            pictures = pictures,
            showsNames = payload.flag("show_filenames"),
            showsDescriptions = payload.flag("show_description"),
        )
    }

    fun dialogCards(id: String, title: String, payload: JsonObject): CoursewareBlock? {
        val cards = payload.objects("cards").map { card ->
            DialogCard(
                frontText = card.text("front_text"),
                backText = card.text("back_text"),
                frontImage = CoursewareIds.fileIdOrNull(card.text("front_file_id")),
                backImage = CoursewareIds.fileIdOrNull(card.text("back_file_id")),
            )
        }.filter { it.frontText.isNotEmpty() || it.frontImage != null || it.backText.isNotEmpty() }
        return if (cards.isEmpty()) null else CoursewareBlock.DialogCards(id, title, cards)
    }

    /** Only two pictures from the file store compare natively; web pictures are not loaded. */
    fun beforeAfter(id: String, title: String, payload: JsonObject): CoursewareBlock? {
        if (payload.text("before_source") != "studip" || payload.text("after_source") != "studip") return null
        val before = CoursewareIds.fileIdOrNull(payload.text("before_file_id")) ?: return null
        val after = CoursewareIds.fileIdOrNull(payload.text("after_file_id")) ?: return null
        return CoursewareBlock.Comparison(id, title, before, after)
    }

    fun imageMap(id: String, title: String, payload: JsonObject): CoursewareBlock? {
        val image = CoursewareIds.fileIdOrNull(payload.text("file_id")) ?: return null
        val areas = payload.objects("shapes").take(MAX_AREAS).mapNotNull(::area)
        return CoursewareBlock.ImageMap(id, title, image, areas)
    }

    fun canvas(id: String, title: String, payload: JsonObject): CoursewareBlock {
        val image = CoursewareIds.fileIdOrNull(payload.text("file_id")).takeIf { payload.flag("image") }
        return CoursewareBlock.Canvas(id, title, payload.text("title"), image)
    }

    private fun area(shape: JsonObject): ImageMapArea? {
        val data = shape["data"] as? JsonObject ?: return null
        val outline = outline(shape.text("type"), data) ?: return null
        val fillName = data.text("color").lowercase()
        val textName = data.text("textcolor").lowercase()
        return ImageMapArea(
            outline = outline,
            fill = MAP_COLORS[fillName],
            // The web writes no text on a transparent area.
            text = if (fillName == "transparent") "" else data.text("text").take(MAX_TEXT),
            textColor = MAP_COLORS[textName] ?: if (fillName in DARK_FILLS) "#ffffff" else "#000000",
            title = shape.text("title").take(MAX_TEXT),
            target = target(shape),
        )
    }

    private fun outline(type: String, data: JsonObject): AreaOutline? {
        val keys = OUTLINE_KEYS[type] ?: return null
        val values = keys.map { key -> data.number(key)?.takeIf { abs(it) < MAX_COORDINATE } ?: return null }
        return when (type) {
            "rect" -> AreaOutline.Rect(values[0], values[1], values[2], values[3])
            "arc" -> AreaOutline.Circle(values[0], values[1], values[2])
            else -> AreaOutline.Ellipse(values[0], values[1], values[2], values[3])
        }
    }

    private fun target(shape: JsonObject): AreaTarget {
        if (shape.text("link_type") == "internal") {
            val page = CoursewareIds.elementIdOrNull(shape.text("target_internal"))
            return page?.let { AreaTarget.Page(it) } ?: AreaTarget.None
        }
        val address = shape.text("target_external")
        return if (ExternalLinkSanitizer.isSafe(address)) AreaTarget.External(address) else AreaTarget.None
    }

    // Payload helpers: strings and numbers arrive as either.

    private fun JsonObject.objects(key: String): List<JsonObject> =
        (this[key] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

    private fun JsonObject.text(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.number(key: String): Double? =
        (this[key] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.trim()?.toDoubleOrNull() }
            ?.takeIf { it.isFinite() }

    private fun JsonObject.flag(key: String): Boolean {
        val value = this[key] as? JsonPrimitive ?: return false
        return value.booleanOrNull ?: (value.contentOrNull?.trim()?.lowercase() in setOf("true", "1"))
    }
}
