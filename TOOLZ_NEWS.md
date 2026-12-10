# Toolz News Architecture

Remote announcements for the Toolz Android app, authored in the toolz-website
admin panel (`/admin/news`) and delivered through Upstash Redis + Vercel
serverless functions.

Two repos are involved, and paths below say which one they belong to.
Paths prefixed `toolz-website/` (for example `toolz-website/api/news.ts`)
are in the separate toolz-website repo. They do not exist in this repo.
Android paths (for example `app/src/main/java/com/frerox/toolz/data/news/NewsDto.kt`)
are in this repo. Sections about the website backend describe that repo
as documented there. This doc does not claim those website files are
present here, and it does not link to them as if they were.

Contents:

1. Overview and honesty notes
2. Data model and targeting semantics
3. Backend (toolz-website, external repo)
4. Admin panel (toolz-website, `/admin/news` SPA)
5. Android data layer (this repo)
6. Eligibility engine
7. Popup, history, dashboard, settings UI
8. Notifications and workers
9. App wiring (nav, loading, manifest)
10. Security model
11. Failure modes and stability
12. Tests
13. Admin cookbook
14. File inventory
15. Draft announcement: legacy Whisper token migration

## 1. Overview and honesty notes

The flow is one-directional: admin publishes in the website panel → JSON lives
in Redis → the app polls a public feed (boot, every 6 h via WorkManager,
dashboard foreground version check, one-shot wake at scheduled transitions,
manual refresh) → a local eligibility engine decides what pops up, what
notifies, and what lands in history. There is no push channel and no
per-device targeting; "targeting" means app-version rules evaluated on both
ends. Supabase is **not** involved: there are no news tables or edge functions
under `supabase/` (that tree is Whisper-only), and the repo-root
`update_manifest.json` is the separate Ed25519-signed app-update manifest
(served via GitHub Pages, `UpdateConstants.MANIFEST_URL`) — it carries the
app version/minimum-version floor, not news. News versioning is the
`news:version` Redis counter below.

Corrections and limits worth knowing up front:

- Delete/unpublish propagation: `NewsRepository.syncIfStale()` hard-deletes
  locally any cached item that is version-eligible for this device but absent from
  a valid (non-degraded) feed or reported in `removedIds` tombstones. Stale
  non-published rows in Room are purged so deleted announcements disappear
  completely from the device (popups, notification shade, and news screen).
  Degraded feeds (server outage) abort the sync without touching the DB.
- Propagation is version-driven, not window-driven: every admin mutation bumps
  the `news:version` generation counter (served as feed `v` and by the tiny
  `GET /api/news-version`, CDN-cached 60 s, with `ETag` support on both).
  The app compares it via
  `syncIfChanged()` on dashboard foreground and in the 6 h worker, force-syncing
  only when the generation moved — deletes and edits land within minutes with
  no manual refresh. The 6 h stale gate remains as a backstop.
- Scheduled publish/expiry flips no counter, so both feed surfaces also serve
  `nextTransitionAt` (earliest future `publishAt`/`expiresAt`). The website
  refetches when it passes; the app persists it (`news_next_transition`) and
  enqueues a one-shot `NewsTransition` worker (+30 s slack) plus a due-check
  in `syncIfChanged()`. Horizon capped at 30 days; failures never break sync.
- The public feed is CDN-cached for ~1 minute (`s-maxage=60`), so a publish
  takes about a minute to reach devices (and the website home section / `/news`
  page). The app additionally syncs on version change (see above), so the 6 h
  stale gate only matters if the version check itself fails (forced refresh
  bypasses everything).
- `GET /api/news?all=1` skips version filtering for the public website surface
  (home previews, `/news` page). Status + time window always apply, so drafts
  and scheduled/expired items never leak to the public page.
- `notify: false` gates system notifications only; popups ignore it. A
  `critical` item bypasses both user toggles (popup and notification) by
  design, with an in-app explainer.
- No foreground delay exists: popups show immediately on the dashboard as soon
  as an eligible item is present (the old `delaySeconds` field is accepted on
  the wire for back-compat but ignored everywhere and hidden from the admin).
- Disappearing news = `disappearing: true` + `expiresAt`: the feed drops it at
  expiry like everything else, and the next device sync hard-deletes it from
  Room (history included). Non-disappearing expired items stay in history
  (90-day prune, or immediate prune when `showInHistory` is false).
- `requiresAction` is enforced on-device (`toEntity` coerces it to
  `priority == "critical"` — always). The server coerces it off on full
  create when the priority is not `critical`; a patch that sets
  `requiresAction` without the priority is stored as sent, so rely on the
  on-device coercion.
- History shows everything cached locally, including expired and locally
  archived items (pruned only 90 days after expiry, or immediately if
  `showInHistory` is false).
- News images must be `https://`. `toolz://` deep links are allowed for action
  buttons only and are dispatched via a generic `ACTION_VIEW` intent
  (`NewsLinks.open`) — but no `toolz://` intent-filter is registered in
  `AndroidManifest.xml` (only `whisper-auth`/`http`/`https`), so today a
  `toolz://` CTA silently does nothing (the call is exception-isolated).
  `discord://` action URLs are also server-validated (`urlOk`) and go through
  the same `ACTION_VIEW` path, where a Discord app can claim them.

## 2. Data model and targeting semantics

