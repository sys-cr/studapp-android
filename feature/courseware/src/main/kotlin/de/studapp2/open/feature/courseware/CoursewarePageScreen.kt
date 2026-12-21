// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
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
import androidx.compose.material3.OutlinedButton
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
            CoursewareTopBar(
                title = state.unit?.title ?: stringResource(R.string.courseware_title),
                onBack = handlers.onBack,
            ) {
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
    LazyColumn(
        Modifier
            .fillMaxSize()
            .testTag("courseware.page")
            .semantics { customActions = around.actions(handlers.onGoTo) },
        contentPadding = bottomBarPadding(PaddingValues(horizontal = Spacing.l, vertical = Spacing.s)),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (state.treeStale || loaded?.stale == true) item(key = "stale") { CoursewareStaleBanner() }
        item(key = "title") { PageTitle(title) }
        pageBody(pageState, handlers, blocks, expanded)
        if (tree != null && pageState !is CoursewarePageState.Gone) {
            subpages(tree.childrenOf(elementId), handlers.onOpenPage)
        }
        if (around.any) item(key = "paging") { Paging(around, handlers.onGoTo) }
        item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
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
        is CoursewarePageState.Loaded -> loadedPage(state.page, blocks, expanded)
    }
}

private fun LazyListScope.loadedPage(
    page: de.studapp2.open.core.domain.courseware.CoursewarePage,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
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
    page.containers.forEach { container(it, blocks, expanded) }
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

@Composable
private fun Paging(around: Neighbours, onGoTo: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        around.previous?.let { target ->
            PagingButton(
                caption = stringResource(R.string.courseware_previous),
                title = target.title,
                label = around.previousLabel,
                leading = true,
                tag = "courseware.previous",
            ) { onGoTo(target.id) }
        }
        around.next?.let { target ->
            PagingButton(
                caption = stringResource(R.string.courseware_next),
                title = target.title,
                label = around.nextLabel,
                leading = false,
                tag = "courseware.next",
            ) { onGoTo(target.id) }
        }
    }
}

@Composable
private fun PagingButton(
    caption: String,
    title: String,
    label: String,
    leading: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label },
    ) {
        if (leading) Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = null)
        Column(Modifier.weight(1f).padding(horizontal = Spacing.s)) {
            Text(caption, style = MaterialTheme.typography.labelMedium)
            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!leading) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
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
