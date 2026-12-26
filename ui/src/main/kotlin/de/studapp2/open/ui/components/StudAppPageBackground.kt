// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.studapp2.open.ui.theme.studAppColors

/**
 * The calm page surface every screen sits on. The brand shows at the edges of
 * blocks and tiles ([StudAppRimSurface]), not behind the content.
 */
@Composable
fun StudAppPageBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize().background(studAppColors().background)) {
        content()
    }
}