Canonical shape (v1, `schemaVersion: 1`). Server validation lives in
`toolz-website/api/news-admin.ts` (`validateItem`, external repo); the SPA
mirrors it in `toolz-website/src/lib/news-schema.ts` (zod, external repo);
Android parses it in
`app/src/main/java/com/frerox/toolz/data/news/NewsDto.kt` (kotlinx,
`ignoreUnknownKeys`, this repo).

| Field | Type / limits | Meaning |
|---|---|---|
| `id` | 12-char alphanumerics (server-generated) | Stable key: Redis, Room PK, notification ID seed |
| `title` | 3–120 chars | Popup/history headline |
| `body` | 1–2000 chars, HTML stripped | Advanced markdown (see below) |
| `imageUrl` | https only, ≤500 chars, host-allowlisted | Optional cover, natural ratio (capped client-side) |
| `actionLabel` / `actionUrl` | label ≤50 chars, URL ≤500 chars, https, `toolz://` or `discord://` (server `urlOk`) | Custom CTA button text + target |
| `priority` | `info`/`feature`/`fix`/`promo`/`critical` | Chip color, sort boost, bypass key |
| `status` | `draft`/`published`/`archived` | Only `published` is served/shown as popup |
| `pinned` | bool | Sorts first in feed and history |
| `publishAt` / `expiresAt` | ISO or null (= now / never) | Visibility window, checked on both ends |
| `min/maxAppVersion` | semver or null | Range gate (`1.1` ≡ `1.1.0`, pre-release suffix ignored) |
| `onlyVersions` / `excludedVersions` | ≤30 entries each | Allowlist (empty = all) / denylist (wins); membership is an **exact string match** on both ends (no `1.1`≡`1.1.0` normalisation, unlike the range gate) |
| `frequency` | `once`/`every_launch`/`daily`/`weekly`/`interval` | Recurrence cap |
| `intervalHours` | 1–720 | Only for `interval` (Android falls back to 72 h when null) |
| `maxImpressions` | 1–100 or null | Total popup count per device (`once` implies 1) |
| `dismissible` | bool (default true) | ✕ button; scrim/back/swipe-down snooze |
| `showInHistory` | bool (default true) | If false, pruned at expiry instead of kept |
| `disappearing` | bool (default false) | Auto-deleted from devices at `expiresAt` (popups, notifications AND history) |
| `requiresAction` | bool | Blocking dialog instead of bottom sheet (critical only) |
| `notify` | bool (default true) | Also post a system notification |

Payload caps: 8 KB per item (server-enforced), ≤50 published items enforced
(server rejects the 51st with "Published cap reached"), ≤20 per feed response
(100 fetched, 20 served).

Markdown support differs by surface. The website renderer (`NewsBody.tsx`,
external repo) renders a subset. The app renderer (`MarkdownRenderer.kt`,
this repo) renders that subset plus tables and checkbox lists.

- Everywhere: headings (`#` to `###` on the website, broader in the app),
  **bold**, *italic*, `inline code`, links, bullet and ordered lists,
  blockquotes, fenced code blocks, horizontal rules
- App only (`MarkdownRenderer.kt`, this repo): tables and checkbox lists
  render as real grids/checkboxes; `![alt](url)` degrades to its alt text
- Website (`NewsBody.tsx`, external repo) renders only the subset above:
  table source shows as plain paragraph lines, `- [ ]` keeps its brackets
  as bullet text, and there is no image syntax. Author tables and
  checklists only when the app is the intended audience.
- App rendering is the shared `MarkdownContent` (`ui/components/`), popup at
  15 sp / 10 dp rhythm, history expanded at 16 sp / 10 dp, links open through
  `NewsLinks` (exception-isolated browser/share), tables keep raw-markdown
  cells. Headers parse inline markdown like every other block.
- Website rendering is the shared `src/components/news/NewsBody.tsx`
  (used by `/news` and the admin preview); home teaser cards use
  `src/lib/stripMarkdown.ts` plain-text fallback (tested in
  `src/test/news-body.test.tsx`). Link hardening on every renderer surface:
  `https://`/`mailto:` hrefs are clickable, `toolz://` renders inert
  ("Opens inside the Toolz app"), and any other scheme (e.g. `javascript:`)
  renders as plain text, so no unsafe href is ever emitted.
- Raw HTML is never injected on any surface (server strips tags, website uses
  React nodes, Compose has no HTML path)

## 3. Backend (toolz-website, external repo)

All paths in this section are in the separate `toolz-website` repo, not in
this repo.

`toolz-website/api/news.ts`: `GET /api/news?appVersion=1.1.6&platform=android`
(`vercel.json`: `maxDuration` 10):

- Public CORS (`*`), `GET`/`OPTIONS` only. Cache headers carry an explicit
  browser `max-age=60` alongside `s-maxage=60`: without it browsers may
  heuristically cache an empty feed far beyond `s-maxage` and `/news` looks
  permanently empty. The website hook additionally fetches with
  `cache: 'no-store'` (tiny payload, freshness wins). `ETag` (`W/"v…"` ) +
  `If-None-Match` → `304` saves mobile data; fail-open per-IP fixed-window
  throttle (120 req/min on feed, `429` + `Retry-After`); `Vary: Accept-Encoding`.
