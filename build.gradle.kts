// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.android.test) apply false
    alias(libs.plugins.baselineprofile) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.roborazzi) apply false
    alias(libs.plugins.kover) apply false
}

// Android defaults (SDK levels, Java target, Compose, JUnit 5) live in the
// convention plugins under build-logic/.
//
// Static analysis is applied to every module from here, so `./gradlew detekt`
// and `./gradlew ktlintCheck` cover the whole tree. Both are documented entry
// points; wiring them once avoids repeating the block in every module script.
//
// Style rules are split by owner: ktlint owns formatting (config in
// .editorconfig), detekt owns complexity and line length (config in
// config/detekt/detekt.yml). Neither reports what the other reports.
//
// Neither tool uses a baseline: a finding fails the build, for old and new code
// alike.
subprojects {
    apply(plugin = "org.jlleitschuh.gradle.ktlint")
    apply(plugin = "io.gitlab.arturbosch.detekt")

    extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
        ignoreFailures.set(false)
        filter {
            exclude { it.file.path.contains("${File.separator}build${File.separator}") }
        }
    }

    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        parallel = true
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    }

    pluginManager.withPlugin("com.android.library") { applyCoverage() }
    pluginManager.withPlugin("com.android.application") { applyCoverage() }
}

// Coverage: Kover measures every Android module's debug unit tests and writes
// a report per module (`koverHtmlReportDebug`, `koverXmlReportDebug`).
//
// Gate: a ratchet, not the target. config/quality/coverage-baseline.properties
// holds each module's measured line and branch coverage; `check` (and
// scripts/check.sh) fails when a module drops below it. Raise a number whenever a
// module improves – the targets (90 % :core/:data,
// 85 % :ui/:feature, 75 % :app, branch coverage) are reached step by step.
val coverageBaseline = java.util.Properties().apply {
    val file = rootProject.file("config/quality/coverage-baseline.properties")
    if (file.exists()) file.reader().use(::load)
}

fun Project.applyCoverage() {
    apply(plugin = "org.jetbrains.kotlinx.kover")
    // ":data:auth" is stored as "data.auth": ':' separates keys in a properties file.
    val key = path.removePrefix(":").replace(':', '.')
    val lineMin = coverageBaseline.getProperty("$key.line")?.toInt()
    val branchMin = coverageBaseline.getProperty("$key.branch")?.toInt()
    extensions.configure<kotlinx.kover.gradle.plugin.dsl.KoverProjectExtension> {
        reports {
            filters {
                excludes {
                    // Generated code, not ours to test.
                    classes("*.BuildConfig", "*.R", "*.R$*", "*_Impl", "*_Impl$*", "*ComposableSingletons*")
                }
            }
            variant("debug") {
                verify {
                    rule("ratchet") {
                        lineMin?.let { minBound(it, kotlinx.kover.gradle.plugin.dsl.CoverageUnit.LINE) }
                        branchMin?.let { minBound(it, kotlinx.kover.gradle.plugin.dsl.CoverageUnit.BRANCH) }
                    }
                }
            }
        }
    }
    tasks.matching { it.name == "check" }.configureEach { dependsOn("koverVerifyDebug") }
}
