<p align="center">
  <img src="https://i.ibb.co/jvt7B2Cy/toolz-glass-icon-dark-bg.png" alt="Toolz" width="160" />
</p>

<h1 align="center">Toolz</h1>

<p align="center">
  <strong>52 tools in one Android app.</strong><br/>
  <em>Offline tools run on-device. GPL-3.0. No ads or analytics SDKs.</em>
</p>

<p align="center">
  <a href="https://github.com/freroxx/toolz/releases"><img alt="Latest release" src="https://img.shields.io/github/v/release/freroxx/toolz?display_name=tag&style=flat-square&color=6750A4" /></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white&style=flat-square" />
  <img alt="Kotlin 2.5.0" src="https://img.shields.io/badge/Kotlin-2.5.0-7F52FF?logo=kotlin&logoColor=white&style=flat-square" />
  <img alt="Jetpack Compose" src="https://img.shields.io/badge/Jetpack%20Compose-UI-4285F4?logo=jetpackcompose&logoColor=white&style=flat-square" />
  <img alt="Material 3 Expressive" src="https://img.shields.io/badge/Material%203-Expressive-E8DEF8?style=flat-square" />
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/License-GPL%20v3-blue?style=flat-square" /></a>
</p>

<p align="center">
  <a href="https://toolz-app.vercel.app">🌐 Website</a> &nbsp;·&nbsp;
  <a href="https://github.com/freroxx/toolz/releases">📥 Download</a> &nbsp;·&nbsp;
  <a href="CONTRIBUTING.md">🤝 Contributing</a> &nbsp;·&nbsp;
  <a href="SECURITY.md">🔒 Security</a> &nbsp;·&nbsp;
  <a href="ACCESSIBILITY.md">♿ Accessibility</a> &nbsp;·&nbsp;
  <a href="https://discord.gg/aAswRUerwh">💬 Discord</a>
</p>

---

## ✨ Why Toolz?

Toolz combines timers, converters, a password vault, media tools, and sensor tools in one Android app. Tools that do not need a network run offline. Features such as web search, the built-in browser, Whisper, media downloads, and optional AI providers need a network connection.

| | |
|---|---|
| 🏠 **One Home** | 51 dashboard tools in 6 categories, plus the Network Power Suite screen (52 tools total), with pinned favorites and a floating status pill |
| 🔒 **Privacy by Default** | Offline tools run on-device. Passwords, notes, and notifications are stored in the local SQLCipher database |
| ⚡ **Deep Integration** | Quick Settings tiles, homescreen Living Widgets, and system Autofill |
| 🎨 **Material 3 Expressive** | Jetpack Compose UI with Material 3 Expressive components and adaptive layouts |
| 🧰 **No ML Kit** | On-device OCR with Tesseract, QR and barcode scanning with ZXing, and media conversion with FFmpeg. No Google ML Kit dependency |

---

## 📱 Screenshots

Real captures from the current release in both styles — **Liquid glass** and **Material 3 Expressive**. The full set of 32 labeled captures lives in [`fastlane/metadata/android/en-US/images/phoneScreenshots/`](fastlane/metadata/android/en-US/images/phoneScreenshots/) (numbered best-first); the best eight are below.

### Liquid glass

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" alt="Toolz dashboard in Liquid glass style with frosted glass navigation" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" alt="Toolz Media Downloader in Liquid glass style" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.jpg" alt="Toolz Periodic Table in Liquid glass style" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8.jpg" alt="Toolz Calculator in Liquid glass style" width="180" />
</p>

### Material 3 Expressive

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" alt="Toolz dashboard in Material 3 Expressive style" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" alt="Toolz Music Player now playing in Material 3 Expressive style" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.jpg" alt="Toolz synced lyrics in Material 3 Expressive style" width="180" />
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7.jpg" alt="Toolz Stopwatch with lap timeline in Material 3 Expressive style" width="180" />
</p>

---

## 📦 Tool Catalog

Toolz includes **50+ tools**, grouped below into 9 sections. In the app, 51 of them are dashboard entries across 6 dashboard categories (see `DefaultToolCatalog.kt`, the single source of truth for the dashboard registry); the 52nd, the Network Power Suite, is an additional in-app network screen rather than a dashboard entry. The dashboard's Smart Search bar is a search feature, not a separate tool, so it is not counted twice:

<details>
<summary><strong>⏱️ Time &amp; Productivity</strong> (8 tools)</summary>

