// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courseware

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle

/**
 * The text styles of the iOS reader by their iOS names, so each Courseware
 * text can be checked against the iOS view it mirrors.
 */
internal object CoursewareType {
    /** 22 bold: page and list titles. */
    val title2: TextStyle @Composable get() = MaterialTheme.typography.headlineMedium

    /** 20 bold: section names of tabs. */
    val title3: TextStyle @Composable get() = MaterialTheme.typography.headlineSmall

    /** 17 bold: row titles. */
    val headline: TextStyle @Composable get() = MaterialTheme.typography.titleLarge

    /** 17 regular: running text. */
    val body: TextStyle @Composable get() = MaterialTheme.typography.bodyLarge

    /** 15 regular: second lines. */
    val subheadline: TextStyle @Composable get() = MaterialTheme.typography.bodySmall

    /** 13 regular: notes and labels. */
    val footnote: TextStyle @Composable get() = MaterialTheme.typography.labelMedium

    /** 12 regular: the language over code. */
    val caption: TextStyle @Composable get() = MaterialTheme.typography.labelSmall
}
