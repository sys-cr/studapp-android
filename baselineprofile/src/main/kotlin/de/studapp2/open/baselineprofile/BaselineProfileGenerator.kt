// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile for the path every install takes first: cold
 * start into the connect screen, including typing an address.
 *
 * Signed-in screens need real credentials, and the credential-free demo entry
 * exists only in debug builds, so they are not part of the generated profile.
 *
 *     ./gradlew :app:generateReleaseBaselineProfile
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startupAndConnectScreen() = rule.collect(
        packageName = targetPackage(),
        includeInStartupProfile = true,
    ) {
        pressHome()
        startActivityAndWait()
        useConnectScreen()
    }
}

/** The plugin passes the variant's application id; release has no suffix. */
internal fun targetPackage(): String {
    val arguments = InstrumentationRegistry.getArguments()
    return arguments.getString("targetAppId") ?: "studapp.android"
}
