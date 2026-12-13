/*
 * Copyright (C) 2026 Toolz Contributors
 * GPL-3.0 License
 */
package com.frerox.toolz.data.search.engine

enum class EngineId(val label: String) {
    DUCKDUCKGO("DuckDuckGo"),
    BRAVE("Brave"),
    BING("Bing"),
    YAHOO("Yahoo"),
    MOJEEK("Mojeek"),
    QWANT("Qwant"),
    MARGINALIA("Marginalia"),
    PRESEARCH("Presearch"),
    ECOSIA("Ecosia"),
    SWISSCOWS("Swisscows"),
    STARTPAGE("Startpage"),
    CUSTOM("Custom"),
    META("Meta");
    companion object {
        /**
         * Engine classification (live-verified 2026-12 against real endpoints):
         *  - TIER A / META: independent indexes serving SSR HTML keylessly —
         *    DuckDuckGo (POST html/lite), Brave (full web/news/images/videos),
         *    Marginalia (old-search small-web), Mojeek (independent, walls on
         *    flagged IPs then cools down).
         *  - TIER B single-engine only: Bing (works, ck/a-redirect links
         *    decoded by its parser). Excluded from META web: syndicated
         *    results add no diversity. Still last-resort for media/AI top-up.
         *  - REMOVED: Yahoo (500/bot-wall + Bing-syndicated), Qwant
         *    (DataDome-walled on every surface), Presearch (redirects to
         *    account signup), Ecosia (Cloudflare 403), Startpage (Anubis
         *    proof-of-work wall), Swisscows (JS-only embedded search).
         *    Enum entries stay so persisted settings remain readable;
         *    [fromString] remaps them to META instead of dead-ending.
         */
        private val REMOVED = setOf(YAHOO, QWANT, PRESEARCH, ECOSIA, SWISSCOWS, STARTPAGE)

        fun fromString(raw: String): EngineId {
            val parsed = entries.find { it.name == raw.uppercase() } ?: return META
            return if (parsed in REMOVED) META else parsed
        }

        /** Engines with a registered parser that actually returns results. */
        val CONCRETE: List<EngineId> = listOf(DUCKDUCKGO, BRAVE, MARGINALIA, MOJEEK, BING)

        /** META web/AI fan-out: Tier A only, no Bing/Yahoo syndication. */
        val META_MEMBERS: List<EngineId> = listOf(DUCKDUCKGO, BRAVE, MARGINALIA, MOJEEK)

        /** Dedicated AI set: same independent Tier A fan-out as META web. */
        val AI_META_MEMBERS: List<EngineId> = META_MEMBERS
    }
}
