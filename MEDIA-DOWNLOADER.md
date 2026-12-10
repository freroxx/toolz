# Media Downloader: Architecture

In-app saver for YouTube, TikTok, and Instagram Reels. Architecture notes verified from code in this repository; every section names the source file.

Contents:
1. Overview and honesty notes
2. Supported sites
3. Quality ladder
4. Audio-only mode
5. Extraction chain
6. Background work
7. File inventory
8. Trailer audio script (~25s)
9. Demo beats
10. What not to claim

## 1. Overview and honesty notes

In-app saver for YouTube, TikTok, and Instagram Reels with quality picker, audio-only mode, and background downloads. UI copy is `YouTube • TikTok • Reels`.

- Only 3 platforms: YouTube (`youtube.com`, `youtu.be`, `youtube-nocookie.com`), TikTok (`tiktok.com`), Instagram Reels/posts only (`/reel`, `/reels`, `/p/`, `/tv/`, `/share`). Stories / profiles / explore are rejected as `Unsupported link`.
- Remote path goes through `toolz-downloadz-api` v1 (`POST client-sessions` + `POST extractions` with Bearer guest, opaque `extraction_id` / `asset_id`). No bearer, source media URL, or cookie is stored in WorkManager `Data` — only the opaque IDs plus display metadata (title, file name, mime type, and a thumbnail URL).
- Local YouTube fallback uses on-device `youtubedl-android` (yt-dlp binary, reflection only) + `NewPipeExtractor` + `InnerTube` fallback chain. No cobalt / yt-worker / pot code in the app — those live server-side inside `toolz-downloadz-api`.
- Quality ladder is honest: local probe via `catalogRepository.availableVideoHeights(url)` caps the list at the real max height. No fake 1080p on a 360p-only video.

## 2. Supported sites

`data/downloader/MediaDownloaderRepository.kt` — `detectPlatform()`, `sanitizeUrl()`:

- YouTube ID regex covers `?v=`, `youtu.be/`, `shorts/`, `embed/`, `live/`, `/v/`, 11-char `[a-zA-Z0-9_-]{11}`.
- `sanitizeUrl()` requires `https://` (auto-upgrades `http://`), max 2048 chars, rejects localhost / LAN / link-local (`10./192.168./172.16-31./169.254.` etc., mirrors API `clean_url()`).
- Paste helper strips trailing `.,;:!?)]}\'"` and extracts the first `https?://\S+`.

## 3. Quality ladder

`ui/screens/media/downloader/MediaDownloaderViewModel.kt` — `buildRemoteOptions()`, `buildLocalOptions()`, `converterAudioLadder()`:

- Remote (server assets `video|audio|image`): VIDEO max 8 rows (`resolution || {height}p || ext`, `isHd = height>=1080`), AUDIO direct max 3 (direct + converted list capped at 10 rows), gallery carousels become `Photo 1..N` (max 20, usable even in AUDIO mode), BOTH = video + images + direct audio + converted `M4A/WAV/OGG/FLAC` (excludes direct MP3 — server has no reliable direct MP3), capped 18 rows.
- Local (no server / YouTube fallthrough): empty probe = `1080p Full HD • merged if available / 720p HD / 480p SD / 360p Low / 240p Data saver`. Non-empty probe caps at real `maxH` (`2160p Ultra HD • merged` if >=2160, `1440p`, `1080p`, `720p`, `480p`, always `360p + 240p`). Default `720p`.
- Settings keys in `MediaDownloaderSettingsScreen.kt`: `1080p,720p,480p,360p,MP3,M4A,WAV,OGG,FLAC` — `mp4` intentionally absent.

## 4. Audio-only mode

`DownloadMode { VIDEO, BOTH, AUDIO }` — `ToolzConnectedButtonGroup: Video|Both|Audio`.

- Tapping clears the per-platform override so what you tap is what applies; re-extracts only if the effective mode changed, with `audio_only=true` sent to the API.
- Local AUDIO ladder: `MP3 Direct • 320k + M4A AAC + WAV lossless + OGG Vorbis + FLAC lossless` (`mp3` unhideable).
- Converter rows download base audio first (`SocialDownloadWorker` or `YouTubeMp3DownloadWorker`), store `pendingConversions[workId]` (DataStore `media_downloader_pending_conversions`, max 20), then fire `FileConversionService` on success with the enqueue message `Download started — converting to {label} next`.
- The base audio download saves to `Music/Toolz Downloads` (`audio/mpeg|mp4`, `IS_MUSIC + IS_PENDING`); the converted file itself lands in `Downloads/Toolz/<category>/` (`ConversionEngine.buildOutputFile()`).

## 5. Extraction chain