| Tool | Description |
|---|---|
| **Timer** | Precise countdown engine with background persistence and physics-based alarms |
| **Stopwatch** | High-resolution performance timing with lap tracking and millisecond accuracy |
| **Pomodoro** | Deep focus cycles (25/5/15) with session tracking and non-intrusive notifications |
| **World Clock** | Global time synchronization and timezone management for international teams |
| **Calendar** | Native scheduling and event management with Material 3 expressive design |
| **Todo List** | Priority-driven task management with physics-based interactions and due date filters |
| **Caffeinate** | System-level screen-awake utility with quick settings tile integration |
| **Focus Flow** | Productivity analyzer that tracks app usage and provides actionable flow scores |

</details>

<details>
<summary><strong>🚀 AI &amp; Utilities</strong> (4 tools)</summary>

| Tool | Description |
|---|---|
| **AI Assistant** | Optional conversational agent (bring your own provider API key) with chat summaries and contextual guidance |
| **Search** | Dashboard entry to the built-in browser: ad-blocking, custom DNS controls, and tab management. The dashboard search bar (Smart Search) also routes plain-language queries to the matching tool or the browser |
| **Notepad** | Multimedia notes with PDF, image, audio, and file attachments |
| **Web to App** | On-device APK &amp; Android Studio project builder for live URLs and offline HTML/ZIP bundles, with certificate-pinned remote control |

</details>

<details>
<summary><strong>💾 Media &amp; PDF</strong> (9 tools)</summary>

| Tool | Description |
|---|---|
| **Music Player** | Local audio hub with lyrics, playlist management, and Media3 background playback |
| **Media Downloader** | Save YouTube, TikTok, and Instagram Reels with quality picker and background downloads |
| **Voice Recorder** | Studio-quality audio capture with pause/resume and searchable library |
| **File Converter** | FFmpeg-powered media transformation for video, audio, and image formats |
| **PDF Reader** | Native document viewer with text extraction and document summary support |
| **Background Remover** | Background removal with an ONNX model that runs on-device after a one-time, SHA-256-verified model download. No model is included in the APK |
| **Living Widgets** | Animated homescreen widgets for looping GIF/video frames, photos, and photo slideshows |
| **File Cleaner** | Storage management utility to reclaim space and remove redundant cache |
| **Sound Meter** | Real-time decibel analysis for monitoring environmental noise levels |

</details>

<details>
<summary><strong>🔦 Light &amp; Optics</strong> (6 tools)</summary>

| Tool | Description |
|---|---|
| **Flashlight** | Dynamic LED control with steady, strobe, SOS, and disco modes |
| **Screen Light** | High-brightness display utility with adjustable color and brightness |
| **Magnifier** | Digital zoom tool for reading micro-text and inspecting hardware |
| **Scanner** | High-speed recognition engine for QR codes and industrial barcodes |
| **QR Generator** | Create shareable codes from text, credentials, or network configs |
| **Light Meter** | Photometric sensor utility for measuring ambient Lux levels |

</details>

<details>
<summary><strong>📐 Sensors &amp; Navigation</strong> (7 tools)</summary>

| Tool | Description |
|---|---|
| **Compass** | Magnetic orientation with bearing tracking and heading visualization |
| **Bubble Level** | Dual-axis spirit level for high-precision alignment and leveling |
| **Speedometer** | GPS-based velocity tracking with peak speed and distance metrics |
| **Altimeter** | Elevation tracking via barometric pressure and GPS data |
| **Step Counter** | Fitness pedometer with daily goals, trends, and distance analysis |
| **Ruler** | Calibrated on-screen measurement for physical objects |
| **Color Picker** | Visual color extraction: identifies HEX/RGB values via the camera |

</details>

<details>
<summary><strong>🧮 Math &amp; Conversion</strong> (5 tools)</summary>

| Tool | Description |
|---|---|
| **Calculator** | Scientific math engine with expression history and modular layouts |
| **Unit Converter** | 96 units across 13 categories: length, weight, temperature, area, volume, speed, time, digital storage, energy, force, pressure, power, and currency (static demo exchange rates, not live rates) |
| **Tip Calculator** | Rapid bill splitting and tip calculation for group dining |
| **BMI Calculator** | Health metric analyzer with TDEE and nutrition guidance |
| **Equation Solver** | Advanced solver for linear, quadratic, and complex equations |

</details>

<details>
<summary><strong>🔐 Security &amp; Privacy</strong> (6 tools)</summary>

