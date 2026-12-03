/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.frerox.webtoapp.template"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.frerox.webtoapp.template"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            // Keep resource paths & names intact so on-device icon/resource patching
            // can reliably locate mipmap/drawable entries without R8 path shortening.
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }

    androidResources {
        noCompress += listOf("json", "html", "css", "js", "wasm")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(libs.androidx.webkit)
}

// Keep res/mipmap-* and res/drawable-* paths unshortened so on-device icon
// patching can locate them deterministically.
tasks.matching { it.name == "optimizeReleaseResources" }.configureEach {
    enabled = false
}
