// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareContainer
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareLayout
import de.studapp2.open.core.domain.courseware.CoursewareTree
import de.studapp2.open.core.domain.courseware.CoursewareWidth
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/**
 * One Courseware page: its content, then its subpages, then previous and
 * next. The table of contents opens from the top bar.
 */
@Composable
fun CoursewarePageScreen(
    state: CoursewareUiState,
    elementId: String,
    handlers: PageHandlers,
    modifier: Modifier = Modifier,
) {
    var showContents by rememberSaveable { mutableStateOf(false) }
    val tree = state.tree?.takeIf { elementId in it }
    val element = tree?.element(elementId)
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            // The unit and the pages above this one follow as the breadcrumb.
            CoursewareTopBar(title = stringResource(R.string.courseware_title), onBack = handlers.onBack) {
                if (tree != null) {
                    IconButton(onClick = { showContents = true }, modifier = Modifier.testTag("courseware.toc.open")) {
                        Icon(
                            Icons.AutoMirrored.Filled.List,
                            contentDescription = stringResource(R.string.courseware_toc),
                            tint = studAppColors().onBackground,
                        )
                    }
                }
                IconButton(onClick = { handlers.onOpenWeb(null) }) {
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = stringResource(R.string.courseware_open_in_browser),
                        tint = studAppColors().onBackground,
                    )
                }
            }
            PageList(state, tree, element, elementId, handlers)
        }
    }
    if (showContents && tree != null) {
        CoursewareContentsSheet(
            tree = tree,
            currentId = elementId,
            onSelect = {
                showContents = false
                handlers.onGoTo(it)
            },
            onOpenMoreInWeb = {
                showContents = false
                handlers.onOpenUnitInWeb()
            },
            onDismiss = { showContents = false },
        )
    }
}

/** Previous and next page with their spoken labels. */
private class Neighbours(
    val previous: CoursewareElement?,
    val next: CoursewareElement?,
    val previousLabel: String,
    val nextLabel: String,
) {
    val any: Boolean get() = previous != null || next != null
}

@Composable
private fun neighbours(tree: CoursewareTree?, elementId: String): Neighbours {
    val previous = tree?.previous(elementId)
    val next = tree?.next(elementId)
    return Neighbours(
        previous,
        next,
        previous?.let { stringResource(R.string.courseware_previous_target, it.title) }.orEmpty(),
        next?.let { stringResource(R.string.courseware_next_target, it.title) }.orEmpty(),
    )
}

/** Paging without hunting for the buttons: TalkBack's actions menu. */
private fun Neighbours.actions(onGoTo: (String) -> Unit): List<CustomAccessibilityAction> = listOfNotNull(
    previous?.let { target -> CustomAccessibilityAction(previousLabel) { true.also { onGoTo(target.id) } } },
    next?.let { target -> CustomAccessibilityAction(nextLabel) { true.also { onGoTo(target.id) } } },
)

@Composable
private fun PageList(
    state: CoursewareUiState,
    tree: CoursewareTree?,
    element: CoursewareElement?,
    elementId: String,
    handlers: PageHandlers,
) {
    val around = neighbours(tree, elementId)
    val expanded = remember(elementId) { mutableStateMapOf<String, Boolean>() }
    val blocks = handlers.blocks.copy(tree = tree, currentElementId = elementId)
    val pageState = state.page
    val loaded = pageState as? CoursewarePageState.Loaded
    val title = element?.title ?: loaded?.page?.element?.title.orEmpty()
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_SCREEN_DP
    LazyColumn(
        Modifier
            .fillMaxSize()
            .testTag("courseware.page")
            .semantics { customActions = around.actions(handlers.onGoTo) },
        contentPadding = bottomBarPadding(PaddingValues(horizontal = Spacing.l, vertical = Spacing.s)),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        val ancestors = tree?.path(elementId)?.dropLast(1).orEmpty()
        item(key = "title") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                if (ancestors.isNotEmpty()) Breadcrumb(ancestors, handlers.onGoTo)
                PageTitle(title)
            }
        }
        if (state.treeStale || loaded?.stale == true) item(key = "stale") { CoursewareStaleBanner() }
        pageBody(pageState, handlers, blocks, expanded, wide)
        if (tree != null && pageState !is CoursewarePageState.Gone) {
            subpages(tree.childrenOf(elementId), handlers.onOpenPage)
        }
        if (around.any) item(key = "paging") { Paging(around, handlers.onGoTo) }
        item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
    }
}

/** The unit and the pages above this one, each tappable; scrolls sideways when long. */
@Composable
private fun Breadcrumb(ancestors: List<CoursewareElement>, onGoTo: (String) -> Unit) {
    val colors = studAppColors()
    val label = stringResource(R.string.courseware_breadcrumb)
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .semantics { contentDescription = label }
            .testTag("courseware.breadcrumb"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        ancestors.forEachIndexed { index, element ->
            if (index > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                element.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = colors.accentOnSoft,
                maxLines = 1,
                modifier = Modifier
                    .defaultMinSize(minHeight = HitTarget.minimum)
                    .clickable(role = Role.Button) { onGoTo(element.id) }
                    .wrapContentHeight(Alignment.CenterVertically),
            )
        }
    }
}

