# Living Widgets

Living Widgets are looping GIF/video frames, single photos, and photo
slideshows on the Android home screen. Frames are prepared ahead of time and
shown with `RemoteViews`, so playback does not require a foreground service or
a continuously running app process.

The feature is local-only: sources are read from the system picker, converted
into private app storage, and never uploaded.

Contents:
1. What ships
2. Interface and localization
3. Adding a widget
4. Importing
5. Storage and recovery
6. Rendering and launcher limits
7. Slideshow timing
8. Failure messages
9. Verification
10. Release notes

## What ships

- **Home-screen widget**: exported `LivingFramesWidgetReceiver`, configured
  through `LivingFramesConfigActivity`.
- **Tool screen**: the Living Widgets route in Toolz (`living_frames` remains
  a legacy route alias).
- **Background work**: WorkManager renders widgets after updates/resizes and
  an hourly watchdog repairs lost slideshow alarms and stale bindings. The
  provider declares `updatePeriodMillis="0"`
  (`res/xml/living_frames_widget_info.xml`): there is no periodic AppWidget
  broadcast. Playback is the flipper inside the pushed `RemoteViews`, and
  refreshes happen on configure/resize/tap/slideshow alarms plus the watchdog.
- **Limits**: 900 frames per animation, 30 photos per slideshow, 640 MiB per
  set, 1 GiB total Living Widgets quota, and at least 256 MiB free device
  storage before an import.

## Interface and localization

- The tool screen, configuration activity, widget placeholders, import
  notification, imported set names and notes are translated into every locale
  Toolz supports: **English**, **Spanish**, **French** and **Brazilian
  Portuguese**. Counts use plural resources, and interval, tap-action,
  quality, speed, loop and framing labels are resolved from string resources
  without changing the stored enum values.
- Horizontal scrollers fade at their edges so partially visible chips and
  library tiles read as scrollable: 12 dp on chip rows and 16 dp on the
  library.
- The bottom **Add to home screen** / **Add another copy** bar uses rounded
  top corners, matching the rest of the editor's expressive surfaces.
- The launcher shortcut uses the Material Symbols Rounded `widgets` glyph on
  the existing pink circle.

## Adding a widget

1. Open **Living Widgets** in Toolz. The selected set plays at the top and
   the library below shows a labelled tile for every set. Tap the preview
   anywhere to pause or play; video sets preview their first half, and the
   note under the stage says what the widget will play in full.
2. Use **Add to home screen**. The launcher creates the widget and sends the
   exact `EXTRA_APPWIDGET_ID` back to Toolz.
3. If the launcher offers configuration, choose the set for this copy.
   Each copy can show a different set; a binding is per widget ID, never
   "the newest set".
4. Long-press a placed widget and choose reconfigure to change its set.

The default screen only carries the actions a first-time user needs: play or
pause, pick a set, and add it. **More options** holds appearance, motion,
timing and storage controls. Rename, details and delete live in the overflow
menu; technical diagnostics stay inside the Details dialog. When a launcher
does not implement direct pinning, Toolz opens a short manual-steps dialog
instead of failing silently.

Older launchers that omit the widget ID during the pin callback are handled
conservatively: Toolz binds only when exactly one unbound Living Widget
exists. Otherwise the widget shows a configuration placeholder. A pending pin
request expires after two minutes and is cleared, so a later callback cannot
attach the wrong set.

## Importing

All imports are staged and published as follows:

1. Decode and encode one frame at a time into `<id>.tmp/`.
2. Enforce frame-count, per-set, quota, and free-space limits as bytes land.
3. Write the cover image (from the first frame) and `fsync` it (flush file
   contents to device storage). Frames are not fsynced one by one while
   staging, but at publish every staged file (and the staging directory)
   is synced **before** the rename, and the root directory is synced after
   it, so a device power loss cannot leave metadata pointing at
   zero-length frames.
4. Move the complete staging directory into place.
5. Persist metadata atomically; only then does the set appear in the library.

If an import is cancelled or fails, the staging directory is removed. A
metadata write failure rolls the set back, so the library never advertises
files that were not saved.

### GIF / animated images

- Animated GIF/WebP sources are sampled at a stable frame rate and stored as
  WebP frames. When the codec path (`AnimatedImageDrawable`) is used, the
  real loop duration is read from the container (GIF frame delays /
  WebP ANMF durations) and sampled across the full loop, capped at 15 s
  with a note to the user when a longer animation is truncated. (The
  `Movie` decoder path seeks by timestamp and needs no sampling.)
- A single-frame GIF, or an animation whose frames do not actually move, is
  stored as a photo and labelled as such.
- Transparent animations keep their alpha; unfilled areas let the launcher
  wallpaper show through.

### Video

- Video imports decode a selected window of up to 30 seconds. The clip sheet
  opens at a ready-to-use 8-second window and 30 fps; preset chips offer
  3/6/8/12/20/30 seconds within the clip. **Smoothness** offers 15/24/30/60
  fps and is clamped to the import-quality preset and the 900-frame ceiling.
  A 30-second window therefore captures up to 30 fps; a 15-second window can
  capture 60 fps. The start slider only appears when the clip is longer than
  the selected window.
