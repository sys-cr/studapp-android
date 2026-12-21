// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.studapp2.open.ui.theme.studAppColors

/**
 * Size presets for [StudAppIconTile].
 *
 * @property tile Edge length of the tile.
 * @property glyph Size of the icon inside the tile.
 * @property corner Corner radius of the tile.
 */
enum class StudAppIconTileSize(val tile: Dp, val glyph: Dp, val corner: Dp) {
    /** 32 dp tile with an 18 dp glyph. */
    Standard(32.dp, 18.dp, 8.dp),

    /** 24 dp tile with a 14 dp glyph. */
    Compact(24.dp, 14.dp, 6.dp),
}

/** Icon shown inside a [StudAppIconTile]. */
sealed interface StudAppIconTileSource {
    /**
     * A Stud.IP custom symbol.
     *
     * @property symbol The symbol to render.
     */
    data class StudApp(val symbol: StudAppSymbol) : StudAppIconTileSource

    /**
     * A Material vector icon.
     *
     * @property image The vector to render.
     */
    data class Vector(val image: ImageVector) : StudAppIconTileSource
}

/**
 * Brand-tinted rounded-square tile around an icon. Mirrors the SwiftUI
 * `StudAppIconTile` – `accentSoft` fill + brand-tinted glyph, guaranteeing
 * contrast in both light and dark mode. The icon source is either a Stud.IP
 * custom symbol or a Material vector fallback.
 */
@Composable
fun StudAppIconTile(
    source: StudAppIconTileSource,
    modifier: Modifier = Modifier,
    size: StudAppIconTileSize = StudAppIconTileSize.Standard,
) {
    val colors = studAppColors()
    Box(
        modifier = modifier
            .size(size.tile)
            .background(colors.accentSoft, RoundedCornerShape(size.corner))
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        when (source) {
            is StudAppIconTileSource.StudApp -> StudAppIcon(
                symbol = source.symbol,
                contentDescription = null,
                size = size.glyph,
                tint = colors.accentOnSoft,
            )
            is StudAppIconTileSource.Vector -> Icon(
                imageVector = source.image,
                contentDescription = null,
                tint = colors.accentOnSoft,
                modifier = Modifier.size(size.glyph),
            )
        }
    }
}