@Composable
private fun PageTitle(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = studAppColors().onBackground,
        modifier = Modifier.semantics { heading() },
    )
}

private fun LazyListScope.pageBody(
    state: CoursewarePageState,
    handlers: PageHandlers,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
    wide: Boolean,
) {
    when (state) {
        CoursewarePageState.Loading -> item(key = "loading") { CoursewareLoadingRow() }
        is CoursewarePageState.Locked -> item(key = "locked") { LockedLine(Modifier.testTag("courseware.locked")) }
        is CoursewarePageState.Task -> item(key = "task") {
            NoticeWithWeb(stringResource(R.string.courseware_task_desc)) { handlers.onOpenWeb(null) }
        }
        CoursewarePageState.Gone -> item(key = "gone") {
            Text(
                stringResource(R.string.courseware_gone),
                style = MaterialTheme.typography.bodyLarge,
                color = studAppColors().onBackground,
                modifier = Modifier.testTag("courseware.gone"),
            )
        }
        is CoursewarePageState.Failed -> item(key = "failed") {
            Column(Modifier.fillMaxWidth().height(ERROR_HEIGHT)) { CoursewareError(state.failure, handlers.onRetry) }
        }
        is CoursewarePageState.Loaded -> loadedPage(state.page, blocks, expanded, wide)
    }
}

private fun LazyListScope.loadedPage(
    page: de.studapp2.open.core.domain.courseware.CoursewarePage,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
    wide: Boolean,
) {
    if (page.blocks.isEmpty() && page.omittedBlocks == 0) {
        item(key = "empty") {
            Text(
                stringResource(R.string.courseware_page_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = studAppColors().onSurfaceVariant,
            )
        }
    }
    if (wide) {
        // Wide screens follow the web: half-width sections side by side.
        CoursewareContainer.rows(page.containers).forEach { row ->
            val only = row.singleOrNull()
            if (only != null && only.width == CoursewareWidth.Full) {
                container(only, blocks, expanded)
            } else {
                item(key = "row:${row.joinToString(",") { it.id }}") { HalfWidthRow(row, blocks, expanded) }
            }
        }
    } else {
        page.containers.forEach { container(it, blocks, expanded) }
    }
    if (page.omittedBlocks > 0) {
        item(key = "omitted") {
            FallbackRow(stringResource(R.string.courseware_more_blocks), onOpen = blocks.openWeb)
        }
    }
}

private fun LazyListScope.container(
    container: CoursewareContainer,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
) {
    container.sections.forEachIndexed { index, section ->
        val sectionKey = "${container.id}:$index"
        val open = when (container.layout) {
            CoursewareLayout.Accordion -> expanded[sectionKey] ?: (index == 0)
            else -> true
        }
        if (container.layout != CoursewareLayout.List && section.name.isNotEmpty()) {
            item(key = "section:$sectionKey") {
                SectionHeading(
                    name = section.name,
                    expandable = container.layout == CoursewareLayout.Accordion,
                    expanded = open,
                    onToggle = { expanded[sectionKey] = !open },
                )
            }
        }
        if (open) {
            items(section.blocks, key = { "block:${container.id}:${it.id}" }) { block ->
                CoursewareBlockView(block, blocks)
            }
        }
    }
}

/** One row of half-width sections on a wide screen: two side by side, or one at the left or in the middle. */
@Composable
private fun HalfWidthRow(row: List<CoursewareContainer>, blocks: BlockHandlers, expanded: MutableMap<String, Boolean>) {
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
            val accordion = container.layout == CoursewareLayout.Accordion
            val open = if (accordion) expanded[sectionKey] ?: (index == 0) else true
            if (container.layout != CoursewareLayout.List && section.name.isNotEmpty()) {
                SectionHeading(
                    name = section.name,
                    expandable = container.layout == CoursewareLayout.Accordion,
                    expanded = open,
                    onToggle = { expanded[sectionKey] = !open },
                )
            }
            if (open) section.blocks.forEach { block -> CoursewareBlockView(block, blocks) }
        }
    }
}

/** From this width on (dp), half-width sections sit side by side. */
private const val WIDE_SCREEN_DP = 600

/** A quarter of the row on each side of a centred half: the half takes the remaining two quarters. */
private const val QUARTER = 0.5f

