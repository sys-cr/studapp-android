// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

import org.gradle.api.Plugin
import org.gradle.api.Project

/** A feature module: library + Compose + the shared UI and domain layers. */
class AndroidFeatureConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("studapp.android.library")
        pluginManager.apply("studapp.android.compose")
        listOf(
            "androidx-compose-ui",
            "androidx-compose-material3",
            "kotlinx-coroutines-android",
            "androidx-lifecycle-viewmodel-compose",
            "androidx-lifecycle-runtime-compose",
        ).forEach { dependencies.add("implementation", library(it)) }
        dependencies.add("implementation", project(":core"))
        dependencies.add("implementation", project(":ui"))
        dependencies.add("testImplementation", library("kotlinx-coroutines-test"))
        dependencies.add("testImplementation", library("mockk"))
    }
}
