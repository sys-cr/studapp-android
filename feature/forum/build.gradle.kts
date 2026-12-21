// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.forum"
    // Robolectric renders the forum's parts in the unit tests.
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all { it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED") }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(project(":data:sync"))
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testRuntimeOnly(libs.jupiter.vintage.engine)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