| Tool | Description |
|---|---|
| **Password Vault** | SQLCipher-encrypted credential storage with biometric-or-device-credential unlock, reuse detection, and Autofill |
| **Password Generator** | High-entropy random key generator with customizable complexity rules |
| **Clipboard History** | Local archive for managing and retrieving past clipboard segments |
| **Notification Vault** | Searchable local log of system notifications for privacy auditing |
| **Smart Encrypter** | AES-256 text and file encryption for secure data transfer |
| **Purge Shot** | Auto-expiring screenshots (30 sec → 1 month) with triple-redundant detection and undo |

</details>

<details>
<summary><strong>📊 Device &amp; System</strong> (6 tools)</summary>

| Tool | Description |
|---|---|
| **Device Info** | Deep hardware diagnostics and system property inspection |
| **Battery Info** | Live stats on level, health, temperature, voltage, estimated capacity, and charge counter where the device exposes them |
| **Periodic Table** | Interactive scientific reference for element properties |
| **Flip Coin** | Physics-simulated decision maker for random selection |
| **Network Tweaks** | Wi-Fi diagnostics and advanced connectivity optimization |
| **Network Power Suite** | In-app network screen with overview, Wi-Fi analyzer, optimizer profiles, DNS, diagnostics, and traffic sections (not a dashboard entry) |

</details>

<details>
<summary><strong>💬 Communication &amp; Messaging</strong> (1 tool)</summary>

| Tool | Description |
|---|---|
| **Whisper** | Custom-protocol end-to-end encrypted, friends-only messenger with email-free sign-in and offline delivery (beta; v3 messages forward-secret) |

</details>

---

## 💬 Whisper: Encrypted Messaging (Beta)

Whisper is Toolz's built-in messenger: a friend-gated, end-to-end encrypted chat layer with its own Supabase backend.

- **E2EE:** X25519 identity keys (Tink, constant-time) with a P-256 signing/envelope identity in AndroidKeyStore → X3DH-style handshake → Double Ratchet sessions (AES-256-GCM). The server stores ciphertext only.
- **No-email sign-in:** username + password, or a random 64-char token (hashed on-device before transmission).
- **Friend-gated:** no messaging until a friend request is accepted. Blocking is enforced in the client and at the database level.
- **Realtime delivery:** broadcast channels + postgres-change polling + UnifiedPush wake pings for killed apps.
- **Offline-first:** messages sealed and queued (Room outbox, FIFO ≤100) while offline, auto-flushed by WorkManager when back online.
- **Rich features:** read receipts, typing indicators, replies, reactions, image sharing, delete for everyone, hide chats, mute & block.

> **Beta notice:** Whisper uses a custom end-to-end encryption construction. It received an internal code audit in December 2026 (crypto/session, groups, Daily Ups, local persistence, Supabase SQL/edge); that audit is not a third-party security certification, and Whisper must not be described as independently audited or guaranteed secure. Only v3 ratchet messages are designed for forward secrecy, subject to the documented limits (consumed-key retention, on-device plaintext caches, v2 fallback). See [`WHISPER.md`](docs/WHISPER.md) §3.4/§14 and [`PRIVACY.md`](PRIVACY.md) for residuals.

---

## 📥 Install

Toolz ships as a **sideloaded APK** via GitHub Releases. No Play Store account required.

