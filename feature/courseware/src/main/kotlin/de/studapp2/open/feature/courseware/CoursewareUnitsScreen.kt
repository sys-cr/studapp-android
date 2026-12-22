// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareFailure
import de.studapp2.open.core.domain.courseware.CoursewareUnit
import de.studapp2.open.ui.components.LoadingView
import de.studapp2.open.ui.components.StudAppBackButton
import de.studapp2.open.ui.components.StudAppEmptyState
import de.studapp2.open.ui.components.StudAppErrorState
import de.studapp2.open.ui.components.StudAppPageBackground
import de.studapp2.open.ui.components.StudAppRimSurface
import de.studapp2.open.ui.components.bottomBarPadding
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors
import de.studapp2.open.ui.R as UiR

/** The learning units of a course, in the order the lecturers set. */
@Composable
fun CoursewareUnitsScreen(
    state: CoursewareUnitsState,
    onBack: () -> Unit,
    onOpenUnit: (CoursewareUnit) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StudAppPageBackground(modifier = modifier) {
        Column(Modifier.fillMaxSize()) {
            CoursewareTopBar(title = stringResource(R.string.courseware_title), onBack = onBack)
            when (state) {
                CoursewareUnitsState.Loading -> LoadingView()
                is CoursewareUnitsState.Failed -> CoursewareError(state.failure, onRetry)
                is CoursewareUnitsState.Loaded -> if (state.units.isEmpty()) {
                    StudAppEmptyState(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        title = stringResource(R.string.courseware_units_empty_title),
                        description = stringResource(R.string.courseware_units_empty_desc),
                    )
                } else {
                    UnitList(state, onOpenUnit)
                }
            }
        }
    }
}

@Composable
private fun UnitList(state: CoursewareUnitsState.Loaded, onOpenUnit: (CoursewareUnit) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("courseware.units"),
        contentPadding = bottomBarPadding(
            androidx.compose.foundation.layout.PaddingValues(horizontal = Spacing.l, vertical = Spacing.s),
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        if (state.stale) item(key = "stale") { CoursewareStaleBanner() }
        item(key = "heading") {
            Text(
                stringResource(R.string.courseware_units_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = studAppColors().onSurfaceVariant,
                modifier = Modifier.padding(horizontal = Spacing.xs).semantics { heading() },
            )
        }
        items(state.units, key = { it.id }) { unit -> UnitRow(unit, onOpenUnit) }
        item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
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
    StudAppRimSurface(Modifier.fillMaxWidth().then(open).testTag("courseware.unit.${unit.id}")) {
        Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(
                unit.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onBackground,
            )
            unit.description?.let {
                Text(
                    it.take(DESCRIPTION_CHARS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = DESCRIPTION_LINES,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (!unit.rootCanVisit) LockedLine()
            if (unit.sequentialProgression) {
                HintLine(stringResource(R.string.courseware_sequential_hint))
            }
        }
    }
}

/** "Not released yet" with a lock; the text carries the meaning, not the symbol. */
@Composable
internal fun LockedLine(modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Outlined.Lock,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            stringResource(R.string.courseware_locked),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun HintLine(text: String) {
    val colors = studAppColors()
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(text, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}

/** Back button with a title, as on the other pages of a course. */
@Composable
internal fun CoursewareTopBar(title: String, onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Spacing.s, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The back title takes all room the actions leave; it shortens only when that is not enough.
        Box(Modifier.weight(1f)) {
            StudAppBackButton(
                title = title,
                contentDescription = stringResource(R.string.courseware_back),
                onClick = onBack,
            )
        }
        actions()
    }
}

/** An error with retry; a signed-out session says so instead of blaming the connection. */
@Composable
internal fun CoursewareError(failure: CoursewareFailure, onRetry: () -> Unit) {
    StudAppErrorState(
        title = stringResource(R.string.courseware_error_title),
        message = stringResource(
            if (failure == CoursewareFailure.Unauthorized) {
                R.string.courseware_error_signed_out
            } else {
                R.string.courseware_error_message
            },
        ),
        retryLabel = stringResource(R.string.courseware_retry),
        onRetry = onRetry,
        modifier = Modifier.testTag("courseware.error"),
    )
}

private const val DESCRIPTION_CHARS = 300
private const val DESCRIPTION_LINES = 3
