// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.settings

import de.studapp2.open.core.domain.ExternalLinkType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The "Meine Hochschule" rows fall back to a label of their own per link type. */
class HochschulLinkLabelTest {

    @Test
    fun `every link type has a distinct default label`() {
        val labels = ExternalLinkType.entries.map { it.defaultLabelRes() }

        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `the privacy link reuses the label of the privacy screen`() {
        assertEquals(R.string.privacy_institution_link, ExternalLinkType.PrivacyPolicy.defaultLabelRes())
    }
}
