// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.library")
}

android {
    namespace = "de.studapp2.open.data.auth"

    // AppAuth's manifest needs the redirect scheme. A library manifest does
    // not merge its dependencies, so this only reaches the test APK.
    defaultConfig {
        manifestPlaceholders["appAuthRedirectScheme"] = "de.studapp2.open"
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":data:net"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.appauth)
    // Ephemeral Custom Tabs for the first sign-in after a sign-out (1.9+).
    implementation(libs.androidx.browser)
    // Only to read the old EncryptedSharedPreferences files once for their migration.
    implementation(libs.tink.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    // Real AppAuth responses and intents for the sign-in answer checks.
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testRuntimeOnly(libs.jupiter.vintage.engine)
}
