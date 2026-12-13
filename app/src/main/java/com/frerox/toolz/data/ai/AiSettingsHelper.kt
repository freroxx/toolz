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

/**
 * Provider metadata + lightweight validation for the AI stack.
 *
 * Server-driven: [installCatalog] (called by [AiCatalogRepository] at app
 * start and on refresh) swaps every table below for the live payload from
 * `GET /api/models`. Until a catalog is installed — offline, first launch,
 * fetch failure — the private `bundled*` tables apply. They are a snapshot
 * of `toolz-website/api/models.ts` (catalog v5, 2026-12-06); re-sync them
 * whenever that file's version bumps.
 *
 * Public signatures are unchanged, so all existing callers work untouched.
 * [canonicalProvider] stays local: it defines stable provider identity and
 * must never depend on the network.
 */
object AiSettingsHelper {

    // ── Remote catalog state ─────────────────────────────────────────────

    @Volatile
    private var remote: AiCatalogResponse? = null

    /**
     * Install a server catalog. Ignores empty payloads. Only the newest
     * version wins — the repository enforces the version guard, this is a
     * second line of defense for direct callers/tests.
     */
    fun installCatalog(catalog: AiCatalogResponse) {
        if (catalog.providers.isEmpty()) return
        val current = remote
        if (current != null && catalog.version < current.version) return
        remote = catalog
    }

    /** True once a server catalog is active (Settings shows "updated …"). */
    fun isUsingRemoteCatalog(): Boolean = remote != null

    fun remoteCatalogVersion(): Int? = remote?.version

    fun remoteCatalogUpdatedAt(): String? = remote?.updatedAt?.takeIf { it.isNotBlank() }

    private fun normalizeKey(s: String): String =
        s.lowercase().filter { it.isLetterOrDigit() }

    /** Find the remote entry by display name ("OpenCode Zen") or id ("opencode-zen"). */
    private fun remoteProvider(provider: String): AiCatalogProvider? {
        val catalog = remote ?: return null
        val want = normalizeKey(canonicalProvider(provider))
        return catalog.providers.firstOrNull {
            normalizeKey(it.displayName) == want || normalizeKey(it.id) == want
        }
    }

    val providers: List<String>
        get() = remote?.providers
            ?.map { it.displayName }
            ?.filter { it.isNotBlank() }
            ?.takeIf { it.isNotEmpty() }
            ?: bundledProviders

    private val bundledProviders = listOf(
        "Gemini", "ChatGPT", "Groq", "Claude", "DeepSeek", "OpenRouter",
        "OpenCode Zen", "OpenCode Go"
    )

    /** Short aliases accepted anywhere a provider string is compared. */
    fun canonicalProvider(provider: String): String = when (provider.trim().lowercase()) {
        "zen", "opencode zen", "opencode-zen", "opencode/zen" -> "OpenCode Zen"
        "go", "opencode go", "opencode-go", "opencode/go" -> "OpenCode Go"
        "gemini", "google" -> "Gemini"
        "chatgpt", "openai" -> "ChatGPT"
        "groq" -> "Groq"
        "claude", "anthropic" -> "Claude"
        "deepseek" -> "DeepSeek"
        "openrouter" -> "OpenRouter"
        else -> provider
    }

    private val openAiCompatibleProviders = setOf(
        "ChatGPT", "Groq", "DeepSeek", "OpenRouter", "OpenCode Zen", "OpenCode Go"
    )

    /** Free-first recommended defaults (models.ts v5, 2026-12-06). */
    fun getRecommendedModel(provider: String): String {
        remoteProvider(provider)?.recommendedModel?.takeIf { it.isNotBlank() }?.let { return it }
        return bundledRecommendedModel(provider)
    }

    private fun bundledRecommendedModel(provider: String): String = when (canonicalProvider(provider)) {
        "Gemini" -> "gemini-3.5-flash-lite"
        "ChatGPT" -> "gpt-6-luna"
        "Groq" -> "openai/gpt-oss-20b"
        "Claude" -> "claude-haiku-5-5"
        "DeepSeek" -> "deepseek-flash"
        "OpenRouter" -> "nvidia/nemotron-3-ultra-550b-a55b:free"
        "OpenCode Zen" -> "glm-5.3-flash"
        "OpenCode Go" -> "glm-5.3-flash"
        else -> "gemini-3.5-flash-lite"
    }

    /** Cheap/fast fallback used when the selected model 404s or rate-limits. */
    fun getFallbackModels(provider: String): List<String> {
        remoteProvider(provider)?.fallbackModels?.takeIf { it.isNotEmpty() }?.let { return it }
        return bundledFallbackModels(provider)
    }

