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

package com.frerox.toolz.data.settings

import android.media.RingtoneManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import com.frerox.toolz.data.dashboard.DashboardDensity
import com.frerox.toolz.data.developer.DevToolId
import com.frerox.toolz.data.skin.FontCatalog
import com.frerox.toolz.data.skin.IconCatalog
import com.frerox.toolz.ui.liquidglass.LiquidGlassDefaults
import com.frerox.toolz.util.haptics.HapticMapping
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything the PurgeShot popup needs to paint the *real* user theme on its
 * very first frame. Reading these as one DataStore snapshot avoids the
 * "default Material colors flash for a frame" problem that happens when each
 * flow is collected separately with its own initial value.
 */
data class PurgeShotThemeSnapshot(
    val themeMode: String = "SYSTEM",
    val dynamicColor: Boolean = true,
    val customPrimary: Int? = null,
    val customSecondary: Int? = null,
    val backgroundGradientEnabled: Boolean = true,
    val performanceMode: Boolean = false,
    val hapticEnabled: Boolean = true,
    val hapticIntensity: Float = 0.5f,
    val showTopAppBarDescriptions: Boolean = false,
    val liquidGlassModeEnabled: Boolean = false,
    val adaptiveTextFonts: Boolean = true,
    // Skin fields: without these the popup fell back to the static brand
    // palette whenever a skin relied on its icon preset's tuned accents
    // (dynamic off, no explicit custom pick) instead of matching MainActivity.
    val iconPresetId: String = IconCatalog.DEFAULT_ID,
    val iconAdaptTheme: Boolean = true,
    // Liquid-glass slider values, clamped to the same ranges as the
    // individual flows below so the popup's glass matches the app's.
    val liquidGlassBlurRadiusDp: Float = LiquidGlassDefaults.BLUR_DP,
    val liquidGlassTintAlpha: Float = LiquidGlassDefaults.TINT_ALPHA,
    val liquidGlassRefractionDp: Float = LiquidGlassDefaults.REFRACTION_DP,
    val fontId: String = FontCatalog.DEFAULT_ID,
)

data class DeviceExportQuota(
    val used: Int = 0,
    val limit: Int = LIMIT,
    val windowStartMs: Long = 0L,
    val windowMs: Long = WINDOW_MS,
) {
    val remaining: Int get() = (limit - used).coerceAtLeast(0)
    val percentUsed: Int get() = if (limit <= 0) 0 else ((used * 100f) / limit).toInt().coerceIn(0, 100)
    val isExhausted: Boolean get() = used >= limit

    fun resetsInMs(nowMs: Long = System.currentTimeMillis()): Long {
        if (windowStartMs <= 0L || used <= 0) return 0L
        return (windowStartMs + windowMs - nowMs).coerceAtLeast(0L)
    }

    companion object {
        const val LIMIT = 20
        const val WINDOW_MS = 24L * 60 * 60 * 1000
    }
}

