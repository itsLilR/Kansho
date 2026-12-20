# Architecture (Phase 2 proposal)

Status: **proposal, awaiting approval** · Last updated: 2026-12-20

Items marked **[verify]** are research conclusions that must be proven by a spike in Phase 4 before we rely on them.

---

## 1. Key decisions

### 1.1 Browser engine → **GeckoView** (recommended)

| | GeckoView (Firefox engine) | Android WebView (system Chromium) | Other |
|---|---|---|---|
| Web compatibility | Very good; rare "Chrome-only" sites | Best | Servo: not production-ready. Full Chromium fork (Bromite-style): unmaintainable for one person. No other supported embeddable Chromium exists on Android. |
| HTML5 / HLS video | Good | Best | |
| DRM (Widevine) | EME on by default since Firefox 81, via Android MediaDrm; device-dependent **[verify on phone]** | Reliable (L1 on most phones) | |
| **Ad blocking** | **Runs real uBlock Origin** (WebExtensions); full network + cosmetic + scriptlets + redirects | Network only via `shouldInterceptRequest` (GET-only view, no request bodies); cosmetic filtering must be injected by us; needs a third-party engine binding | |
| Our own extraction hooks | Built-in privileged extension: `webRequest` sees every media request; content scripts read the DOM; native messaging to the app | `shouldInterceptRequest` + injected JS | |
| Tabs, cookies, downloads, fullscreen | All supported via delegates | All supported | |
| APK size | ~+50–70 MB (arm64-only build keeps it to one ABI) | ~0 (uses system) | |
| Updates | We must bump GeckoView ~monthly for security fixes | Updated by Play Store automatically | |
| Licence | MPL-2.0 (fine for our use) | Apache-2.0 | |

**Why GeckoView:** your requirements put advanced, uBlock-Origin-style blocking and automatic media detection at the centre. GeckoView lets us use uBlock Origin itself instead of re-implementing a weaker copy, and a built-in extension gives us clean hooks to detect video streams and page metadata. The costs are APK size, monthly engine updates and occasional compatibility issues.

