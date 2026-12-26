// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppIconTile
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/**
 * The learning units of a course, in the order the lecturers set: the title
 * "Learning units" first, then the list, the empty note or the error.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoursewareUnitsScreen(
    state: CoursewareUnitsState,
    onBack: () -> Unit,
    onOpenUnit: (CoursewareUnit) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    isRefreshing: Boolean = false,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            CoursewareTopBar(
                backTitle = stringResource(R.string.courseware_units_back),
                title = stringResource(R.string.courseware_title),
                onBack = onBack,
            )
            PullToRefreshBox(
                // The first load and a retry have an indicator of their own.
                isRefreshing = isRefreshing && state is CoursewareUnitsState.Loaded,
                onRefresh = onRetry,
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    Modifier.fillMaxSize().testTag("courseware.units"),
                    contentPadding = bottomBarPadding(PaddingValues(Spacing.l)),
                    verticalArrangement = Arrangement.spacedBy(Spacing.l),
                ) {
                    item(key = "heading") {
                        Text(
                            stringResource(R.string.courseware_units_title),
                            style = CoursewareType.title2,
                            color = studAppColors().onBackground,
                            modifier = Modifier.fillMaxWidth().semantics { heading() },
                        )
                    }
                    unitsContent(state, onOpenUnit, onRetry)
                    item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
                }
            }
        }
    }
}

private fun LazyListScope.unitsContent(
    state: CoursewareUnitsState,
    onOpenUnit: (CoursewareUnit) -> Unit,
    onRetry: () -> Unit,
) {
    when (state) {
        CoursewareUnitsState.Loading -> item(key = "loading") { CoursewareLoadingIndicator() }
        is CoursewareUnitsState.Failed -> item(key = "failed") { CoursewareError(state.failure, onRetry) }
        is CoursewareUnitsState.Loaded -> {
            if (state.stale) item(key = "stale") { CoursewareStaleBanner() }
            if (state.units.isEmpty()) {
                item(key = "empty") {
                    StudAppEmptyState(
                        icon = Icons.Outlined.Book,
                        title = stringResource(R.string.courseware_units_empty_title),
                        description = stringResource(R.string.courseware_units_empty_desc),
                    )
                }
            } else {
                item(key = "units") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        state.units.forEach { unit -> UnitRow(unit, onOpenUnit) }
                    }
                }
            }
        }
    }
}

@Composable
private fun UnitRow(unit: CoursewareUnit, onOpenUnit: (CoursewareUnit) -> Unit) {
    val colors = studAppColors()
    val open = Modifier.clickable(
        enabled = unit.rootCanVisit,
        onClickLabel = stringResource(UiR.string.ui_a11y_open),
        role = Role.Button,
    ) { onOpenUnit(unit) }
    StudAppRimSurface(
        Modifier
            .fillMaxWidth()
            .then(open)
            .semantics(mergeDescendants = true) {}
            .testTag("courseware.unit.${unit.id}"),
    ) {
        Row(Modifier.fillMaxWidth().padding(Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            // At accessibility sizes the text needs the width more than the symbol.
            if (!isAccessibilitySize()) StudAppIconTile(StudAppIconTileSource.StudApp(StudAppSymbol.Courseware))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(unit.title, style = CoursewareType.headline, color = colors.onBackground)
                unit.description?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it.take(DESCRIPTION_CHARS),
                        style = CoursewareType.subheadline,
                        color = colors.onSurfaceVariant,
                        maxLines = DESCRIPTION_LINES,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!unit.rootCanVisit) LockedLine()
                if (unit.sequentialProgression) SequentialNote()
            }
            if (unit.rootCanVisit) RowChevron()
        }
    }
}

/** The note that progress in a sequential unit counts only in the browser. */
@Composable
private fun SequentialNote() {
    val colors = studAppColors()
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp).size(symbolSize(14.dp)),
        )
        Text(
            stringResource(R.string.courseware_sequential_hint),
            style = CoursewareType.footnote,
            color = colors.onSurfaceVariant,
        )
    }
}

/** The small chevron at the end of a row that opens something. */
@Composable
internal fun RowChevron(modifier: Modifier = Modifier) {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = studAppColors().onSurfaceVariant,
        modifier = modifier.size(symbolSize(20.dp)),
    )
}

private const val DESCRIPTION_CHARS = 300
private const val DESCRIPTION_LINES = 4
