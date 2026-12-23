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

package com.frerox.toolz.ui.screens.media.ai

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.font.DeviceFontFamilyName
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.frerox.toolz.data.catalog.CatalogTrack

@Immutable
data class AiSong(
    val title: String,
    val artist: String,
    val album: String,
    val durationInMillis: Long,
    val coverUrl: String? = null
)

@Immutable
data class AiLyricsState(
    val lyrics: String = "",
    val isLoading: Boolean = false,
    val isAutoScrollEnabled: Boolean = true,
    val isSeekEnabled: Boolean = true,
    val syncedLyrics: List<LyricsLine> = emptyList(),
    val isSynced: Boolean = false,
    val layout: LyricsLayout = LyricsLayout.LEFT,
    val fontFamily: LyricsFont = LyricsFont.SANS_SERIF,
    val lyricsFontId: String = com.frerox.toolz.data.skin.FontCatalog.DEFAULT_ID,
    val alwaysSync: Boolean = true,
    val isWordSyncEnabled: Boolean = false,
    val isKaraokeWordSyncEnabled: Boolean = true
)

enum class LyricsLayout {
    LEFT, CENTER, RIGHT
}

enum class LyricsFont {
    SANS_SERIF,
    SERIF,
    MONOSPACE,
    CURSIVE,
    CONDENSED,
    ROUNDED,
    SLAB;

    val label: String
        get() = when (this) {
            SANS_SERIF -> "Sans"
            SERIF -> "Serif"
            MONOSPACE -> "Mono"
            CURSIVE -> "Script"
            CONDENSED -> "Condensed"
            ROUNDED -> "Rounded"
            SLAB -> "Slab"
        }

    companion object {
        /** Keeps existing lyric-style choices useful after the duplicate styles were removed. */
        fun fromStored(value: String): LyricsFont = when (value) {
            "DISPLAY" -> ROUNDED
            "HANDWRITING" -> CURSIVE
            else -> entries.firstOrNull { it.name == value } ?: SANS_SERIF
        }

        /** Maps legacy enum preference strings to closest bundled Toolz Font IDs. */
        fun legacyToFontId(value: String): String = when (value.uppercase()) {
            "SANS_SERIF", "SYSTEM" -> "system"
            "SERIF" -> "fraunces"
            "MONOSPACE" -> "system"
            "CURSIVE", "HANDWRITING" -> "fraunces"
            "CONDENSED" -> "dm-sans"
            "ROUNDED", "DISPLAY" -> "outfit"
            "SLAB" -> "atkinson-hyperlegible"
            else -> value.trim().ifBlank { com.frerox.toolz.data.skin.FontCatalog.DEFAULT_ID }
        }
    }
}

private val condensedLyricsFont = FontFamily(Font(DeviceFontFamilyName("sans-serif-condensed")))
private val roundedLyricsFont = FontFamily(Font(DeviceFontFamilyName("sans-serif-rounded")))
private val slabLyricsFont = FontFamily(Font(DeviceFontFamilyName("serif-monospace")))

/** One source of truth for every lyric surface, so the picker never offers duplicate faces. */
fun LyricsFont.toFontFamily(): FontFamily = when (this) {
    LyricsFont.SANS_SERIF -> FontFamily.SansSerif
    LyricsFont.SERIF -> FontFamily.Serif
    LyricsFont.MONOSPACE -> FontFamily.Monospace
    LyricsFont.CURSIVE -> FontFamily.Cursive
    LyricsFont.CONDENSED -> condensedLyricsFont
    LyricsFont.ROUNDED -> roundedLyricsFont
    LyricsFont.SLAB -> slabLyricsFont
}

@Immutable
data class LyricsLine(
    val timeMs: Long,
    val content: String,
    val words: List<LyricsWord> = emptyList()
)

@Immutable
data class LyricsWord(
    val word: String,
    val startTimeMs: Long,
    val durationMs: Long,
    val karaokeStatus: KaraokeWordStatus = KaraokeWordStatus.PENDING
)

enum class KaraokeWordStatus {
    PENDING, CORRECT, MISSED
}

@Immutable
data class AiMoreInfoState(
    val artistVitals: String = "",
    val songMeaning: String = "",
    val isLoading: Boolean = false
)

@Immutable
data class AiRecommendation(
    val title: String,
    val artist: String,
    val explanation: String,
    val thumbnailUrl: String? = null,
    val videoId: String? = null
)

@Immutable
data class AiTasteState(
    val curatedRecommendations: List<AiRecommendation> = emptyList(),
    val artistRecommendations: List<AiRecommendation> = emptyList(),
    val isLoadingCurated: Boolean = false,
    val isLoadingArtist: Boolean = false
) {
    val isLoading: Boolean get() = isLoadingCurated || isLoadingArtist
}

sealed class AiTab(val index: Int, val title: String) {
    object Lyrics : AiTab(0, "Lyrics")
    object MoreInfo : AiTab(1, "More Info")
    object MusicTaste : AiTab(2, "Music Taste")
}

enum class SingConfidentlyMode { OFF, AUTO, AUTO_PROCEED, MANUAL }

data class NowPlayingAiUiState(
    val currentSong: AiSong? = null,
    val selectedTab: AiTab = AiTab.Lyrics,
    val lyricsState: AiLyricsState = AiLyricsState(),
    val moreInfoState: AiMoreInfoState = AiMoreInfoState(),
    val tasteState: AiTasteState = AiTasteState(),
    val error: String? = null,
    val isAiEnabled: Boolean = true,
    val isGroqKeyMissing: Boolean = false,
    val isExpandedPill: Boolean = false,
    val performanceMode: Boolean = false,
    // Karaoke
    val karaokeSpeechCorrectionEnabled: Boolean = false,
    val isKaraokeRecording: Boolean = false,
    val karaokeScore: Int = 0,
    val karaokeCorrectWords: Int = 0,
    val karaokeTotalWords: Int = 0,
    val karaokeCorrectLines: Int = 0,
    val karaokeTotalLines: Int = 0,
    val karaokeMostAccurateLine: String? = null,
    val karaokeStreak: Int = 0,
    val karaokeMaxStreak: Int = 0,
    val micRms: Float = 0f,
    val isListening: Boolean = false,
    val isReconnecting: Boolean = false,
    val quickSingEnabled: Boolean = true,
    val autoRecordEnabled: Boolean = true,
    // Session ID – incremented each startKaraokeRecording(); every async update
    // carries the session ID it was spawned in so stale results from a prior
    // session can never land on the current UI state.
    val karaokeSessionId: Int = 0,
    // Sing Confidently — default AUTO_PROCEED (enabled by default)
    val singConfidentlyMode: SingConfidentlyMode = SingConfidentlyMode.AUTO_PROCEED,
    val karaokeSingConfidentlyEnabled: Boolean = true, // Legacy boolean for backward compat
    val isSearchingInstrumental: Boolean = false,
    val instrumentalMatch: CatalogTrack? = null,
    val instrumentalTopResults: List<CatalogTrack> = emptyList(),
    val instrumentalSearchResults: List<CatalogTrack> = emptyList(),
    val isSingConfidentlyActive: Boolean = false,
    val isResolvingInstrumental: Boolean = false,
    val instrumentalStreamUrl: String? = null,
    val isInstrumentalPlaying: Boolean = false,
    val karaokeMissedStreak: Int = 0,
    val userName: String = ""
)
