// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import android.graphics.Bitmap
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.courseware.CoursewareBlock
import de.studapp2.open.core.domain.courseware.CoursewareTimelineItem
import de.studapp2.open.core.domain.courseware.HeadlineBackground
import de.studapp2.open.core.domain.courseware.HeadlineHeight
import de.studapp2.open.core.domain.courseware.HeadlineStyle
import de.studapp2.open.core.domain.courseware.TimelineDateFormat
import de.studapp2.open.core.domain.courseware.TypewriterFont
import de.studapp2.open.ui.components.AuthorColor
import de.studapp2.open.ui.components.isClockPinned
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.rememberReduceMotion
import de.studapp2.open.ui.theme.studAppColors
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

// The blocks that carry their author's design: eye catcher, key point,
// timeline and typewriter, drawn natively after the web's layout and scaled
// to a phone. Icons are Stud.IP's own ([StudipIcons]). Colours stay as set on
// surfaces the author coloured; accents on the page are made readable in dark
// mode. Same layout as on iOS.

/** One of Stud.IP's icons, tinted; an unknown name shows a generic shape. */
@Composable
internal fun StudipIcon(name: String, tint: Color, size: Dp) {
    val drawable = StudipIcons.of(name)
    if (drawable != null) {
        Icon(painterResource(drawable), contentDescription = null, tint = tint, modifier = Modifier.size(size))
    } else {
        Icon(Icons.Outlined.CropSquare, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    }
}

// ── Eye catcher ─────────────────────────────────────────────────────────────

@Composable
internal fun HeadlineBlock(block: CoursewareBlock.Headline, handlers: BlockHandlers) {
    val minHeight = when (block.height) {
        HeadlineHeight.Full -> 320.dp
        HeadlineHeight.Half -> 200.dp
        HeadlineHeight.Quarter -> 112.dp
    }
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .clip(RoundedCornerShape(Radius.card))
            .semantics(mergeDescendants = true) { heading() },
        contentAlignment = Alignment.Center,
    ) {
        HeadlineBackdrop(block.background, handlers, Modifier.matchParentSize())
        Box(Modifier.fillMaxWidth().padding(Spacing.l), contentAlignment = Alignment.Center) {
            HeadlineContent(block)
        }
    }
}

