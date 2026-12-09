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

package com.frerox.toolz.ui.screens.sensors

import android.content.Context
import java.io.File

/**
 * Voice recorder fixtures. Five placeholder files live in the cache
 * fixtures folder (zero bytes, deletable any time) so list rows have real
 * names and timestamps. Playback never touches MediaPlayer: the ViewModel
 * advances a fake position instead. Deleting or renaming while sandboxed
 * edits RAM list state only; these files are never the user's recordings.
 */
object FakeRecorderSandbox {

    private data class FixtureSpec(
        val fileName: String,
        val ageMs: Long,
        val durationMs: Long,
        val marks: List<Long> = emptyList(),
    )

    private val specs = listOf(
        FixtureSpec("standup-fixture.m4a", 3_600_000L, 642_000L, listOf(48_000L, 210_000L)),
        FixtureSpec("idea-capture-fixture.m4a", 86_400_000L, 97_000L),
        FixtureSpec("meeting-fixture-02.m4a", 2 * 86_400_000L, 1_845_000L, listOf(300_000L)),
        FixtureSpec("voice-note-fixture.opus", 3 * 86_400_000L, 34_000L),
        FixtureSpec("interview-fixture.m4a", 6 * 86_400_000L, 2_540_000L, listOf(60_000L, 900_000L)),
    )

    private val durations = mutableMapOf<String, Long>()

    /** Absolute paths deleted (RAM-only) while sandboxed; entries() filters them out. */
    private val removedPaths = mutableSetOf<String>()

    fun fixtureDir(context: Context): File =
        File(context.cacheDir, "dev-fixtures/recordings").apply { mkdirs() }

    /** Creates (once) the zero-byte fixture files and returns list rows. */
    fun entries(context: Context): List<RecordingItem> {
        val dir = fixtureDir(context)
        val now = System.currentTimeMillis()
        return specs.mapNotNull { spec ->
            val file = File(dir, spec.fileName)
            if (file.absolutePath in removedPaths) return@mapNotNull null
            if (!file.exists()) {
                file.createNewFile()
            }
            file.setLastModified(now - spec.ageMs)
            durations[file.absolutePath] = spec.durationMs
            RecordingItem(file, spec.marks)
        }
    }

    fun durationFor(file: File): Long = durations[file.absolutePath] ?: 60_000L

    fun isFixture(file: File): Boolean =
        specs.any { it.fileName == file.name } || file.absolutePath.contains("dev-fixtures")

    fun register(file: File, durationMs: Long) {
        durations[file.absolutePath] = durationMs
    }

    /** RAM-only delete: the fixture disappears from entries() until process death. */
    fun remove(file: File) {
        removedPaths.add(file.absolutePath)
        durations.remove(file.absolutePath)
    }
}