- Reads `news:index` (ZSET, score = publish time), pipelined `MGET` of up to
  100 items, filters `published` + time window + version eligibility (`all=1`
  skips the version gate for the website surface), sorts pinned-first then
  newest, slices 20. `removedIds` carries up
  to 200 recent deletion tombstones for device cache eviction.
  `nextTransitionAt` carries the earliest future `publishAt`/`expiresAt`
  (null when none) so scheduled flips need no mutation. Tombstone keys are
  read via non-blocking `SCAN` (KEYS fallback, 500 cap).
- Never fails the caller: missing Redis config, Redis outage, or any exception
  returns `200 { count: 0, news: [], degraded: true }`.
- `?preview=1` bypasses CDN caching (public data, no auth — the name is a
  cache hint, not a privilege).
- `GET /api/news-rss` (same rules, RSS 2.0, `s-maxage=300`) powers the `/news`
  RSS button with per-item `#news-<id>` links and image enclosures.

`toolz-website/api/news-admin.ts`: same-origin JSON API
(`vercel.json`: `maxDuration` 30). Actions via `?action=`:
`login`, `logout`, `image`, `list` (optional `limit`/`offset`, limit
clamped to 200), `create`, `update`,
`publish`, `unpublish`, `archive`, `delete` (7-day trash),
`restore`, `bulk` (1–50 ops, one round-trip), `export`/`import` (backup),
`audit`, `feed-health`, `feed-history` (last 50 changes), `simulate`
(dry-run, no writes), `repair-index`. Images upload through the `image`
action in this same file (migrated from the old `/api/news-image`
endpoint; `vercel.json` rewrites `/api/news-image` →
`/api/news-admin?action=image`, and `/api/news-version` →
`/api/news?action=version`. Neither is a standalone file any more.)
`IMGBB_API_KEY` stays server-side, 5 MB cap, response host-verified
against `i.ibb.co`/`ibb.co`. Login takes `{ password }` in the
JSON body only (`?pw=` **and** `?password=` in the URL are both rejected
with 400);
failures return generic "Invalid password." (no attempt-count leak); sessions
slide (active use refreshes the 6h TTL).

`feed-health` (authed GET) returns `{ indexSize, payloadCount, liveCount,
feedVersion, nextTransitionAt, orphanIds, items: [{ id, title, status, publishAt, expiresAt,
liveOnPublicFeed, reason }] }` using the exact feed rules (status + time
window; version targeting is per-device). `reason` is `live`, `draft (not
published)`, `archived`, `scheduled at <iso>`, `expired at <iso>` (or
`status=<x>` for an unrecognised status), and index
members without payloads are reported as `orphanIds`.
`repair-index` (authed POST) deletes orphan index members and returns
`{ removed, orphans }`. Audit/tombstone key reads use non-blocking `SCAN`
(KEYS fallback). `list` accepts optional `?limit=&offset=` (defaults to all,
backward compatible). Session cookies omit `Secure` on localhost/http so dev
login works; production keeps `HttpOnly; Secure; SameSite=Strict`.
`create`/`update`/`publish`/`unpublish`/`archive` responses include
`visibility` (same verdict shape for the single saved item) so the admin can
confirm "Saved — LIVE" vs "Saved — NOT live: <reason>" at save time.
Delete writes a 90-day tombstone + 7-day trash copy (`news:trash:<id>`,
restorable via `restore`); devices hard-delete the cached copy
(popups, notifications, history) on their next sync.

Redis schema (shares the instance with the specs backend, no key overlap):
- `news:item:<id>` — item JSON, no TTL (lifecycle via status/dates)
- `news:index` — ZSET member `<id>`, score = publish epoch
- `news:config` — optional `{ allowedHosts: [] }` merged over built-ins
- `news:audit:<ts>:<rand>` — `{ ts, ipHash, action, id, title }`, 90-day TTL, capped
  at 500 entries
- `news:tombstone:<id>` — deletion timestamp, 90-day TTL; served as feed
  `removedIds` so devices hard-delete cached copies on next sync
- `news:trash:<id>` — deleted payload, 7-day TTL; restorable via `restore`
- `news_admin_session:<tokenId>` — `{ csrf }`, 6 h TTL
- `newsfails:<bucketIp>` / `newsban:<bucketIp>` — 5-strike lockout, 15-min
  window/ban; `<bucketIp>` is the client IP with IPv6 reduced to its `/64`
  prefix (`api/_lib/http.ts:bucketIp`), IPv4 unchanged

Patch semantics: any key present in an update patch (including explicit
`null`/empty) is applied — clearing a field in the editor really clears it.
`publish`/`unpublish`/`archive` are status-only shortcuts.

## 4. Admin panel (toolz-website, `/admin/news` SPA)

This section covers the separate `toolz-website` repo (external repo), not
this repo. Paths such as `src/pages/AdminNews.tsx` below are relative to
that repo.

Route registered in `toolz-website/src/App.tsx` (above the catch-all, no public
nav link). M3 Expressive styling (32 px cards, pill buttons) on Tailwind +
shadcn, matching the `reset.ts` admin language.

- `src/pages/AdminNews.tsx` — login gate → dashboard (published/draft counts,
  filter tabs All/Published/Drafts/Archived/Critical/Scheduled/Expired,
  search (`/` focuses), sort (updated/publish/title), counts + selection
  counter, multi-select bulk bar (publish/unpublish/archive/delete via one
  `bulk` call), duplicate-title warning, undo-delete toast (7-day `restore`),
  `n`/`/` shortcuts), audit
  section, editor host. Restores a valid session on page refresh (cookie-only
  `list` probe, "Checking session…" state) instead of forcing re-login.