@Composable
private fun HeadlineBackdrop(background: HeadlineBackground, handlers: BlockHandlers, modifier: Modifier) {
    when (background) {
        is HeadlineBackground.Solid -> Box(modifier.background(AuthorColor.plain(background.color, Color.Gray)))
        is HeadlineBackground.Gradient -> Box(modifier.background(CoursewareGradients.brush(background.name)))
        is HeadlineBackground.Picture -> {
            val widthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.roundToPx() }
            var picture by remember(background.fileId) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(background.fileId, handlers.images) {
                picture = handlers.images?.load(background.fileId, widthPx)
            }
            Box(modifier.background(AuthorColor.plain(background.fallback, Color.Gray))) {
                picture?.let {
                    Image(
                        it.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
        }
    }
}

/** Colours and sizes one eye catcher draws with. */
private class HeadlineLook(block: CoursewareBlock.Headline) {
    val small = block.height == HeadlineHeight.Quarter
    val text = AuthorColor.plain(block.textColor, Color.White)
    val band = AuthorColor.plain(block.textBackgroundColor, Color.Black)
    val titleSize = when (block.style) {
        HeadlineStyle.Heavy -> if (small) 40.sp else 64.sp
        HeadlineStyle.SkewText -> if (small) 28.sp else 44.sp
        else -> if (small) 26.sp else 36.sp
    }
}

@Composable
private fun HeadlineContent(block: CoursewareBlock.Headline) {
    val look = HeadlineLook(block)
    val titles: @Composable (TextAlign) -> Unit = { align ->
        HeadlineTitles(block, look.text, look.titleSize, align, uppercase = block.style == HeadlineStyle.SkewText)
    }
    when (block.style) {
        HeadlineStyle.BigIconBefore -> Row(verticalAlignment = Alignment.CenterVertically) {
            if (block.showsIcon) StudipIcon(block.icon, look.text, if (look.small) 48.dp else 88.dp)
            Spacer(Modifier.width(Spacing.l))
            Column(Modifier.weight(1f)) { titles(TextAlign.Start) }
        }
        HeadlineStyle.BigIconTop, HeadlineStyle.IconTopLines -> IconAboveTitles(block, look, titles)
        HeadlineStyle.Ribbon -> Column(
            Modifier.fillMaxWidth().background(look.band.copy(alpha = BAND_ALPHA)).padding(Spacing.m),
        ) {
            titles(TextAlign.Center)
        }
        HeadlineStyle.Vertical -> Text(
            block.heading.uppercase(),
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = look.text,
            modifier = Modifier.background(look.band).padding(Spacing.m),
        )
        HeadlineStyle.SkewText -> Column(Modifier.rotate(SKEW_DEGREES)) { titles(TextAlign.Start) }
        HeadlineStyle.Heavy -> Column { titles(TextAlign.Center) }
    }
}

/** `bigicon_top` and `icon_top_lines`: the icon above, the latter with lines above and below the titles. */
@Composable
private fun IconAboveTitles(
    block: CoursewareBlock.Headline,
    look: HeadlineLook,
    titles: @Composable (TextAlign) -> Unit,
) {
    val lines = block.style == HeadlineStyle.IconTopLines
    val iconSize = when {
        look.small -> 40.dp
        lines -> 56.dp
        else -> 80.dp
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        if (block.showsIcon) StudipIcon(block.icon, look.text, iconSize)
        if (lines) Box(Modifier.fillMaxWidth().height(4.dp).background(look.text))
        titles(TextAlign.Center)
        if (lines) Box(Modifier.fillMaxWidth().height(4.dp).background(look.text))
    }
}

private const val BAND_ALPHA = 0.5f
private const val SKEW_DEGREES = -8f

@Composable
private fun HeadlineTitles(
    block: CoursewareBlock.Headline,
    color: Color,
    size: androidx.compose.ui.unit.TextUnit,
    align: TextAlign,
    uppercase: Boolean,
) {
    val hyphenated = TextStyle(hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading, textAlign = align)
    fun shown(value: String) = if (uppercase) value.uppercase() else value
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            shown(block.heading),
            style = MaterialTheme.typography.displaySmall.merge(hyphenated).copy(
                fontSize = size,
                lineHeight = size * LINE_HEIGHT,
                fontWeight = FontWeight.Bold,
            ),
            color = color,
            modifier = Modifier.fillMaxWidth(),
        )
        listOfNotNull(
            block.subtitle.takeIf { block.showsSubtitle },
            block.secondSubtitle.takeIf { block.showsSecondSubtitle },
        ).forEach { line ->
            Text(
                shown(line),
                style = MaterialTheme.typography.titleMedium.merge(hyphenated).copy(fontWeight = FontWeight.Bold),
                color = color,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private const val LINE_HEIGHT = 1.15f

/** Courseware's named gradients; the web blends several layers for some, these keep colours and direction. */
internal object CoursewareGradients {
    private enum class Direction { Across, Diagonal, Down }

    private val TABLE: Map<String, Pair<List<Long>, Direction>> = mapOf(
        "color-blue" to (listOf(0xFF28497C, 0xFF28497C, 0xFF7E92B0) to Direction.Across),
        "color-purple" to (listOf(0xFF682C8B, 0xFF682C8B, 0xFFA480B9) to Direction.Across),
        "color-violet" to (listOf(0xFFAF2D7B, 0xFFAF2D7B, 0xFFCF81B0) to Direction.Across),
        "color-red" to (listOf(0xFFD60000, 0xFFD60000, 0xFFE76666) to Direction.Across),
        "color-orange" to (listOf(0xFFF26E00, 0xFFF26E00, 0xFFF7A866) to Direction.Across),
        "color-yellow" to (listOf(0xFFFFBD33, 0xFFFFBD33, 0xFFFFD785) to Direction.Across),
        "color-green" to (listOf(0xFF6EAD10, 0xFF6EAD10, 0xFFA8CE70) to Direction.Across),
        "color-petrol" to (listOf(0xFF129C94, 0xFF129C94, 0xFF70C3BF) to Direction.Across),
        "color-grey" to (listOf(0xFF3C454E, 0xFF3C454E, 0xFF898F94) to Direction.Across),
        "blue-bar" to (listOf(0xFFE7EBF1, 0xFFD4DBE5, 0xFF7E92B0, 0xFF28497C) to Direction.Diagonal),
        "green-bar" to (listOf(0xFFC5DEA0, 0xFF8BBD40, 0xFF129C94, 0xFF66B570) to Direction.Diagonal),
        "paper" to (listOf(0xFFFFFFFF, 0xFFF3F4F5) to Direction.Down),
        "blueprint" to (listOf(0xFF28497C, 0xFF1F3F70) to Direction.Down),
        "grid" to (listOf(0xFF3C454E, 0xFF000000) to Direction.Down),
        "faded-sun" to (listOf(0xFFCD6E8A, 0xFFF5EAB0, 0xFFA2758D) to Direction.Down),
        "romantic-sun" to (listOf(0xFFFFB7B7, 0xFF720066) to Direction.Diagonal),
        "bright-rain" to (listOf(0xFF00FF94, 0xFF669600, 0xFF720059) to Direction.Diagonal),
        "soft-weather" to (listOf(0xFF48DD9E, 0xFF5A60E4, 0xFF36008E) to Direction.Diagonal),
    )

    fun brush(name: String): Brush {
        val (stops, direction) = TABLE[name] ?: TABLE.getValue("color-blue")
        val colors = stops.map { Color(it) }
        return when (direction) {
            Direction.Across -> Brush.horizontalGradient(colors)
            Direction.Down -> Brush.verticalGradient(colors)
            Direction.Diagonal -> Brush.linearGradient(colors)
        }
    }
}

// ── Key point ───────────────────────────────────────────────────────────────

/** The sentence on a light tint of its colour, the icon in a ringed circle. */
@Composable
internal fun KeyPointBlock(block: CoursewareBlock.KeyPoint) {
    val colors = studAppColors()
    val accent = AuthorColor.onPage(block.color, colors.isDark).takeOrElse(colors.accent)
    val label = stringResource(R.string.courseware_key_point)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(accent.copy(alpha = TINT))
            .padding(Spacing.m)
            .clearAndSetSemantics { contentDescription = "$label: ${block.text}" },
        verticalAlignment = Alignment.Top,
    ) {
        RingedIcon(block.icon.ifEmpty { "courseware" }, accent, ring = 56.dp, icon = 28.dp, stroke = 4.dp)
        Spacer(Modifier.width(Spacing.m))
        Text(
            block.text,
            style = MaterialTheme.typography.titleLarge,
            color = colors.onBackground,
            modifier = Modifier.weight(1f).padding(vertical = Spacing.s),
        )
    }
}

@Composable
private fun RingedIcon(name: String, accent: Color, ring: Dp, icon: Dp, stroke: Dp) {
    Box(
        Modifier
            .size(ring)
            .clip(CircleShape)
            .background(studAppColors().background)
            .border(stroke, accent, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        StudipIcon(name, accent, icon)
    }
}

private const val TINT = 0.2f

private fun Color.takeOrElse(fallback: Color): Color = if (this == Color.Unspecified) fallback else this

// ── Timeline ────────────────────────────────────────────────────────────────

/** One column, as the web shows it on narrow screens: a line with ringed icons, cards with coloured headings. */
@Composable
internal fun TimelineBlock(block: CoursewareBlock.Timeline) {
    val colors = studAppColors()
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        block.items.forEachIndexed { index, item ->
            val accent = AuthorColor.onPage(item.color, colors.isDark).takeOrElse(colors.accent)
            Row(Modifier.height(IntrinsicSize.Min).semantics(mergeDescendants = true) {}) {
                Box(Modifier.width(40.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                    if (index < block.items.lastIndex) {
                        Box(Modifier.width(3.dp).fillMaxHeight().background(colors.onSurfaceVariant.copy(alpha = 0.4f)))
                    }
                    RingedIcon(item.icon.ifEmpty { "courseware" }, accent, ring = 40.dp, icon = 20.dp, stroke = 2.dp)
                }
                Spacer(Modifier.width(Spacing.m))
                TimelineCard(item, block.dateFormat, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun TimelineCard(item: CoursewareTimelineItem, format: TimelineDateFormat, modifier: Modifier) {
    val colors = studAppColors()
    val (fill, onFill) = AuthorColor.surface(item.color)
    Column(modifier.clip(RoundedCornerShape(Radius.button)).background(colors.backgroundSecondary)) {
        Text(
            timelineHeading(item, format).ifEmpty { " " },
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = onFill,
            modifier = Modifier.fillMaxWidth().background(fill).padding(Spacing.m),
        )
        Column(Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (format != TimelineDateFormat.None && item.title.isNotEmpty()) {
                Text(
                    item.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.onBackground,
                )
            }
            if (item.description.isNotEmpty()) BodyText(item.description)
        }
    }
}

/** The heading as the web builds it from `dateformat`. */
internal fun timelineHeading(item: CoursewareTimelineItem, format: TimelineDateFormat): String {
    val day = runCatching { LocalDate.parse(item.date) }.getOrNull()
    val date = day?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))
    return when (format) {
        TimelineDateFormat.None -> item.title
        TimelineDateFormat.Year -> day?.year?.toString().orEmpty()
        TimelineDateFormat.Date -> date ?: item.date
        TimelineDateFormat.Time -> item.time
        TimelineDateFormat.DateTime -> "${date ?: "--.--.----"} ${item.time.ifEmpty { "--:--" }}"
    }
}

// ── Typewriter ──────────────────────────────────────────────────────────────

/**
 * Types its text once it appears. With reduced motion, in previews, on a pinned clock (snapshot tests) and
 * for TalkBack the whole text is there at once.
 */
@Composable
internal fun TypewriterBlock(block: CoursewareBlock.Typewriter) {
    val still = rememberReduceMotion() || LocalInspectionMode.current || isClockPinned()
    var shown by remember(block.text) { mutableIntStateOf(if (still) block.text.length else 0) }
    LaunchedEffect(block.text, still) {
        if (still) return@LaunchedEffect
        while (shown < block.text.length) {
            delay(block.characterDelayMillis.toLong())
            shown++
        }
    }
    val base = MaterialTheme.typography.bodyLarge
    val style = base.copy(
        fontFamily = when (block.font) {
            TypewriterFont.Typewriter -> FontFamily.Monospace
            TypewriterFont.Georgia -> FontFamily.Serif
            TypewriterFont.Narrow -> FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL))
            else -> base.fontFamily
        },
        fontSize = base.fontSize * block.scale,
        lineHeight = base.lineHeight * block.scale,
    )
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = block.text }) {
        // The full text reserves the space, so nothing below jumps.
        Text(block.text, style = style, color = Color.Transparent)
        Text(block.text.take(shown), style = style, color = studAppColors().onBackground)
    }
}