    private fun bundledFallbackModels(provider: String): List<String> = when (canonicalProvider(provider)) {
        "Groq" -> listOf("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b")
        "Gemini" -> listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-4-hydrogen")
        "ChatGPT" -> listOf("gpt-6-luna", "gpt-6-sol", "gpt-6.2-sol")
        "Claude" -> listOf("claude-haiku-5-5", "claude-sonnet-5-5", "claude-haiku-4-5")
        "DeepSeek" -> listOf("deepseek-flash", "deepseek-v4-pro")
        "OpenRouter" -> listOf(
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "nvidia/nemotron-3.5-super-vl:free",
            "baidu/ernie-5.5-flash-preview:free",
            "openrouter/free"
        )
        "OpenCode Zen" -> listOf(
            "glm-5.3-flash",
            "deepseek-v4.1-flash",
            "minimax-m3",
            "glm-5.3"
        )
        "OpenCode Go" -> listOf("glm-5.3-flash", "deepseek-v4.1-flash", "mimo-v2.6-flash", "minimax-m3.1-flash")
        else -> emptyList()
    }

    fun getModels(provider: String): List<String> {
        remoteProvider(provider)?.models?.takeIf { it.isNotEmpty() }?.let { return it }
        return bundledModels(provider)
    }

    private fun bundledModels(provider: String): List<String> = when (canonicalProvider(provider)) {
        "Gemini" -> listOf(
            // Free tier first (models.ts v5)
            "gemini-3.5-flash-lite",
            "gemini-3.8-flash",
            "gemini-4-hydrogen",
            "gemma-4-31b-it",
            "gemma-4-26b-a4b-it",
            // Paid flagships
            "gemini-4-neon",
            "gemini-4-carbon"
        )
        "ChatGPT" -> listOf(
            "gpt-6-luna",
            "gpt-6.2-sol",
            "gpt-6.2-astra"
        )
        "Groq" -> listOf(
            // Production (console.groq.com/docs/models, models.ts v5)
            "openai/gpt-oss-20b",
            "openai/gpt-oss-120b",
            // Preview (may vanish at short notice)
            "qwen/qwen3.8-27b"
        )
        "Claude" -> listOf(
            "claude-haiku-5-5",
            "claude-sonnet-5-5",
            "claude-opus-5-5",
            "claude-fable-5-2"
        )
        "DeepSeek" -> listOf(
            "deepseek-flash",
            "deepseek-v4-pro"
        )
        "OpenRouter" -> listOf(
            // Free (:free) — $0 (models.ts v5)
            "nvidia/nemotron-3-ultra-550b-a55b:free",
            "nvidia/nemotron-3.5-super-vl:free",
            "baidu/ernie-5.5-flash-preview:free",
            "nvidia/nemotron-3.5-lightning:free",
            "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free",
            "openrouter/free",
            // Cheap
            "openai/gpt-6-luna",
            "tencent/hy4-flash",
            "deepseek/deepseek-v4.1-flash",
            "z-ai/glm-5.3-flash",
            "xiaomi/mimo-v2.6-flash",
            "anthropic/claude-haiku-5.5",
            "google/gemini-3.8-flash",
            "openai/gpt-oss-120b",
            // Strong value
            "xiaomi/mimo-v2.6-pro",
            "deepseek/deepseek-v4-pro-0813",
            "z-ai/glm-5.3",
            "moonshotai/kimi-k3.1-pro",
            "google/gemini-4-hydrogen",
            "anthropic/claude-sonnet-5.5",
            "openai/gpt-6.2-sol",
            "qwen/qwen3.8-max-0902",
            "x-ai/grok-4.7",
            // Flagship
            "google/gemini-4-neon",
            "anthropic/claude-opus-5.5",
            "openai/gpt-6.2-astra",
            "anthropic/claude-fable-5.2"
        )
        "OpenCode Zen" -> listOf(
            // Cheap (paid) — safe defaults; chat-completions models only (models.ts v5)
            "glm-5.3-flash",
            "deepseek-v4.1-flash",
            "minimax-m3",
            // FREE ($0, limited time)
            "deepseek-v4.1-flash-free",
            "mimo-v2.6-flash-free",
            "nemotron-3.5-super-vl-free",
            "nemotron-3.5-lightning-free",
            "hy4-flash-free",
            "iceman-free",
            "big-pickle",
            // Strong value
            "glm-5.3",
            "mistral-large-4",
            "kimi-k2.6",
            "deepseek-v4-pro",
            "qwen3.8-max",
            "kimi-k3.1-pro"
        )
        "OpenCode Go" -> listOf(
            // Fast/cheap first; chat-completions models only (models.ts v5)
            "glm-5.3-flash",
            "deepseek-v4.1-flash",
            "mimo-v2.6-flash",
            "minimax-m3.1-flash",
            "hy4-flash",
            // Zero-priced promos (data-sharing contributor models)
            "beam-contributor",
            "iceman-contributor-free",
            // Strong value
            "glm-5.3",
            "glm-5.4",
            "kimi-k3.1-pro",
            "mimo-v2.6-pro",
            "deepseek-v4-pro",
            "minimax-m4",
            "hy4"
        )
        else -> emptyList()
    }