- `src/lib/newsAdminTools.ts` — pure helpers (`buildBulkOps`, `filterAdminItems`,
  `sortAdminItems`, `exportFilename` UTC, `duplicateTitles`). Covered by
  `src/test/news-admin-tools.test.ts` (5 tests).
- `src/hooks/useNewsAdmin.ts` — `credentials: include` fetch wrapper, CSRF kept
  in React state (never localStorage),
  `login/logout/refresh/mutate/bulk/restoreItem/feedHistory/simulate/exportBackup/importBackup`.
- `src/components/news-admin/NewsTestLab.tsx` — dry-run tester: item + version →
  local verdict + targeting + timeline, server `simulate` confirm, no writes.
- `src/components/news-admin/NewsStatusDashboard.tsx` — last-50 `feed-history`,
  JSON export (`exportFilename` UTC) + import with confirm, error/empty states.
- `src/components/news-admin/NewsLoginCard.tsx` — password form with
  show/hide and lockout messaging.
- `src/components/news-admin/NewsListTable.tsx` — checkbox multi-select,
  status/priority pills,
  targeting summary (`describeTargeting`), LIVE-on-/news vs reason badges
  (shared verdict) + local-time tooltips, Clone, Publish/Unpublish/Archive/Delete.
- `src/components/news-admin/NewsEditorDialog.tsx` — tabbed (Content with
  templates, counters, markdown toolbar; Targeting with Everyone reset,
  Latest-version shortcut, who-sees-this + version simulator; Behavior with
  recurrence presets, plain-language toggles, schedule quick chips (local-time
  labels with UTC storage note) and a live
  verdict line ("~1 min"); triple Preview: popup + website article), status segmented
  control with consequence captions, per-tab zod error counts with auto-jump,
  Cancel / Save draft / Publish now (Update/Unpublish when editing),
  unsaved-changes confirm. "Publish now" forces `published` + immediate.
  Every save auto-verifies against the live feed (`compareSavedVsFeed`) and
  reports "verified live" vs the exact mismatch.
- `src/components/news-admin/NewsFeedCheck.tsx` — auto-runs on mount (no more
  manual "Run feed check" needed): index/payload/live counts, generation,
  next-transition badge, orphan IDs, per-item verdicts.
- `src/components/news-admin/NewsPreviewCard.tsx` — popup mock (priority chip,
  frequency caption, markdown body, CTA row).
- `src/components/news-admin/NewsAuditLog.tsx` — filter chips (All/Content/
  Publishes/Deletes/Access), relative timestamps, colored action badges,
  titles inline, expandable raw detail (id, hashed actor, full time).
- `src/lib/news-schema.ts` — zod schema, defaults, `compareVersions`,
  `versionEligible`, `describeTargeting`. Covered by
  `src/test/news-schema.test.ts` (vitest, 4 tests).

Public website surface (same feed, `?all=1`, no login):

- `src/hooks/usePublicNews.ts` — client fetch of `/api/news?all=1` with
  module-level shared cache (home + `/news` fetch once), `ETag`-friendly
  `no-store` fetch, 60 s `news-version` poll that refetches only on generation
  or transition-hint change (plus due-check past `nextTransitionAt`),
  `updatedAt` stamp + `refresh()` for Retry (no `location.reload()`),
  loading state, empty-on-failure, plus `formatNewsDate`. Distinguishes feed
  failure (`unavailable`, from `degraded`/HTTP/parse errors) from a genuinely
  empty feed so `/news` can be honest about breakage.
- `src/lib/newsVerdict.ts` — single `getVisibilityVerdict` implementation of
  the public-feed rules (status + time window) plus `describeWhen` relative
  times; used by the editor verdict line and list badges (tested in
  `src/test/news-verdict.test.ts`).
