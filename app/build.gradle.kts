/*
 * Copyright (C) 2026 Toolz Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

import java.util.Properties
import java.io.FileInputStream
import java.security.KeyStore
import java.security.MessageDigest

// Read local.properties for Supabase credentials
val localProperties = Properties().also { props ->
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) props.load(FileInputStream(localFile))
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.parcelize)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.devtools.ksp)
    alias(libs.plugins.hilt.android)
}

// H-10 FIX (reviewwhisper.md): export Room schemas so every future version bump ships
// with a reviewable schema diff and an explicit Migration. fallbackToDestructiveMigration
// was already removed (it wiped E2EE history on drift); without exported schemas the next
// bump would crash every installed client with "migration not found".
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

android {
    namespace = "com.frerox.toolz"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.frerox.toolz"
        minSdk = 26 // Android 8.0 Oreo: lowest API supporting AutofillService, NotificationChannel, ClipDescription.getTimestamp, and WebToApp runtime (Liquid Glass blur/lens degrade gracefully below API 31/33)
        targetSdk = 37
        // MUST bump with every DB schema/version change; never reuse.
        versionCode = 20
        versionName = "1.1.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Supabase config — set these in local.properties:
        // SUPABASE_URL=https://your-project-id.supabase.co
        // SUPABASE_ANON_KEY=your-anon-key
        buildConfigField("String", "SUPABASE_URL", "\"${localProperties.getProperty("SUPABASE_URL", "")}\"") 
        buildConfigField("String", "SUPABASE_ANON_KEY", "\"${localProperties.getProperty("SUPABASE_ANON_KEY", "")}\"")
        // InnerTube API key — public YouTube web key, but externalized to local.properties for open-source hygiene
        // and easy rotation without code change. If blank, InnerTube is disabled and NewPipe extractor is used.
        // See local.properties.example
        buildConfigField("String", "INNER_TUBE_API_KEY", "\"${localProperties.getProperty("INNER_TUBE_API_KEY", "")}\"")
        // Media Downloader — toolz-downloadz-api v1 (TikTok, Instagram, YouTube).
        // This is a public base URL; anonymous sessions replace embedded API keys.
        buildConfigField("String", "DOWNLOADZ_API_URL", "\"${localProperties.getProperty("DOWNLOADZ_API_URL", "https://toolz-downloadz-api.vercel.app")}\"")
        // UnifiedPush VAPID public key (RFC 8292, base64url uncompressed point, 87 chars).
        // This is the PUBLIC half — safe to commit; the private JWK lives only in the
        // whisper-push-send Edge Function env (WHISPER_VAPID_JWK). Override in
        // local.properties to rotate; regenerate with scripts/generate-vapid-keys.sh.
        buildConfigField("String", "WHISPER_VAPID_PUBLIC_KEY", "\"${localProperties.getProperty("WHISPER_VAPID_PUBLIC_KEY", "BLcdRCiO9c8ef3mKY8rq4_0Ha-HKJpWtaNFLZ727Xjy1zuUWwkiQv1iC1JMG1dLG4kHHkeHbanBXKkaljOm3VEw")}\"")
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = false
        }
    }

    val keystorePropertiesFile = rootProject.file("keystore.properties")
    val keystoreProperties = Properties()
    if (keystorePropertiesFile.exists()) {
        keystoreProperties.load(FileInputStream(keystorePropertiesFile))
    }

    signingConfigs {
        create("release") {
            if (keystoreProperties.isEmpty) {
                // Fallback to debug for local development convenience
                storeFile = file(System.getProperty("user.home") + "/.android/debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            } else {
                storeFile = file(keystoreProperties["storeFile"] as String)
                storePassword = keystoreProperties["storePassword"] as String
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
            }
        }
    }

    // Resolve the release signing certificate SHA-256 automatically when not
    // explicitly overridden in local.properties (e.g. Play App Signing cert).
    val pinnedSignerSha256: String = localProperties.getProperty("TOOLZ_PINNED_SIGNER_SHA256", "").ifBlank {
        runCatching {
            val rel = signingConfigs.getByName("release")
            val ksFile = rel.storeFile
            if (ksFile != null && ksFile.exists()) {
                val ks = KeyStore.getInstance(KeyStore.getDefaultType())
                ksFile.inputStream().use { ks.load(it, rel.storePassword?.toCharArray()) }
                val cert = ks.getCertificate(rel.keyAlias)
                if (cert != null) {
                    val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
                    digest.joinToString("") { "%02x".format(it) }
                } else ""
            } else ""
        }.getOrDefault("")
    }
    defaultConfig.buildConfigField("String", "TOOLZ_PINNED_SIGNER_SHA256", "\"$pinnedSignerSha256\"")

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/*.version"
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/NOTICE*"
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
        disable += "ExtraTranslation"
        // Legacy debt is frozen in lint-baseline.xml (regenerate with
        // :app:updateLintBaseline); CI fails only on issues beyond it.
        baseline = file("lint-baseline.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
        viewBinding = true
        aidl = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // backdrop-android 2.0.2 requires compiling against API 37.2 or later
    // (checkDebugAarMetadata enforces the library's declared compileSdk).
    compileSdkMinor = 2
}


kotlin {
    compilerOptions {
        freeCompilerArgs.add("-opt-in=androidx.media3.common.util.UnstableApi")
    }

    jvmToolchain(17)
}

configurations.all {
    resolutionStrategy {
        force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    // ── Liquid Glass (Apache 2.0, compatible with GPL-3.0) ──────────────────
    implementation("io.github.kyant0:backdrop-android:2.0.2")
    implementation("io.github.kyant0:shapes-android:1.2.1")

    implementation(libs.androidx.core.ktx)
    // DocumentFile is used directly (MusicRepository, VoiceRecorderViewModel)
    // but is no longer pulled in transitively by core-ktx, so declare it.
    implementation("androidx.documentfile:documentfile:1.1.0")
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.ui.viewbinding)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.navigation.compose)
    implementation("androidx.navigationevent:navigationevent:1.2.0")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive)
    implementation(libs.androidx.compose.material3.adaptive.layout)
    implementation(libs.androidx.compose.material3.adaptive.navigation)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.material3.windowSizeClass)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.palette.ktx)
    
    // Coil 3
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.video)

    implementation(libs.retrofit)
    implementation(libs.converter.moshi)
    implementation(libs.converter.kotlinx.serialization)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.accompanist.permissions)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.fragment.ktx)
    // PDF text layer — Apache-2.0, embedded-text extraction / TOC / metadata.
    // Rendering stays on android.graphics.pdf.PdfRenderer (zero native bloat);
    // androidx.pdf viewer removed (unused beta, duplicated renderer, unthemable).
    implementation(libs.pdfbox.android)
    implementation(libs.logging.interceptor)
    implementation(libs.okhttp)
    implementation(libs.okhttp.dnsoverhttps)
    implementation(libs.moshi.kotlin)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.material)
    // ZXing Android Embedded — replaces com.google.mlkit:barcode-scanning (F-Droid compliant)
    // zxing-core already pulled in transitively; listed explicitly for clarity
    implementation(libs.zxing.core)
    // ONNX Runtime Mobile — quality-tier segmentation (U2Net/RVM/ISNet/BiRefNet).
    // MIT licensed, MavenCentral, per-ABI .so ships via existing ABI splits
    // (~+32 MB arm64-v8a, ~+23 MB armeabi-v7a). Models stay download-on-demand.
    implementation(libs.onnxruntime.android)
    // Tesseract4Android — replaces com.google.mlkit:text-recognition-* (F-Droid compliant)
    // Latin script covers English, French, Brazilian Portuguese, and Spanish.
    implementation(libs.tesseract4android)
    implementation(libs.exp4j)
    implementation(libs.jsoup)
    implementation(libs.commonmark)
    implementation(libs.androidsvg)
    implementation(libs.androidx.webkit)
    
    // WorkManager
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)

    // Glance (Widgets)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)

    // Media3
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
    implementation(libs.media3.session)
    implementation(libs.media3.common)
    implementation(libs.media3.exoplayer.dash)

    // NewPipeExtractor
    implementation(libs.newpipe.extractor)

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    // Security Crypto
    implementation(libs.androidx.security.crypto)

    // Tink (Whisper X25519): constant-time curve25519-donna via subtle.X25519.
    // SessionCrypto delegates all DH ops here; BigInteger ladder removed.
    implementation(libs.tink.android)

    // Shizuku
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)

    // FFmpeg
    implementation(libs.ffmpeg.kit.standard)
    implementation(libs.youtubedl.android)
    implementation(libs.youtubedl.android.ffmpeg)

    // Password Vault - SQLCipher & Biometrics
    implementation(libs.sqlcipher)
    implementation(libs.sqlite.framework)
    implementation(libs.health.connect.client)
    implementation(libs.androidx.biometric)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.core)
    testImplementation(libs.androidx.junit)
    // Android's org.json stubs throw in local unit tests; use the real JVM impl.
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.runner)
    androidTestImplementation(libs.androidx.room.testing)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    
    ksp(libs.androidx.room.compiler)
    ksp(libs.moshi.kotlin.codegen)

    // UnifiedPush — F-Droid-safe Whisper push wake-ups (Apache-2.0, no Firebase SDK).
    // connector: app-side PushService + registration + RFC 8291 WebPush decryption.
    // embedded-fcm-distributor: bundled zero-setup distributor speaking WebPush
    // (RFC 8290/8291/8292) directly to FCM endpoints — Chromium-style, no GMS SDK.
    // NOTE: the embedded distributor only works on devices with Google Play
    // Services or microG; devices without them need an external distributor
    // (ntfy, NextPush, ...) which the same connector code picks automatically.
    implementation(libs.unifiedpush.connector)
    implementation(libs.unifiedpush.embedded.fcm.distributor)

    // Tink collision: connector 3.x ships JVM Tink; we already ship tink-android
    // (Whisper X25519). Module replacement keeps exactly one Tink on the classpath.
    modules {
        module("com.google.crypto.tink:tink") {
            replacedBy("com.google.crypto.tink:tink-android", "use Tink's Android artifact")
        }
    }

    // Supabase — Whisper messaging
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth.kt)
    implementation(libs.supabase.postgrest.kt)
    implementation(libs.supabase.realtime.kt)
    implementation(libs.supabase.storage.kt)
    implementation(libs.ktor.client.okhttp)

    // Shapes and stuff - Used by the Timer thingy
    implementation("androidx.graphics:graphics-shapes:1.1.0")

    // APK v1/v2/v3 signing on-device for Web-to-App
    implementation(libs.android.apksig)
}
// Release rotation re-sign (v3.1 debug -> release lineage).
// WHY: Gradle signs release APKs with the release key only. Devices holding
// older debug-signed installs reject such updates with
// INSTALL_FAILED_UPDATE_INCOMPATIBLE. The rotation lineage makes updates
// install cleanly on every API level (31-32 verify the debug signer, 33+
// verify the rotation proof). This hook runs automatically after every
// `assemble*Release` and FAILS the build if rotation cannot be applied, so
// an unrotated APK can never be published by accident. The heavy lifting
// lives in scripts/release-rotate.sh (same apksigner invocation, usable
// standalone: ./scripts/release-rotate.sh [apk-dir]).
tasks.register("rotateReleaseApks") {
    group = "distribution"
    description = "Re-signs release APKs with the v3.1 rotation lineage (debug -> release)."
    // Captured at configuration time: Task.project at execution time breaks
    // the configuration cache.
    val ksFile = rootProject.file("keystore.properties")
    val scriptFile = rootProject.file("scripts/release-rotate.sh")
    val outDir = project.projectDir.resolve("build/outputs/apk/release")
    doLast {
        var hasReleaseKey = false
        if (ksFile.isFile) {
            for (line in ksFile.readLines()) {
                if (line.trim().startsWith("storeFile")) { hasReleaseKey = true; break }
            }
        }
        if (!hasReleaseKey) {
            logger.warn("rotateReleaseApks: no release key in keystore.properties (debug-signed build) — rotation skipped.")
            return@doLast
        }
        if (!scriptFile.isFile) {
            error("rotateReleaseApks: missing " + scriptFile.absolutePath + " — refusing to leave an unrotated release APK behind.")
        }
        val pb = ProcessBuilder("bash", scriptFile.absolutePath, outDir.absolutePath)
        pb.redirectErrorStream(true)
        val proc = pb.start()
        val out = proc.inputStream.bufferedReader().readText()
        val code = proc.waitFor()
        logger.lifecycle(out.trim())
        if (code != 0) {
            error("rotateReleaseApks: rotation script failed (exit " + code + ") — release APKs are NOT update-safe.")
        }
    }
}

tasks.configureEach {
    if (name.matches(Regex("^assemble.*Release$")) && !name.contains("Bundle", ignoreCase = true)) {
        finalizedBy("rotateReleaseApks")
    }
}

abstract class CopyWebToAppTemplateTask : DefaultTask() {
    @get:InputFile
    abstract val templateApk: RegularFileProperty

    @get:InputDirectory
    abstract val runtimeSrcDir: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = outputDir.get().asFile
        out.mkdirs()
        templateApk.get().asFile.copyTo(out.resolve("webtoapp_template.apk"), overwrite = true)

        val srcOut = out.resolve("webtoapp_runtime_src").apply {
            deleteRecursively()
            mkdirs()
        }
        runtimeSrcDir.get().asFile.listFiles()
            ?.filter { it.isFile && it.extension == "kt" }
            ?.forEach { file ->
                file.copyTo(srcOut.resolve(file.name), overwrite = true)
            }
    }
}

val webToAppRuntimeApk = rootProject.layout.projectDirectory
    .file("webtoapp-runtime/build/outputs/apk_from_bundle/release/webtoapp-runtime-release-universal-unsigned.apk")
val webToAppRuntimeSrcDir = rootProject.layout.projectDirectory
    .dir("webtoapp-runtime/src/main/java/com/frerox/webtoapp/template")

val copyWebToAppTemplate = tasks.register<CopyWebToAppTemplateTask>("copyWebToAppTemplate") {
    // AGP 9.5 no longer emits the standalone release APK for this module; the
    // bundle's universal APK is the supported unsigned artifact and keeps the
    // unshortened res/ paths the on-device patcher relies on.
    dependsOn(":webtoapp-runtime:packageReleaseUniversalApk")
    templateApk.set(webToAppRuntimeApk)
    runtimeSrcDir.set(webToAppRuntimeSrcDir)
}

    androidComponents {
        onVariants { variant ->
            variant.sources.assets?.addGeneratedSourceDirectory(
                copyWebToAppTemplate,
                CopyWebToAppTemplateTask::outputDir,
            )
        }
    }

val exportWebManifest by tasks.registering(Test::class) {
    group = "reporting"
    description = "Write docs/web-manifest.json from the Kotlin tool registry."
    val unitTestTask = tasks.named<Test>("testDebugUnitTest")
    testClassesDirs = files(unitTestTask.map { it.testClassesDirs })
    classpath = files(unitTestTask.map { it.classpath })
    filter {
        includeTestsMatching("com.frerox.toolz.catalog.WebManifestExportTest")
    }
    systemProperty("webManifestOut", rootProject.file("docs/web-manifest.json").absolutePath)
    outputs.upToDateWhen { false }
}

val checkWebManifest by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verify docs/web-manifest.json is up to date with the Kotlin tool registry."
    dependsOn(exportWebManifest)
    commandLine("git", "diff", "--exit-code", "--", "docs/web-manifest.json")
}