    /** Models that cost $0 / are on a generous free tier. Used for badges. */
    fun isFreeModel(provider: String, model: String): Boolean {
        val m = model.lowercase()
        // Universal rules — safe for models the catalog hasn't seen yet.
        if (m.endsWith(":free") || m.endsWith("-free")) return true
        if (m in setOf("big-pickle", "beam-contributor")) return true
        // OR logic: either remote OR bundled grants free status (incomplete server tables must not hide bundled frees).
        val remoteFree = remoteProvider(provider)?.freeModels?.any { it.equals(model, ignoreCase = true) } == true
        if (remoteFree) return true
        return bundledIsFreeModel(provider, model)
    }

    private fun bundledIsFreeModel(provider: String, model: String): Boolean {
        val m = model.lowercase()
        // Explicit freeModels lists from models.ts v5 (suffix rules above cover :free/-free).
        return when (canonicalProvider(provider)) {
            "OpenCode Zen" -> m in setOf(
                "deepseek-v4.1-flash-free", "mimo-v2.6-flash-free",
                "nemotron-3.5-super-vl-free", "nemotron-3.5-lightning-free",
                "hy4-flash-free", "iceman-free", "big-pickle"
            )
            "OpenCode Go" -> m in setOf("beam-contributor", "iceman-contributor-free")
            // Groq free dev tier covers its whole (tiny) catalog
            "Groq" -> m in setOf("openai/gpt-oss-20b", "openai/gpt-oss-120b", "qwen/qwen3.8-27b")
            "Gemini" -> m in setOf(
                "gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-4-hydrogen",
                "gemma-4-31b-it", "gemma-4-26b-a4b-it"
            )
            // Other OpenRouter frees end in :free (suffix rule above); the router does not.
            "OpenRouter" -> m == "openrouter/free"
            else -> false
        }
    }

    /** Retired model IDs that now 404 — auto-migrated to a live equivalent. */
    fun migrateRetiredModel(provider: String, model: String): String? {
        // OR logic: remote migration wins, but bundled still applies when remote
        // knows the provider yet omits a retired entry (incomplete server table).
        remoteProvider(provider)?.retiredModels?.let { retired ->
            retired.entries.firstOrNull { it.key.equals(model, ignoreCase = true) }?.let { return it.value }
        }
        return bundledMigrateRetiredModel(provider, model)
    }

