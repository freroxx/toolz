/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package com.frerox.toolz.data.webtoapp.build

import android.Manifest
import android.content.Context
import com.frerox.toolz.data.webtoapp.NativeFeaturesConfig
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import com.frerox.toolz.data.webtoapp.WebToAppBuildSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Exports a complete, standalone Android Studio / Gradle project (.zip) targeting
 * API 36 so users can build Play Store AABs or customize native code on desktop/CI.
 */
@Singleton
class StudioProjectExporter @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun exportProjectZip(
        project: WebAppProjectEntity,
        dest: OutputStream,
        buildSettings: WebToAppBuildSettings = WebToAppBuildSettings(),
    ) = withContext(Dispatchers.IO) {
        val safeSdk = buildSettings.validated()
        val nf = runCatching { json.decodeFromString<NativeFeaturesConfig>(project.nativeFeaturesJson) }
            .getOrElse { NativeFeaturesConfig() }
        val icons = IconAndAssetPackager.buildResourceReplacements(project)
        val configBytes = IconAndAssetPackager.buildConfigJsonBytes(context, project)
        val webAssets = IconAndAssetPackager.packageLocalWebAssets(project)

        ZipOutputStream(dest.buffered()).use { zos ->
            fun addText(path: String, text: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(text.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            fun addBytes(path: String, bytes: ByteArray) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(bytes)
                zos.closeEntry()
            }

            addText("settings.gradle.kts", settingsGradle(project.appName))
            addText("build.gradle.kts", rootBuildGradle())
            addText("gradle.properties", gradleProperties())
            addText("app/build.gradle.kts", appBuildGradle(project, safeSdk))
            addText("app/src/main/AndroidManifest.xml", manifestXml(project, nf))
            addText("app/src/main/res/values/strings.xml", "<resources><string name=\"app_name\">${escapeXml(project.appName)}</string></resources>\n")
            addText("app/src/main/res/values/themes.xml", themesXml())
            addText("app/src/main/res/xml/file_paths.xml", filePathsXml())
            addText("app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml", adaptiveIconXml())
            addText("app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml", adaptiveIconXml())

            for ((resPath, bytes) in icons) {
                val clean = resPath.replace("-v4/", "/")
                addBytes("app/src/main/$clean", bytes)
            }

            addBytes("app/src/main/assets/webtoapp_config.json", configBytes)
            for (asset in webAssets) {
                addBytes("app/src/main/${asset.name}", asset.bytes)
            }

            // Bundle complete :webtoapp-runtime Kotlin sources so ./gradlew bundleRelease works out of the box
            val runtimeSources = runCatching { context.assets.list("webtoapp_runtime_src").orEmpty().toList() }
                .getOrElse { emptyList() }
            for (fileName in runtimeSources) {
                if (!fileName.endsWith(".kt")) continue
                val srcBytes = context.assets.open("webtoapp_runtime_src/$fileName").use { it.readBytes() }
                addBytes("app/src/main/java/com/frerox/webtoapp/template/$fileName", srcBytes)
            }

            addText(
                ".github/workflows/build-aab.yml",
                """
                name: Build Android App Bundle (AAB)
                on:
                  workflow_dispatch:
                  push:
                    branches: [ main, master ]
                jobs:
                  bundle:
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - uses: actions/setup-java@v4
                        with:
                          distribution: temurin
                          java-version: 17
                      - uses: gradle/actions/setup-gradle@v4
                        with:
                          gradle-version: '8.11.1'
                      - run: gradle bundleRelease --no-daemon
                      - uses: actions/upload-artifact@v4
                        with:
                          name: app-release-aab
                          path: app/build/outputs/bundle/release/*.aab
                """.trimIndent() + "\n",
            )

            addText(
                "README.md",
                """
                # ${project.appName} (${project.packageId})

                Generated by **Toolz Web-to-App Studio**.

                ## Build APK or Play Store AAB
                1. Open this folder in Android Studio (AGP 8.9+ / JDK 17) or run `gradle bundleRelease` locally.
                2. All `:webtoapp-runtime` Kotlin sources are already bundled under `app/src/main/java/com/frerox/webtoapp/template/`.
                3. Or push to GitHub and trigger `.github/workflows/build-aab.yml` to build a Play Store `.aab` artifact automatically.
                """.trimIndent() + "\n",
            )
        }
    }

    private fun settingsGradle(appName: String): String = """
        pluginManagement {
            repositories {
                google()
                mavenCentral()
                gradlePluginPortal()
            }
        }
        dependencyResolutionManagement {
            repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
            repositories {
                google()
                mavenCentral()
            }
        }
        rootProject.name = "${appName.replace("\"", "")}"
        include(":app")
    """.trimIndent() + "\n"

    private fun rootBuildGradle(): String = """
        plugins {
            id("com.android.application") version "8.9.1" apply false
            id("org.jetbrains.kotlin.android") version "2.1.20" apply false
        }
    """.trimIndent() + "\n"

    private fun gradleProperties(): String = """
        org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
        android.useAndroidX=true
        kotlin.code.style=official
    """.trimIndent() + "\n"

    private fun appBuildGradle(p: WebAppProjectEntity, sdk: WebToAppBuildSettings): String = """
        plugins {
            id("com.android.application")
            id("org.jetbrains.kotlin.android")
        }

        android {
            namespace = "${p.packageId}"
            compileSdk = ${sdk.compileSdk}

            defaultConfig {
                applicationId = "${p.packageId}"
                minSdk = ${sdk.minSdk}
                targetSdk = ${sdk.targetSdk}
                versionCode = ${p.versionCode}
                versionName = "${p.versionName}"
            }

            buildTypes {
                release {
                    isMinifyEnabled = true
                    isShrinkResources = true
                }
            }

            compileOptions {
                sourceCompatibility = JavaVersion.VERSION_17
                targetCompatibility = JavaVersion.VERSION_17
            }
            kotlinOptions { jvmTarget = "17" }
        }

        dependencies {
            implementation("androidx.core:core-ktx:1.16.0")
            implementation("androidx.appcompat:appcompat:1.7.0")
            implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
            implementation("androidx.webkit:webkit:1.14.0")
        }
    """.trimIndent() + "\n"

    private fun manifestXml(p: WebAppProjectEntity, nf: NativeFeaturesConfig): String {
        val perms = buildList {
            add(Manifest.permission.INTERNET)
            add(Manifest.permission.ACCESS_NETWORK_STATE)
            if (nf.allowCamera) add(Manifest.permission.CAMERA)
            if (nf.allowMicrophone) add(Manifest.permission.RECORD_AUDIO)
            if (nf.allowLocation) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (nf.allowNotifications) add(Manifest.permission.POST_NOTIFICATIONS)
        }.joinToString("\n    ") { """<uses-permission android:name="$it" />""" }

        return """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                $perms

                <application
                    android:allowBackup="false"
                    android:icon="@mipmap/ic_launcher"
                    android:label="@string/app_name"
                    android:roundIcon="@mipmap/ic_launcher_round"
                    android:theme="@style/Theme.WebToApp"
                    android:usesCleartextTraffic="${p.allowHttp}">
                    <activity
                        android:name="com.frerox.webtoapp.template.WebAppActivity"
                        android:exported="true"
                        android:configChanges="orientation|screenSize|smallestScreenSize|screenLayout|keyboardHidden|uiMode">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent() + "\n"
    }

    private fun themesXml(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <resources>
            <style name="Theme.WebToApp" parent="Theme.AppCompat.DayNight.NoActionBar" />
        </resources>
    """.trimIndent() + "\n"

    private fun filePathsXml(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <paths>
            <cache-path name="shared_cache" path="." />
            <files-path name="shared_files" path="." />
        </paths>
    """.trimIndent() + "\n"

    private fun adaptiveIconXml(): String = """
        <?xml version="1.0" encoding="utf-8"?>
        <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
            <background android:drawable="@drawable/ic_launcher_background" />
            <foreground android:drawable="@drawable/ic_launcher_foreground" />
        </adaptive-icon>
    """.trimIndent() + "\n"

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
