# Focus Flow + Music Karaoke: Architecture

Focus Flow app limits and sessions, a local music player, and karaoke scoring. Architecture notes verified from code in this repository. File paths below are shortened. They live under `app/src/main/java/com/frerox/toolz/` in this repo.

Contents:
1. Overview and honesty notes
2. Focus Flow
3. Music Player
4. Karaoke
5. File inventory
6. Trailer audio script (~30s)
7. Demo beats
8. What not to claim

## 1. Overview and honesty notes

- Focus Flow tracks local app usage (`UsageStatsManager`), scores productivity, enforces per-app limits and focus sessions with an overlay block. No usage data leaves the phone; optional AI categorization (Groq `gpt-oss-120b → 20b`) runs only for `OTHER` apps on WiFi with a key.
- Music Player is a local Media3 library (ExoPlayer singleton + `MediaSessionService`) with background playback, queue/EQ/sleep/shake-to-skip. Catalog streaming and instrumental search need network; the library itself is fully offline.
- Karaoke = synced LRC lyrics (parsed or fetched: LRCLib synced-preferred first, then catalog captions, Lyrist, and lyrics.ovh fallbacks, cached per track) + countdown + mic scoring + saving to `.m4a`. Speech-correction listening and the Sing Confidently instrumental search need network (Sing Confidently falls back to the original track when no match resolves); core countdown + cached lyrics + recording work offline.

## 2. Focus Flow

`ui/screens/focus/FocusFlowScreen.kt` + `FocusFlowViewModel.kt` + `service/FocusFlowAccessibilityService.kt` + `data/focus/UsageStatsRepository.kt`.

- Stats: `queryDailyByEvents` pairs `MOVE_TO_FOREGROUND/BACKGROUND`; weekly aggregate; excludes `android` itself, systemui/settings/packageinstaller/phone/telecom + launchers/keyboards (`UsageStatsRepository.kt:42-65`); drops non-launchable (except Toolz).
- Scoring: `combinedUsageStats` injects limit-only rows, category priority `user > AI cache > keyword heuristics`, marks `isBlocked = overLimit || (session RUNNING|PAUSED && DISTRACTION)`. `productivityScore = TOOLZ/(TOOLZ+DISTRACTION)*100` (50 if empty, clamp 5–98). Ring: green ≥70 / blue ≥40 / amber ≥20 / red else. `top5Apps`, `blockedApps`, `appsOverLimit` (2.5s debounce), `weeklyBars` warmed from `focus_daily_usage_cache`.
- Limits: `AppLimit(packageName,limitMillis,isEnabled)`; `setAppLimit(min*60_000)` (Toolz immune); settings sheet with `suggestLimitMinutes(usedMs)` chips, category toggle, rename, reset. `resetAllFocusData()` stops the session first.
- Session: binds `ToolService` pomodoro → `FocusSessionUiState(IDLE/RUNNING/PAUSED/COMPLETED)`. `startFocusSession(min)` requires usage access + overlay + accessibility + service, else a named snackbar error. Watchdog `MAX_SESSION_ACTIVE_MS=8h`.
- Blocking: `FocusFlowAccessibilityService` (`WINDOW_STATE_CHANGED + WINDOWS_CHANGED`, 1s enforcing / 10s idle). Foreground truth = UsageEvents (last 6s) else accessibility root (covers FLAG_SECURE banking/DRM). Blocks when session-active distraction (warmed install scan: games/social immediate, video/audio + keyword/browser evidence, persisted `focus_session_blocklist`) OR over daily limit. Enforcement = `TYPE_ACCESSIBILITY_OVERLAY` lock view (`FocusFlowAccessibilityService.kt:963`) with `RETURN/EXIT` + grace, Home escape bounded 3s, skips launchers/system UI/Toolz.

## 3. Music Player

`ui/screens/media/MusicPlayerScreen.kt` (tabs `Tracks|Library|[Karaoke if online+karaokeEnabled]|[Catalog if online]`) + `service/MusicPlayerService.kt` + controllers (`PlaybackTransport`, `QueueManager`, `PlaylistManager`, `EqualizerController`, `VisualizerDelegate`, `SleepTimerManager`).

- Singleton ExoPlayer, `MediaSession` with `SessionActivity → MainActivity(navigate_to=music_player)`. Playback survives app kill, lockscreen, BT. Headset unplug checkpoints the exact second; error-storm guard (4 errors/10s → pause + rescan).
- Queue/shuffle/repeat/volume/speed/EQ/visualizer on one player; `mutedByAi` ducks main when instrumental is active. Sleep timer presets 5/10/15/30/45/60/90 in FullPlayer (15/30/45/60/90 in the compact sheet), shake-to-skip (threshold 15), PiP/rotation toggles.
- `FullPlayerView` (`sections/FullPlayerSection.kt`): art + `SquigglySlider`, queue sheet, EQ, speed, visualizer, AI button, karaoke toggle. `SpinningDownloadPopup` (180dp vinyl + %).

## 4. Karaoke

`ui/screens/media/KaraokeScreen.kt`: phases `SPLASH (1400ms) → COUNTDOWN (3..1) → ACTIVE → EVALUATION` (plus `IDLE` at rest, `KaraokeScreen.kt:97`). `+250ms` lyric lead, auto-scroll (`-200` offset), mic owned by one path at a time (speech-correction vs MediaRecorder), pause/resume on logical playing, auto-finish at `duration-800ms`.

