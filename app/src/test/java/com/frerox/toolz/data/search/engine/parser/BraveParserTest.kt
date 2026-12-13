/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */
package com.frerox.toolz.data.search.engine.parser

import com.frerox.toolz.data.search.SearchCategory
import org.jsoup.Jsoup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixture tests for the Brave parser — markup mirrors live
 * 2026 search.brave.com HTML (`div.snippet[data-type=web]`, `.title`,
 * `.generic-snippet`). Verifies results are labelled Brave for META consensus badges.
 */
class BraveParserTest {

    private val parser = BraveParser()

    private val html = """
        <html><body><section id="mixed-main">
          <div class="snippet svelte-jmfu5f" data-pos="1" data-type="web">
            <div class="result-body"><div class="result-content">
              <a href="https://kotlinlang.org/" class="svelte-14r20fy l1">
                <div class="site-name-wrapper">
                  <cite class="snippet-url">kotlinlang.org</cite>
                </div>
                <div class="title search-snippet-title" title="Kotlin Programming Language">Kotlin Programming Language</div>
              </a>
              <div class="generic-snippet"><div class="content">Kotlin is <strong>a concise multiplatform language</strong> by JetBrains.</div></div>
            </div></div>
          </div>
          <div class="snippet svelte-1ajsqxo" data-pos="2" data-type="web">
            <div class="result-content">
              <a href="https://developer.android.com/kotlin"><div class="title">Android Kotlin docs</div></a>
              <div class="snippet-description">Official Android documentation for Kotlin.</div>
            </div>
          </div>
        </section></body></html>
    """.trimIndent()

    @Test
    fun `web results parsed with Brave label`() {
        val doc = Jsoup.parse(html)
        val results = parser.parseHtml(doc, SearchCategory.ALL, adBlockEnabled = false)
        assertEquals(listOf("Kotlin Programming Language", "Android Kotlin docs"), results.map { it.title })
        assertEquals("Brave", results[0].source)
        assertEquals("https://kotlinlang.org/", results[0].url)
        assertTrue(results[0].snippet.contains("multiplatform"))
    }

    @Test
    fun `go redirect hrefs are absolutized not skipped`() {
        // Live Brave markup: result anchors carry relative /go/v1/<token>
        // hrefs only. The parser must keep them (repository resolves the
        // interstitial); requiring http here silently dropped every result.
        val goHtml = html.replace("https://kotlinlang.org/", "/go/v1/TOKEN123")
        val results = parser.parseHtml(Jsoup.parse(goHtml), SearchCategory.ALL, adBlockEnabled = false)
        assertEquals(2, results.size)
        assertEquals("https://search.brave.com/go/v1/TOKEN123", results[0].url)
    }

    @Test
    fun `news results parsed from data-type news blocks`() {
        // Live Brave news surface uses data-type="news" (not "web") with
        // direct http links; routing NEWS to the web parser returned zero.
        val newsHtml = """
            <html><body>
              <div class="snippet svelte-x" data-type="news">
                <div class="result-content">
                  <a href="https://example.com/news-story"><div class="title">Kotlin release news</div></a>
                  <div class="generic-snippet">Something shipped today.</div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val results = parser.parseHtml(Jsoup.parse(newsHtml), SearchCategory.NEWS, adBlockEnabled = false)
        assertEquals(1, results.size)
        assertEquals("Kotlin release news", results[0].title)
        assertEquals("https://example.com/news-story", results[0].url)
        assertEquals("Brave", results[0].source)
    }

    @Test
    fun `request urls target brave with offset`() {
        val urls = parser.buildRequestUrls("kotlin", 20, SearchCategory.ALL, safeSearch = false)
        assertEquals(listOf("https://search.brave.com/search?q=kotlin&offset=20"), urls)
        val images = parser.buildRequestUrls("kotlin", 0, SearchCategory.IMAGES, safeSearch = true)
        assertEquals(listOf("https://search.brave.com/images?q=kotlin&safesearch=strict"), images)
    }
}
