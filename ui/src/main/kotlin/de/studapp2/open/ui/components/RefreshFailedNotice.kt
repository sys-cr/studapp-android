// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.ui.components

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import de.studapp2.open.ui.R
import kotlinx.coroutines.flow.Flow

/** Says for each of [failures] that a refresh failed and the list still shows what it had. */
@Composable
fun RefreshFailedNotice(failures: Flow<Unit>) {
    val context = LocalContext.current
    val text = stringResource(R.string.ui_refresh_failed)
    LaunchedEffect(failures, text) {
        failures.collect { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }
}
