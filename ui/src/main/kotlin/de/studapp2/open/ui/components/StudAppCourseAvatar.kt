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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.studAppColors

/**
 * Course chip – a rounded square filled from the course palette with up to two
 * white initials on top. Mirrors the SwiftUI `StudAppCourseAvatar` (rounded
 * square, not circle, to differ from the round profile avatar bubble).
 *
 * No domain-type dependency: the caller picks [backgroundColor] from the palette
 * (e.g. `studAppColors().colorForCourseId(id)`).
 *
 * With an [imageUrl] (the picture the course set in Stud.IP) the square shows
 * that picture instead; the monogram stays while it loads and if it fails.
 */
@Composable
fun StudAppCourseAvatar(
    backgroundColor: Color,
    monogram: String,
    modifier: Modifier = Modifier,
    size: StudAppCourseAvatarSize = StudAppCourseAvatarSize.ListRow,
    imageUrl: String? = null,
) {
    if (imageUrl == null) {
        MonogramSquare(backgroundColor, monogram, modifier, size)
    } else {
        SubcomposeAsyncImage(
            model = imageUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size.dimension)
                .clip(RoundedCornerShape(size.corner))
                .clearAndSetSemantics {},
            loading = { MonogramSquare(backgroundColor, monogram, Modifier, size) },
            error = { MonogramSquare(backgroundColor, monogram, Modifier, size) },
        )
    }
}

@Composable
private fun MonogramSquare(
    backgroundColor: Color,
    monogram: String,
    modifier: Modifier,
    size: StudAppCourseAvatarSize,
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
            // The square does not grow with the font scale, so neither do its letters.
            fontSize = with(LocalDensity.current) { size.fontSize.toSp() },
            maxLines = 1,
        )
    }
}

/**
 * Size presets for [StudAppCourseAvatar].
 *
 * @property dimension Edge length of the square.
 * @property corner Corner radius.
 * @property fontSize Initials size; it fits the square, whatever the font scale.
 */
enum class StudAppCourseAvatarSize(val dimension: Dp, val corner: Dp, val fontSize: Dp) {
    /** 40 dp square; the default size in list rows. */
    ListRow(40.dp, Radius.button, 16.dp),

    /** 44 dp square. */
    Medium(44.dp, Radius.button, 17.dp),
}
