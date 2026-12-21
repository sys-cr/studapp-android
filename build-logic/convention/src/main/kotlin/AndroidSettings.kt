// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.kotlin.dsl.getByType

internal const val COMPILE_SDK = 37
internal const val COMPILE_SDK_MINOR = 1
internal const val MIN_SDK = 33
internal const val TARGET_SDK = 36

internal val Project.libs: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun Project.library(alias: String) = libs.findLibrary(alias).get()

/** SDK levels and Java target shared by every Android module. */
internal fun CommonExtension.applyAndroidDefaults() {
    compileSdk {
        version = release(COMPILE_SDK) { minorApiLevel = COMPILE_SDK_MINOR }
    }
    defaultConfig.minSdk = MIN_SDK
    compileOptions.sourceCompatibility = JavaVersion.VERSION_11
    compileOptions.targetCompatibility = JavaVersion.VERSION_11
}

/** Local unit tests run on JUnit 5. */
internal fun Project.useJUnit5(android: CommonExtension) {
    android.testOptions.unitTests.all { it.useJUnitPlatform() }
    dependencies.add("testImplementation", library("jupiter-api"))
    dependencies.add("testRuntimeOnly", library("jupiter-engine"))
    dependencies.add("testRuntimeOnly", library("platform-launcher"))
}
