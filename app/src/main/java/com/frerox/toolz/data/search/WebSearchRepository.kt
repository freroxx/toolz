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

package com.frerox.toolz.data.search

import androidx.compose.runtime.Immutable
import com.frerox.toolz.data.browser.AdBlockList
import com.frerox.toolz.data.search.engine.EngineHealth
import com.frerox.toolz.data.search.engine.EngineHealthTracker
import com.frerox.toolz.data.search.engine.EngineId
import com.frerox.toolz.data.search.engine.MetaMerger
import com.frerox.toolz.data.search.engine.parser.EngineParser
import com.frerox.toolz.data.search.engine.parser.EngineParserRegistry
import com.frerox.toolz.data.search.engine.parser.GenericFallbackParser
import com.frerox.toolz.data.search.http.FetchResult
import com.frerox.toolz.data.search.http.SearchHttpClient
import com.frerox.toolz.data.settings.SettingsRepository
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

enum class SearchCategory { ALL, IMAGES, NEWS, VIDEOS }

@Immutable
@com.squareup.moshi.JsonClass(generateAdapter = true)
data class SearchResult(
    val title: String,
    val snippet: String,
    val url: String,
    val displayUrl: String,
    val source: String = "WEB",
    val date: String? = null,          // "Jun 12, 2025" or "3 days ago"
    val breadcrumb: String? = null,    // "Site › Section › Page"
    val imageUrl: String? = null,      // OG image if present
    val engineRank: Int = 0,           // original position in the engine's own results
    val engines: List<String> = emptyList(), // contributing engines, for META consensus badges
)

/**
 * Typed outcome for AI-dedicated search. The old contract returned a bare
 * list where empty meant rate-limited, offline, timed out, and genuinely no
 * matches all at once, so the assistant silently answered from training data
 * on every failure. Callers now branch on the variant instead.
 */
sealed interface AiSearchOutcome {
    data class Success(val results: List<SearchResult>) : AiSearchOutcome
    data object Empty : AiSearchOutcome
    data class Failed(val reason: AiSearchFailure) : AiSearchOutcome
}

enum class AiSearchFailure { RATE_LIMITED, TIMEOUT, NETWORK, NO_ENGINE_AVAILABLE }

/**
 * Small TTL cache for AI search results. Repeated or near-identical prompts
 * within the window reuse one fan-out instead of re-querying four engines
 * (plus helper LLM calls) per message. Only non-empty successes are stored.
 */
internal class AiSearchResultCache(
    private val ttlMs: Long = 10 * 60_000L,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    private data class Entry(val atMs: Long, val results: List<SearchResult>)

    private val entries = mutableMapOf<String, Entry>()

    @Synchronized
    fun get(key: String): List<SearchResult>? {
        val entry = entries[key] ?: return null
        if (nowMs() - entry.atMs > ttlMs) {
            entries.remove(key)
            return null
        }
        return entry.results
    }

    @Synchronized
    fun put(key: String, results: List<SearchResult>) {
        if (results.isNotEmpty()) entries[key] = Entry(nowMs(), results)
    }
}

internal enum class EngineAttemptKind { RESULTS, RATE_LIMITED, TIMEOUT, FAILURE, NO_RESULTS, UNAVAILABLE }

internal data class EngineAttempt(val results: List<SearchResult>, val kind: EngineAttemptKind)

/**
 * Orchestrates web search across engines: resolves the user's engine/category/safe-search
 * settings, fans a query out to the right [EngineParser](s) via [SearchHttpClient], and
 * merges results — directly for a single engine, via [MetaMerger] for META.
 *
 * This class intentionally knows nothing about HTTP retry/UA rotation ([SearchHttpClient]'s
 * job), DNS ([com.frerox.toolz.data.search.dns.DohClientFactory]'s job), per-engine markup
 * ([EngineParser]'s job), or rate-limit bookkeeping ([EngineHealthTracker]'s job) — it only
 * coordinates them.
 */
