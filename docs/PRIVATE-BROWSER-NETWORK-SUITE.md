# Private Browser + Network Power Suite: Architecture

Two Toolz tools, one story: browse clean, prove the network is fast. Architecture notes verified from code in this repository.

Contents:
1. Overview and honesty notes
2. Private Browser / Web Search
3. Network Power Suite + WiFi Tweaks
4. File inventory
5. Trailer audio script (~30s)
6. Demo beats
7. What not to claim

## 1. Overview and honesty notes

- Browser = privacy WebView + search with ad-blocking, custom DNS, and tabs (normal + private). Ad-block never eats main-frame navigations — only subresources (the one exception is the explicit DEV-SPOOF sandbox, which refuses even the main frame).
- Suite = 6-tab diagnostics (`OVERVIEW|ANALYZER|OPTIMIZER|DNS|DIAGNOSTICS|NETWORK`, `CONSOLE` hidden behind FAB hold 2s). System-level DNS presets need Shizuku; everything degrades to an honest banner, never a dead end.
- Offline truth: ad-block static + cached blocklists work offline; history/bookmarks/tabs are local and browsable offline. DNS benchmark, speedtest, public-IP, and mDNS need network/LAN.

## 2. Private Browser / Web Search

`ui/screens/search/SearchScreen.kt` (phases Idle|Loading|LoadingMore|Results) + `ui/screens/browser/WebViewScreen.kt` (primary `AndroidView(WebView)`, plus a separate fullscreen-video `AndroidView`, framed card, pull-to-refresh, reader view, and file chooser).

- Smart pill: `data/browser/BrowserAddressResolver.kt` routes DirectUrl → open tab immediately, else search. Suggestions (6) + history (5) dropdown.
- Results: category chips (All/Images/Videos), site-filter chips (top 4 hosts), long-press actions (bookmark/filter/share/copy), pagination to 500 with canonical dedupe.
- Engines: `util/network/AdBlockWebViewClient.kt` (`shouldInterceptRequest` blocks subresources via `AdBlockList.isMainBlocked()` + `isAdScriptUrl()`, returns empty 404) + `injectCosmeticFilter()` JS (ID/class sweep + `MutationObserver` + 1200ms delayed sweep + CSS fallback for `adsbygoogle/gpt`). `util/network/AdBlockManager.kt` parses plain/hosts (`0.0.0.0/127.0.0.1`) / ABP (`||domain^`), caches `filesDir/imported_blocklist.txt` (`#cache-version=4`), syncs when stale >24h.
- DNS UX: `SearchScreen.kt` `DnsSheet` (provider list + custom field + Run Benchmark + Apply Fastest). `DnsEngine.benchmarkTopProviders(limit=10,samples=4)` parallel socket probes, `weightedScore = l*0.6+j*0.25+p*0.15`. NextDNS without ID triggers a warning routing to setup.
- Tabs: shared `TabManager` between search + browser; private tabs isolated; `clearPrivateTabs()`; desktop UA applied before load; `capture/restoreTabState` preserves history/scroll. Grid UI `TabManagementScreen.kt` with favicon + preview bitmap. Per-origin Camera/Mic/Geo/Notification ASK/ALLOW/DENY in `SitePermissionsScreen.kt`.
- YouTube inline: `playVideo()` + quality sheet (MP3 vs heights) + WorkManager-tracked banners with progress/cancel and honest quality/error labels.

## 3. Network Power Suite + WiFi Tweaks

`ui/screens/network/NetworkSuiteScreen.kt` (dual VMs `WifiTweaksViewModel` + `NetworkViewModel`; hosts all six sections, with the NETWORK tab as its own `TrafficColumn`) + `WifiTweaksScreen.kt` (Overview/Analyzer/Profiles/DNS/Diagnostics tab bodies).

- Overview hero: SSID + `ScoreArc` + signal/link/channel + stability sparkline + IP/subnet/gateway/DNS/BSSID + live signal chart + Quick Fixes (journaled, reversible).
- Analyzer: `util/network/WifiSpectrumAnalyzer.kt` groups by band, `rssiToAirtime()`, 2.4GHz overlap penalties, picks `recommendedChannel` if load<1.5. 180dp spectrum canvas + recommended chips + security audit score. Export CSV/JSON.
- DNS tab: benchmark rows sorted by latency (`★ BEST` + `DoT ✓/—`, green <50 / amber <100 / red else), custom DoT field (`your-id.dns.nextdns.io`), presets (Secure quad9/adguard → Fast cloudflare/google → More), `Auto` restore needs Shizuku.
- Diagnostics: `util/network/SpeedTestEngine.kt runFullTest()` — idle latency x5 TCP `1.1.1.1:443`, download mirrors (Cloudflare 25MB, OVH, Hetzner, 10s cap, EMA), upload 8MiB POST, `BloatGrade.fromDelta`. Cancellable with history.
- Network tab: `util/network/NetworkScanner.kt scanSubnetDelta()` (24-parallel ICMP + ARP prime + `/proc/net/arp` second pass), `scanPorts([22,53,80,123,139,443,445,8080,8443,9000])`, `mdnsDiscover(_googlecast/_airplay/_ipp/_hap/_smb)`, `wakeOnLan` magic packet UDP:9, vendor via `OuiDatabase`.

