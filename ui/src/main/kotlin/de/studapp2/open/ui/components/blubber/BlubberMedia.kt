// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Photo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * A picture in a message.
 *
 * @property url Where the picture lives.
 * @property isLoadable Whether the app may fetch it: only pictures on the
 *   institution's own host are. One from anywhere else would tell a third
 *   party that, and when, someone read the message.
 * @property isOpenable Whether a tap may open the address outside the app.
 */
data class BlubberImageSource(val url: String, val isLoadable: Boolean, val isOpenable: Boolean)

/**
 * Localised wording of the picture tiles.
 *
 * @property image Names a picture for screen readers.
 * @property external Shown on a picture the app does not fetch.
 * @property open What a tap does, for screen readers.
 */
data class BlubberImageLabels(val image: String, val external: String, val open: String)

/**
 * The pictures of a message, below its text, one fixed 4:3 tile each, so the
 * timeline never jumps while they arrive. A tap opens the picture outside the
 * app; a picture from a foreign host is never fetched, its tile says so.
 *
 * @param images The pictures, in the order of the message.
 * @param labels Localised wording.
 * @param onOpen Opens a picture's address outside the app.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberMessageImages(
    images: List<BlubberImageSource>,
    labels: BlubberImageLabels,
    onOpen: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (images.isEmpty()) return
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        images.forEach { image ->
            BlubberImageTile(image = image, labels = labels, onOpen = { onOpen(image.url) })
        }
    }
}

@Composable
private fun BlubberImageTile(image: BlubberImageSource, labels: BlubberImageLabels, onOpen: () -> Unit) {
    val colors = studAppColors()
    val shape = RoundedCornerShape(Radius.button)
    Box(
        modifier = Modifier
            .size(width = TILE_WIDTH.dp, height = (TILE_WIDTH * 3 / 4).dp)
            .clip(shape)
            .background(colors.backgroundSecondary)
            .border(1.dp, colors.onBackground.copy(alpha = HAIRLINE_ALPHA), shape)
            .clickable(enabled = image.isOpenable, onClick = onOpen)
            .clearAndSetSemantics {
                contentDescription =
                    if (image.isOpenable && !image.isLoadable) "${labels.image}. ${labels.external}" else labels.image
                if (!image.isOpenable) return@clearAndSetSemantics
                role = Role.Button
                onClick(label = labels.open) {
                    onOpen()
                    true
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (image.isLoadable) {
            // The glyph stands in until the picture covers it, and stays when
            // the picture never arrives.
            Icon(
                imageVector = Icons.Outlined.Photo,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(GLYPH_SIZE.dp),
            )
            AsyncImage(
                model = image.url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.padding(Spacing.s),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Download,
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(GLYPH_SIZE.dp),
                )
                Text(
                    text = if (image.isOpenable) labels.external else labels.image,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** Width of a picture tile. */
private const val TILE_WIDTH = 220
private const val GLYPH_SIZE = 26
private const val HAIRLINE_ALPHA = 0.08f
