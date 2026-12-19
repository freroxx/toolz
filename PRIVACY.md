# Privacy Policy for Toolz

Toolz keeps most data on this device. The app has no analytics, ads, or tracking SDKs. There is no Toolz account to create. Whisper has its own sign-in, described below. Toolz does not sell data.

Contact: frerox.toolz@gmail.com

Rule for everything below: **network happens only when you tap the feature**,
plus the scheduled/startup checks listed here. Idle app makes no network calls
except Whisper realtime/push (only if you signed into Whisper), periodic update
checks (always scheduled; auto-download only if enabled in Settings), Toolz News
sync (scheduled 6-hourly; the Settings toggle gates display, not sync — see
Toolz News), the AI model-catalog warmup and device-specs prefetch at app start
(see AI Assistant and Music/catalog sections), and WorkManager jobs you
scheduled yourself.

## What runs on the device

Processing in this section happens on this device. If a feature needs a network step first, the bullet says so.

- **Background Remover** — ONNX Runtime Mobile 1.32.0 inference on your photos.
  Models download once from GitHub Releases (see `docs/BR-MODELS.md`), then inference,
  guided-filter matting, and PNG export are fully offline.
- **Scanner / barcodes** — ZXing (`com.google.zxing:core` 3.5.4) on-device.
  No ML Kit, no cloud vision.
- **Text recognition** — Tesseract4Android 4.8.0 (Latin script), on-device.
- **Media conversion / audio tags** — FFmpeg (`ffmpeg-kit-lts-16kb` 6.1.7) + Media3,
  on-device. YouTube audio path uses yt-dlp binary on-device after stream URLs resolve.
- **Calculator / converters** — Exp4j math engine, on-device.
- **PDF text layer** — `android.graphics.pdf.PdfRenderer` + pdfbox-android 2.0.27.0,
  on-device. No cloud PDF service.
- **Passwords, notes, notifications, clipboard, tasks, focus data** — Room database
  encrypted with SQLCipher (`net.zetetic:sqlcipher-android` 4.21.0, key in
  `EncryptedSharedPreferences` AES256-SIV/GCM via `util/security/KeyManager.kt`),
  settings in DataStore `settings`, AI keys in `EncryptedSharedPreferences`
  (`ai_settings`; on devices where the encrypted-preferences stack is unavailable
  the app falls back to private plaintext storage `ai_settings_plain` and flags
  this in the UI). `allowBackup=false`. Note: an unprotected backup archive
  is a plain zip containing readable exports (the SQLCipher passphrase is
  never exported; restore re-encrypts under the destination device's own
  key) — treat that file as a secret (the
  app warns you before export). PIN/password protection wraps the whole
  archive; a 6-digit PIN is only 1,000,000 offline guesses, so use a real
  password for sensitive backups.
- **Whisper keys:** The P-256 ECDH identity key pair (ECDH is a method for two
  devices to agree on a shared secret) and the P-256 signing key are held in
  Android Keystore. The X25519 identity seed, the SPK and OPK private keys (the
  private halves of the signed prekey and one-time prekeys), and ratchet session
  secrets are wrapped (encrypted) with a Keystore AES-256-GCM key
  (`whisper_protocol_wrap_key`), so the stored form cannot be read as the key
  itself.
  Room tables `whisper_messages` and `whisper_outbox` hold **ciphertext only**
  (encrypted message text). Separately, incoming messages you have opened on this
  device keep a readable copy (a plaintext snapshot) in
  `whisper_plaintext_vault`. That copy is sealed with a Keystore AES-256-GCM key
  and stored inside the same SQLCipher database. The app keeps it across sign-out,
  wipes it when you clear local Whisper data, and does not upload it.
- **LAN scan / traceroute probes** — subnet scan, ARP/mDNS, and `ping -c 1 -W 2 -t TTL`
  traceroute run locally (traceroute requires Shizuku). Traceroute sends ICMP/TCP
  packets to the target you typed; no per-hop ASN web lookup is performed by the
  traceroute path. On Android 17 and newer, the system gates traffic to your
  local network behind the Local network permission (same Nearby devices group
  as Nearby Wi-Fi). Toolz asks for it only when you first open a LAN feature in
  the Network Power Suite, and only the scan, mDNS, and wake-on-LAN operations
  need it. Internet features, DNS checks, and Shizuku traceroute never do.
