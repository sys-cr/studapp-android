// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList

/** Saves a list of selected ids as plain strings (bundle-safe). */
internal val IdListSaver: Saver<SnapshotStateList<String>, Any> =
    listSaver(
        save = { it.toList() },
        restore = { mutableStateListOf<String>().apply { addAll(it) } },
    )

/**
 * Remembers the ids picked in a list's selection mode across configuration
 * changes (rotation, language switch) and process recreation.
 */
@Composable
fun rememberSelectedIds(): SnapshotStateList<String> = rememberSaveable(saver = IdListSaver) { mutableStateListOf() }
