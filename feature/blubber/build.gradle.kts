// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.blubber"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(project(":data:sync"))
    // The clipboard check needs the framework's ClipData and PersistableBundle.
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testRuntimeOnly(libs.jupiter.vintage.engine)
}