- `src/pages/News.tsx` — `/news` route: M3 hero, search + newest/oldest sort +
  priority filter chips
  (all/critical/feature/fix/promo/info) + RSS button (`/api/news-rss`, autodiscovery
  in `index.html`) + `public/sitemap.xml` + `robots.txt` (admin disallowed),
  10-at-a-time pagination, per-item `#news-<id>` anchors with copy-link +
  scroll-to-hash deep-link + active highlight + per-anchor OG/title — the
  deep-link effect resets filter/search and paginates until the anchored card
  is actually in the DOM, so shares never land on a silently missing item
  (mirrors the app's load-until-found deep-link scroll), priority pills via
  the shared `src/lib/newsStyle.ts` mapping (same per-priority colors as the
  app), full cards (image with fallback/alt, advanced markdown
  body, date, CTA), `toolz://` actions render as "in-app only" hints (no broken
  new-tab), skeleton/empty states (search-empty copy is distinct from
  filter-empty), plus a distinct "feed unavailable +
  Retry" state when `unavailable`, Navbar + Footer + download dialog.
- `src/components/landing/NewsSection.tsx` — home `/#news` teaser: up to 3
  latest per-item deep links (`/news#news-<id>`) + "updated Xm ago" stamp +
  "All news" entry to `/news`. Renders nothing while the
  feed is empty/unreachable so the home page stays clean. Mounted in
  `src/pages/Index.tsx` between HowItWorks and CTA; linked from
  `src/components/landing/Navbar.tsx` ("News" entry, desktop + mobile).

## 5. Android data layer (this repo)

`app/src/main/java/com/frerox/toolz/data/news/` (in this repo):

- `NewsConstants.kt` — `WEBSITE_BASE_URL` / `WEBSITE_NEWS_URL` (`/news` page link
  used by the popup footer).
- `NewsDto.kt` — `@Serializable` feed/item DTOs (`nextTransitionAt` additive,
  defaults keep old servers/clients compatible), unknown-field tolerant.
- `NewsApi.kt` — `GET api/news?appVersion=&platform=`, `GET api/news-version`.
- `NewsVersion.kt` — pure semver compare + eligibility (range/only/excluded).
  Covered by `NewsVersionTest` (3 tests).
- `NewsEntity.kt` — `news_items` Room entity (versions as CSV, epochs as
  millis), `toEntity` sanitizer (length caps, `requiresAction`
  critical-only coercion), `NewsDao` (upsert, `LIMIT/OFFSET` paging,
  `publishedOrdered` + lightweight `publishedIds` for the unread fast-path,
  `markArchived`, prune incl. disappearing auto-delete).
- `NewsDatabase.kt` — separate plain Room DB (`toolz_news_db`, v2 with
  `NEWS_MIGRATION_1_2` adding `disappearing`, `exportSchema = false`). Deliberately separate from `AppDatabase` (v75,
  SQLCipher, strict migration chain) so news never risks user data on schema
  drift. News is public content; no encryption needed.
- `NewsRepository.kt` — `syncIfStale` (6 h stale gate, **single-flight mutex**
  so boot/dashboard/worker/manual triggers share one sync), `syncIfChanged`
  (cheap generation check → force-sync on change + transition-due check, stale
  fallback), tombstone deletes also cancel shade rows, `nextTransitionAt`
  persist + one-shot `NewsTransition` worker, unpublish
  reconciliation, prune (incl. disappearing auto-delete), `syncAndNotify`
  (sync + immediate notify up to 3 new items, once-per-id, group summary at 2+),
  `cancelAllNotifications`, impression/snooze
  state, `popupCandidate`, `notificationCandidates(limit)`.
  Pure queue rule `shouldReplacePopup` (critical replaces non-critical).
- `NewsNotifier.kt` — posts per-item notifications (stable IDs in the
  8100–8899 band, group `toolz_news_group` + summary 8099/InboxStyle,
  content PendingIntent codes 28100–28899 + dismiss 29100–29899
  (800-wide, non-overlapping, so 100+ items never alias), View +
  Dismiss actions, BigText style) and `cancel()` used by the dismiss receiver
  and tombstone eviction.

`di/NewsModule.kt` provides the Retrofit API (same
`https://toolz-app.vercel.app/` base and kotlinx converter as the device-specs
API), the database, and the DAO.

`data/settings/SettingsRepository.kt` additions (all default **ON** unless
noted): `news_enabled`, `news_notifications_enabled`, `news_last_sync`,
`news_feed_version`, `news_next_transition`,
`news_impressions_json`, `news_last_shown_json`, `news_dismissed_ids`,
`news_snoozed_until_json`, `news_seen_ids`, `news_notified_ids`, with flows
and capped setters (200/300-entry caps).

## 6. Eligibility engine

`NewsRepository.eligibleItems()` applies, in order: `notify` is NOT a popup
gate (notifications only) → time window → version eligibility → master toggle
(`critical` bypasses) → dismissed → snoozed-until → impression cap →
frequency cooldown (`once` = zero impressions; `every_launch` = once per
process via `NewsViewModel.sessionPopupShown`; `daily`/`weekly`/`interval` =
hours since last shown). Sort: critical → pinned → newest; head is the popup,
top-3 feed the worker. Every stage is exception-isolated: failures yield no
popup, never a crash.

## 7. Popup, history, dashboard, settings UI

`ui/screens/news/`:

- `NewsTime.kt` — pure time helpers shared by popup + history: `newsDate`
  (Today/Yesterday labels injected by the UI, `MMM d` this year,
  `MMM d, yyyy` beyond), `isRecent` (7-day NEW badge, future excluded),
  `isExpired`, `relativeShort` (`Xm/Xh/Xd`, empty beyond 7 days so callers
  can fall back to a date string). Covered by `NewsTimeTest` (16 tests).
- `NewsLinks.kt` — exception-isolated `open` (https + `toolz://` via generic
  `ACTION_VIEW`) and `share` (bare `WEBSITE_NEWS_URL#news-<id>` link, no
  title/subject — paste-anywhere friendly); every call site routes through it
  so a dead browser never crashes the screen.
- `NewsPopup.kt` — centered expressive card (same language as the PurgeShot /
  Clipboard popups: dim scrim, 36 dp card, drag handle, max 440 × 600 dp with
  internal scroll) with a priority tile header
  (per-priority icon + tinted container: critical/error, feature/primary,
  fix/tertiary, promo/secondary, info/neutral — the shared `NewsPriorityChip`
  composable also renders the small pill on history cards) + label/date,
  crossfaded Coil cover (190 dp, 24 dp corners, hidden on load error), full
  `MarkdownContent` body at 15 sp, strict button hierarchy (exactly one filled
  primary — the CTA labelled by `actionLabel` with OpenInNew/deep-link
  ArrowForward icon, or "Got it" when there is no action; no secondary
  buttons, quiet footer: All news · Share · Website), inline critical-bypass
  note instead of a hidden dialog. Modal correctness: the popup hosts LAST in
  the dashboard Box (above `ToolzFloatingToolbar`, animated with
  `AnimatedVisibility` fade + spring pop 0.92→1), so its full-screen scrim
  blocks every tap — scrim-tap snoozes dismissible cards and only swallows
  input for blocking ones; `BackHandler` snoozes dismissible cards and is
  swallowed for blocking (`critical` + `requiresAction`). Pull-to-snooze uses
  a nested scroll connection so it works while the body is scrollable:
  downward drag past the content's top edge translates the card (spring
  `DampingRatioMediumBouncy` return), release beyond 132 dp snaps with a
  haptic and flies out. The card is exactly centered (`contentAlignment =
  Alignment.Center` on the drag wrapper). Dismiss semantics: ✕ = dismiss
  forever, swipe/scrim/back = snooze 24h, CTA = open + close.
  Action-less items get a filled "Got it" (dismiss, or plain close when
  non-dismissible), so every config has an exit.
