// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.core.domain.courseware.CoursewareElement
import de.studapp2.open.core.domain.courseware.CoursewareTree
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** The whole tree of the unit as a sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CoursewareContentsSheet(
    tree: CoursewareTree,
    currentId: String,
    onSelect: (String) -> Unit,
    onOpenMoreInWeb: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState()) {
        CoursewareContents(tree, currentId, onSelect, onOpenMoreInWeb)
    }
}

/**
 * The tree indented by level (from the fourth level on no further). Each
 * row says its level and whether it is locked in words; a truncated tree
 * ends with the jump to the web.
 */
@Composable
fun CoursewareContents(
    tree: CoursewareTree,
    currentId: String,
    onSelect: (String) -> Unit,
    onOpenMoreInWeb: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxWidth().testTag("courseware.toc")) {
        item(key = "heading") {
            Text(
                stringResource(R.string.courseware_toc),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = studAppColors().onBackground,
                modifier = Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s).semantics { heading() },
            )
        }
        items(tree.order, key = { it.id }) { element ->
            ContentsRow(element, tree.depthOf(element.id), element.id == currentId) { onSelect(element.id) }
        }
        if (tree.truncated) {
            item(key = "more") {
                Column(Modifier.padding(horizontal = Spacing.l, vertical = Spacing.s)) {
                    FallbackRow(stringResource(R.string.courseware_toc_more), onOpen = onOpenMoreInWeb)
                }
            }
        }
        item(key = "end") { Spacer(Modifier.padding(bottom = Spacing.xl)) }
    }
}

@Composable
private fun ContentsRow(element: CoursewareElement, depth: Int, current: Boolean, onSelect: () -> Unit) {
    val colors = studAppColors()
    val locked = !element.canVisit
    val description = listOfNotNull(
        element.title,
        stringResource(R.string.courseware_toc_level, depth + 1),
        stringResource(R.string.courseware_locked_a11y).takeIf { locked },
        stringResource(R.string.courseware_toc_current).takeIf { current },
    ).joinToString(", ")
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = !locked, role = Role.Button, onClick = onSelect)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(start = Spacing.l + INDENT * depth.coerceAtMost(MAX_INDENT), end = Spacing.l)
            .padding(vertical = Spacing.s)
            .semantics(mergeDescendants = true) {
                contentDescription = description
                selected = current
            }
            .testTag("courseware.toc.${element.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                element.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                color = if (locked) colors.onSurfaceVariant else colors.onBackground,
            )
            if (locked) LockedLine()
        }
        Spacer(Modifier.width(Spacing.s))
    }
}

private val INDENT = 16.dp

/** Indent steps: levels 1–3 indent, from the fourth level on the indent stays that of the third. */
private const val MAX_INDENT = 2
