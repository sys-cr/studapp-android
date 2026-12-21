// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/** Room between a section heading and the block or tiles below it. */
val SectionHeadingGap = Spacing.s

/**
 * A content block: a quiet heading above, the content in a surface with the
 * scheme's rim below. With [onClick] the whole block opens its destination and
 * the heading carries a chevron.
 *
 * @param title Heading above the surface.
 * @param badge A count beside the heading.
 * @param emphasized A fuller rim for the one block that leads the screen.
 */
@Composable
fun StudAppBlock(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    emphasized: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val clickable = onClick?.let {
        Modifier.clickable(onClickLabel = stringResource(R.string.ui_a11y_open), role = Role.Button, onClick = it)
    } ?: Modifier
    Column(modifier.fillMaxWidth().then(clickable), verticalArrangement = Arrangement.spacedBy(SectionHeadingGap)) {
        StudAppSectionHeading(title, badge = badge, showsChevron = onClick != null)
        StudAppRimSurface(Modifier.fillMaxWidth(), strong = emphasized) {
            Box(Modifier.fillMaxWidth().padding(horizontal = Spacing.l, vertical = Spacing.m)) { content() }
        }
    }
}

/**
 * The small heading above a block or a group of tiles, as on iOS: 13 sp bold
 * in the secondary text colour, the chevron at the trailing edge.
 */
@Composable
fun StudAppSectionHeading(
    title: String,
    modifier: Modifier = Modifier,
    badge: String? = null,
    showsChevron: Boolean = false,
) {
    val colors = studAppColors()
    Row(
        modifier.padding(horizontal = Spacing.xs).semantics(mergeDescendants = true) { heading() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = colors.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (badge != null) {
            Text(
                badge,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.s),
            )
        }
        if (showsChevron) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.padding(start = Spacing.s).size(16.dp),
            )
        }
    }
}
