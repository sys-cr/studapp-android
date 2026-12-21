// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Tesseract4Android, the text recognition of the document scanner, is
        // published on JitPack only. Restricted to that one module, so no other
        // dependency can be resolved from a repository that builds on request.
        maven("https://jitpack.io") {
            content { includeModule("com.github.adaptech-cz.Tesseract4Android", "tesseract4android") }
        }
    }
}

rootProject.name = "StudApp2"
include(":app")
// Data layer
include(":data:jsonapi")
include(":data:auth")
include(":data:persistence")
include(":data:sync")
include(":data:mensa")
include(":data:net")
// Test-only: failure injection shared by every module's unit tests.
include(":data:testing")
include(":baselineprofile")
// Domain
include(":core")
// UI
include(":ui")
// Features
include(":feature:login")
include(":feature:courses")
include(":feature:files")
include(":feature:events")
include(":feature:messages")
include(":feature:announcements")
include(":feature:blubber")
include(":feature:catalogue")
include(":feature:settings")
include(":feature:courseware")
include(":feature:forum")
