// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.compose.runtime.Composable
import de.studapp2.open.core.domain.Organization

/** Release builds have no demo login. */
@Suppress("FunctionOnlyReturningConstant")
@Composable
internal fun rememberDemoLogin(): ((Organization) -> Unit)? = null
