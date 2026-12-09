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

package com.frerox.toolz.widget

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import com.frerox.toolz.widget.glance.MusicGlanceWidget
import com.frerox.toolz.widget.glance.MusicWidgetReceiver
import com.frerox.toolz.widget.glance.MusicWidgetState
import com.frerox.toolz.widget.glance.PomodoroWidgetReceiver
import com.frerox.toolz.widget.glance.QueueTrackInfo
import com.frerox.toolz.widget.glance.SearchBarWidgetReceiver
import com.frerox.toolz.widget.glance.TimerWidgetReceiver
import com.frerox.toolz.widget.glance.encodeQueueJson
import com.frerox.toolz.widget.glance.PomodoroGlanceWidget
import com.frerox.toolz.widget.glance.PomodoroWidgetState
import com.frerox.toolz.widget.glance.PomodoroWidgetStateDefinition
import com.frerox.toolz.widget.glance.QuickActionsGlanceWidget
import com.frerox.toolz.widget.glance.StopwatchGlanceWidget
import com.frerox.toolz.widget.glance.StopwatchWidgetState
import com.frerox.toolz.widget.glance.StopwatchWidgetStateDefinition
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Single gate for the four Glance app-widget receivers. They are declared
 * `android:enabled="false"` in the manifest until the suite is ready, so
 * no code path may update, broadcast to, or preview them while the system
 * reports the component disabled. The legacy `appWidgetsEnabled`
 * preference alone is not sufficient: its toggle UI was removed and it
 * defaults to true, which previously let every update call through.
 * Results are cached per process: component state only changes via an app
 * update (new process) or an explicit PackageManager toggle (which no
 * code path performs for these receivers).
 */
object AppWidgetGate {
    private val cache = ConcurrentHashMap<Class<*>, Boolean>()

    fun isEnabled(context: Context, receiver: Class<*>): Boolean =
        cache.computeIfAbsent(receiver) { queryEnabled(context, receiver) }

    private fun queryEnabled(context: Context, receiver: Class<*>): Boolean = try {
        val component = ComponentName(context, receiver)
        val pm = context.packageManager
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            // DEFAULT: fall back to the manifest declaration.
            else -> pm.getReceiverInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS).enabled
        }
    } catch (_: Exception) {
        false
    }
}

