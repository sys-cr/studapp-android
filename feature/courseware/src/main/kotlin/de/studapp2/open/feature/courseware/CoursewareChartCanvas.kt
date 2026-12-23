// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.ChartKind
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.ui.theme.studAppColors
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * A chart block drawn on a canvas, as the web's Chart.js draws it: bars
 * (upright or lying), a line with points, or sectors for pie, doughnut and
 * polar area. Negative values reach below the zero line; sectors use the
 * amount. Labels sit under the bars or beside the lying ones.
 */
@Composable
internal fun CoursewareChartCanvas(block: CoursewareBlock.Chart, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = studAppColors().onSurfaceVariant)
    val axis = studAppColors().separator
    Canvas(modifier) {
        when (block.kind) {
            ChartKind.Bar, ChartKind.Line -> drawColumns(block, measurer, labelStyle, axis)
            ChartKind.HorizontalBar -> drawRows(block, measurer, labelStyle, axis)
            ChartKind.Pie, ChartKind.Doughnut, ChartKind.PolarArea -> drawSectors(block)
        }
    }
}

private fun DrawScope.drawColumns(block: CoursewareBlock.Chart, measurer: TextMeasurer, style: TextStyle, axis: Color) {
    val labelHeight = LABEL_HEIGHT.dp.toPx()
    val plot = Size(size.width, size.height - labelHeight)
    val (low, high) = range(block)
    val zeroY = plot.height * (high / (high - low)).toFloat()
    val slot = plot.width / block.entries.size
    drawLine(axis, Offset(0f, zeroY), Offset(plot.width, zeroY), 1.dp.toPx())
    val points = block.entries.mapIndexed { index, entry ->
        val centerX = slot * index + slot / 2
        val y = zeroY - (entry.value / (high - low)).toFloat() * plot.height
        if (block.kind == ChartKind.Bar) {
            val width = slot * BAR_SHARE
            drawRect(chartFill(entry.color), Offset(centerX - width / 2, min(y, zeroY)), Size(width, abs(zeroY - y)))
        }
        label(measurer, entry.label, style, Offset(centerX - slot / 2, plot.height + 2.dp.toPx()), slot)
        Offset(centerX, y)
    }
    if (block.kind == ChartKind.Line) {
        points.zipWithNext { a, b -> drawLine(axis, a, b, 2.dp.toPx()) }
        points.forEachIndexed { index, point ->
            drawCircle(chartFill(block.entries[index].color).copy(alpha = 1f), POINT.dp.toPx(), point)
        }
    }
}

private fun DrawScope.drawRows(block: CoursewareBlock.Chart, measurer: TextMeasurer, style: TextStyle, axis: Color) {
    val labelWidth = size.width * LABEL_SHARE
    val plotWidth = size.width - labelWidth
    val (low, high) = range(block)
    val zeroX = labelWidth + plotWidth * (-low / (high - low)).toFloat()
    val slot = size.height / block.entries.size
    drawLine(axis, Offset(zeroX, 0f), Offset(zeroX, size.height), 1.dp.toPx())
    block.entries.forEachIndexed { index, entry ->
        val x = zeroX + (entry.value / (high - low)).toFloat() * plotWidth
        val height = slot * BAR_SHARE
        val top = slot * index + (slot - height) / 2
        drawRect(chartFill(entry.color), Offset(min(x, zeroX), top), Size(abs(x - zeroX), height))
        label(measurer, entry.label, style, Offset(0f, top), labelWidth - 4.dp.toPx())
    }
}

private fun DrawScope.drawSectors(block: CoursewareBlock.Chart) {
    val diameter = min(size.width, size.height)
    val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
    val total = block.entries.sumOf { abs(it.value) }.takeIf { it > 0 } ?: 1.0
    val largest = block.entries.maxOf { abs(it.value) }.takeIf { it > 0 } ?: 1.0
    var start = START_ANGLE
    block.entries.forEach { entry ->
        val color = chartFill(entry.color)
        if (block.kind == ChartKind.PolarArea) {
            val sweep = FULL_CIRCLE / block.entries.size
            val radius = diameter / 2 * max(MIN_POLAR, (abs(entry.value) / largest).toFloat())
            val center = Offset(size.width / 2, size.height / 2)
            drawArc(color, start, sweep - GAP, true, center - Offset(radius, radius), Size(radius * 2, radius * 2))
            start += sweep
        } else {
            val sweep = (abs(entry.value) / total).toFloat() * FULL_CIRCLE
            if (block.kind == ChartKind.Doughnut) {
                val ring = diameter * RING_SHARE
                drawArc(
                    color,
                    start,
                    max(0f, sweep - GAP),
                    false,
                    topLeft + Offset(ring / 2, ring / 2),
                    Size(diameter - ring, diameter - ring),
                    style = Stroke(ring),
                )
            } else {
                drawArc(color, start, max(0f, sweep - GAP), true, topLeft, Size(diameter, diameter))
            }
            start += sweep
        }
    }
}

private fun DrawScope.label(measurer: TextMeasurer, text: String, style: TextStyle, at: Offset, width: Float) {
    if (width <= 0f) return
    val layout = measurer.measure(
        text,
        style,
        overflow = TextOverflow.Ellipsis,
        maxLines = 1,
        constraints = Constraints(maxWidth = width.toInt()),
    )
    val centred = at.copy(x = at.x + (width - layout.size.width) / 2)
    drawText(layout, topLeft = centred)
}

/** The value range drawn, always including zero. */
private fun range(block: CoursewareBlock.Chart): Pair<Double, Double> {
    val low = min(0.0, block.entries.minOf { it.value })
    val high = max(0.0, block.entries.maxOf { it.value })
    return if (high == low) low to low + 1 else low to high
}

private const val LABEL_HEIGHT = 20
private const val LABEL_SHARE = 0.3f
private const val BAR_SHARE = 0.7f
private const val POINT = 4
private const val START_ANGLE = -90f
private const val FULL_CIRCLE = 360f
private const val GAP = 1f
private const val RING_SHARE = 0.225f
private const val MIN_POLAR = 0.05f
