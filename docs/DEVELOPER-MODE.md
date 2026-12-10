# Developer Mode

Developer Mode is Toolz's on-device sandbox and diagnostics console. It ships in
release builds behind a visible Settings switch, but every fixture and diagnostic
is local. There is no account, no upload path and no telemetry: reports leave only
when the user copies them or chooses a destination in the system share sheet.

Developer Mode is a released feature, not a beta. The console top bar carries no
beta tag; the locked panel explains what the console does before it is enabled.

## Naming and contracts

- User-facing copy uses **Developer Mode**, **Developer console**, **sandbox** and
  **fixture**. Avoid “demo mode”, “mock” and “spoofed” in UI text.
- Internal identifiers are stable: `SpoofGate`, `spoofAll()`, `spoof_*` preference
  keys and the `DevSpoof` logcat tag.
- The master switch is the final gate. When it is off, every tool reads live data
  and the console shows its locked panel.
- Sandbox fixtures are in-memory values. They must not be written into real Room
  tables, MediaStore, user files or network requests.
- Destructive developer actions always require confirmation first. These are
  clearing every Room table, resetting fixtures or Developer Mode, running a
  crash test, restarting the app, and resetting onboarding. Low-risk clears (cache,
  logcat, test notifications) run immediately; cache clear never touches
  files, databases or preferences. Enabling or disabling sandboxes never
  restarts the app automatically.

## Entry

- **Settings → Developer Mode** controls the master switch. The developer console
  row is visible only while Developer Mode is on. Navigation waits for the
  DataStore write to finish, so the console cannot open before its flag is saved.
  If the write fails, the switch reflects the stored value and a snackbar reports
  that Developer Mode could not be enabled or turned off.
- `Screen.DeveloperMode` is also reachable from the optional shake gesture. A stale
  back-stack entry still renders the locked panel when the master is off.
- Enabling uses a warning dialog that explains fixtures, blocked live data and the
  version-change reset.
- Shake-to-open is opt-in in the console **System tab → Behavior** and only
  fires while Toolz is in the foreground. The accelerometer listener is
  registered only while Developer Mode and shake-to-open are both enabled.
- Turning Developer Mode off dismisses any open command palette and returns every
  tool to live data immediately. The per-tool selection is kept for the next
  session; **Reset Developer Mode** clears it.

## Console layout

The top bar shows the active sandbox count and a command palette. The console has
four tabs:

### Overview

- Master power card with the current sandbox count.
- Active sandbox chips. Tapping a chip opens its tool; the chip's remove
  action returns that one sandbox to live data. **Manage all sandboxes**
  opens the full list and its configurators.
- **Presets**: Showcase, Edge cases, Travel, Sensors lab and Chaos (every
  `DevToolId` entry, all 19). Applying a preset is one atomic write that
  sets the master switch, the exact sandbox set and the fixture values.
- Live runtime stats: heap (used/max), native heap, thread count, uptime and
  density, plus a heap-pressure chart of the last 48 one-second samples with
  a 75% warning guide.
- Diagnostic report summary with a route to Diagnostics.

### Sandboxes

- Search, an **Active** filter and group filters across all 19 sandboxes.
- Grouped list rows keep the set scannable. Tapping a row opens the configurator;
  the switch turns that sandbox on or off without opening the sheet.
- Each row shows the tool, its network-policy pill and a fixture-accurate
  summary, grouped under section headers that carry the group name with
  active/total counts.

The configurator is a bottom sheet with the live fixture summary, active switch
and editable fixture fields. Nine of the 19 sandboxes expose field specs
(Battery, Steps, Network, Sensors, Device, Music, Cleaner, Timers, QR); the
other ten use a fixed fixture and the sheet says so. Where specs exist,
**Randomize** picks a random value for each slider and flips each switch
(text fields are left unchanged), while **Reset values** restores that tool's
fields to `SpoofParams()` defaults. Neither action touches any other tool's values.
Slider writes happen on release. Text writes are debounced by 350 ms and
local edits survive DataStore echoes. Pending text is flushed on dismissal
or disposal. The sticky footer opens the live tool screen and dismisses the
sheet once.

### Diagnostics