@Singleton
class WidgetUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: com.frerox.toolz.data.settings.SettingsRepository
) {
    /**
     * Component state first (cached, no DataStore read while the receivers
     * are manifest-disabled), then the legacy preference for the day the
     * receivers are re-enabled.
     */
    private suspend fun appWidgetsEnabled(receiver: Class<*>): Boolean {
        if (!AppWidgetGate.isEnabled(context, receiver)) return false
        return try {
            settingsRepository.appWidgetsEnabled.first()
        } catch (_: Exception) { true }
    }
    suspend fun updateMusicWidget(
        title: String,
        artist: String,
        album: String?,
        positionMs: Long,
        durationMs: Long,
        capturedAtElapsedMs: Long,
        isPlaying: Boolean,
        hasNext: Boolean,
        hasPrev: Boolean,
        accentColor: String?,
        artShape: String,
        artFilePath: String?,
        isFavorite: Boolean,
        nextTitle: String?,
        queue: List<QueueTrackInfo>,
        isShuffleOn: Boolean = false,
        repeatMode: Int = 0
    ) {
        if (!appWidgetsEnabled(MusicWidgetReceiver::class.java)) return
        // P2-08 fix: Guard getGlanceIds — can throw if AppWidgetHost not ready (e.g. after reboot)
        val glanceIds = try {
            GlanceAppWidgetManager(context).getGlanceIds(MusicGlanceWidget::class.java)
        } catch (e: Exception) {
            android.util.Log.w("WidgetUpdateMgr", "getGlanceIds failed (non-fatal)", e)
            return
        }

        if (glanceIds.isEmpty()) return // no widget instances on the home screen — nothing to push

        glanceIds.forEach { glanceId ->
            try {
                updateAppWidgetState(context, glanceId) { prefs ->
                    prefs[MusicWidgetState.KEY_TITLE] = title
                    prefs[MusicWidgetState.KEY_ARTIST] = artist
                    if (album != null) prefs[MusicWidgetState.KEY_ALBUM] = album
                    prefs[MusicWidgetState.KEY_POSITION_MS] = positionMs
                    prefs[MusicWidgetState.KEY_DURATION_MS] = durationMs
                    prefs[MusicWidgetState.KEY_CAPTURED_AT_ELAPSED_MS] = capturedAtElapsedMs
                    prefs[MusicWidgetState.KEY_PLAYING] = isPlaying
                    prefs[MusicWidgetState.KEY_HAS_NEXT] = hasNext
                    prefs[MusicWidgetState.KEY_HAS_PREV] = hasPrev
                    if (accentColor != null) prefs[MusicWidgetState.KEY_ACCENT_COLOR] = accentColor
                    prefs[MusicWidgetState.KEY_ART_SHAPE] = artShape
                    if (artFilePath != null) prefs[MusicWidgetState.KEY_ART_PATH] = artFilePath
                    prefs[MusicWidgetState.KEY_IS_FAVORITE] = isFavorite
                    prefs[MusicWidgetState.KEY_IS_SHUFFLE] = isShuffleOn
                    prefs[MusicWidgetState.KEY_REPEAT_MODE] = repeatMode
                    if (nextTitle != null) {
                        prefs[MusicWidgetState.KEY_NEXT_TITLE] = nextTitle
                    } else {
                        prefs.remove(MusicWidgetState.KEY_NEXT_TITLE)
                    }
                    prefs[MusicWidgetState.KEY_QUEUE_JSON] = encodeQueueJson(queue.take(8))
                }
                // Explicitly trigger a refresh for this instance
                MusicGlanceWidget().update(context, glanceId)
            } catch (e: Exception) {
                android.util.Log.w("WidgetUpdateMgr", "updateMusicWidget failed for $glanceId", e)
            }
        }
    }

    suspend fun updatePomodoroWidget(
        mode: String,
        remainingMs: Long,
        totalMs: Long,
        isRunning: Boolean,
        sessionsDone: Int? = null,
        sessionsGoal: Int? = null
    ) {
        if (!appWidgetsEnabled(PomodoroWidgetReceiver::class.java)) return
        // P-P1-03: guard getGlanceIds (throws when host not ready, e.g. after reboot).
        val glanceIds = try {
            GlanceAppWidgetManager(context).getGlanceIds(PomodoroGlanceWidget::class.java)
        } catch (e: Exception) {
            android.util.Log.w("WidgetUpdateMgr", "getGlanceIds failed (non-fatal)", e)
            return
        }
        if (glanceIds.isEmpty()) return
        val capturedAt = android.os.SystemClock.elapsedRealtime()
        glanceIds.forEach { glanceId ->
            try {
                // NOTE: with a custom StateDefinition the lambda receives immutable
                // Preferences and must RETURN the updated instance — so building via
                // prefs.toMutablePreferences().apply{} is correct here (unlike the
                // no-definition overload where prefs is already mutable).
                updateAppWidgetState(context, PomodoroWidgetStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[PomodoroWidgetState.KEY_MODE] = mode
                        this[PomodoroWidgetState.KEY_REMAINING_MS] = remainingMs.coerceAtLeast(0L)
                        this[PomodoroWidgetState.KEY_TOTAL_MS] = totalMs.coerceAtLeast(1L)
                        this[PomodoroWidgetState.KEY_IS_RUNNING] = isRunning
                        this[PomodoroWidgetState.KEY_CAPTURED_AT_ELAPSED_MS] = capturedAt
                        sessionsDone?.let { this[PomodoroWidgetState.KEY_SESSIONS_DONE] = it.coerceAtLeast(0) }
                        sessionsGoal?.let { this[PomodoroWidgetState.KEY_SESSIONS_GOAL] = it.coerceIn(1, 12) }
                    }
                }
                PomodoroGlanceWidget().update(context, glanceId)
            } catch (e: Exception) {
                android.util.Log.w("WidgetUpdateMgr", "updatePomodoroWidget failed for $glanceId", e)
            }
        }
    }

    suspend fun updateSearchBarWidget() {
        if (!appWidgetsEnabled(SearchBarWidgetReceiver::class.java)) return
        // Live toolbar is QuickActionsGlanceWidget served by SearchBarWidgetReceiver.
        // SearchBarGlanceWidget class is dead — don't update it (zero ids, wasted work).
        try {
            QuickActionsGlanceWidget().updateAll(context)
        } catch (_: Exception) { }
    }

    suspend fun updateStopwatchWidget(
        baseElapsedMs: Long,
        accumulatedMs: Long,
        isRunning: Boolean,
        lapCount: Int,
        lastLapMs: Long
    ) {
        if (!appWidgetsEnabled(TimerWidgetReceiver::class.java)) return
        val glanceIds = try {
            GlanceAppWidgetManager(context).getGlanceIds(StopwatchGlanceWidget::class.java)
        } catch (e: Exception) {
            android.util.Log.w("WidgetUpdateMgr", "getGlanceIds failed (non-fatal)", e)
            return
        }
        if (glanceIds.isEmpty()) return
        val capturedAt = android.os.SystemClock.elapsedRealtime()
        glanceIds.forEach { glanceId ->
            try {
                updateAppWidgetState(context, StopwatchWidgetStateDefinition, glanceId) { prefs ->
                    prefs.toMutablePreferences().apply {
                        this[StopwatchWidgetState.KEY_BASE_ELAPSED_MS] = baseElapsedMs
                        this[StopwatchWidgetState.KEY_ACCUMULATED_MS] = accumulatedMs.coerceAtLeast(0L)
                        this[StopwatchWidgetState.KEY_IS_RUNNING] = isRunning
                        this[StopwatchWidgetState.KEY_CAPTURED_AT_ELAPSED_MS] = capturedAt
                        this[StopwatchWidgetState.KEY_LAP_COUNT] = lapCount.coerceAtLeast(0)
                        this[StopwatchWidgetState.KEY_LAST_LAP_MS] = lastLapMs.coerceAtLeast(0L)
                    }
                }
                StopwatchGlanceWidget().update(context, glanceId)
            } catch (e: Exception) {
                android.util.Log.w("WidgetUpdateMgr", "updateStopwatchWidget failed for $glanceId", e)
            }
        }
    }

    suspend fun refreshAllWidgets() {
        if (appWidgetsEnabled(SearchBarWidgetReceiver::class.java)) {
            try {
                QuickActionsGlanceWidget().updateAll(context)
            } catch (_: Exception) { }
        }
        if (appWidgetsEnabled(PomodoroWidgetReceiver::class.java)) {
            try {
                PomodoroGlanceWidget().updateAll(context)
            } catch (_: Exception) { }
        }
        if (appWidgetsEnabled(MusicWidgetReceiver::class.java)) {
            try {
                MusicGlanceWidget().updateAll(context)
            } catch (_: Exception) { }
        }
        if (appWidgetsEnabled(TimerWidgetReceiver::class.java)) {
            try {
                StopwatchGlanceWidget().updateAll(context)
            } catch (_: Exception) { }
        }
    }
}