- **Live Update notifications (Android 16 and newer)** — user-started timers,
  focus sessions, recordings, and downloads may be promoted by the system to a
  status-bar chip with a live countdown or progress. This changes only how the
  notification is displayed. No content changes, nothing leaves the device,
  and you can turn Live Updates off per app in system notification settings.
- **Health Connect steps sync (optional, off by default)** — only if you turn
  on “Sync to Health Connect” in Step Counter settings and grant the Health
  Connect step permissions. Sync is one-way, from Toolz to Health Connect:
  each finished day is written once as a step total (Toolz never writes a day
  that is still in progress), so other health apps can read your Toolz step
  history on the same device. Toolz reads back only the daily total for a day
  it is about to write, to avoid double-counting after an interrupted sync.
  Nothing is uploaded to a network service by this feature. Turning the
  setting off stops all future syncs immediately.

## Network — only when you tap (plus the scheduled/startup checks above)

### Overview / Public IP
- `https://api.ipify.org?format=json` → `https://ipapi.co/json/` →
  `https://ipinfo.io/json` → `https://ifconfig.me/ip` (4 fallbacks, 5 s timeouts,
  `NetworkViewModel.fetchPublicIp`). Trigger: Overview → Public IP → Refresh / auto on
  screen open. Sends: your IP is inherently visible to the endpoint; response (IP/ISP/ASN)
  is shown and logged locally.

### Speed test / latency
- Download mirrors: `https://speed.cloudflare.com/__down?bytes=25000000`,
  `https://proof.ovh.net/files/10Mb.dat`, `https://speed.hetzner.de/100MB.bin`
  (10 s capped, `SpeedTestEngine`). Upload: 8 MiB random bytes to
  `https://speed.cloudflare.com/__up`. Latency: TCP connect to `1.1.1.1:443` ×5 idle
  + sampled loaded. Trigger: Diagnostics → Speed Test → Run.

### DNS / Wi-Fi
- DNS Benchmark: DoH JSON to the provider's `dohUrl` you selected
  (`data/network/DnsProviderLibrary.kt` — Cloudflare, Google, Quad9, AdGuard,
  NextDNS, Mullvad, OpenDNS, CleanBrowsing, ControlD, Comodo Secure DNS, Yandex
  + family variants) +
  TCP `:53` fallback + optional DoT `:853` handshake. Web-search DoH factory
  (`data/search/dns/DohClientFactory.kt`) uses the same public resolvers when you set
  custom DNS in Web Search. Trigger: DNS → Benchmark / applying private DNS via
  `Settings.ACTION_WIFI_SETTINGS` / `Settings.ACTION_PRIVATE_DNS_SETTINGS` deep-links.
  Shizuku is not required; all features degrade gracefully without it.

### Web Search
- Search engines you query (DuckDuckGo `html.duckduckgo.com`/`lite.duckduckgo.com`,
  Brave, Bing, Mojeek, Qwant, Yahoo, Presearch, Marginalia) + suggestion APIs
  `https://api.bing.com/osjson.aspx`, `https://api.qwant.com/v3/suggest`.
  Trigger: typing/searching in Web Search. Your query goes to the engine you chose.

