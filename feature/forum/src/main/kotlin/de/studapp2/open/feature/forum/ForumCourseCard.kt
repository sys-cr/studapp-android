// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.forum

import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import de.studapp2.open.ui.components.StudAppIconTileSource
import de.studapp2.open.ui.components.StudAppSymbol
import de.studapp2.open.ui.components.StudAppTargetTile
import de.studapp2.open.ui.R as UiR

/**
 * The forum tile among a course's tools. It is always there: whether the API
 * serves this forum shows when it is opened, and the website is one tap away.
 */
@Composable
fun ForumCourseCard(onOpen: () -> Unit) {
    StudAppTargetTile(
        title = stringResource(R.string.forum_title),
        symbol = StudAppIconTileSource.StudApp(StudAppSymbol.Forum),
        detail = stringResource(R.string.forum_card_detail),
        modifier = Modifier
            .clickable(
                onClickLabel = stringResource(UiR.string.ui_a11y_open),
                role = Role.Button,
                onClick = onOpen,
            )
            .testTag("course.detail.card.forum"),
    )
}