- `ToolzNewsScreen.kt` — backup-style rounded (32 dp) `ExpressiveTopAppBar`
  with subtitle + refresh action, `toolzBackground`, fading list edges,
  full history: search field (clear button, `ImeAction.Search` hides the
  keyboard) + horizontally scrolling priority filter chips (`LazyRow`,
  parity with `/news`, with direction-aware edge fades) + Android 13+
  "Notifications off → Enable" card (one-tap `POST_NOTIFICATIONS` request;
  after the first denial — when Android stops showing the dialog — the card
  switches to an always-works `ACTION_APP_NOTIFICATION_SETTINGS` deep link),
  `LazyColumn` with keyed cards, 10-by-10 pages, pulsing skeleton cards while
  the first page loads (static under performance mode), collapsed cards show
  plain text (`stripMarkdown`, no raw syntax before "Read more" — the toggle
  only appears when `hasVisualOverflow` says the body actually overflows),
  expanded cards full markdown at 16 sp (state kept in `rememberSaveable`),
  natural-ratio images (capped 360 dp, 20 dp corners, inert "image failed"
  fallback), card meta row (unread dot, priority pill, pin, NEW/Expired
  badges, date), Share action (title + `#news-<id>` link) in a quiet footer
  row, real unread dots via `seenIds`, notification deep-link
  scroll-to-highlight (+1 header offset, keeps paging until the target loads,
  2 s highlight then spring back), DAO-backed full-history search results,
  searching indicator + honest sync-error card with Retry + first-run
  error state, "Updated X ago" freshness stamp from `news_last_sync` (dated
  fallback after a week), loading/empty/error states, refresh button.
- `NewsViewModel.kt` — immediate popup on dashboard arrival (no delay),
  critical-overrides-non-critical queue rule (`shouldReplacePopup`),
  session guard, foreground `checkNotifications` (sync + immediate notify +
  popup re-evaluation), history paging + `historyError`/`syncing` states,
  `searchResults`/`searching` — `requestSearch` debounces 180 ms against the
  full Room history via `searchHistory` (LIKE wildcards escaped, 200 cap),
  priority-filtered on top — `markSeenOnVisible` coalesces viewport reports
  into one 400 ms batched `markSeen` write (loading a page never marks it
  seen), `lastSync` for the freshness stamp, badge counts time-valid
  published items only (expired excluded), settings toggles,
  `syncNow`, `dismissAllNotifications`, `refreshNow`.
- `NewsPreviews.kt` — `@Preview` history cards + 4 popup variants (standard,
  long-markdown, critical-blocking, dark).

Entry points: dashboard header news button with unread badge beside the
offline/performance toggles (`DashboardScreen.kt`: `DashboardHeader` +
threading through `DashboardContent`/`HomeTabContent`, popup host with
1-per-session guard); Settings → NEWS section (master + notification toggles,
critical explainer dialog, history entry with unread count, manual sync) and
an About-card "Toolz News" button (`SettingsScreen.kt`). All news-owned
copy across popup/history/settings/dashboard is localized via the `st_News_*`
block (65 keys in `values`, `values-es`, `values-pt-rBR`, `values-fr`).

## 8. Notifications and workers

`worker/NewsCheckWorker.kt` (Hilt, 6 h periodic (`UPDATE` so existing installs
migrate), `CONNECTED` + battery-not-low,
unique name `NewsCheck`, scheduled in `MainActivity.scheduleNewsCheck()`):
syncs, then notifies up to 3 newly-eligible `notify` items (each ID exactly
once via `notified_ids`; `critical` bypasses the notifications toggle).
A one-shot `NewsTransition` work (same worker class, `REPLACE`) wakes at
`nextTransitionAt` for scheduled flips.
`worker/NewsActionReceiver.kt` (manifest-registered, `exported=false`) marks
dismissed AND cancels the shade row via the same stable ID.
`util/NotificationHelper.kt` gains `CHANNEL_TOOLZ_NEWS` ("Toolz News",
`IMPORTANCE_DEFAULT`) and `ID_NEWS_BASE` (8100). Taps deep-link to
`toolz_news` with `news_id` highlight. Android 13+ `POST_NOTIFICATIONS` is
requested via the in-app "Notifications off → Enable" card (history screen);
after the first denial (when the system dialog stops appearing) the card
switches to a direct `ACTION_APP_NOTIFICATION_SETTINGS` deep link, so the
fallback always works.