- **Diagnostic report**: copy or share an on-device snapshot containing app/build,
  device, process, runtime, appearance, active sandbox names and crash-lab history.
  This report never includes raw log lines.
- **Fast report**: generate one Markdown (`.md`) file with app/build/device
  identity, active sandbox names, crash details, the stack trace and up to 300
  WARN/ERROR records. Crash-time logs are preserved even when the current session
  has already produced enough warnings to fill the budget. The adjacent info
  button explains the flow in plain language. The file stays local until the user
  chooses a destination in the system share sheet. The command palette exposes the
  same action as **Share fast report**.
- **Logcat**: merges the local `DevLogHub` ring buffer with an app-PID logcat
  stream. Full-system scope requires authorized Shizuku. The viewer supports live
  tail, severity filters, text search, copy-all, copy warnings/errors and a true
  clear. Clearing empties the local hub and applies a cutoff so stale system lines
  do not immediately reappear. A failed fetch surfaces as an error notice
  with the reason, so a broken or timed-out logcat is distinguishable from
  an empty stream. Tailing runs only while Diagnostics is visible and
  the screen is resumed; switching tabs or backgrounding the app stops it. The
  logcat child process has a watchdog, and oversized records keep their parent
  line so stack traces remain readable.
- **Crash lab**: crash-on-next-launch plus the Null pointer, Illegal state,
  Not responding (ANR) and Out of memory (OOM) tests. History is written
  before the failure and survives the crash. If the history
  write fails, the test aborts with an error snackbar and the app keeps running.
- **Crash history**: at most the newest 20 events are stored; the card shows
  the latest 6 newest-first and expands to all of them.
- **Notification lab**: six real test notifications on app channels with the stable
  ID band `60001–60006`. Sending respects `POST_NOTIFICATIONS`; cancel only removes
  that band. The matrix reflects notifications currently active in the system, not
  just IDs sent during this process.

### System

- Application and build context, refreshed from the running process.
- Appearance context: theme, language, font scale and layout direction are
  read-only summaries managed in Settings, with a route into Settings.
- Behavior: shake-to-open.
- Session: explicit **Restart app**, **Preview onboarding** (opens the
  welcome flow now, keeping all data) and **Reset onboarding**.
- Android SDK override: pick **Real (API n)** or a simulated older API level.
  The offered levels are API 26 to 31 and API 33 to 36, never above the device
  API level. Use this to test version-gated tools.
  The choice persists in the `toolz_dev_sdk` SharedPreferences, and
  `SdkCompatibility` clamps it to `[O, Build.VERSION.SDK_INT]` on read and
  write so it can never spoof upward.
- Storage: cache, files and database sizes, with refresh and an immediate
  **Clear cache** (no confirmation; files, databases and preferences are
  untouched) that reports the bytes actually freed, or why files could not
  be removed.
- Room inspector: read-only table names and row counts. `sqlite_%`,
  `room_%` and `android_%` bookkeeping tables are skipped; application
  tables are listed by name (no redaction) with a row count, or
  `unreadable` when the count query fails.
- Preferences inspector: sorted, bounded and redacted for secrets, tokens, keys,
  passwords and cryptographic material.
- Screen launcher and system/community links, including the Toolz Discord.
- **Danger zone**: clear all Room tables, reset fixture values and reset Developer
  Mode. Each action asks for confirmation.

## Sandbox data model

- `DevToolId` is the single source of truth for the 19 tools: enum order is
  the console order, and each entry carries its stable `spoof_*` preference
  key, title, subtitle and network policy. Group, icon, field specs and the
  open route are extensions on the enum in `SpoofToolSpecs.kt`.
  `SettingsRepository.spoofKeyMap` is derived from that enum, so a new sandbox
  cannot silently lose its persisted flag.
- `SpoofGrid(master, flags)` computes effective state. Persisted per-tool flags do
  not bypass the master switch.
- `SpoofParams` is persisted as one JSON value. Parsing tolerates malformed,
  missing, non-finite and out-of-range values by falling back or clamping; text is
  capped at the documented limits.
- Master changes, enable-all, presets, fixture reset and the version reset are
  atomic DataStore edits. A preset cannot leave the master on with a half-applied
  tool set.
