# Background Remover: Architecture

On-device AI background removal via ONNX Runtime. Companion to `BR-MODELS.md` (model table is the source of truth for hashes/sizes — not duplicated here). Architecture notes verified from code in this repository.

Contents:
1. Overview and honesty notes
2. How it works (UX flow)
3. Pipeline stages
4. Export
5. File inventory
6. Trailer audio script (~22s)
7. Demo beats
8. What not to claim

## 1. Overview and honesty notes

Offline AI cutout that runs fully on-device via ONNX Runtime Mobile (`onnxruntime-android` 1.32.0, `gradle/libs.versions.toml:52`). No model weights ship inside the APK (only the ONNX Runtime native libraries do, via ABI splits) — models download on demand from the Model Hub, SHA-256 pinned (see `BR-MODELS.md`).

- 4 tiers: Fast 4.4MB (Apache-2.0, smallest/fast fallback), Portrait 14.3MB (GPL-3.0), Pro 178MB (default for new installs — `BackgroundModel.default() = PRO_DETAIL`, `BackgroundModel.kt:152` — research/non-commercial consent required), Ultra 224MB (MIT, 6GB RAM gate).
- 100% offline after the model is downloaded: pick → warmup → segment → matte → preview → save all local. Only model download needs network; Pro/Ultra are WiFi-gated unless explicitly allowed.
- No mask-brush editor. Refinement is automatic (guided filter + gradient refine + decontamination). User control is tier switch + background choice + zoom inspect + compare toggle.
- Ultra runs fixed `[1,3,1024,1024]` and closes its session post-inference to avoid killing the process; low-RAM devices are redirected to Pro with an honest message.

## 2. How it works (UX flow)

`ui/screens/media/BackgroundRemoverScreen.kt` — two-state `AnimatedContent(hasImage)`: `HeroPane` vs `EditorPane`.

1. Pick image: hero card + breathing Face icon + `Choose a photo` (`PickVisualMedia ImageOnly`, no storage permission needed) or `Setup model` if none. Deep-link `initialUri` (share/camera) auto-loads. Decode is stream-first, EXIF-fixed, capped 3072px.
2. Tier select: hub bottom sheet (`ModelHubComponents.kt`) lists Fast/Portrait/Pro/Ultra with size/license. Tap persists `bg_remover_prefs/selected_model_id`. Download shows live `downloadedBytes/total/speedBps`. Metered big-model triggers a WiFi consent dialog; Pro without consent fails with `RETRY_DOWNLOAD`, not a silent stall.
3. Missing model + photo = dim gate `Model needed → Open models`, never an infinite spinner.

## 3. Pipeline stages

`ui/screens/media/BackgroundRemoverViewModel.kt` — `BgStage IDLE|DOWNLOADING|WARMING_UP|SEGMENTING|MATTING|DONE|FAILED`, `RetryAction RETRY_DOWNLOAD|RETRY_PROCESS|OPEN_HUB|SWITCH_MODEL|PICK_IMAGE`.

- `WARMING_UP (compiling graph…) / SEGMENTING / MATTING (edge polish)` working scrim with model name + Cancel. Timeouts: 60s (Fast/Portrait), 120s (Pro/Ultra).
- `util/BackgroundRemoverEngine.kt`: bilinear upsample (1440 cap) → median 3x3 if entropy>0.65 → guided filter x1/x2 + gradient refine (forced full for Ultra/Pro/Portrait-RVM, `HIGH_QUALITY_MODEL_IDS:76`) → full-res alpha → colour decontamination (full/complex/noisy masks only, `:144-147` — a clean Fast mask can skip it) → in-place composite. OOM retries at half resolution (`BackgroundRemoverViewModel.kt:787-794`).
- Blank mask → `SWITCH_MODEL` suggestion (Ultra-specific hint); timeout → switch hint. Failures are inline cards, not toasts.

## 4. Export

- Canvas (`components/BackgroundCanvas.kt`): checkerboard, pinch 0.5x–4x (magnet 0.97–1.03 → 1x), `Isolated|Original` crossfade toggle.
- Background bar (`components/BackgroundOptionsBar.kt` + `BackgroundPickerSheet.kt`): Transparent / White / Color / Blur / Custom image (COVER/FIT + blur slider + dim).
- Action row: pre-result `Memory + Choose a photo`, post-result `Reset + Save PNG + Share`. `saveResultWithBackground()` composites exactly what the preview shows (WYSIWYG, `BackgroundRemoverViewModel.kt:891-918`) → `Pictures/Toolz/TOOLZ_BG_{ts}.png` via MediaStore (`:1016-1023`); **Share is different** — it sends the raw transparent cutout as-is via `cache/share + FileProvider(com.frerox.toolz.fileprovider)` (`:1048-1053`, wired at `BackgroundRemoverScreen.kt:259-270`), with no background baked in. Haptics on result/save.

## 5. File inventory

- `ui/screens/media/BackgroundRemoverScreen.kt`, `BackgroundRemoverViewModel.kt`
- `util/BackgroundRemoverEngine.kt`, `data/media/OnnxInferenceEngine.kt`, `data/media/MaskDecoder.kt`, `data/media/MaskQualityAnalyzer.kt`, `data/media/FastBlur.kt`, `data/media/BackgroundModel.kt`, `data/media/ModelDownloadManager.kt`
- `ui/screens/media/components/BackgroundCanvas.kt`, `BackgroundOptionsBar.kt`, `BackgroundPickerSheet.kt`, `ModelHubComponents.kt`
- Model truth: `BR-MODELS.md` + `data/media/BackgroundModel.kt` (`downloadUrl`, `expectedSha256`, `expectedSizeBytes`, `gatedOnWifi`, `requiresNonCommercialConsent`)

## 6. Trailer audio script (~22s)

Demo material: sample narration for a short demo video (about 22 seconds). The script below is illustrative demo copy, not a feature claim.

> [0:00 Phone: tap glowing card, photo grid opens, tap portrait]
> "One tap."
> [0:05 SFX: shimmer. Scrim text cycles: Warming up… Segmenting… Polishing edges]
> "No cloud. No upload. The AI runs right on your phone."
> [0:13 SFX: soft *pop*. Checkerboard cutout fades in, hair intact. Pinch to 4x]
> "Look at the hair."
> [0:17 UI: tap Blur chip, background melts. Tap Save PNG]
> "Toolz Background Remover. Studio cutouts, offline."

Alt 8s cutdown: "Pick a photo. The background just… disappears. On-device."

## 7. Demo beats

Demo notes: a short walkthrough of the screens described above. The beats below show example flows only and add no feature beyond sections 1 to 5.

1. Hero → pick portrait ("One tap").
2. Hub swipe Fast 4.4MB → Pro 178MB → Ultra 224MB, byte bar `142/224MB • 12MB/s`, auto-starts after download.
3. Scrim stages → checkerboard reveal, hair strands intact.
4. Pinch 4x edge inspect → `Isolated|Original` crossfade → Blur chip melt.
5. `Save PNG` → `Saved to Pictures/Toolz` → share sheet with transparent PNG.

## 8. What not to claim

- Do not say "Photoshop-quality on every photo": quality depends on tier; Fast is quick, Ultra is max.
- Do not say "works with zero download": first run downloads the model (4.4MB min); after that it is offline.
- Do not say "Pro is free for commercial use": Pro requires explicit research/non-commercial consent.
- Do not promise video background removal: still images only.