### AI Assistant (optional, your keys)
- Default provider Groq; supported: ChatGPT, Groq, DeepSeek, OpenRouter, OpenCode Zen/Go,
  Gemini, Anthropic/Claude (`data/ai/`). Keys you paste are stored in
  `EncryptedSharedPreferences` (see the plaintext-fallback note above) and sent only
  to the provider you selected, only when you ask. Two categorization exceptions run
  without a direct tap, and only if you have configured a Groq key. Notification Vault
  sends the app name and package name of apps it could not categorize with its built-in
  rules (never notification text) to Groq to assign a category. Focus Flow sends the
  app name and package name of apps it could not classify with its built-in rules to
  Groq when Focus Flow loads usage stats on Wi-Fi and offline mode is off. Focus Flow
  AI tips, when you open them,
  send the names, usage times, and categories of your top 10 apps by usage, the names
  of apps flagged as heavy distractions, and any custom instructions you entered, to
  Groq. AI catalog fetches from `https://toolz-app.vercel.app/` (same backend as
  Device Specs) run at app start when the cache is stale, and on the loading path when
  "Live model catalog updates" is enabled (on by default). No AI keys are bundled
  with the app.

### Password breach check
- The app runs the breach check when you save a new or changed password, tap
  a card's check, or run a manual vault Scan (paced, never automatic on
  launch). It sends only the first 5 hex characters of the SHA-1 hash of
  that password to `https://api.pwnedpasswords.com/range/…` (Have I Been
  Pwned k-anonymity range API, `util/password/PwnedCheck.kt`) and matches
  the remainder locally. The password itself never leaves the device; only
  the 5-character hash prefix does. Saving still succeeds if the check
  cannot reach the network.

### Music / lyrics / catalog
- Lyrics: `https://lrclib.net/api/`, with Lyrist (`lyrist.vericatch.com`) and
  lyrics.ovh (`api.lyrics.ovh`) as fallbacks; fallback queries send the
  artist/title you are looking up. Music catalog/stream resolve: YouTube InnerTube
  (public web key from `local.properties` `INNER_TUBE_API_KEY`, falls back to
  NewPipeExtractor on-device), direct `https://www.youtube.com/` stream URLs,
  `https://toolz-app.vercel.app/` for catalog/device specs. At app start the
  device-specs prefetch (`LoadingViewModel`) sends your `Build.MODEL` (falling
  back to `Build.DEVICE`) as the `model` query to `GET /api/specs` on that
  backend, at most once per 15-day cache window, and loads the returned image.
- Media Downloader: TikTok / Instagram / remote YouTube via the deployed
  `toolz-downloadz-api` (`DOWNLOADZ_API_URL` from `local.properties`, defaulting
  to `https://toolz-downloadz-api.vercel.app` when unset — there is no embedded
  API key). Each use creates an anonymous guest session (`POST
  /api/v1/client-sessions`) keyed by a stable random installation UUID stored
  in the private `downloadz_guest` preferences, so that identifier is sent to
  the download server when you download. YouTube fallback chain is InnerTube →
  NewPipe → yt-dlp on-device.

### Background Remover model downloads
- `https://github.com/danielgatis/rembg/releases/download/v0.0.0/…` (u2netp, ISNet,
  BiRefNet) + `https://github.com/PeterL1n/RobustVideoMatting/releases/…` (RVM).
  Trigger: Model Hub → Download (Pro/Ultra ask for Wi-Fi consent on metered
  connections). Verified by size + SHA-256 (see `docs/BR-MODELS.md`); quarantine on mismatch.

### Updates
- `https://api.github.com/repos/freroxx/toolz/releases/latest` (GitHub Release API) +
  fallback `https://freroxx.github.io/toolz/update_manifest.json`
  (`data/update/UpdateConstants.kt`). Manifest is Ed25519-signed; verification
  is fail-closed (`UpdateRepository.kt`) — a missing/invalid signature means
  "no update", so a tampered manifest can't forge the `minimumVersionCode`
  floor (Whisper is blocked below it) or swap a download URL.
  Trigger: Settings → update check, an app-start check when more than 24 h have
  passed since the last one, and the periodic 24-hour `UpdateCheckWorker`
  (always scheduled; only automatic downloading is gated by the
  auto-update setting, off by default). Downloads APK assets from GitHub Releases.

### Toolz News
- `GET https://toolz-app.vercel.app/api/news` + `GET https://toolz-app.vercel.app/api/news-version`
  (`data/news/NewsApi.kt`, base URL in `di/NewsModule.kt`). Sends: `appVersion` and
  `platform=android` query params; no personal data, no identifiers.