@Singleton
class WebSearchRepository @Inject constructor(
    private val searchDao: SearchDao,
        private val settingsRepository: SettingsRepository,
            private val moshi: Moshi,
                private val adBlockManager: com.frerox.toolz.util.network.AdBlockManager,
                    private val metaMerger: MetaMerger,
                        private val httpClient: SearchHttpClient,
                            private val parsers: EngineParserRegistry,
                                private val genericFallback: GenericFallbackParser,
                                    private val healthTracker: EngineHealthTracker,
) {
    val history = searchDao.getRecentHistory()
    val bookmarks = searchDao.getBookmarks()
    val quickLinks = searchDao.getQuickLinks()

    private val aiSearchCache = AiSearchResultCache()
    private val aiInFlight = mutableMapOf<String, CompletableDeferred<AiSearchOutcome>>()

    // ─── Engine health (UI status indicator) ───────────────────────────────────

    fun engineHealthSnapshot(): Map<EngineId, EngineHealth> = healthTracker.healthSnapshot()

    // ─── Video domain allowlist ─────────────────────────────────────────────────

    fun isAllowedVideoTarget(url: String): Boolean = Companion.isAllowedVideoTarget(url)

    fun isAdDomain(url: String): Boolean = AdBlockList.isBlocked(url)

    // ─── Suggestions (DuckDuckGo autocomplete, Bing OpenSearch fallback) ───────

    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext emptyList()
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        // DDG autocomplete returns the OpenSearch shape [[query],[suggestions]]
        // keylessly; Qwant suggest is DataDome-walled (dead). Bing osjson is
        // kept only as fallback.
        val ddgUrl = "https://duckduckgo.com/ac/?q=$encoded&type=list"
        val bingUrl = "https://api.bing.com/osjson.aspx?query=$encoded"

        coroutineScope {
            val ddgDeferred = async { fetchSuggestionsFrom(ddgUrl) }
            val bingDeferred = async { fetchSuggestionsFrom(bingUrl) }
            val ddgRes = ddgDeferred.await()
            if (ddgRes.isNotEmpty()) return@coroutineScope ddgRes
            bingDeferred.await()
        }
    }

    private suspend fun fetchSuggestionsFrom(url: String): List<String> {
        val result = httpClient.fetch(url, retries = 0)
        val body = (result as? FetchResult.Success)?.body ?: return emptyList()
        return try {
            val rawList = moshi.adapter<List<Any>>(
                Types.newParameterizedType(List::class.java, Any::class.java)
            ).fromJson(body) ?: return emptyList()
            @Suppress("UNCHECKED_CAST")
            (rawList.getOrNull(1) as? List<String>) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    // ─── Main search ────────────────────────────────────────────────────────────

    suspend fun search(
        query: String,
        offset: Int = 0,
        category: SearchCategory = SearchCategory.ALL,
    ): List<SearchResult> = withContext(Dispatchers.IO) {
        // Ad blocking applies to the WebView only. Filtering search results
        // through AdBlockList dropped legitimate hits (broad path patterns
        // matched real result URLs), skewing META output.
        val adBlockEnabled = false
        val safeSearch = settingsRepository.searchSafeSearch.first()
        val engine = EngineId.fromString(settingsRepository.searchEngine.first())
        val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())

        when (category) {
            SearchCategory.IMAGES, SearchCategory.VIDEOS ->
            searchMedia(engine, encodedQuery, offset, category, safeSearch, adBlockEnabled)
            SearchCategory.ALL, SearchCategory.NEWS ->
            searchWebOrNews(engine, encodedQuery, offset, category, safeSearch, adBlockEnabled)
        }
    }

    /**
     * AI-dedicated search: always fans out to [EngineId.AI_META_MEMBERS] with
     * category ALL / offset 0, independent of the user's Search-tab engine
     * setting. Returns a canonical-deduped, consensus-ranked list capped for
     * prompt injection (default 8). Single source of truth for AI citations —
     * the UI bottom sheet renders exactly this list.
     */
    suspend fun searchForAi(
        query: String,
        maxResults: Int = 8,
    ): List<SearchResult> =
        (searchForAiTyped(query, maxResults) as? AiSearchOutcome.Success)?.results ?: emptyList()

    /**
     * AI-dedicated search with a typed outcome, TTL cache, and in-flight
     * deduplication: concurrent identical queries share one engine fan-out.
     */
    suspend fun searchForAiTyped(
        query: String,
        maxResults: Int = 8,
    ): AiSearchOutcome = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext AiSearchOutcome.Empty
        val cap = maxResults.coerceIn(1, 12)
        val cacheKey = query.trim().lowercase() + "|" + cap
        aiSearchCache.get(cacheKey)?.let { return@withContext AiSearchOutcome.Success(it) }

        val (deferred, leader) = synchronized(aiInFlight) {
            val existing = aiInFlight[cacheKey]
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<AiSearchOutcome>()
                aiInFlight[cacheKey] = created
                created to true
            }
        }
        if (!leader) return@withContext deferred.await()

        try {
            val outcome = computeAiSearch(query, cap)
            if (outcome is AiSearchOutcome.Success) aiSearchCache.put(cacheKey, outcome.results)
            deferred.complete(outcome)
            outcome
        } catch (e: CancellationException) {
            deferred.complete(AiSearchOutcome.Failed(AiSearchFailure.NETWORK))
            throw e
        } catch (e: Exception) {
            android.util.Log.e("WebSearchRepository", "AI search failed for '$query'", e)
            val outcome = AiSearchOutcome.Failed(AiSearchFailure.NETWORK)
            deferred.complete(outcome)
            outcome
        } finally {
            synchronized(aiInFlight) {
                if (aiInFlight[cacheKey] === deferred) aiInFlight.remove(cacheKey)
            }
        }
    }

    private suspend fun computeAiSearch(query: String, cap: Int): AiSearchOutcome {
        // Same rule as search(): no ad-block filtering on search results.
        val adBlockEnabled = false
        val safeSearch = try { settingsRepository.searchSafeSearch.first() } catch (_: Exception) { true }
        val encodedQuery = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val attempts = coroutineScope {
            EngineId.AI_META_MEMBERS.map { eng ->
                async {
                    eng to fetchFromEngineOutcome(
                        eng, encodedQuery, 0,
                        SearchCategory.ALL, safeSearch, adBlockEnabled
                    )
                }
            }.awaitAll()
        }
        val resultsByEngine = attempts
            .filter { (_, attempt) -> attempt.results.isNotEmpty() }
            .associate { (eng, attempt) -> eng to attempt.results }
        if (resultsByEngine.isNotEmpty()) {
            // MetaMerger.merge already dedupes by canonical URL + merges richest fields.
            val merged = metaMerger.merge(resultsByEngine).take(cap)
            if (merged.size >= 3) return AiSearchOutcome.Success(merged)
            // Thin AI context is worse than none: top up from Bing (labelled by
            // its own source tag in the citation list, generic scrape disabled
            // so a wall page cannot inject junk) when independents gave <3.
            val bing = fetchFromEngineOutcome(
                EngineId.BING, encodedQuery, 0, SearchCategory.ALL, safeSearch, adBlockEnabled,
                allowGenericFallback = false,
            ).results
            val seen = merged.mapTo(HashSet()) { metaMerger.canonicalUrl(it.url) }
            val topped = (merged + bing.filter { seen.add(metaMerger.canonicalUrl(it.url)) }).take(cap)
            return AiSearchOutcome.Success(topped)
        }
        val kinds = attempts.map { it.second.kind }.toSet()
        return when {
            EngineAttemptKind.RATE_LIMITED in kinds ->
                AiSearchOutcome.Failed(AiSearchFailure.RATE_LIMITED)
            EngineAttemptKind.TIMEOUT in kinds ->
                AiSearchOutcome.Failed(AiSearchFailure.TIMEOUT)
            EngineAttemptKind.FAILURE in kinds ->
                AiSearchOutcome.Failed(AiSearchFailure.NETWORK)
            kinds.isNotEmpty() && kinds.all { it == EngineAttemptKind.UNAVAILABLE } ->
                AiSearchOutcome.Failed(AiSearchFailure.NO_ENGINE_AVAILABLE)
            else -> AiSearchOutcome.Empty
        }
    }

    /** Images/videos never use META consensus merging — fan out, fall back across engines, dedupe by URL. */
    private suspend fun searchMedia(
        engine: EngineId,
        encodedQuery: String,
        offset: Int,
        category: SearchCategory,
        safeSearch: Boolean,
        adBlockEnabled: Boolean,
    ): List<SearchResult> = coroutineScope {
        val candidateEngines = mediaEnginesFor(engine)
        val perEngineOffset = if ((engine == EngineId.META || engine == EngineId.MARGINALIA) && offset > 0) offset / 2 else offset
        val primary = candidateEngines.first()
        var results = fetchFromEngine(primary, encodedQuery, perEngineOffset, category, safeSearch, adBlockEnabled)

        // Media engines rate-limit far more aggressively — rotate only on initial page (offset==0)
        // to avoid mixing engines mid-pagination which breaks load-more continuity.
        if (offset == 0 && results.isEmpty()) {
            for (alt in candidateEngines.drop(1)) {
                results = fetchFromEngine(alt, encodedQuery, offset, category, safeSearch, adBlockEnabled)
                if (results.isNotEmpty()) break
            }
        } else if (offset > 0 && results.isEmpty()) {
            // For pagination, try perEngineOffset fallback for media too (in case primary paginated out)
            // but keep same perEngineOffset
            for (alt in candidateEngines.drop(1)) {
                results = fetchFromEngine(alt, encodedQuery, perEngineOffset, category, safeSearch, adBlockEnabled)
                if (results.isNotEmpty()) break
            }
        }

        // Videos/Images tabs must only show actual media: playable video
        // targets / real images. Random web pages an engine mixed into a
        // media query are dropped, even if that leaves the tab empty.
        val filtered = filterMediaResults(category, results)
        filtered.distinctBy { metaMerger.canonicalUrl(it.url) }.take(500)
    }

    /** Engines that support returning images/videos for the user's selected engine setting, in fallback order. */
    private fun mediaEnginesFor(engine: EngineId): List<EngineId> = when (engine) {
        // Web META excludes Bing (syndication + walls); for media, Bing stays
        // as the last-resort fallback because its video index is the deepest
        // keyless source. Brave/DDG lead.
        EngineId.META -> listOf(EngineId.BRAVE, EngineId.DUCKDUCKGO, EngineId.BING)
        // Marginalia has no media search — fall straight to the media engines.
        EngineId.MARGINALIA -> listOf(EngineId.BRAVE, EngineId.DUCKDUCKGO, EngineId.BING)
        else -> listOf(engine) + EngineId.CONCRETE.filter { it != engine && it != EngineId.MARGINALIA }
    }

    private suspend fun searchWebOrNews(
        engine: EngineId,
        encodedQuery: String,
        offset: Int,
        category: SearchCategory,
        safeSearch: Boolean,
        adBlockEnabled: Boolean,
    ): List<SearchResult> = coroutineScope {
        val queryEngines = if (engine == EngineId.META) EngineId.META_MEMBERS else listOf(engine)
        // META pagination: global offset is total merged results; per-engine offset must be scaled down
        // to avoid skipping 3-4 pages per engine (global 40 => each engine would skip to page 4).
        // Dividing by member count gives overlapping pages (safe via dedupe) instead of gaps.
        val perEngineOffset = if (engine == EngineId.META && offset > 0) offset / queryEngines.size.coerceAtLeast(1) else offset

        val resultsByEngine = queryEngines
        .map { eng -> async { eng to fetchFromEngine(eng, encodedQuery, perEngineOffset, category, safeSearch, adBlockEnabled) } }
        .awaitAll()
        .filter { (_, results) -> results.isNotEmpty() }
        .toMap()
        .toMutableMap()

        // Single-engine mode: if the chosen engine came back empty, fan out to
        // the other working engines in parallel (priority order) rather than
        // the old sequential chain that could take 4 slow fetches to recover.
        // Only for initial page (offset==0); for load-more do not mix mid-pagination.
        if (offset == 0 && engine != EngineId.META && resultsByEngine[engine].isNullOrEmpty()) {
            val alts = listOf(EngineId.DUCKDUCKGO, EngineId.BRAVE, EngineId.MARGINALIA, EngineId.MOJEEK, EngineId.BING)
                .filter { it != engine && healthTracker.isAvailable(it) }
            val altResults = alts
                .map { alt -> async { alt to fetchFromEngine(alt, encodedQuery, offset, category, safeSearch, adBlockEnabled) } }
                .awaitAll()
            altResults.firstOrNull { (_, results) -> results.isNotEmpty() }
                ?.let { (alt, results) -> resultsByEngine[alt] = results }
        }

        if (engine == EngineId.META) {
            var merged = metaMerger.merge(resultsByEngine)
            if (merged.size < 5 && offset == 0) {
                // Thin META: one retry round for members that came back empty
                // (transient walls/rate limits) instead of topping up from
                // Bing — META web results stay independent-engine only.
                val silent = queryEngines.filter {
                    resultsByEngine[it].isNullOrEmpty() && healthTracker.isAvailable(it)
                }
                if (silent.isNotEmpty()) {
                    val retried = silent
                        .map { eng -> async { eng to fetchFromEngineOutcome(eng, encodedQuery, perEngineOffset, category, safeSearch, adBlockEnabled).results } }
                        .awaitAll()
                        .filter { (_, results) -> results.isNotEmpty() }
                        .toMap()
                    if (retried.isNotEmpty()) {
                        resultsByEngine.putAll(retried)
                        merged = metaMerger.merge(resultsByEngine)
                    }
                }
            }
            merged.take(500)
        } else {
            resultsByEngine.values.flatten().distinctBy { metaMerger.canonicalUrl(it.url) }.take(500)
        }
    }

    // ─── Per-engine fetch ───────────────────────────────────────────────────────

    private suspend fun fetchFromEngine(
        engine: EngineId,
        encodedQuery: String,
        offset: Int,
        category: SearchCategory,
        safeSearch: Boolean,
        adBlockEnabled: Boolean,
    ): List<SearchResult> = fetchFromEngineOutcome(
        engine, encodedQuery, offset, category, safeSearch, adBlockEnabled
    ).results

    /**
     * Brave wraps result links in /go/v1/<token> interstitials whose body
     * carries the real destination in an anchor labelled with the URL
     * itself. Resolve the first [BRAVE_GO_RESOLVE_LIMIT] in parallel and
     * drop any that stay unresolved (a search.brave.com row is junk here).
     */
    private suspend fun resolveBraveGoUrls(results: List<SearchResult>): List<SearchResult> = coroutineScope {
        results.mapIndexed { index, result ->
            async {
                if (index >= BRAVE_GO_RESOLVE_LIMIT || !result.url.contains("/go/v1/")) {
                    result.takeUnless { it.url.contains("/go/v1/") }
                } else {
                    val body = when (val fetch = httpClient.fetch(result.url, timeoutMs = 6_000, retries = 0)) {
                        is FetchResult.Success -> fetch.body
                        is FetchResult.BotChallenge -> fetch.body
                        else -> ""
                    }
                    val dest = BRAVE_DESTINATION_REGEX.find(body)?.groupValues?.getOrNull(1)
                        ?: BRAVE_FALLBACK_LINK_REGEX.find(body)?.groupValues?.getOrNull(1)
                    dest?.let { url ->
                        val host = runCatching { java.net.URI(url).host?.lowercase()?.removePrefix("www.") }.getOrNull().orEmpty()
                        result.copy(url = url, displayUrl = host)
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun fetchFromEngineOutcome(
        engine: EngineId,
        encodedQuery: String,
        offset: Int,
        category: SearchCategory,
        safeSearch: Boolean,
        adBlockEnabled: Boolean,
        allowGenericFallback: Boolean = true,
    ): EngineAttempt {
        if (!healthTracker.isAvailable(engine)) {
            return EngineAttempt(emptyList(), EngineAttemptKind.UNAVAILABLE)
        }
        val parser = parsers[engine]
            ?: return EngineAttempt(emptyList(), EngineAttemptKind.UNAVAILABLE)

        var lastKind = EngineAttemptKind.NO_RESULTS
        for (url in parser.buildRequestUrls(encodedQuery, offset, category, safeSearch)) {
            val outcome = tryFetchAndParse(parser, engine, url, encodedQuery, offset, category, safeSearch, adBlockEnabled, allowGenericFallback)
            when (outcome) {
                EngineFetchOutcome.RateLimited -> {
                    healthTracker.recordRateLimited(engine)
                    // Wall on this host: try the next candidate URL (hosts wall
                    // independently, e.g. DDG html vs lite). Cooldown still
                    // applies to future searches of this engine.
                    lastKind = EngineAttemptKind.RATE_LIMITED
                }
                is EngineFetchOutcome.Results -> {
                    if (outcome.results.isNotEmpty()) {
                        val resolved = if (engine == EngineId.BRAVE) resolveBraveGoUrls(outcome.results) else outcome.results
                        healthTracker.recordSuccess(engine, resolved.size)
                        return EngineAttempt(resolved, EngineAttemptKind.RESULTS)
                    }
                    lastKind = EngineAttemptKind.NO_RESULTS
                }
                EngineFetchOutcome.Timeout -> lastKind = EngineAttemptKind.TIMEOUT
                is EngineFetchOutcome.Failure -> lastKind = EngineAttemptKind.FAILURE
                EngineFetchOutcome.NoResults -> lastKind = EngineAttemptKind.NO_RESULTS
            }
        }
        android.util.Log.w("WebSearchRepository", "[$engine] all candidate URLs exhausted with 0 results ($lastKind)")
        return EngineAttempt(emptyList(), lastKind)
    }

    private sealed interface EngineFetchOutcome {
        data object RateLimited : EngineFetchOutcome
        data object NoResults : EngineFetchOutcome
        data object Timeout : EngineFetchOutcome
        data class Failure(val cause: Exception?) : EngineFetchOutcome
        data class Results(val results: List<SearchResult>) : EngineFetchOutcome
    }

    private suspend fun tryFetchAndParse(
        parser: EngineParser,
        engine: EngineId,
        url: String,
        encodedQuery: String,
        offset: Int,
        category: SearchCategory,
        safeSearch: Boolean,
        adBlockEnabled: Boolean,
        allowGenericFallback: Boolean = true,
    ): EngineFetchOutcome {
        // Engines that bot-challenge GET-with-query (DuckDuckGo) declare POST form
        // fields — issue the request as a form POST instead of a GET.
        val formFields = parser.buildRequestFormFields(encodedQuery, offset, category, safeSearch)
        val fetch = if (formFields.isNotEmpty()) {
            httpClient.fetchPost(url, formFields)
        } else {
            httpClient.fetch(url)
        }
        val body = when (fetch) {
            is FetchResult.Success -> fetch.body
            FetchResult.RateLimited -> return EngineFetchOutcome.RateLimited
            is FetchResult.BotChallenge -> {
                // Parse-before-cooldown: marker substrings also appear on
                // otherwise-valid pages. Only cool the engine down when the
                // body truly yields no results.
                val rescued = fetch.body.takeIf { it.isNotBlank() }?.let { body ->
                    parseFetchBody(body, parser, engine, url, category, adBlockEnabled, allowGenericFallback)
                }.orEmpty()
                if (rescued.isNotEmpty()) return EngineFetchOutcome.Results(rescued)
                android.util.Log.w("WebSearchRepository", "[$engine] bot challenge at $url — cooling down")
                healthTracker.recordRateLimited(engine)
                return EngineFetchOutcome.RateLimited
            }
            FetchResult.Timeout -> {
                android.util.Log.w("WebSearchRepository", "[$engine] timeout fetching $url")
                return EngineFetchOutcome.Timeout
            }
            is FetchResult.Failure -> {
                android.util.Log.w("WebSearchRepository", "[$engine] error fetching $url", fetch.cause)
                return EngineFetchOutcome.Failure(fetch.cause)
            }
        }

        val parsed = parseFetchBody(body, parser, engine, url, category, adBlockEnabled, allowGenericFallback)
        return if (parsed.isNotEmpty()) EngineFetchOutcome.Results(parsed) else EngineFetchOutcome.NoResults
    }

    private fun parseFetchBody(
        body: String,
        parser: EngineParser,
        engine: EngineId,
        url: String,
        category: SearchCategory,
        adBlockEnabled: Boolean,
        allowGenericFallback: Boolean = true,
    ): List<SearchResult> {
        if (parser.looksLikeJson(body)) {
            val jsonResults = parser.parseJson(body, category, adBlockEnabled)
            if (jsonResults.isNotEmpty()) return jsonResults
        }
        val doc = Jsoup.parse(body, url)
        val parsed = parser.parseHtml(doc, category, adBlockEnabled)
        if (parsed.isNotEmpty()) return parsed
        // Specific parser yielded nothing — the engine likely changed its markup.
        // Try a lenient generic scrape before giving up on this URL entirely.
        // Skipped for last-resort top-ups: anchor-scraping a wall page
        // produces unrelated junk labelled with the engine's name.
        return if (allowGenericFallback) {
            genericFallback.parse(doc, engine, category, adBlockEnabled)
        } else {
            emptyList()
        }
    }

    // ─── Page content ───────────────────────────────────────────────────────────

    /** Typed page fetch for Deep Dive: null on empty or failed fetch, no sentinel strings. */
    suspend fun fetchWebsiteContentOrNull(url: String): String? = withContext(Dispatchers.IO) {
        try {
            val html = httpClient.fetchRaw(url) ?: return@withContext null
            val doc = Jsoup.parse(html, url)
            doc.select("script,style,nav,footer,header,aside,.ads,.sidebar,#cookie-banner").remove()
            val text = (doc.select("article,main,.content,.post-content,#content,.article-body").firstOrNull()
                ?: doc.body()).text()
            if (text.isBlank()) null
            else if (text.length > 4_000) text.take(4_000) + "… [truncated]" else text
        } catch (e: Exception) {
            android.util.Log.w("WebSearchRepository", "Page fetch failed for $url", e)
            null
        }
    }

    suspend fun fetchWebsiteContent(url: String): String = withContext(Dispatchers.IO) {
        try {
            val html = httpClient.fetchRaw(url) ?: return@withContext "Error: Empty response"
            val doc = Jsoup.parse(html, url)
            doc.select("script,style,nav,footer,header,aside,.ads,.sidebar,#cookie-banner").remove()
            val text = (doc.select("article,main,.content,.post-content,#content,.article-body").firstOrNull()
                ?: doc.body()).text()
            if (text.length > 4_000) text.take(4_000) + "… [truncated]" else text
        } catch (e: Exception) {
            "Error: ${e.message}"
        }
    }

    suspend fun fetchWebsiteContentRaw(url: String): String? = httpClient.fetchRaw(url)

    /** Dedicated fetcher for ad-block list text files (generous timeout, bypasses DoH). */
    suspend fun fetchBlocklistRaw(url: String): String? = httpClient.fetchBlocklist(url)

    // ─── DAO wrappers ───────────────────────────────────────────────────────────

    suspend fun addHistory(query: String) = searchDao.recordHistory(query)
    suspend fun deleteHistory(id: Long) = searchDao.deleteHistory(id)
    suspend fun clearHistory() = searchDao.clearHistory()
    suspend fun addBookmark(title: String, url: String) = searchDao.insertBookmark(BookmarkEntry(title = title, url = url))
    suspend fun removeBookmark(url: String) = searchDao.deleteBookmarkByUrl(url)
    suspend fun isBookmarked(url: String): Boolean = searchDao.isBookmarked(url)
    suspend fun addQuickLink(title: String, url: String) = searchDao.insertQuickLink(QuickLinkEntry(title = title, url = url))
    suspend fun removeQuickLink(id: Long) = searchDao.deleteQuickLink(id)
    suspend fun updateBookmark(id: Long, title: String, url: String) = searchDao.updateBookmark(id, title, url)
    suspend fun updateQuickLink(id: Long, title: String, url: String) = searchDao.updateQuickLink(id, title, url)
    suspend fun updateQuickLinks(entries: List<QuickLinkEntry>) = searchDao.updateQuickLinks(entries)

    companion object {
        private const val BRAVE_GO_RESOLVE_LIMIT = 16
        private val BRAVE_DESTINATION_REGEX = Regex("href=\"(https?://[^\"]+)\"[^>]*>\\s*https?://")
        private val BRAVE_FALLBACK_LINK_REGEX = Regex("href=\"((?:https?://)(?![^\"]*brave\\.com)[^\"]+)\"")

        val ALLOWED_VIDEO_DOMAINS = listOf(
            "youtube.com", "youtu.be",
            "tiktok.com",
            "vimeo.com",
            "twitch.tv",
            "dailymotion.com",
            "reddit.com",
            "odysee.com",
        )

        fun isAllowedVideoTarget(url: String): Boolean {
            val host = try { java.net.URI(url).host?.lowercase().orEmpty() } catch (_: Exception) { "" }
            return ALLOWED_VIDEO_DOMAINS.any { domain -> host == domain || host.endsWith(".$domain") }
        }

        /** Hosts whose result pages are playable videos by construction (watch/video URLs). */
        private val STRONG_VIDEO_HOSTS = listOf("youtube.com", "youtu.be", "vimeo.com", "tiktok.com", "dailymotion.com", "odysee.com")

        /**
         * A Videos-tab row must be an actually playable video page: an
         * allowlisted video host, and for mixed hosts (twitch/reddit) a
         * /video(s)/ or /watch path. Articles that merely mention a topic
         * never qualify, even when no allowlisted result exists.
         */
        fun isPlayableVideo(result: SearchResult): Boolean {
            val host = try { java.net.URI(result.url).host?.lowercase().orEmpty() } catch (_: Exception) { "" }
            fun matches(domain: String) = host == domain || host.endsWith(".$domain")
            if (ALLOWED_VIDEO_DOMAINS.none { matches(it) }) return false
            if (STRONG_VIDEO_HOSTS.any { matches(it) }) return true
            return hasVideoEvidence(result)
        }

        private val VIDEO_EXTENSIONS = listOf(".mp4", ".webm", ".mov", ".m3u8", ".mkv")
        private val DURATION_REGEX = Regex("\\b\\d{1,2}:\\d{2}(:\\d{2})?\\b")

        private fun urlPath(url: String): String = try {
            java.net.URI(url).path?.lowercase().orEmpty()
        } catch (_: Exception) { "" }

        /** Strong evidence the target itself is a video page/file (not an article about one). */
        fun hasVideoEvidence(result: SearchResult): Boolean {
            val path = urlPath(result.url)
            return VIDEO_EXTENSIONS.any { path.endsWith(it) } ||
                path.contains("/video") || path.contains("/watch") ||
                DURATION_REGEX.containsMatchIn(result.snippet)
        }

        private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".avif", ".svg", ".bmp")

        /** The parser resolved an actual image for this result (file URL, or a distinct thumbnail). */
        fun hasImageEvidence(result: SearchResult): Boolean {
            if (IMAGE_EXTENSIONS.any { urlPath(result.url).endsWith(it) }) return true
            return result.imageUrl?.startsWith("http") == true
        }

        fun filterMediaResults(category: SearchCategory, results: List<SearchResult>): List<SearchResult> {
            return when (category) {
                SearchCategory.VIDEOS -> results.filter { isPlayableVideo(it) }
                SearchCategory.IMAGES -> results.filter { hasImageEvidence(it) }
                else -> results
            }
        }
    }
}