@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private val STEP_GOAL = intPreferencesKey("step_goal")
    private val RINGTONE_URI = stringPreferencesKey("timer_ringtone_uri")
    private val THEME_MODE = stringPreferencesKey("theme_mode") // "SYSTEM", "LIGHT", "DARK"
    private val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
    private val CUSTOM_PRIMARY_COLOR = intPreferencesKey("custom_primary_color")
    private val CUSTOM_SECONDARY_COLOR = intPreferencesKey("custom_secondary_color")
    private val BACKGROUND_GRADIENT_ENABLED = booleanPreferencesKey("background_gradient_enabled")
    // App Skin — icon + skin appearance (additive, never rename existing theme keys)
    private val APP_ICON_PRESET_ID = stringPreferencesKey("app_icon_preset_id")
    private val APP_ICON_SHAPE = stringPreferencesKey("app_icon_shape") // OCTAGON | CIRCLE (legacy HEXAGON/PILL map in)
    private val APP_ICON_ADAPT_THEME = booleanPreferencesKey("app_icon_adapt_theme")
    private val APP_ICON_FOLLOW_DYNAMIC = booleanPreferencesKey("app_icon_follow_dynamic")
    private val APP_ICON_BG_OVERRIDE = intPreferencesKey("app_icon_bg_override")
    private val APP_ICON_FG_OVERRIDE = intPreferencesKey("app_icon_fg_override")
    private val APP_ICON_STROKE_OVERRIDE = intPreferencesKey("app_icon_stroke_override")
    // Custom photo icon: absolute path of the cropped 512px PNG in app files.
    // Empty/missing file falls back to the nearest built-in preset everywhere.
    private val APP_ICON_CUSTOM_PATH = stringPreferencesKey("app_icon_custom_path")
    private val APP_ICON_GRADIENT_ENABLED = booleanPreferencesKey("app_icon_gradient_enabled")
    private val ACTIVE_SKIN_ID = stringPreferencesKey("active_skin_id")
    private val RECENT_SKIN_IDS = stringPreferencesKey("recent_skin_ids") // CSV, most-recent-first, max 3
    private val SKINS_CACHE_JSON = stringPreferencesKey("skins_cache_json")
    private val SKINS_LAST_SYNC = longPreferencesKey("skins_last_sync")
    private val SKINS_FEED_VERSION = intPreferencesKey("skins_feed_version")
    private val MY_SKIN_SUBMISSIONS = stringPreferencesKey("my_skin_submissions")
    private val APP_FONT_ID = stringPreferencesKey("app_font_id")
    private val CUSTOM_FONTS_JSON = stringPreferencesKey("custom_fonts_json")
    private val SHUTTER_SOUND_ENABLED = booleanPreferencesKey("shutter_sound_enabled")
    private val SHUTTER_SOUND_URI = stringPreferencesKey("shutter_sound_uri")
    private val WORLD_CLOCK_ZONES = stringSetPreferencesKey("world_clock_zones")
    
    // Caffeinate
    private val CAFFEINATE_AUTO_ALL_APPS = booleanPreferencesKey("caffeinate_auto_all_apps") // legacy: read-only
    private val CAFFEINATE_AUTO_SUMMARY_NOTIFICATION = booleanPreferencesKey("caffeinate_auto_summary_notification") // legacy: read-only for migration
    private val ACCESSIBILITY_BRIDGE_WAS_ACTIVE = booleanPreferencesKey("accessibility_bridge_was_active")
    private val CAFFEINATE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("caffeinate_notifications_enabled")
    private val CAFFEINATE_REMINDER_ENABLED = booleanPreferencesKey("caffeinate_reminder_enabled")
    private val CAFFEINATE_REMINDER_MINS = intPreferencesKey("caffeinate_reminder_mins")
    private val CAFFEINATE_AUTOSTOP_ENABLED = booleanPreferencesKey("caffeinate_autostop_enabled")
    private val CAFFEINATE_AUTOSTOP_MINS = intPreferencesKey("caffeinate_autostop_mins")
    private val CAFFEINATE_EVERYTHING = booleanPreferencesKey("caffeinate_everything")
    private val CAFFEINATE_AUTO_PKGS = stringSetPreferencesKey("caffeinate_auto_pkgs")
    private val CAFFEINATE_START_TIME = longPreferencesKey("caffeinate_start_time")
    private val CAFFEINATE_MODE = stringPreferencesKey("caffeinate_mode") // OFF | INFINITE | AUTO
    private val CAFFEINATE_SAVED_TIMEOUT = intPreferencesKey("caffeinate_saved_timeout")

    // PurgeShot — screenshot auto-deletion
    private val PURGESHOT_ENABLED = booleanPreferencesKey("purgeshot_enabled")

    // Privileged Access (Shizuku, Sui & Root) per-tool toggles
    private val PRIV_MASTER_ENABLED = booleanPreferencesKey("priv_master_enabled")
    private val PRIV_CLIPBOARD_ENABLED = booleanPreferencesKey("priv_clipboard_enabled")
    private val PRIV_PURGESHOT_ENABLED = booleanPreferencesKey("priv_purgeshot_enabled")
    private val PRIV_CLEANER_ENABLED = booleanPreferencesKey("priv_cleaner_enabled")
    private val PRIV_NOTIFICATIONS_ENABLED = booleanPreferencesKey("priv_notifications_enabled")
    private val PRIV_NETWORK_ENABLED = booleanPreferencesKey("priv_network_enabled")
    private val PRIV_WEB_TO_APP_ENABLED = booleanPreferencesKey("priv_web_to_app_enabled")
    private val PURGESHOT_SMART_AUTO = booleanPreferencesKey("purgeshot_smart_auto")
    private val PURGESHOT_AUTO_DURATION = longPreferencesKey("purgeshot_auto_duration")
    private val PURGESHOT_CUSTOM_PRESETS = stringPreferencesKey("purgeshot_custom_presets")
    private val PURGESHOT_LAST_SCREENSHOT_URI = stringPreferencesKey("purgeshot_last_screenshot_uri")
    private val PURGESHOT_NOTIFICATIONS_ENABLED = booleanPreferencesKey("purgeshot_notifications_enabled")
    // Strict mode keeps the prompt on screen until the user makes an explicit
    // choice. It blocks back/outside taps and re-surfaces the prompt if the
    // activity is left without a decision. Enabled by default.
    private val PURGESHOT_STRICT_MODE = booleanPreferencesKey("purgeshot_strict_mode")
    // Screenshots currently waiting for the user's decision. Persisted so the
    // prompt is never lost when the process dies between detection and the
    // popup appearing, or when background-activity launch is blocked.
    private val PURGESHOT_PENDING_PROMPTS = stringPreferencesKey("purgeshot_pending_prompts")
    // Screenshots the user already resolved (kept/dismissed). Bounded, replaces
    // the old single-URI "last screenshot" dedupe that silently swallowed
    // prompts after a failed launch.
    private val PURGESHOT_RESOLVED_URIS = stringSetPreferencesKey("purgeshot_resolved_uris")
    
    // Timer & Stopwatch Settings
    private val TIMER_KEEP_SCREEN_ON = booleanPreferencesKey("timer_keep_screen_on")
    private val STOPWATCH_KEEP_SCREEN_ON = booleanPreferencesKey("stopwatch_keep_screen_on")
    // Stopwatch survival (S-P0-01): monotonic base + accumulated + running + capped laps.
    // elapsedRealtime() based — never wall-clock. Laps JSON capped to 200 entries.
    private val STOPWATCH_BASE_ELAPSED = longPreferencesKey("stopwatch_base_elapsed")
    private val STOPWATCH_ACCUMULATED = longPreferencesKey("stopwatch_accumulated")
    private val STOPWATCH_RUNNING = booleanPreferencesKey("stopwatch_running")
    private val STOPWATCH_LAPS_JSON = stringPreferencesKey("stopwatch_laps_json")
    private val STOPWATCH_SHOW_MS = booleanPreferencesKey("stopwatch_show_ms")
    private val TIMER_SHOW_MS = booleanPreferencesKey("timer_show_ms")
    private val TIMER_SHOW_STATUS_PILL = booleanPreferencesKey("timer_show_status_pill")
    private val POMODORO_SHOW_STATUS_PILL = booleanPreferencesKey("pomodoro_show_status_pill")
    private val STOPWATCH_SHOW_STATUS_PILL = booleanPreferencesKey("stopwatch_show_status_pill")
    private val TIMER_GRADUAL_VOLUME = booleanPreferencesKey("timer_gradual_volume")
    private val POMODORO_GRADUAL_VOLUME = booleanPreferencesKey("pomodoro_gradual_volume")
    
    // Dashboard View
    private val DASHBOARD_VIEW = stringPreferencesKey("dashboard_view") // "DEFAULT", "LIST"
    private val PINNED_TOOLS = stringSetPreferencesKey("pinned_tools")
    private val RECENT_TOOLS = stringSetPreferencesKey("recent_tools") // Stored as "timestamp:route"
    private val SHOW_RECENT_TOOLS = booleanPreferencesKey("show_recent_tools")
    private val RECENT_TOOLS_ROWS = intPreferencesKey("recent_tools_rows")
    private val SHOW_QUICK_NOTES = booleanPreferencesKey("show_quick_notes")
    private val SHOW_DASHBOARD_STATS = booleanPreferencesKey("show_dashboard_stats")

    // Notifications
    private val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    private val NOTIFICATION_VAULT_ENABLED = booleanPreferencesKey("notification_vault_enabled")
    private val BACKGROUND_NOTIFICATIONS_ENABLED = booleanPreferencesKey("background_notifications_enabled")
    private val WHISPER_NOTIFICATIONS_ENABLED = booleanPreferencesKey("whisper_notifications_enabled")
    private val OFFLINE_POPUP_ENABLED = booleanPreferencesKey("offline_popup_enabled")
    private val STEP_NOTIFICATIONS = booleanPreferencesKey("step_notifications")
    private val TIMER_NOTIFICATIONS = booleanPreferencesKey("timer_notifications")
    private val VOICE_RECORD_NOTIFICATIONS = booleanPreferencesKey("voice_record_notifications")
    private val MUSIC_NOTIFICATIONS = booleanPreferencesKey("music_notifications")
    private val FILE_CONVERSION_NOTIFICATIONS = booleanPreferencesKey("file_conversion_notifications")
    private val APP_UPDATE_NOTIFICATIONS = booleanPreferencesKey("app_update_notifications")
    private val TASK_REMINDER_NOTIFICATIONS = booleanPreferencesKey("task_reminder_notifications")
    // D-P2-02: Todo categories persisted (were RAM-only: addCategory lost on
    // process death + never backed up). Additive keys — never rename existing.
    private val TASK_CATEGORIES = stringSetPreferencesKey("task_categories")
    private val TASK_LAST_CATEGORY = stringPreferencesKey("task_last_category")
    private val EVENT_REMINDER_NOTIFICATIONS = booleanPreferencesKey("event_reminder_notifications")
    private val FLASHLIGHT_NOTIFICATIONS = booleanPreferencesKey("flashlight_notifications")
    private val POMODORO_NOTIFICATIONS = booleanPreferencesKey("pomodoro_notifications")
    private val BACKUP_NOTIFICATIONS = booleanPreferencesKey("backup_notifications")
    private val KARAOKE_ENABLED = booleanPreferencesKey("karaoke_enabled")
    private val NOTIFICATION_RETENTION_DAYS = intPreferencesKey("notification_retention_days")

    // Pomodoro Settings
    private val POMODORO_WORK_MINUTES = intPreferencesKey("pomodoro_work_minutes")
    private val POMODORO_SHORT_BREAK_MINUTES = intPreferencesKey("pomodoro_short_break_minutes")
    private val POMODORO_LONG_BREAK_MINUTES = intPreferencesKey("pomodoro_long_break_minutes")
    private val POMODORO_AUTO_START = booleanPreferencesKey("pomodoro_auto_start")
    private val POMODORO_KEEP_SCREEN_ON = booleanPreferencesKey("pomodoro_keep_screen_on")
    private val POMODORO_SESSIONS_GOAL = intPreferencesKey("pomodoro_sessions_goal")
    private val POMODORO_SESSIONS_COMPLETED = intPreferencesKey("pomodoro_sessions_completed")
    private val POMODORO_RINGTONE_URI = stringPreferencesKey("pomodoro_ringtone_uri")
    private val POMODORO_SHOW_QUOTES = booleanPreferencesKey("pomodoro_show_quotes")
    private val POMODORO_QUOTES = stringPreferencesKey("pomodoro_quotes")
    // Pomodoro survival (elapsedRealtime, never wall-clock) — P-P0-03 mirror of Timer P0-01.
    // Single source is ToolService.pomodoroEndTimestamp.
    private val POMODORO_END_ELAPSED = longPreferencesKey("pomodoro_end_elapsed")
    private val POMODORO_RUNNING = booleanPreferencesKey("pomodoro_running")
    private val POMODORO_MODE = stringPreferencesKey("pomodoro_mode")
    private val POMODORO_REMAINING_MS = longPreferencesKey("pomodoro_remaining_ms")
    private val POMODORO_SAVE_WALL_MS = longPreferencesKey("pomodoro_save_wall_ms")

    private val CUSTOM_RINGTONE_ENABLED = booleanPreferencesKey("custom_ringtone_enabled")
    private val CUSTOM_RINGTONE_URI = stringPreferencesKey("custom_ringtone_uri")

    private val SEARCH_FIRST_TIME = booleanPreferencesKey("search_first_time")
    private val SEARCH_ADBLOCK_ENABLED = booleanPreferencesKey("search_adblock_enabled")
    private val SEARCH_ADBLOCK_BLOCKLISTS = stringSetPreferencesKey("search_adblock_blocklists")
    private val SEARCH_ADBLOCK_ALLOWLISTS = stringSetPreferencesKey("search_adblock_allowlists")
    private val SEARCH_ADBLOCK_SCRIPT_ENABLED = booleanPreferencesKey("search_adblock_script_enabled")
    private val SEARCH_NEXTDNS_ID = stringPreferencesKey("search_nextdns_id")
    private val SEARCH_NEXTDNS_DNS_URL = stringPreferencesKey("search_nextdns_dns_url")
    private val SEARCH_ENABLED_IMPORTED_LISTS = stringSetPreferencesKey("search_enabled_imported_lists")
    private val SEARCH_ADBLOCK_IMPORTED_COUNT = intPreferencesKey("search_adblock_imported_count")
    private val SEARCH_FLOATING_TOOLBAR_VISIBLE = booleanPreferencesKey("search_floating_toolbar_visible")
    private val SEARCH_DNS_PROVIDER = stringPreferencesKey("search_dns_provider") // "DEFAULT", "ADGUARD", "CLOUDFLARE", "GOOGLE", "CUSTOM"
    private val SEARCH_CUSTOM_DNS = stringPreferencesKey("search_custom_dns")
    private val SEARCH_CUSTOM_DNS_SECONDARY = stringPreferencesKey("search_custom_dns_secondary")
    private val SEARCH_RECENT_DNS = stringSetPreferencesKey("search_recent_dns")
    private val SEARCH_ENGINE = stringPreferencesKey("search_engine") // "GOOGLE", "BING", "DUCKDUCKGO"
    private val SEARCH_SAFE_SEARCH = booleanPreferencesKey("search_safe_search")
    // Appearance customization revamp
    private val SEARCH_RESULTS_DENSITY = stringPreferencesKey("search_results_density") // COMPACT/COMFY
    private val SEARCH_CARD_RADIUS = intPreferencesKey("search_card_radius")
    private val SEARCH_ACCENT_PER_ENGINE = booleanPreferencesKey("search_accent_per_engine")
    private val SEARCH_REGION = stringPreferencesKey("search_region")
    private val SEARCH_CUSTOM_ENGINE_URL = stringPreferencesKey("search_custom_engine_url")
    private val SEARCH_INCOGNITO_ENABLED = booleanPreferencesKey("search_incognito_enabled")
    private val SEARCH_SHOW_GREETING_CARD = booleanPreferencesKey("search_show_greeting_card")

    val searchFirstTime: Flow<Boolean> = dataStore.data.map { it[SEARCH_FIRST_TIME] ?: true }
    val searchAdBlockEnabled: Flow<Boolean> = dataStore.data.map { it[SEARCH_ADBLOCK_ENABLED] ?: true }
    val searchAdBlockScriptEnabled: Flow<Boolean> = dataStore.data.map { it[SEARCH_ADBLOCK_SCRIPT_ENABLED] ?: false }
    val searchAdBlockBlocklists: Flow<Set<String>> = dataStore.data.map { it[SEARCH_ADBLOCK_BLOCKLISTS] ?: emptySet() }
    val searchAdBlockAllowlists: Flow<Set<String>> = dataStore.data.map { it[SEARCH_ADBLOCK_ALLOWLISTS] ?: emptySet() }
    val searchNextDnsId: Flow<String> = dataStore.data.map { it[SEARCH_NEXTDNS_ID] ?: "" }
    // NextDNS DoH hostname override captured from the setup webview flow. Persisted so
    // DohClientFactory rebuilds the resolver with the hostname the user actually configured.
    // The health check intentionally does NOT depend on this — it probes the profile's own
    // DoH endpoint directly, so "Linked" reflects the saved profile rather than whichever
    // system resolver the device happens to be using at check time.
    val searchNextDnsDnsUrl: Flow<String> = dataStore.data.map { it[SEARCH_NEXTDNS_DNS_URL] ?: "" }
    val searchEnabledImportedLists: Flow<Set<String>> = dataStore.data.map { it[SEARCH_ENABLED_IMPORTED_LISTS] ?: emptySet() }
    val searchAdBlockImportedCount: Flow<Int> = dataStore.data.map { it[SEARCH_ADBLOCK_IMPORTED_COUNT] ?: 0 }
    val searchFloatingToolbarVisible: Flow<Boolean> = dataStore.data.map { it[SEARCH_FLOATING_TOOLBAR_VISIBLE] ?: true }
    val searchDnsProvider: Flow<String> = dataStore.data.map { it[SEARCH_DNS_PROVIDER] ?: "ADGUARD" }
    val searchCustomDns: Flow<String> = dataStore.data.map { it[SEARCH_CUSTOM_DNS] ?: "" }
    val searchCustomDnsSecondary: Flow<String> = dataStore.data.map { it[SEARCH_CUSTOM_DNS_SECONDARY] ?: "" }
    val searchRecentDns: Flow<Set<String>> = dataStore.data.map { it[SEARCH_RECENT_DNS] ?: emptySet() }
    val searchEngine: Flow<String> = dataStore.data.map { prefs ->
        val raw = prefs[SEARCH_ENGINE] ?: "META"
        com.frerox.toolz.data.search.engine.EngineId.fromString(raw).name
    }
    val searchSafeSearch: Flow<Boolean> = dataStore.data.map { it[SEARCH_SAFE_SEARCH] ?: false }
    val searchResultsDensity: Flow<String> = dataStore.data.map { it[SEARCH_RESULTS_DENSITY] ?: "COMFY" }
    val searchCardRadius: Flow<Int> = dataStore.data.map { it[SEARCH_CARD_RADIUS] ?: 16 }
    val searchAccentPerEngine: Flow<Boolean> = dataStore.data.map { it[SEARCH_ACCENT_PER_ENGINE] ?: true }
    val searchRegion: Flow<String> = dataStore.data.map { it[SEARCH_REGION] ?: "wt-wt" } // default: no region
    val searchCustomEngineUrl: Flow<String> = dataStore.data.map { it[SEARCH_CUSTOM_ENGINE_URL] ?: "" }
    val searchIncognitoEnabled: Flow<Boolean> = dataStore.data.map { it[SEARCH_INCOGNITO_ENABLED] ?: false }
    val searchShowGreetingCard: Flow<Boolean> = dataStore.data.map { it[SEARCH_SHOW_GREETING_CARD] ?: true }

    companion object {
        val SEARCH_AUTOFILL_ENABLED = booleanPreferencesKey("search_autofill_enabled")
        val LAST_BIOMETRIC_VERIFICATION_TIME = longPreferencesKey("last_biometric_verification_time")

        const val CONTROL_BAR_MAX_ITEMS = 6
        val DEFAULT_CONTROL_BAR_IDS: List<String> = listOf(
            "EDIT",
            "ACTIONS",
            "TOOL_SHORTCUTS",
            "OFFLINE",
            "PERFORMANCE",
            "SETTINGS",
        )
        val ALL_CONTROL_BAR_IDS: Set<String> = setOf(
            "OFFLINE",
            "PERFORMANCE",
            "ACTIONS",
            "NEWS",
            "EDIT",
            "UPDATER",
            "BACKUP_RESTORE",
            "TOOL_SHORTCUTS",
            "DEVELOPER",
            "SETTINGS",
        )

        fun sanitizeControlBarItems(csv: String?): List<String> {
            if (csv.isNullOrBlank()) return DEFAULT_CONTROL_BAR_IDS
            return sanitizeControlBarItemsList(csv.split(","))
        }

        fun sanitizeControlBarItemsList(ids: List<String>): List<String> {
            val result = ids
                .map { it.trim().uppercase() }
                .filter { it in ALL_CONTROL_BAR_IDS }
                .distinct()
                .take(CONTROL_BAR_MAX_ITEMS)
            return result.ifEmpty { DEFAULT_CONTROL_BAR_IDS }
        }

        /** Cap for persisted/in-memory stopwatch laps (S-P1-02): block beyond this. */
        const val STOPWATCH_MAX_LAPS = 200

        /** Bounded persistence for the screenshot ingestion dedupe set. */
        private const val SCREENSHOT_DEDUPE_LIMIT = 512

        val DEFAULT_POMODORO_QUOTES = """
            "And the universe said I love you because you are love." (The End Poem, Minecraft)
            "It is possible to commit no mistakes and still lose. That is not weakness, that is life." (Captain Picard, Star Trek)
            "All we have to decide is what to do with the time that is given us." (Gandalf, The Lord of the Rings)
            "It gets easier. Every day it gets a little easier. But you gotta do it every day — that’s the hard part. But it does get easier." (The Jogging Baboon, BoJack Horseman)
            "What is better — to be born good, or to overcome your evil nature through great effort?" (Paarthurnax, Skyrim)
            "In the midst of winter, I found there was, within me, an invincible summer." (Albert Camus)
            "You have power over your mind — not outside events. Realize this, and you will find strength." (Marcus Aurelius, Meditations)
            "The first principle is that you must not fool yourself, and you are the easiest person to fool." (Richard Feynman)
            "Somewhere, something incredible is waiting to be known." (Carl Sagan)
            "Tell me, what is it you plan to do with your one wild and precious life?" (Mary Oliver)
            "We are all in the gutter, but some of us are looking at the stars." (Oscar Wilde)
            "I have loved the stars too fondly to be fearful of the night." (Sarah Williams)
            "A man chooses, a slave obeys." (Andrew Ryan, BioShock)
            "We choose to go to the Moon in this decade and do the other things, not because they are easy, but because they are hard." (John F. Kennedy)
            "The cosmos is within us. We are made of star-stuff. We are a way for the universe to know itself." (Carl Sagan)
            "Do not pray for an easy life, pray for the strength to endure a difficult one." (Bruce Lee)
            "Even in the darkest times, hope is something you give yourself. That is the meaning of inner strength." (Iroh, Avatar: The Airbender)
            "The monsters turned out to be just regular people." (Cheryl Mason, Silent Hill 3)
            "Time you enjoy wasting is not wasted time." (Marthe Troly-Curtin)
            "You are the player. Wake up." (The End Poem, Minecraft)
            "The mystery of life isn't a problem to solve, but a reality to experience." (Frank Herbert, Dune)
            "To live is the rarest thing in the world. Most people exist, that is all." (Oscar Wilde)
            "I must not fear. Fear is the mind-killer." (Bene Gesserit Litany, Dune)
            "The world is not beautiful; therefore, it is." (Kino, Kino's Journey)
            "Don't ever think you're nothing. There's always a place for you, somewhere." (Sora, Kingdom Hearts)
        """.trimIndent()
    }

    val searchAutofillEnabled: Flow<Boolean> = dataStore.data.map { it[SEARCH_AUTOFILL_ENABLED] ?: true }
    val lastBiometricVerificationTime: Flow<Long> = dataStore.data.map { it[LAST_BIOMETRIC_VERIFICATION_TIME] ?: 0L }

    suspend fun setSearchAutofillEnabled(enabled: Boolean) {
        dataStore.edit { it[SEARCH_AUTOFILL_ENABLED] = enabled }
    }

    suspend fun setLastBiometricVerificationTime(time: Long) {
        dataStore.edit { it[LAST_BIOMETRIC_VERIFICATION_TIME] = time }
    }

    suspend fun setSearchFirstTime(isFirstTime: Boolean) {
        dataStore.edit { it[SEARCH_FIRST_TIME] = isFirstTime }
    }

    suspend fun setSearchAdBlockEnabled(enabled: Boolean) {
        dataStore.edit { it[SEARCH_ADBLOCK_ENABLED] = enabled }
    }

    suspend fun setSearchAdBlockScriptEnabled(enabled: Boolean) {
        dataStore.edit { it[SEARCH_ADBLOCK_SCRIPT_ENABLED] = enabled }
    }

    suspend fun setSearchAdBlockBlocklists(blocklists: Set<String>) {
        dataStore.edit { it[SEARCH_ADBLOCK_BLOCKLISTS] = blocklists }
    }

    suspend fun setSearchAdBlockAllowlists(allowlists: Set<String>) {
        dataStore.edit { it[SEARCH_ADBLOCK_ALLOWLISTS] = allowlists }
    }

    suspend fun setSearchNextDnsId(id: String) {
        dataStore.edit { it[SEARCH_NEXTDNS_ID] = id }
    }

    suspend fun setSearchNextDnsDnsUrl(url: String) {
        dataStore.edit { it[SEARCH_NEXTDNS_DNS_URL] = url }
    }

    suspend fun setSearchEnabledImportedLists(lists: Set<String>) {
        dataStore.edit { it[SEARCH_ENABLED_IMPORTED_LISTS] = lists }
    }

    suspend fun setSearchAdBlockImportedCount(count: Int) {
        dataStore.edit { it[SEARCH_ADBLOCK_IMPORTED_COUNT] = count }
    }

    suspend fun setSearchFloatingToolbarVisible(visible: Boolean) {
        dataStore.edit { it[SEARCH_FLOATING_TOOLBAR_VISIBLE] = visible }
    }

    suspend fun setDnsProvider(provider: String) {
        dataStore.edit { it[SEARCH_DNS_PROVIDER] = provider }
    }

    suspend fun setSearchEngine(engine: String) {
        dataStore.edit { it[SEARCH_ENGINE] = engine }
    }

    suspend fun setSearchSafeSearch(enabled: Boolean) {
        dataStore.edit { it[SEARCH_SAFE_SEARCH] = enabled }
    }

    suspend fun setSearchRegion(region: String) {
        dataStore.edit { it[SEARCH_REGION] = region }
    }

    suspend fun setSearchCustomEngineUrl(url: String) {
        dataStore.edit { it[SEARCH_CUSTOM_ENGINE_URL] = url }
    }

    suspend fun setSearchIncognitoEnabled(enabled: Boolean) {
        dataStore.edit { it[SEARCH_INCOGNITO_ENABLED] = enabled }
    }
    suspend fun setSearchShowGreetingCard(enabled: Boolean) {
        dataStore.edit { it[SEARCH_SHOW_GREETING_CARD] = enabled }
    }
    suspend fun setSearchResultsDensity(v: String){ dataStore.edit{ it[SEARCH_RESULTS_DENSITY]=v } }
    suspend fun setSearchCardRadius(v: Int){ dataStore.edit{ it[SEARCH_CARD_RADIUS]=v } }
    suspend fun setSearchAccentPerEngine(v: Boolean){ dataStore.edit{ it[SEARCH_ACCENT_PER_ENGINE]=v } }

    suspend fun setCustomDns(dns: String) {
        dataStore.edit { it[SEARCH_CUSTOM_DNS] = dns }
        if (dns.isNotBlank()) {
            dataStore.edit { pref ->
                val current = pref[SEARCH_RECENT_DNS] ?: emptySet()
                val updated = (current + dns).toList()
                pref[SEARCH_RECENT_DNS] = if (updated.size > 5) updated.takeLast(5).toSet() else updated.toSet()
            }
        }
    }
    
    suspend fun setCustomDnsSecondary(dns: String) {
        dataStore.edit { it[SEARCH_CUSTOM_DNS_SECONDARY] = dns }
    }
    
    suspend fun removeRecentDns(dns: String) {
        dataStore.edit { pref ->
            val current = pref[SEARCH_RECENT_DNS] ?: emptySet()
            pref[SEARCH_RECENT_DNS] = current - dns
        }
    }
    private val HIDDEN_NOTIFICATION_APPS = stringSetPreferencesKey("hidden_notification_apps")
    private val CUSTOM_NOTIFICATION_CATEGORIES = stringSetPreferencesKey("custom_notification_categories")
    private val APP_CATEGORY_MAPPINGS = stringSetPreferencesKey("app_category_mappings") // List of "package:category"
    private val APP_NAME_MAPPINGS = stringSetPreferencesKey("app_name_mappings") // List of "package:customName"
    
    // Widget Design
    private val WIDGET_BACKGROUND_COLOR = intPreferencesKey("widget_background_color")
    private val WIDGET_ACCENT_COLOR = intPreferencesKey("widget_accent_color")
    private val WIDGET_OPACITY = floatPreferencesKey("widget_opacity")
    // Widget revolution — additive keys, never rename existing.
    private val WIDGET_FOLLOW_DYNAMIC = booleanPreferencesKey("widget_follow_dynamic")
    private val WIDGET_SHOW_ART = booleanPreferencesKey("widget_show_art")
    private val WIDGET_SHOW_QUEUE = booleanPreferencesKey("widget_show_queue")
    private val WIDGET_SCREEN_GOAL_MINS = intPreferencesKey("widget_screen_goal_mins")
    private val WIDGET_TOOLBAR_SLOTS = stringSetPreferencesKey("widget_toolbar_slots")
    private val WIDGET_TAP_ACTION = stringPreferencesKey("widget_tap_action") // "OPEN_APP" | "CURRENT_TOOL"
    private val WIDGET_HAPTICS = booleanPreferencesKey("widget_haptics")
    private val APP_WIDGETS_ENABLED = booleanPreferencesKey("app_widgets_enabled")

    // New Settings
    private val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")
    private val HAPTIC_INTENSITY = floatPreferencesKey("haptic_intensity")
    private val SHOW_QIBLA = booleanPreferencesKey("show_qibla")

    // Music Player Settings
    private val MUSIC_AUDIO_FOCUS = booleanPreferencesKey("music_audio_focus")
    private val MUSIC_AUDIO_FOCUS_DUCKING = booleanPreferencesKey("music_audio_focus_ducking")
    private val MUSIC_SHAKE_TO_SKIP = booleanPreferencesKey("music_shake_to_skip")
    private val MUSIC_SHAKE_SENSITIVITY = floatPreferencesKey("music_shake_sensitivity")
    private val MUSIC_PLAYBACK_SPEED = floatPreferencesKey("music_playback_speed")
    private val MUSIC_EQUALIZER_PRESET = stringPreferencesKey("music_equalizer_preset")
    private val SHOW_MUSIC_VISUALIZER = booleanPreferencesKey("show_music_visualizer")
    private val MUSIC_ART_SHAPE = stringPreferencesKey("music_art_shape") // "CIRCLE", "SQUARE"
    private val MUSIC_ROTATION_ENABLED = booleanPreferencesKey("music_rotation_enabled")
    private val MUSIC_PIP_ENABLED = booleanPreferencesKey("music_pip_enabled")
    private val MUSIC_AI_ENABLED = booleanPreferencesKey("music_ai_enabled")
    private val MUSIC_KEEP_SCREEN_ON_LYRICS = booleanPreferencesKey("music_keep_screen_on_lyrics")
    private val MUSIC_LYRICS_LAYOUT = stringPreferencesKey("music_lyrics_layout") // "LEFT", "CENTER", "RIGHT"
    private val MUSIC_LYRICS_SEEK_ENABLED = booleanPreferencesKey("music_lyrics_seek_enabled")
    private val MUSIC_LYRICS_FONT = stringPreferencesKey("music_lyrics_font") // "SANS_SERIF", "SERIF", "MONOSPACE", "CURSIVE", "DISPLAY", "HANDWRITING"
    private val MUSIC_LYRICS_ALWAYS_SYNC = booleanPreferencesKey("music_lyrics_always_sync")
    private val MUSIC_LYRICS_WORD_SYNC_ENABLED = booleanPreferencesKey("music_lyrics_word_sync_enabled")
    private val KARAOKE_WORD_SYNC_ENABLED = booleanPreferencesKey("karaoke_word_sync_enabled")
    private val KARAOKE_SING_CONFIDENTLY_ENABLED = booleanPreferencesKey("karaoke_sing_confidently_enabled")
    private val KARAOKE_SING_CONFIDENTLY_MODE = stringPreferencesKey("karaoke_sing_confidently_mode")
    private val KARAOKE_SPEECH_CORRECTION_ENABLED = booleanPreferencesKey("karaoke_speech_correction_enabled")
    private val KARAOKE_QUICK_SING_ENABLED = booleanPreferencesKey("karaoke_quick_sing_enabled")
    private val KARAOKE_AUTO_RECORD_ENABLED = booleanPreferencesKey("karaoke_auto_record_enabled")
    private val MUSIC_VISUALIZER_SENSITIVITY = floatPreferencesKey("music_visualizer_sensitivity")
    private val MUSIC_VISUALIZER_AUTO_SENSITIVITY = booleanPreferencesKey("music_visualizer_auto_sensitivity")
    private val MUSIC_CUSTOM_EQUALIZER = stringPreferencesKey("music_custom_equalizer") // JSON or list of gains
    private val MUSIC_SLEEP_TIMER_LAST_CUSTOM_MINUTES = intPreferencesKey("music_sleep_timer_last_custom_minutes")
    private val MUSIC_LAST_PLAYED_URI = stringPreferencesKey("music_last_played_uri")
    private val MUSIC_LAST_PLAYED_POSITION = longPreferencesKey("music_last_played_position")
    private val MUSIC_LAST_PLAYED_QUEUE = stringPreferencesKey("music_last_played_queue") // JSON array of URIs
    // E2 playback persistence v2: current-track triple + repeat/shuffle/sleep.
    private val MUSIC_LAST_PLAYED_STABLE_ID = stringPreferencesKey("music_last_played_stable_id")
    private val MUSIC_LAST_PLAYED_SOURCE_URL = stringPreferencesKey("music_last_played_source_url")
    private val MUSIC_REPEAT_MODE = intPreferencesKey("music_repeat_mode") // ExoPlayer REPEAT_MODE_*
    private val MUSIC_SHUFFLE_MODE_ENABLED = booleanPreferencesKey("music_shuffle_mode_enabled")
    private val MUSIC_SLEEP_DEADLINE_EPOCH_MS = longPreferencesKey("music_sleep_deadline_epoch_ms") // 0 = none

    // Performance Mode
    private val PERFORMANCE_MODE = booleanPreferencesKey("performance_mode")
    private val SHOW_TOP_APP_BAR_DESCRIPTIONS = booleanPreferencesKey("show_top_app_bar_descriptions")

    // Adaptive text fonts — ON (default) respects system font scale; OFF forces 1.0
    private val ADAPTIVE_TEXT_FONTS = booleanPreferencesKey("adaptive_text_fonts")

    // Step Counter Toggle
    private val STEP_COUNTER_ENABLED = booleanPreferencesKey("step_counter_enabled")
    private val HEALTH_CONNECT_SYNC_ENABLED = booleanPreferencesKey("health_connect_sync_enabled")
    private val HEALTH_CONNECT_LAST_SYNCED_DAY = stringPreferencesKey("health_connect_last_synced_day")
    private val STEP_HISTORY_RETENTION = stringPreferencesKey("step_history_retention")
    private val AI_FITNESS_AGENT_ENABLED = booleanPreferencesKey("ai_fitness_agent_enabled")
    private val AI_FITNESS_AGENT_PROVIDER = stringPreferencesKey("ai_fitness_agent_provider")
    private val AI_FITNESS_AGENT_MODEL = stringPreferencesKey("ai_fitness_agent_model")
    private val AI_FITNESS_AGENT_TONE = stringPreferencesKey("ai_fitness_agent_tone")
    private val AI_FITNESS_AGENT_MOOD = stringPreferencesKey("ai_fitness_agent_mood")
    private val AI_FITNESS_AGENT_STYLE = stringPreferencesKey("ai_fitness_agent_style")
    private val STEP_LENGTH_CM = intPreferencesKey("step_length_cm")
    private val CALORIES_PER_1000_STEPS = intPreferencesKey("calories_per_1000_steps")
    private val MEASUREMENT_SYSTEM = stringPreferencesKey("measurement_system")
    private val STEP_USE_GPS = booleanPreferencesKey("step_use_gps")
    private val STEP_BATTERY_SAVE = booleanPreferencesKey("step_battery_save")
    private val STEP_SENSITIVITY = intPreferencesKey("step_sensitivity")
    private val STEP_ENGINE_MODE = stringPreferencesKey("step_engine_mode")
    private val LAST_OS_STEP_COUNT = longPreferencesKey("last_os_step_count")
    private val STEP_SESSION_BASE = longPreferencesKey("step_session_base")
    private val STEP_SESSION_FORWARDED = longPreferencesKey("step_session_forwarded")
    private val STEP_SESSION_DATE = stringPreferencesKey("step_session_date")

    // Universal Pill
    private val SHOW_TOOLZ_PILL = booleanPreferencesKey("show_toolz_pill")
    private val FILL_THE_PILL_ENABLED = booleanPreferencesKey("fill_the_pill_enabled")
    private val PILL_TODO_ENABLED = booleanPreferencesKey("pill_todo_enabled")
    private val PILL_FOCUS_ENABLED = booleanPreferencesKey("pill_focus_enabled")
    private val PILL_MUSIC_ENABLED = booleanPreferencesKey("pill_music_enabled")
    private val PILL_TIMER_ENABLED = booleanPreferencesKey("pill_timer_enabled")
    private val PILL_STOPWATCH_ENABLED = booleanPreferencesKey("pill_stopwatch_enabled")
    private val PILL_POMODORO_ENABLED = booleanPreferencesKey("pill_pomodoro_enabled")
    private val PILL_STEPS_ENABLED = booleanPreferencesKey("pill_steps_enabled")
    private val PILL_RECORDER_ENABLED = booleanPreferencesKey("pill_recorder_enabled")
    private val PILL_CAFFEINATE_ENABLED = booleanPreferencesKey("pill_caffeinate_enabled")
    private val PILL_FLASHLIGHT_ENABLED = booleanPreferencesKey("pill_flashlight_enabled")
    private val PILL_CATALOG_DOWNLOAD_ENABLED = booleanPreferencesKey("pill_catalog_download_enabled")
    private val PILL_LIQUID_GLASS_ENABLED = booleanPreferencesKey("pill_liquid_glass_enabled")
    private val PILL_COLLAPSED = booleanPreferencesKey("pill_collapsed")
    private val PILL_BATTERY_ENABLED = booleanPreferencesKey("pill_battery_enabled")
    private val PILL_ACTIONS_ENABLED = booleanPreferencesKey("pill_actions_enabled")

    // Dashboard Homes, Grid & Featured Engine
    private val DASHBOARD_GRID_COLUMNS = intPreferencesKey("dashboard_grid_columns")
    private val DASHBOARD_ICON_STYLE = stringPreferencesKey("dashboard_icon_style") // "CARD", "APP_ICON", "COMPACT"
    private val DASHBOARD_DENSITY = stringPreferencesKey("dashboard_density")
    private val DASHBOARD_SHOW_TOOL_LABELS = booleanPreferencesKey("dashboard_show_tool_labels")
    private val DASHBOARD_STATUS_VISIBLE = booleanPreferencesKey("dashboard_status_visible")
    private val DASHBOARD_CONTROL_BAR_ITEMS = stringPreferencesKey("dashboard_control_bar_items")
    private val DEVICE_SPECS_AUTO_CACHE = booleanPreferencesKey("device_specs_auto_cache")
    private val DEVICE_SPECS_CONTRIBUTED_COUNT = intPreferencesKey("device_specs_contributed_count")
    private val DEVICE_SPECS_EXPORT_COUNT = intPreferencesKey("device_specs_export_count")
    private val DEVICE_SPECS_EXPORT_WINDOW_START_MS = longPreferencesKey("device_specs_export_window_start_ms")
    private val PILL_PAGE_ORDER = stringPreferencesKey("pill_page_order")
    private val FEATURED_ENGINE_ENABLED = booleanPreferencesKey("featured_engine_enabled")
    private val FEATURED_SHOW_REASONS = booleanPreferencesKey("featured_show_reasons")
    private val FEATURED_EXPLORATION_RATE = floatPreferencesKey("featured_exploration_rate")
    private val DASHBOARD_MIGRATED_V2 = booleanPreferencesKey("dashboard_migrated_v2")
    private val BACKUP_FREQUENCY = stringPreferencesKey("backup_frequency")
    private val AUTO_BACKUP_CUSTOM_DAYS = intPreferencesKey("auto_backup_custom_days")

    // Onboarding
    private val USER_NAME = stringPreferencesKey("user_name")
    private val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    private val APP_LANGUAGE = stringPreferencesKey("app_language")
    private val CATALOG_ONBOARDING_COMPLETED = booleanPreferencesKey("catalog_onboarding_completed")
    private val WHISPER_BETA_WARNING_SHOWN = booleanPreferencesKey("whisper_beta_warning_shown")
    private val WHISPER_ONBOARDING_SHOWN = booleanPreferencesKey("whisper_onboarding_shown")
    private val WHISPER_SCREENSHOT_BYPASS = booleanPreferencesKey("whisper_screenshot_bypass")
    private val SHOW_CATALOG_BETA_CARD = booleanPreferencesKey("show_catalog_beta_card")
    private val ACTIVE_DOWNLOAD_JSON = stringPreferencesKey("active_download_json")

    private val LIVE_VPN_NOTIFICATIONS = booleanPreferencesKey("live_vpn_notifications")
    private val LIVE_DNS_NOTIFICATIONS = booleanPreferencesKey("live_dns_notifications")

    val liveVpnNotifications: Flow<Boolean> = dataStore.data.map { it[LIVE_VPN_NOTIFICATIONS] ?: true }
    val liveDnsNotifications: Flow<Boolean> = dataStore.data.map { it[LIVE_DNS_NOTIFICATIONS] ?: false }

    val caffeinateAutoAllApps: Flow<Boolean> = dataStore.data.map { it[CAFFEINATE_AUTO_ALL_APPS] ?: false }
    val caffeinateAutoSummaryNotification: Flow<Boolean> = dataStore.data.map { it[CAFFEINATE_AUTO_SUMMARY_NOTIFICATION] ?: true }
    val accessibilityBridgeWasActive: Flow<Boolean> = dataStore.data.map { it[ACCESSIBILITY_BRIDGE_WAS_ACTIVE] ?: false }

    val caffeinateNotificationsEnabled: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[CAFFEINATE_NOTIFICATIONS_ENABLED] ?: (prefs[CAFFEINATE_AUTO_SUMMARY_NOTIFICATION] ?: true)
    }
    val caffeinateReminderEnabled: Flow<Boolean> = dataStore.data.map { it[CAFFEINATE_REMINDER_ENABLED] ?: false }
    val caffeinateReminderMins: Flow<Int> = dataStore.data.map { it[CAFFEINATE_REMINDER_MINS] ?: 30 }
    val caffeinateAutoStopEnabled: Flow<Boolean> = dataStore.data.map { it[CAFFEINATE_AUTOSTOP_ENABLED] ?: false }
    val caffeinateAutoStopMins: Flow<Int> = dataStore.data.map { it[CAFFEINATE_AUTOSTOP_MINS] ?: 60 }
    val caffeinateEverything: Flow<Boolean> = dataStore.data.map { prefs ->
        prefs[CAFFEINATE_EVERYTHING] ?: (prefs[CAFFEINATE_AUTO_ALL_APPS] ?: false)
    }
    val caffeinateAutoPkgs: Flow<Set<String>> = dataStore.data.map { it[CAFFEINATE_AUTO_PKGS] ?: emptySet() }
    val caffeinateStartTime: Flow<Long> = dataStore.data.map { it[CAFFEINATE_START_TIME] ?: 0L }
    val caffeinateMode: Flow<String> = dataStore.data.map { it[CAFFEINATE_MODE] ?: "OFF" }
    val caffeinateSavedTimeout: Flow<Int> = dataStore.data.map { it[CAFFEINATE_SAVED_TIMEOUT] ?: -1 }

    // PurgeShot flows
    val purgeShotEnabled: Flow<Boolean> = dataStore.data.map { it[PURGESHOT_ENABLED] ?: false }
    val purgeShotSmartAuto: Flow<Boolean> = dataStore.data.map { it[PURGESHOT_SMART_AUTO] ?: false }
    val purgeShotAutoDuration: Flow<Long> = dataStore.data.map { it[PURGESHOT_AUTO_DURATION] ?: 15 * 60_000L } // default 15 min
    val purgeShotCustomPresets: Flow<String?> = dataStore.data.map { it[PURGESHOT_CUSTOM_PRESETS] }
    val purgeShotLastScreenshotUri: Flow<String?> = dataStore.data.map { it[PURGESHOT_LAST_SCREENSHOT_URI] }
    val purgeShotNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[PURGESHOT_NOTIFICATIONS_ENABLED] ?: true }
    val purgeShotStrictMode: Flow<Boolean> = dataStore.data.map { it[PURGESHOT_STRICT_MODE] ?: true }
    val purgeShotPendingPrompts: Flow<String?> = dataStore.data.map { it[PURGESHOT_PENDING_PROMPTS] }
    val purgeShotResolvedUris: Flow<Set<String>> = dataStore.data.map { it[PURGESHOT_RESOLVED_URIS] ?: emptySet() }

    suspend fun setPurgeShotEnabled(enabled: Boolean) { dataStore.edit { it[PURGESHOT_ENABLED] = enabled } }
    suspend fun setPurgeShotSmartAuto(enabled: Boolean) { dataStore.edit { it[PURGESHOT_SMART_AUTO] = enabled } }
    suspend fun setPurgeShotAutoDuration(duration: Long) { dataStore.edit { it[PURGESHOT_AUTO_DURATION] = duration } }
    suspend fun setPurgeShotNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[PURGESHOT_NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setPurgeShotStrictMode(enabled: Boolean) { dataStore.edit { it[PURGESHOT_STRICT_MODE] = enabled } }
    suspend fun setPurgeShotCustomPresets(json: String?) {
        dataStore.edit { if (json == null) it.remove(PURGESHOT_CUSTOM_PRESETS) else it[PURGESHOT_CUSTOM_PRESETS] = json }
    }
    suspend fun setPurgeShotLastScreenshotUri(uri: String?) {
        dataStore.edit { if (uri == null) it.remove(PURGESHOT_LAST_SCREENSHOT_URI) else it[PURGESHOT_LAST_SCREENSHOT_URI] = uri }
    }
    suspend fun setPurgeShotPendingPrompts(json: String?) {
        dataStore.edit { prefs ->
            if (json == null || json == "[]") prefs.remove(PURGESHOT_PENDING_PROMPTS)
            else prefs[PURGESHOT_PENDING_PROMPTS] = json
        }
    }
    suspend fun addPurgeShotResolvedUris(uris: Collection<String>) {
        if (uris.isEmpty()) return
        dataStore.edit { prefs ->
            val merged = LinkedHashSet(prefs[PURGESHOT_RESOLVED_URIS] ?: emptySet())
            merged.addAll(uris.filter { it.isNotBlank() })
            // Keep the newest entries only. 100 is far beyond any realistic
            // burst and keeps DataStore small.
            prefs[PURGESHOT_RESOLVED_URIS] =
                if (merged.size > 100) merged.toList().takeLast(100).toSet() else merged
        }
    }

    suspend fun setLiveVpnNotifications(enabled: Boolean) {
        dataStore.edit { it[LIVE_VPN_NOTIFICATIONS] = enabled }
    }

    suspend fun setLiveDnsNotifications(enabled: Boolean) {
        dataStore.edit { it[LIVE_DNS_NOTIFICATIONS] = enabled }
    }

    suspend fun setCaffeinateAutoAllApps(enabled: Boolean) {
        dataStore.edit { it[CAFFEINATE_AUTO_ALL_APPS] = enabled }
    }

    suspend fun setCaffeinateAutoSummaryNotification(enabled: Boolean) {
        dataStore.edit { it[CAFFEINATE_AUTO_SUMMARY_NOTIFICATION] = enabled }
    }

    suspend fun setAccessibilityBridgeWasActive(active: Boolean) {
        dataStore.edit { it[ACCESSIBILITY_BRIDGE_WAS_ACTIVE] = active }
    }

    suspend fun setCaffeinateNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[CAFFEINATE_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setCaffeinateReminderEnabled(enabled: Boolean) {
        dataStore.edit { it[CAFFEINATE_REMINDER_ENABLED] = enabled }
    }

    suspend fun setCaffeinateReminderMins(mins: Int) {
        dataStore.edit { it[CAFFEINATE_REMINDER_MINS] = mins }
    }

    suspend fun setCaffeinateAutoStopEnabled(enabled: Boolean) {
        dataStore.edit { it[CAFFEINATE_AUTOSTOP_ENABLED] = enabled }
    }

    suspend fun setCaffeinateAutoStopMins(mins: Int) {
        dataStore.edit { it[CAFFEINATE_AUTOSTOP_MINS] = mins }
    }

    /** Atomic pair write so a timed start never lands enabled-with-stale-mins. */
    suspend fun setCaffeinateAutoStop(enabled: Boolean, mins: Int) {
        dataStore.edit {
            it[CAFFEINATE_AUTOSTOP_ENABLED] = enabled
            it[CAFFEINATE_AUTOSTOP_MINS] = mins
        }
    }

    suspend fun setCaffeinateEverything(enabled: Boolean) {
        dataStore.edit {
            it[CAFFEINATE_EVERYTHING] = enabled
            it[CAFFEINATE_AUTO_ALL_APPS] = enabled
        }
    }

    suspend fun setCaffeinateAutoPkgs(pkgs: Set<String>) {
        dataStore.edit { it[CAFFEINATE_AUTO_PKGS] = pkgs }
    }

    suspend fun setCaffeinateStartTime(time: Long) {
        dataStore.edit { it[CAFFEINATE_START_TIME] = time }
    }

    suspend fun setCaffeinateMode(mode: String) {
        dataStore.edit { it[CAFFEINATE_MODE] = mode }
    }

    suspend fun setCaffeinateSavedTimeout(timeoutMs: Int) {
        dataStore.edit { it[CAFFEINATE_SAVED_TIMEOUT] = timeoutMs }
    }

    suspend fun clearCaffeinateSavedTimeout() {
        dataStore.edit { it.remove(CAFFEINATE_SAVED_TIMEOUT) }
    }

    // Download Settings
    private val DOWNLOAD_FORMAT = stringPreferencesKey("download_format") // "M4A", "OPUS", "MP3"
    private val DOWNLOAD_QUALITY = stringPreferencesKey("download_quality") // "HIGH", "MEDIUM", "LOW"
    private val CATALOG_STREAM_QUALITY = stringPreferencesKey("catalog_stream_quality") // "AUTO", "HIGH", "MEDIUM", "LOW"
    private val MUSIC_CACHE_SIZE_MB = intPreferencesKey("music_cache_size_mb") // 0/50/150/500
    private val MUSIC_DOWNLOADED_ONLY_FILTER = booleanPreferencesKey("music_downloaded_only_filter")
    private val MUSIC_SORT_ORDER = stringPreferencesKey("music_sort_order")
    private val MUSIC_HIDE_NON_MUSIC_AUDIO = booleanPreferencesKey("music_hide_non_music_audio")
    private val MUSIC_VISUALIZER_STYLE = stringPreferencesKey("music_visualizer_style") // RADIAL_BARS, FLUID_WAVE, ORBITAL_PULSE, MIRROR_BARS
    private val MUSIC_VISUALIZER_SMOOTHING = stringPreferencesKey("music_visualizer_smoothing") // SNAPPY, BALANCED, SMOOTH
    private val MUSIC_DOWNLOAD_TASKS_JSON = stringPreferencesKey("music_download_tasks_json")
    // Remembers that the device library had tracks, so the very first frame on
    // app open never flashes an empty-state before Room emits the real library.
    private val MUSIC_LIBRARY_HAS_TRACKS = booleanPreferencesKey("music_library_has_tracks")

    // Timer Duration Persistence
    private val LAST_TIMER_HOURS = intPreferencesKey("last_timer_hours")
    private val LAST_TIMER_MINUTES = intPreferencesKey("last_timer_minutes")
    private val LAST_TIMER_SECONDS = intPreferencesKey("last_timer_seconds")
    private val TIMER_HISTORY = stringPreferencesKey("timer_history")  // JSON: "h:min:sec" -> count (legacy "min:sec" still parsed)
    private val LOCKED_TIMER_PRESETS = stringPreferencesKey("locked_timer_presets") // JSON: List of "h:min:sec" (legacy "min:sec" still parsed)

    // Timer survival (elapsedRealtime, never wall-clock) — T-P0-01 / T-P1-04
    private val TIMER_END_ELAPSED = longPreferencesKey("timer_end_elapsed")
    private val TIMER_INITIAL_MS = longPreferencesKey("timer_initial_ms")
    private val TIMER_RUNNING = booleanPreferencesKey("timer_running")
    private val TIMER_REPEAT = booleanPreferencesKey("timer_repeat")
    private val REPEAT_LAST_TIMER = longPreferencesKey("repeat_last_timer")
    // Reboot fallback: elapsedRealtime resets on reboot, so keep remaining + wall save time
    // to recompute remaining across reboot. End source stays elapsedRealtime (never wall end).
    private val TIMER_REMAINING_MS = longPreferencesKey("timer_remaining_ms")
    private val TIMER_SAVE_WALL_MS = longPreferencesKey("timer_save_wall_ms")

    // Update System
    private val LAST_UPDATE_CHECK = longPreferencesKey("last_update_check")
    // Toolz News (remote announcements; both ON by default)
    private val NEWS_ENABLED = booleanPreferencesKey("news_enabled")
    private val NEWS_NOTIFICATIONS_ENABLED = booleanPreferencesKey("news_notifications_enabled")
    private val NEWS_LAST_SYNC = longPreferencesKey("news_last_sync")
    private val NEWS_FEED_VERSION = intPreferencesKey("news_feed_version")
    private val NEWS_NEXT_TRANSITION = longPreferencesKey("news_next_transition")
    private val NEWS_IMPRESSIONS_JSON = stringPreferencesKey("news_impressions_json")
    private val NEWS_LAST_SHOWN_JSON = stringPreferencesKey("news_last_shown_json")
    private val NEWS_DISMISSED_IDS = stringSetPreferencesKey("news_dismissed_ids")
    private val NEWS_SNOOZED_JSON = stringPreferencesKey("news_snoozed_until_json")
    private val NEWS_SEEN_IDS = stringPreferencesKey("news_seen_ids")
    private val NEWS_NOTIFIED_IDS = stringSetPreferencesKey("news_notified_ids")
    private val DOWNLOADED_APK_PATH = stringPreferencesKey("downloaded_apk_path")
    private val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
    private val UPDATE_AVAILABLE_VERSION = stringPreferencesKey("update_available_version")
    private val UPDATE_CHANGELOG = stringPreferencesKey("update_changelog")
    private val UPDATE_APK_URL = stringPreferencesKey("update_apk_url")
    private val PREFERRED_ABI = stringPreferencesKey("preferred_abi") // "AUTO", "armeabi-v7a", "arm64-v8a", "x86", "x86_64"

    // AI Focus Custom Instructions
    private val FOCUS_AI_CUSTOM_INSTRUCTIONS = stringPreferencesKey("focus_ai_custom_instructions")

    // Converter Settings
    private val CONVERTER_CUSTOM_OUTPUT_PATH = stringPreferencesKey("converter_custom_output_path")

    // PDF Settings
    private val PDF_AI_TOOLS = booleanPreferencesKey("pdf_ai_tools")
    private val PDF_FULLSCREEN_TIP_SEEN = booleanPreferencesKey("pdf_fullscreen_tip_seen")

    // Notepad Settings
    private val NOTEPAD_AI_TOOLS = booleanPreferencesKey("notepad_ai_tools")

    // AI Search
    private val AI_SEARCH_ENABLED = booleanPreferencesKey("ai_search_enabled")
    private val AI_SEARCH_ICON_VISIBLE = booleanPreferencesKey("ai_search_icon_visible")
    private val AI_SEARCH_CHAT_ENABLED = booleanPreferencesKey("ai_search_chat_enabled")

    // Offline Mode
    private val OFFLINE_MODE_ENABLED = booleanPreferencesKey("offline_mode_enabled")
    // Auto-offline: when ON (default), loss of connectivity switches state to OFFLINE
    // automatically. When OFF, only the manual Offline Mode toggle can switch state
    // (fully manual — network loss is ignored).
    private val AUTO_OFFLINE_ENABLED = booleanPreferencesKey("auto_offline_enabled")

    // Focus Flow Session Active & Persistent Pause State
    private val FOCUS_FLOW_SESSION_ACTIVE = booleanPreferencesKey("focus_flow_session_active")
    private val FOCUS_FLOW_SESSION_PAUSED = booleanPreferencesKey("focus_flow_session_paused")
    private val FOCUS_FLOW_SESSION_TOTAL_MS = longPreferencesKey("focus_flow_session_total_ms")
    private val FOCUS_FLOW_SESSION_REMAINING_MS = longPreferencesKey("focus_flow_session_remaining_ms")
    private val FOCUS_MANUALLY_BLOCKED_PACKAGES = stringSetPreferencesKey("focus_manually_blocked_packages")

    // AI Clipboard Monitoring
    private val AI_CLIPBOARD_MONITORING = booleanPreferencesKey("ai_clipboard_monitoring")

    // Clipboard — revamp: Shizuku/app-op capture, retention, sensitive filter,
    // master AI kill-switch, onboarding, biometric lock and storage quotas.
    private val CLIPBOARD_MONITORING_ENABLED = booleanPreferencesKey("clipboard_monitoring_enabled")
    private val CLIPBOARD_AI_ENABLED = booleanPreferencesKey("clipboard_ai_enabled")
    private val CLIPBOARD_RETENTION_DAYS = intPreferencesKey("clipboard_retention_days")
    private val CLIPBOARD_EXCLUDE_SENSITIVE = booleanPreferencesKey("clipboard_exclude_sensitive")
    private val CLIPBOARD_ONBOARDING_SEEN = booleanPreferencesKey("clipboard_onboarding_seen")
    private val CLIPBOARD_BIOMETRIC_LOCK = booleanPreferencesKey("clipboard_biometric_lock")
    private val CLIPBOARD_ITEM_QUOTA_MB = intPreferencesKey("clipboard_item_quota_mb")
    private val CLIPBOARD_TOTAL_QUOTA_MB = intPreferencesKey("clipboard_total_quota_mb")
    private val CLIPBOARD_MAX_ENTRIES = intPreferencesKey("clipboard_max_entries")
    private val CLIPBOARD_BACKUP_WARNING_SEEN = booleanPreferencesKey("clipboard_backup_warning_seen")
    private val CLIPBOARD_CAPTURE_SCREENSHOTS = booleanPreferencesKey("clipboard_capture_screenshots")
    private val CLIPBOARD_INGESTED_SCREENSHOT_URIS =
        stringSetPreferencesKey("clipboard_ingested_screenshot_uris")

    // Crypto Settings
    private val CRYPTO_LAST_ALGORITHM = stringPreferencesKey("crypto_last_algorithm")

    // Loading Screen Persistence
    private val LAST_LOADING_TIME = longPreferencesKey("last_loading_time")

    private val NETWORK_BENCHMARK_SERVERS = stringSetPreferencesKey("network_benchmark_servers")
    private val NETWORK_LAST_TRACE_TARGET = stringPreferencesKey("network_last_trace_target")
    private val NETWORK_AUTO_CONNECT_SHIZUKU = booleanPreferencesKey("network_auto_connect_shizuku")
    private val NETWORK_CONSOLE_ENABLED = booleanPreferencesKey("network_console_enabled")
    private val NETWORK_TWEAK_JOURNAL = stringPreferencesKey("network_tweak_journal")
    private val NETWORK_DISCLAIMER_SHOWN = booleanPreferencesKey("network_disclaimer_shown")

    // BMI Persistence
    private val BMI_HEIGHT = stringPreferencesKey("bmi_height")
    private val BMI_WEIGHT = stringPreferencesKey("bmi_weight")
    private val BMI_AGE = stringPreferencesKey("bmi_age")
    private val BMI_GENDER = stringPreferencesKey("bmi_gender")
    private val BMI_ACTIVITY = stringPreferencesKey("bmi_activity")
    private val BMI_IS_KG = booleanPreferencesKey("bmi_is_kg")
    private val BMI_IS_CM = booleanPreferencesKey("bmi_is_cm")

    // Flip Coin Settings
    private val FLIP_COIN_HEADS_IMAGE_URI = stringPreferencesKey("flip_coin_heads_image_uri")
    private val FLIP_COIN_TAILS_IMAGE_URI = stringPreferencesKey("flip_coin_tails_image_uri")

    // Developer Mode — master toggle + per-tool sandbox flags (additive, never
    // rename). Fixtures are LOCAL-ONLY: tool code reads the hot SpoofGate
    // instead of these keys. Master OFF forces every tool back to live data.
    private val DEVELOPER_MODE_ENABLED = booleanPreferencesKey("developer_mode_enabled")
    private val LAST_SEEN_VERSION_CODE = longPreferencesKey("last_seen_version_code")
    private val DEV_CRASH_ON_NEXT_LAUNCH = booleanPreferencesKey("dev_crash_on_next_launch")
    private val DEV_SHAKE_TO_OPEN = booleanPreferencesKey("dev_shake_to_open")
    // Crash-lab history: [{type,atMs,note}] — diagnostics only, cleared on
    // version bump together with the other dev flags.
    private val DEV_CRASH_HISTORY_JSON = stringPreferencesKey("dev_crash_history_json")
    private val SPOOF_PARAMS_JSON = stringPreferencesKey("spoof_params_json")

    /**
     * Single source of truth is [DevToolId], so a new sandbox cannot be added
     * without a matching persisted flag. Insertion order is the console order.
     */
    internal val spoofKeyMap: Map<String, Preferences.Key<Boolean>> =
        DevToolId.entries.associate { tool ->
            tool.prefKey to booleanPreferencesKey(tool.prefKey)
        }

    val defaultAlarmUri: String by lazy {
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString() ?: ""
    }
    
    private val defaultShutterUri: String by lazy {
        android.provider.Settings.System.DEFAULT_NOTIFICATION_URI.toString()
    }

    val offlineModeEnabled: Flow<Boolean> = dataStore.data.map { it[OFFLINE_MODE_ENABLED] ?: false }
    val autoOfflineEnabled: Flow<Boolean> = dataStore.data.map { it[AUTO_OFFLINE_ENABLED] ?: true }

    val focusFlowSessionActive: Flow<Boolean> = dataStore.data.map { it[FOCUS_FLOW_SESSION_ACTIVE] ?: false }.distinctUntilChanged()
    val focusFlowSessionPaused: Flow<Boolean> = dataStore.data.map { it[FOCUS_FLOW_SESSION_PAUSED] ?: false }.distinctUntilChanged()
    val focusFlowSessionTotalMs: Flow<Long> = dataStore.data.map { (it[FOCUS_FLOW_SESSION_TOTAL_MS] ?: 0L).coerceAtLeast(0L) }.distinctUntilChanged()
    val focusFlowSessionRemainingMs: Flow<Long> = dataStore.data.map { (it[FOCUS_FLOW_SESSION_REMAINING_MS] ?: 0L).coerceAtLeast(0L) }.distinctUntilChanged()
    val focusManuallyBlockedPackages: Flow<Set<String>> = dataStore.data.map { it[FOCUS_MANUALLY_BLOCKED_PACKAGES] ?: emptySet() }.distinctUntilChanged()

    val stepGoal: Flow<Int> = dataStore.data.map { 
        try {
            it[STEP_GOAL] ?: 10000
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("step_goal")]?.toIntOrNull()) ?: 10000
        }
    }
    val ringtoneUri: Flow<String?> = dataStore.data.map { 
        val stored = it[RINGTONE_URI]
        if (stored.isNullOrBlank() || stored == defaultAlarmUri) null else stored
    }
    val themeMode: Flow<String> = dataStore.data.map { it[THEME_MODE] ?: "SYSTEM" }
    val dynamicColor: Flow<Boolean> = dataStore.data.map { it[DYNAMIC_COLOR] ?: true }
    val customPrimaryColor: Flow<Int?> = dataStore.data.map { 
        try {
            it[CUSTOM_PRIMARY_COLOR]
        } catch (e: ClassCastException) {
            it[stringPreferencesKey("custom_primary_color")]?.toIntOrNull()
        }
    }
    val customSecondaryColor: Flow<Int?> = dataStore.data.map { 
        try {
            it[CUSTOM_SECONDARY_COLOR]
        } catch (e: ClassCastException) {
            it[stringPreferencesKey("custom_secondary_color")]?.toIntOrNull()
        }
    }
    val backgroundGradientEnabled: Flow<Boolean> = dataStore.data.map { it[BACKGROUND_GRADIENT_ENABLED] ?: true }

    private fun Preferences.glassBlurRadiusDp(): Float =
        (this[LIQUID_GLASS_BLUR_RADIUS] ?: LiquidGlassDefaults.BLUR_DP)
            .coerceIn(LiquidGlassDefaults.BLUR_MIN_DP, LiquidGlassDefaults.BLUR_MAX_DP)

    private fun Preferences.glassTintAlpha(): Float =
        (this[LIQUID_GLASS_TINT_ALPHA] ?: LiquidGlassDefaults.TINT_ALPHA)
            .coerceIn(LiquidGlassDefaults.TINT_MIN, LiquidGlassDefaults.TINT_MAX)

    private fun Preferences.glassRefractionDp(): Float =
        (this[LIQUID_GLASS_REFRACTION] ?: LiquidGlassDefaults.REFRACTION_DP)
            .coerceIn(LiquidGlassDefaults.REFRACTION_MIN_DP, LiquidGlassDefaults.REFRACTION_MAX_DP)

    /**
     * One atomic snapshot of the appearance settings used by the PurgeShot
     * popup. The popup activity renders nothing until this emits, so it never
     * flashes the default (uncustomised) Material palette before the user's
     * dynamic/custom colours are known. Carries every appearance input
     * MainActivity resolves (theme mode, dynamic/custom colours, skin icon
     * preset accents, gradient, performance, haptics, liquid glass mode +
     * sliders, adaptive fonts) so the popup matches the app under any skin.
     */
    val purgeShotThemeSnapshot: Flow<PurgeShotThemeSnapshot> = dataStore.data.map { prefs ->
        PurgeShotThemeSnapshot(
            themeMode = prefs[THEME_MODE] ?: "SYSTEM",
            dynamicColor = prefs[DYNAMIC_COLOR] ?: true,
            customPrimary = runCatching { prefs[CUSTOM_PRIMARY_COLOR] }.getOrNull(),
            customSecondary = runCatching { prefs[CUSTOM_SECONDARY_COLOR] }.getOrNull(),
            backgroundGradientEnabled = prefs[BACKGROUND_GRADIENT_ENABLED] ?: true,
            performanceMode = prefs[PERFORMANCE_MODE] ?: false,
            hapticEnabled = prefs[HAPTIC_FEEDBACK] ?: true,
            hapticIntensity = prefs[HAPTIC_INTENSITY] ?: 0.5f,
            showTopAppBarDescriptions = prefs[SHOW_TOP_APP_BAR_DESCRIPTIONS] ?: false,
            liquidGlassModeEnabled = prefs[LIQUID_GLASS_MODE] ?: false,
            adaptiveTextFonts = prefs[ADAPTIVE_TEXT_FONTS] ?: true,
            iconPresetId = prefs[APP_ICON_PRESET_ID] ?: IconCatalog.DEFAULT_ID,
            iconAdaptTheme = prefs[APP_ICON_ADAPT_THEME] ?: true,
            liquidGlassBlurRadiusDp = prefs.glassBlurRadiusDp(),
            liquidGlassTintAlpha = prefs.glassTintAlpha(),
            liquidGlassRefractionDp = prefs.glassRefractionDp(),
            fontId = prefs[APP_FONT_ID] ?: FontCatalog.DEFAULT_ID,
        )
    }
    // App Skin flows
    val appIconPresetId: Flow<String> = dataStore.data.map { it[APP_ICON_PRESET_ID] ?: "grape-haze" }
    val appIconShape: Flow<String> = dataStore.data.map { it[APP_ICON_SHAPE] ?: "HEXAGON" }
    val appIconAdaptTheme: Flow<Boolean> = dataStore.data.map { it[APP_ICON_ADAPT_THEME] ?: true }
    val appIconFollowDynamic: Flow<Boolean> = dataStore.data.map { it[APP_ICON_FOLLOW_DYNAMIC] ?: true }
    val appIconBgOverride: Flow<Int?> = dataStore.data.map { it[APP_ICON_BG_OVERRIDE] }
    val appIconFgOverride: Flow<Int?> = dataStore.data.map { it[APP_ICON_FG_OVERRIDE] }
    val appIconStrokeOverride: Flow<Int?> = dataStore.data.map { it[APP_ICON_STROKE_OVERRIDE] }
    val appIconCustomPath: Flow<String?> = dataStore.data.map { it[APP_ICON_CUSTOM_PATH] }
    val appIconGradientEnabled: Flow<Boolean> = dataStore.data.map { it[APP_ICON_GRADIENT_ENABLED] ?: true }
    val activeSkinId: Flow<String?> = dataStore.data.map { it[ACTIVE_SKIN_ID] }
    val skinsCacheJson: Flow<String?> = dataStore.data.map { it[SKINS_CACHE_JSON] }
    val skinsLastSync: Flow<Long> = dataStore.data.map { it[SKINS_LAST_SYNC] ?: 0L }
    val skinsFeedVersion: Flow<Int> = dataStore.data.map { it[SKINS_FEED_VERSION] ?: -1 }
    val mySkinSubmissionsJson: Flow<String?> = dataStore.data.map { it[MY_SKIN_SUBMISSIONS] }
    val appFontId: Flow<String> = dataStore.data.map { it[APP_FONT_ID] ?: FontCatalog.DEFAULT_ID }
    val customFontsJson: Flow<String?> = dataStore.data.map { it[CUSTOM_FONTS_JSON] }
    val shutterSoundEnabled: Flow<Boolean> = dataStore.data.map { it[SHUTTER_SOUND_ENABLED] ?: true }
    val shutterSoundUri: Flow<String?> = dataStore.data.map { it[SHUTTER_SOUND_URI] ?: defaultShutterUri }
    val worldClockZones: Flow<Set<String>> = dataStore.data.map { it[WORLD_CLOCK_ZONES] ?: setOf("UTC", "America/New_York", "Europe/London", "Asia/Tokyo") }
    
    val timerKeepScreenOn: Flow<Boolean> = dataStore.data.map { it[TIMER_KEEP_SCREEN_ON] ?: true }
    val stopwatchKeepScreenOn: Flow<Boolean> = dataStore.data.map { it[STOPWATCH_KEEP_SCREEN_ON] ?: true }
    // Stopwatch survival state (S-P0-01). Base is SystemClock.elapsedRealtime()-based.
    val stopwatchBaseElapsed: Flow<Long> = dataStore.data.map { it[STOPWATCH_BASE_ELAPSED] ?: 0L }
    val stopwatchAccumulated: Flow<Long> = dataStore.data.map { it[STOPWATCH_ACCUMULATED] ?: 0L }
    val stopwatchRunning: Flow<Boolean> = dataStore.data.map { it[STOPWATCH_RUNNING] ?: false }
    val stopwatchLapsJson: Flow<String> = dataStore.data.map { it[STOPWATCH_LAPS_JSON] ?: "" }
    val stopwatchShowMs: Flow<Boolean> = dataStore.data.map { it[STOPWATCH_SHOW_MS] ?: true }
    val timerShowMs: Flow<Boolean> = dataStore.data.map { it[TIMER_SHOW_MS] ?: false }
    val timerShowStatusPill: Flow<Boolean> = dataStore.data.map { it[TIMER_SHOW_STATUS_PILL] ?: true }
    val pomodoroShowStatusPill: Flow<Boolean> = dataStore.data.map { it[POMODORO_SHOW_STATUS_PILL] ?: true }
    val stopwatchShowStatusPill: Flow<Boolean> = dataStore.data.map { it[STOPWATCH_SHOW_STATUS_PILL] ?: true }
    val timerGradualVolume: Flow<Boolean> = dataStore.data.map { it[TIMER_GRADUAL_VOLUME] ?: false }
    val pomodoroGradualVolume: Flow<Boolean> = dataStore.data.map { it[POMODORO_GRADUAL_VOLUME] ?: false }

    val dashboardView: Flow<String> = dataStore.data.map { it[DASHBOARD_VIEW] ?: "DEFAULT" }
    val pinnedTools: Flow<Set<String>> = dataStore.data.map { it[PINNED_TOOLS] ?: emptySet() }
    val recentTools: Flow<List<String>> = dataStore.data.map { pref ->
        val current = pref[RECENT_TOOLS] ?: emptySet()
        current.asSequence()
            .map { it.split(":", limit = 2) }
            .filter { it.size == 2 }
            .sortedByDescending { it[0].toLongOrNull() ?: 0L }
            .map { it[1] }
            .distinct()
            .take(20)
            .toList()
    }
    val showRecentTools: Flow<Boolean> = dataStore.data.map { it[SHOW_RECENT_TOOLS] ?: true }
    val recentToolsRows: Flow<Int> = dataStore.data.map { it[RECENT_TOOLS_ROWS] ?: 1 }
    val showQuickNotes: Flow<Boolean> = dataStore.data.map { it[SHOW_QUICK_NOTES] ?: true }
    val showDashboardStats: Flow<Boolean> = dataStore.data.map { it[SHOW_DASHBOARD_STATS] ?: true }

    // Notifications Flows
    val notificationsEnabled: Flow<Boolean> = dataStore.data.map { it[NOTIFICATIONS_ENABLED] ?: true }
    val notificationVaultEnabled: Flow<Boolean> = dataStore.data.map { it[NOTIFICATION_VAULT_ENABLED] ?: true }
    val backgroundNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[BACKGROUND_NOTIFICATIONS_ENABLED] ?: true }
    val whisperNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[WHISPER_NOTIFICATIONS_ENABLED] ?: true }
    val offlinePopupEnabled: Flow<Boolean> = dataStore.data.map { it[OFFLINE_POPUP_ENABLED] ?: true }
    val stepNotifications: Flow<Boolean> = dataStore.data.map { it[STEP_NOTIFICATIONS] ?: true }
    val timerNotifications: Flow<Boolean> = dataStore.data.map { it[TIMER_NOTIFICATIONS] ?: true }
    val voiceRecordNotifications: Flow<Boolean> = dataStore.data.map { it[VOICE_RECORD_NOTIFICATIONS] ?: true }
    val musicNotifications: Flow<Boolean> = dataStore.data.map { it[MUSIC_NOTIFICATIONS] ?: true }
    val fileConversionNotifications: Flow<Boolean> = dataStore.data.map { it[FILE_CONVERSION_NOTIFICATIONS] ?: true }
    val appUpdateNotifications: Flow<Boolean> = dataStore.data.map { it[APP_UPDATE_NOTIFICATIONS] ?: true }
    val taskReminderNotifications: Flow<Boolean> = dataStore.data.map { it[TASK_REMINDER_NOTIFICATIONS] ?: true }
    // D-P2-02: persisted Todo categories (defaults mirror TodoUiState) + last used.
    val taskCategories: Flow<Set<String>> = dataStore.data.map { prefs ->
        val stored = prefs[TASK_CATEGORIES]
        if (stored.isNullOrEmpty()) {
            setOf("Personal", "Dev", "Science", "Shopping", "Fitness", "Work")
        } else stored
    }
    val taskLastCategory: Flow<String> = dataStore.data.map { it[TASK_LAST_CATEGORY] ?: "Personal" }
    val eventReminderNotifications: Flow<Boolean> = dataStore.data.map { it[EVENT_REMINDER_NOTIFICATIONS] ?: true }
    val pomodoroNotifications: Flow<Boolean> = dataStore.data.map { it[POMODORO_NOTIFICATIONS] ?: true }
    val backupNotifications: Flow<Boolean> = dataStore.data.map { it[BACKUP_NOTIFICATIONS] ?: true }
    val flashlightNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[FLASHLIGHT_NOTIFICATIONS] ?: true }
    val karaokeEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_ENABLED] ?: true }
    val notificationRetentionDays: Flow<Int> = dataStore.data.map { 
        try {
            it[NOTIFICATION_RETENTION_DAYS] ?: 30
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("notification_retention_days")]?.toIntOrNull()) ?: 30
        }
    }
    
    // Pomodoro Flows — P-P2-05: repo clamps + flow clamps (never trust raw Int).
    // distinctUntilChanged prevents unrelated DataStore edits (like pause state saves)
    // from re-emitting unchanged durations and resetting a paused timer.
    val pomodoroWorkMinutes: Flow<Int> = dataStore.data.map {
        try {
            (it[POMODORO_WORK_MINUTES] ?: 25).coerceIn(1, 60)
        } catch (e: ClassCastException) {
            ((it[stringPreferencesKey("pomodoro_work_minutes")]?.toIntOrNull()) ?: 25).coerceIn(1, 60)
        }
    }.distinctUntilChanged()
    val pomodoroShortBreakMinutes: Flow<Int> = dataStore.data.map {
        try {
            (it[POMODORO_SHORT_BREAK_MINUTES] ?: 5).coerceIn(1, 15)
        } catch (e: ClassCastException) {
            ((it[stringPreferencesKey("pomodoro_short_break_minutes")]?.toIntOrNull()) ?: 5).coerceIn(1, 15)
        }
    }.distinctUntilChanged()
    val pomodoroLongBreakMinutes: Flow<Int> = dataStore.data.map {
        try {
            (it[POMODORO_LONG_BREAK_MINUTES] ?: 15).coerceIn(5, 45)
        } catch (e: ClassCastException) {
            ((it[stringPreferencesKey("pomodoro_long_break_minutes")]?.toIntOrNull()) ?: 15).coerceIn(5, 45)
        }
    }.distinctUntilChanged()
    val pomodoroAutoStart: Flow<Boolean> = dataStore.data.map { it[POMODORO_AUTO_START] ?: false }
    val pomodoroKeepScreenOn: Flow<Boolean> = dataStore.data.map { it[POMODORO_KEEP_SCREEN_ON] ?: true }
    val pomodoroSessionsGoal: Flow<Int> = dataStore.data.map {
        try {
            (it[POMODORO_SESSIONS_GOAL] ?: 8).coerceIn(1, 12)
        } catch (e: ClassCastException) {
            ((it[stringPreferencesKey("pomodoro_sessions_goal")]?.toIntOrNull()) ?: 8).coerceIn(1, 12)
        }
    }
    val pomodoroSessionsCompleted: Flow<Int> = dataStore.data.map {
        try {
            (it[POMODORO_SESSIONS_COMPLETED] ?: 0).coerceAtLeast(0)
        } catch (e: ClassCastException) {
            ((it[stringPreferencesKey("pomodoro_sessions_completed")]?.toIntOrNull()) ?: 0).coerceAtLeast(0)
        }
    }
    val pomodoroRingtoneUri: Flow<String?> = dataStore.data.map { 
        val stored = it[POMODORO_RINGTONE_URI]
        if (stored.isNullOrBlank() || stored == defaultAlarmUri) null else stored
    }
    val pomodoroShowQuotes: Flow<Boolean> = dataStore.data.map { it[POMODORO_SHOW_QUOTES] ?: true }
    val pomodoroQuotes: Flow<String> = dataStore.data.map { it[POMODORO_QUOTES] ?: DEFAULT_POMODORO_QUOTES }
    // Pomodoro survival flows — P-P0-03.
    val pomodoroEndElapsed: Flow<Long> = dataStore.data.map { it[POMODORO_END_ELAPSED] ?: 0L }
    val pomodoroRunning: Flow<Boolean> = dataStore.data.map { it[POMODORO_RUNNING] ?: false }
    val pomodoroPersistedMode: Flow<String> = dataStore.data.map { it[POMODORO_MODE] ?: "WORK" }
    val pomodoroRemainingMs: Flow<Long> = dataStore.data.map { (it[POMODORO_REMAINING_MS] ?: 0L).coerceAtLeast(0L) }
    val pomodoroSaveWallMs: Flow<Long> = dataStore.data.map { it[POMODORO_SAVE_WALL_MS] ?: 0L }

    val customRingtoneEnabled: Flow<Boolean> = dataStore.data.map { it[CUSTOM_RINGTONE_ENABLED] ?: false }
    val customRingtoneUri: Flow<String?> = dataStore.data.map { it[CUSTOM_RINGTONE_URI] }

    val hiddenNotificationApps: Flow<Set<String>> = dataStore.data.map { it[HIDDEN_NOTIFICATION_APPS] ?: emptySet() }
    val customNotificationCategories: Flow<Set<String>> = dataStore.data.map { it[CUSTOM_NOTIFICATION_CATEGORIES] ?: setOf("Social", "Finance", "Work", "General") }
    val appCategoryMappings: Flow<Map<String, String>> = dataStore.data.map { pref ->
        pref[APP_CATEGORY_MAPPINGS]?.associate { 
            val parts = it.split(":")
            parts[0] to parts.getOrElse(1) { "General" }
        } ?: emptyMap()
    }
    val appNameMappings: Flow<Map<String, String>> = dataStore.data.map { pref ->
        pref[APP_NAME_MAPPINGS]?.associate {
            val idx = it.indexOf(":")
            if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else it to it
        } ?: emptyMap()
    }

    // Widget Flows
    val widgetBackgroundColor: Flow<Int> = dataStore.data.map { 
        try {
            it[WIDGET_BACKGROUND_COLOR] ?: 0xFFFFFFFF.toInt()
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("widget_background_color")]?.toIntOrNull()) ?: 0xFFFFFFFF.toInt()
        }
    }
    val widgetAccentColor: Flow<Int> = dataStore.data.map { 
        try {
            it[WIDGET_ACCENT_COLOR] ?: 0xFF4CAF50.toInt()
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("widget_accent_color")]?.toIntOrNull()) ?: 0xFF4CAF50.toInt()
        }
    }
    val widgetOpacity: Flow<Float> = dataStore.data.map { it[WIDGET_OPACITY] ?: 0.9f }
    // Widget revolution flows — additive, safe defaults.
    val widgetFollowDynamic: Flow<Boolean> = dataStore.data.map { it[WIDGET_FOLLOW_DYNAMIC] ?: true }
    val widgetShowArt: Flow<Boolean> = dataStore.data.map { it[WIDGET_SHOW_ART] ?: true }
    val widgetShowQueue: Flow<Boolean> = dataStore.data.map { it[WIDGET_SHOW_QUEUE] ?: true }
    val widgetScreenGoalMins: Flow<Int> = dataStore.data.map {
        (it[WIDGET_SCREEN_GOAL_MINS] ?: 240).coerceIn(60, 720)
    }
    val widgetToolbarSlots: Flow<Set<String>> = dataStore.data.map {
        it[WIDGET_TOOLBAR_SLOTS] ?: setOf("mic", "flashlight", "qr")
    }
    val widgetTapAction: Flow<String> = dataStore.data.map { it[WIDGET_TAP_ACTION] ?: "OPEN_APP" }
    val widgetHaptics: Flow<Boolean> = dataStore.data.map { it[WIDGET_HAPTICS] ?: true }
    val appWidgetsEnabled: Flow<Boolean> = dataStore.data.map { it[APP_WIDGETS_ENABLED] ?: true }

    // New Flows
    val hapticFeedback: Flow<Boolean> = dataStore.data.map { it[HAPTIC_FEEDBACK] ?: true }
    // Coerce on read: values persisted before clamping existed may be out of range.
    val hapticIntensity: Flow<Float> = dataStore.data.map {
        HapticMapping.coerceIntensity(it[HAPTIC_INTENSITY] ?: HapticMapping.DEFAULT_INTENSITY)
    }
    val showQibla: Flow<Boolean> = dataStore.data.map { it[SHOW_QIBLA] ?: false }

    // Music Flows
    val musicAudioFocus: Flow<Boolean> = dataStore.data.map {
        try { it[MUSIC_AUDIO_FOCUS] ?: true } catch (e: ClassCastException) {
            // Migration: handle legacy string value if exists
            (it[stringPreferencesKey("music_audio_focus")]?.toBooleanStrictOrNull()) ?: true
        }
    }
    val musicAudioFocusDucking: Flow<Boolean> = dataStore.data.map {
        try { it[MUSIC_AUDIO_FOCUS_DUCKING] ?: false } catch (e: ClassCastException) {
            (it[stringPreferencesKey("music_audio_focus_ducking")]?.toBooleanStrictOrNull()) ?: false
        }
    }
    val musicShakeToSkip: Flow<Boolean> = dataStore.data.map { it[MUSIC_SHAKE_TO_SKIP] ?: false }
    val musicShakeSensitivity: Flow<Float> = dataStore.data.map { it[MUSIC_SHAKE_SENSITIVITY] ?: 0.3f }
    val musicPlaybackSpeed: Flow<Float> = dataStore.data.map { it[MUSIC_PLAYBACK_SPEED] ?: 1.0f }
    val musicEqualizerPreset: Flow<String> = dataStore.data.map { it[MUSIC_EQUALIZER_PRESET] ?: "Normal" }
    val showMusicVisualizer: Flow<Boolean> = dataStore.data.map { it[SHOW_MUSIC_VISUALIZER] ?: false }
    val musicArtShape: Flow<String> = dataStore.data.map { it[MUSIC_ART_SHAPE] ?: "SQUARE" }
    val musicRotationEnabled: Flow<Boolean> = dataStore.data.map { it[MUSIC_ROTATION_ENABLED] ?: false }
    val musicPipEnabled: Flow<Boolean> = dataStore.data.map { it[MUSIC_PIP_ENABLED] ?: false }

    val musicAiEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[MUSIC_AI_ENABLED] ?: true },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }
    val musicKeepScreenOnLyrics: Flow<Boolean> = dataStore.data.map { it[MUSIC_KEEP_SCREEN_ON_LYRICS] ?: true }
    val musicLyricsLayout: Flow<String> = dataStore.data.map { it[MUSIC_LYRICS_LAYOUT] ?: "LEFT" }
    val musicLyricsSeekEnabled: Flow<Boolean> = dataStore.data.map { it[MUSIC_LYRICS_SEEK_ENABLED] ?: true }
    val musicLyricsFont: Flow<String> = dataStore.data.map { it[MUSIC_LYRICS_FONT] ?: "SANS_SERIF" }
    val musicLyricsAlwaysSync: Flow<Boolean> = dataStore.data.map { it[MUSIC_LYRICS_ALWAYS_SYNC] ?: true }
    val musicLyricsWordSyncEnabled: Flow<Boolean> = dataStore.data.map { it[MUSIC_LYRICS_WORD_SYNC_ENABLED] ?: true }
    val karaokeWordSyncEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_WORD_SYNC_ENABLED] ?: true }
    val karaokeSingConfidentlyEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_SING_CONFIDENTLY_ENABLED] ?: true }
    // Mode supersedes the legacy boolean. Default is AUTO_PROCEED (enabled by default).
    val karaokeSingConfidentlyMode: Flow<String> = dataStore.data.map {
        it[KARAOKE_SING_CONFIDENTLY_MODE] ?: "AUTO_PROCEED"
    }
    val karaokeSpeechCorrectionEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_SPEECH_CORRECTION_ENABLED] ?: false }
    val karaokeQuickSingEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_QUICK_SING_ENABLED] ?: true }
    val karaokeAutoRecordEnabled: Flow<Boolean> = dataStore.data.map { it[KARAOKE_AUTO_RECORD_ENABLED] ?: true }
    val musicVisualizerSensitivity: Flow<Float> = dataStore.data.map { it[MUSIC_VISUALIZER_SENSITIVITY] ?: 1.0f }
    val musicVisualizerAutoSensitivity: Flow<Boolean> = dataStore.data.map { it[MUSIC_VISUALIZER_AUTO_SENSITIVITY] ?: true }
    val musicSleepTimerLastCustomMinutes: Flow<Int> = dataStore.data.map { it[MUSIC_SLEEP_TIMER_LAST_CUSTOM_MINUTES] ?: 20 }
    val musicLastPlayedUri: Flow<String?> = dataStore.data.map { it[MUSIC_LAST_PLAYED_URI] }
    val musicLastPlayedPosition: Flow<Long> = dataStore.data.map { it[MUSIC_LAST_PLAYED_POSITION] ?: 0L }
    val musicLastPlayedQueue: Flow<String?> = dataStore.data.map { it[MUSIC_LAST_PLAYED_QUEUE] }
    val musicLastPlayedStableId: Flow<String?> = dataStore.data.map { it[MUSIC_LAST_PLAYED_STABLE_ID] }
    val musicLastPlayedSourceUrl: Flow<String?> = dataStore.data.map { it[MUSIC_LAST_PLAYED_SOURCE_URL] }
    val musicRepeatMode: Flow<Int> = dataStore.data.map { it[MUSIC_REPEAT_MODE] ?: 0 }
    val musicShuffleModeEnabled: Flow<Boolean> = dataStore.data.map { it[MUSIC_SHUFFLE_MODE_ENABLED] ?: false }
    val musicSleepDeadlineEpochMs: Flow<Long> = dataStore.data.map { it[MUSIC_SLEEP_DEADLINE_EPOCH_MS] ?: 0L }
    val musicCustomEqualizer: Flow<String> = dataStore.data.map { it[MUSIC_CUSTOM_EQUALIZER] ?: "" }

    val performanceMode: Flow<Boolean> = dataStore.data.map { it[PERFORMANCE_MODE] ?: false }
    val showTopAppBarDescriptions: Flow<Boolean> = dataStore.data.map { it[SHOW_TOP_APP_BAR_DESCRIPTIONS] ?: false }
    val adaptiveTextFonts: Flow<Boolean> = dataStore.data.map { it[ADAPTIVE_TEXT_FONTS] ?: true }

    val stepCounterEnabled: Flow<Boolean> = dataStore.data.map { it[STEP_COUNTER_ENABLED] ?: false }
    val healthConnectSyncEnabled: Flow<Boolean> = dataStore.data.map { it[HEALTH_CONNECT_SYNC_ENABLED] ?: false }
    val healthConnectLastSyncedDay: Flow<String?> = dataStore.data.map { it[HEALTH_CONNECT_LAST_SYNCED_DAY] }
    val stepHistoryRetention: Flow<String> = dataStore.data.map { it[STEP_HISTORY_RETENTION] ?: "Forever" }
    val aiFitnessAgentEnabled: Flow<Boolean> = dataStore.data.map { it[AI_FITNESS_AGENT_ENABLED] ?: false }
    val aiFitnessAgentProvider: Flow<String> = dataStore.data.map { it[AI_FITNESS_AGENT_PROVIDER] ?: "Gemini" }
    val aiFitnessAgentModel: Flow<String> = dataStore.data.map { it[AI_FITNESS_AGENT_MODEL] ?: "gemini-3.0-flash" }
    val aiFitnessAgentTone: Flow<String> = dataStore.data.map { it[AI_FITNESS_AGENT_TONE] ?: "Professional" }
    val aiFitnessAgentMood: Flow<String> = dataStore.data.map { it[AI_FITNESS_AGENT_MOOD] ?: "Encouraging" }
    val aiFitnessAgentStyle: Flow<String> = dataStore.data.map { it[AI_FITNESS_AGENT_STYLE] ?: "Concise" }
    val stepLengthCm: Flow<Int> = dataStore.data.map { 
        try {
            it[STEP_LENGTH_CM] ?: 75
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("step_length_cm")]?.toIntOrNull()) ?: 75
        }
    }
    val caloriesPer1000Steps: Flow<Int> = dataStore.data.map { 
        try {
            it[CALORIES_PER_1000_STEPS] ?: 40
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("calories_per_1000_steps")]?.toIntOrNull()) ?: 40
        }
    }
    val measurementSystem: Flow<String> = dataStore.data.map { it[MEASUREMENT_SYSTEM] ?: "Metric" }
    val stepUseGps: Flow<Boolean> = dataStore.data.map { it[STEP_USE_GPS] ?: false }
    val stepBatterySave: Flow<Boolean> = dataStore.data.map { it[STEP_BATTERY_SAVE] ?: true }
    val stepSensitivity: Flow<Int> = dataStore.data.map { 
        try {
            it[STEP_SENSITIVITY] ?: 50
        } catch (e: ClassCastException) {
            // Migration: handle old string value if exists
            (it[stringPreferencesKey("step_sensitivity")]?.toIntOrNull()) ?: 50
        }
    }
    val stepEngineMode: Flow<String> = dataStore.data.map { it[STEP_ENGINE_MODE] ?: "SIMPLE" }
    val lastOsStepCount: Flow<Long> = dataStore.data.map { it[LAST_OS_STEP_COUNT] ?: -1L }
    val stepSessionBase: Flow<Long> = dataStore.data.map { it[STEP_SESSION_BASE] ?: -1L }
    val stepSessionForwarded: Flow<Long> = dataStore.data.map { it[STEP_SESSION_FORWARDED] ?: 0L }
    val stepSessionDate: Flow<String> = dataStore.data.map { it[STEP_SESSION_DATE] ?: "" }

    val showToolzPill: Flow<Boolean> = dataStore.data.map { it[SHOW_TOOLZ_PILL] ?: true }
    val fillThePillEnabled: Flow<Boolean> = dataStore.data.map { it[FILL_THE_PILL_ENABLED] ?: false }
    val pillTodoEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_TODO_ENABLED] ?: true }
    val pillFocusEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_FOCUS_ENABLED] ?: false }
    val pillMusicEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_MUSIC_ENABLED] ?: true }
    val pillTimerEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_TIMER_ENABLED] ?: true }
    val pillStopwatchEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_STOPWATCH_ENABLED] ?: true }
    val pillPomodoroEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_POMODORO_ENABLED] ?: true }
    val pillStepsEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_STEPS_ENABLED] ?: true }
    val pillRecorderEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_RECORDER_ENABLED] ?: true }
    val pillCaffeinateEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_CAFFEINATE_ENABLED] ?: true }
    val pillFlashlightEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_FLASHLIGHT_ENABLED] ?: true }
    val pillCatalogDownloadEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_CATALOG_DOWNLOAD_ENABLED] ?: true }
    val pillLiquidGlassEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_LIQUID_GLASS_ENABLED] ?: true }
    val pillCollapsed: Flow<Boolean> = dataStore.data.map { it[PILL_COLLAPSED] ?: false }
    val pillBatteryEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_BATTERY_ENABLED] ?: true }
    val pillActionsEnabled: Flow<Boolean> = dataStore.data.map { it[PILL_ACTIONS_ENABLED] ?: true }
    val pillPageOrder: Flow<List<String>> = dataStore.data.map {
        PillPageId.sanitizeOrder(it[PILL_PAGE_ORDER])
    }

    val dashboardGridColumns: Flow<Int> = dataStore.data.map { it[DASHBOARD_GRID_COLUMNS] ?: 4 }
    val dashboardIconStyle: Flow<String> = dataStore.data.map { it[DASHBOARD_ICON_STYLE] ?: "CARD" }
    val dashboardDensity: Flow<String> = dataStore.data.map {
        DashboardDensity.sanitize(it[DASHBOARD_DENSITY])
    }
    val dashboardShowToolLabels: Flow<Boolean> = dataStore.data.map { it[DASHBOARD_SHOW_TOOL_LABELS] ?: false }
    val dashboardStatusVisible: Flow<Boolean> = dataStore.data.map { it[DASHBOARD_STATUS_VISIBLE] ?: true }
    val dashboardControlBarItems: Flow<List<String>> = dataStore.data.map {
        sanitizeControlBarItems(it[DASHBOARD_CONTROL_BAR_ITEMS])
    }
    val featuredEngineEnabled: Flow<Boolean> = dataStore.data.map { it[FEATURED_ENGINE_ENABLED] ?: true }
    val featuredShowReasons: Flow<Boolean> = dataStore.data.map { it[FEATURED_SHOW_REASONS] ?: true }
    val featuredExplorationRate: Flow<Float> = dataStore.data.map { it[FEATURED_EXPLORATION_RATE] ?: 0.2f }
    val dashboardMigratedV2: Flow<Boolean> = dataStore.data.map { it[DASHBOARD_MIGRATED_V2] ?: false }
    val backupFrequency: Flow<String> = dataStore.data.map { it[BACKUP_FREQUENCY] ?: "Never" }
    val autoBackupCustomDays: Flow<Int> = dataStore.data.map { 
        try {
            it[AUTO_BACKUP_CUSTOM_DAYS] ?: 1
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("auto_backup_custom_days")]?.toIntOrNull()) ?: 1
        }
    }

    val userName: Flow<String> = dataStore.data.map { it[USER_NAME] ?: "" }
    val onboardingCompleted: Flow<Boolean> = dataStore.data.map { it[ONBOARDING_COMPLETED] ?: false }
    val appLanguage: Flow<String> = dataStore.data.map { it[APP_LANGUAGE] ?: "en" }
    val catalogOnboardingCompleted: Flow<Boolean> = dataStore.data.map { it[CATALOG_ONBOARDING_COMPLETED] ?: false }
    val whisperBetaWarningShown: Flow<Boolean> = dataStore.data.map {
        try { it[WHISPER_BETA_WARNING_SHOWN] ?: false } catch (e: ClassCastException) { false }
    }
    val whisperOnboardingShown: Flow<Boolean> = dataStore.data.map {
        try { it[WHISPER_ONBOARDING_SHOWN] ?: false } catch (e: ClassCastException) { false }
    }
    val whisperScreenshotBypass: Flow<Boolean> = dataStore.data.map {
        try { it[WHISPER_SCREENSHOT_BYPASS] ?: false } catch (e: ClassCastException) { false }
    }
    val showCatalogBetaCard: Flow<Boolean> = dataStore.data.map { it[SHOW_CATALOG_BETA_CARD] ?: true }
    val activeDownloadJson: Flow<String?> = dataStore.data.map { it[ACTIVE_DOWNLOAD_JSON] }

    val downloadFormat: Flow<String> = dataStore.data.map { it[DOWNLOAD_FORMAT] ?: "M4A" }
    val downloadQuality: Flow<String> = dataStore.data.map { it[DOWNLOAD_QUALITY] ?: "HIGH" }
    val catalogStreamQuality: Flow<String> = dataStore.data.map { it[CATALOG_STREAM_QUALITY] ?: "AUTO" }
    val musicCacheSizeMb: Flow<Int> = dataStore.data.map { it[MUSIC_CACHE_SIZE_MB] ?: 150 }
    val musicDownloadedOnlyFilter: Flow<Boolean> = dataStore.data.map { it[MUSIC_DOWNLOADED_ONLY_FILTER] ?: false }
    val musicSortOrder: Flow<String> = dataStore.data.map { it[MUSIC_SORT_ORDER] ?: "AUTOMATIC" }
    val musicHideNonMusicAudio: Flow<Boolean> = dataStore.data.map { it[MUSIC_HIDE_NON_MUSIC_AUDIO] ?: true }
    val musicVisualizerStyle: Flow<String> = dataStore.data.map { it[MUSIC_VISUALIZER_STYLE] ?: "RADIAL_BARS" }
    val musicVisualizerSmoothing: Flow<String> = dataStore.data.map { it[MUSIC_VISUALIZER_SMOOTHING] ?: "BALANCED" }
    val musicDownloadTasksJson: Flow<String?> = dataStore.data.map { it[MUSIC_DOWNLOAD_TASKS_JSON] }
    val musicLibraryHasTracks: Flow<Boolean> = dataStore.data.map { it[MUSIC_LIBRARY_HAS_TRACKS] ?: false }

    val lastTimerHours: Flow<Int> = dataStore.data.map {
        try {
            it[LAST_TIMER_HOURS] ?: 0
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("last_timer_hours")]?.toIntOrNull()) ?: 0
        }
    }
    val lastTimerMinutes: Flow<Int> = dataStore.data.map { 
        try {
            it[LAST_TIMER_MINUTES] ?: 0
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("last_timer_minutes")]?.toIntOrNull()) ?: 0
        }
    }
    val lastTimerSeconds: Flow<Int> = dataStore.data.map { 
        try {
            it[LAST_TIMER_SECONDS] ?: 0
        } catch (e: ClassCastException) {
            (it[stringPreferencesKey("last_timer_seconds")]?.toIntOrNull()) ?: 0
        }
    }

    val timerHistory: Flow<Map<String, Int>> = dataStore.data.map { prefs ->
        val json = prefs[TIMER_HISTORY] ?: "{}"
        parseTimerHistoryJson(json)
    }

    val lockedTimerPresets: Flow<List<String>> = dataStore.data.map { prefs ->
        val json = prefs[LOCKED_TIMER_PRESETS] ?: "[]"
        parseLockedPresetsJson(json)
    }

    // Timer survival flows (elapsedRealtime) — single source is ToolService.timerEndTimestamp
    val timerEndElapsed: Flow<Long> = dataStore.data.map { it[TIMER_END_ELAPSED] ?: 0L }
    val timerInitialMs: Flow<Long> = dataStore.data.map { it[TIMER_INITIAL_MS] ?: 0L }
    val timerRunning: Flow<Boolean> = dataStore.data.map { it[TIMER_RUNNING] ?: false }
    val timerRepeat: Flow<Boolean> = dataStore.data.map { it[TIMER_REPEAT] ?: false }
    val repeatLastTimerMs: Flow<Long> = dataStore.data.map { it[REPEAT_LAST_TIMER] ?: 0L }
    val timerRemainingMs: Flow<Long> = dataStore.data.map { it[TIMER_REMAINING_MS] ?: 0L }
    val timerSaveWallMs: Flow<Long> = dataStore.data.map { it[TIMER_SAVE_WALL_MS] ?: 0L }

    val lastUpdateCheck: Flow<Long> = dataStore.data.map { it[LAST_UPDATE_CHECK] ?: 0L }
    // Toolz News state (master + notifications default ON)
    val newsEnabled: Flow<Boolean> = dataStore.data.map { it[NEWS_ENABLED] ?: true }
    val newsNotificationsEnabled: Flow<Boolean> = dataStore.data.map { it[NEWS_NOTIFICATIONS_ENABLED] ?: true }
    val newsLastSync: Flow<Long> = dataStore.data.map { it[NEWS_LAST_SYNC] ?: 0L }
    val newsFeedVersion: Flow<Int> = dataStore.data.map { it[NEWS_FEED_VERSION] ?: -1 }
    val newsNextTransition: Flow<Long> = dataStore.data.map { it[NEWS_NEXT_TRANSITION] ?: 0L }
    val newsImpressionsJson: Flow<String> = dataStore.data.map { it[NEWS_IMPRESSIONS_JSON] ?: "{}" }
    val newsLastShownJson: Flow<String> = dataStore.data.map { it[NEWS_LAST_SHOWN_JSON] ?: "{}" }
    val newsDismissedIds: Flow<Set<String>> = dataStore.data.map { it[NEWS_DISMISSED_IDS] ?: emptySet() }
    val newsSnoozedJson: Flow<String> = dataStore.data.map { it[NEWS_SNOOZED_JSON] ?: "{}" }
    val newsSeenIds: Flow<Set<String>> = dataStore.data.map {
        (it[NEWS_SEEN_IDS] ?: "").split(",").filter { s -> s.isNotBlank() }.toSet()
    }
    val newsNotifiedIds: Flow<Set<String>> = dataStore.data.map { it[NEWS_NOTIFIED_IDS] ?: emptySet() }
    val downloadedApkPath: Flow<String?> = dataStore.data.map { it[DOWNLOADED_APK_PATH] }
    val autoUpdateEnabled: Flow<Boolean> = dataStore.data.map { it[AUTO_UPDATE_ENABLED] ?: false }
    val updateAvailableVersion: Flow<String?> = dataStore.data.map { it[UPDATE_AVAILABLE_VERSION] }
    val updateChangelog: Flow<String?> = dataStore.data.map { it[UPDATE_CHANGELOG] }
    val updateApkUrl: Flow<String?> = dataStore.data.map { it[UPDATE_APK_URL] }
    val preferredAbi: Flow<String> = dataStore.data.map { it[PREFERRED_ABI] ?: "AUTO" }

    val focusAiCustomInstructions: Flow<String> = dataStore.data.map { it[FOCUS_AI_CUSTOM_INSTRUCTIONS] ?: "" }

    val converterCustomOutputPath: Flow<String?> = dataStore.data.map { it[CONVERTER_CUSTOM_OUTPUT_PATH] }

    val pdfAiToolsEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[PDF_AI_TOOLS] ?: true },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }

    val notepadAiToolsEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[NOTEPAD_AI_TOOLS] ?: true },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }

    /** True once the user dismissed the fullscreen tip (either button). */
    val pdfFullscreenTipSeen: Flow<Boolean> =
        dataStore.data.map { it[PDF_FULLSCREEN_TIP_SEEN] ?: false }

    val aiSearchEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[AI_SEARCH_ENABLED] ?: true },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }

    val aiSearchChatEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[AI_SEARCH_CHAT_ENABLED] ?: true },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }

    val aiSearchIconVisible: Flow<Boolean> = dataStore.data.map { it[AI_SEARCH_ICON_VISIBLE] ?: true }

    val aiClipboardMonitoringEnabled: Flow<Boolean> = combine(
        dataStore.data.map { it[AI_CLIPBOARD_MONITORING] ?: false },
        offlineModeEnabled
    ) { enabled, offline -> if (offline) false else enabled }

    // Clipboard revamp prefs
    val clipboardMonitoringEnabled: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_MONITORING_ENABLED] ?: true }

    // Privileged Access (Shizuku, Sui & Root) per-tool toggles
    val privilegedMasterEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_MASTER_ENABLED] ?: true }
    val privilegedClipboardEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_CLIPBOARD_ENABLED] ?: true }
    val privilegedPurgeShotEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_PURGESHOT_ENABLED] ?: true }
    val privilegedCleanerEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_CLEANER_ENABLED] ?: true }
    val privilegedNotificationsEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_NOTIFICATIONS_ENABLED] ?: true }
    val privilegedNetworkEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_NETWORK_ENABLED] ?: true }
    val privilegedWebToAppEnabled: Flow<Boolean> =
        dataStore.data.map { it[PRIV_WEB_TO_APP_ENABLED] ?: true }
    /** Master kill-switch: when false, hide ALL clipboard AI UI (summarize, badges, AI search). Default true. */
    val clipboardAiEnabled: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_AI_ENABLED] ?: true }
    /** Retention in days; 0 = keep until limit. Default 7. */
    val clipboardRetentionDays: Flow<Int> =
        dataStore.data.map { it[CLIPBOARD_RETENTION_DAYS] ?: 7 }
    val clipboardExcludeSensitive: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_EXCLUDE_SENSITIVE] ?: false }
    val clipboardOnboardingSeen: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_ONBOARDING_SEEN] ?: false }
    /** Biometric confirmation before revealing/copying a locked clip. Default on. */
    val clipboardBiometricLock: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_BIOMETRIC_LOCK] ?: true }
    /** Max size of a single clip including attachments. Default 25 MB. */
    val clipboardItemQuotaMb: Flow<Int> =
        dataStore.data.map { (it[CLIPBOARD_ITEM_QUOTA_MB] ?: 25).coerceIn(1, 200) }
    /** Max total size of the encrypted attachment store. Default 250 MB. */
    val clipboardTotalQuotaMb: Flow<Int> =
        dataStore.data.map { (it[CLIPBOARD_TOTAL_QUOTA_MB] ?: 250).coerceIn(25, 5_000) }
    /** Soft cap on non-exempt clips. Default 500. */
    val clipboardMaxEntries: Flow<Int> =
        dataStore.data.map { (it[CLIPBOARD_MAX_ENTRIES] ?: 500).coerceIn(50, 5_000) }
    val clipboardBackupWarningSeen: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_BACKUP_WARNING_SEEN] ?: false }
    /** When true, new screenshots are also saved as encrypted clipboard images. */
    val clipboardCaptureScreenshots: Flow<Boolean> =
        dataStore.data.map { it[CLIPBOARD_CAPTURE_SCREENSHOTS] ?: true }
    /**
     * Screenshot URIs already ingested into clipboard history. A set (not a
     * single URI) is required because a MediaStore scan returns a window of
     * recent screenshots; remembering only the newest would reprocess the rest
     * after every process restart.
     */
    val clipboardIngestedScreenshotUris: Flow<Set<String>> =
        dataStore.data.map { it[CLIPBOARD_INGESTED_SCREENSHOT_URIS].orEmpty() }

    val lastCryptoAlgorithm: Flow<String?> = dataStore.data.map { it[CRYPTO_LAST_ALGORITHM] }

    val lastLoadingTime: Flow<Long> = dataStore.data.map { it[LAST_LOADING_TIME] ?: 0L }

    val networkBenchmarkServers: Flow<Set<String>> = dataStore.data.map {
        it[NETWORK_BENCHMARK_SERVERS] ?: setOf("cloudflare", "google", "quad9", "adguard")
    }
    val networkLastTraceTarget: Flow<String> = dataStore.data.map { it[NETWORK_LAST_TRACE_TARGET] ?: "1.1.1.1" }
    val networkAutoConnectShizuku: Flow<Boolean> = dataStore.data.map { it[NETWORK_AUTO_CONNECT_SHIZUKU] ?: true }

    /** Raw shell console is dangerous; gated behind an explicit opt-in. */
    val networkConsoleEnabled: Flow<Boolean> = dataStore.data.map { it[NETWORK_CONSOLE_ENABLED] ?: false }

    /** JSON blob of {tweakId -> captured previous setting values} used for truthful revert. */
    val networkTweakJournal: Flow<String> = dataStore.data.map { it[NETWORK_TWEAK_JOURNAL] ?: "{}" }
    val networkDisclaimerShown: Flow<Boolean> = dataStore.data.map { it[NETWORK_DISCLAIMER_SHOWN] ?: false }

    // BMI Flows
    val bmiHeight: Flow<String> = dataStore.data.map { it[BMI_HEIGHT] ?: "" }
    val bmiWeight: Flow<String> = dataStore.data.map { it[BMI_WEIGHT] ?: "" }
    val bmiAge: Flow<String> = dataStore.data.map { it[BMI_AGE] ?: "" }
    val bmiGender: Flow<String> = dataStore.data.map { it[BMI_GENDER] ?: "MALE" }
    val bmiActivity: Flow<String> = dataStore.data.map { it[BMI_ACTIVITY] ?: "SEDENTARY" }
    val bmiIsKg: Flow<Boolean> = dataStore.data.map { it[BMI_IS_KG] ?: true }
    val bmiIsCm: Flow<Boolean> = dataStore.data.map { it[BMI_IS_CM] ?: true }

    val flipCoinHeadsImageUri: Flow<String?> = dataStore.data.map { it[FLIP_COIN_HEADS_IMAGE_URI] }
    val flipCoinTailsImageUri: Flow<String?> = dataStore.data.map { it[FLIP_COIN_TAILS_IMAGE_URI] }

    suspend fun setStepGoal(goal: Int) { dataStore.edit { it[STEP_GOAL] = goal } }
    suspend fun setRingtoneUri(uri: String) { 
        dataStore.edit { 
            if (uri.isBlank() || uri == defaultAlarmUri) it.remove(RINGTONE_URI) else it[RINGTONE_URI] = uri 
        } 
    }
    suspend fun setThemeMode(mode: String) { dataStore.edit { it[THEME_MODE] = mode } }
    suspend fun setDynamicColor(enabled: Boolean) { dataStore.edit { it[DYNAMIC_COLOR] = enabled } }
    suspend fun setCustomPrimaryColor(color: Int?) {
        dataStore.edit { 
            if (color == null) it.remove(CUSTOM_PRIMARY_COLOR) else it[CUSTOM_PRIMARY_COLOR] = color 
        }
    }
    suspend fun setCustomSecondaryColor(color: Int?) {
        dataStore.edit { 
            if (color == null) it.remove(CUSTOM_SECONDARY_COLOR) else it[CUSTOM_SECONDARY_COLOR] = color
        }
    }
    suspend fun setBackgroundGradientEnabled(enabled: Boolean) { dataStore.edit { it[BACKGROUND_GRADIENT_ENABLED] = enabled } }
    // App Skin setters
    suspend fun setAppIconPresetId(id: String) { dataStore.edit { it[APP_ICON_PRESET_ID] = id.take(64) } }
    suspend fun setAppIconShape(shape: String) { dataStore.edit { it[APP_ICON_SHAPE] = shape.uppercase().take(16) } }
    suspend fun setAppIconAdaptTheme(enabled: Boolean) { dataStore.edit { it[APP_ICON_ADAPT_THEME] = enabled } }
    suspend fun setAppIconFollowDynamic(enabled: Boolean) { dataStore.edit { it[APP_ICON_FOLLOW_DYNAMIC] = enabled } }
    suspend fun setAppIconBgOverride(color: Int?) { dataStore.edit { if (color == null) it.remove(APP_ICON_BG_OVERRIDE) else it[APP_ICON_BG_OVERRIDE] = color } }
    suspend fun setAppIconFgOverride(color: Int?) { dataStore.edit { if (color == null) it.remove(APP_ICON_FG_OVERRIDE) else it[APP_ICON_FG_OVERRIDE] = color } }
    suspend fun setAppIconStrokeOverride(color: Int?) { dataStore.edit { if (color == null) it.remove(APP_ICON_STROKE_OVERRIDE) else it[APP_ICON_STROKE_OVERRIDE] = color } }
    suspend fun setAppIconGradientEnabled(enabled: Boolean) { dataStore.edit { it[APP_ICON_GRADIENT_ENABLED] = enabled } }
    suspend fun setAppIconCustomPath(path: String?) { dataStore.edit { if (path == null) it.remove(APP_ICON_CUSTOM_PATH) else it[APP_ICON_CUSTOM_PATH] = path.take(512) } }
    suspend fun setActiveSkinId(id: String?) { dataStore.edit { if (id == null) it.remove(ACTIVE_SKIN_ID) else it[ACTIVE_SKIN_ID] = id.take(64) } }
    val recentSkinIds: Flow<List<String>> = dataStore.data.map {
        (it[RECENT_SKIN_IDS] ?: "").split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }.take(3)
    }
    suspend fun pushRecentSkinId(id: String) {
        val clean = id.trim().take(64)
        if (clean.isEmpty()) return
        dataStore.edit { p ->
            val cur = ((p[RECENT_SKIN_IDS] ?: "").split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() } - clean)
            p[RECENT_SKIN_IDS] = (listOf(clean) + cur).take(3).joinToString(",")
        }
    }
    suspend fun setSkinsCacheJson(json: String) { dataStore.edit { it[SKINS_CACHE_JSON] = json.take(200_000) } }
    suspend fun setSkinsLastSync(ts: Long) { dataStore.edit { it[SKINS_LAST_SYNC] = ts } }
    suspend fun setSkinsFeedVersion(v: Int) { dataStore.edit { it[SKINS_FEED_VERSION] = v } }
    suspend fun setMySkinSubmissionsJson(json: String) { dataStore.edit { it[MY_SKIN_SUBMISSIONS] = json.take(20_000) } }
    suspend fun setAppFontId(id: String) { dataStore.edit { it[APP_FONT_ID] = id.trim().take(64).ifEmpty { FontCatalog.DEFAULT_ID } } }
    suspend fun setCustomFontsJson(json: String) { dataStore.edit { it[CUSTOM_FONTS_JSON] = json.take(20_000) } }
    /** Atomic skin apply: theme + colors + icon + font in one edit. */
    suspend fun applySkin(
        themeMode: String,
        dynamicColor: Boolean,
        primary: Int?,
        secondary: Int?,
        gradient: Boolean,
        iconPresetId: String,
        iconAdaptTheme: Boolean,
        iconFollowDynamic: Boolean,
        iconShape: String,
        activeSkinId: String?,
        iconGradient: Boolean = true,
        iconBg: Int? = null,
        iconFg: Int? = null,
        iconStroke: Int? = null,
        fontId: String? = null,
    ) {
        dataStore.edit { p ->
            p[THEME_MODE] = themeMode.take(16)
            p[DYNAMIC_COLOR] = dynamicColor
            if (primary == null) p.remove(CUSTOM_PRIMARY_COLOR) else p[CUSTOM_PRIMARY_COLOR] = primary
            if (secondary == null) p.remove(CUSTOM_SECONDARY_COLOR) else p[CUSTOM_SECONDARY_COLOR] = secondary
            p[BACKGROUND_GRADIENT_ENABLED] = gradient
            p[APP_ICON_PRESET_ID] = iconPresetId.take(64)
            p[APP_ICON_ADAPT_THEME] = iconAdaptTheme
            p[APP_ICON_FOLLOW_DYNAMIC] = iconFollowDynamic
            // Canonical OCTAGON | CIRCLE; legacy HEXAGON/PILL map in via IconShape.parse.
            p[APP_ICON_SHAPE] = (com.frerox.toolz.data.skin.IconShape.parse(iconShape)?.name ?: "OCTAGON")
            p[APP_ICON_GRADIENT_ENABLED] = iconGradient
            if (iconBg == null) p.remove(APP_ICON_BG_OVERRIDE) else p[APP_ICON_BG_OVERRIDE] = iconBg
            if (iconFg == null) p.remove(APP_ICON_FG_OVERRIDE) else p[APP_ICON_FG_OVERRIDE] = iconFg
            if (iconStroke == null) p.remove(APP_ICON_STROKE_OVERRIDE) else p[APP_ICON_STROKE_OVERRIDE] = iconStroke
            if (activeSkinId == null) p.remove(ACTIVE_SKIN_ID) else p[ACTIVE_SKIN_ID] = activeSkinId.take(64)
            p[APP_FONT_ID] = FontCatalog.normalizeForSkin(fontId)
        }
    }
    suspend fun setShutterSoundEnabled(enabled: Boolean) { dataStore.edit { it[SHUTTER_SOUND_ENABLED] = enabled } }
    suspend fun setShutterSoundUri(uri: String) { dataStore.edit { it[SHUTTER_SOUND_URI] = uri } }
    suspend fun addWorldClockZone(zone: String) {
        val trimmed = zone.trim()
        if (trimmed.isEmpty()) return
        // W-P2-02/03: basic guard — drop blank/unknown, drop single-component
        // legacy links (except UTC), cap 24.
        // Full canonicalization lives in WorldClockZones (ViewModel sanitizes on collect).
        val valid = runCatching { java.time.ZoneId.of(trimmed).normalized().id }.getOrNull()
            ?: return
        if (valid != "UTC" && !valid.contains("/")) return
        dataStore.edit { prefs ->
            val current = prefs[WORLD_CLOCK_ZONES] ?: emptySet()
            if (current.contains(valid)) return@edit
            if (current.size >= 24) return@edit
            prefs[WORLD_CLOCK_ZONES] = current + valid
        }
    }
    suspend fun removeWorldClockZone(zone: String) { dataStore.edit { it[WORLD_CLOCK_ZONES] = (it[WORLD_CLOCK_ZONES] ?: emptySet()) - zone } }
    /**
     * W-P0-01 / W-P2-03 migrator write-back: replace the whole set with a
     * sanitized (canonical, deduped, capped) set. Additive — key unchanged.
     */
    suspend fun replaceWorldClockZones(zones: Set<String>) {
        val capped = zones.take(24).toSet()
        dataStore.edit { it[WORLD_CLOCK_ZONES] = capped }
    }
    
    suspend fun setTimerKeepScreenOn(enabled: Boolean) { dataStore.edit { it[TIMER_KEEP_SCREEN_ON] = enabled } }
    suspend fun setStopwatchKeepScreenOn(enabled: Boolean) { dataStore.edit { it[STOPWATCH_KEEP_SCREEN_ON] = enabled } }
    suspend fun setStopwatchShowMs(enabled: Boolean) { dataStore.edit { it[STOPWATCH_SHOW_MS] = enabled } }
    suspend fun setTimerShowMs(enabled: Boolean) { dataStore.edit { it[TIMER_SHOW_MS] = enabled } }
    suspend fun setTimerShowStatusPill(enabled: Boolean) { dataStore.edit { it[TIMER_SHOW_STATUS_PILL] = enabled } }
    suspend fun setPomodoroShowStatusPill(enabled: Boolean) { dataStore.edit { it[POMODORO_SHOW_STATUS_PILL] = enabled } }
    suspend fun setStopwatchShowStatusPill(enabled: Boolean) { dataStore.edit { it[STOPWATCH_SHOW_STATUS_PILL] = enabled } }

    /**
     * Persist stopwatch survival state (S-P0-01). [lapsJson] must already be capped
     * (see [serializeStopwatchLaps]); stored as-is.
     */
    suspend fun saveStopwatchState(
        baseElapsed: Long,
        accumulated: Long,
        running: Boolean,
        lapsJson: String,
    ) {
        dataStore.edit {
            it[STOPWATCH_BASE_ELAPSED] = baseElapsed
            it[STOPWATCH_ACCUMULATED] = accumulated.coerceAtLeast(0L)
            it[STOPWATCH_RUNNING] = running
            it[STOPWATCH_LAPS_JSON] = lapsJson
        }
    }

    /** Clear running state (reset). Keeps STOPWATCH_SHOW_MS display preference. */
    suspend fun clearStopwatchState() {
        dataStore.edit {
            it[STOPWATCH_BASE_ELAPSED] = 0L
            it[STOPWATCH_ACCUMULATED] = 0L
            it[STOPWATCH_RUNNING] = false
            it[STOPWATCH_LAPS_JSON] = ""
        }
    }

    /** Serialize laps newest-first, capped to [STOPWATCH_MAX_LAPS] (DataStore bloat guard). */
    fun serializeStopwatchLaps(laps: List<Long>): String {
        if (laps.isEmpty()) return ""
        return laps.take(STOPWATCH_MAX_LAPS).joinToString(",")
    }

    /** Parse laps serialized by [serializeStopwatchLaps]; corrupt entries are dropped. */
    fun parseStopwatchLaps(json: String): List<Long> {
        if (json.isBlank()) return emptyList()
        return try {
            json.split(",")
                .take(STOPWATCH_MAX_LAPS)
                .mapNotNull { it.trim().toLongOrNull()?.takeIf { v -> v >= 0L } }
        } catch (_: Exception) {
            emptyList()
        }
    }
    suspend fun setTimerGradualVolume(enabled: Boolean) { dataStore.edit { it[TIMER_GRADUAL_VOLUME] = enabled } }
    suspend fun setPomodoroGradualVolume(enabled: Boolean) { dataStore.edit { it[POMODORO_GRADUAL_VOLUME] = enabled } }

    suspend fun setDashboardView(view: String) { dataStore.edit { it[DASHBOARD_VIEW] = view } }
    suspend fun togglePinnedTool(route: String) {
        dataStore.edit { pref ->
            val current = pref[PINNED_TOOLS] ?: emptySet()
            pref[PINNED_TOOLS] = if (current.contains(route)) current - route else current + route
        }
    }

    suspend fun addRecentTool(route: String) {
        if (route.isBlank()) return
        dataStore.edit { pref ->
            val current = pref[RECENT_TOOLS] ?: emptySet()
            val timestamp = System.currentTimeMillis()
            val retained = current.asSequence()
                .mapNotNull { entry ->
                    val parts = entry.split(":", limit = 2)
                    val ts = parts.getOrNull(0)?.toLongOrNull()
                    val r = parts.getOrNull(1)
                    if (ts != null && !r.isNullOrBlank() && r != route) ts to r else null
                }
                .sortedByDescending { it.first }
                .take(31)
                .map { "${it.first}:${it.second}" }
                .toSet()
            pref[RECENT_TOOLS] = retained + "$timestamp:$route"
        }
    }

    suspend fun getRecentToolsRawOnce(): Set<String> = dataStore.data.first()[RECENT_TOOLS] ?: emptySet()

    suspend fun restoreRecentToolsRaw(entries: Collection<String>, rows: Int? = null) {
        dataStore.edit { pref ->
            if (entries.isNotEmpty()) {
                val merged = linkedMapOf<String, Long>()
                val existing = pref[RECENT_TOOLS] ?: emptySet()
                (existing + entries).forEach { raw ->
                    val parts = raw.split(":", limit = 2)
                    val ts = parts.getOrNull(0)?.toLongOrNull() ?: return@forEach
                    val route = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return@forEach
                    val prev = merged[route]
                    if (prev == null || ts > prev) {
                        merged[route] = ts
                    }
                }
                pref[RECENT_TOOLS] = merged.entries
                    .sortedByDescending { it.value }
                    .take(32)
                    .map { "${it.value}:${it.key}" }
                    .toSet()
            }
            if (rows != null) {
                pref[RECENT_TOOLS_ROWS] = rows.coerceIn(1, 4)
            }
        }
    }
    
    suspend fun setShowRecentTools(enabled: Boolean) { dataStore.edit { it[SHOW_RECENT_TOOLS] = enabled } }
    suspend fun setRecentToolsRows(rows: Int) { dataStore.edit { it[RECENT_TOOLS_ROWS] = rows.coerceIn(1, 4) } }
    suspend fun setShowQuickNotes(enabled: Boolean) { dataStore.edit { it[SHOW_QUICK_NOTES] = enabled } }
    suspend fun setShowDashboardStats(enabled: Boolean) { dataStore.edit { it[SHOW_DASHBOARD_STATS] = enabled } }

    // Notification setters
    suspend fun setNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setNotificationVaultEnabled(enabled: Boolean) { dataStore.edit { it[NOTIFICATION_VAULT_ENABLED] = enabled } }
    suspend fun setBackgroundNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[BACKGROUND_NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setWhisperNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[WHISPER_NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setOfflinePopupEnabled(enabled: Boolean) { dataStore.edit { it[OFFLINE_POPUP_ENABLED] = enabled } }
    suspend fun setStepNotifications(enabled: Boolean) { dataStore.edit { it[STEP_NOTIFICATIONS] = enabled } }
    suspend fun setTimerNotifications(enabled: Boolean) { dataStore.edit { it[TIMER_NOTIFICATIONS] = enabled } }
    suspend fun setVoiceRecordNotifications(enabled: Boolean) { dataStore.edit { it[VOICE_RECORD_NOTIFICATIONS] = enabled } }
    suspend fun setMusicNotifications(enabled: Boolean) { dataStore.edit { it[MUSIC_NOTIFICATIONS] = enabled } }
    suspend fun setFileConversionNotifications(enabled: Boolean) { dataStore.edit { it[FILE_CONVERSION_NOTIFICATIONS] = enabled } }
    suspend fun setAppUpdateNotifications(enabled: Boolean) { dataStore.edit { it[APP_UPDATE_NOTIFICATIONS] = enabled } }
    suspend fun setTaskReminderNotifications(enabled: Boolean) { dataStore.edit { it[TASK_REMINDER_NOTIFICATIONS] = enabled } }
    // D-P2-02: persist Todo categories (cap 24, trimmed, non-blank) + last used.
    suspend fun addTaskCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { prefs ->
            val current = prefs[TASK_CATEGORIES]
                ?: setOf("Personal", "Dev", "Science", "Shopping", "Fitness", "Work")
            if (current.contains(trimmed) || current.size >= 24) return@edit
            prefs[TASK_CATEGORIES] = current + trimmed
        }
    }
    suspend fun removeTaskCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty() || trimmed == "Personal") return
        dataStore.edit { prefs ->
            val current = prefs[TASK_CATEGORIES]
                ?: setOf("Personal", "Dev", "Science", "Shopping", "Fitness", "Work")
            if (!current.contains(trimmed) || current.size <= 1) return@edit
            prefs[TASK_CATEGORIES] = current - trimmed
            if (prefs[TASK_LAST_CATEGORY] == trimmed) {
                prefs[TASK_LAST_CATEGORY] = "Personal"
            }
        }
    }
    suspend fun setTaskLastCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        dataStore.edit { it[TASK_LAST_CATEGORY] = trimmed }
    }
    suspend fun setEventReminderNotifications(enabled: Boolean) { dataStore.edit { it[EVENT_REMINDER_NOTIFICATIONS] = enabled } }
    suspend fun setPomodoroNotifications(enabled: Boolean) { dataStore.edit { it[POMODORO_NOTIFICATIONS] = enabled } }
    suspend fun setBackupNotifications(enabled: Boolean) { dataStore.edit { it[BACKUP_NOTIFICATIONS] = enabled } }
    suspend fun setFlashlightNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[FLASHLIGHT_NOTIFICATIONS] = enabled } }
    suspend fun setKaraokeEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_ENABLED] = enabled } }
    suspend fun setNotificationRetentionDays(days: Int) { dataStore.edit { it[NOTIFICATION_RETENTION_DAYS] = days } }
    suspend fun addHiddenNotificationApp(packageName: String) { dataStore.edit { it[HIDDEN_NOTIFICATION_APPS] = (it[HIDDEN_NOTIFICATION_APPS] ?: emptySet()) + packageName } }
    suspend fun removeHiddenNotificationApp(packageName: String) { dataStore.edit { it[HIDDEN_NOTIFICATION_APPS] = (it[HIDDEN_NOTIFICATION_APPS] ?: emptySet()) - packageName } }
    suspend fun setNotificationCategories(categories: Set<String>) { dataStore.edit { it[CUSTOM_NOTIFICATION_CATEGORIES] = categories } }
    suspend fun setAppCategoryMapping(packageName: String, category: String) {
        dataStore.edit { pref ->
            val current = pref[APP_CATEGORY_MAPPINGS] ?: emptySet()
            val filtered = current.filterNot { it.startsWith("$packageName:") }.toSet()
            pref[APP_CATEGORY_MAPPINGS] = filtered + "$packageName:$category"
        }
    }

    suspend fun removeAppCategoryMapping(packageName: String) {
        dataStore.edit { pref ->
            val current = pref[APP_CATEGORY_MAPPINGS] ?: emptySet()
            pref[APP_CATEGORY_MAPPINGS] = current.filterNot { it.startsWith("$packageName:") }.toSet()
        }
    }

    suspend fun setAppNameMapping(packageName: String, customName: String) {
        dataStore.edit { pref ->
            val current = pref[APP_NAME_MAPPINGS] ?: emptySet()
            val filtered = current.filterNot { it.startsWith("$packageName:") }.toSet()
            pref[APP_NAME_MAPPINGS] = filtered + "$packageName:$customName"
        }
    }

    suspend fun removeAppNameMapping(packageName: String) {
        dataStore.edit { pref ->
            val current = pref[APP_NAME_MAPPINGS] ?: emptySet()
            pref[APP_NAME_MAPPINGS] = current.filterNot { it.startsWith("$packageName:") }.toSet()
        }
    }

    suspend fun clearFocusMappings() {
        dataStore.edit { pref ->
            pref.remove(APP_CATEGORY_MAPPINGS)
            pref.remove(FOCUS_MANUALLY_BLOCKED_PACKAGES)
            pref.remove(APP_NAME_MAPPINGS)
        }
    }

    // Pomodoro Setters — P-P2-05: coerce at write so legacy 0 / overflow never persists.
    suspend fun setPomodoroWorkMinutes(minutes: Int) { dataStore.edit { it[POMODORO_WORK_MINUTES] = minutes.coerceIn(1, 60) } }
    suspend fun setPomodoroShortBreakMinutes(minutes: Int) { dataStore.edit { it[POMODORO_SHORT_BREAK_MINUTES] = minutes.coerceIn(1, 15) } }
    suspend fun setPomodoroLongBreakMinutes(minutes: Int) { dataStore.edit { it[POMODORO_LONG_BREAK_MINUTES] = minutes.coerceIn(5, 45) } }
    suspend fun setPomodoroAutoStart(enabled: Boolean) { dataStore.edit { it[POMODORO_AUTO_START] = enabled } }
    suspend fun setPomodoroKeepScreenOn(enabled: Boolean) { dataStore.edit { it[POMODORO_KEEP_SCREEN_ON] = enabled } }
    suspend fun setPomodoroSessionsGoal(goal: Int) { dataStore.edit { it[POMODORO_SESSIONS_GOAL] = goal.coerceIn(1, 12) } }
    suspend fun setPomodoroSessionsCompleted(completed: Int) { dataStore.edit { it[POMODORO_SESSIONS_COMPLETED] = completed.coerceAtLeast(0).coerceAtMost(999) } }
    /**
     * Atomic WORK-session increment. [baseCount] MUST be the count BEFORE this
     * finish (pre-increment value, NOT the optimistic +1). Inside ONE edit
     * transaction takes max(baseCount, persisted) + 1 so a finish racing a slow
     * boot-time load can never clobber a real count back to 1. Returns the
     * authoritative count. Never blocks the caller.
     */
    suspend fun addPomodoroSessionCompleted(baseCount: Int): Int {
        val safeBase = baseCount.coerceIn(0, 999)
        var next = (safeBase + 1).coerceIn(0, 999)
        dataStore.edit { prefs ->
            val persisted = try {
                prefs[POMODORO_SESSIONS_COMPLETED] ?: 0
            } catch (_: ClassCastException) {
                // Legacy string payload — never drop it, migrate forward.
                (prefs[stringPreferencesKey("pomodoro_sessions_completed")]?.toIntOrNull()) ?: 0
            } catch (_: Exception) { 0 }
            next = (maxOf(safeBase, persisted) + 1).coerceIn(0, 999)
            prefs[POMODORO_SESSIONS_COMPLETED] = next
        }
        return next
    }
    suspend fun setPomodoroRingtoneUri(uri: String) { 
        dataStore.edit { 
            if (uri.isBlank() || uri == defaultAlarmUri) it.remove(POMODORO_RINGTONE_URI) else it[POMODORO_RINGTONE_URI] = uri 
        } 
    }
    suspend fun setPomodoroShowQuotes(enabled: Boolean) { dataStore.edit { it[POMODORO_SHOW_QUOTES] = enabled } }
    suspend fun setPomodoroQuotes(quotes: String) { dataStore.edit { it[POMODORO_QUOTES] = quotes } }

    /** Atomic persist for Pomodoro run state (elapsedRealtime). Never persist remaining alone. */
    suspend fun savePomodoroState(
        endElapsed: Long,
        mode: String,
        running: Boolean,
        remainingMs: Long = 0L,
        saveWallMs: Long = 0L,
    ) {
        dataStore.edit { prefs ->
            prefs[POMODORO_END_ELAPSED] = endElapsed
            prefs[POMODORO_MODE] = mode
            prefs[POMODORO_RUNNING] = running
            prefs[POMODORO_REMAINING_MS] = remainingMs.coerceAtLeast(0L)
            prefs[POMODORO_SAVE_WALL_MS] = saveWallMs
        }
    }

    suspend fun clearPomodoroRunState() {
        dataStore.edit { prefs ->
            prefs[POMODORO_END_ELAPSED] = 0L
            prefs[POMODORO_RUNNING] = false
            prefs[POMODORO_REMAINING_MS] = 0L
        }
    }

    suspend fun setCustomRingtoneEnabled(enabled: Boolean) { dataStore.edit { it[CUSTOM_RINGTONE_ENABLED] = enabled } }
    suspend fun setCustomRingtoneUri(uri: String?) {
        dataStore.edit { 
            if (uri == null) it.remove(CUSTOM_RINGTONE_URI) else it[CUSTOM_RINGTONE_URI] = uri
        }
    }

    // Widget setters
    suspend fun setWidgetBackgroundColor(color: Int) { dataStore.edit { it[WIDGET_BACKGROUND_COLOR] = color } }
    suspend fun setWidgetAccentColor(color: Int) { dataStore.edit { it[WIDGET_ACCENT_COLOR] = color } }
    @Deprecated("App widgets are always opaque now. Per-widget opacity lives in Living Frames.")
    suspend fun setWidgetOpacity(opacity: Float) { dataStore.edit { it[WIDGET_OPACITY] = opacity.coerceIn(0f, 1f) } }
    suspend fun setAppWidgetsEnabled(enabled: Boolean) { dataStore.edit { it[APP_WIDGETS_ENABLED] = enabled } }
    suspend fun setWidgetFollowDynamic(enabled: Boolean) { dataStore.edit { it[WIDGET_FOLLOW_DYNAMIC] = enabled } }
    suspend fun setWidgetShowArt(enabled: Boolean) { dataStore.edit { it[WIDGET_SHOW_ART] = enabled } }
    suspend fun setWidgetShowQueue(enabled: Boolean) { dataStore.edit { it[WIDGET_SHOW_QUEUE] = enabled } }
    suspend fun setWidgetScreenGoalMins(mins: Int) { dataStore.edit { it[WIDGET_SCREEN_GOAL_MINS] = mins.coerceIn(60, 720) } }
    suspend fun setWidgetToolbarSlots(slots: Set<String>) { dataStore.edit { it[WIDGET_TOOLBAR_SLOTS] = slots.take(4).toSet() } }
    suspend fun setWidgetTapAction(action: String) { dataStore.edit { it[WIDGET_TAP_ACTION] = action } }
    suspend fun setWidgetHaptics(enabled: Boolean) { dataStore.edit { it[WIDGET_HAPTICS] = enabled } }

    // New Setters
    suspend fun setHapticFeedback(enabled: Boolean) { dataStore.edit { it[HAPTIC_FEEDBACK] = enabled } }
    suspend fun setHapticIntensity(intensity: Float) {
        dataStore.edit { it[HAPTIC_INTENSITY] = HapticMapping.coerceIntensity(intensity) }
    }
    suspend fun setShowQibla(enabled: Boolean) { dataStore.edit { it[SHOW_QIBLA] = enabled } }

    // Music Setters
    suspend fun setMusicAudioFocus(enabled: Boolean) { dataStore.edit { it[MUSIC_AUDIO_FOCUS] = enabled } }
    suspend fun setMusicAudioFocusDucking(enabled: Boolean) { dataStore.edit { it[MUSIC_AUDIO_FOCUS_DUCKING] = enabled } }
    suspend fun setMusicShakeToSkip(enabled: Boolean) { dataStore.edit { it[MUSIC_SHAKE_TO_SKIP] = enabled } }
    suspend fun setMusicShakeSensitivity(sensitivity: Float) { dataStore.edit { it[MUSIC_SHAKE_SENSITIVITY] = sensitivity } }
    suspend fun setMusicPlaybackSpeed(speed: Float) { dataStore.edit { it[MUSIC_PLAYBACK_SPEED] = speed } }
    suspend fun setMusicEqualizerPreset(preset: String) { dataStore.edit { it[MUSIC_EQUALIZER_PRESET] = preset } }
    suspend fun setShowMusicVisualizer(enabled: Boolean) { dataStore.edit { it[SHOW_MUSIC_VISUALIZER] = enabled } }
    suspend fun setMusicArtShape(shape: String) { dataStore.edit { it[MUSIC_ART_SHAPE] = shape } }
    suspend fun setMusicRotationEnabled(enabled: Boolean) { dataStore.edit { it[MUSIC_ROTATION_ENABLED] = enabled } }
    suspend fun setMusicPipEnabled(enabled: Boolean) { dataStore.edit { it[MUSIC_PIP_ENABLED] = enabled } }
    suspend fun setMusicAiEnabled(enabled: Boolean) { dataStore.edit { it[MUSIC_AI_ENABLED] = enabled } }
    suspend fun setMusicKeepScreenOnLyrics(enabled: Boolean) { dataStore.edit { it[MUSIC_KEEP_SCREEN_ON_LYRICS] = enabled } }
    suspend fun setMusicLyricsLayout(layout: String) { dataStore.edit { it[MUSIC_LYRICS_LAYOUT] = layout } }
    suspend fun setMusicLyricsSeekEnabled(enabled: Boolean) { dataStore.edit { it[MUSIC_LYRICS_SEEK_ENABLED] = enabled } }
    suspend fun setMusicLyricsFont(font: String) { dataStore.edit { it[MUSIC_LYRICS_FONT] = font } }
    suspend fun setMusicLyricsAlwaysSync(enabled: Boolean) { dataStore.edit { it[MUSIC_LYRICS_ALWAYS_SYNC] = enabled } }
    suspend fun setMusicLyricsWordSyncEnabled(enabled: Boolean) { dataStore.edit { it[MUSIC_LYRICS_WORD_SYNC_ENABLED] = enabled } }
    suspend fun setKaraokeWordSyncEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_WORD_SYNC_ENABLED] = enabled } }
    suspend fun setKaraokeSingConfidentlyEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_SING_CONFIDENTLY_ENABLED] = enabled } }
    suspend fun setKaraokeSingConfidentlyMode(mode: String) {
        dataStore.edit {
            it[KARAOKE_SING_CONFIDENTLY_MODE] = mode
            // Keep legacy boolean in sync so older code reading it still works.
            it[KARAOKE_SING_CONFIDENTLY_ENABLED] = (mode != "OFF")
        }
    }
    suspend fun setKaraokeSpeechCorrectionEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_SPEECH_CORRECTION_ENABLED] = enabled } }
    suspend fun setKaraokeQuickSingEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_QUICK_SING_ENABLED] = enabled } }
    suspend fun setKaraokeAutoRecordEnabled(enabled: Boolean) { dataStore.edit { it[KARAOKE_AUTO_RECORD_ENABLED] = enabled } }
    suspend fun setMusicVisualizerSensitivity(sensitivity: Float) { dataStore.edit { it[MUSIC_VISUALIZER_SENSITIVITY] = sensitivity } }
    suspend fun setMusicVisualizerAutoSensitivity(enabled: Boolean) { dataStore.edit { it[MUSIC_VISUALIZER_AUTO_SENSITIVITY] = enabled } }
    suspend fun setMusicSleepTimerLastCustomMinutes(minutes: Int) { dataStore.edit { it[MUSIC_SLEEP_TIMER_LAST_CUSTOM_MINUTES] = minutes } }
    suspend fun setMusicLastPlayedState(
        uri: String?,
        position: Long,
        queue: String? = null,
        stableId: String? = null,
        sourceUrl: String? = null,
        repeatMode: Int? = null,
        shuffleModeEnabled: Boolean? = null,
        sleepDeadlineEpochMs: Long? = null
    ) {
        // E2 v2: ONE edit for the whole checkpoint. Null triple parts remove
        // their key (the current track genuinely has none); null repeat/shuffle/
        // sleep params leave the stored value untouched so legacy callers and
        // the VM-owned sleep deadline are never clobbered by a checkpoint.
        dataStore.edit {
            if (uri == null) it.remove(MUSIC_LAST_PLAYED_URI) else it[MUSIC_LAST_PLAYED_URI] = uri
            it[MUSIC_LAST_PLAYED_POSITION] = position
            if (queue == null) it.remove(MUSIC_LAST_PLAYED_QUEUE) else it[MUSIC_LAST_PLAYED_QUEUE] = queue
            if (stableId == null) it.remove(MUSIC_LAST_PLAYED_STABLE_ID) else it[MUSIC_LAST_PLAYED_STABLE_ID] = stableId
            if (sourceUrl == null) it.remove(MUSIC_LAST_PLAYED_SOURCE_URL) else it[MUSIC_LAST_PLAYED_SOURCE_URL] = sourceUrl
            repeatMode?.let { mode -> it[MUSIC_REPEAT_MODE] = mode }
            shuffleModeEnabled?.let { enabled -> it[MUSIC_SHUFFLE_MODE_ENABLED] = enabled }
            sleepDeadlineEpochMs?.let { deadline -> it[MUSIC_SLEEP_DEADLINE_EPOCH_MS] = deadline }
        }
    }
    suspend fun setMusicPlaybackModes(repeatMode: Int, shuffleModeEnabled: Boolean) {
        dataStore.edit {
            it[MUSIC_REPEAT_MODE] = repeatMode
            it[MUSIC_SHUFFLE_MODE_ENABLED] = shuffleModeEnabled
        }
    }
    suspend fun setMusicSleepDeadlineEpochMs(deadlineEpochMs: Long) {
        dataStore.edit { it[MUSIC_SLEEP_DEADLINE_EPOCH_MS] = deadlineEpochMs.coerceAtLeast(0L) }
    }
    suspend fun setMusicCustomEqualizer(data: String) { dataStore.edit { it[MUSIC_CUSTOM_EQUALIZER] = data } }

    suspend fun setPerformanceMode(enabled: Boolean) { dataStore.edit { it[PERFORMANCE_MODE] = enabled } }
    suspend fun setShowTopAppBarDescriptions(enabled: Boolean) { dataStore.edit { it[SHOW_TOP_APP_BAR_DESCRIPTIONS] = enabled } }
    suspend fun setAdaptiveTextFonts(enabled: Boolean) { dataStore.edit { it[ADAPTIVE_TEXT_FONTS] = enabled } }

    // ── Liquid Glass mode ───────────────────────────────────────────────────
    private val LIQUID_GLASS_MODE = booleanPreferencesKey("liquid_glass_mode_enabled")
    val liquidGlassModeEnabled: Flow<Boolean> = dataStore.data.map { it[LIQUID_GLASS_MODE] ?: false }
    suspend fun setLiquidGlassModeEnabled(enabled: Boolean) { dataStore.edit { it[LIQUID_GLASS_MODE] = enabled } }

    private val LIQUID_GLASS_BLUR_RADIUS = floatPreferencesKey("liquid_glass_blur_radius")
    val liquidGlassBlurRadius: Flow<Float> = dataStore.data.map { it.glassBlurRadiusDp() }
    suspend fun setLiquidGlassBlurRadius(radius: Float) { dataStore.edit { it[LIQUID_GLASS_BLUR_RADIUS] = radius } }

    private val LIQUID_GLASS_TINT_ALPHA = floatPreferencesKey("liquid_glass_tint_alpha")
    val liquidGlassTintAlpha: Flow<Float> = dataStore.data.map { it.glassTintAlpha() }
    suspend fun setLiquidGlassTintAlpha(alpha: Float) { dataStore.edit { it[LIQUID_GLASS_TINT_ALPHA] = alpha } }

    private val LIQUID_GLASS_REFRACTION = floatPreferencesKey("liquid_glass_refraction")
    val liquidGlassRefraction: Flow<Float> = dataStore.data.map { it.glassRefractionDp() }
    suspend fun setLiquidGlassRefraction(refraction: Float) { dataStore.edit { it[LIQUID_GLASS_REFRACTION] = refraction } }

    private val LIQUID_GLASS_DISABLED_ICON_IDS = stringSetPreferencesKey("liquid_glass_disabled_icon_ids")
    val liquidGlassDisabledIconIds: Flow<Set<String>> = dataStore.data.map { it[LIQUID_GLASS_DISABLED_ICON_IDS] ?: emptySet() }
    suspend fun toggleLiquidGlassIcon(iconId: String) {
        dataStore.edit {
            val current = it[LIQUID_GLASS_DISABLED_ICON_IDS] ?: emptySet()
            if (iconId in current) {
                it[LIQUID_GLASS_DISABLED_ICON_IDS] = current - iconId
            } else {
                it[LIQUID_GLASS_DISABLED_ICON_IDS] = current + iconId
            }
        }
    }

    suspend fun setStepCounterEnabled(enabled: Boolean) { dataStore.edit { it[STEP_COUNTER_ENABLED] = enabled } }
    suspend fun setHealthConnectSyncEnabled(enabled: Boolean) { dataStore.edit { it[HEALTH_CONNECT_SYNC_ENABLED] = enabled } }
    suspend fun setHealthConnectLastSyncedDay(day: String) { dataStore.edit { it[HEALTH_CONNECT_LAST_SYNCED_DAY] = day } }
    suspend fun setStepHistoryRetention(retention: String) { dataStore.edit { it[STEP_HISTORY_RETENTION] = retention } }
    suspend fun setAiFitnessAgentEnabled(enabled: Boolean) { dataStore.edit { it[AI_FITNESS_AGENT_ENABLED] = enabled } }
    suspend fun setAiFitnessAgentProvider(provider: String) { dataStore.edit { it[AI_FITNESS_AGENT_PROVIDER] = provider } }
    suspend fun setAiFitnessAgentModel(model: String) { dataStore.edit { it[AI_FITNESS_AGENT_MODEL] = model } }
    suspend fun setAiFitnessAgentTone(tone: String) { dataStore.edit { it[AI_FITNESS_AGENT_TONE] = tone } }
    suspend fun setAiFitnessAgentMood(mood: String) { dataStore.edit { it[AI_FITNESS_AGENT_MOOD] = mood } }
    suspend fun setAiFitnessAgentStyle(style: String) { dataStore.edit { it[AI_FITNESS_AGENT_STYLE] = style } }
    suspend fun setStepLengthCm(length: Int) { dataStore.edit { it[STEP_LENGTH_CM] = length } }
    suspend fun setCaloriesPer1000Steps(calories: Int) { dataStore.edit { it[CALORIES_PER_1000_STEPS] = calories } }
    suspend fun setMeasurementSystem(system: String) { dataStore.edit { it[MEASUREMENT_SYSTEM] = system } }
    suspend fun setStepUseGps(enabled: Boolean) { dataStore.edit { it[STEP_USE_GPS] = enabled } }
    suspend fun setStepBatterySave(enabled: Boolean) { dataStore.edit { it[STEP_BATTERY_SAVE] = enabled } }
    suspend fun setStepSensitivity(sensitivity: Int) { dataStore.edit { it[STEP_SENSITIVITY] = sensitivity } }
    suspend fun setStepEngineMode(mode: String) { dataStore.edit { it[STEP_ENGINE_MODE] = mode } }
    suspend fun setLastOsStepCount(count: Long) { dataStore.edit { it[LAST_OS_STEP_COUNT] = count } }
    suspend fun setStepSession(base: Long, forwarded: Long, date: String) {
        dataStore.edit {
            it[STEP_SESSION_BASE] = base
            it[STEP_SESSION_FORWARDED] = forwarded
            it[STEP_SESSION_DATE] = date
        }
    }

    suspend fun setShowToolzPill(enabled: Boolean) { dataStore.edit { it[SHOW_TOOLZ_PILL] = enabled } }
    suspend fun setFillThePillEnabled(enabled: Boolean) { dataStore.edit { it[FILL_THE_PILL_ENABLED] = enabled } }
    suspend fun setPillTodoEnabled(enabled: Boolean) { dataStore.edit { it[PILL_TODO_ENABLED] = enabled } }
    suspend fun setPillFocusEnabled(enabled: Boolean) { dataStore.edit { it[PILL_FOCUS_ENABLED] = enabled } }
    suspend fun setPillMusicEnabled(enabled: Boolean) { dataStore.edit { it[PILL_MUSIC_ENABLED] = enabled } }
    suspend fun setPillTimerEnabled(enabled: Boolean) { dataStore.edit { it[PILL_TIMER_ENABLED] = enabled } }
    suspend fun setPillStopwatchEnabled(enabled: Boolean) { dataStore.edit { it[PILL_STOPWATCH_ENABLED] = enabled } }
    suspend fun setPillPomodoroEnabled(enabled: Boolean) { dataStore.edit { it[PILL_POMODORO_ENABLED] = enabled } }
    suspend fun setPillStepsEnabled(enabled: Boolean) { dataStore.edit { it[PILL_STEPS_ENABLED] = enabled } }
    suspend fun setPillRecorderEnabled(enabled: Boolean) { dataStore.edit { it[PILL_RECORDER_ENABLED] = enabled } }
    suspend fun setPillCaffeinateEnabled(enabled: Boolean) { dataStore.edit { it[PILL_CAFFEINATE_ENABLED] = enabled } }
    suspend fun setPillFlashlightEnabled(enabled: Boolean) { dataStore.edit { it[PILL_FLASHLIGHT_ENABLED] = enabled } }
    suspend fun setPillCatalogDownloadEnabled(enabled: Boolean) { dataStore.edit { it[PILL_CATALOG_DOWNLOAD_ENABLED] = enabled } }
    suspend fun setBackupFrequency(freq: String) { dataStore.edit { it[BACKUP_FREQUENCY] = freq } }
    suspend fun setAutoBackupCustomDays(days: Int) { dataStore.edit { it[AUTO_BACKUP_CUSTOM_DAYS] = days } }

    suspend fun setUserName(name: String) { dataStore.edit { it[USER_NAME] = name } }
    suspend fun setOnboardingCompleted(completed: Boolean) { dataStore.edit { it[ONBOARDING_COMPLETED] = completed } }
    suspend fun setAppLanguage(lang: String) { dataStore.edit { it[APP_LANGUAGE] = lang } }
    suspend fun setCatalogOnboardingCompleted(completed: Boolean) { dataStore.edit { it[CATALOG_ONBOARDING_COMPLETED] = completed } }
    suspend fun setWhisperBetaWarningShown(shown: Boolean) { dataStore.edit { it[WHISPER_BETA_WARNING_SHOWN] = shown } }
    suspend fun setWhisperOnboardingShown(shown: Boolean) { dataStore.edit { it[WHISPER_ONBOARDING_SHOWN] = shown } }
    suspend fun setWhisperScreenshotBypass(bypass: Boolean) { dataStore.edit { it[WHISPER_SCREENSHOT_BYPASS] = bypass } }
    suspend fun setShowCatalogBetaCard(show: Boolean) { dataStore.edit { it[SHOW_CATALOG_BETA_CARD] = show } }
    suspend fun setActiveDownloadJson(json: String?) {
        dataStore.edit {
            if (json == null) it.remove(ACTIVE_DOWNLOAD_JSON) else it[ACTIVE_DOWNLOAD_JSON] = json
        }
    }

    suspend fun setDownloadFormat(format: String) { dataStore.edit { it[DOWNLOAD_FORMAT] = format } }
    suspend fun setDownloadQuality(quality: String) { dataStore.edit { it[DOWNLOAD_QUALITY] = quality } }
    suspend fun setCatalogStreamQuality(quality: String) { dataStore.edit { it[CATALOG_STREAM_QUALITY] = quality } }
    suspend fun setMusicCacheSizeMb(mb: Int) { dataStore.edit { it[MUSIC_CACHE_SIZE_MB] = mb.coerceIn(0, 500) } }
    suspend fun setMusicDownloadedOnlyFilter(enabled: Boolean) { dataStore.edit { it[MUSIC_DOWNLOADED_ONLY_FILTER] = enabled } }
    suspend fun setMusicSortOrder(order: String) { dataStore.edit { it[MUSIC_SORT_ORDER] = order } }
    suspend fun setMusicHideNonMusicAudio(hide: Boolean) { dataStore.edit { it[MUSIC_HIDE_NON_MUSIC_AUDIO] = hide } }
    suspend fun setMusicVisualizerStyle(style: String) { dataStore.edit { it[MUSIC_VISUALIZER_STYLE] = style } }
    suspend fun setMusicVisualizerSmoothing(smoothing: String) { dataStore.edit { it[MUSIC_VISUALIZER_SMOOTHING] = smoothing } }
    suspend fun setMusicDownloadTasksJson(json: String?) {
        dataStore.edit {
            if (json == null) it.remove(MUSIC_DOWNLOAD_TASKS_JSON)
            else it[MUSIC_DOWNLOAD_TASKS_JSON] = json
        }
    }
    suspend fun setMusicLibraryHasTracks(hasTracks: Boolean) { dataStore.edit { it[MUSIC_LIBRARY_HAS_TRACKS] = hasTracks } }

    suspend fun setLastTimerDuration(hours: Int, minutes: Int, seconds: Int) {
        dataStore.edit {
            it[LAST_TIMER_HOURS] = hours.coerceIn(0, 99)
            it[LAST_TIMER_MINUTES] = minutes.coerceIn(0, 59)
            it[LAST_TIMER_SECONDS] = seconds.coerceIn(0, 59)
        }
    }

    /** Compat: legacy min/sec callers (hours = 0). */
    suspend fun setLastTimerDuration(minutes: Int, seconds: Int) {
        setLastTimerDuration(0, minutes, seconds)
    }

    suspend fun recordTimerUsage(hours: Int, minutes: Int, seconds: Int) {
        val key = "${hours.coerceIn(0, 99)}:${minutes.coerceIn(0, 59)}:${seconds.coerceIn(0, 59)}"
        dataStore.edit { prefs ->
            val json = prefs[TIMER_HISTORY] ?: "{}"
            val history = parseTimerHistoryJson(json).toMutableMap()
            history[key] = (history[key] ?: 0) + 1
            // Keep top 20 entries max
            val sorted = history.entries.sortedByDescending { it.value }.take(20)
            val newHistory = sorted.associate { it.key to it.value }
            prefs[TIMER_HISTORY] = serializeTimerHistoryJson(newHistory)
        }
    }

    /** Compat: legacy min/sec callers (hours = 0). */
    suspend fun recordTimerUsage(minutes: Int, seconds: Int) {
        recordTimerUsage(0, minutes, seconds)
    }

    suspend fun updateLockedTimerPreset(index: Int, hours: Int, minutes: Int, seconds: Int) {
        dataStore.edit { prefs ->
            val json = prefs[LOCKED_TIMER_PRESETS] ?: "[]"
            val locked = parseLockedPresetsJson(json).toMutableList()
            
            // Ensure list has enough elements
            while (locked.size <= index) {
                locked.add("")
            }
            
            locked[index] = "${hours.coerceIn(0, 99)}:${minutes.coerceIn(0, 59)}:${seconds.coerceIn(0, 59)}"
            prefs[LOCKED_TIMER_PRESETS] = serializeLockedPresetsJson(locked)
        }
    }

    /** Compat: legacy min/sec callers (hours = 0). */
    suspend fun updateLockedTimerPreset(index: Int, minutes: Int, seconds: Int) {
        updateLockedTimerPreset(index, 0, minutes, seconds)
    }

    /** Atomic persist: endElapsedRealtime + initial + running + repeat. Never persist remaining alone. */
    suspend fun saveTimerState(
        endElapsed: Long,
        initialMs: Long,
        running: Boolean,
        repeat: Boolean,
        remainingMs: Long = 0L,
        saveWallMs: Long = 0L,
    ) {
        dataStore.edit { prefs ->
            prefs[TIMER_END_ELAPSED] = endElapsed
            prefs[TIMER_INITIAL_MS] = initialMs
            prefs[TIMER_RUNNING] = running
            prefs[TIMER_REPEAT] = repeat
            prefs[TIMER_REMAINING_MS] = remainingMs
            prefs[TIMER_SAVE_WALL_MS] = saveWallMs
        }
    }

    suspend fun clearTimerState() {
        dataStore.edit { prefs ->
            prefs[TIMER_END_ELAPSED] = 0L
            prefs[TIMER_INITIAL_MS] = 0L
            prefs[TIMER_RUNNING] = false
        }
    }

    suspend fun setTimerRepeat(enabled: Boolean) {
        dataStore.edit { it[TIMER_REPEAT] = enabled }
    }

    suspend fun setRepeatLastTimer(durationMs: Long) {
        dataStore.edit { it[REPEAT_LAST_TIMER] = durationMs.coerceAtLeast(0L) }
    }

    private fun parseLockedPresetsJson(json: String): List<String> {
        return try {
            val trimmed = json.trim()
            if (trimmed == "[]" || trimmed.isBlank()) return emptyList()
            val content = trimmed.removePrefix("[").removeSuffix("]")
            if (content.isBlank()) return emptyList()
            content.split(",").map { it.trim().removeSurrounding("\"") }
        } catch (e: Exception) {
            emptyList()
        }
    }

    private fun serializeLockedPresetsJson(list: List<String>): String {
        if (list.isEmpty()) return "[]"
        return "[${list.joinToString(",") { "\"$it\"" }}]"
    }

    private fun parseTimerHistoryJson(json: String): Map<String, Int> {
        return try {
            val map = mutableMapOf<String, Int>()
            val trimmed = json.trim()
            if (trimmed == "{}" || trimmed.isBlank()) return emptyMap()
            val entries = trimmed.removePrefix("{").removeSuffix("}")
            if (entries.isBlank()) return emptyMap()
            entries.split(",").forEach { entry ->
                // Keys contain colons ("h:min:sec"), so split on the LAST colon:
                // everything before it is the key, everything after is the count.
                val idx = entry.lastIndexOf(":")
                if (idx > 0) {
                    val k = entry.substring(0, idx).trim().removeSurrounding("\"")
                    val v = entry.substring(idx + 1).trim().removeSuffix("}").toIntOrNull() ?: 0
                    map[k] = v
                }
            }
            map
        } catch (e: Exception) {
            emptyMap()
        }
    }

    private fun serializeTimerHistoryJson(map: Map<String, Int>): String {
        if (map.isEmpty()) return "{}"
        val entries = map.entries.joinToString(",") { kvp -> "\"${kvp.key}\":${kvp.value}" }
        return "{$entries}"
    }

    suspend fun setLastUpdateCheck(timestamp: Long) { dataStore.edit { it[LAST_UPDATE_CHECK] = timestamp } }
    // Toolz News setters
    suspend fun setNewsEnabled(enabled: Boolean) { dataStore.edit { it[NEWS_ENABLED] = enabled } }
    suspend fun setNewsNotificationsEnabled(enabled: Boolean) { dataStore.edit { it[NEWS_NOTIFICATIONS_ENABLED] = enabled } }
    suspend fun setNewsLastSync(timestamp: Long) { dataStore.edit { it[NEWS_LAST_SYNC] = timestamp } }
    suspend fun setNewsFeedVersion(version: Int) { dataStore.edit { it[NEWS_FEED_VERSION] = version } }
    suspend fun setNewsNextTransition(epochMs: Long) { dataStore.edit { it[NEWS_NEXT_TRANSITION] = epochMs } }
    suspend fun setNewsImpressionsJson(json: String) { dataStore.edit { it[NEWS_IMPRESSIONS_JSON] = json } }
    suspend fun setNewsLastShownJson(json: String) { dataStore.edit { it[NEWS_LAST_SHOWN_JSON] = json } }
    suspend fun addNewsDismissed(id: String) {
        dataStore.edit { it[NEWS_DISMISSED_IDS] = ((it[NEWS_DISMISSED_IDS] ?: emptySet()) + id).toList().takeLast(200).toSet() }
    }
    suspend fun setNewsSnoozedJson(json: String) { dataStore.edit { it[NEWS_SNOOZED_JSON] = json } }
    suspend fun setNewsSeenIds(ids: Set<String>) {
        dataStore.edit { it[NEWS_SEEN_IDS] = ids.toList().takeLast(300).joinToString(",") }
    }
    suspend fun addNewsNotified(id: String) {
        dataStore.edit { it[NEWS_NOTIFIED_IDS] = ((it[NEWS_NOTIFIED_IDS] ?: emptySet()) + id).toList().takeLast(200).toSet() }
    }
    suspend fun setDownloadedApkPath(path: String?) {
        dataStore.edit {
            if (path == null) it.remove(DOWNLOADED_APK_PATH) else it[DOWNLOADED_APK_PATH] = path
        }
    }
    suspend fun setAutoUpdateEnabled(enabled: Boolean) { dataStore.edit { it[AUTO_UPDATE_ENABLED] = enabled } }
    
    suspend fun setAvailableUpdate(version: String?, changelog: String?, apkUrl: String?) {
        dataStore.edit { pref ->
            version?.let { pref[UPDATE_AVAILABLE_VERSION] = it } ?: pref.remove(UPDATE_AVAILABLE_VERSION)
            changelog?.let { pref[UPDATE_CHANGELOG] = it } ?: pref.remove(UPDATE_CHANGELOG)
            apkUrl?.let { pref[UPDATE_APK_URL] = it } ?: pref.remove(UPDATE_APK_URL)
        }
    }

    suspend fun setPreferredAbi(abi: String) { dataStore.edit { it[PREFERRED_ABI] = abi } }

    suspend fun setFocusAiCustomInstructions(instructions: String) {
        dataStore.edit { it[FOCUS_AI_CUSTOM_INSTRUCTIONS] = instructions }
    }

    suspend fun setConverterCustomOutputPath(path: String?) {
        dataStore.edit {
            if (path == null) it.remove(CONVERTER_CUSTOM_OUTPUT_PATH) else it[CONVERTER_CUSTOM_OUTPUT_PATH] = path
        }
    }

    suspend fun setPdfAiToolsEnabled(enabled: Boolean) {
        dataStore.edit { it[PDF_AI_TOOLS] = enabled }
    }

    suspend fun setNotepadAiToolsEnabled(enabled: Boolean) {
        dataStore.edit { it[NOTEPAD_AI_TOOLS] = enabled }
    }

    suspend fun setPdfFullscreenTipSeen() {
        dataStore.edit { it[PDF_FULLSCREEN_TIP_SEEN] = true }
    }

    suspend fun setAiSearchEnabled(enabled: Boolean) {
        dataStore.edit { it[AI_SEARCH_ENABLED] = enabled }
    }

    suspend fun setAiSearchChatEnabled(enabled: Boolean) {
        dataStore.edit { it[AI_SEARCH_CHAT_ENABLED] = enabled }
    }

    suspend fun setAiSearchIconVisible(visible: Boolean) {
        dataStore.edit { it[AI_SEARCH_ICON_VISIBLE] = visible }
    }

    suspend fun setAiClipboardMonitoringEnabled(enabled: Boolean) {
        dataStore.edit { it[AI_CLIPBOARD_MONITORING] = enabled }
    }

    suspend fun setClipboardMonitoringEnabled(enabled: Boolean) {
        dataStore.edit { it[CLIPBOARD_MONITORING_ENABLED] = enabled }
    }

    suspend fun setPrivilegedMasterEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_MASTER_ENABLED] = enabled }
    }

    suspend fun setPrivilegedClipboardEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_CLIPBOARD_ENABLED] = enabled }
    }

    suspend fun setPrivilegedPurgeShotEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_PURGESHOT_ENABLED] = enabled }
    }

    suspend fun setPrivilegedCleanerEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_CLEANER_ENABLED] = enabled }
    }

    suspend fun setPrivilegedNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setPrivilegedNetworkEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_NETWORK_ENABLED] = enabled }
    }

    suspend fun setPrivilegedWebToAppEnabled(enabled: Boolean) {
        dataStore.edit { it[PRIV_WEB_TO_APP_ENABLED] = enabled }
    }

    suspend fun setClipboardAiEnabled(enabled: Boolean) {
        dataStore.edit { it[CLIPBOARD_AI_ENABLED] = enabled }
    }

    suspend fun setClipboardRetentionDays(days: Int) {
        dataStore.edit { it[CLIPBOARD_RETENTION_DAYS] = days.coerceIn(0, 365) }
    }

    suspend fun setClipboardExcludeSensitive(enabled: Boolean) {
        dataStore.edit { it[CLIPBOARD_EXCLUDE_SENSITIVE] = enabled }
    }

    suspend fun setClipboardOnboardingSeen(seen: Boolean) {
        dataStore.edit { it[CLIPBOARD_ONBOARDING_SEEN] = seen }
    }

    suspend fun setClipboardBiometricLock(enabled: Boolean) {
        dataStore.edit { it[CLIPBOARD_BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setClipboardItemQuotaMb(mb: Int) {
        dataStore.edit { it[CLIPBOARD_ITEM_QUOTA_MB] = mb.coerceIn(1, 200) }
    }

    suspend fun setClipboardTotalQuotaMb(mb: Int) {
        dataStore.edit { it[CLIPBOARD_TOTAL_QUOTA_MB] = mb.coerceIn(25, 5_000) }
    }

    suspend fun setClipboardMaxEntries(count: Int) {
        dataStore.edit { it[CLIPBOARD_MAX_ENTRIES] = count.coerceIn(50, 5_000) }
    }

    suspend fun setClipboardBackupWarningSeen(seen: Boolean) {
        dataStore.edit { it[CLIPBOARD_BACKUP_WARNING_SEEN] = seen }
    }

    suspend fun setClipboardCaptureScreenshots(enabled: Boolean) {
        dataStore.edit { it[CLIPBOARD_CAPTURE_SCREENSHOTS] = enabled }
    }

    suspend fun addClipboardIngestedScreenshotUri(uri: String) {
        dataStore.edit { preferences ->
            val current = preferences[CLIPBOARD_INGESTED_SCREENSHOT_URIS].orEmpty()
            if (uri in current) return@edit
            val updated = current + uri
            // The scan window is 20 images and the poll window is minutes, so
            // a few hundred entries is far more than enough to dedupe across
            // restarts while keeping the preferences file small.
            preferences[CLIPBOARD_INGESTED_SCREENSHOT_URIS] = if (
                updated.size > SCREENSHOT_DEDUPE_LIMIT
            ) {
                updated.drop(updated.size - SCREENSHOT_DEDUPE_LIMIT).toSet()
            } else {
                updated
            }
        }
    }

    suspend fun setLastCryptoAlgorithm(algorithm: String) {
        dataStore.edit { it[CRYPTO_LAST_ALGORITHM] = algorithm }
    }

    suspend fun setOfflineModeEnabled(enabled: Boolean) {
        dataStore.edit { it[OFFLINE_MODE_ENABLED] = enabled }
    }

    suspend fun setAutoOfflineEnabled(enabled: Boolean) {
        dataStore.edit { it[AUTO_OFFLINE_ENABLED] = enabled }
    }

    suspend fun setFocusFlowSessionActive(active: Boolean) {
        dataStore.edit { it[FOCUS_FLOW_SESSION_ACTIVE] = active }
    }

    suspend fun saveFocusFlowSessionState(
        active: Boolean,
        paused: Boolean,
        totalMs: Long,
        remainingMs: Long,
    ) {
        dataStore.edit { prefs ->
            prefs[FOCUS_FLOW_SESSION_ACTIVE] = active
            prefs[FOCUS_FLOW_SESSION_PAUSED] = paused
            prefs[FOCUS_FLOW_SESSION_TOTAL_MS] = totalMs.coerceAtLeast(0L)
            prefs[FOCUS_FLOW_SESSION_REMAINING_MS] = remainingMs.coerceAtLeast(0L)
        }
    }

    suspend fun clearFocusFlowSessionState() {
        dataStore.edit { prefs ->
            prefs[FOCUS_FLOW_SESSION_ACTIVE] = false
            prefs[FOCUS_FLOW_SESSION_PAUSED] = false
            prefs[FOCUS_FLOW_SESSION_TOTAL_MS] = 0L
            prefs[FOCUS_FLOW_SESSION_REMAINING_MS] = 0L
        }
    }

    suspend fun setAppManuallyBlocked(packageName: String, blocked: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[FOCUS_MANUALLY_BLOCKED_PACKAGES] ?: emptySet()
            prefs[FOCUS_MANUALLY_BLOCKED_PACKAGES] = if (blocked) {
                current + packageName
            } else {
                current - packageName
            }
        }
    }

    suspend fun setLastLoadingTime(timestamp: Long) {
        dataStore.edit { it[LAST_LOADING_TIME] = timestamp }
    }

    suspend fun setNetworkBenchmarkServers(servers: Set<String>) {
        dataStore.edit { it[NETWORK_BENCHMARK_SERVERS] = servers }
    }

    suspend fun setNetworkLastTraceTarget(target: String) {
        dataStore.edit { it[NETWORK_LAST_TRACE_TARGET] = target }
    }

    suspend fun setNetworkAutoConnectShizuku(enabled: Boolean) {
        dataStore.edit { it[NETWORK_AUTO_CONNECT_SHIZUKU] = enabled }
    }

    suspend fun setNetworkConsoleEnabled(enabled: Boolean) =
        dataStore.edit { it[NETWORK_CONSOLE_ENABLED] = enabled }

    suspend fun setNetworkTweakJournal(json: String) =
        dataStore.edit { it[NETWORK_TWEAK_JOURNAL] = json }

    suspend fun setNetworkDisclaimerShown(shown: Boolean) {
        dataStore.edit { it[NETWORK_DISCLAIMER_SHOWN] = shown }
    }

    suspend fun setBmiHeight(height: String) { dataStore.edit { it[BMI_HEIGHT] = height } }
    suspend fun setBmiWeight(weight: String) { dataStore.edit { it[BMI_WEIGHT] = weight } }
    suspend fun setBmiAge(age: String) { dataStore.edit { it[BMI_AGE] = age } }
    suspend fun setBmiGender(gender: String) { dataStore.edit { it[BMI_GENDER] = gender } }
    suspend fun setBmiActivity(activity: String) { dataStore.edit { it[BMI_ACTIVITY] = activity } }
    suspend fun setBmiIsKg(isKg: Boolean) { dataStore.edit { it[BMI_IS_KG] = isKg } }
    suspend fun setBmiIsCm(isCm: Boolean) { dataStore.edit { it[BMI_IS_CM] = isCm } }

    suspend fun setFlipCoinHeadsImageUri(uri: String?) {
        dataStore.edit { 
            if (uri == null) it.remove(FLIP_COIN_HEADS_IMAGE_URI) else it[FLIP_COIN_HEADS_IMAGE_URI] = uri
        }
    }

    suspend fun setFlipCoinTailsImageUri(uri: String?) {
        dataStore.edit {
            if (uri == null) it.remove(FLIP_COIN_TAILS_IMAGE_URI) else it[FLIP_COIN_TAILS_IMAGE_URI] = uri
        }
    }

    // ---- Developer Mode flows (sandboxes, local-only) ----
    val developerModeEnabled: Flow<Boolean> = dataStore.data.map { it[DEVELOPER_MODE_ENABLED] ?: false }
    val devCrashOnNextLaunch: Flow<Boolean> = dataStore.data.map { it[DEV_CRASH_ON_NEXT_LAUNCH] ?: false }
    val devShakeToOpen: Flow<Boolean> = dataStore.data.map { it[DEV_SHAKE_TO_OPEN] ?: false }
    val spoofParamsJson: Flow<String> = dataStore.data.map { it[SPOOF_PARAMS_JSON] ?: "{}" }

    private fun spoofKeyFor(prefKey: String): Preferences.Key<Boolean> =
        spoofKeyMap[prefKey] ?: error("Unknown sandbox preference key: $prefKey")

    fun spoofFlag(prefKey: String): Flow<Boolean> {
        val key = spoofKeyFor(prefKey)
        return dataStore.data.map { it[key] ?: false }
    }

    val allSpoofFlags: Flow<Map<String, Boolean>> = dataStore.data.map { prefs ->
        spoofKeyMap.mapValues { (_, key) -> prefs[key] ?: false }
    }

    /**
     * One-shot sandbox check (master + single flag) for non-UI callers.
     * Reads the DataStore snapshot once; returns false on read errors.
     */
    suspend fun isSandboxNow(prefKey: String): Boolean {
        val key = spoofKeyFor(prefKey)
        val prefs = try {
            dataStore.data.first()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return false
        }
        if (!(prefs[DEVELOPER_MODE_ENABLED] ?: false)) return false
        return prefs[key] ?: false
    }

    suspend fun setDeveloperModeEnabled(enabled: Boolean) {
        dataStore.edit { it[DEVELOPER_MODE_ENABLED] = enabled }
    }

    suspend fun setDevCrashOnNextLaunch(enabled: Boolean) { dataStore.edit { it[DEV_CRASH_ON_NEXT_LAUNCH] = enabled } }
    suspend fun setDevShakeToOpen(enabled: Boolean) { dataStore.edit { it[DEV_SHAKE_TO_OPEN] = enabled } }
    suspend fun setSpoofParamsJson(json: String) { dataStore.edit { it[SPOOF_PARAMS_JSON] = json.take(20_000) } }

    /** Crash-lab history as raw JSON (list of {type,atMs,note}). Never leaves the device. */
    val devCrashHistoryJson: Flow<String> = dataStore.data.map { prefs -> prefs[DEV_CRASH_HISTORY_JSON] ?: "[]" }

    /** Appends a crash-lab event atomically, keeping at most the last 20 entries. */
    suspend fun appendDevCrashHistoryEvent(type: String, atMs: Long, note: String) {
        dataStore.edit { prefs ->
            val rebuilt = org.json.JSONArray()
            try {
                val existing = org.json.JSONArray(prefs[DEV_CRASH_HISTORY_JSON] ?: "[]")
                for (i in 0 until existing.length()) rebuilt.put(existing.getJSONObject(i))
            } catch (_: Exception) {
                // A corrupt history should not block the next test event.
            }
            rebuilt.put(org.json.JSONObject().put("type", type).put("atMs", atMs).put("note", note))
            while (rebuilt.length() > 20) {
                try {
                    rebuilt.remove(0)
                } catch (_: Exception) {
                    break
                }
            }
            prefs[DEV_CRASH_HISTORY_JSON] = rebuilt.toString()
        }
    }

    suspend fun clearDevCrashHistory() { dataStore.edit { it[DEV_CRASH_HISTORY_JSON] = "[]" } }

    suspend fun setSpoofFlag(prefKey: String, enabled: Boolean) {
        val key = spoofKeyFor(prefKey)
        dataStore.edit { it[key] = enabled }
    }

    /** Turns every sandbox flag off with one atomic write (master unchanged). */
    suspend fun clearAllSpoofs() {
        dataStore.edit { prefs -> writeSpoofFlags(prefs, emptySet()) }
    }

    /** Master switch + every sandbox flag in one atomic write. */
    suspend fun setDeveloperModeAndAllSpoofs(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[DEVELOPER_MODE_ENABLED] = enabled
            writeSpoofFlags(prefs, if (enabled) spoofKeyMap.keys else emptySet())
        }
    }

    /**
     * Atomically enables Developer Mode with exactly [enabledPrefKeys] active
     * and, when supplied, the matching fixture parameters. Used by presets so
     * the console never observes a half-applied selection.
     */
    suspend fun applySandboxSelection(
        enabledPrefKeys: Set<String>,
        paramsJson: String? = null,
    ) {
        val unknown = enabledPrefKeys - spoofKeyMap.keys
        require(unknown.isEmpty()) { "Unknown sandbox keys: ${unknown.joinToString()}" }
        dataStore.edit { prefs ->
            prefs[DEVELOPER_MODE_ENABLED] = true
            writeSpoofFlags(prefs, enabledPrefKeys)
            if (paramsJson != null) prefs[SPOOF_PARAMS_JSON] = paramsJson.take(20_000)
        }
    }

    private fun writeSpoofFlags(prefs: MutablePreferences, enabledPrefKeys: Set<String>) {
        spoofKeyMap.forEach { (name, key) -> prefs[key] = name in enabledPrefKeys }
    }

    private fun resetDeveloperState(
        prefs: MutablePreferences,
        currentVersionCode: Long? = null,
    ) {
        if (currentVersionCode != null) prefs[LAST_SEEN_VERSION_CODE] = currentVersionCode
        prefs[DEVELOPER_MODE_ENABLED] = false
        prefs[DEV_CRASH_ON_NEXT_LAUNCH] = false
        prefs[DEV_CRASH_HISTORY_JSON] = "[]"
        writeSpoofFlags(prefs, emptySet())
    }

    /**
     * Version-change guard: if [currentVersionCode] differs from stored,
     * disable master + all sandboxes to avoid stale fakes after an update.
     * Shake-to-open and fixture parameters are user preferences, so they stay.
     * Returns true when a reset happened.
     */
    suspend fun ensureDeveloperModeVersion(currentVersionCode: Long): Boolean {
        var reset = false
        dataStore.edit { prefs ->
            val known = prefs[LAST_SEEN_VERSION_CODE] ?: 0L
            if (known != 0L && known != currentVersionCode) {
                resetDeveloperState(prefs, currentVersionCode)
                reset = true
            } else {
                prefs[LAST_SEEN_VERSION_CODE] = currentVersionCode
            }
        }
        return reset
    }

    /** Full developer-mode reset. Keeps shake-to-open and fixture parameters. */
    suspend fun resetDeveloperMode() {
        dataStore.edit { prefs -> resetDeveloperState(prefs) }
    }

    /**
     * Dev-console DataStore inspector snapshot. Values for sensitive keys
     * are redacted — the export bundle must never leak credentials.
     */
    suspend fun snapshotPrefs(): Map<String, String> {
        val prefs = dataStore.data.first()
        return prefs.asMap().entries
            .map { (k, v) -> k.name to v.toString() }
            .sortedBy { it.first }
            .associate { (name, value) ->
                val lower = name.lowercase(Locale.ROOT)
                val sensitive = listOf(
                    "password", "token", "secret", "auth", "supabase",
                    "whisper", "crypt", "biometric", "keystore", "private",
                    "credential", "session", "cookie", "key", "pass",
                ).any { lower.contains(it) }
                name to if (sensitive) "••• redacted •••" else value.take(300)
            }
    }

    suspend fun resetOnboarding() {
        dataStore.edit {
            it.remove(USER_NAME)
            it.remove(ONBOARDING_COMPLETED)
        }
    }

    // ── Dashboard V2 (Homes, Grid, Featured & Pill) ───────────────────────────

    suspend fun setPillLiquidGlassEnabled(enabled: Boolean) {
        dataStore.edit { it[PILL_LIQUID_GLASS_ENABLED] = enabled }
    }

    suspend fun setPillCollapsed(collapsed: Boolean) {
        dataStore.edit { it[PILL_COLLAPSED] = collapsed }
    }

    suspend fun setPillBatteryEnabled(enabled: Boolean) {
        dataStore.edit { it[PILL_BATTERY_ENABLED] = enabled }
    }

    suspend fun setPillActionsEnabled(enabled: Boolean) {
        dataStore.edit { it[PILL_ACTIONS_ENABLED] = enabled }
    }

    suspend fun setPillPageOrder(order: List<String>) {
        dataStore.edit { it[PILL_PAGE_ORDER] = PillPageId.encode(order) }
    }

    suspend fun resetPillToDefaults() {
        dataStore.edit { prefs ->
            prefs[SHOW_TOOLZ_PILL] = true
            prefs[FILL_THE_PILL_ENABLED] = false
            prefs[PILL_TODO_ENABLED] = true
            prefs[PILL_FOCUS_ENABLED] = false
            prefs[PILL_MUSIC_ENABLED] = true
            prefs[PILL_TIMER_ENABLED] = true
            prefs[PILL_STOPWATCH_ENABLED] = true
            prefs[PILL_POMODORO_ENABLED] = true
            prefs[PILL_STEPS_ENABLED] = true
            prefs[PILL_RECORDER_ENABLED] = true
            prefs[PILL_CAFFEINATE_ENABLED] = true
            prefs[PILL_FLASHLIGHT_ENABLED] = true
            prefs[PILL_CATALOG_DOWNLOAD_ENABLED] = true
            prefs[PILL_LIQUID_GLASS_ENABLED] = true
            prefs[PILL_COLLAPSED] = false
            prefs[PILL_BATTERY_ENABLED] = true
            prefs[PILL_ACTIONS_ENABLED] = true
            prefs[PILL_PAGE_ORDER] = ""
        }
    }

    suspend fun setDashboardGridColumns(columns: Int) {
        dataStore.edit { it[DASHBOARD_GRID_COLUMNS] = columns.coerceIn(3, 6) }
    }

    suspend fun setDashboardIconStyle(style: String) {
        dataStore.edit { it[DASHBOARD_ICON_STYLE] = style }
    }

    suspend fun setDashboardDensity(density: String) {
        dataStore.edit { it[DASHBOARD_DENSITY] = DashboardDensity.sanitize(density) }
    }

    suspend fun setDashboardShowToolLabels(show: Boolean) {
        dataStore.edit { it[DASHBOARD_SHOW_TOOL_LABELS] = show }
    }

    suspend fun setFeaturedEngineEnabled(enabled: Boolean) {
        dataStore.edit { it[FEATURED_ENGINE_ENABLED] = enabled }
    }

    suspend fun setFeaturedShowReasons(show: Boolean) {
        dataStore.edit { it[FEATURED_SHOW_REASONS] = show }
    }

    suspend fun setFeaturedExplorationRate(rate: Float) {
        dataStore.edit { it[FEATURED_EXPLORATION_RATE] = rate.coerceIn(0f, 0.5f) }
    }

    suspend fun setDashboardMigratedV2(migrated: Boolean) {
        dataStore.edit { it[DASHBOARD_MIGRATED_V2] = migrated }
    }

    suspend fun setDashboardStatusVisible(visible: Boolean) {
        dataStore.edit { it[DASHBOARD_STATUS_VISIBLE] = visible }
    }

    suspend fun setDashboardControlBarItems(ids: List<String>) {
        val sanitized = sanitizeControlBarItemsList(ids)
        dataStore.edit { it[DASHBOARD_CONTROL_BAR_ITEMS] = sanitized.joinToString(",") }
    }

    suspend fun resetDashboardControlBarItems() {
        dataStore.edit { it[DASHBOARD_CONTROL_BAR_ITEMS] = DEFAULT_CONTROL_BAR_IDS.joinToString(",") }
    }

    val deviceSpecsAutoCache: Flow<Boolean> =
        dataStore.data.map { it[DEVICE_SPECS_AUTO_CACHE] ?: true }.distinctUntilChanged()

    val deviceSpecsContributedCount: Flow<Int> =
        dataStore.data.map { (it[DEVICE_SPECS_CONTRIBUTED_COUNT] ?: 0).coerceAtLeast(0) }.distinctUntilChanged()

    val deviceExportQuota: Flow<DeviceExportQuota> = dataStore.data.map { prefs ->
        val now = System.currentTimeMillis()
        val windowStart = prefs[DEVICE_SPECS_EXPORT_WINDOW_START_MS] ?: 0L
        val count = prefs[DEVICE_SPECS_EXPORT_COUNT] ?: 0
        if (windowStart <= 0L || now - windowStart >= DeviceExportQuota.WINDOW_MS) {
            DeviceExportQuota(used = 0, windowStartMs = 0L)
        } else {
            DeviceExportQuota(used = count.coerceIn(0, DeviceExportQuota.LIMIT), windowStartMs = windowStart)
        }
    }.distinctUntilChanged()

    suspend fun setDeviceSpecsAutoCache(enabled: Boolean) {
        dataStore.edit { it[DEVICE_SPECS_AUTO_CACHE] = enabled }
    }

    suspend fun recordDeviceSpecContribution() {
        dataStore.edit { prefs ->
            prefs[DEVICE_SPECS_CONTRIBUTED_COUNT] = (prefs[DEVICE_SPECS_CONTRIBUTED_COUNT] ?: 0) + 1
        }
    }

    /** Atomically consumes 1 export slot if within the 24h limit; returns updated quota or null if exhausted. */
    suspend fun consumeDeviceExportQuota(nowMs: Long = System.currentTimeMillis()): DeviceExportQuota? {
        var result: DeviceExportQuota? = null
        dataStore.edit { prefs ->
            val windowStart = prefs[DEVICE_SPECS_EXPORT_WINDOW_START_MS] ?: 0L
            val expired = windowStart <= 0L || nowMs - windowStart >= DeviceExportQuota.WINDOW_MS
            val currentCount = if (expired) 0 else (prefs[DEVICE_SPECS_EXPORT_COUNT] ?: 0).coerceAtLeast(0)
            if (currentCount >= DeviceExportQuota.LIMIT) {
                result = null
            } else {
                val nextStart = if (expired) nowMs else windowStart
                val nextCount = currentCount + 1
                prefs[DEVICE_SPECS_EXPORT_WINDOW_START_MS] = nextStart
                prefs[DEVICE_SPECS_EXPORT_COUNT] = nextCount
                result = DeviceExportQuota(used = nextCount, windowStartMs = nextStart)
            }
        }
        return result
    }
}