    private fun bundledMigrateRetiredModel(provider: String, model: String): String? {
        // models.ts v5 retiredModels, per provider.
        val retired: Map<String, String> = when (canonicalProvider(provider)) {
            "Gemini" -> mapOf(
                "gemini-2.5-flash-lite" to "gemini-3.5-flash-lite",
                "gemini-2.5-flash" to "gemini-3.8-flash",
                "gemini-2.5-pro" to "gemini-4-neon",
                "gemini-3.5-flash" to "gemini-3.8-flash",
                "gemini-3.6-flash" to "gemini-3.8-flash",
                "gemini-3.7-flash" to "gemini-3.8-flash",
                "gemini-3.1-flash-lite" to "gemini-3.5-flash-lite",
                "gemini-3.1-pro-preview" to "gemini-4-neon",
                "gemini-4-argon" to "gemini-4-neon",
                "gemini-3.1-pro" to "gemini-4-neon",
                "gemini-3.0-pro" to "gemini-4-neon",
                "gemini-3-pro-preview" to "gemini-4-neon",
                "gemini-3.0-flash" to "gemini-3.8-flash",
                "gemini-3-flash" to "gemini-3.8-flash",
                "gemini-3.1-flash" to "gemini-3.8-flash"
            )
            "ChatGPT" -> mapOf(
                "gpt-5.6-luna" to "gpt-6-luna",
                "gpt-5.6-terra" to "gpt-6.2-sol",
                "gpt-5.6-sol" to "gpt-6.2-sol",
                "gpt-6.1-sol" to "gpt-6.2-sol",
                "gpt-6-astra" to "gpt-6.2-astra"
            )
            "Groq" -> mapOf(
                "groq/compound" to "openai/gpt-oss-120b",
                "groq/compound-mini" to "openai/gpt-oss-20b",
                "llama-3.1-8b-instant" to "openai/gpt-oss-20b",
                "llama-3.1-8b-versatile" to "openai/gpt-oss-20b",
                "llama3-8b-8192" to "openai/gpt-oss-20b",
                "allam-2-7b" to "openai/gpt-oss-20b",
                "llama-3.3-70b-versatile" to "openai/gpt-oss-120b",
                "meta-llama/llama-4-behemoth-288b" to "openai/gpt-oss-20b",
                "meta-llama/llama-4-maverick-17b" to "openai/gpt-oss-20b",
                "meta-llama/llama-4-scout-17b" to "openai/gpt-oss-20b",
                "meta-llama/llama-4-maverick-17b-128e-instruct" to "openai/gpt-oss-20b",
                "meta-llama/llama-4-scout-17b-16e-instruct" to "openai/gpt-oss-20b",
                "meta-llama/llama-3.3-70b-instruct" to "openai/gpt-oss-120b",
                "meta-llama/llama-3.1-8b-instruct" to "openai/gpt-oss-20b",
                "deepseek/deepseek-r1-distill-70b" to "openai/gpt-oss-120b",
                "deepseek-r1-distill-llama-70b" to "openai/gpt-oss-120b",
                "qwen/qwen3-vl-32b-instruct" to "qwen/qwen3.8-27b",
                "qwen/qwen3-32b" to "qwen/qwen3.8-27b",
                "qwen/qwen3.6-27b" to "qwen/qwen3.8-27b",
                "mistral/mistral-saba-24b" to "openai/gpt-oss-120b",
                "mixtral-8x7b-32768" to "openai/gpt-oss-120b",
                "moonshotai/kimi-k2-instruct" to "openai/gpt-oss-120b",
                "minimaxai/minimax-m2.7" to "openai/gpt-oss-120b",
                "meta-models/muse-spark-open" to "openai/gpt-oss-120b"
            )
            "Claude" -> mapOf(
                "claude-fable-5-1" to "claude-fable-5-2",
                "claude-fable-5" to "claude-fable-5-2"
            )
            "DeepSeek" -> mapOf(
                "deepseek-chat" to "deepseek-flash",
                "deepseek-reasoner" to "deepseek-flash",
                "deepseek-v4-flash" to "deepseek-flash",
                "deepseek-v4-flash-vision-exp" to "deepseek-flash",
                "deepseek-v4.1-flash" to "deepseek-flash"
            )
            "OpenRouter" -> mapOf(
                "thinkingmachines/inkling:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "thinkingmachines/inkling-small:free" to "nvidia/nemotron-3.5-lightning:free",
                "nvidia/nemotron-3-super-120b-a12b:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "nvidia/nemotron-3-nano-30b-a3b:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "google/gemma-4-31b-it:free" to "nvidia/nemotron-3.5-super-vl:free",
                "google/gemma-4-26b-a4b-it:free" to "nvidia/nemotron-3.5-super-vl:free",
                "google/gemma-3-27b-it:free" to "nvidia/nemotron-3.5-super-vl:free",
                "poolside/laguna-s-2.1:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "poolside/laguna-xs-2.1:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "cohere/north-mini-code:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "dots-studio/dots-3-note-preview:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "deepseek/deepseek-chat:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "deepseek/deepseek-r1:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "deepseek/deepseek-chat-v3-0324:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "meta-llama/llama-4-scout:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "meta-llama/llama-4-maverick:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "qwen/qwen3-coder:free" to "nvidia/nemotron-3-ultra-550b-a55b:free",
                "openai/gpt-oss-120b:free" to "openai/gpt-oss-120b",
                "openai/gpt-oss-20b:free" to "openai/gpt-oss-120b",
                "openai/gpt-6.1-sol" to "openai/gpt-6.2-sol",
                "openai/gpt-6-astra" to "openai/gpt-6.2-astra",
                "anthropic/claude-fable-5.1" to "anthropic/claude-fable-5.2",
                "moonshotai/kimi-k3" to "moonshotai/kimi-k3.1-pro",
                "google/gemini-4-argon" to "google/gemini-4-neon"
            )
            "OpenCode Zen" -> mapOf(
                "glm-5.3-flash-free" to "deepseek-v4.1-flash-free",
                "nemotron-3-ultra-free" to "nemotron-3.5-super-vl-free",
                "beam-free" to "deepseek-v4.1-flash-free",
                "longcat-2.5-preview-free" to "deepseek-v4.1-flash-free",
                "muse-spark-1.3-contributor-free" to "deepseek-v4.1-flash-free",
                "muse-spark-1.2-contributor-free" to "deepseek-v4.1-flash-free",
                "mimo-v2.5-free" to "mimo-v2.6-flash-free",
                "ling-3.0-flash-fin-free" to "deepseek-v4.1-flash-free",
                "deepseek-v4-flash-free" to "deepseek-v4.1-flash-free",
                "deepseek-v4-flash" to "deepseek-v4.1-flash",
                "minimax-m2.7" to "minimax-m3",
                "minimax-m2.5" to "minimax-m3",
                "kimi-k2.7-code" to "kimi-k3.1-pro",
                "kimi-k2.5" to "kimi-k2.6",
                "kimi-k3" to "kimi-k3.1-pro",
                "glm-5.1" to "glm-5.3",
                "glm-5.2" to "glm-5.3",
                "qwen3.6-plus" to "qwen3.8-max",
                "qwen3.7-plus" to "qwen3.8-max",
                "gpt-5.6-luna" to "glm-5.3-flash",
                "gpt-6-luna" to "glm-5.3-flash",
                "gemini-3.5-flash" to "deepseek-v4.1-flash",
                "gemini-3-flash" to "deepseek-v4.1-flash",
                "claude-haiku-4-5" to "glm-5.3-flash",
                "claude-sonnet-5" to "qwen3.8-max",
                "claude-sonnet-5-5" to "qwen3.8-max",
                "grok-4.5" to "kimi-k3.1-pro",
                "muse-spark-1.3" to "glm-5.3"
            )
            "OpenCode Go" -> mapOf(
                "glm-5.1" to "glm-5.3",
                "glm-5.2" to "glm-5.3",
                "kimi-k2.6" to "kimi-k3.1-pro",
                "kimi-k2.7-code" to "kimi-k3.1-pro",
                "kimi-k3" to "kimi-k3.1-pro",
                "deepseek-v4-flash" to "deepseek-v4.1-flash",
                "deepseek-v4-flash-vision-exp" to "deepseek-v4.1-flash",
                "minimax-m2.7" to "minimax-m3.1-flash",
                "hy4-preview" to "hy4",
                "hy3" to "hy4",
                "beam-free" to "beam-contributor",
                "longcat-2.5-preview-free" to "glm-5.3-flash",
                "minimax-m3" to "minimax-m3.1-flash",
                "qwen3.6-plus" to "glm-5.3",
                "qwen3.7-plus" to "glm-5.3",
                "qwen3.7-max" to "glm-5.3",
                "qwen3.8-max" to "glm-5.3",
                "qwen4-max" to "glm-5.4",
                "qwen3.8-flash" to "glm-5.3-flash",
                "muse-spark-1.3-contributor" to "glm-5.3-flash",
                "muse-spark-1.2-contributor" to "glm-5.3-flash",
                "grok-4.6" to "glm-5.3",
                "grok-4.7" to "glm-5.3",
                "gpt-5.6-luna" to "glm-5.3-flash",
                "gpt-6-luna" to "glm-5.3-flash",
                "claude-haiku-5-5" to "glm-5.3-flash",
                "gemini-4-argon" to "glm-5.4"
            )
            else -> emptyMap()
        }
        return retired.entries.firstOrNull { it.key.equals(model, ignoreCase = true) }?.value
    }

