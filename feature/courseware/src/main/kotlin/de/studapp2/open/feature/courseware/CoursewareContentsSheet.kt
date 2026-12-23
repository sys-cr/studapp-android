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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
        CoursewareContents(tree, currentId, onSelect, onOpenMoreInWeb, onClose = onDismiss)
    }
}

/**
 * The tree indented by level (from the fourth level on no further), the
 * current page bold with a check mark. Each row says its level, whether it
 * is locked and whether it is the current page in words; a truncated tree
 * ends with the jump to the web.
 */
@Composable
fun CoursewareContents(
    tree: CoursewareTree,
    currentId: String,
    onSelect: (String) -> Unit,
    onOpenMoreInWeb: () -> Unit,
    modifier: Modifier = Modifier,
    onClose: () -> Unit = {},
) {
    Column(modifier.fillMaxWidth()) {
        ContentsHeader(onClose)
        LazyColumn(Modifier.fillMaxWidth().testTag("courseware.toc")) {
            itemsIndexed(tree.order, key = { _, element -> element.id }) { index, element ->
                val depth = tree.depthOf(element.id)
                ContentsRow(element, depth, element.id == currentId) { onSelect(element.id) }
                if (index < tree.order.lastIndex || tree.truncated) {
                    HorizontalDivider(
                        Modifier.padding(start = Spacing.l + INDENT * depth.coerceAtMost(MAX_INDENT)),
                        color = studAppColors().separator,
                    )
                }
            }
            if (tree.truncated) {
                item(key = "more") {
                    Box(Modifier.padding(horizontal = Spacing.l)) {
                        CoursewareWebButton(stringResource(R.string.courseware_toc_more), onOpenMoreInWeb)
                    }
                }
            }
            item(key = "end") { Spacer(Modifier.height(Spacing.xl)) }
        }
    }
}

/** "Close" at the start, the title in the middle, as the iOS sheet's bar. */
@Composable
private fun ContentsHeader(onClose: () -> Unit) {
    val colors = studAppColors()
    Box(Modifier.fillMaxWidth().heightIn(min = HitTarget.minimum).padding(horizontal = Spacing.s)) {
        TextButton(onClick = onClose, modifier = Modifier.align(Alignment.CenterStart)) {
            Text(stringResource(R.string.courseware_close), style = CoursewareType.body, color = colors.onBackground)
        }
        Text(
            stringResource(R.string.courseware_toc),
            style = CoursewareType.headline,
            color = colors.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.Center).semantics { heading() },
        )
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
    // A locked page opens too: the reader then says why it shows nothing.
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onSelect)
            .defaultMinSize(minHeight = HitTarget.minimum)
            .padding(start = Spacing.l + INDENT * depth.coerceAtMost(MAX_INDENT), end = Spacing.l)
            .padding(vertical = Spacing.m)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                selected = current
                onClick { onSelect().let { true } }
            }
            .testTag("courseware.toc.${element.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                element.title,
                style = if (depth == 0) CoursewareType.headline else CoursewareType.body,
                fontWeight = if (current || depth == 0) FontWeight.Bold else FontWeight.Normal,
                color = colors.onBackground,
            )
            if (locked) LockedLine()
        }
        if (current) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = colors.accentOnSoft,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private val INDENT = Spacing.l

/** Indent steps: levels 1 to 3 indent, from the fourth level on the indent stays that of the third. */
private const val MAX_INDENT = 3