- Triggers: app start (`LoadingViewModel` fire-and-forget `syncIfStale`, 8 s capped);
  dashboard foreground (`DashboardScreen` → `NewsViewModel.checkNotifications` →
  `syncAndNotify`); periodic 6-hour `NewsCheckWorker` (`MainActivity.scheduleNewsCheck`,
  `NetworkType.CONNECTED` + battery-not-low, stale-gated 6 h); manual refresh
  (Settings → Toolz News → Check for news / `syncNow`).
- Default ON (`SettingsRepository.newsEnabled` defaults to `true`); toggle in Settings
  (`NewsViewModel.toggleNews`). The toggle gates whether news items are shown
  (popups/notifications; critical items bypass it) — it does not stop the
  background sync itself. Sync is stale-gated (6 h) and single-flight.

### Community skins
- Opening the Skins catalog or App Skin screens fetches
  `GET https://toolz-app.vercel.app/api/skins` with `appVersion` and
  `platform=android` params (stale-gated 6 h, `SkinApi`/`SkinRepository`).
  Submitting a skin you created POSTs its name, author string, and skin
  definition (including its built-in `fontId`) to the same backend; status checks
  send your submission IDs. Nothing is sent until you open those screens or
  submit.

### Fonts (on-demand downloads and local imports)
- Six expressive/popular open-source fonts (`Bricolage Grotesque`, `Plus Jakarta
  Sans`, `DM Sans`, `Outfit`, `Atkinson Hyperlegible`, and `Fraunces`) plus
  System Default are bundled in the app and work fully offline.
- Tapping any other font in **Settings → App Skin → Fonts** downloads its `.ttf`
  file once over HTTPS from a commit-pinned `google/fonts` URL
  (`https://raw.githubusercontent.com/google/fonts/<commit>/...`), verifies its
  SHA-256 checksum, and caches it locally in app-private storage (`filesDir/fonts/`).
  No personal data, analytics, or font usage history is sent; no background fetch
  ever happens.
- Importing a custom `.ttf` or `.otf` font copies it solely into app-private
  storage (`filesDir/custom_fonts/`). Custom fonts are never uploaded; when you
  use **Share my look**, a custom font is replaced with `system`.

### Whisper messaging (only if you sign in)
- Backend: your Supabase project (`SUPABASE_URL`, `SUPABASE_ANON_KEY` from
  `local.properties`) — PostgREST (`profiles`, `messages`, `message_reactions`,
  `friends`, `whisper_blocks`, `whisper_prekeys`, `whisper_push_targets`,
  `whisper_typing_signals`, `whisper_stories`, `whisper_story_recipients`,
  `whisper_story_views`, `whisper_story_reactions`,
  `whisper_story_publish_quota`, `whisper_groups`, `whisper_group_members`,
  `whisper_group_messages`, group events/invites/receipts/typing/reactions/
  join-requests, `whisper_devices`, quotas), Realtime (broadcast + postgres changes as
  fallback), Storage bucket `whisper-avatars`, Edge Functions
  (`whisper-attest`, `whisper-bundle-fetch`, `whisper-bypass-verify`,
  `whisper-delete-account`, `whisper-image-upload`, `whisper-image-delete`,
  `whisper-legacy-migrate`, `whisper-push-send`, `whisper-signup-gate`,
  `whisper-story-sweep`).