**Escape hatches:** per-site "Open in Chrome Custom Tab" (uses your phone's Chrome, good for DRM sites like mewatch/Viu if Gecko DRM fails) and "Open in external browser".

### 1.2 Ad blocking → **uBlock Origin inside GeckoView** + native wrapper
- uBO is installed into the app's Gecko profile (from AMO on first run, or bundled signed XPI) **[verify install path]**.
- Gives us: list subscriptions by URL, EasyList/EasyPrivacy/ABP syntax, most AdGuard syntax (not all — uBO documents which parts), custom rules, per-site allowlist, element picker, cosmetic filtering, scriptlets, redirects, backup/restore.
- Native app UI: per-site toggle (allowlist), pop-up policy (our own, enforced by Gecko's window delegate), blocked-count badge, "open uBO dashboard" for advanced list management. Deeper native control of uBO lists is limited by what uBO exposes **[verify]**; if too limited, the dashboard is used for list management.
- Defaults on first run: EasyList, EasyPrivacy, Peter Lowe's, a malware-domains list, a cookie-notice list. No regional lists.
- Honest scope: we do not claim "full uBO compatibility" — we **are** uBO, so compatibility equals uBO on Firefox for Android.
- Rejected alternative: WebView + adblock-rust (Brave, MPL-2.0) via a JNI binding. Only third-party Android bindings exist; no cosmetic filtering without our own injection code.

### 1.3 Page fetching for detection, search and feeds — two tiers
1. **HTTP tier:** OkHttp + Jsoup. Fast, works in background workers. Used whenever the site returns useful HTML.
2. **Gecko tier:** a hidden GeckoSession (no visible view) for JavaScript-built pages; our built-in extension extracts data and returns it **[verify headless sessions]**. Used in the foreground; background refresh of JS-only sites is limited and may only run while the app is open.

Cookies differ between tiers; the Gecko tier shares the browser's cookies, the HTTP tier does not (unless we copy them — evaluated later).

### 1.4 Automatic website detection (no hand-written per-site code)
Pipeline, in order, each step recorded in a per-source **detection report**:
1. Site identity: `<title>`, `og:site_name`, manifest, icons.
2. Search: OpenSearch `<link rel="search">` → JSON-LD `WebSite.potentialAction.SearchAction` urlTemplate → search-form heuristics (input type=search, common names) → probe query to confirm results change.
3. Results/listings: JSON-LD `ItemList`; otherwise repeated-structure detection (sibling blocks containing a link + image + text).
4. Title pages: JSON-LD `Movie`/`TVSeries`/`TVSeason`/`TVEpisode`/`VideoObject`, Open Graph (`og:type video.*`, `og:video`), microdata, then heuristics.
5. Episodes: JSON-LD episode lists, else repeated links containing episode numbers.
6. Feeds: RSS/Atom links, sitemaps, "latest" listing pages.
7. **Teach once** fallback: the user taps the search box and one result (or one episode); the extension generates a generalized selector from the tapped element and its siblings, stored with the source. Generated, never hand-written.
8. Manual fallback: browse normally, "Save this page", edit metadata.

### 1.5 Media extraction & servers
- Sources of stream URLs: JSON-LD `VideoObject.contentUrl`, `og:video`, `<video>/<source>` elements, and **network capture**: the built-in extension watches requests for HLS (`.m3u8`), DASH (`.mpd`) and progressive files (mp4/webm) while the site player loads.
- Captured streams open in our player with the needed headers (Referer, User-Agent, cookies).
- **Servers:** when a site has server buttons, the reliable generic method is: the site's server button is clicked (by you, or automatically when we can identify the buttons), we capture the resulting stream, test it, fall back to the next. Remembered per source. Many anime sites embed scrambled third-party players; capture may fail there → site player fallback. Per-host extractors only with your approval.
- **DRM streams are never played internally** — the site's own player in the browser (or Custom Tab) is used.

### 1.6 Player → **Media3 / ExoPlayer** (1.10.x, latest confirmed March 2026)
- HLS, DASH, progressive; OkHttp data source for headers/cookies; MediaSession + PiP.
- Custom Compose UI: double-tap ±10 s (configurable), brightness/volume swipes, speed, track selection (audio/subtitles), orientation lock to landscape.
- Subtitles: WebVTT, SRT, TTML supported; **SSA/ASS (common for anime) gets basic styling only** in Media3 — full typesetting (libass) is a later, optional add-on.
- Per-series preferences: audio language (default Japanese), subtitle language (default English), server.
- Skip: chapters → AniSkip (by MAL ID + episode) → user timestamps → **"+85 s" button** when none exist.

### 1.7 Metadata & tracking
- **AniList GraphQL** (primary): no key for reads; rate limit 90/min, currently documented as degraded to 30/min → request queue + cache. Provides MAL IDs (used for AniSkip) and sequel/prequel relations (used for franchise grouping).
- **TMDB** (optional, your free key) for movies.
- **Tracking sync** (optional, off by default): AniList OAuth and MyAnimeList OAuth (PKCE). Both require registering a free API client under your own account; we never ship someone else's client ID.

### 1.8 Background work
WorkManager: library update check (12 h, Wi-Fi only), feed refresh, filter list updates (uBO handles its own), auto-backup (daily, keep 5).

---

## 2. Technology stack

| Area | Choice |
|---|---|
| Language / UI | Kotlin, Jetpack Compose, Material 3 |
| Build | Gradle (Kotlin DSL), version catalog, AGP 9.x — exact versions pinned during Phase 4 setup |
| DI | Hilt |
| Architecture | MVVM + Clean-ish layering (UI → ViewModel → repository/use case → data sources) |
| Async | Coroutines + Flow |
| Database | Room (KSP) |
| Preferences | DataStore |
| Networking / parsing | OkHttp, Jsoup, kotlinx.serialization |
| Images | Coil 3 |
| Browser | GeckoView (from maven.mozilla.org) |
| Ad blocking | uBlock Origin (GPL-3.0, runs as an extension; not linked into our code) |
| Player | Media3 ExoPlayer, HLS, DASH, session, OkHttp datasource |
| Background | WorkManager |
| Min / target | minSdk 34, arm64-v8a only |

---

## 3. Modules

```
:app                     navigation host, DI wiring, theme switch
:core:model              plain Kotlin data classes
:core:common             utilities, result types, dispatchers
:core:designsystem       theme (Routines palettes incl. AMOLED, Mihon style), shared components
:core:database           Room DB, DAOs, migrations
:core:datastore          preferences
:core:network            OkHttp, rate limiting, cookie bridge
:engine:browser          GeckoView runtime, sessions, tabs, built-in extension (JS), downloads
:engine:adblock          uBO install/update, site allowlist, pop-up policy
:engine:detection        site analysis, search config, teach-once
:engine:extraction       stream discovery, server fallback
:data:metadata           AniList, TMDB, AniSkip clients
:data:sources | library | feeds | search | migration | tracking | backup
:feature:home | library | browse | browser | search | feed | history
:feature:migration | player | settings
```
Modules are created when first needed (no empty placeholder modules).

---

## 4. Database schema (Room, first version)

**Sources**
- `source` (id, name, baseUrl, iconUrl, enabled, pinned, priority, searchConfig JSON, detectionReport JSON, teachConfig JSON, createdAt)

**Library**
- `media` (id, kind MOVIE|SERIES, title, altTitles JSON, description, posterUrl, bannerUrl, year, genres JSON, watchStatus, favourite, pinned, anilistId, malId, tmdbId, notes, metadataLocked, addedAt, lastWatchedAt)
- `season` (id, mediaId, number, title, anilistId, malId, episodeCount, year) — franchise grouping
- `episode` (id, seasonId, number, absoluteNumber, title, airDate, isSpecial, watched, positionMs, durationMs, lastWatchedAt)
- `media_source` (id, mediaId, sourceId, url, role PRIMARY|ALTERNATIVE|OLD, audioPref, subtitlePref, serverPref, addedAt)
- `episode_source` (id, episodeId, mediaSourceId, url)
- `category`, `media_category`; `collection`, `media_collection`; `tag`, `media_tag`
- `skip_segment` (id, episodeId, type INTRO|OUTRO|RECAP, startMs, endMs, origin ANISKIP|USER|CHAPTER)
- `watch_history` (id, mediaId, episodeId, watchedAt, positionMs)

**Browser**
- `tab`, `bookmark`, `browser_history`, `site_settings` (host, desktopMode, adblockEnabled, popupPolicy, preferredEngine)

**Search & feeds**
- `search_history`, `saved_search` (id, name, query, sourceIds JSON, filters JSON)
- `feed` (id, name, type SOURCE|COMBINED|SAVED_SEARCH, savedSearchId, enabled, sortOrder, refreshHours)
- `feed_source`, `feed_item` (id, feedId, sourceId, title, url, posterUrl, episodeInfo, releasedAt, firstSeenAt, dedupKey)

**Migration & tracking**
- `migration_job` (id, createdAt, status, destinationSourceId)
- `migration_item` (id, jobId, mediaId, fromMediaSourceId, toUrl, confidence, episodeMap JSON, status, error)
- `tracker_account`, `tracker_link` (mediaId, tracker, remoteId, lastSyncedAt)

Ad-block lists and rules live in uBO's own storage; uBO's backup file is included in our backups.

---

## 5. Backup
- Format: `.reelshelf` zip = JSON export of all tables + DataStore preferences + uBO backup JSON.
- Manual backup/restore + automatic daily backup to a folder you choose (keep last 5).

---

## 6. Known limitations (honest list)
- Generic detection will not work on every site; JavaScript-heavy sites and bot checks need the Gecko tier, teach-once, or manual saving.
- Background refresh of JavaScript-only sites may only run while the app is open.
- Multi-server anime sites with scrambled embedded players often defeat generic capture → site player.
- DRM content is never played internally; Gecko DRM on your phone must be tested.
- AniSkip coverage is incomplete; the 85 s button is the fallback.
- Full ASS subtitle typesetting is not in the first version.
- Region-locked behaviour can only be tested on your phone in Singapore.
- GeckoView adds ~50–70 MB and needs regular updates.

---

## 7. Roadmap

| Milestone | Content |
|---|---|
| **M0 Setup + spikes** | Project, theme, navigation, Room, Hilt. Spikes: GeckoView embed, uBO install, extension ↔ app messaging, hidden session, Media3 plays an archive.org/Blender file |
| **M1 Browser** | Tabs, URL bar, bookmarks, history, desktop mode, fullscreen, downloads, site settings, uBO, pop-up policy |
| **M2 Sources** | Add by URL, detection pipeline + report, teach-once, pin/priority/enable |
| **M3 Library** | Save from browser, AniList metadata + franchise grouping, categories, collections, statuses, episodes |
| **M4 Search** | Multi-source progressive search, merged duplicates, filters, history |
| **M5 Player** | Media3 player, stream capture, servers, per-series audio/subs, resume, AniSkip + 85 s skip, PiP |
| **M6 Feeds** | Feeds, saved searches, scheduled refresh, update notifications |
| **M7 Migration** | Single + bulk migration with per-series confirmation |
| **M8 Extras** | Tracker sync, backup/auto-backup, recommendations, Home rows polish |
| **M9 Privacy** | App lock, private tabs |

Each milestone ends with an APK, test steps and a checklist run on the test sites.

---

## 8. Build environment
- APKs are built in the cloud session with the Android SDK command-line tools.
- Needs network access to `dl.google.com` (Android SDK) and `maven.mozilla.org` (GeckoView), in addition to the already-allowed Google Maven / Maven Central.
