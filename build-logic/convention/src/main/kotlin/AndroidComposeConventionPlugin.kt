// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Plugin
import org.gradle.api.Project

/** Compose compiler, BOM and preview tooling. Apply after an Android plugin. */
class AndroidComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project): Unit = with(target) {
        pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
        extensions.getByType(CommonExtension::class.java).buildFeatures.compose = true
        val bom = dependencies.platform(library("androidx-compose-bom"))
        dependencies.add("implementation", bom)
        dependencies.add("implementation", library("androidx-compose-ui-tooling-preview"))
        dependencies.add("debugImplementation", library("androidx-compose-ui-tooling"))
        dependencies.add("androidTestImplementation", bom)
    }
}
