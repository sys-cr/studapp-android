// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.courses

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/**
 * Maps the raw Stud.IP course-type id (`sem_types` 1–7) to a localized label,
 * mirroring the iOS `courseTypeLabel`. The domain carries only the raw value;
 * the translation is a pure UI/localization concern. Unknown ids → null.
 */
@Composable
internal fun courseTypeLabel(type: String?): String? = when (type?.trim()) {
    "1" -> stringResource(R.string.course_type_vorlesung)
    "2" -> stringResource(R.string.course_type_seminar)
    "3" -> stringResource(R.string.course_type_uebung)
    "4" -> stringResource(R.string.course_type_praktikum)
    "5" -> stringResource(R.string.course_type_colloquium)
    "6" -> stringResource(R.string.course_type_forschungsgruppe)
    "7" -> stringResource(R.string.course_type_sonstige)
    else -> null
}