/** A section name as a heading; in an accordion it opens and closes its group. */
@Composable
private fun SectionHeading(name: String, expandable: Boolean, expanded: Boolean, onToggle: () -> Unit) {
    val colors = studAppColors()
    val state = stringResource(if (expanded) R.string.courseware_expanded else R.string.courseware_collapsed)
    val toggle = if (expandable) {
        Modifier
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
    } else {
        Modifier
    }
    Row(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = HitTarget.minimum)
            .clip(RoundedCornerShape(Radius.card))
            .background(colors.backgroundSecondary)
            .then(toggle)
            .padding(horizontal = Spacing.m, vertical = Spacing.s)
            .semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onBackground,
            modifier = Modifier.weight(1f),
        )
        if (expandable) {
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
        }
    }
}

private fun LazyListScope.subpages(children: List<CoursewareElement>, onOpen: (String) -> Unit) {
    if (children.isEmpty()) return
    item(key = "subpages") {
        Text(
            stringResource(R.string.courseware_subpages),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = studAppColors().onSurfaceVariant,
            modifier = Modifier.padding(top = Spacing.s).semantics { heading() },
        )
    }
    items(children, key = { "child:${it.id}" }) { child -> PageRow(child) { onOpen(child.id) } }
}

/** A page in a list; a locked one says so and does not open. */
@Composable
internal fun PageRow(element: CoursewareElement, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val colors = studAppColors()
    val locked = !element.canVisit
    val lockedText = stringResource(R.string.courseware_locked_a11y)
    StudAppRimSurface(
        modifier
            .fillMaxWidth()
            .clickable(
                enabled = !locked,
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onOpen,
            )
            .semantics(mergeDescendants = true) { if (locked) stateDescription = lockedText },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = HitTarget.minimum)
                .padding(horizontal = Spacing.l, vertical = Spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(element.title, style = MaterialTheme.typography.bodyLarge, color = colors.onBackground)
                if (locked) LockedLine()
            }
            if (!locked) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** Previous and next side by side as cards; with large text they stack. */
@Composable
private fun Paging(around: Neighbours, onGoTo: (String) -> Unit) {
    val previous: @Composable (Modifier) -> Unit = { modifier ->
        around.previous?.let { target ->
            PagingCard(
                caption = stringResource(R.string.courseware_previous),
                title = target.title,
                label = around.previousLabel,
                leading = true,
                tag = "courseware.previous",
                modifier = modifier,
            ) { onGoTo(target.id) }
        }
    }
    val next: @Composable (Modifier) -> Unit = { modifier ->
        around.next?.let { target ->
            PagingCard(
                caption = stringResource(R.string.courseware_next),
                title = target.title,
                label = around.nextLabel,
                leading = false,
                tag = "courseware.next",
                modifier = modifier,
            ) { onGoTo(target.id) }
        }
    }
    if (LocalDensity.current.fontScale > STACKED_FONT_SCALE) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            previous(Modifier.fillMaxWidth())
            next(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (around.previous != null) previous(Modifier.weight(1f).fillMaxHeight())
            if (around.next != null) next(Modifier.weight(1f).fillMaxHeight())
        }
    }
}

/** From this font scale on, previous and next stack instead of sharing a row. */
private const val STACKED_FONT_SCALE = 1.3f

@Composable
private fun PagingCard(
    caption: String,
    title: String,
    label: String,
    leading: Boolean,
    tag: String,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val colors = studAppColors()
    StudAppRimSurface(
        modifier
            .testTag(tag)
            .clickable(role = Role.Button, onClick = onClick)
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
                if (leading) {
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft
                } else {
                    Icons.AutoMirrored.Filled.KeyboardArrowRight
                },
                contentDescription = null,
                tint = colors.onBackground,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onBackground,
                )
                Text(
                    title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** "Not up to date" with what it means. */
@Composable
internal fun CoursewareStaleBanner() {
    val colors = studAppColors()
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(colors.backgroundSecondary)
            .padding(Spacing.m)
            .semantics(mergeDescendants = true) {}
            .testTag("courseware.stale"),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.CloudOff,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(Spacing.s))
        Column {
            Text(
                stringResource(R.string.courseware_stale),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            Text(
                stringResource(R.string.courseware_stale_desc),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun NoticeWithWeb(text: String, onOpenWeb: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = studAppColors().onBackground)
        FallbackRow(stringResource(R.string.courseware_task_title), onOpen = onOpenWeb)
    }
}

private val ERROR_HEIGHT = 360.dp

/** The page while it loads: a spinner in place of the content, announced as loading. */
@Composable
internal fun CoursewareLoadingRow() {
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().height(LOADING_HEIGHT).testTag("courseware.loading"),
        contentAlignment = Alignment.Center,
    ) {
        // Previews and snapshots render a still frame; the endless spin never settles.
        if (androidx.compose.ui.platform.LocalInspectionMode.current) {
            androidx.compose.material3.CircularProgressIndicator(progress = { STILL_PROGRESS })
        } else {
            androidx.compose.material3.CircularProgressIndicator()
        }
    }
}

private const val STILL_PROGRESS = 0.3f

private val LOADING_HEIGHT = 200.dp
