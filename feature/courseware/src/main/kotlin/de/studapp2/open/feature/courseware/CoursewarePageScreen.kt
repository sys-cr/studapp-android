// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareContainer
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewarePage
import de.studapp2.open.core.domain.courseware.CoursewareTree
import de.studapp2.open.core.domain.courseware.CoursewareWidth
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppHeaderActionMenu
import de.studapp2.open.ui.components.StudAppMenuItem
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppSectionHeading
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * One Courseware page: the path to it, its title, its content, then its
 * sub-pages, then previous and next. Pages replace each other in place and
 * the reading starts at the top again; the table of contents and the web
 * open from the bar.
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
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            CoursewareTopBar(
                backTitle = stringResource(R.string.courseware_title),
                title = stringResource(R.string.courseware_title),
                onBack = handlers.onBack,
            ) { PageBarActions(enabled = tree != null, { showContents = true }, { handlers.onOpenWeb(null) }) }
            PageList(state, tree, elementId, handlers)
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

/** The table of contents, then the menu with "Open in browser". */
@Composable
private fun PageBarActions(enabled: Boolean, onContents: () -> Unit, onOpenWeb: () -> Unit) {
    IconButton(
        onClick = onContents,
        enabled = enabled,
        modifier = Modifier.size(HitTarget.minimum).testTag("courseware.toc.open"),
    ) {
        Icon(
            Icons.AutoMirrored.Filled.List,
            contentDescription = stringResource(R.string.courseware_toc),
            tint = if (enabled) systemBlue() else studAppColors().onSurfaceVariant,
        )
    }
    StudAppHeaderActionMenu(contentDescription = stringResource(R.string.courseware_more_actions)) { dismiss ->
        StudAppMenuItem(
            icon = Icons.Outlined.Explore,
            text = stringResource(R.string.courseware_open_in_browser),
            onClick = {
                dismiss()
                onOpenWeb()
            },
        )
    }
}

