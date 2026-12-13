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

package com.frerox.toolz.data.search.engine.parser

import com.frerox.toolz.data.browser.AdBlockList
import com.frerox.toolz.data.search.SearchCategory
import com.frerox.toolz.data.search.SearchResult
import com.frerox.toolz.data.search.engine.EngineId
import com.frerox.toolz.data.search.pagination.OffsetBasedPagination
import org.jsoup.nodes.Document
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mojeek parser (independent index, no tracking). Selectors ported from the
 * legacy [com.frerox.toolz.data.search.engine.MojeekEngine]: result blocks are
 * `.ob` items with an `a.title` link and a `p.s` snippet. On flagged IPs
 * Mojeek serves an ALTCHA proof-of-work captcha instead of results; the
 * `altcha` marker in SearchHttpClient classifies that page as a bot
 * challenge so the engine cools down instead of silently returning zero.
 * Mojeek media search is not scraped here (no verified markup); other META
 * members carry image/video categories.
 */
@Singleton
class MojeekParser @Inject constructor() : EngineParser {
    override val id = EngineId.MOJEEK

    override fun buildRequestUrls(query: String, offset: Int, category: SearchCategory, safeSearch: Boolean): List<String> {
        if (category == SearchCategory.IMAGES || category == SearchCategory.VIDEOS) return emptyList()
        val offsetParam = OffsetBasedPagination.offsetParam(offset, id)
        return listOf("https://www.mojeek.com/search?q=$query$offsetParam")
    }

    override fun parseHtml(doc: Document, category: SearchCategory, adBlockEnabled: Boolean): List<SearchResult> {
        if (category == SearchCategory.IMAGES || category == SearchCategory.VIDEOS) return emptyList()
        val results = mutableListOf<SearchResult>()
        doc.select(".ob, li.ob, .result").forEachIndexed { rank, el ->
            val titleEl = el.select("a.title, h2 a, a.obTitle").firstOrNull() ?: return@forEachIndexed
            val cleanUrl = titleEl.attr("href").takeIf { it.startsWith("http") } ?: return@forEachIndexed
            if (adBlockEnabled && AdBlockList.isBlocked(cleanUrl)) return@forEachIndexed
            val title = titleEl.text().trim().ifBlank { return@forEachIndexed }
            val snippetText = el.select("p.s, .s, .desc").firstOrNull()?.text()?.trim() ?: ""
            val (date, cleanSnippet) = ParserSupport.extractLeadingDate(snippetText)
            results += SearchResult(
                title = title,
                snippet = cleanSnippet,
                url = cleanUrl,
                displayUrl = ParserSupport.safeHost(cleanUrl),
                source = id.label,
                date = date,
                engineRank = rank,
            )
        }
        return results
    }
}