**[→ Download the latest release](https://github.com/freroxx/toolz/releases)**

### Architecture guide

| APK | Devices |
|---|---|
| `arm64-v8a` | ✅ Most modern Android phones (recommended) |
| `armeabi-v7a` | Older 32-bit ARM devices |
| `x86_64` | Most emulators and x86_64 environments |
| `x86` | Older x86 emulator/device setups |

> **Note:** Whisper push notifications require Google Play Services (or microG) for the embedded FCM distributor. De-Googled devices can use any external UnifiedPush distributor (e.g. [ntfy](https://ntfy.sh) or NextPush). All other tools work without either.

### In-App Updates

Toolz includes a built-in updater: it checks GitHub releases automatically so you can update directly from the app.

---

## 🔨 Build From Source

### Requirements

- **Android Studio** (latest stable)
- **Android SDK**: compileSdk 37, targetSdk 37
- **JDK 17**
- **Device or Emulator**: Android 8.0+ (minSdk 26)

### Build

```bash
# macOS / Linux
./gradlew assembleDebug

# Windows
.\gradlew.bat assembleDebug
```

Import the project into Android Studio, let Gradle sync, then build or run directly on a device.

Optional configuration: copy `local.properties.example` to `local.properties` to set the Supabase URL/anon key (Whisper), the InnerTube API key, and the Media Downloader API URL. All of these are injected as `BuildConfig` fields with safe defaults, so the build works without them. Whisper stays unconfigured until a Supabase URL is set, InnerTube falls back to NewPipeExtractor when its key is blank, and the media downloader defaults to the hosted API URL in `local.properties.example`.

---

## 🛠️ Tech Stack

> Verified from `gradle/libs.versions.toml` + `app/build.gradle.kts` (AGP 9.5.3, compileSdk 37, targetSdk 37, minSdk 26, JDK 17)

| Layer | Libraries |
|---|---|
| **Language / Build** | Kotlin 2.5.0, KSP 2.3.10, Hilt 2.61 (DI + WorkManager), kotlinx-coroutines 1.11.0, kotlinx-serialization 1.13.0 |
| **UI** | Jetpack Compose BOM 2026.12.00, Material 3 `1.5.0` with in-tree Expressive components, Navigation Compose 2.9.8, Coil 3.6.3, Glance 1.3.0-alpha02 (widgets) |
| **Data** | Room 2.8.5, SQLCipher 4.21.0, DataStore 1.3.0, Security Crypto 1.1.0, WorkManager 2.12.0 |
| **Network** | Retrofit 3.0.0 + Moshi 1.15.2, OkHttp 5.5.1 + DnsOverHttps, Ktor 3.6.2 |
| **Media / Camera** | Media3 1.11.1, CameraX 1.7.0, FFmpeg Kit LTS 6.1.7 (`ffmpeg-kit-lts-16kb`), youtubedl-android 0.18.1, NewPipeExtractor 0.26.5 |
| **Vision / Docs** | ZXing core 3.5.4 (QR/barcode), Tesseract4Android 4.8.0 (OCR), PdfBox-Android 2.0.27.0, AndroidSVG 1.4 |
| **Background Remover** | ONNX Runtime Mobile 1.32.0, with SHA-256 pinned models downloaded on demand |
| **Whisper Backend** | Supabase BOM 3.9.0 (auth/postgrest/realtime/storage), Tink Android 1.24.0 (X25519), UnifiedPush connector 3.3.6 + embedded-fcm-distributor 3.1.0 |
| **System** | Shizuku 13.1.5 (optional), Biometric 1.4.0, Health Connect client 1.1.0 (opt-in steps sync), AI providers over OpenAI-compatible HTTP endpoints (Gemini, ChatGPT, Groq, Claude, DeepSeek, OpenRouter); no Google GenerativeAI SDK |

---

## 📱 Permissions & Privacy

All permissions are requested with in-app explanations and degrade gracefully if denied.

<details>
<summary>View full permissions table</summary>

| Feature Area | Permissions | Purpose |
|---|---|---|
| **Core / Network** | `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE`, `NEARBY_WIFI_DEVICES`, `ACCESS_LOCAL_NETWORK` (Android 17+, LAN scans only), `WAKE_LOCK` | Web Search, AI providers, updates, Wi-Fi diagnostics |
| **Camera / Light** | `CAMERA`, `FLASHLIGHT` | Scanner, magnifier, color picker, flashlight + QS tile |
| **Audio / Music** | `RECORD_AUDIO`, `MODIFY_AUDIO_SETTINGS` | Voice recorder, sound meter, Media3 player |
| **Location / Motion** | `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `ACTIVITY_RECOGNITION`, `HIGH_SAMPLING_RATE_SENSORS` | Speedometer, altimeter, compass, step counter |
| **Files / Media** | `READ_MEDIA_AUDIO/IMAGES/VIDEO`, `READ/WRITE_EXTERNAL_STORAGE` (≤SDK 32), `MANAGE_EXTERNAL_STORAGE` | Music indexing, PDF, converter, cleaner |
| **Alarms / Productivity** | `SCHEDULE_EXACT_ALARM` (≤SDK 32), `USE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `VIBRATE`, `USE_FULL_SCREEN_INTENT`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS` | Timer, Pomodoro, calendar alarms, boot restore, alarm notifications |
| **Calendar** | `READ_CALENDAR`, `WRITE_CALENDAR` | Calendar events, phone-calendar import, CalDAV sync |
| **Background Services** | `FOREGROUND_SERVICE` + types (`HEALTH`, `MICROPHONE`, `MEDIA_PLAYBACK`, `DATA_SYNC`, `CAMERA`, `SPECIAL_USE`) | Tool services, step counter, voice recorder, music, clipboard, caffeinate, conversions |
| **Focus Flow** | `PACKAGE_USAGE_STATS`, `BIND_ACCESSIBILITY_SERVICE`, `SYSTEM_ALERT_WINDOW` | App-usage analysis, focus limits |
| **Notification Vault** | `BIND_NOTIFICATION_LISTENER_SERVICE` | Local notification log, stored on-device |
| **Cleaner** | `BIND_ACCESSIBILITY_SERVICE`, `QUERY_ALL_PACKAGES`, `KILL_BACKGROUND_PROCESSES`, `rikka.shizuku.permission.API_V23` (Shizuku) | Clear cache automation, read-only obb listing |
| **Purge Shot** | `BIND_ACCESSIBILITY_SERVICE`, screenshot observer | Auto-expiring screenshot queue |
| **Password Vault** | `USE_BIOMETRIC`, `BIND_AUTOFILL_SERVICE` | Biometric-or-device-credential unlock, credential filling (SQLCipher) |
| **Updates / Sharing** | `REQUEST_INSTALL_PACKAGES`, `REQUEST_DELETE_PACKAGES`, `QUERY_ALL_PACKAGES` | In-app updates, share/intent handlers |
| **Whisper Push** | UnifiedPush service | Wake pings only (senderId/messageId, no content) |
| **System Extras** | `WRITE_SETTINGS`, `BLUETOOTH`/`BLUETOOTH_CONNECT` | Caffeinate screen timeout, accessories |

</details>

> **Privacy principles:** Background Remover (after its one-time model download), OCR, QR, FFmpeg, calculator, PDF, the vault (except the breach check's hash-prefix lookup on save/scan), clipboard, and notifications run fully on-device. Connected features (AI providers, web search, media downloads, Web-to-App remote control, updates, Whisper, and Background Remover model downloads) require network access. No analytics SDKs. No ads. See [`PRIVACY.md`](PRIVACY.md) for endpoint-by-endpoint details.

---

## ✨ Quick Start

1. **Pin favorites:** Long-press any tool on the dashboard to keep it front and center.
2. **Use Smart Search:** Type what you want to do in plain language. Search routes you to the matching tool or the browser.
3. **Add a Living Widget:** Place animated GIF/video frames, photos, or photo slideshows on your homescreen. (The Music, Pomodoro, Stopwatch, and Quick Actions Glance widgets are declared in the manifest but currently disabled.)
4. **Set up your vault:** Configure biometric-or-device-credential unlock for Password Vault Autofill.
5. **Set a Focus Flow app limit:** Track app usage and set a per-app limit in Focus Flow.
6. **Back up your data:** Export notes, passwords, and settings to a backup file.

---

## 🐛 Support & Contribution

| | |
|---|---|
| 📦 **Releases** | [github.com/freroxx/toolz/releases](https://github.com/freroxx/toolz/releases) |
| 💬 **Discord** | [discord.gg/aAswRUerwh](https://discord.gg/aAswRUerwh) |
| 🌐 **Website** | [toolz-app.vercel.app](https://toolz-app.vercel.app) |
| 🧪 **Early Access** | Alpha APKs shared in the Discord server (community channel, not maintained in this repo) |

Found a bug or have a feature suggestion? Open an issue or pull request, or post in the Discord server.

---

## ⚖️ Legal & Disclaimers

### 1. General "As-Is" Disclaimer & Limitation of Liability
Toolz is provided free of charge under the **GNU General Public License v3.0**, "as is" and without warranty of any kind, express or implied. Under no circumstances shall the author, developers, or contributors be held liable for any direct, indirect, incidental, special, exemplary, or consequential damages (including, but not limited to, loss of data, device malfunction, or business interruption) arising in any way out of the use or inability to use this software.

### 2. Sensor & Diagnostic Instruments
Utilities such as the Compass, Altimeter, Speedometer, Bubble Level, Sound Meter, and Hardware Diagnostics rely upon underlying device hardware sensors and OEM driver calibration. They are provided strictly for **informational, educational, and recreational purposes**. They must **never** be relied upon for life-safety, aviation, maritime navigation, professional surveying, or emergency operations.

### 3. Media Extraction & Third-Party Platforms
The Media Downloader utility is engineered strictly for **personal, non-commercial archiving** of user-owned media or publicly unencumbered content where the user has explicit permission or legal rights under applicable fair-use and private copying exceptions. Toolz does **not** bypass or circumvent Digital Rights Management (DRM) technologies (such as Widevine, FairPlay, or PlayReady). Users bear sole responsibility for ensuring their use conforms to applicable local laws, copyright statutes, and third-party terms of service.

### 4. Trademarks & Brand Ownership
All product names, logos, brands, and registered trademarks cited within this project (including *Android*, *Google*, *YouTube*, *TikTok*, *Instagram*, *FFmpeg*, *SQLCipher*, and others) belong entirely to their respective trademark holders. Reference to these brands does not constitute or imply any endorsement, sponsorship, or affiliation with the Toolz project.

---

## 🙏 Credits & Community

Toolz is an independent project, made substantially better by early adopters and contributors from the community (on the discord server):

| Contributor                            | Contribution                                                                                             | Profile |
|----------------------------------------|----------------------------------------------------------------------------------------------------------|---|
| **@** (`clickfun`)                  | Designed all of the official Toolz icon logos                                                            | [Discord Profile](https://discord.com/users/1525210658529083432) |
| **ARedstonePerson** (`aredstoneperson`) | Deep testing & feature proposals since the earliest beta/alpha releases (OG member)                      | [Discord Profile](https://discord.com/users/1368349335070179329) |
| **Luciano** (`luciano2996`)            | Conceived and suggested the Living Widgets tool                                                          | [Discord Profile](https://discord.com/users/327494558294343680) |
| **Idk** (`steventhatguy`)              | Conceived & provided detailed feature requirements for the Web to App tool                               | [Discord Profile](https://discord.com/users/1060399964838174770) |
| **Kreisler** (`itskreisler`)           | Diagnosed critical crashes (MIUI blur & navigation state), reported Notepad UI bugs, & feature ideas (New Clipboard tool) | [Discord Profile](https://discord.com/users/455456141330219009) |
| **Demo** (`demouser1991`)      | Suggested the liquid glass option to Toolz UI/UX                                                        | [Discord Profile](https://discord.com/users/1230816910468452454) |
| **PrncDENZ'_254KE** (`prncdenz_254ke`)  | Helped diagnose & fix an app crash (AI Assistant missing Ktor HttpTimeout dependency)                     | [Discord Profile](https://discord.com/users/971114628883046471) |
| **MinosPrime** (`tkodrift`)             | Major bug reports and suggestions (OG member)                                                            | [Discord Profile](https://discord.com/users/747397160558919692) |
| **Gigi_15** (`gigijpr0palestine_90200`) | Suggested adding the Italian language to Toolz (now available as Italiano)                               | [Discord Profile](https://discord.com/users/1387362642989154337) |
| **Wallstreet** (`wallstreet1660`) | Helped fix a crash related to the Shizuku binder's shell commands                         | [Discord Profile](https://discord.com/users/958901481409507328) |
| **ahhhhhhhhhhh** (`a4hhhhhhhhhh`) | Reported the App Forge keyboard blank-screen bug and the specs backend device-matching bug (`Nothing A059P` → `Samsung Galaxy A05`) | [Discord Profile](https://discord.com/users/1452053099655991356) |
| **meta.mk** (`meta.mk`) | Suggested adding direct unit value input/conversion to the Unit Converter tool (implemented) | [Discord Profile](https://discord.com/users/946116063408586832) |

*Report bugs with Developer Mode Fast Reports, open pull requests, or share ideas in the [Discord server](https://discord.gg/aAswRUerwh).*

---

## ⭐ Star History

<a href="https://www.star-history.com/?repos=freroxx%2Ftoolz&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=freroxx/toolz&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=freroxx/toolz&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=freroxx/toolz&type=date&legend=top-left" />
 </picture>
</a>

## 📄 License

Licensed under the **GNU General Public License v3.0**: see the [LICENSE](LICENSE) file for details.

Community health guidelines:
- [Code of Conduct](CODE_OF_CONDUCT.md)
- [Contributing Guidelines](CONTRIBUTING.md)
- [Security Policy](SECURITY.md)
- [Accessibility Statement](ACCESSIBILITY.md)

---

<p align="center">
  <img src="https://i.ibb.co/jvt7B2Cy/toolz-glass-icon-dark-bg.png" alt="Toolz" width="64" /><br/>
  <strong>Made with ❤️ by <a href="https://github.com/freroxx">freroxx</a></strong>
</p>