1. `MediaDownloaderScreen.extract()` → `normalizePastedUrl()` → `detectPlatform()` gate.
2. `MediaDownloaderRepository.extract(url, audioOnly)` on `Dispatchers.IO`: guest session (`SharedPrefs downloadz_guest/installation_id` UUID) → `extractV1`. TikTok/IG HTTP errors are mapped (`400|401|402|403|404|410|422|429|5xx`); YouTube falls through to local. Non-YouTube with no server configured = `TikTok/Instagram need server`.
3. Local YouTube builds `LocalYouTube(title=YouTube video {id}, thumb=h qdefault.jpg, maxresdefault.jpg tried first in UI)`.
4. ViewModel builds options, picks default (`autoSelect → preferred 720p → mode default → first`), records history (max 20, DataStore).
5. `downloadSelected()`: conversion → `downloadThenConvert`, remote → `SocialDownloadWorker`, local → `VideoDownloadWorker` or `YouTubeMp3DownloadWorker`.

## 6. Background work

All enqueues: `OneTimeWorkRequestBuilder + Constraints(CONNECTED) + Backoff EXPONENTIAL 30s + enqueueUniqueWork(REPLACE)`:

- `SocialDownloadWorker (TAG=toolz_social_download)` — creates the guest session inside `doWork()`, streams 32k chunks to `cache/social_{now}.ext`, then publishes to MediaStore: `Movies/Toolz` (video/mp4), `Music/Toolz Downloads` (audio), `Pictures/Toolz` (image) via `IS_PENDING 1→0`.
- `VideoDownloadWorker (TAG=toolz_video_download)` — yt-dlp format chain starting `bestvideo[height<=max][height<=1080][ext=mp4][vcodec^=avc1]+bestaudio[ext=m4a]/bestvideo…+bestaudio/best`, flags `--no-playlist --merge-output-format mp4 --concurrent-fragments 4 --retries 3` (plus `youtube:player_client=android,web` extractor args).
- `YouTubeMp3DownloadWorker (TAG=toolz_mp3_download)` — `bestaudio[ext=m4a]/bestaudio[ext=webm]/bestaudio → --extract-audio --audio-format mp3 --audio-quality 0`.
- Observer merges all three tags, sorts desc, keeps latest 10, reads `KEY_PROGRESS`. Foreground notification with Cancel action (`DownloadCancelReceiver`). Failures keep opaque IDs for `retryDownload()` (FAILED|CANCELLED only).

## 7. File inventory

- `ui/screens/media/downloader/MediaDownloaderScreen.kt` (943 lines)
- `ui/screens/media/downloader/MediaDownloaderViewModel.kt` (1676)
- `data/downloader/MediaDownloaderRepository.kt` (216)
- `data/downloader/DownloadzService.kt` (40), `DownloadzDtos.kt` (119), `DownloaderModule.kt` (77)
- `worker/SocialDownloadWorker.kt` (491), `worker/VideoDownloadWorker.kt` (660), `worker/YouTubeMp3DownloadWorker.kt` (351), `worker/MusicDownloadWorker.kt` (652)
- `ui/screens/media/downloader/DownloaderComponents.kt` + `MediaDownloaderSettingsScreen.kt` (history sheet, quality rows, per-platform prefs)
- Support: `data/catalog/CatalogRepository.kt` + `data/catalog/innertube/InnerTubeClient.kt` + `util/YtVideoMerge.kt` + `util/VideoQualityPolicy.kt` + `service/FileConversionService.kt`

## 8. Trailer audio script (~25s)

Demo material: sample narration for a short demo video (about 25 seconds, 0:00 to 0:25). Bracketed lines describe the on-screen demo flow.

> [0:00 SFX: paste *pop*. Phone screen: TikTok link pasted, dot lights green]
> "Found a video you love? Keep it."
> [0:05 UI: quality ladder slides up — 1080p, 720p, MP3]
> "YouTube, TikTok, Reels. Pick your quality — or grab just the audio."
> [0:12 SFX: download *whoosh*, progress bar fills, notification pings]
> "It downloads in the background, while you do anything else."
> [0:18 UI: Movies/Toolz opens, video plays offline]
> "Toolz Media Downloader. Save anything. Watch anywhere."

Alt 8s cutdown: "Paste the link. Pick the quality. Done — even as MP3."

## 9. Demo beats

Demo notes: a short walkthrough of the screens described above. The beats below show example flows only and add no feature beyond sections 1 to 7.

1. Paste → portrait payoff: TikTok link → skeleton crossfade → vertical 300dp card with title/uploader/views → `Download • 720p` → background % notification.
2. Honest HD: `youtu.be` Short → ladder capped at real max → pick 1080p → completion label `Title (720p, requested 1080p)` proves no upscaling lie.
3. Audio flip: switch Both to Audio (re-extracts `audio_only=true`), pick FLAC, see the converting message, wait for conversion to finish, then find the file in Downloads/Toolz/Audio.

## 10. What not to claim

- Do not say "downloads anything / any site": only YouTube + TikTok + Reels/posts.
- Do not say "4K always": ladder is capped by the real source; 2160p appears only when the source has it.
- Do not say "cobalt runs in the app": cobalt / yt-worker / pot are server-side; the app talks to `toolz-downloadz-api` plus local yt-dlp / NewPipe / InnerTube fallback.
- Do not promise no-watermark everywhere: TikTok path prefers no-watermark CDN but falls back honestly.
