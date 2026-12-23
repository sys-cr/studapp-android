// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.courseware"
    testOptions.unitTests.isIncludeAndroidResources = true
    // Robolectric reads FileDescriptor internals that newer JDKs lock down.
    testOptions.unitTests.all { it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED") }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.jlatexmath)
    // The page's fixtures live with the domain decoder that reads them.
    testImplementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testRuntimeOnly(libs.jupiter.vintage.engine)
}
