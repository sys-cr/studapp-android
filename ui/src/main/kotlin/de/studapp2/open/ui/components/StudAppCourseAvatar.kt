// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.studAppColors

/**
 * Course chip – a rounded square filled from the course palette with up to two
 * white initials on top. Mirrors the SwiftUI `StudAppCourseAvatar` (rounded
 * square, not circle, to differ from the round profile avatar bubble).
 *
 * No domain-type dependency: the caller picks [backgroundColor] from the palette
 * (e.g. `studAppColors().colorForCourseId(id)`).
 */
@Composable
fun StudAppCourseAvatar(
    backgroundColor: Color,
    monogram: String,
    modifier: Modifier = Modifier,
    size: StudAppCourseAvatarSize = StudAppCourseAvatarSize.ListRow,
) {
    val text = monogram.take(2).uppercase()
    Box(
        modifier = modifier
            .size(size.dimension)
            .clip(RoundedCornerShape(size.corner))
            .background(backgroundColor)
            .clearAndSetSemantics {}, // caller supplies a speaking a11y label
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = studAppColors().onCourseTone(backgroundColor),
            fontWeight = FontWeight.Bold,
            fontSize = size.fontSize.sp,
        )
    }
}

/**
 * Size presets for [StudAppCourseAvatar].
 *
 * @property dimension Edge length of the square.
 * @property corner Corner radius.
 * @property fontSize Initials font size in sp.
 */
enum class StudAppCourseAvatarSize(val dimension: Dp, val corner: Dp, val fontSize: Int) {
    /** 32 dp square. */
    Small(32.dp, 8.dp, 13),

    /** 40 dp square; the default size in list rows. */
    ListRow(40.dp, Radius.button, 16),

    /** 44 dp square. */
    Medium(44.dp, Radius.button, 17),

    /** 56 dp square. */
    Large(56.dp, Radius.card, 22),
}
