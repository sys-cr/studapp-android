// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil.compose.SubcomposeAsyncImage

/**
 * The institution's logo in a square of [size], where it identifies the
 * institution: the connect confirmation and the account row of the settings.
 * Until it is there, and when it cannot be loaded (a format the image loader
 * cannot decode such as SVG, no network), the generic institution symbol in
 * [tint] stands. [logoUrl] must already be cleared for the instance's own host
 * (`Organization.institutionLogoUrl`), as a profile picture is. Decorative: the
 * institution's name next to it carries the meaning.
 */
@Composable
fun StudAppInstitutionLogo(
    logoUrl: String?,
    size: Dp,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    val symbol: @Composable () -> Unit = {
        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = tint, modifier = modifier.size(size))
    }
    if (logoUrl == null) {
        symbol()
    } else {
        SubcomposeAsyncImage(
            model = logoUrl,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier.size(size),
            loading = { symbol() },
            error = { symbol() },
        )
    }
}
