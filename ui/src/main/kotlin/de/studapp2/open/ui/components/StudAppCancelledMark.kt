// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.studAppColors

/**
 * The mark on a session Stud.IP lists as cancelled: icon, colour and word
 * together, so the status never rests on colour alone.
 */
@Composable
fun StudAppCancelledMark(modifier: Modifier = Modifier) {
    val colors = studAppColors()
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Filled.Cancel,
            contentDescription = null,
            tint = colors.dangerOnSurface,
            modifier = Modifier.size(16.dp),
        )
        Text(
            stringResource(R.string.ui_session_cancelled),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = colors.dangerOnSurface,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