- `SpoofGate` is the hot read path used by tool ViewModels. `SpoofSandboxException`
  is the fail-closed guard for network-backed sends such as Whisper. In
  `WhisperRepository`, `sendMessage` and `sendEncryptedImage` throw it before
  any network call while `DevToolId.WHISPER` is sandboxed. The Whisper hub,
  chat, group, Daily Ups, auth, and profile ViewModels also check
  `gate.sandboxed(DevToolId.WHISPER)`. They render `FakeWhisperSandbox`
  fixtures and refuse the real writes they guard while the sandbox is active.
- Tool screens render fixture-shaped content. A slim global banner above the
  navigation host (`Sandbox · <tool> · fixture data`, with a red star) names
  the active sandbox on any mapped tool screen and opens the console on tap.
  It is hidden on the Dashboard and Developer Mode routes (Settings maps to
  no tool). The dashboard star and long-press dialog likewise identify an
  active sandbox and can turn it off. The quick-fix dialog stays open and
  surfaces a write failure instead of silently closing. `routeToDevTool()`
  in `DevRouteMap.kt` is the only route-to-sandbox map; the reverse
  (tool-to-open-route) lives in `SpoofToolSpecs.kt` (`openRoute`).

## Version changes and reset

`SettingsRepository.ensureDeveloperModeVersion()` runs from `MainActivity.onCreate`.
When the version code changes it atomically:

- turns the master switch off;
- turns all 19 sandbox flags off;
- clears crash history and the crash-on-next-launch marker;
- keeps shake-to-open and fixture values, which carry no live-data risk.

**Reset Developer Mode** applies the same reset on demand. **Reset fixture values**
restores `SpoofParams()` defaults without changing the current sandbox selection.
The Settings subtitle reflects the live count: `Off · local console locked` when
the master is off, `On · console unlocked` when no sandbox is active, or
`On · N sandbox(es) active · console unlocked`.

## Fast reports and crash recovery

- `ToolzApplication` installs a process-wide uncaught-exception handler before the
  rest of startup, independent of Developer Mode. The handler chains to the
  previous handler so normal crash reporting and the system dialog still run.
- On failure it synchronously writes `files/fast_reports/pending_crash.json` with
  the exception, stack trace, app/device identity and the WARN+ logcat lines for
  the dying PID. The write uses a temporary file plus rename.
- On the next launch `MainActivity` shows a crash-recovery popup
  (`FastReportCrashPopup`, `ui/screens/diagnostics/FastReportPopup.kt`) at
  the app root, above the normal UI. **Fast report** generates and shares
  the Markdown file, and only clears the snapshot once the share handoff
  succeeds. If no app accepts it, the popup stays open with an error.
  **I don't mind** (or the close icon, scrim or back) clears it without
  sharing. The info button sits beside the action whenever the popup is
  idle. A snapshot that cannot be parsed is discarded on that launch.
- Manual reports use the same Markdown shape and do not require a crash. Reports
  are written to `cache/fast_reports/toolz-fast-report-<timestamp>.md`, the newest
  12 are kept, and `FileProvider` exposes the cache path to the system chooser.
- Report generation is pure and unit-tested in `FastReportFormatter.kt`; the
  Android crash capture and sharing layer lives in `FastReport.kt`.

## Privacy

- Diagnostics are generated locally and never uploaded by Toolz.
- The diagnostic report excludes raw log lines. Fast reports include bounded
  WARN/ERROR records and the crash stack trace. Both include active sandbox names;
  the diagnostic report also includes crash-lab history. Neither includes clipboard
  contents, tokens or account data.
- Toolz does not read messages, files, photos, passwords or account details to
  build a fast report.
- Share opens the system chooser; the app does not choose a destination. Discord is
  a manual paste handoff: `https://discord.gg/aAswRUerwh`, also linked in
  Settings → About.
- Preference snapshots redact sensitive key/value pairs before display.

## Source map

