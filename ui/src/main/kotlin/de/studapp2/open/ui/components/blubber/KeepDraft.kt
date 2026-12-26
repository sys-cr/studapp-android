// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components.blubber

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * Keeps [draft] when the system ends the process in the background; the screen
 * model holds it in every other case. [onRestore] gets it back when the model
 * starts out empty.
 */
@Composable
fun KeepDraft(draft: Flow<String>, onRestore: (String) -> Unit) {
    var saved by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(draft) {
        if (saved.isNotEmpty() && draft.first().isEmpty()) onRestore(saved)
        draft.collect { saved = it }
    }
}