    fun supportsVision(provider: String, model: String): Boolean {
        val p = canonicalProvider(provider)
        if (model.contains("vision", ignoreCase = true) || model.contains("vl", ignoreCase = true)) {
            return true
        }
        remoteProvider(provider)?.let { entry ->
            // Empty string in the list = provider-wide support (matches all).
            return entry.visionSubstrings.any { sub -> model.contains(sub, ignoreCase = true) }
        }
        return bundledSupportsVision(p, model)
    }

    // Substrings mirror models.ts v5 visionSubstrings ("vision"/"vl" already
    // handled by supportsVision above, so they are not repeated here).
    private fun bundledSupportsVision(p: String, model: String): Boolean {
        return when (p) {
            "Gemini" -> model.contains("gemini", ignoreCase = true) || model.contains("gemma", ignoreCase = true)
            "ChatGPT" -> model.contains("gpt-6", ignoreCase = true) || model.contains("gpt-5", ignoreCase = true) ||
                    model.contains("gpt-4", ignoreCase = true)
            "Claude" -> true // visionSubstrings [""] — all Claude models support vision
            "OpenRouter" -> {
                model.contains("gemini", ignoreCase = true) ||
                        model.contains("claude", ignoreCase = true) ||
                        model.contains("gpt-6", ignoreCase = true) ||
                        model.contains("gpt-5", ignoreCase = true) ||
                        model.contains("gpt-4", ignoreCase = true) ||
                        model.contains("qwen", ignoreCase = true) ||
                        model.contains("gemma", ignoreCase = true) ||
                        model.contains("nemotron-3.5-super", ignoreCase = true) ||
                        model.contains("nemotron-3-nano-omni", ignoreCase = true) ||
                        model.contains("mimo", ignoreCase = true) ||
                        model.contains("grok", ignoreCase = true) ||
                        model.contains("kimi", ignoreCase = true) ||
                        model.contains("hy4", ignoreCase = true) ||
                        model.contains("glm-5.3", ignoreCase = true) ||
                        model.contains("deepseek-v4.1", ignoreCase = true)
            }
            "OpenCode Zen" -> {
                model.contains("kimi", ignoreCase = true) ||
                        model.contains("qwen", ignoreCase = true) ||
                        model.contains("mimo", ignoreCase = true) ||
                        model.contains("deepseek-v4.1-flash", ignoreCase = true)
            }
            "OpenCode Go" -> {
                model.contains("kimi", ignoreCase = true) ||
                        model.contains("mimo", ignoreCase = true) ||
                        model.contains("deepseek-v4.1-flash", ignoreCase = true) ||
                        model.contains("beam", ignoreCase = true)
            }
            // gpt-oss is text-only on Groq; Qwen3.8-27B is the vision model.
            "Groq" -> model.contains("qwen", ignoreCase = true)
            "DeepSeek" -> model.contains("flash", ignoreCase = true)
            else -> false
        }
    }

    fun supportsFiles(provider: String, model: String): Boolean {
        remoteProvider(provider)?.let { entry ->
            val subs = entry.filesSubstrings
            // null = provider flag applies to every model; otherwise substring-gated.
            return if (subs != null) subs.any { sub -> model.contains(sub, ignoreCase = true) }
            else entry.supportsFiles
        }
        return bundledSupportsFiles(provider, model)
    }

