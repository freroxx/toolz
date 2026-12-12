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

package com.frerox.toolz.data.device

/**
 * Sanitizes specification labels and values to handle real-world data quirks.
 */
object DeviceSpecMapper {

    val SPEC_BRANDS: List<String> = listOf(
        "All", "Samsung", "Apple", "Google", "Xiaomi", "OnePlus", "Nothing",
        "Motorola", "Oppo", "Vivo", "Realme", "Honor", "Huawei", "Sony",
        "Asus", "Infinix", "Tecno",
    )

    enum class KeyFactKind { DISPLAY, CHIPSET, BATTERY }

    data class KeyFact(val kind: KeyFactKind, val value: String)

    data class CompareRow(val key: String, val values: List<String>, val differs: Boolean)

    data class CompareSection(val name: String, val rows: List<CompareRow>)

    /**
     * Cleans a specification label (key).
     */
    fun sanitizeLabel(label: String?): String {
        if (label == null || label.isBlank()) return "Detail"

        return label.replace("\u00A0", " ")
            .trim()
            .removeSuffix(":")
            .replace(Regex("\\s+"), " ")
            .ifBlank { "Detail" }
    }

    /**
     * Cleans a specification value.
     */
    fun sanitizeValue(value: String?): String {
        if (value == null || value.isBlank()) return "Not listed"

        return value
            .replace("\\n", "\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .replace("\u00A0", " ")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
            .replace(Regex(" +"), " ")
            .ifBlank { "Not listed" }
    }

    /**
     * Attempts to elevate a low-resolution thumbnail to a high-resolution "bigpic" render.
     * Handles both gsmarena.com and fdn2.gsmarena.com CDN hostnames.
     */
    fun sanitizeImageUrl(url: String?): String {
        if (url.isNullOrBlank()) return ""

        return url
            .replace("/thumbs/", "/bigpic/")
            .replace("-thumb", "")
            // fdn2 suggest images are already high-res bigpic; ensure HTTPS
            .let { if (it.startsWith("http://")) it.replace("http://", "https://") else it }
            .trim()
    }

    /**
     * Maps the new raw server response to a UI-friendly model.
     */
    fun mapResponse(response: DeviceSpecResponse, isFromCache: Boolean = false): DeviceSpecUiModel {
        val specs = response.specifications

        // Extract common quick specs from the map
        val quickSpecs = mutableListOf<QuickSpecItem>()

        val display = specs["Display"]
        display?.get("Size")?.let { quickSpecs.add(QuickSpecItem("Display", sanitizeValue(it))) }

        val platform = specs["Platform"]
        platform?.get("Chipset")?.let { quickSpecs.add(QuickSpecItem("Chipset", sanitizeValue(it))) }
        platform?.get("CPU")?.let { quickSpecs.add(QuickSpecItem("CPU", sanitizeValue(it))) }
        platform?.get("GPU")?.let { quickSpecs.add(QuickSpecItem("GPU", sanitizeValue(it))) }

        val memory = specs["Memory"]
        memory?.get("Internal")?.let { quickSpecs.add(QuickSpecItem("Memory", sanitizeValue(it))) }

        val battery = specs["Battery"]
        battery?.get("Type")?.let { quickSpecs.add(QuickSpecItem("Battery", sanitizeValue(it))) }

        // Map all categories
        val categories = specs.map { (catName, items) ->
            SpecCategory(
                name = catName.trim(),
                items = items.map { (name, value) ->
                    SpecDetail(
                        name = sanitizeLabel(name),
                        value = sanitizeValue(value)
                    )
                }.filter { it.name != "Detail" || it.value != "Not listed" }
            )
        }.filter { it.items.isNotEmpty() }

        return DeviceSpecUiModel(
            // Prefer matched_device (populated by revamped backend), fall back
            // to searchName, then searchQuery so the UI always shows something
            name = response.matchedDevice.trim().ifBlank {
                response.searchName.trim().ifBlank { response.searchQuery.trim() }
            },
            image = sanitizeImageUrl(response.image.ifBlank { response.img }),
            sourceUrl = response.sourceUrl,
            quickSpecs = quickSpecs,
            categories = categories,
            isFromCache = isFromCache
        )
    }

    fun keyFacts(specifications: Map<String, Map<String, String>>): List<KeyFact> {
        val facts = mutableListOf<KeyFact>()

        val displayRaw = specifications["Display"]?.get("Size")
            ?: specifications["Display"]?.get("Type")
            ?: ""
        if (displayRaw.isNotBlank()) {
            val value = displayRaw.split(",").firstOrNull().orEmpty().trim().take(30)
            if (value.isNotEmpty()) facts.add(KeyFact(KeyFactKind.DISPLAY, value))
        }

        val chipsetRaw = specifications["Platform"]?.get("Chipset")
            ?: specifications["Platform"]?.get("CPU")
            ?: ""
        if (chipsetRaw.isNotBlank()) {
            val value = chipsetRaw.split(",").firstOrNull().orEmpty().trim().take(36)
            if (value.isNotEmpty()) facts.add(KeyFact(KeyFactKind.CHIPSET, value))
        }

        val batteryRaw = specifications["Battery"]?.get("Type") ?: ""
        if (batteryRaw.isNotBlank()) {
            val match = Regex("""(\d[\d\s,]*)\s*mAh""", RegexOption.IGNORE_CASE).find(batteryRaw)
            val value = if (match != null) {
                match.groupValues[1].replace(Regex("\\s+"), "") + " mAh"
            } else {
                batteryRaw.split(",").firstOrNull().orEmpty().trim().take(24)
            }
            if (value.isNotBlank()) facts.add(KeyFact(KeyFactKind.BATTERY, value))
        }

        return facts.filter {
            it.value.isNotBlank() && !it.value.equals("Not listed", ignoreCase = true)
        }
    }

    fun brandOf(name: String): String? {
        val match = Regex(
            """^(samsung|apple|google|xiaomi|redmi|poco|oneplus|nothing|motorola|oppo|vivo|realme|honor|huawei|sony|asus|infinix|tecno|nokia|lenovo|lg)""",
            RegexOption.IGNORE_CASE,
        ).find(name.trim()) ?: return null
        val matched = match.groupValues[1].lowercase()
        return when (matched) {
            "redmi", "poco" -> "Xiaomi"
            "oneplus" -> "OnePlus"
            else -> matched.replaceFirstChar { it.uppercaseChar() }
        }
    }

    fun buildCompareRows(payloads: List<DeviceSpecResponse>): List<CompareSection> {
        // section name -> (key -> per-device values), both first-seen ordered.
        val sections = LinkedHashMap<String, LinkedHashMap<String, MutableList<String>>>()

        payloads.forEachIndexed { index, payload ->
            for ((sectionName, items) in payload.specifications) {
                val section = sections.getOrPut(sectionName) { LinkedHashMap() }
                for ((key, rawValue) in items) {
                    val values = section.getOrPut(key) {
                        MutableList(index) { "Not listed" }
                    }
                    while (values.size <= index) values.add("Not listed")
                    val trimmed = rawValue.trim()
                    values[index] = trimmed.ifBlank { "Not listed" }
                }
            }
        }

        return sections.map { (sectionName, rows) ->
            CompareSection(
                name = sectionName,
                rows = rows.map { (key, values) ->
                    val padded = values.toMutableList().also { list ->
                        while (list.size < payloads.size) list.add("Not listed")
                    }
                    CompareRow(
                        key = key,
                        values = padded.toList(),
                        differs = padded.map { it.trim().lowercase() }.toSet().size > 1,
                    )
                },
            )
        }
    }
}

typealias KeyFactKind = DeviceSpecMapper.KeyFactKind

typealias KeyFact = DeviceSpecMapper.KeyFact

typealias CompareRow = DeviceSpecMapper.CompareRow

typealias CompareSection = DeviceSpecMapper.CompareSection

val SPEC_BRANDS: List<String> = DeviceSpecMapper.SPEC_BRANDS

fun keyFacts(specifications: Map<String, Map<String, String>>): List<DeviceSpecMapper.KeyFact> =
    DeviceSpecMapper.keyFacts(specifications)

fun brandOf(name: String): String? = DeviceSpecMapper.brandOf(name)

fun buildCompareRows(payloads: List<DeviceSpecResponse>): List<DeviceSpecMapper.CompareSection> =
    DeviceSpecMapper.buildCompareRows(payloads)