- Each capture slot takes the **nearest** decoded frame to its target time,
  within half a source frame period (read from the stream and refined from the
  decoder's real output spacing). Taking the first frame at or after the
  target let a rounding error of a microsecond pick the following frame, which
  showed up as judder in the stored loop.
- Import quality reads **Standard**, **High** or **Maximum** in the UI and
  stores video frames at up to 1280 px, 1920 px or 2560 px on the longest
  edge, with matching WebP quality. **High** is the recommended default and
  keeps a 1080p clip at 1920×1080 instead of shrinking it to a soft 1080×608.
  The serialized enum names stay `COMPACT`, `HIGH` and `ULTRA`, so existing
  sets keep loading. The clip sheet passes the selected preset to the importer
  explicitly, so changing quality in the sheet cannot be ignored by a stale
  state update.
- Codec-based extraction falls back to `MediaMetadataRetriever` when a decoder
  cannot handle the file. The codec path keeps the decoder's input queue full
  rather than feeding one buffer per loop.
- A window with no detectable motion is rejected with a suggestion to choose
  a different start point.
- The clip sheet is scrollable with a fixed **Create loop** button, so the
  action is never squeezed off-screen on short displays.

### Import progress

- The decoding dialog can be dismissed with **Hide**; the import keeps
  running. A persistent card at the top of the library shows its progress and
  offers **Show progress** or **Cancel** while the rest of the screen stays
  usable.
- An ongoing notification mirrors the same progress and can cancel the import
  without reopening the app. A snackbar confirms completion.
- Storage estimates use the source probe dimensions, the selected preset's
  longest-edge cap, and measured bits-per-pixel values, then show the real
  byte count after import. A 900-frame 1920×1080 High clip estimates around
  63 MB instead of the old ~250 MB.

### Photos and slideshows

- Single images are downscaled for storage; EXIF rotation is applied.
- Slideshows accept up to 30 photos. Unreadable photos are skipped and
  reported, rather than failing the whole set.
- Slideshow order can be shuffled. Each round visits every photo once and
  avoids repeating the previous round's last photo at the seam.

## Storage and recovery

Files live under `filesDir/living_frames/`:

```
living_frames/
  .nomedia
  frames.json
  frames.json.bak
  <set-id>/
    frame_0000.webp
    ...
    cover.webp
  <set-id>.tmp/          # in-progress import
```

- `frames.json` is written to a temporary file, `fsync`ed, and renamed into
  place. A backup is kept and used automatically if the primary file cannot
  be decoded.
- Metadata uses additive-compatible JSON (`ignoreUnknownKeys = true`).
- On load, missing numbered frames are compacted; a set with no readable
  frames is left out of the metadata but its directory is not deleted.
- Legacy frame filenames created with locale-specific digits are still found.
- If the whole metadata file is unreadable, the library enters a **load
  failure** state. Frame directories and widget bindings are preserved, the
  UI offers **Try loading again**, and imports, pruning, and orphan cleanup
  are blocked until a good load succeeds.
- Orphan cleanup removes only expired staging/trash folders and directories
  that are known not to belong to the current library. It never runs while
  metadata is unreadable.
- Deleting a set writes metadata first, then removes files. If the metadata
  write fails, the files and the set remain.
- In-memory edits are serialized. If a save fails, only the affected set is
  rolled back (or restored after a failed delete) and the corrected list is
  queued for writing, so an edit made while that write was in flight is never
  erased and a deleted set cannot be resurrected.
- `frames.json` is encoded from one snapshot, so a debounced save cannot mix
  an older list with newer edits. The backup-rotation check uses the load-time
  `usedBackup` flag instead of re-parsing the primary file on every save.

The Storage panel shows current usage, the quota, free device space, and any
reclaimable orphan folders.

## Rendering and launcher limits

- The widget renders at the size the launcher reports, including orientation.
- **Static-first playback.** Toolz prefers a single RemoteViews whose
  `ViewFlipper` already contains every display frame. All children arrive in
  one push, so the launcher cannot skip the loading view and flash back to
  frame 0. `LivingFrameEngine.planStatic` tries the requested rate first and
  then each lower supported rate, returning the smoothest plan that fits at
  **80% or more** of the widget's pixel size. The byte budget counts unique
  bitmaps, not repeated display children, so a 60 fps request over a 12 fps
  source is not charged five times for the same picture. The plan returns null
  when the loop is too long, would need more than 240 children, or would have
  to fall below the sharpness floor; then a deep-decimation static plan
  (down to 8 fps, loop duration preserved) is tried before streaming,
  because some launchers animate every newly loaded streaming child in
  from its loading view, which reads as the widget repeatedly squishing
  to a bottom sliver and growing back on every loop. Only when no static
  plan fits at all does the widget stream. One exception:
  if streaming also fails (some launchers reject collection widgets entirely),
  a relaxed static loop at the 40% floor (`RELAXED_STATIC_SCALE`) is the last
  resort before the placeholder (`LivingFramesWidgetHelper.kt:553-559`).
- **Bitmap budget.** The RemoteViews ceiling is
  `6 × screen width × screen height × 4` bytes. Toolz uses at most 55% of it,
  counting unique bitmaps plus per-child binder overhead. An opaque video can
  use RGB_565 at full resolution before it is scaled down, so sharpness is
  spent before colour depth. If the launcher still rejects the update, the
  budget is halved and the plan recomputed up to four times. The UI reports
  when a render was reduced.
- **Corner radius.** Widget bitmaps stay square and the launcher clips them to
  a rounded background drawable (`clipToOutline`) measured in its own pixels.
  This is exact at every configured dp, widget size, aspect ratio and render
  scale; baking the radius into the bitmap could only guess the launcher's
  measured size. The 0–48 dp bounds are shared by metadata validation, the
  view model and the editor sliders through `LivingFrameCorners`, and a
  drawable exists for every one of the 49 values. Square corners also let
  opaque video use RGB_565. The Compose preview still clips with Compose
  because it knows its own size.
- **Streaming fallback.** Loops too long to embed use
  `LivingFramesRemoteViewsService` and an `AdapterViewFlipper`. Each frame is
  its own binder transaction, so long clips keep their own resolution. Opaque
  video uses RGB_565 when the target frame would exceed the host-frame cap,
  which doubles the pixels available within the launcher's ~2 MB cache. There
  is no static first-frame backdrop: the host builds its loading template once
  and would replay that frame on every later miss. Misses reuse the last frame
  actually handed to the launcher, and the loading template is a neutral
  rounded tile.
- Resizes are debounced before re-rendering. Each settled resize rebuilds the
  static push or streaming session at the new size. A widget that cannot be
  rendered shows a short explanatory placeholder instead of a blank frame.

### Playback timing

- **Flipper rate.** `flipInterval` is an XML-only attribute, so there is one
  layout per supported rate (1/2/4/5/6/8/10/12/15/20/24/30/40/48/60 fps). The
  rate a widget uses is `LivingFrameEngine.playbackFps`: the lower of the
  user's **Frames per second** setting and the rate the content needs
  (`captured fps × speed`, snapped to a supported rate). The layout, the
  display sequence and the Motion panel summary all use this one value.
- **FPS is a ceiling.** Setting it above what the content needs does nothing:
  the old behaviour only repeated frames, which cost launcher redraws and
  binder calls for no extra motion. Setting it lower decimates frames to save
  battery. The Motion panel says when the setting is not being used.
- **Real interval.** The flipper interval is a whole number of milliseconds,
  so 60 fps runs at about 58.8 and 48 fps at about 47.6. The display sequence
  is resampled against the real interval, picking the source frame at the
  centre of each display slot, so loop length follows the chosen speed and
  dropped or repeated frames are spread evenly.
- **Speed** (×0.25 to ×4) is a resampling multiplier, separate from FPS.
  Changing it re-derives the display sequence without touching the stored
  frames. Because speed changes the content rate, it can change the flipper
  layout as well.
- **Resolution** (40–100%) is a render scale. Lowering it is instant and cuts
  battery and memory use; 100% is the full stored detail. Going above 100% is
  not offered because it would only upscale an already stored copy.
- **Loop transition.** Imports default to **None**: a video that is already a
  continuous loop should hard-cut at the seam, not fade back to its first
  frame. Choosing **Fade** or **Soft blur** appends one or more blend children
  that dissolve the last source frame into the first over about 0.18 s. **Soft
  blur** renders those blends through a quarter-resolution round-trip for a
  softer seam. Boomerang loops already have matching endpoints and ignore the
  setting. Seam children count toward the bitmap budget, so enabling a
  transition can move a long clip from static to streaming.
- **Pause / play.** New GIF and video imports default their tap action to
  **Pause / play**. The static path attaches a distinct PendingIntent to every
  flipper child, so a tap saves that exact display step (including a seam
  blend) and re-pushes one still image with no flipper running. Resuming
  rotates the loop so the saved step becomes child 0, so playback continues
  without a visual jump. Streaming collection children cannot carry their own
  tap intents, so the widget root carries a pause intent instead: it
  reconstructs the current display step from the last render report
  (`startIndex`, fps and the time elapsed since the push). A tap anywhere on a
  streaming widget therefore pauses on the step that should be visible, and a
  second tap resumes from it. Exact child taps still take precedence when the
  launcher delivers them. If a paused still cannot be rendered (for example
  under memory pressure), the pause is dropped and normal playback resumes
  rather than leaving a frozen widget behind an unusable resume tap.

### Streaming service

- **Resident loops.** Rendered frames are cached against a shared budget
  (the smaller of one sixth of the app's heap limit and 64 MB, divided across
  active Living Widgets). When every unique frame of the loop fits, the whole
  loop stays in memory and, after the first pass, playback does no decoding.
  Opaque video uses RGB_565 for the host frame cap and, when needed, to keep
  the whole loop resident.
- **Windowed loops.** When the loop does not fit, a sliding window of 8–64
  frames is kept. Frames are evicted by how far ahead of the playhead they
  are needed, so the frame just shown goes first. Plain least-recently-used
  eviction is the worst policy for a cyclic scan, since it drops the frame
  needed soonest.
- **Prefetch.** Two workers render about 0.6 s of frames ahead (4–24 frames).
  They re-read the playhead each time, so a newer position replaces older
  work and there is no queue to fall behind.
- **Misses.** The launcher keeps whatever it is handed for a position until
  its window moves, so a stale frame would repeat for a full pass. A miss
  therefore waits up to 100 ms for a decode already in flight, or decodes on
  the launcher's loader thread, and only falls back to the last frame handed
  to the launcher if that fails. The loading view reuses that same last frame,
  never frame zero.
- **Item ids** include a per-session id, so a change to speed, fps,
  resolution or frames cannot match a stale launcher-side view.
- **Host cache.** Each streamed frame is capped at roughly `2 MB / 6` so the
  launcher's loaded-view cache holds several frames ahead and a flip rarely
  finds a view still loading. Provisional proxies are rendered at the same
  compensated density axes as the static path.
- Rendering uses a plain bitmap blit when corners are square, and marks fully
  opaque output as having no alpha so the launcher can skip blending.
- Some launchers pause widget animations in battery saver, and a few do not
  support collection widgets at all. If a streamed widget stays blank, lower
  **Resolution** in Motion or remove and re-add it. This is a launcher
  limitation, not a lost import.

## Slideshow timing

- Slideshows use one-shot `RTC_WAKEUP` alarms, so an alarm remains meaningful
  after a reboot and can be re-armed idempotently.
- The next wall-clock fire time and the current position are persisted per
  widget.
- The watchdog, boot receiver and every refresh re-arm alarms after a
  force-stop or OEM cleanup. If a saved slot is already overdue, the slideshow
  advances immediately and renders the new photo, so a widget that missed an
  alarm does not show the old photo for another whole interval. Changing the
  interval starts a fresh interval; changing from a slideshow to an animation
  cancels the stale alarm.
- Intervals range from 1 minute to daily (1/5/15/30/60/180/360/720/1440
  minutes) and are shown as scrollable choice chips instead of a squashed
  button group.
- Tap actions can open Living Widgets, open any curated Toolz tool directly,
  freeze an animation on the exact tapped frame (tap again to resume from
  there), advance the slideshow, or do nothing. Tool routes are validated
  against the curated catalog before the widget uses them.

## Failure messages

| Situation | What the user sees |
| --- | --- |
| Metadata unreadable | Load-failure card with **Try loading again**; files kept |
| Set was deleted | Placeholder asking to remove the widget |
| Library unreadable during refresh | "Couldn't read the Living Widget library" placeholder; binding kept |
| Widget set cannot be saved during configuration | Inline "Couldn't save this choice. Free some storage and try again."; the activity stays open |
| Launcher rejects bitmaps | "Couldn't draw here. Tap refresh, or add it again." in the placed-widget row; placeholder suggests resize/re-add |
| Storage/quota/free-space limit | Import stops with the limit message; staged files are deleted |
| No motion in video window | Suggestion to choose another start point |
| Static GIF | Imported as a photo with an explanatory note |

## Verification

Pure planning, speed/FPS resampling, storage estimates, validation, shuffle,
and slideshow-option coverage lives in:

```bash
./gradlew :app:testDebugUnitTest \
  --tests com.frerox.toolz.widget.LivingFrameEngineTest --console=plain
```

Coverage includes `playbackFps` (a set captured at 30 fps at ×1 with a 60 fps
ceiling plays at 30), `displaySequence` against the real flipper interval
(including the 48/60 fps rates and extreme decimation), the static child
cap, validation boundaries, storage estimates, byte formatting, slideshow
next-in parts, and the GIF/WebP duration parser.

For a full build check:

```bash
./gradlew assembleRelease --console=plain --no-build-cache
```

## Release notes

### Living Widgets streaming grow-in fix

- Some launchers animate every newly loaded streaming (`AdapterViewFlipper`)
  child in from its loading view. On a long loop that stores too many
  frames for the host view cache, every flip during playback therefore
  squished the visible frame to a sliver at the bottom edge and grew it
  back, repeating on every loop while short loops on the same home
  screen played fine statically. The render push now tries a
  deep-decimation static plan (down to 8 fps at the normal sharpness
  floor, loop duration preserved) before streaming, so affected loops
  play from one static push with no per-flip loads. Streaming remains
  the fallback when no static plan fits.
- The streaming loading view is now a neutral tile at the session's
  exact output size instead of a 1x1 bitmap, so hosts that measure the
  visible child by intrinsic size keep the full widget height while a
  frame loads. It is still never a real frame, so loop restarts do not
  flash frame zero.
- Same-size resize callbacks no longer re-render: the provider records
  the last options size per widget and skips the render when placement
  settles at an unchanged size after a successful push (every push
  otherwise resets the flipper to frame 0). The watchdog likewise no
  longer enqueues over a render that is already queued or running,
  which previously REPLACE-cancelled slow first decodes behind the
  placeholder.

### Living Widgets scroll and edge-case hardening pass

- Video imports never fail with "No motion in that part of the video"
  for clips that visibly move: motion is only ever advisory (dHash +
  mean-luminance deltas, mean absolute pixel difference, encoded-byte
  fingerprints), and a truly static window downgrades to a single
  photo instead of an error. Only a total decode failure (zero frames
  from both decoders) reports an error, with the generic import-failed
  message. Cover/hash failures can no longer abort an import, hardware
  bitmaps from the retriever are converted to software before
  scaling/encoding, and the codec window fails fast to the retriever
  instead of decoding the wrong segment. Both decoders are fault
  tolerant per frame: a substantially covered codec decode is accepted
  with its honest derived rate, retriever timestamps that fail to
  decode are skipped (with a `CLOSEST_SYNC` retry), and individual
  frame encode failures drop only that frame — `finish()` compacts the
  survivors contiguously before publishing. When both decoders fail,
  the retriever's actual error is shown instead of a generic message.

- The editor is one scrolling list again (stage first, settings below):
  the previous fixed-stage layout starved the settings list to zero
  height on short/landscape screens, making most settings unreachable.
  Choice chips wrap in a `FlowRow` instead of a nested horizontal list
  that stole scroll gestures; the clip sheet no longer dismisses on
  swipe-down (explicit Cancel / Create loop buttons); dialogs scroll and
  respect the IME inset.
- Preview playback state (MediaPlayer) lives at screen level so scrolling
  the stage off-screen no longer releases it mid-play; the clock
  advances from shared tick state (scrubbing while playing works), the
  frame cache is single-flight-safe with byte accounting captured at
  decode time, and audio sync is throttled with create-failure release
  (no leaked retry loop).
- Audio taps validate the live binding before starting (stale
  PendingIntent extras after delete/rebind no longer play the wrong
  set), toggle-off works even after the set changed, focus is requested
  before stopping current playback, permanent focus loss stops cleanly,
  stale player callbacks are identity-guarded, and deleting one widget
  copy no longer silences another copy's playback.
- Storage: a kill between publish's two renames is recovered at load
  (parked `.trash-*`/staging copy restored before metadata is dropped);
  mutations during a load chain their replay ops in order with sticky
  deletes, and no write reaches disk until the merged snapshot exists;
  orphan cleanup never runs mid-load and exempts rollback copies of
  live sets; publish verifies every staged file after fsync.
- Host: renders recheck the binding right before pushing (a delete or
  edit mid-render no longer resurrects over the placeholder); delayed
  pin callbacks never overwrite a binding the user already chose;
  slideshow scheduling is fully synchronized with the alarm tick;
  motion detection also counts mean-luminance changes (fade/dim clips
  are no longer rejected as stills); corrupt milli-fps metadata is
  clamped/reconciled instead of allocating unbounded sequences.

### Living Widgets playback-truth and speed pass

- Source rate is stored exactly (`capturedFpsMilli`, e.g. 29.97 fps), not
  snapped to a flipper step, and import capture is capped at the native
  rate — no more telecine judder from upsampling a 24 fps clip to 60
  slots/s, and no ±17% rate error when landed frames quantize. The
  flipper layout is still chosen from the supported steps (now including
  25/50), but the display sequence is resampled from the exact rate
  against the layout's real interval, so a 1.0× loop matches the source
  duration. Loop transitions (Fade/Blur/Zoom-fade) now *reserve* ticks
  from the loop instead of appending them: loop duration is identical
  with a transition on or off (previously up to +30% slower on short
  loops), blends run from the true last frame, and tiny loops keep every
  frame pure. The static planner refuses to decimate below a third of
  the requested rate (streaming at full rate beats a juddering static
  push) and plans with the exact rate.
- Streaming holds at high fps: prefetch ahead is time-based (≥1.4 s even
  at 60 fps), miss-wait is 100 ms, workers claim the current step first,
  and a miss no longer decodes inline on the launcher's binder thread
  while a stale-frame fallback exists.
- Encoding: duplicate capture slots (capture fps above native) are
  file-copied instead of re-encoded; the codec path stride-samples YUV
  straight to target size instead of a full-res JPEG round-trip; the
  retriever fallback uses `getScaledFrameAtTime` (API 31+) and never
  double-rotates; publish fsync runs in parallel. Quota is reserved at
  frame admission so parallel encoders cannot overshoot. A pre-flight
  byte estimate refuses imports that cannot fit before decoding starts.
  Preset capture caps are tiered again (24/30/60) as a byte-rate budget;
  frame/clip/store ceilings remain high (3600 frames / 300 s / 4 GiB)
  with byte quotas (1 GiB per set, 256 MiB free reserve) as the binding
  constraint.
- Tap **Play sound** (video sets with an audio track): audio is extracted
  for the trimmed window at import (opt-out in the clip sheet), and the
  tap now seeks to the exact display step tapped (static children carry
  per-step positions; root/streaming taps reconstruct from the render
  report's uptime clock) and plays at the set's speed, looping with the
  video. Boomerang loops and sets without an audio file fall back to
  opening Living Widgets. Playback validates the live binding before
  starting, respects audio focus, and falls back to an in-process player
  when the system denies foreground-service start from a widget tap.
- Editor: preview is full-length and decode-on-play — the selected loop
  streams frame-by-frame from a byte-bounded cache (no 90-frame eager
  decode, no first-half excerpt), with labelled Play/Pause, restart,
  scrub slider with time, optional synced preview sound, and manual
  play in performance mode. The preview is fixed above the scrolling
  controls (height-capped on short screens); sections are stacked
  ("While it plays" / "Look" / "More") instead of tabs, cards are plain
  blocks with dividers, decorative springs and duplicate haptics are
  removed, and the clip sheet trims with start/end thumbnails that
  follow the drag, length chips including Whole video, and local
  quality state that only commits on Create loop. Pinning preflights
  launcher support before requesting.

### Living Widgets stability and a11y hardening pass

- Settings edits (sliders, tap actions, interval) now reach placed widgets
  through `LivingFramesRenderWorker` (600 ms debounce) instead of a
  ViewModel-scoped direct push, so leaving the screen or process death
  within the debounce window no longer loses the widget update. The hourly
  watchdog also heals drift it can now see: each render report
  (`WidgetInfo`) carries a settings hash, the slideshow position and the
  paused flag, and the watchdog re-renders when any of them disagrees with
  current state. Unbound/tombstoned widgets no longer re-render hourly.
- Launcher backup/restore: `onRestored` migrates the widget→set binding,
  slideshow position/timer and pause point to the rewritten widget ids.
- A failed still/slideshow render now retries at halved budgets and ends in
  the render-failed placeholder with an error report, instead of leaving
  the previous photo on screen forever.
- Root-tap pause reconstruction uses the flipper's uptime clock, so taps
  after overnight sleep or a wall-clock change freeze the visible frame
  instead of a random one. Slideshow advance/skip is synchronized and
  committed (`commit()`, not async `apply()`) on every path.
- Imports can no longer overwrite the library before it loads or while
  metadata is unreadable; edits made *during* a load are replayed over the
  loaded snapshot instead of being erased. One damaged set directory no
  longer bricks the whole library, and load repair counts only files whose
  names parse as frame indices (junk and zero-length files are dropped).
  Orphan cleanup re-checks the live library per directory and never deletes
  a set with an import in flight or a parked rollback copy.
- Import lifecycle: notification Cancel and dialog Cancel share one
  user-cancelled flag and report exactly once; picks made during a running
  import are rejected with a message instead of being silently discarded
  (a video trim is kept until its import is accepted); failures keep an
  inline Retry with the identical request (localized messages instead of
  raw exception text); leaving the screen mid-import asks first; video
  probing shows progress and is cancellable; the notification permission
  is requested from the import flow on Android 13+.
- Video import: the codec path must cover every capture slot or it falls
  back to the retriever instead of publishing a truncated loop; frame
  lateness is bounded; only explicit limited-range streams are expanded
  (range detection samples the crop rect only); unsupported colour
  standards (e.g. BT.2020/HDR) fall back to the retriever. Short clips are
  never extended past their real duration. Out-of-memory downscaling no
  longer stores oversized frames, and a full disk during encoding aborts
  as a storage error instead of retrying with another decoder.
- The configuration activity now follows the user's theme settings
  (dark/light override, dynamic/custom colours, gradient, performance,
  haptics) and Liquid Glass mode, offers Try again in place after a load
  failure, keeps the chosen set across rotation, and announces selection
  to TalkBack. The editor is lifecycle-aware (no background polling while
  stopped), caps content width on tablets, survives rotation/process
  death for dialogs, rename drafts, clip trims and preview pause, gives
  sliders spoken values, merges switch rows and library tiles into single
  TalkBack nodes, and honours performance mode in the preview. Dialogs
  use the shared expressive/Liquid Glass dialog container; chips use the
  expressive (glass-aware) chip.
- Byte counts and speed multipliers format with the device locale;
  blank set names render as the localized "untitled" string; slideshow
  "next in" labels round minutes up and drop a zero minute remainder.
- `TIME_SET` broadcasts re-arm slideshow timers after clock changes; a
  one-time watchdog reconcile runs on every app start so force-stop
  recovery is prompt instead of waiting for the hourly pass; the widget
  picker gains a pre-API-31 preview image.

### Living Widgets localization and icon pass

- Every Living Widgets surface is translated into English, Spanish, French
  and Brazilian Portuguese: the editor, configuration screen, widget
  placeholders, import notification, and the names and notes created by the
  importer. Counts use plural resources, and model-derived labels such as
  quality, speed, loop, framing and interval resolve through string resources
  without changing stored enum values.
- Chip rows and the library fade at their edges to show that they scroll, and
  the bottom **Add to home screen** / **Add another copy** bar has rounded top
  corners.
- The launcher shortcut now uses the Material Symbols Rounded `widgets` glyph
  on the existing pink circle.

### Living Widgets production polish

- Video sets preview their first half in the editor, still inside the 420 px /
  90-frame / 24 MB preview cap. The note under the stage says the widget plays
  the full loop.
- The whole preview stage is now a play/pause target, including the area
  around the 44 dp button, and selecting a different set always starts it
  playing again.
- Pause / play now works on both render paths. Static children keep their exact
  step intents; static roots and streaming widgets carry a pause intent that
  reconstructs the visible step from the last render report. Resuming rotates
  the loop so that step stays child 0, so playback never jumps back to frame
  zero.
- Renderer version 5 refreshes previously placed widgets once so they receive
  the new tap targets.
- If the paused still cannot be rendered, the pause is cleared and the normal
  loop is pushed instead of leaving a frozen widget behind a resume tap that
  cannot succeed.
- The configuration activity reads the existing binding after the library has
  loaded, so reconfiguring after process death still shows the current set. A
  failed bind now shows an inline error and keeps the activity and pending pin
  open.
- Overdue slideshow alarms advance immediately, render the new photo and
  re-arm. Boot and package-update handling use the same path, so a reboot after
  a missed slot no longer leaves the old photo on screen for another interval.

### Living Widgets out-of-the-box pass

- The editor is preview-first: the selected loop plays at the top, the library
  shows labelled tiles below, and **Add to home screen** is the primary bottom
  action. Empty, loading and load-failed states each explain the next step.
- Appearance, motion, timing and storage moved under **More options**;
  technical diagnostics moved into the Details dialog. Rename, details and
  delete are in the overflow menu. Long explanatory paragraphs were removed
  from the default screen.
- Aspect choices read **Square / Wide / Tall**, and import quality reads
  **Standard / High / Maximum**, with **High** marked as recommended. Stored
  enum names did not change.
- The clip sheet opens at 8 seconds and 30 fps, shows length preset chips,
  hides the start slider when the whole clip fits, and keeps quality and
  smoothness behind **More options**.
- Corner bounds are shared through `LivingFrameCorners` (0–48 dp) by
  validation, the view model and both sliders.
- Editor previews are capped at 420 px, 90 frames and 24 MB. Video sets
  preview their first half, slideshows preview up to eight photos, and the
  previous set is dropped before decoding the next one.
- Repository edits are serialized, a failed save rolls back only the affected
  set, and the metadata writer uses a coherent snapshot. Backup rotation no
  longer re-parses `frames.json` on every save.
- Expired pending-pin requests are cleared, launcher errors in the placed-
  widget list are shown as an actionable sentence, and config-activity covers
  load lazily through Coil instead of decoding every cover up front.

### Video playback pass

- Video widgets follow FPS and speed through one rate. `playbackFps` picks the
  flipper rate, and the layout, display sequence and Motion summary share it.
  FPS is now a ceiling rather than a source of repeated frames.
- The display sequence is resampled against the flipper's real millisecond
  interval, so high rates such as 48 and 60 fps no longer drift against the
  chosen speed.
- The streaming service keeps whole loops resident when they fit, uses a
  distance-based window when they do not, runs two prefetch workers, and
  avoids handing the launcher a stale frame on a miss. All per-playback state
  is swapped as one session.
- Video import picks the nearest decoded frame to each capture time instead
  of the first one after it, removing one-frame jitter from stored loops, and
  keeps the decoder's input queue full.
- The renderer uses a direct blit for square corners and marks opaque output
  as alpha-free.

### Living Widgets smoothness and sharpness pass

- Static playback now requires 80% of the widget's pixel size; otherwise the
  widget streams at a resolution the launcher can hold instead of pinning a
  soft copy into the home screen (with a relaxed 40% static loop only when a
  launcher rejects streaming collections outright).
- The static planner budgets unique bitmaps and chooses the highest fps that
  clears that floor, so repeated display children no longer inflate memory or
  force an unnecessary downscale.
- Opaque video spends the host-frame budget on RGB_565 pixels rather than
  shrinking, and static plans try 16-bit at full resolution before dropping
  resolution.
- Rounded corners are clipped by the launcher from transparent drawables, so
  the radius is exact at every dp, widget size, resolution and aspect ratio.
- Streaming no longer keeps a first-frame backdrop or returns the first frame
  as the host's permanent loading template; misses reuse the last displayed
  frame and the loading state is neutral.
- GIF and video imports default to **None**; Fade and Soft blur remain
  explicit choices.

### Living Widgets quality and control pass

- Animations use static playback when it stays sharp and stream otherwise; the
  user-facing playback-engine selector (and the non-working Standard mode) is
  gone.
- Added a real speed control (×0.25–×4) separate from FPS, plus a 40–100%
  render-resolution control. Speed resamples the display sequence; resolution
  lowers rendering cost. Neither re-encodes stored frames.
- Long clips are the default: the clip sheet started at 12 seconds in this
  pass (later moved to the current 8-second default, see Video above),
  supports up to 30 seconds, and has a scrollable body with a fixed
  **Create loop** button. The selected import quality is passed explicitly
  to the importer.
- Imports can be hidden and keep running in the background, with a persistent
  library progress card, an ongoing notification, and cancel from either.
- Storage estimates now use source dimensions and measured bits-per-pixel
  values; the real byte count replaces the estimate after import.
- The static fallback budget is corrected to
  `6 × screen width × screen height × 4` bytes.
- Tap actions can open any curated Toolz tool, not just the app; slideshow
  intervals now run from 1 minute to daily and use scrollable choice chips
  instead of a squashed connected button group.

### Living Widgets playback smoothness pass

- Widget flips are capped at 30 fps (`MAX_WIDGET_FLIP_FPS`). A 17 ms
  flipInterval is at/below one vsync period and the launcher flipper
  (post-delayed handler plus a full bitmap swap per flip) cannot hold
  that cadence — flips coalesce irregularly, reading as stutter that
  grows with requested fps. At 33 ms every host keeps up; resampling
  preserves loop duration, so 60 fps sources simply show every other
  frame evenly. The in-app preview (canvas, not a flipper) still plays
  the full rate.
- Smooth-cadence playback: when the flipper rate is within ~3% of the
  content rate and no synced audio loop has to be honoured, frames play
  1:1 (uniform ≤2% rate error) instead of exact-duration resampling,
  which spent the integer-ms rate error as a periodic dropped/doubled
  frame — a hitch every 0.85 s at 60 fps. Audio sets keep exact
  resampling so picture stays married to sound.
- Codec capture is sample-and-hold: stale-skipped and conversion-failed
  slots now repeat the previous picture instead of dropping, and the
  tolerance is half the LOCAL (adaptive EMA) source period clamped to
  half a slot. Dropping slots made VFR stretches play fast and
  everything else slow to compensate. Target clamping now stays in one
  time domain (offset containers no longer collapse tail targets into
  duplicates).
- Stored exact rate is computed over the COVERED SPAN (first/last
  landed slot) on both decode paths and after encode-failure
  compaction, so partial head/tail coverage can no longer stretch the
  surviving motion slow at 1.0×. `fps` now stores the display ceiling
  (MAX at import) instead of the captured rate, so speed >1 can
  actually raise the flipper; legacy GIF sets (capturedFps=0) no longer
  fall back to a 15 fps assumption that played them at half speed;
  sub-1fps milli rates survive consistently.
- Seam transitions walk the reserved tail frames as blend sources
  instead of dropping them; the closing-tick dedup keys on loop
  position, not source index (boomerang endpoints legitimately match).
- Streaming factory: host loader thread never waits on a miss when a
  frame is available to show, failed steps are negative-cached per
  session, work the playhead already passed is abandoned instead of
  decoded, unchanged sessions are reused across data-set changes
  (no more cold restart from frame 0 on every re-push), and the static
  planner prices RemoteViews parcels per child (what the host actually
  receives) instead of per unique picture.
- `settingsHash` is process-stable (enum names + milli/createdAt fields
  + CRC32; enum identity hashes changed per process and made the
  watchdog re-render everything hourly), render enqueues REPLACE
  instead of chaining identical full renders that each reset the
  flipper, slideshow catch-up preserves phase and advances all missed
  photos, and tap-position reconstruction falls back to the wall clock
  when the stored uptime anchor is from a previous boot.
- UI: consistent Squircle/Large radii (no more 22/24/26/30dp literals),
  Play demoted to tonal so Pin is the only filled primary, LoopMode
  segmented like Framing (≤3 options segmented, ≥4 chips — clip
  capture-fps became chips), preview-shape control moved under the
  canvas, divider diet in Customize, clip-audio reuses SwitchRow,
  sound toggle/stable slider/disclosure accessibility semantics,
  neutral SourceGrid containers with hue kept in icon tints.

### Living Widgets persistent imports + decode reliability pass

- Imports now run in an expedited WorkManager worker
  (`LivingFramesImportWorker`) instead of the screen's ViewModel scope:
  leaving the screen, backgrounding the app, or process death no longer
  cancels the job; WorkManager reschedules it and the UI reattaches to
  WorkInfo (progress, success selection/message, failure with Retry from
  the persisted import spec). The leave dialog now says the import
  continues in the background. Notification Cancel cancels the work by
  tag. Source URIs get a best-effort persistable grant and long slideshow
  URI lists go through a staging file (WorkManager Data is capped at
  10 KB); staging files survive failure for Retry and are cleaned after
  24 h.
- Codec decode no longer stalls to EOF on one bad frame: targets a frame
  is already too late for are dropped, failed YUV conversions skip their
  slots (three in a row fail fast to the retriever), input feeding stops
  shortly past the window (anchored at the first real sample), targets
  rebase onto the decoder's pts domain, tolerance is floored at a quarter
  slot, and the stall guard tracks pts progress rather than any output.
  The extractor reports the covered span; a prefix-only decode falls back
  to the retriever instead of being stretched over the full window.
- YUV→NV21 conversion precomputes column maps (no per-pixel Long
  division), bulk-copies identity-scale packed luma, reuses the NV21
  scratch array, and handles 10-bit planes (16-bit samples with valid
  bits on top, gated on interleaved chroma stride) instead of reading
  the low byte into near-black noise. Retriever fallback distinguishes
  method exceptions (breaker after 3) from missing timestamps (longer
  streak, periodic re-probe) and scales before rotating.
- `Writer.finish()` compaction verifies every rename, recounts the
  contiguous on-disk prefix and its bytes, recomputes fingerprints over
  the survivors, and recomputes the exact capture rate from the final
  landed count. A truly static video window downgrades to a photo only
  when hash motion AND fingerprints both agree (fingerprints now sample
  head/middle/tail windows). A failed cover leaves no file behind, so it
  can never abort publish; HARDWARE-config bitmaps get a software-copy
  retry at encode time; all-frames-failed reports the encode error, not
  "nothing to import"; audio is validated after the muxer stops.
- Failure reporting is honest and localized end to end: framework text
  is logged, never shown; known causes map to `lw_import_oom`,
  `lw_import_source_gone`, or the detailed decode-failed sentence.
  Repository save/publish errors use localized strings, an empty
  metadata file counts as an empty library (not corruption), the video
  preflight storage check no longer doubles the estimate, sub-1fps
  exact rates survive validation when uncontradicted, and
  `probeVideo` falls back to MediaExtractor metadata for containers the
  retriever reports nothing for. A codec-pass OOM now falls back to the
  retriever's scaled path instead of aborting.
- UI: persistent import-error snackbar with Retry (no longer vanishes on
  timeout), toolbar Back routes through the leave dialog, pickers refuse
  to launch during an import/probe, progress is indeterminate until the
  first frame lands, and a preview-audio error turns sound off instead
  of recreating a player every tick.
- Root cause of the long-running "This job has not completed yet" /
  "Import failed" reports: `Writer.add()` scanned frame-encode
  `Deferred`s with `getCompletionExceptionOrNull()` unguarded. On a
  still-running job, kotlinx `JobSupport` throws
  `IllegalStateException("This job has not completed yet")`, aborting
  the import whenever a frame encode was in flight at the next frame —
  i.e. most videos, intermittently on faster ones. The scan now only
  inspects completed jobs (regression test
  `encodeJobScan_runningDeferredMustNotThrow` pins the semantics), and
  the error filters treat that message as technical text, never shown.
- The worker also gained a progress-stall watchdog (90 s without a
  progress callback fails the job with a timeout result) and a 10-minute
  overall deadline, a decoupled progress scope (a missed cancel can no
  longer hold completion hostage via structured-concurrency join), a
  distinct terminal-notification id (WorkManager removes the foreground
  id on completion), and a single fixed unique-work name observed via
  `getWorkInfosForUniqueWorkFlow` (timestamped names accumulated zombie
  ENQUEUED works the UI re-adopted forever). The ViewModel distinguishes
  waiting-to-start from decoding, offers Restart after 90 s stale, lets
  a stale zombie be replaced instead of locking out all future imports,
  clamps progress monotonic per work id, prunes finished work, and
  resubscribes its observation flow on failure instead of freezing.

### Living Widgets hardening

- Imports are streamed and staged, and only published after encoding
  completes (frames are closed/flushed but deliberately not fsynced one by
  one; the cover and metadata are fsynced); cancelled imports no longer
  leave partial sets.
- Metadata writes are atomic with automatic backup recovery, and library
  reads fail closed without deleting files or widget bindings.
- Added exact per-widget set binding, a reconfigurable config activity, and a
  non-exported receiver for tap/slide/pin callbacks.
- Rendering now uses WorkManager, exact widget sizing, a RemoteViews memory
  budget, and reduced-quality fallbacks instead of relying on the broadcast
  window.
- Slideshow alarms survive reboot/force-stop and are repaired by the watchdog;
  RTC wall-clock scheduling replaces boot-relative timing.
- Added storage accounting, orphan cleanup, quota/free-space guards, and a
  Storage panel with load-failure recovery.
- Added launcher-animation limitations and per-widget render diagnostics.