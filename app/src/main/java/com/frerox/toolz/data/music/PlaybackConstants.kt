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

package com.frerox.toolz.data.music

import androidx.media3.common.Player

enum class PreviousTrackAction {
    RESTART_CURRENT,
    SKIP_PREVIOUS,
    WRAP_TO_LAST,
    NO_OP
}

/**
 * Shared playback timing constants so the UI, ViewModel, and Service always
 * agree on Previous (Skip back) restart behavior.
 */
object PlaybackConstants {
    const val PREVIOUS_RESTART_THRESHOLD_MS: Long = 8_000L

    fun resolvePreviousAction(
        positionMs: Long,
        hasPrevious: Boolean,
        repeatMode: Int,
        mediaItemCount: Int
    ): PreviousTrackAction = when {
        mediaItemCount <= 0 -> PreviousTrackAction.NO_OP
        positionMs > PREVIOUS_RESTART_THRESHOLD_MS -> PreviousTrackAction.RESTART_CURRENT
        hasPrevious -> PreviousTrackAction.SKIP_PREVIOUS
        repeatMode == Player.REPEAT_MODE_ALL && mediaItemCount > 1 -> PreviousTrackAction.WRAP_TO_LAST
        else -> PreviousTrackAction.RESTART_CURRENT
    }
}