    private fun bundledSupportsFiles(provider: String, model: String): Boolean {
        // Mirrors models.ts v5 filesSubstrings (null = provider-wide).
        return when (canonicalProvider(provider)) {
            "Gemini" -> model.contains("gemini", ignoreCase = true) // Gemma: images only, no documents
            "Claude" -> true
            "ChatGPT" -> model.contains("gpt-6", ignoreCase = true) || model.contains("gpt-5", ignoreCase = true) || model.contains("gpt-4", ignoreCase = true)
            "OpenRouter" -> model.contains("claude", ignoreCase = true) || model.contains("gemini", ignoreCase = true) || model.contains("gpt-6", ignoreCase = true) || model.contains("gpt-5", ignoreCase = true) || model.contains("gpt-4", ignoreCase = true)
            "OpenCode Zen", "OpenCode Go" -> true // gateway accepts attachments; model may ignore
            else -> false
        }
    }

    fun isOpenAiCompatible(provider: String): Boolean {
        remoteProvider(provider)?.let { return it.openAiCompatible }
        return canonicalProvider(provider) in openAiCompatibleProviders
    }

    fun getChatCompletionUrl(provider: String): String? {
        // NOTE: null is meaningful here (native-SDK providers) — a known
        // remote provider returns its field as-is, even when null.
        remoteProvider(provider)?.let { return it.chatCompletionUrl }
        return bundledChatCompletionUrl(provider)
    }

    private fun bundledChatCompletionUrl(provider: String): String? = when (canonicalProvider(provider)) {
        "ChatGPT" -> "https://api.openai.com/v1/chat/completions"
        "Groq" -> "https://api.groq.com/openai/v1/chat/completions"
        "DeepSeek" -> "https://api.deepseek.com/v1/chat/completions"
        "OpenRouter" -> "https://openrouter.ai/api/v1/chat/completions"
        "OpenCode Zen" -> "https://opencode.ai/inference/openai/v1/chat/completions"
        "OpenCode Go" -> "https://opencode.ai/inference/go/openai/v1/chat/completions"
        else -> null
    }

    fun getModelsUrl(provider: String): String? {
        remoteProvider(provider)?.let { return it.modelsUrl }
        return bundledModelsUrl(provider)
    }

    private fun bundledModelsUrl(provider: String): String? = when (canonicalProvider(provider)) {
        "ChatGPT" -> "https://api.openai.com/v1/models"
        "Groq" -> "https://api.groq.com/openai/v1/models"
        "DeepSeek" -> "https://api.deepseek.com/v1/models"
        "OpenRouter" -> "https://openrouter.ai/api/v1/models"
        "OpenCode Zen" -> "https://opencode.ai/inference/v1/models"
        "OpenCode Go" -> "https://opencode.ai/inference/go/v1/models"
        else -> null
    }

    fun getProviderDescription(provider: String): String {
        remoteProvider(provider)?.description?.takeIf { it.isNotBlank() }?.let { return it }
        return bundledDetailedInfo[canonicalProvider(provider)] ?: "General-purpose AI provider."
    }

    fun getApiKeyPlaceholder(provider: String): String {
        remoteProvider(provider)?.keyPlaceholder?.takeIf { it.isNotBlank() }?.let { return it }
        return bundledApiKeyPlaceholder(provider)
    }

    private fun bundledApiKeyPlaceholder(provider: String): String = when (canonicalProvider(provider)) {
        "Gemini" -> "AIza..."
        "ChatGPT" -> "sk-..."
        "Groq" -> "gsk_..."
        "Claude" -> "sk-ant-..."
        "DeepSeek" -> "sk-..."
        "OpenRouter" -> "sk-or-..."
        "OpenCode Zen" -> "Paste key from opencode.ai/auth"
        "OpenCode Go" -> "Paste key from opencode.ai/auth"
        else -> ""
    }

    fun getApiKeyUrl(provider: String): String {
        remoteProvider(provider)?.keyUrl?.takeIf { it.isNotBlank() }?.let { return it }
        return bundledApiKeyUrl(provider)
    }

    private fun bundledApiKeyUrl(provider: String): String = when (canonicalProvider(provider)) {
        "Gemini" -> "https://aistudio.google.com/app/apikey"
        "ChatGPT" -> "https://platform.openai.com/api-keys"
        "Groq" -> "https://console.groq.com/keys"
        "Claude" -> "https://console.anthropic.com/settings/keys"
        "DeepSeek" -> "https://platform.deepseek.com/api_keys"
        "OpenRouter" -> "https://openrouter.ai/keys"
        "OpenCode Zen" -> "https://opencode.ai/auth"
        "OpenCode Go" -> "https://opencode.ai/auth"
        else -> ""
    }

    fun normalizeApiKeyInput(raw: String): String {
        var s = raw.trim()
        // Pastes often include the "Bearer " scheme — the app adds it at request time.
        if (s.startsWith("Bearer ", ignoreCase = true)) s = s.substring(7).trim()
        // Strip wrapping quotes (ASCII + smart quotes from keyboards/docs), repeatedly:
        // a key saved WITH quotes looks set in Settings yet 401s on every call.
        var prev: String
        do {
            prev = s
            s = s.removePrefix("\"").removeSuffix("\"")
                .removePrefix("'").removeSuffix("'")
                .removePrefix("“").removeSuffix("”")
                .removePrefix("‘").removeSuffix("’")
                .trim()
        } while (s != prev)
        // Keys never contain whitespace or invisible format chars (ZWSP etc. from
        // web copy); drop them so a visually-correct paste can't 401.
        return s.filterNot { it.isWhitespace() || Character.getType(it) == Character.FORMAT.toInt() }
    }

