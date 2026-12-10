// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 Planet Archives

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing: read from keystore.properties (git-ignored) or environment variables.
// Without either, release builds are produced unsigned. See README "Making a release".
val keystoreProps = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "io.github.thestickybullgod.randomring"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.planetarchives.random_ring"
        minSdk = 26
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.2"

        // Google Play doesn't allow linking to outside donation pages; build for Play with
        // `-Pplay` to leave the Donate button out. All other builds show it.
        buildConfigField("boolean", "SHOW_DONATE", (!providers.gradleProperty("play").isPresent).toString())
    }

    // APKs (GitHub, website) are signed with the app signing key. Play builds (`-Pplay`) are
    // signed with the separate upload key when one is configured (uploadStoreFile & co.); Play
    // then re-signs them with the same app signing key, so both kinds of install match.
    val forPlay = providers.gradleProperty("play").isPresent
    val prefix = if (forPlay && signingValue("uploadStoreFile", "RANDOMRING_UPLOAD_STORE_FILE") != null) "upload" else ""
    fun key(name: String) = if (prefix.isEmpty()) name else prefix + name.replaceFirstChar { it.uppercase() }
    fun env(name: String) = "RANDOMRING_" + (if (prefix.isEmpty()) "" else "UPLOAD_") + name
    val storeFilePath = signingValue(key("storeFile"), env("STORE_FILE"))
    signingConfigs {
        if (storeFilePath != null) {
            create("release") {
                storeFile = rootProject.file(storeFilePath)
                storePassword = signingValue(key("storePassword"), env("STORE_PASSWORD"))
                keyAlias = signingValue(key("keyAlias"), env("KEY_ALIAS"))
                keyPassword = signingValue(key("keyPassword"), env("KEY_PASSWORD"))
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
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Don't embed the encrypted dependency-info block (F-Droid flags it).
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

/** Copies the repository's LICENSE into the APK's assets so the About screen can show it. */
abstract class LicenseAssetTask : DefaultTask() {
    @get:InputFile
    abstract val licenseFile: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.mkdirs()
        licenseFile.get().asFile.copyTo(File(out, "LICENSE.txt"), overwrite = true)
    }
}

val licenseAssets = tasks.register<LicenseAssetTask>("licenseAssets") {
    licenseFile.set(rootProject.layout.projectDirectory.file("LICENSE"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(licenseAssets, LicenseAssetTask::outputDir)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
}
