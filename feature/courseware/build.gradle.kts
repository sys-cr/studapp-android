// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.courseware"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    // The page's fixtures live with the domain decoder that reads them.
    testImplementation(libs.kotlinx.serialization.json)
}
