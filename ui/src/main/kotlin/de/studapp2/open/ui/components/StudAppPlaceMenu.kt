// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Map
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import de.studapp2.open.core.domain.EventPlace
import de.studapp2.open.ui.R
import de.studapp2.open.ui.theme.HitTarget
import de.studapp2.open.ui.theme.studAppColors

/**
 * Where a session takes place. Without [places] – the site offers none, or
 * the lookup has not answered – the free-text [fallback] room becomes a menu
 * that hands it to the map as a search; otherwise each room the site can
 * point to becomes a menu: the map at its coordinates, the site's own room
 * finder, or both. Nothing is opened until the person picks an entry.
 */
@Composable
fun StudAppPlaces(
    fallback: String?,
    places: List<EventPlace>,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (places.isEmpty()) {
        fallback?.takeIf { it.isNotBlank() }?.let {
            Box(modifier) { PlaceMenu(it, EventPlace.mapsSearchUri(it), null, style, color) }
        }
        return
    }
    Column(modifier) {
        places.forEach { StudAppPlaceMenu(it, style, color) }
    }
}

/** One room; a menu when there is somewhere to go, plain text otherwise. */
@Composable
fun StudAppPlaceMenu(place: EventPlace, style: TextStyle, color: Color) {
    PlaceMenu(place.name, place.mapsUri, place.link, style, color)
}

/** [name] as a menu with the [maps] and [finder] entries that exist; plain text without either. */
@Composable
private fun PlaceMenu(name: String, maps: String?, finder: String?, style: TextStyle, color: Color) {
    if (maps == null && finder == null) {
        Text(name, style = style, color = color)
        return
    }
    val context = LocalContext.current
    val open: (String) -> Unit = { uri ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (ignored: ActivityNotFoundException) {
            // No map app or browser on the device: the room name stays readable.
        }
    }
    var expanded by remember { mutableStateOf(false) }
    Box {
        Box(
            Modifier
                .heightIn(min = HitTarget.minimum)
                .clickable(onClickLabel = stringResource(R.string.ui_place_a11y_open), role = Role.Button) {
                    expanded = true
                }
                .testTag("place.menu"),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                name,
                style = style.copy(textDecoration = TextDecoration.Underline),
                color = studAppColors().accentOnSoft,
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            maps?.let { uri ->
                StudAppMenuItem(
                    icon = Icons.Default.Map,
                    text = stringResource(R.string.ui_place_open_map),
                    onClick = {
                        expanded = false
                        open(uri)
                    },
                )
            }
            finder?.let { url ->
                StudAppMenuItem(
                    icon = Icons.AutoMirrored.Filled.OpenInNew,
                    text = stringResource(R.string.ui_place_open_finder),
                    onClick = {
                        expanded = false
                        open(url)
                    },
                )
            }
        }
    }
}
