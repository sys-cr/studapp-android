// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.test")
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "de.studapp2.open.baselineprofile"
    targetProjectPath = ":app"
}

// Profiles are generated on whatever device or emulator is connected; no
// managed devices are declared, so CI never downloads a system image for this.
baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.junit)
    implementation(libs.junit4)
    implementation(libs.androidx.benchmark.macro)
}
