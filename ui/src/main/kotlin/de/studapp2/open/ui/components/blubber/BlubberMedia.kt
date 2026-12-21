// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.studapp2.open.ui.theme.Radius
import de.studapp2.open.ui.theme.Spacing
import de.studapp2.open.ui.theme.studAppColors

/**
 * Pictures that belong to a message, as small tiles under the bubble.
 *
 * Only addresses the caller has cleared are passed in: a picture from
 * somewhere else would tell a third party that – and when – someone read the
 * message, which is exactly what a chat must not leak.
 *
 * @param urls Addresses already checked against the institution's own host.
 * @param contentDescription Localised wording for a picture.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberMessageImages(
    urls: List<String>,
    contentDescription: String,
    modifier: Modifier = Modifier,
) {
    if (urls.isEmpty()) return
    Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        urls.forEach { url ->
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(IMAGE_TILE_SIZE.dp)
                    .clip(RoundedCornerShape(Radius.button)),
            )
        }
    }
}

/**
 * Stands in for a picture hosted somewhere other than the institution, which
 * the app refuses to fetch. Tapping it hands the address to the browser, where
 * the decision is the reader's own.
 *
 * @param label Localised explanation of why the picture is not shown.
 * @param onOpen Opens the picture outside the app.
 * @param modifier Layout modifier.
 */
@Composable
fun BlubberExternalImageNotice(label: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val colors = studAppColors()
    TextButton(onClick = onOpen, modifier = modifier) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(Spacing.xxs))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
        )
    }
}

private const val IMAGE_TILE_SIZE = 96
