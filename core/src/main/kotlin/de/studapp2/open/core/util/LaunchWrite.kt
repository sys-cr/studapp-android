// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Launches a write to a store on the device. When it fails, on full storage for
 * example, the app goes on and shows what is stored; the person can try again.
 */
fun CoroutineScope.launchWrite(write: suspend () -> Unit): Job = launch { suspendCatching { write() } }
