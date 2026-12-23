// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.core.domain.courseware.CoursewareContainer
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareLayout
import de.studapp2.open.core.domain.courseware.CoursewareSection
import de.studapp2.open.core.domain.courseware.CoursewareWidth
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/**
 * The sections of a container: a list puts its blocks one below the other;
 * an accordion becomes groups that open and close (all closed at first);
 * tabs stack on the phone with a heading per section name.
 */
internal fun LazyListScope.container(
    container: CoursewareContainer,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
) {
    container.sections.forEachIndexed { index, section ->
        val sectionKey = "${container.id}:$index"
        when (container.layout) {
            CoursewareLayout.Accordion -> item(key = "section:$sectionKey") {
                AccordionSection(section, expanded[sectionKey] == true, blocks) {
                    expanded[sectionKey] = expanded[sectionKey] != true
                }
            }
            else -> {
                if (container.layout == CoursewareLayout.Tabs && section.name.isNotEmpty()) {
                    item(key = "section:$sectionKey") { TabHeading(section.name) }
                }
                items(section.blocks, key = { "block:${container.id}:${it.id}" }) { block ->
                    CoursewareBlockView(block, blocks)
                }
            }
        }
    }
}

/** One row of half-width sections on a wide screen: two side by side, or one at the left or in the middle. */
@Composable
internal fun HalfWidthRow(
    row: List<CoursewareContainer>,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
        val centred = row.singleOrNull()?.width == CoursewareWidth.HalfCenter
        if (centred) Spacer(Modifier.weight(QUARTER))
        row.forEach { container -> ContainerColumn(container, blocks, expanded, Modifier.weight(1f)) }
        if (centred) {
            Spacer(Modifier.weight(QUARTER))
        } else if (row.size == 1) {
            Spacer(Modifier.weight(1f))
        }
    }
}

/** A container's sections and blocks in one column, for the half-width rows. */
@Composable
private fun ContainerColumn(
    container: CoursewareContainer,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        container.sections.forEachIndexed { index, section ->
            val sectionKey = "${container.id}:$index"
            when (container.layout) {
                CoursewareLayout.Accordion -> AccordionSection(section, expanded[sectionKey] == true, blocks) {
                    expanded[sectionKey] = expanded[sectionKey] != true
                }
                else -> {
                    if (container.layout == CoursewareLayout.Tabs && section.name.isNotEmpty()) TabHeading(section.name)
                    section.blocks.forEach { block -> CoursewareBlockView(block, blocks) }
                }
            }
        }
    }
}

/** A quarter of the row on each side of a centred half: the half takes the remaining two quarters. */
private const val QUARTER = 0.5f

/** A section name of a tab container, as a heading above its blocks. */
@Composable
private fun TabHeading(name: String) {
    Text(
        name,
        style = CoursewareType.title3,
        color = studAppColors().onBackground,
        modifier = Modifier.fillMaxWidth().semantics { heading() },
    )
}

/** An accordion group in a card: its name opens and closes it; TalkBack hears which. */
@Composable
private fun AccordionSection(section: CoursewareSection, open: Boolean, blocks: BlockHandlers, onToggle: () -> Unit) {
    val colors = studAppColors()
    val state = stringResource(if (open) R.string.courseware_expanded else R.string.courseware_collapsed)
    StudAppRimSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = HitTarget.minimum)
                    .clickable(role = Role.Button, onClick = onToggle)
                    .semantics(mergeDescendants = true) {
                        heading()
                        stateDescription = state
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    section.name.ifEmpty { " " },
                    style = CoursewareType.headline,
                    color = colors.accentOnSoft,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (open) Icons.Filled.KeyboardArrowDown else Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.accentOnSoft,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (open) {
                Column(
                    Modifier.padding(top = Spacing.m, bottom = Spacing.s),
                    verticalArrangement = Arrangement.spacedBy(Spacing.l),
                ) {
                    section.blocks.forEach { block -> CoursewareBlockView(block, blocks) }
                }
            }
        }
    }
}

