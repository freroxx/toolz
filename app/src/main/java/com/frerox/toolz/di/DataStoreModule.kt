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

package com.frerox.toolz.di

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import java.io.File
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> {
        return PreferenceDataStoreFactory.create(
            // Quarantine before reset: the handler receives only the
            // CorruptionException (no bytes), so copy the on-disk file aside
            // first, then let DataStore replace it with empty preferences
            // instead of crashing/loops on every read.
            corruptionHandler = ReplaceFileCorruptionHandler {
                runCatching {
                    val corruptFile = context.preferencesDataStoreFile("settings")
                    if (corruptFile.exists()) {
                        val quarantine = File(
                            context.filesDir,
                            "settings.preferences_pb.corrupt.${System.currentTimeMillis()}",
                        )
                        corruptFile.copyTo(quarantine, overwrite = false)
                        Log.w(
                            "DataStoreModule",
                            "Settings DataStore corrupt; quarantined to ${quarantine.absolutePath}, resetting to empty preferences",
                        )
                    }
                }.onFailure {
                    Log.w("DataStoreModule", "Failed to quarantine corrupt settings DataStore", it)
                }
                emptyPreferences()
            },
            produceFile = { context.preferencesDataStoreFile("settings") }
        )
    }
}