- Anti-mod attestation (no personal data): every `whisper-*` edge call
  carries `X-App-Package` (applicationId), `X-App-Cert-Sha256` (SHA-256 of
  the app's signing certificate) and `X-App-VersionCode` headers
  (`data/whisper/PlayIntegrityAttestor.kt` — local-only, computed from the
  platform PackageManager; no Google API, no Play Integrity dependency). The
  server enforces package + version always, and the certificate fingerprint
  when the `OFFICIAL_CERT_SHA256` secret is configured server-side
  (`supabase/functions/_shared/attest.ts`, inlined into `whisper-bundle-fetch`,
  `whisper-image-upload` and `whisper-signup-gate`; the
  standalone `whisper-attest` endpoint returns your build's verdict) and
  answers 428 "Unofficial build blocked" otherwise. Headers carry no
  personal data — package name, cert fingerprint, version code only.
  `whisper-push-send` is a Database Webhook (service-role auth, never sees
  client headers) and is deliberately not gated.
- Push: UnifiedPush wake pings (`WhisperPushService`, no Google dependency in
  the app itself). With the embedded FCM fallback distributor (requires Google
  Play Services or microG on-device) the payload is RFC 8291-encrypted
  (aes128gcm + RFC 8292 VAPID) before it reaches Google's push service — message
  pings carry only `{whisper_new_message, senderId, messageId}`, friend-request,
  group, and story pings additionally carry the sender/poster/group names and
  IDs needed to render the notification, and **no message text ever leaves your
  encryption**. With an external
  UnifiedPush distributor (ntfy/NextPush), that distributor's server sees the
  same content-free wake JSON. Endpoints and Web Push keys stored in
  `whisper_push_targets`.
- Images: plaintext is AES-256-GCM sealed on-device, PNG-wrapped
  (`WhisperImageCipherTransport`, magic `WZ1` + CRC32), uploaded via
  `whisper-image-upload` (ImgBB host `i.ibb.co`/`ibb.co`) or Supabase Storage for
  avatars. Downloads are allowlisted to those hosts (SSRF guard; the single
  permitted redirect is re-validated, with the project's own Storage host
  accepted on redirect).
- Encryption: long-term identity is P-256 ECDH (AndroidKeyStore) + P-256 signing
  for prekeys; sessions use X3DH (X25519) → Double Ratchet (X25519 + HKDF (a key
  derivation function) + AES-256-GCM, `WhisperX3DH-v1` / `WhisperRatchetRoot` info
  strings, direction-bound AAD (additional authenticated data tied to the sending or
  receiving direction)). Version 3 (v3) ratchet messages are designed for per-message
  forward secrecy, within these limits: consumed v3 keys are retained in a bounded
  on-device window (≤400 per session) and opened incoming messages keep a
  Keystore-sealed local copy (up to 20,000 per account, same SQLCipher database,
  never uploaded), so a snapshot of the unlocked app/device can still expose
  already-opened history. The v2 multi-key envelope fallback (static ECDH) has no
  forward secrecy. Earlier wording that claimed forward secrecy for every message
  was wrong. Whisper uses a custom end-to-end encryption protocol. It received an
  internal code audit in December 2026 (1:1 v2/v3 crypto and session storage,
  group/Daily Ups sealing, local persistence, Supabase SQL/edge surfaces); that
  audit is not an independent or third-party security audit or certification, and
  Whisper must not be described as "independently audited" or guaranteed secure
  on its basis. The audit's headline findings (X3DH identity/signer pinning,
  rotation-certificate minting, group-log integrity, signup/username/bundle
  metering) were fixed in the December 2026 follow-up pass; remaining
  residuals are documented in `docs/WHISPER.md` §14 (first-contact TOFU windows,
  group-chain publishing scheduled next release, legacy-AAD flag pending
  fleet counters, profiles presence product decision).
  The server and the push relay can see who talks to whom (usernames and IDs,
  timestamps, and ciphertext). They do not receive readable message text.
  Auth: `username@u.whisper.local`
  + password (≥10 chars), or 64-char hex token → `SHA-256(token)@whisper.toolz.app`.
  Lose the token, lose the account. Delete Account calls `whisper-delete-account`
  (server wipes data before GoTrue deletion) then wipes local sessions/Room.
  Legacy token accounts (pre-2026 truncated-email era): token login first tries
  the current full-hash derivation; on a miss it probes the three legacy
  derivations once each, signs a legacy hit straight back out, and first tries
  to migrate automatically via the `whisper-legacy-migrate` edge function
  (Auth admin API, records the retired identity in `whisper_legacy_disabled`
  and re-keys the same account in place, preserving its UUID, profile,
  friends, and history). Only if that server migration is
  unreachable does it fall back to the manual "Legacy account found — tap
  Migrate" prompt (30-day window).
- Presence/typing (same for everyone): `last_seen_at` stamps update while the
  app is in the foreground and `whisper_public_profiles`/discover report them
  directly; typing signals are always sent while typing (8-second freshness).
- Enumeration hardening: discover paging stays quota-guarded (60 pages/hour);
  username-availability checks move to the `whisper_check_username_available()`
  RPC (30 checks/hour for signed-in callers, 1-bit boolean answer; the
  December 2026 audit found the anon path insufficiently metered — tracked
  residual, see `docs/WHISPER.md` §14); profile search keeps its
  2-character minimum query gate.
- Delete-for-everyone writes a sender-only tombstone that the server content
  guard explicitly allows (all other payload edits stay immutable).
- Daily Ups (only if you use them): a story is ONE photo — GPS/device EXIF are
  stripped and the result is re-audited byte-for-byte before anything ships
  (`WhisperDailyUpPhotoPreprocessor`); the upload goes through the same sealed
  image host path (ImgBB receives opaque sealed bytes, asked to expire the
  object after 24 h) and the copy auto-expires server-side (lifetime is
  rewritten by the database, not by the client). Distribution is one sealed
  descriptor per friend, addressed only to your CURRENT friends at post time —
  friends added later never see it, and up to 5 posts per UTC day. Your own
  delete capability never goes to anyone else. View receipts are optional per
  post; reaction emojis are visible to the poster even when receipts are off
  (one emoji per viewer, toggleable). The wake ping for a new up carries
  `{whisper_story_new, posterId, posterName, storyId}` — the poster's name
  rides it, like message pings; muted friends' ups are silenced client-side.

## Privileged access (only when you enable it)

- **Accessibility services (off by default):** Android starts each service only
  after you enable it in system Settings, and you can turn it off there. All four
  services are declared with `canRetrieveWindowContent=true`, which allows the
  service to read content from the active window. None of them uploads the content
  it reads.
  `FocusFlowAccessibilityService` and `CaffeinateAccessibilityService` react to
  window changes. They read the foreground app's package name and window class
  name. Focus Flow uses that information for the app limits you set. Caffeinate
  Auto uses it to keep the screen on in apps you list.
  `PurgeShotAccessibilityService` can start for screenshot events even if the
  Toolz process is not running. It reads notification and window event text to
  look for screenshot words. It acts on a match only if the PurgeShot setting is on.
  `CleanerAccessibilityService` ("Toolz Cleaner Auto-clear") reads the system
  Settings app information window only during an auto-clear run you start. It taps
  Clear cache for each app you selected.
- **Shizuku (optional):** read-only privileged listing (`Android/obb` leftovers),
  `pm trim-caches`, and the ping-TTL traceroute above. Deletes always go through
  the app trash/restore pipeline, never over Shizuku.
- **Notification Listener (Notification Vault):** captures notifications locally into
  encrypted Room for your own auditing. Notification content is never uploaded;
  the only network use is the optional Groq app-categorization of name/package
  described under AI Assistant.
- **Usage Access (Focus Flow / Cleaner):** per-app usage/cache sizes, on-device only.
- **All-files access + media access (Cleaner / Converter / Music / PDF):** finding
  leftovers/junk, indexing local media you picked. Each requested with an in-app
  explanation; features degrade gracefully without optional grants.
- **Autofill + biometric/device-credential (Password Vault):** credential
  filling and unlock run locally and require strong biometrics or the device
  credential — no secret is filled before authentication succeeds. The
  vault's only network use is the optional breach check above.
- **Alarms / boot / notifications:** `SCHEDULE_EXACT_ALARM`/`USE_EXACT_ALARM`,
  `RECEIVE_BOOT_COMPLETED`, `POST_NOTIFICATIONS`, foreground-service types
  (camera/specialUse, health, microphone, mediaPlayback, dataSync) for timers,
  recorder, music, clipboard, conversion. These permissions do not add background
  collection beyond the scheduled jobs and features described above.
