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

package com.frerox.toolz.data.ai

import java.net.URI
import java.util.Locale

/**
 * Citation integrity gate for AI answers. The model is told to cite only the
 * URLs it was given, but it sometimes invents or mutates URLs anyway, and any
 * clickable hallucinated link would open in the in-app browser. This strips
 * link targets that are not in the fetched-source set: markdown links keep
 * their visible text, bare URLs degrade to the bare host name.
 */
object AiCitationSanitizer {

    private val markdownLink = Regex("""\[([^\]]*)]\((https?://[^\s)]+)\)""")
    private val bareUrl = Regex("""(?<![(\[])https?://[^\s<>\]]+""")
    private val trailingJunk = Regex("""[).,;:!?]+$""")
    private val dropParams = setOf(
        "ref", "fbclid", "gclid", "msclkid", "yclid", "mc_cid",
        "igshid", "wbraid", "gbraid", "dclid", "vero_id",
    )

    fun sanitize(text: String, allowedUrls: Collection<String>): String {
        if (text.isEmpty()) return text
        val allowed = allowedUrls.mapTo(HashSet()) { canonical(it) }

        val afterMarkdown = markdownLink.replace(text) { match ->
            val label = match.groupValues[1]
            val url = match.groupValues[2]
            if (canonical(url) in allowed) match.value
            else label.ifBlank { hostOf(url) }
        }

        return bareUrl.replace(afterMarkdown) { match ->
            val raw = match.value
            val junk = trailingJunk.find(raw)?.value.orEmpty()
            val url = raw.removeSuffix(junk)
            if (canonical(url) in allowed) match.value else hostOf(url) + junk
        }
    }

    /** Canonical form used for membership checks: scheme/host-insensitive. */
    internal fun canonical(url: String): String = try {
        val trimmed = url.trim()
        val normalized = if (trimmed.startsWith("http://", ignoreCase = true)) {
            "https://" + trimmed.substring(7)
        } else {
            trimmed
        }
        val uri = URI(normalized)
        val host = uri.host?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")?.removePrefix("m.").orEmpty()
        val path = (uri.path ?: "").removeSuffix("/").lowercase(Locale.ROOT)
        val query = uri.query?.split("&")
            ?.filterNot {
                val key = it.substringBefore("=").lowercase(Locale.ROOT)
                key.startsWith("utm_") || key in dropParams
            }
            ?.joinToString("&")
            ?.takeIf { it.isNotEmpty() }
            ?.let { "?$it" }
            .orEmpty()
        if (host.isNotEmpty()) "https://$host$path$query"
        else normalized.lowercase(Locale.ROOT).removeSuffix("/").substringBefore("#")
    } catch (_: Exception) {
        url.trim().substringBefore("#").removeSuffix("/").lowercase(Locale.ROOT)
    }

    private fun hostOf(url: String): String = try {
        URI(url).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }
}