| Area | Files |
|---|---|
| Console shell (`ui/screens/developer/`) | `DeveloperModeScreen.kt`, `DeveloperConsole.kt`, `DeveloperConsoleComponents.kt`, `DeveloperCommands.kt` |
| Tabs (`ui/screens/developer/`) | `DeveloperOverviewTab.kt`, `DeveloperSandboxesTab.kt`, `DeveloperDiagnosticsTab.kt`, `DeveloperSystemTab.kt` |
| Pure catalogs | `data/developer/DevModels.kt`, `data/developer/DevFormatters.kt`, `data/developer/DevLogcat.kt`, `ui/screens/developer/DevPresets.kt`, `ui/screens/developer/DevRoutes.kt`, `ui/screens/developer/DevToolFilters.kt`, `ui/screens/developer/SpoofToolSpecs.kt` |
| State/actions | `ui/screens/developer/DeveloperModeViewModel.kt` |
| Components (`ui/screens/developer/components/`) | `DevWidgets.kt`, `SpoofSandboxRows.kt`, `SpoofConfiguratorSheet.kt`, `LogcatViewer.kt`, `RuntimeStatsCard.kt`, `CommandPalette.kt`, `CrashHistoryCard.kt`, `RouteLauncherSheet.kt`, `SpoofQuickFix.kt`, `DevRouteMap.kt`, `SpoofSandboxState.kt` |
| Crash-recovery popup | `ui/screens/diagnostics/FastReportPopup.kt` (`FastReportCrashPopup`, `FastReportInfoButton`, `FastReportInfoDialog`) |
| Data layer (`data/developer/`) | `DevToolId.kt`, `SpoofParams.kt`, `SpoofGrid.kt`, `SpoofGate.kt`, `SpoofSandboxException.kt`, `SpoofSim.kt`, `DevLogHub.kt`, `DevAppInfoCollector.kt`, `FastReport.kt`, `FastReportFormatter.kt`, `DevUiOverrider.kt`, `ShakeDetector.kt`, plus the `Fake*Sandbox` fixtures in this directory (Cleaner, Clipboard, Music, News, Notepad, Notification, Search, Tasks, Whisper) and `FakeRecorderSandbox.kt` in `ui/screens/sensors/` |
| Persistence | `data/settings/SettingsRepository.kt`, `ui/screens/settings/SettingsViewModel.kt` |
| Entry points | `ToolzApplication.kt`, `MainActivity.kt` (app root package), `ui/screens/settings/SettingsScreen.kt` |

## Verification

Focused JVM tests cover fixture parsing, key coverage, effective sandbox state,
presets, field specs, route mapping, report formatting, crash-log budgeting,
logcat parsing/merging and the notification ID band:

```bash
./gradlew :app:testDebugUnitTest --tests 'com.frerox.toolz.developer.*'
./gradlew :app:compileDebugKotlin
```

Manual checks:

1. Master off: Settings console row hidden, stale route shows the locked panel,
   every sandbox inert.
2. Enable: warning appears, console opens after the write completes, no locked
   flash.
3. Enable all: all 19 flags and the master switch update atomically without a
   relaunch; use **Restart app** when a tool needs a cold process.
4. Apply a preset: exact tool set and fixture values persist across process death.
5. Configurator: sliders commit on release, text survives echoes, pending text is
   flushed on dismissal, the tool route opens once, tools without field specs
   show the fixed-fixture notice, and **Randomize** / **Reset values** affect
   only that tool's fields (Randomize leaves text unchanged).
6. Logcat: tail pause/resume, app/system scope, severity and text filters, clear,
   copy, Shizuku fallback, and a tail that stops on tab change/background.
7. Crash lab: the history event exists before the crash; crash-on-next-launch
   fires once.
8. Fast report: the Diagnostics action and its info dialog open, the generated
   `.md` contains app/device identity, active sandboxes and WARN+ logs, the share
   sheet lists one file, and **Share fast report** works from the palette.
9. Crash recovery: after a deliberate cold-start crash, the popup appears on the
   next launch. **Fast report** shares and clears the snapshot; **I don't mind**
   clears it without sharing; the info dialog opens from both the popup and the
   Diagnostics action.
10. Notifications: send all six, cancel only the band, restore permission state.
11. System: cache clear reports freed bytes, Room/prefs refresh, report redaction,
    destructive confirmations.
12. Dashboard star, in-tool sandbox banner and long-press quick fix work for
    every mapped route, including the failure path that keeps the dialog open
    with an error; the banner is hidden on Dashboard and Developer Mode, and
    tapping it opens the console.
