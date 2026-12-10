# PurgeShot architecture

Self-destructing screenshots with triple-redundant detection. Architecture notes verified from code in this repository.

Contents:
1. Overview and honesty notes
2. Detection (triple-redundant)
3. Expiry presets
4. Execution + undo
5. File inventory
6. Trailer audio script (~18s)
7. Demo beats
8. What not to claim

## 1. Overview and honesty notes

PurgeShot auto-expires screenshots after a timer (30 seconds to 1 month) with one-tap undo. Nothing leaves the device. The queue lives in local Room + DataStore, and deletion runs via WorkManager + AlarmManager.

- Detection is triple-redundant so it works even when the process is dead: live `ContentObserver` service + `JobScheduler` content-trigger + Accessibility notification keyword match.
- `Clear all` clears timers only: it keeps the files. Per-entry `Keep / +15m / Now` are explicit.
- `Auto` is a sentinel (`-1`), resolved live to `autoDurationMs` (default 15 min), not a fixed duration.
- Strict mode is on by default: back, outside taps, swipe-down and dismissing the prompt notification cannot dismiss the prompt. Back shows an inline hint, and leaving the prompt (home, recents, desktop window focus loss, notification swipe-away) re-surfaces it via direct launch or the full-screen-intent notification fallback until a timer / Keep / Delete is chosen. The screen is kept awake while the prompt is waiting, and re-show never wakes a display the user turned off.
- The popup renders with the user's real theme from the first frame (one atomic DataStore snapshot) and glides up from the bottom edge into the centre; the entrance animation is skipped in performance mode.
- The queue reconciles against the filesystem on app start (`PurgeShotRepository:92`), service start (`PurgeShotService:231`), observer-Job dispatch (`PurgeShotObserverJobService:132`) and screen resume (`PurgeShotScreen:155` → `reconcileNow()`). Screenshots the user deleted in their gallery are marked `EXPIRED` (`PurgeShotRepository:146-152`) instead of showing a countdown for a missing file.

## 2. Detection (triple-redundant)

Shared logic is `service/PurgeShotDetector.detectAndHandle()` in `service/PurgeShotDetector.kt:39,314` (in `service/`, not `data/purgeshot/`), called from 3 paths. The detector also falls back to a direct filesystem scan of the Screenshots folders when MediaStore returns nothing (permission/indexing lag, `:183-194,:201-249`).

1. `service/PurgeShotService.kt`: live `ContentObserver` on `MediaStore.Images.Media.EXTERNAL_CONTENT_URI` and `MediaStore.Files` on `HandlerThread("PurgeShotObserver")`, 500ms debounce + 250ms settle, then adaptive re-queries (450ms / 1.1s) when the device maker (OEM) indexes late. Foreground service (`NOTIF_ID 4100`). `onTaskRemoved()` self-restarts if enabled.
2. `service/PurgeShotObserverJobService.kt`: `JobScheduler` content-trigger on both URIs (`setTriggerContentUpdateDelay(300)` / `setTriggerContentMaxDelay(900)`). Re-armed on every dispatch; reboot via `PurgeShotBootReceiver`.
3. `service/PurgeShotAccessibilityService.kt`: `TYPE_NOTIFICATION_STATE_CHANGED` keyword match (English `screenshot/screenshots/screen captured/screen capture/screen shot/captured/capture/screencap`, plus Chinese, French, Spanish, Italian, German and Dutch terms, `SCREENSHOT_KEYWORDS:72-83`, 7 languages counting English) against title/text/bigText/subText + known OEM packages (`systemui,smartcapture,miui.screenshot,oneplus.screenshot,oppo/coloros,vivo,huawei,realme`, full set `:98-120`), plus window-state/content-changed keyword fallback (`:190-203`). 900ms debounce (`:70`), fail-closed if DataStore unreadable (`:212-218`).

Routing: `data/purgeshot/PurgeShotHandler.kt` → overlay popup `PurgeShotPopupActivity` (timer chips) + high-importance notification.

## 3. Expiry presets

`data/purgeshot/PurgeShotEntity.kt:82-96` (`allOptions()`):

`30sec, 1min, 5min, 15min, 30min, 1hour, 6h, 12h, 1day, 3days, 1week, 2weeks, 1month (30 days), Auto`. Defaults: `1min, 15min, 30min, 1hour, 1day, Auto`. Custom capped at 6 presets (JSON `[{label,duration,icon}]`). `extendEntry(+15m)` caps at 30 days.

## 4. Execution + undo