- Lyrics: `ai/NowPlayingAiViewModel.kt parseLrc()` (`[mm:ss.xx]` + word `<mm:ss.xx>` → `LyricsLine(timeMs,content,words)`, `NowPlayingAiModels.kt:100-104`), LRCLib synced-preferred fetch (exact/relaxed/search/query/title-only candidates, synced match wins: `:745-754`), then catalog-caption, Lyrist and lyrics.ovh fallbacks (`:757-805`), phonetic cache, scoring state (`karaokeScore/karaokeCorrectWords/karaokeTotalWords/karaokeStreak/karaokeMaxStreak/karaokeMostAccurateLine`, `NowPlayingAiModels.kt:166-173`). Empty → loading state or `no_lyrics` toast (`MusicPlayerScreen.kt:493`).
- Sing Confidently: instrumental catalog search `"{title} {artist} instrumental"` via `catalogRepository.search` (YouTube InnerTube, NewPipe fallback: `NowPlayingAiViewModel.kt:1087-1088`, `CatalogRepository.kt:81-91`), scored/ranked against the original duration (`:1061-1098`), modes `OFF|AUTO|AUTO_PROCEED|MANUAL`. The splash gate stops waiting after 8s (`KaraokeScreen.kt:313-319,387`, a UI fallback, not a search cancellation) and proceeds with the original track if nothing resolved. QuickSing jump (`checkQuickSing`, `:546`). Main muted, instrumental audible; pause controls both.
- Save: recording start/stop live in `KaraokeScreen.kt` (`startMediaRecording`/`stopMediaRecording`, `:2702/:2784`), which also writes a `.json` metadata sidecar (`:2734`, deleted after a successful save: `:258,:745`); `KaraokeRecordingHelper.kt` itself only hosts `saveKaraokeRecording()` (`:50`) → MediaStore `Music/Karaoke` `.m4a` (`audio/mp4`) with embedded cover art. Evaluation card (`KaraokeScreen.kt:1831ff`): score, correct/total words+lines, max streak, most accurate line, Save vs Discard.

## 5. File inventory

Focus:
- `ui/screens/focus/FocusFlowScreen.kt`, `FocusFlowViewModel.kt`
- `service/FocusFlowAccessibilityService.kt`
- `data/focus/UsageStatsRepository.kt`, `AppLimit.kt`, `AppLimitDao.kt`, `AppLimitRepository.kt`, `AppUsageInfo.kt`, `FocusSessionSafety.kt`

Music + Karaoke:
- `ui/screens/media/MusicPlayerScreen.kt`, `MusicPlayerViewModel.kt`, `sections/FullPlayerSection.kt`, `controllers/PlaybackTransport.kt`, `QueueManager.kt`, `PlaylistManager.kt`, `EqualizerController.kt`, `VisualizerDelegate.kt`, `SleepTimerManager.kt`
- `service/MusicPlayerService.kt`
- `ui/screens/media/KaraokeScreen.kt`, `KaraokeRecordingHelper.kt`
- `ui/screens/media/ai/NowPlayingAiViewModel.kt`, `NowPlayingAiModels.kt`, `NowPlayingAiScreen.kt`, `LyricsArchitectureSheet.kt`
- `ui/screens/media/catalog/CatalogScreen.kt`, `CatalogViewModel.kt`

Permissions: Focus `PACKAGE_USAGE_STATS` + `SYSTEM_ALERT_WINDOW` + `BIND_ACCESSIBILITY_SERVICE`. Music `READ_MEDIA_AUDIO` (or `READ_EXTERNAL_STORAGE` pre-T) + `RECORD_AUDIO` (karaoke mic) + `POST_NOTIFICATIONS` + `FOREGROUND_SERVICE_MEDIA_PLAYBACK`.

## 6. Trailer audio script (~30s)

Two beats, one breath at 0:15.

> [0:00 UI: productivity ring sweeps 0 → 87%. Tap Start Focus, timer ring 24:59]
> "Reclaim your day."
> [0:05 SFX: app-open *bloop*, hard cut to full-screen block overlay: Restricted]
> "Set limits. Start a session. Distractions get stopped at the door."
> [0:11 UI: back to Focus, usage bars hit red limits, Restricted apps strip]
> "See exactly where your time goes."
> [0:15 Beat change. Music: tap song, mini-player morphs, FullPlayer blooms, visualizer pulses]
> "Then press play."
> [0:20 UI: Karaoke tab → SPLASH → 3-2-1 fills screen → lyrics highlight word-by-word, score 92 + streak flames]
> "Same app. Same night. Karaoke with scoring, instrumentals, and your recording to keep."
> [0:28 SFX: crowd cheer-lite]
> "Toolz. Focus by day. Stage by night."

Alt 8s cutdown: "It blocks TikTok at noon and scores your singing at night."

## 7. Demo beats

Focus:
1. Ring animates `0 → 87%` → Start Focus → `24:59`.
2. Open TikTok → full-screen block overlay with icon + Restricted.
3. Back to Focus: `Restricted apps (4)` strip + per-app bars hitting red limits.

Music + Karaoke:
1. Tap song → mini-player morph → FullPlayer bloom + visualizer.
2. Karaoke tab → SPLASH → `3-2-1` → word-by-word highlight, score + streak.
3. Sing Confidently sheet → Switch → vocals vanish, backing track takes over.
4. Evaluation card (`Score 87 • 142/156 words • Best streak 24`) → Save → `.m4a`.
5. Lock phone → notification + widget keep playing; BT double-tap skips.

## 8. What not to claim

- Do not say "AI tracks everything automatically": AI categorization is opt-in key + WiFi + `OTHER` apps only; the rest is local heuristics + user labels.
- Do not say "blocks apps permanently": blocks apply during focus sessions or over-limit; user can exit with grace, Home escape is bounded.
- Do not say "Spotify replacement": local library + catalog resolve; no Spotify integration.
- Do not say "studio vocal removal": Sing Confidently switches to a searched instrumental track; it does not stem-split the original.
