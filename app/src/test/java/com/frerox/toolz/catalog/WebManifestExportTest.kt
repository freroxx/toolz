/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */

package com.frerox.toolz.catalog

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.frerox.toolz.BuildConfig
import com.frerox.toolz.R
import com.frerox.toolz.data.catalog.DefaultToolCatalog
import com.frerox.toolz.data.skin.FontCatalog
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.data.skin.LegacySkins
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

class WebManifestExportTest {

    @Test
    fun catalogHasUniqueSlugsAndNonEmptyDescriptions() {
        val strings = loadStringsMap()
        val slugs = mutableSetOf<String>()
        var count = 0

        for (catSpec in DefaultToolCatalog.categories) {
            val catTitle = strings[catSpec.category.titleRes].orEmpty().trim()
            assertFalse("Category title must not be blank for ${catSpec.id}", catTitle.isBlank())
            for (item in catSpec.category.items) {
                count++
                val slug = (item.webSlug ?: slugify(strings[item.titleRes].orEmpty())).trim()
                assertFalse("Tool slug must not be blank", slug.isBlank())
                assertTrue("Duplicate tool slug: $slug", slugs.add(slug))

                val desc = strings[item.descriptionRes].orEmpty().trim()
                assertFalse("Tool description must not be blank for $slug", desc.isBlank())
            }
        }
        assertTrue("Expected at least 50 tools, got $count", count >= 50)
    }