/** Previous and next page with their spoken labels. */
internal class Neighbours(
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

/** The accordion sections of a page that are open. */
private val ExpandedSections = listSaver<SnapshotStateMap<String, Boolean>, String>(
    save = { sections -> sections.filterValues { it }.keys.toList() },
    restore = { open -> mutableStateMapOf<String, Boolean>().apply { open.forEach { put(it, true) } } },
)

@Composable
private fun PageList(state: CoursewareUiState, tree: CoursewareTree?, elementId: String, handlers: PageHandlers) {
    val around = neighbours(tree, elementId)
    val expanded = rememberSaveable(elementId, saver = ExpandedSections) { mutableStateMapOf() }
    val blocks = handlers.blocks.copy(tree = tree, currentElementId = elementId)
    val pageState = state.page
    val loaded = pageState as? CoursewarePageState.Loaded
    val title = tree?.element(elementId)?.title ?: loaded?.page?.element?.title ?: state.unit?.title.orEmpty()
    val wide = LocalConfiguration.current.screenWidthDp >= WIDE_SCREEN_DP
    val children = tree?.childrenOf(elementId).orEmpty()
    // A new page starts at its top, as the pages replace each other in place;
    // the same page keeps its place when the screen is recreated.
    val listState = rememberSaveable(elementId, saver = LazyListState.Saver) { LazyListState() }
    LazyColumn(
        Modifier
            .fillMaxSize()
            .testTag("courseware.page")
            .semantics { customActions = around.actions(handlers.onGoTo) },
        state = listState,
        contentPadding = bottomBarPadding(PaddingValues(Spacing.l)),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        item(key = "header") {
            PageHeader(
                ancestors = tree?.path(elementId)?.dropLast(1).orEmpty(),
                title = title,
                stale = state.treeStale || loaded?.stale == true,
                onGoTo = handlers.onGoTo,
            )
        }
        val content = PageContent(blocks, expanded, wide)
        pageBody(pageState, state.unit?.sequentialProgression == true, handlers, content)
        if (loaded != null && loaded.page.isEmpty && children.isEmpty()) item(key = "empty") { EmptyPage() }
        if (children.isNotEmpty()) item(key = "subpages") { SubPages(children, handlers.onGoTo) }
        if (around.any) item(key = "paging") { CoursewarePager(around, handlers.onGoTo) }
        item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
    }
}

private val CoursewarePage.isEmpty: Boolean get() = blocks.isEmpty() && omittedBlocks == 0

/** Breadcrumb, title and, for content from the session memory, the "not up to date" note. */
@Composable
private fun PageHeader(ancestors: List<CoursewareElement>, title: String, stale: Boolean, onGoTo: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        if (ancestors.isNotEmpty()) Breadcrumb(ancestors, onGoTo)
        Text(
            title,
            style = CoursewareType.title2,
            color = studAppColors().onBackground,
            modifier = Modifier.fillMaxWidth().semantics { heading() }.testTag("courseware.page.title"),
        )
        if (stale) CoursewareStaleBanner()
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
                    modifier = Modifier.size(symbolSize(14.dp)),
                )
            }
            Text(
                element.title,
                style = CoursewareType.footnote,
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

/** What the blocks of a loaded page need: their handlers, the open accordion groups, the screen width class. */
private class PageContent(
    val blocks: BlockHandlers,
    val expanded: MutableMap<String, Boolean>,
    val wide: Boolean,
)

private fun LazyListScope.pageBody(
    state: CoursewarePageState,
    sequential: Boolean,
    handlers: PageHandlers,
    content: PageContent,
) {
    when (state) {
        CoursewarePageState.Loading -> item(key = "loading") {
            CoursewareLoadingIndicator(Modifier.heightIn(min = LOADING_HEIGHT))
        }
        is CoursewarePageState.Locked -> item(key = "locked") {
            NoticeCard(
                icon = Icons.Filled.Lock,
                title = stringResource(R.string.courseware_locked),
                message = stringResource(
                    if (sequential) R.string.courseware_sequential_hint else R.string.courseware_locked_message,
                ),
                onOpenWeb = { handlers.onOpenWeb(null) },
                modifier = Modifier.testTag("courseware.locked"),
            )
        }
        is CoursewarePageState.Task -> item(key = "task") {
            NoticeCard(
                icon = Icons.Outlined.Checklist,
                title = stringResource(R.string.courseware_task_title),
                message = stringResource(R.string.courseware_task_desc),
                onOpenWeb = { handlers.onOpenWeb(null) },
            )
        }
        CoursewarePageState.Gone -> item(key = "gone") {
            NoticeCard(
                icon = Icons.Outlined.ErrorOutline,
                title = stringResource(R.string.courseware_unavailable_title),
                message = stringResource(R.string.courseware_gone),
                onOpenWeb = null,
                modifier = Modifier.testTag("courseware.gone"),
            )
        }
        is CoursewarePageState.Failed -> item(key = "failed") { CoursewareError(state.failure, handlers.onRetry) }
        is CoursewarePageState.Loaded -> loadedPage(state.page, content.blocks, content.expanded, content.wide)
    }
}

private fun LazyListScope.loadedPage(
    page: CoursewarePage,
    blocks: BlockHandlers,
    expanded: MutableMap<String, Boolean>,
    wide: Boolean,
) {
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
            FallbackRow(
                name = stringResource(R.string.courseware_more_blocks),
                reason = FallbackReason.MoreContent,
                onOpen = blocks.openWeb,
            )
        }
    }
}

/** An empty page without sub-pages. */
@Composable
private fun EmptyPage() {
    StudAppEmptyState(
        icon = Icons.Outlined.Description,
        title = stringResource(R.string.courseware_page_empty_title),
        description = stringResource(R.string.courseware_page_empty),
        modifier = Modifier.heightIn(min = LOADING_HEIGHT).testTag("courseware.empty"),
    )
}

/** The sub-pages of this page under a small heading. */
@Composable
private fun SubPages(children: List<CoursewareElement>, onOpen: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        StudAppSectionHeading(stringResource(R.string.courseware_subpages))
        CoursewarePageList(children, onOpen)
    }
}

/** From this width on (dp), half-width sections sit side by side. */
private const val WIDE_SCREEN_DP = 600

private val LOADING_HEIGHT = 200.dp
