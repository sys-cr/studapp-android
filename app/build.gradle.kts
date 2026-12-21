// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

import java.util.Properties

plugins {
    id("studapp.android.application")
    id("studapp.android.compose")
    alias(libs.plugins.baselineprofile)
    alias(libs.plugins.roborazzi)
}

// Release signing is configured out-of-band: an untracked keystore.properties
// (see keystore.properties.example) points at a keystore the maintainer owns.
// Without it, release builds stay unsigned so no key material ever enters git.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// Debug-only local Stud.IP with the app-connect plugin: its base URL
// comes from the developer's own Gradle properties (~/.gradle/gradle.properties or
// -P) or an untracked local.properties – never from the repository. Absent → the
// connect screen offers no local server.
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
fun devProperty(name: String): String =
    providers.gradleProperty(name).orNull ?: localProps.getProperty(name).orEmpty()
fun buildConfigString(value: String): String = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "de.studapp2.open"

    defaultConfig {
        // Package of the Play Store listing; the code namespace is de.studapp2.open.
        applicationId = "studapp.android"
        versionCode = 14
        versionName = "1.0.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // OAuth2 redirect scheme. Every organization registers the same
        // redirect URI de.studapp2.open:/oauth2/callback for the app.
        manifestPlaceholders["appAuthRedirectScheme"] = "de.studapp2.open"

        // Screens are excluded from recents thumbnails and captures in every build.
        // Only a debug build can opt out, via -Pstudapp.allowScreenCapture=true,
        // for screenshot tooling; release always keeps the flag.
        buildConfigField("boolean", "ALLOW_SCREEN_CAPTURE", "false")
    }

    signingConfigs {
        // Populated only when keystore.properties is present; otherwise the
        // release build produces an unsigned bundle.
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            val allowCapture = providers.gradleProperty("studapp.allowScreenCapture").orNull == "true"
            buildConfigField("boolean", "ALLOW_SCREEN_CAPTURE", allowCapture.toString())
            // Read only by src/debug (DevServer.kt); release has no such field.
            buildConfigField("String", "STUDIP_DEV_BASE_URL", buildConfigString(devProperty("studip.dev.baseUrl")))
        }
    }
    buildFeatures {
        buildConfig = true
    }
    testOptions {
        // Robolectric-rendered snapshot tests need the merged resources.
        unitTests.isIncludeAndroidResources = true
        // Robolectric on SDK 36 reaches into JDK internals for shared memory.
        unitTests.all { it.jvmArgs("--add-opens=java.base/jdk.internal.access=ALL-UNNAMED") }
    }
    androidResources {
        // Declares de + en to the system so the language can be picked per app.
        generateLocaleConfig = true
    }
    lint {
        // Only block on errors introduced by our code – ignore upstream version-bump suggestions
        abortOnError = true
        warningsAsErrors = false
        disable += setOf(
            "OldTargetApi", // targetSdk intentionally fixed to tested version
            "GradleDependency", // version bumps managed in libs.versions.toml explicitly
            "AndroidGradlePluginVersion", // Gradle version managed explicitly
            "RedundantLabel", // cosmetic
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(project(":data:auth"))
    implementation(project(":data:jsonapi"))
    implementation(project(":data:mensa"))
    implementation(project(":data:persistence"))
    implementation(project(":data:sync"))
    implementation(project(":data:net"))
    implementation(project(":feature:login"))
    implementation(project(":feature:courses"))
    implementation(project(":feature:files"))
    implementation(project(":feature:events"))
    implementation(project(":feature:messages"))
    implementation(project(":feature:announcements"))
    implementation(project(":feature:blubber"))
    implementation(project(":feature:catalogue"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:courseware"))
    implementation(project(":feature:forum"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    // AppAuth direct dependency – needed for lint to resolve RedirectUriReceiverActivity in manifest
    implementation(libs.appauth)
    // DI
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    // Room runtime – needed for Room.databaseBuilder in DI module
    implementation(libs.room.runtime)
    // Home-screen widget (Glance)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    // Background news-notification polling
    implementation(libs.androidx.work.runtime.ktx)
    // Installs the bundled baseline profile on devices without Play-side compilation
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    // The teardown storage test seeds the image loader's real disk cache.
    testImplementation(libs.coil.compose)
    // Writes token stores in the old EncryptedSharedPreferences format, so the
    // migration test reads what earlier versions of the app really left behind.
    testImplementation(libs.androidx.security.crypto)
    // Snapshot tests run on JUnit 4 (Robolectric) next to the JUnit 5 unit tests.
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testRuntimeOnly(libs.jupiter.vintage.engine)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.accessibility)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// Snapshot reference images are test inputs, so a changed image re-runs the comparison.
tasks.withType<Test>().configureEach {
    inputs.dir("src/test/snapshots").withPathSensitivity(PathSensitivity.RELATIVE).optional()
}
