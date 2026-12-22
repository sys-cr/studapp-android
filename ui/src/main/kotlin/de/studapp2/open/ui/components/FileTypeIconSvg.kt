// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import java.util.Base64
import java.util.Locale
import kotlin.reflect.KClass

/**
 * The list-row tile of [StudAppFileTypeIcon] as an SVG `data:` address, for
 * HTML shown in the locked-down web view (which loads nothing but `data:`
 * images). Drawn from the same vectors as the native icon: 32 × 32 tile,
 * 8 corner radius, 18 glyph centred.
 */
object FileTypeIconSvg {
    private const val TILE = 32f
    private const val GLYPH = 18f
    private const val CORNER = 8f

    /** The icon of [mimeType] (empty or unknown: the generic file) as a `data:image/svg+xml` address. */
    fun dataAddress(mimeType: String, background: Color, tint: Color): String {
        val svg = svg(FileTypeBucket.from(mimeType), background, tint)
        return "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.toByteArray(Charsets.UTF_8))
    }

    /** The SVG document of [bucket]'s tile. */
    internal fun svg(bucket: FileTypeBucket, background: Color, tint: Color): String {
        val vector = bucket.vector()
        val viewport = vector?.viewportWidth ?: BIB_PDF_VIEWPORT
        val paths = vector?.let { glyphPaths(it.root) } ?: BIB_PDF_PATHS
        val scale = number(GLYPH / viewport)
        val offset = number((TILE - GLYPH) / 2)
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 32 32\">" +
            "<rect width=\"32\" height=\"32\" rx=\"${number(CORNER)}\" fill=\"${hex(background)}\"/>" +
            "<g fill=\"${hex(tint)}\" transform=\"translate($offset $offset) scale($scale)\">" +
            paths.joinToString("") { (data, evenOdd) ->
                "<path d=\"$data\"" + (if (evenOdd) " fill-rule=\"evenodd\"" else "") + "/>"
            } +
            "</g></svg>"
    }

    /** Path data and fill rule of every path below [group]; the Material file icons carry no transforms. */
    private fun glyphPaths(group: VectorGroup): List<Pair<String, Boolean>> = group.flatMap { node ->
        when (node) {
            is VectorGroup -> glyphPaths(node)
            is VectorPath -> listOf(pathData(node.pathData) to (node.pathFillType == PathFillType.EvenOdd))
        }
    }

    private fun pathData(nodes: List<PathNode>): String =
        nodes.joinToString(" ") { node -> COMMANDS[node::class]?.invoke(node).orEmpty() }.trim()

    private fun number(value: Float): String =
        String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.').ifEmpty { "0" }

    private fun numbers(vararg values: Float): String = values.joinToString(" ") { number(it) }

    private fun flag(value: Boolean): String = if (value) "1" else "0"

    private fun hex(color: Color): String = "#%06X".format(color.toArgb() and RGB)

    private const val RGB = 0xFFFFFF

    private inline fun <reified T : PathNode> command(
        noinline write: (T) -> String,
    ): Pair<KClass<T>, (PathNode) -> String> =
        T::class to { node -> write(node as T) }

    /** SVG path commands of each [PathNode] kind. */
    private val COMMANDS: Map<KClass<out PathNode>, (PathNode) -> String> = mapOf(
        command<PathNode.Close> { "Z" },
        command<PathNode.MoveTo> { "M" + numbers(it.x, it.y) },
        command<PathNode.RelativeMoveTo> { "m" + numbers(it.dx, it.dy) },
        command<PathNode.LineTo> { "L" + numbers(it.x, it.y) },
        command<PathNode.RelativeLineTo> { "l" + numbers(it.dx, it.dy) },
        command<PathNode.HorizontalTo> { "H" + number(it.x) },
        command<PathNode.RelativeHorizontalTo> { "h" + number(it.dx) },
        command<PathNode.VerticalTo> { "V" + number(it.y) },
        command<PathNode.RelativeVerticalTo> { "v" + number(it.dy) },
        command<PathNode.CurveTo> { "C" + numbers(it.x1, it.y1, it.x2, it.y2, it.x3, it.y3) },
        command<PathNode.RelativeCurveTo> { "c" + numbers(it.dx1, it.dy1, it.dx2, it.dy2, it.dx3, it.dy3) },
        command<PathNode.ReflectiveCurveTo> { "S" + numbers(it.x1, it.y1, it.x2, it.y2) },
        command<PathNode.RelativeReflectiveCurveTo> { "s" + numbers(it.dx1, it.dy1, it.dx2, it.dy2) },
        command<PathNode.QuadTo> { "Q" + numbers(it.x1, it.y1, it.x2, it.y2) },
        command<PathNode.RelativeQuadTo> { "q" + numbers(it.dx1, it.dy1, it.dx2, it.dy2) },
        command<PathNode.ReflectiveQuadTo> { "T" + numbers(it.x, it.y) },
        command<PathNode.RelativeReflectiveQuadTo> { "t" + numbers(it.dx, it.dy) },
        command<PathNode.ArcTo> {
            "A" + numbers(it.horizontalEllipseRadius, it.verticalEllipseRadius, it.theta) + " " +
                flag(it.isMoreThanHalf) + " " + flag(it.isPositiveArc) + " " + numbers(it.arcStartX, it.arcStartY)
        },
        command<PathNode.RelativeArcTo> {
            "a" + numbers(it.horizontalEllipseRadius, it.verticalEllipseRadius, it.theta) + " " +
                flag(it.isMoreThanHalf) + " " + flag(it.isPositiveArc) + " " + numbers(it.arcStartDx, it.arcStartDy)
        },
    )

    // Stud.IP's `bib-pdf` glyph (res/drawable/ic_studip_bib_pdf.xml), the PDF icon of the files area.
    private const val BIB_PDF_VIEWPORT = 16f
    private val BIB_PDF_PATHS = listOf(
        "m10.021.823 3.437 3.165h-3.437z" to false,
        "M2.02 16V0h7.021v4.905h4.941V16zM13 6.03H8v-5H3.083v14H13z" to false,
        "M10.313 11.067c.843.67 1.525.392 1.426.264-.302-.391-.896-.391-1.426-.264m1.093-.377c-.844-.286-1.966-.002" +
            "-1.923.034-.567-.279-1.33-.685-1.749-2.018-.703-2.234 0-2.955.046-1.558l.142.948s.485-1.184.172-2.047c" +
            "-.274-.752-1.063-.639-1.11.751-.026.766.159 1.918.244 2.097 0 0-.73 2.149-1.813 3.84-1.051 1.642-1.115 " +
            "1.088-.86.541.303-.65.817-.991.989-1.263 0 0-.798.062-1.418 1.127-.392.673-.439 2.345 1.233.532.332-.36" +
            ".803-1.116 1.018-1.566 0 0 .973-.425 3.294-.875 0 0 .626.457 1.438.645 1.009.232 2.046-.594.297-1.188m" +
            "-4.749.708.845-1.941c.56 1.19 1.353 1.433 1.353 1.433-.344.044-2.198.508-2.198.508" to true,
    )
}
