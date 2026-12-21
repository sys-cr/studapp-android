// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.login"
    // Robolectric renders the connect screen in the unit tests.
    testOptions.unitTests.isIncludeAndroidResources = true
    testOptions.unitTests.all { it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED") }
}

dependencies {
    // Keeps the site of a browser sign-in across process death (public site data only).
    implementation(libs.kotlinx.serialization.json)
    // QR scanner: CameraX for the preview and frames, ZXing core to decode them.
    // Neither needs Google Play services.
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    implementation(libs.zxing.core)
    // Camera permission request from the connect screen.
    implementation(libs.androidx.activity.compose)
    testImplementation(libs.turbine)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testRuntimeOnly(libs.jupiter.vintage.engine)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