    @Test
    fun exportManifest() {
        val strings = loadStringsMap()
        val rootDir = resolveRepoRoot()

        val categoriesJson = JSONArray()
        var toolCount = 0

        for (catSpec in DefaultToolCatalog.categories) {
            val catName = toTitleCaseCategory(strings[catSpec.category.titleRes].orEmpty())
            val toolsJson = JSONArray()

            for (item in catSpec.category.items) {
                toolCount++
                val name = strings[item.titleRes].orEmpty().trim()
                val desc = strings[item.descriptionRes].orEmpty().trim()
                val slug = (item.webSlug ?: slugify(name)).trim()

                toolsJson.put(
                    JSONObject().apply {
                        put("slug", slug)
                        put("name", name)
                        put("description", desc)
                        put("route", item.route)
                        put("icon", iconVectorToSymbolName(item.icon.name))
                        put("accent", colorToHex(item.color))
                        put("beta", item.isBeta)
                        put("requiresNetwork", item.requiresNetwork)
                    },
                )
            }

            categoriesJson.put(
                JSONObject().apply {
                    put("id", catSpec.id)
                    put("name", catName)
                    put("tools", toolsJson)
                },
            )
        }

        val skinsJson = JSONArray()
        for (skin in LegacySkins.ALL) {
            skinsJson.put(
                JSONObject().apply {
                    put("id", skin.id)
                    put("name", skin.name)
                    put("author", skin.author ?: "Toolz")
                    put("description", skin.description ?: "")
                    put("themeMode", skin.themeMode)
                    put("dynamicColor", skin.dynamicColor)
                    put("primary", skin.primary?.let { argbLongToHex(it) } ?: JSONObject.NULL)
                    put("secondary", skin.secondary?.let { argbLongToHex(it) } ?: JSONObject.NULL)
                    put("gradient", skin.gradient)
                    put("iconPresetId", skin.iconPresetId)
                    put("fontId", FontCatalog.normalizeForSkin(skin.fontId))
                    put("featured", skin.featured)
                },
            )
        }

        val iconPresetsJson = JSONArray()
        for (preset in IconCatalog.BUILT_IN) {
            iconPresetsJson.put(
                JSONObject().apply {
                    put("id", preset.id)
                    put("name", preset.name)
                    put("tag", preset.tag)
                    put("rim", argbLongToHex(preset.rim))
                    put("bodyStart", argbLongToHex(preset.bodyStart))
                    put("bodyEnd", preset.bodyEnd?.let { argbLongToHex(it) } ?: JSONObject.NULL)
                    put("disc", argbLongToHex(preset.disc))
                    put("themePrimaryLight", argbLongToHex(preset.themePrimaryLight))
                    put("themeSecondaryLight", argbLongToHex(preset.themeSecondaryLight))
                    put("themePrimaryDark", argbLongToHex(preset.themePrimaryDark))
                    put("themeSecondaryDark", argbLongToHex(preset.themeSecondaryDark))
                },
            )
        }

        val integrationsJson = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("id", "whisper")
                    put("name", "Whisper")
                    put("status", "beta")
                    put("summary", "End-to-end encrypted messaging with UnifiedPush wake-ups.")
                },
            )
            put(
                JSONObject().apply {
                    put("id", "media-downloader")
                    put("name", "Media Downloader")
                    put("status", "stable")
                    put("summary", "Saves YouTube, TikTok and Reels with quality picker and audio-only mode.")
                },
            )
            put(
                JSONObject().apply {
                    put("id", "ai-assistant")
                    put("name", "AI Assistant")
                    put("status", "stable")
                    put("summary", "On-demand assistant inside Smart Flow when you opt in.")
                },
            )
        }

        val fontsJson = JSONArray()
        for (font in FontCatalog.BUILT_IN) {
            fontsJson.put(
                JSONObject().apply {
                    put("id", font.id)
                    put("name", font.name)
                    put("category", font.category.wire)
                    put("cssStack", font.cssStack)
                    put("variable", font.variable)
                    put("license", font.license)
                },
            )
        }

        val screenshotsJson = loadScreenshotsManifest(rootDir)

        val manifest = JSONObject().apply {
            put("schemaVersion", 1)
            put("app", JSONObject().apply {
                put("versionName", BuildConfig.VERSION_NAME)
                put("versionCode", BuildConfig.VERSION_CODE)
                put("minSdk", 26)
                put("targetSdk", 37)
                put("license", "GPL-3.0")
                put("packageId", BuildConfig.APPLICATION_ID)
            })
            put("toolCount", toolCount)
            put("categories", categoriesJson)
            put("skins", skinsJson)
            put("iconPresets", iconPresetsJson)
            put("fonts", fontsJson)
            put("integrations", integrationsJson)
            put("screenshots", screenshotsJson)
            put("assets", JSONObject().apply {
                put("logo", "toolz-logo.png")
            })
        }

        assertEquals(toolCount, DefaultToolCatalog.categories.sumOf { it.category.items.size })

        val outPath = System.getProperty("webManifestOut")
            ?: File(rootDir, "app/build/web-manifest/web-manifest.json").absolutePath
        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        outFile.writeText(manifest.toString(2) + "\n")
    }

    private fun resolveRepoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").canonicalFile
        while (dir.parentFile != null) {
            if (File(dir, "settings.gradle.kts").exists()) return dir
            dir = dir.parentFile
        }
        return File(".").canonicalFile
    }

    private fun loadStringsMap(): Map<Int, String> {
        val rootDir = resolveRepoRoot()
        val stringsFile = File(rootDir, "app/src/main/res/values/strings.xml")
        require(stringsFile.exists()) { "Missing strings.xml at ${stringsFile.absolutePath}" }

        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(stringsFile)
        val nodes = doc.getElementsByTagName("string")
        val byName = HashMap<String, String>(nodes.length)
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val nameAttr = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
            val text = el.textContent
                .replace("\\'", "'")
                .replace("\\\"", "\"")
                .replace("\\n", "\n")
            byName[nameAttr] = text
        }

        val byId = HashMap<Int, String>()
        for (field in R.string::class.java.fields) {
            val id = runCatching { field.getInt(null) }.getOrNull() ?: continue
            val value = byName[field.name] ?: continue
            byId[id] = value
        }
        return byId
    }

    private fun loadScreenshotsManifest(rootDir: File): JSONArray {
        val file = File(rootDir, "docs/screenshots/manifest.json")
        if (!file.exists()) return JSONArray()
        return runCatching { JSONArray(file.readText()) }.getOrElse { JSONArray() }
    }

    private fun iconVectorToSymbolName(vectorName: String): String {
        val raw = vectorName.substringAfterLast('.')
        if (raw.isBlank()) return "apps"
        val sb = StringBuilder()
        for (i in raw.indices) {
            val ch = raw[i]
            if (ch.isUpperCase() && i > 0) {
                sb.append('_')
            }
            sb.append(ch.lowercaseChar())
        }
        return sb.toString()
    }

    private fun colorToHex(color: Color): String {
        if (color == Color.Unspecified) return "#CC5A17"
        val rgb = color.toArgb() and 0x00FFFFFF
        return String.format(Locale.US, "#%06X", rgb)
    }

    private fun argbLongToHex(argb: Long): String {
        val rgb = argb and 0x00FFFFFFL
        return String.format(Locale.US, "#%06X", rgb)
    }

    private fun toTitleCaseCategory(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed != trimmed.uppercase(Locale.US)) return trimmed
        return trimmed.lowercase(Locale.US).split(" ").joinToString(" ") { word ->
            when (word) {
                "&" -> "&"
                "ai" -> "AI"
                else -> word.replaceFirstChar { it.titlecase(Locale.US) }
            }
        }
    }

    private fun slugify(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
}