## 9. App wiring

- `ui/navigation/Screen.kt`: `Screen.ToolzNews("toolz_news")`; route in
  `ToolzNavHost` (`MainActivity.kt`) with highlight passthrough; the generic
  `navigate_to` intent extra resolves it with no resolver change;
  `pendingNewsId` clears when leaving the route.
- `LoadingViewModel.kt`: 8 s-capped news sync as stage 3.2 plus fire-and-forget
  sync on the 5-minute fast path — boot never blocks on news.
- Dashboard evaluates the popup on first composition (no delay — immediate).
- `AndroidManifest.xml`: `NewsActionReceiver` entry.

## 10. Security model

For the website backend (external repo, as documented there): separate
`NEWS_ADMIN_PASSWORD` (never `SYNC_PASSWORD`); SHA-256 hash-then-
`timingSafeEqual` (no length oracle); 6 h HMAC session cookie with sliding
refresh on use (`HttpOnly`, `Secure` on https only, `SameSite=Strict`); generic
"Invalid password." (no attempt-count oracle); per-session CSRF required as header/body on all
mutating calls (query-string CSRF rejected); IP ban after 5 failures; strict
security headers; admin API same-origin (public feed alone is CORS `*`);
input validation server-side with allowlisted https hosts and IP-literal
rejection; bodies HTML-stripped; audit log with hashed IPs.

## 11. Failure modes and stability

Every repository/worker/sync path catches and degrades: Redis outage → empty
degraded feed; offline → Room cache serves popup + history with sync-error card;
sync errors never
propagate to UI or boot; notification errors are swallowed; popup shows max
once per session (critical overrides non-critical); worker returns success (no retry storms). News DB is
isolated from the encrypted main DB. Feed `429` throttle is fail-open and
treated as sync failure (cached content kept).

## 12. Tests

Website tests live in `toolz-website` (external repo). Android tests live
in this repo.

- Website: `src/test/news-schema.test.ts` (4 tests: validation, version compare,
  targeting), `src/test/news-body.test.tsx` (10 tests: `stripMarkdown`, link-scheme
  hardening — no `javascript:` href, `toolz://` inert — priority chip mapping),
  `src/test/news-verdict.test.ts` (8 tests: visibility verdicts),
  `src/test/news-admin-tools.test.ts` (5 tests: bulk/filter/sort/export/dupes),
  `src/test/news-url-validation.test.ts` (6 tests: `urlOk` host/scheme rules,
  incl. `discord://`) — 33 `it`s in total across the 5 files.
- Android: `app/src/test/.../news/NewsVersionTest` (3 tests: ordering, short/pre-release
  equality, eligibility matrix), `NewsDtoTest` (1 test: unknown-field tolerance),
  `NewsPopupQueueTest` (1 test: critical-override rule), `NewsTimeTest` (16 tests:
  Today/Yesterday/date-fallback rendering, NEW/Expired boundaries,
  relative-delta floors and 7-day cutoff), `NewsReconciliationTest` (3 tests:
  server-side deletion clears the local cache) —
  `:app:testDebugUnitTest --tests "com.frerox.toolz.news.*"` green, full
  `:app:compileDebugKotlin` green (which also type-checks all UI/nav wiring).

## 13. Admin cookbook

These steps apply in the `toolz-website` repo (external repo), not in this
repo.

1. Vercel env: `UPSTASH_REDIS_REST_URL`, `UPSTASH_REDIS_REST_TOKEN`,
   `NEWS_ADMIN_PASSWORD`, `IMGBB_API_KEY` (only needed for the editor Upload
   button). Redeploy after backend changes.
2. Open `/admin/news`, unlock, "+ New announcement" (or `n`). Empty version fields =
   everyone. Use `onlyVersions` for staged rollouts, `excludedVersions` for
   bad builds. Test first in "Test lab" (item × version, server confirm, no writes).
   Upload cover art with the Upload button (imgbb, downscaled
   automatically) or paste an `https://` URL.
3. Cadence: `once` for changelogs; `weekly` + `maxImpressions` for promos.
   There is no foreground delay — popups appear on the dashboard immediately.
4. "Disappear after" chips (1h/24h/7d/30d) set `expiresAt` + `disappearing`
   for self-cleaning announcements; without it, expired items stay in
   on-device history.
5. Go/no-go on `notify`: off for silent history drops; keep on for launches.
   `critical` + `requiresAction` for outages (bypasses user toggles — use
   sparingly, the app tells users why).
6. Unpublish/Archive removes the popup on next sync (minutes via version check
   or 6 h backstop, or manual refresh);
   the entry stays in on-device history. Delete removes it everywhere via
   tombstones (next sync + feed refresh, shade rows dismissed) with a 7-day
   Undo in the admin. Bulk-select + bulk bar for multi-item ops.
7. Backups: "Status + backups" → Export downloads versioned JSON; Import
   validates and respects the 50-published cap (confirm overwrites).
   Watch "Status + backups" history for the last 50 feed changes.
8. Constraints: images must be `https://` allowlisted hosts (or uploaded via
   the imgbb button); every item needs
   either a CTA or `dismissible` on (a non-dismissible item with no action can
   only be left via "View all news"); keep bodies short — 2000 chars max.
   Max 50 published enforced server-side.
