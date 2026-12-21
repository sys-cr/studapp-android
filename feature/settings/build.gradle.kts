// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

plugins {
    id("studapp.android.feature")
}

android {
    namespace = "de.studapp2.open.feature.settings"
}

dependencies {
    implementation(libs.androidx.activity.compose)
}

/**
 * Copies the licence texts from the repository root into the assets under
 * `licenses/` (AppAttribution.LICENSE_ASSET_DIR), so the app ships exactly the
 * files the repository publishes – there is no second copy to drift.
 */
abstract class CopyLicenseTexts : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val texts: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val target = outputDir.get().asFile.resolve("licenses")
        target.deleteRecursively()
        target.mkdirs()
        texts.files.forEach { text ->
            check(text.isFile && text.length() > 0) { "Licence text missing or empty: $text" }
            text.copyTo(target.resolve(text.name))
        }
    }
}

val copyLicenseTexts = tasks.register<CopyLicenseTexts>("copyLicenseTexts") {
    texts.from(
        rootProject.file("LICENSES/GPL-3.0-or-later.txt"),
        rootProject.file("SUPPLEMENTAL-TERMS.txt"),
        rootProject.file("LICENSE.STORE-EXCEPTION.md"),
        rootProject.file("THIRD-PARTY-NOTICES"),
    )
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(copyLicenseTexts, CopyLicenseTexts::outputDir)
    }
}
