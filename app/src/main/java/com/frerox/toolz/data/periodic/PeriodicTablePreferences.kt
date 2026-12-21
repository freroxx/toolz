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

package com.frerox.toolz.data.periodic

import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class PeriodicPrefsState(
    val bookmarks: Set<Int> = emptySet(),
    val tempUnit: TempUnit = TempUnit.CELSIUS,
    val massDisplayMode: MassDisplayMode = MassDisplayMode.STANDARD_CIAAW,
    val audienceDepth: AudienceDepth = AudienceDepth.STUDENT,
    val tileMetric: TileMetric = TileMetric.NAME,
    val lastViewMode: TableViewMode = TableViewMode.INDEX,
    val quizBestScore: Int = 0,
    val quizBestStreak: Int = 0,
)

@Singleton
class PeriodicTablePreferences @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) {
    private val bookmarksKey = stringPreferencesKey("periodic_bookmarks_csv")
    private val tempUnitKey = stringPreferencesKey("periodic_temp_unit")
    private val massModeKey = stringPreferencesKey("periodic_mass_mode")
    private val audienceDepthKey = stringPreferencesKey("periodic_audience_depth")
    private val tileMetricKey = stringPreferencesKey("periodic_tile_metric")
    private val lastViewModeKey = stringPreferencesKey("periodic_last_view_mode")
    private val quizBestScoreKey = intPreferencesKey("periodic_quiz_best_score")
    private val quizBestStreakKey = intPreferencesKey("periodic_quiz_best_streak")

    val state: Flow<PeriodicPrefsState> = dataStore.data.map { prefs ->
        PeriodicPrefsState(
            bookmarks = prefs[bookmarksKey]
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it in 1..118 }
                ?.toSet()
                ?: emptySet(),
            tempUnit = enumOrDefault(prefs[tempUnitKey], TempUnit.CELSIUS),
            massDisplayMode = enumOrDefault(prefs[massModeKey], MassDisplayMode.STANDARD_CIAAW),
            audienceDepth = enumOrDefault(prefs[audienceDepthKey], AudienceDepth.STUDENT),
            tileMetric = enumOrDefault(prefs[tileMetricKey], TileMetric.NAME),
            lastViewMode = enumOrDefault(prefs[lastViewModeKey], TableViewMode.INDEX),
            quizBestScore = prefs[quizBestScoreKey] ?: 0,
            quizBestStreak = prefs[quizBestStreakKey] ?: 0,
        )
    }

    suspend fun toggleBookmark(atomicNumber: Int) {
        dataStore.edit { prefs ->
            val current = prefs[bookmarksKey]
                ?.split(',')
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it in 1..118 }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (!current.add(atomicNumber)) current.remove(atomicNumber)
            prefs[bookmarksKey] = current.sorted().joinToString(",")
        }
    }

    suspend fun setTempUnit(unit: TempUnit) {
        dataStore.edit { it[tempUnitKey] = unit.name }
    }

    suspend fun setMassDisplayMode(mode: MassDisplayMode) {
        dataStore.edit { it[massModeKey] = mode.name }
    }

    suspend fun setAudienceDepth(depth: AudienceDepth) {
        dataStore.edit { it[audienceDepthKey] = depth.name }
    }

    suspend fun setTileMetric(metric: TileMetric) {
        dataStore.edit { it[tileMetricKey] = metric.name }
    }

    suspend fun setLastViewMode(mode: TableViewMode) {
        dataStore.edit { it[lastViewModeKey] = mode.name }
    }

    suspend fun recordQuizResult(score: Int, bestStreakInRound: Int) {
        dataStore.edit { prefs ->
            val prevScore = prefs[quizBestScoreKey] ?: 0
            val prevStreak = prefs[quizBestStreakKey] ?: 0
            if (score > prevScore) prefs[quizBestScoreKey] = score
            if (bestStreakInRound > prevStreak) prefs[quizBestStreakKey] = bestStreakInRound
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }
}
