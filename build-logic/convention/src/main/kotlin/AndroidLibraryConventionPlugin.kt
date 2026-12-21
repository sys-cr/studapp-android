// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("com.android.library")
        extensions.configure<LibraryExtension> {
            applyAndroidDefaults()
            // A library has no target SDK of its own; its unit tests (Robolectric)
            // run at the app's, not at the newer compile SDK.
            testOptions.targetSdk = TARGET_SDK
            lint.targetSdk = TARGET_SDK
            useJUnit5(this)
        }
    }
}