/** Pages in one card, one per row with a line between; locked ones say so and open to say why. */
@Composable
internal fun CoursewarePageList(nodes: List<CoursewareElement>, onOpen: (String) -> Unit) {
    val colors = studAppColors()
    val lockedText = stringResource(R.string.courseware_locked_a11y)
    StudAppRimSurface(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
            nodes.forEachIndexed { index, node ->
                if (index > 0) HorizontalDivider(color = colors.separator)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = HitTarget.minimum)
                        .clickable(onClickLabel = stringResource(UiR.string.ui_a11y_open), role = Role.Button) {
                            onOpen(node.id)
                        }
                        .padding(vertical = Spacing.xs)
                        .semantics(mergeDescendants = true) { if (!node.canVisit) stateDescription = lockedText }
                        .testTag("courseware.child.${node.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(node.title, style = CoursewareType.body, color = colors.onBackground)
                        if (!node.canVisit) LockedLine()
                    }
                    RowChevron()
                }
            }
        }
    }
}

/**
 * Previous and next with the target's title: side by side when both titles
 * fit on one line each, else one below the other (iOS `ViewThatFits`).
 */
@Composable
internal fun CoursewarePager(around: Neighbours, onGoTo: (String) -> Unit) {
    val previousCaption = stringResource(R.string.courseware_previous)
    val nextCaption = stringResource(R.string.courseware_next)
    val idealWidth = rememberPagerCardWidth()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val previous = around.previous
        val next = around.next
        val spacing = with(LocalDensity.current) { Spacing.m.roundToPx() }
        if (previous != null &&
            next != null &&
            idealWidth(previousCaption, previous.title) + idealWidth(nextCaption, next.title) + spacing >
            constraints.maxWidth
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                val full = Modifier.fillMaxWidth()
                PagerCard(previousCaption, previous, around.previousLabel, leading = true, full, onGoTo)
                PagerCard(nextCaption, next, around.nextLabel, leading = false, full, onGoTo)
            }
        } else {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                val half = Modifier.weight(1f).fillMaxHeight()
                previous?.let { PagerCard(previousCaption, it, around.previousLabel, leading = true, half, onGoTo) }
                next?.let { PagerCard(nextCaption, it, around.nextLabel, leading = false, half, onGoTo) }
            }
        }
    }
}

/** The width a pager card needs to show its caption and the title each on one line, in pixels. */
@Composable
private fun rememberPagerCardWidth(): (caption: String, title: String) -> Int {
    val measurer = rememberTextMeasurer()
    val captionStyle = CoursewareType.footnote.copy(fontWeight = FontWeight.SemiBold)
    val titleStyle = CoursewareType.subheadline
    val density = LocalDensity.current
    return { caption, title ->
        with(density) {
            val text = maxOf(
                measurer.measure(caption, captionStyle, softWrap = false).size.width,
                measurer.measure(title, titleStyle, softWrap = false).size.width,
            )
            text + (Spacing.m * 2 + Spacing.s).roundToPx() + PAGER_ICON.value.sp.roundToPx()
        }
    }
}

private val PAGER_ICON = 16.dp

@Composable
private fun PagerCard(
    caption: String,
    target: CoursewareElement,
    label: String,
    leading: Boolean,
    modifier: Modifier,
    onGoTo: (String) -> Unit,
) {
    val icon = with(Icons.AutoMirrored.Filled) { if (leading) KeyboardArrowLeft else KeyboardArrowRight }
    val title = target.title
    val colors = studAppColors()
    StudAppRimSurface(
        modifier
            .testTag(if (leading) "courseware.previous" else "courseware.next")
            .clickable(role = Role.Button) { onGoTo(target.id) }
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HitTarget.minimum)
                .padding(Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(symbolSize(PAGER_ICON)),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    caption,
                    style = CoursewareType.footnote,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                )
                Text(
                    title,
                    style = CoursewareType.subheadline,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Lock, task or unavailable notice in a card, with the jump to the web where it helps. */
@Composable
internal fun NoticeCard(
    icon: ImageVector,
    title: String,
    message: String,
    onOpenWeb: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = studAppColors()
    StudAppRimSurface(modifier.fillMaxWidth()) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Row(
                Modifier.semantics(mergeDescendants = true) { heading() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(icon, contentDescription = null, tint = colors.onBackground, modifier = Modifier.size(20.dp))
                Text(title, style = CoursewareType.headline, color = colors.onBackground)
            }
            Text(message, style = CoursewareType.subheadline, color = colors.onSurfaceVariant)
            onOpenWeb?.let { CoursewareWebButton(stringResource(R.string.courseware_open_in_browser), it) }
        }
    }
}