- `data/purgeshot/PurgeShotRepository.kt`: `enqueue(uri,displayName,durationMillis,label,path)` sets `scheduledDeleteAtMs=now+duration`. Per-entry `PurgeShotDeletionWorker` (`purgeshot_delete_<id>`) + `AlarmManager` exact alarm + periodic `PurgeShotRescheduleWorker(6h)` + `PurgeShotDetectWorker(15m)` + restore on app start.
- UI `ui/screens/purgeshot/PurgeShotScreen.kt`: hero `Queued/Deleted/Next` + wavy progress, timer grid, per-entry `QueueCard` with live 1s countdown, `+15m / Keep / Now`.
- Undo: `ViewModel.cancelEntry(id)` caches the row and auto-clears the undo slot after 5s (`PurgeShotViewModel.kt:242-252`); the screen shows a `Kept … [Undo]` snackbar (`SnackbarDuration.Short`, `PurgeShotScreen.kt:104-109`). `undoCancel()` re-enqueues with a fresh schedule (`:255-264`).
- Storage: Room `purge_shot_queue` (`fileUriString,displayName,filePath,createdAtMs,scheduledDeleteAtMs,durationMillis,durationLabel,status,sourcePackage,attempts,lastError`, `PurgeShotEntity.kt:36-49`, plus the auto-generated `id`); DataStore flags (`purgeShotEnabled, purgeShotSmartAuto, purgeShotAutoDuration, purgeShotCustomPresets, purgeShotNotificationsEnabled, purgeShotStrictMode`, last one defaults to `true`, `SettingsRepository.kt:594`); external mirror `Documents/Toolz/.purgeshot_queue.json`.

## 5. File inventory

- `ui/screens/purgeshot/PurgeShotScreen.kt`, `PurgeShotViewModel.kt`
- `service/PurgeShotService.kt`, `PurgeShotAccessibilityService.kt`, `service/PurgeShotObserverJobService.kt`, `service/PurgeShotDetector.kt`, `service/PurgeShotPopupActivity.kt`, `service/PurgeShotBootReceiver.kt`, `service/PurgeShotAlarmReceiver.kt`, `service/PurgeShotPromptDismissReceiver.kt`, `service/PurgeShotShizukuWatcher.kt`
- `ui/components/PurgeShotPopup.kt` (popup UI + bottom-edge entrance animation)
- `data/purgeshot/PurgeShotEntity.kt`, `PurgeShotDao.kt`, `PurgeShotRepository.kt`, `PurgeShotHandler.kt`, `PurgeShotUtils.kt`, `PurgeShotPermissionHelper.kt`, `PurgeShotExternalBackupHelper.kt`
- `worker/PurgeShotDeletionWorker.kt`, `PurgeShotDetectWorker.kt`, `PurgeShotRescheduleWorker.kt`
- Manifest services/receivers/JobService + `@xml/accessibility_purgeshot_config`

Permissions: `READ_MEDIA_IMAGES` (or `READ_EXTERNAL_STORAGE` pre-33, `maxSdkVersion=32`), `MANAGE_EXTERNAL_STORAGE`, `SYSTEM_ALERT_WINDOW` (popup), `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE* + SPECIAL_USE`, `BIND_ACCESSIBILITY_SERVICE`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM` (≤32) / `USE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` (strict-mode re-show fallback), all in `AndroidManifest.xml:31-52`; optional Shizuku grant.

## 6. Trailer audio script (~18s)

Public demo note: this script is for recording the short demo. It describes what the recording shows and says. It is not a separate feature list, and the limits in sections 1 to 5 apply to the demo as written.

> [0:00 SFX: camera shutter. Screenshot floats in, timer-chip popup snaps on: 30s, 15m, 1day]
> "Screenshot taken. Now watch it disappear."
> [0:07 UI: queue card ticks down with wavy progress: 00:29… 00:12… 00:03]
> "Bank codes. Memes. Anything private. Set the timer."
> [0:13 SFX: soft *poof*. File vanishes. Snackbar: Kept… Undo]
> "It deletes itself. Toolz PurgeShot."

Alt 6s cutdown: "Screenshots that self-destruct. Thirty seconds to a month."

## 7. Demo beats

Public demo notes: these beats are filming steps for the demo recording, in order. They show the screens named in sections 2 to 4. They do not add features beyond those sections.

1. Take screenshot → instant floating timer-chip popup.
2. Queue card ticking with wavy progress.
3. `+15m` extend vs `Delete Now` race: best tension shot.
4. File vanishes → `Kept … [Undo]` snackbar.
5. `Clear all` keeps files (timers only). This is stated explicitly so it is not misreported as data loss.

## 8. What not to claim

- Do not say "military-grade shredding": it deletes via MediaStore + trash pipeline with retries; it is auto-expiry, not forensic wiping.
- Do not say "works with zero permissions": it needs media/overlay/notification/accessibility grants to catch every OEM.
- Do not confuse `Clear all` with file deletion: it clears timers only.