9. Locking out? Wait 15 min or clear `newsban:<bucketIp>` /
   `newsfails:<bucketIp>` in Redis (IPv6 clients are keyed by their `/64`
   prefix — clear that bucket key, not the full address).
   Rotate `NEWS_ADMIN_PASSWORD` + redeploy to rotate sessions.
   Activity is in the audit tab (90 days, hashed IPs).

## 14. File inventory

Website paths below are relative to the `toolz-website` repo (external
repo). They do not exist in this repo. Android paths are in this repo,
under `app/src/main/java/com/frerox/toolz/` unless a fuller path is given.

Website repo, toolz-website (external repo, new files): `api/news.ts`, `api/news-admin.ts`, `api/news-rss.ts`
(`/api/news-version` and `/api/news-image` are `vercel.json` rewrites to
`?action=version` / `?action=image`, not separate files), `src/lib/news-schema.ts`,
`src/lib/newsVerdict.ts`, `src/lib/newsStyle.ts`, `src/lib/stripMarkdown.ts`, `src/lib/newsAdminTools.ts`,
`src/hooks/useNewsAdmin.ts`, `src/hooks/usePublicNews.ts`,
`src/components/news-admin/` (8 files: +`NewsTestLab`, +`NewsStatusDashboard`), `src/components/landing/NewsSection.tsx`,
`src/components/news/NewsBody.tsx`,
`src/pages/AdminNews.tsx`, `src/pages/News.tsx`, `src/test/` (news test files),
`NEWS_ADMIN.md`, `public/sitemap.xml`.
Website repo, toolz-website (external repo, edited files): `vercel.json`, `index.html` (RSS autodiscovery), `public/robots.txt` (sitemap + admin disallow), `src/App.tsx`, `src/pages/Index.tsx`,
`src/components/landing/Navbar.tsx`, `src/components/news/NewsBody.tsx`
(link scheme hardening + inert `toolz://`), `src/pages/News.tsx` +
`src/components/landing/NewsSection.tsx` (shared priority-pill mapping,
deep-link filter reset, search-empty copy).

Android app in this repo (new files): `data/news/` (8 files), `di/NewsModule.kt`,
`ui/screens/news/` (6 files: `NewsPopup`, `ToolzNewsScreen`,
`NewsViewModel`, `NewsPreviews`, `NewsTime`, `NewsLinks`),
`worker/NewsCheckWorker.kt`,
`worker/NewsActionReceiver.kt`, `app/src/test/.../news/` (5 files incl.
`NewsTimeTest` and `NewsReconciliationTest`).
Android app in this repo (edited files): `MainActivity.kt`, `DashboardScreen.kt` (popup host
re-zordered above the floating toolbar + spring entrance, localized news
badge), `SettingsScreen.kt` (news section + About card localized via
`st_News_*`), `LoadingViewModel.kt`, `Screen.kt`,
`SettingsRepository.kt`, `NotificationHelper.kt`, `AndroidManifest.xml`,
`data/news/NewsRepository.kt` (queue rule, summary, cancel-all, DAO-backed
`searchHistory`, time-valid `unreadCount`),
`data/news/NewsEntity.kt` (`searchRaw` DAO query with escaped LIKE),
`ui/screens/news/NewsViewModel.kt` (critical override, error/sync states,
full-history search, batched seen-on-visible, lastSync),
`ui/screens/news/NewsPopup.kt` (expressive card redesign),
`ui/screens/news/ToolzNewsScreen.kt` (error/sync states),
`data/news/NewsNotifier.kt` (group + summary),
`res/values*/strings.xml` (65-key `st_News_*` block, 4 locales).

## 15. Draft announcement: legacy Whisper token migration (publish via `/admin/news`, not in-app seed)

News items are authored in the `toolz-website` admin panel (`/admin/news`) and
served from Redis — the app never seeds them locally, so this is copy for the
admin to paste, plus the matching in-app banner strings
(`st_Whisper_Legacy_Migrate_*` in `app/src/main/res/values/strings.xml`).
In-app code only documents the payload here (`NewsRepository.kt` companion
comment); no behavior change.

Suggested payload:

- `title`: "Action needed: migrate your Whisper account"
- `body`: "Legacy Whisper token accounts (pre-2026 truncated emails) must
  migrate within 30d — open Whisper > log in once to auto-upgrade, then the
  old credential is disabled. Contact support if locked."
- `priority`: `critical`, `notify`: true, `frequency`: `once`,
  `requiresAction`: false (blocking dialog not needed; banner + login flow
  covers it), `actionLabel`: "Log in to migrate", `actionUrl`:
  `toolz://whisper/login` — **caveat:** as shipped, `NewsLinks.open` sends
  this via a generic `ACTION_VIEW` intent and no `toolz://` intent-filter
  (nor a `whisper/login` route — the routes are `whisper`/`whisper_auth`)
  exists, so the CTA currently no-ops silently; it does not resolve via the
  `navigate_to` extra and has no Whisper fallback. Register a `toolz://`
  handler (or use an `https://` action URL) before relying on this button.
- Targeting: no version gate (all versions), no expiry shorter than 30 days
  (`expiresAt` = publish + 30d, `disappearing`: false so it stays in history).
- In-app banner strings: `st_Whisper_Legacy_Migrate_Title` /
  `_Desc` / `_Action` mirror the copy above for the login-screen banner.
