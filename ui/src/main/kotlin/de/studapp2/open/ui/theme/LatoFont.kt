// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import de.studapp2.open.ui.R

/**
 * Lato – the StudApp brand font family.
 * Regular for body copy, Bold for headings and emphasis.
 * Mirrors the iOS `LatoLatin-*` PostScript family.
 *
 * Only Regular + Bold cuts ship, so the intermediate emphasis weights
 * (Medium/SemiBold) are mapped onto the bold TTF. This keeps every weight on a
 * real Lato glyph file – no Roboto fallback and no synthetic fake-bold – while
 * leaving sizes and metrics untouched.
 */
val LatoFamily = FontFamily(
    Font(R.font.lato_regular, FontWeight.Normal, FontStyle.Normal),
    Font(R.font.lato_italic, FontWeight.Normal, FontStyle.Italic),
    Font(R.font.lato_bold, FontWeight.Medium, FontStyle.Normal),
    Font(R.font.lato_bold_italic, FontWeight.Medium, FontStyle.Italic),
    Font(R.font.lato_bold, FontWeight.SemiBold, FontStyle.Normal),
    Font(R.font.lato_bold_italic, FontWeight.SemiBold, FontStyle.Italic),
    Font(R.font.lato_bold, FontWeight.Bold, FontStyle.Normal),
    Font(R.font.lato_bold_italic, FontWeight.Bold, FontStyle.Italic),
)