    fun validateApiKey(provider: String, key: String): Boolean {
        val normalized = normalizeApiKeyInput(key)
        if (normalized.isBlank()) return true
        if (normalized.length < 8) return false

        remoteProvider(provider)?.let { entry ->
            // null prefix (OpenCode keys) = any key long enough.
            val prefix = entry.keyPrefix
            return if (prefix.isNullOrBlank()) true else normalized.startsWith(prefix)
        }
        return bundledValidateApiKey(provider, normalized)
    }

    private fun bundledValidateApiKey(provider: String, normalized: String): Boolean {
        return when (canonicalProvider(provider)) {
            "Gemini" -> normalized.startsWith("AIza")
            "ChatGPT" -> normalized.startsWith("sk-")
            "Groq" -> normalized.startsWith("gsk_")
            "Claude" -> normalized.startsWith("sk-ant-")
            "DeepSeek" -> normalized.startsWith("sk-")
            "OpenRouter" -> normalized.startsWith("sk-or-")
            // Zen / Go keys have no stable prefix — accept anything long enough
            "OpenCode Zen", "OpenCode Go" -> normalized.length >= 8
            else -> true
        }
    }

    fun isPlaceholder(key: String): Boolean {
        if (key.isBlank()) return true
        val k = key.uppercase()
        return k.contains("YOUR_") || k.contains("REPLACE_") ||
                k == "MISSING" || k == "DEFAULT" || k == "UNDEFINED" ||
                k == "NULL" || k == "API_KEY" || k.length < 10 ||
                k.contains("INSERT_") || k.contains("KEY_HERE")
    }

    fun isKnownModel(provider: String, model: String): Boolean {
        return getModels(provider).contains(model)
    }

    /**
     * Setup tutorials by provider. Remote entries override bundled ones;
     * bundled fills any gaps (and covers brand-new providers if the server
     * ever omits a tutorial).
     */
    val tutorials: Map<String, List<String>>
        get() = bundledTutorials + remoteTutorials()

    private fun remoteTutorials(): Map<String, List<String>> =
        remote?.providers
            ?.filter { it.displayName.isNotBlank() && it.tutorial.isNotEmpty() }
            ?.associate { it.displayName to it.tutorial }
            ?: emptyMap()

    private val bundledTutorials: Map<String, List<String>> = mapOf(
        "Gemini" to listOf(
            "Open Google AI Studio (aistudio.google.com) and sign in with your Google account",
            "Click 'Get API key' in the left sidebar",
            "Click 'Create API key', then pick or create a Google Cloud project",
            "Copy the key (starts with AIza...) and paste it here",
            "Free tier needs no credit card but is rate-limited per project (and free-tier prompts may be used by Google to improve its products); Gemini 4 Neon / Carbon require a billing account. On 429 errors wait a bit or pick a Flash-Lite model"
        ),
        "ChatGPT" to listOf(
            "Open platform.openai.com and sign in (or create an account)",
            "Add billing: Settings → Billing → payment method (API usage is pay-as-you-go, separate from a Plus subscription)",
            "Open the API Keys page (platform.openai.com/api-keys)",
            "Click '+ Create new secret key', name it Toolz",
            "Copy the key NOW (starts with sk-...) — it is never shown again — and paste it here",
            "Optional: cap spending under Billing → Limits"
        ),
        "Groq" to listOf(
            "Open console.groq.com and sign in (Google or GitHub works)",
            "Open 'API Keys' in the left sidebar",
            "Click 'Create API Key', name it Toolz, Submit",
            "Copy the key (starts with gsk_...) and paste it here — free tier, no card needed",
            "Free tier has per-minute and daily limits that reset automatically; on 429 errors wait a bit or pick gpt-oss-20b"
        ),
        "Claude" to listOf(
            "Open console.anthropic.com and sign in (or create an account)",
            "Add billing: Settings → Billing → add a card (API is pay-as-you-go)",
            "Go to Settings → API Keys (console.anthropic.com/settings/keys)",
            "Click 'Create Key' and name it Toolz",
            "Copy the key (starts with sk-ant-...) and paste it here"
        ),
        "DeepSeek" to listOf(
            "Open platform.deepseek.com and sign in (or create an account)",
            "Top up a small balance — usage is pay-per-use and very cheap",
            "Open 'API Keys' in the sidebar (platform.deepseek.com/api_keys)",
            "Click 'Create API Key' and name it Toolz",
            "Copy the key (starts with sk-...) and paste it here"
        ),
        "OpenRouter" to listOf(
            "Open openrouter.ai and sign in (Google or GitHub works)",
            "Optional: add credits for paid models — models ending in :free work with zero balance (20 requests/min, 50/day; a one-time \$10 top-up raises that to 1,000/day)",
            "Open Keys (openrouter.ai/keys)",
            "Click 'Create Key' and name it Toolz",
            "Copy the key (starts with sk-or-...) and paste it here"
        ),
        "OpenCode Zen" to listOf(
            "Open opencode.ai/auth and sign in",
            "Add billing details / buy credits (pay-as-you-go; the cheap models cost a few cents per million tokens)",
            "Copy your API key from the dashboard and paste it here",
            "Start with glm-5.3-flash or deepseek-v4.1-flash. FREE-badged models are limited-time promos and OpenCode says some only work inside OpenCode clients — if one returns an auth error, switch to a paid model",
            "Track usage in the same dashboard"
        ),
        "OpenCode Go" to listOf(
            "Open opencode.ai/auth and sign in",
            "Subscribe to OpenCode Go (\$10/month) or Go Plus (\$40/month) — single-member workspace only",
            "Copy your Go API key from the dashboard and paste it here",
            "Pick a Go model (e.g. glm-5.3-flash) and chat. DeepSeek models need \"Global\" enabled under Settings → Privacy → Regions",
            "Watch the 5-hour / weekly / monthly usage meters in the console; free models keep working after you hit the limit"
        )
    )