## 4. File inventory

Browser:
- `ui/screens/search/SearchScreen.kt`, `SearchViewModel.kt`, `components/SearchBar.kt`, `SearchOptionsSheet.kt`, `SearchResultCards.kt`, `SearchFiltersSheet.kt`, `YouTubeNativePlayer.kt`, `AdBlockSettingsScreen.kt`, `AdBlockSettingsViewModel.kt`, `NextDnsSetupScreen.kt`
- `ui/screens/browser/WebViewScreen.kt`, `WebViewViewModel.kt`, `TabManagementScreen.kt`, `SitePermissionsScreen.kt`, `components/BrowserStartPage.kt`, `components/ReaderViewSheet.kt`, `components/DownloadsSheet.kt`
- `util/network/AdBlockWebViewClient.kt`, `AdBlockManager.kt`, `BlocklistManager.kt`, `data/browser/Adblocklist.kt` (declares `object AdBlockList`), `util/network/DnsEngine.kt`, `data/network/DnsProviderLibrary.kt`

Suite:
- `ui/screens/network/NetworkSuiteScreen.kt`, `WifiTweaksScreen.kt`, `WifiTweaksViewModel.kt`, `NetworkViewModel.kt`, `suite/PowerCards.kt`, `suite/SuiteComponents.kt`
- `util/network/WifiSpectrumAnalyzer.kt`, `NetworkScanner.kt`, `SpeedTestEngine.kt`, `DnsBenchmarkEngine.kt`, `DnsRealBenchmark.kt`

Permissions: `INTERNET`, `ACCESS_NETWORK_STATE`, `POST_NOTIFICATIONS` (download progress), `CAMERA` + `RECORD_AUDIO` (WebRTC per-origin), location for geolocation prompt, `NEARBY_WIFI_DEVICES (neverForLocation)` else location pre-T for scans, Shizuku `API_V23` for Private DNS / mobile-data / traceroute.

## 5. Trailer audio script (~30s)

Demo material: sample narration for a short demo video (about 30 seconds). The script below is illustrative demo copy, not a feature claim.

> [0:00 Phone: heavy news site loads, banners everywhere. Tap shield. Counter ticks: 14 blocked]
> "The web, without the weight."
> [0:06 SFX: banners collapse, layout snaps clean]
> "Ads die on the page. Trackers never load."
> [0:10 UI: DNS pill → Run benchmark → bars race → Apply Fastest, chip drops 120ms → 18ms]
> "And DNS gets faster, in one tap."
> [0:15 Beat change. Suite hero: MyWifi • WiFi6 • Score 92, signal graph pulsing]
> "Then prove it. Your WiFi, X-rayed."
> [0:21 UI: spectrum bars animate, speedtest needle sweeps: Download 342 / Upload 41 / Bloat A]
> "Crowded channel? Dead device? Slow DNS? Toolz finds it — and fixes it."

Alt 8s cutdown: "Open any site. Ads vanish. WiFi gets a score — and a fix."

## 6. Demo beats

Demo notes: a short walkthrough of the screens described above. The beats below show example flows only and add no feature beyond sections 1 to 4.

Browser:
1. Type → shimmer → results with favicons ("No Chrome, no bloat").
2. Shield toggle → `blockedRequests++` ticks live ("Watch ads die").
3. Heavy page → cosmetic filter collapses banners.
4. DNS benchmark race → Apply Fastest → latency chip drop.
5. Tab grid with live previews → Private segment.

Suite:
1. Overview hero + live signal graph.
2. Analyzer scan → spectrum bars → `Ch 11 ✓` chip.
3. DNS Run → `★ BEST Quad9 12ms` → preset → `Private DNS` toast.
4. Speedtest needle + traceroute hops streaming.
5. Device mesh (12 devices) → ports `80/443` → WoL wakes NAS.

## 7. What not to claim

- Do not say "VPN": it is DNS/ad-block/diagnostics, not a VPN tunnel.
- Do not say "blocks 100% of ads": first-party / sponsored placements and in-app ads can remain; cosmetic filter collapses known slots.
- Do not say "needs root": privileged tweaks use Shizuku, no root; without Shizuku presets show an honest warning.
- Do not say "incognito = invisible": private tabs are isolated locally; network/ISP visibility is unchanged.
