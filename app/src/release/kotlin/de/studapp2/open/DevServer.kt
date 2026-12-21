// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

/** Release builds have no local development server. */
@Suppress("FunctionOnlyReturningConstant")
internal fun devServerHost(): String? = null