    val detailedInfo: Map<String, String>
        get() = bundledDetailedInfo + remoteDescriptions()

    private fun remoteDescriptions(): Map<String, String> =
        remote?.providers
            ?.filter { it.displayName.isNotBlank() && it.description.isNotBlank() }
            ?.associate { it.displayName to it.description }
            ?: emptyMap()

    private val bundledDetailedInfo: Map<String, String> = mapOf(
        "Gemini" to "Google's fast multimodal models with a 1M-token context. Gemini 4 Hydrogen, Gemini 3.8 Flash, Flash-Lite and Gemma 4 have a free tier (no card); Gemini 4 Neon and Carbon are the paid flagships.",
        "ChatGPT" to "OpenAI's GPT-6 family: Luna for cheap everyday chat, Sol for balanced smarts, Astra for the hardest reasoning and coding. GPT-6.2 is the latest generation.",
        "Groq" to "Extremely low-latency inference on LPUs with a free tier. GPT-OSS 20B/120B for text, Qwen3.8-27B for images. Llama models are now enterprise-only.",
        "Claude" to "Anthropic's Claude 5.5 family: Haiku for fast, cheap chat, Sonnet for everyday work, Opus for top-tier reasoning and coding, Fable 5.2 for the hardest jobs. 1M context.",
        "DeepSeek" to "Extremely cost-efficient open-weight V4 models with top-tier coding and math. deepseek-flash is fast and cheap (and sees images); deepseek-v4-pro is stronger. Off-peak hours are half price. No free tier.",
        "OpenRouter" to "One API for almost any model. Models ending in :free cost \$0 (rate-limited: 50 requests/day, 1,000 after a one-time \$10 top-up). \"openrouter/free\" auto-picks a working free model.",
        "OpenCode Zen" to "Curated gateway by the OpenCode team (opencode.ai). Pay-as-you-go with very cheap models (GLM-5.3 Flash, DeepSeek V4.1 Flash, MiniMax M3) plus limited-time free promos. OpenAI-compatible chat models only.",
        "OpenCode Go" to "Low-cost subscription (\$10/mo Go, \$40/mo Go Plus) for strong open models: GLM-5.3/5.4, Kimi K3.1 Pro, DeepSeek V4, MiMo-V2.6, MiniMax, Hy4. OpenAI-compatible chat models only."
    )

    // ── Built-in identities (preset system prompts) ──────────────────────

    val builtInIdentities: List<AiIdentity> = listOf(
        AiIdentity(
            id = "none",
            name = "None",
            prompt = "",
            isBuiltIn = true
        ),
        AiIdentity(
            id = "short_direct",
            name = "Short and Direct",
            prompt = "Be brief and direct. Give short, clear answers without unnecessary elaboration.",
            isBuiltIn = true
        ),
        AiIdentity(
            id = "tutor",
            name = "Tutor",
            prompt = "You are a patient and encouraging tutor. Explain concepts clearly, use examples, and guide rather than just giving answers.",
            isBuiltIn = true
        ),
        AiIdentity(
            id = "creative_writer",
            name = "Creative Writer",
            prompt = "You are a creative writing assistant. Help with storytelling, characters, world-building, and prose in an imaginative, engaging style.",
            isBuiltIn = true
        ),
    )

    val disclaimerText: String
        get() = remote?.disclaimerText?.takeIf { it.isNotBlank() } ?: bundledDisclaimerText

    val apiKeySuggestion: String
        get() = remote?.apiKeySuggestion?.takeIf { it.isNotBlank() } ?: bundledApiKeySuggestion

    private const val bundledDisclaimerText =
        "Higher-tier models are smarter but consume more tokens. Flash, Hydrogen, Haiku, Luna, and Mini models are usually best for everyday mobile use."

    private const val bundledApiKeySuggestion =
        "Using your own API key gives you the best availability and the most predictable experience."
}