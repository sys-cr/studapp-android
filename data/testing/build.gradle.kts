// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

// Test-only helpers shared by the unit tests of every module: failure injection
// for the JSON:API transport. Consumed via testImplementation, never shipped.
plugins {
    id("studapp.android.library")
}

android {
    namespace = "de.studapp2.open.data.testing"
}

dependencies {
    api(project(":data:jsonapi"))
    api(libs.ktor.client.mock)
    api(libs.mockk)
    api(libs.kotlinx.coroutines.test)
    implementation(libs.kotlin.reflect)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    testImplementation(libs.jupiter.params)
}
