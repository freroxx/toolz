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
import com.frerox.toolz.data.webtoapp.BuildLogEntry
import com.frerox.toolz.data.webtoapp.BuildLogLevel
import com.frerox.toolz.data.webtoapp.BuildStage
import com.frerox.toolz.data.webtoapp.NativeFeaturesConfig
import com.frerox.toolz.data.webtoapp.PackageIdValidator
import com.frerox.toolz.data.webtoapp.WebAppProjectEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.json.Json
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ApkBuildEvent {
    data class Progress(val stage: BuildStage) : ApkBuildEvent
    data class Log(val entry: BuildLogEntry) : ApkBuildEvent
    data class Completed(val apkFile: File, val sizeBytes: Long) : ApkBuildEvent
    data class Failed(val message: String) : ApkBuildEvent
}

@Singleton
class ApkBuilderEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val signerService: ApkSignerService,
) {
    private val json = Json { ignoreUnknownKeys = true }

    fun buildApk(
        project: WebAppProjectEntity,
        signingMaterial: SigningMaterial,
        minSdkVersion: Int = 26,
        targetSdkVersion: Int = 36,
    ): Flow<ApkBuildEvent> = flow {
        try {
            require(PackageIdValidator.isValid(project.packageId)) {
                "Invalid package ID: ${project.packageId}"
            }
            require(project.appName.isNotBlank()) { "App name cannot be blank" }
            if (project.sourceMode == "URL") {
                require(project.sourceUrl.startsWith("https://") || (project.allowHttp && project.sourceUrl.startsWith("http://"))) {
                    "Enter a valid https:// URL (or enable cleartext HTTP)"
                }
            } else {
                val bundle = File(project.localBundlePath)
                require(bundle.exists()) { "Pick a framework starter or import HTML/ZIP files first" }
                if (bundle.isDirectory) {
                    val entry = File(bundle, project.entryFile.trimStart('/'))
                    require(entry.isFile) { "Entry file '${project.entryFile}' not found in workspace" }
                }
            }

            emit(ApkBuildEvent.Progress(BuildStage.PREPARING))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "PREPARE", message = "Building ${project.packageId} v${project.versionName} (${project.versionCode})")))
            val workDir = File(context.cacheDir, "webtoapp_build_${project.id}").apply {
                deleteRecursively()
                mkdirs()
            }
            val buildsDir = File(context.filesDir, "webtoapp/builds").apply { mkdirs() }
            val unsignedAlignedApk = File(workDir, "unsigned-aligned.apk")
            val finalApk = File(buildsDir, "${project.packageId}-v${project.versionCode}.apk")

            val nativeFeatures = runCatching {
                json.decodeFromString<NativeFeaturesConfig>(project.nativeFeaturesJson)
            }.getOrElse { NativeFeaturesConfig() }

            val allowedPerms = buildSet {
                add(Manifest.permission.INTERNET)
                add(Manifest.permission.ACCESS_NETWORK_STATE)
                if (nativeFeatures.allowCamera) add(Manifest.permission.CAMERA)
                if (nativeFeatures.allowMicrophone) add(Manifest.permission.RECORD_AUDIO)
                if (nativeFeatures.allowLocation) {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
                if (nativeFeatures.allowNotifications) add(Manifest.permission.POST_NOTIFICATIONS)
            }

            emit(ApkBuildEvent.Progress(BuildStage.PATCHING_MANIFEST))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "MANIFEST", message = "Patching AndroidManifest.xml (${allowedPerms.size} permissions)")))
            val templateEntries = mutableListOf<ApkEntryData>()
            context.assets.open("webtoapp_template.apk").use { tplStream ->
                ZipInputStream(tplStream.buffered()).use { zis ->
                    while (true) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) {
                            templateEntries.add(
                                ApkEntryData(
                                    name = entry.name,
                                    bytes = zis.readBytes(),
                                    stored = entry.method == ZipEntry.STORED,
                                )
                            )
                        }
                        zis.closeEntry()
                    }
                }
            }

            val arscBytes = templateEntries.firstOrNull { it.name == "resources.arsc" }?.bytes
            val iconReplacements = IconAndAssetPackager.buildResourceReplacements(project, arscBytes)
            val configBytes = IconAndAssetPackager.buildConfigJsonBytes(context, project)
            val webAssets = IconAndAssetPackager.packageLocalWebAssets(project)

            val entries = mutableListOf<ApkEntryData>()
            val replacedNames = mutableSetOf<String>()

            for (tpl in templateEntries) {
                when {
                    tpl.name == "AndroidManifest.xml" -> {
                        val patched = BinaryAxmlPatcher.patch(
                            tpl.bytes,
                            BinaryAxmlPatcher.ManifestPatchConfig(
                                projectId = project.id,
                                appName = project.appName.trim(),
                                packageId = project.packageId.trim(),
                                versionName = project.versionName.trim().ifBlank { "1.0.0" },
                                versionCode = project.versionCode.coerceAtLeast(1),
                                allowHttp = project.allowHttp,
                                orientation = project.orientation,
                                remoteControlEnabled = project.remoteControlEnabled,
                                remoteJsInjectionEnabled = project.remoteJsInjectionEnabled,
                                allowedPermissions = allowedPerms,
                                minSdkVersion = minSdkVersion,
                                targetSdkVersion = targetSdkVersion,
                            ),
                        )
                        entries.add(ApkEntryData(tpl.name, patched, stored = false))
                    }
                    tpl.name == "assets/webtoapp_config.json" -> {
                        entries.add(ApkEntryData(tpl.name, configBytes, stored = true))
                        replacedNames.add(tpl.name)
                    }
                    iconReplacements.containsKey(tpl.name) -> {
                        entries.add(ApkEntryData(tpl.name, iconReplacements.getValue(tpl.name), stored = tpl.stored))
                        replacedNames.add(tpl.name)
                    }
                    else -> entries.add(tpl)
                }
            }

            emit(ApkBuildEvent.Progress(BuildStage.PACKAGING_ASSETS))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "ASSETS", message = "Packaging ${iconReplacements.size} icon/res entries and ${webAssets.size} web assets")))
            if ("assets/webtoapp_config.json" !in replacedNames) {
                entries.add(ApkEntryData("assets/webtoapp_config.json", configBytes, stored = true))
            }
            for (asset in webAssets) {
                entries.add(asset)
            }

            emit(ApkBuildEvent.Progress(BuildStage.ZIPALIGNING))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "ZIPALIGN", message = "Aligning ${entries.size} APK entries")))
            ZipAligner.writeAlignedApk(unsignedAlignedApk, entries)

            emit(ApkBuildEvent.Progress(BuildStage.SIGNING))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "SIGN", message = "Signing APK with ${signingMaterial.javaClass.simpleName}")))
            signerService.signApk(unsignedAlignedApk, finalApk, signingMaterial)
            workDir.deleteRecursively()

            emit(ApkBuildEvent.Progress(BuildStage.READY))
            emit(ApkBuildEvent.Log(BuildLogEntry(stage = "DONE", message = "APK ready (${finalApk.length()} bytes): ${finalApk.name}")))
            emit(ApkBuildEvent.Completed(finalApk, finalApk.length()))
        } catch (t: Throwable) {
            val detail = listOfNotNull(t.message, t.cause?.message).distinct().joinToString(" — ")
            val msg = detail.ifBlank { "APK build failed" }
            emit(ApkBuildEvent.Log(BuildLogEntry(level = BuildLogLevel.ERROR, stage = "ERROR", message = msg)))
            emit(ApkBuildEvent.Failed(msg))
        }
    }.flowOn(Dispatchers.IO)
}
