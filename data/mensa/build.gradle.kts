// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.library")
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "de.studapp2.open.data.mensa"
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(project(":data:net"))
    testImplementation(libs.jupiter.params)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.ktor.client.mock)
}
