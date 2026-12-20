# Kanshō — Architecture

Status: **v2 (fork of Anikku), approved 2026-12-20** · Last updated: 2026-12-20

Kanshō is a fork of [Anikku](https://github.com/komikku-app/anikku) (Apache-2.0), itself based on Aniyomi, Mihon, TachiyomiSY and Komikku. Upstream code keeps its licence and copyright notices; Kanshō changes are also Apache-2.0.

Items marked **[verify]** must be proven by a spike before we rely on them.

---

## 1. What Anikku already gives us (kept)

| Requirement | Anikku status |
|---|---|
| Anime extensions (Aniyomi `extensions-lib` API), extension repos added by URL | ✅ built in |
| Servers / languages / subtitles per episode | ✅ via extension `Hoster` → `Video` → tracks |
| Mihon-style UI, library, categories, tags, filters, statuses | ✅ |
| Multi-source global search, pinned sources | ✅ |
| Feeds and saved searches | ✅ |
| Migration (single + bulk) | ✅ (to be checked against our rules, §4) |
| Player: mpv-android, gestures, speed, tracks, PiP, resume | ✅ (replaces the Media3 plan; mpv renders ASS subtitles fully) |
| AniSkip + configurable intro-skip button | ✅ (we set the default length to 85 s) |
| Trackers: AniList, MAL, Kitsu, Simkl, Shikimori, Bangumi | ✅ |
| Library update checks, notifications, backups (manual + automatic) | ✅ |
| Recommendations, history, stats | ✅ |
| App lock, incognito | ✅ (the low-priority privacy item is already covered) |

**Stack (inherited, unchanged):** Kotlin, Jetpack Compose + Material 3, Voyager navigation, SQLDelight, Injekt DI, OkHttp, Jsoup, kotlinx.serialization, Coil, WorkManager, mpv-android. Replacing the upstream stack would make every upstream merge painful, so we keep it. This replaces the Room/Hilt/Media3 choices from proposal v1.

---

## 2. What Kanshō adds

### 2.1 Website sources for TV shows & movies (Moebrowser-style)
- Add a site by URL → a **generic web source**: one built-in class implementing the same `AnimeCatalogueSource` API as extensions, configured per site by automatic detection.
- Because it speaks the extension API, these sites automatically work with the library, global search, feeds, saved searches, migration, history and backups. No parallel system.
- Detection pipeline (no hand-written per-site code): site identity → search (OpenSearch, JSON-LD `SearchAction`, search-form heuristics, probe query) → listings (JSON-LD `ItemList`, repeated-structure detection) → title pages (JSON-LD `Movie`/`TVSeries`/`TVEpisode`/`VideoObject`, Open Graph, microdata) → episodes → latest/RSS for feeds.
- **Teach-once** fallback (tap the search box + one result → generated selector), then manual "save this page".
- Video: `VideoObject.contentUrl`, `og:video`, `<video>` elements, and streams captured from the browser (§2.2), played in mpv with the required headers. DRM streams → site player only.
- A per-site detection report is shown in source settings.

### 2.2 Built-in browser tab (with uBlock Origin)
- New **Browser** destination: tabs, URL bar, bookmarks, history, desktop mode, fullscreen, downloads, per-site settings.
- **Engine: GeckoView** for the browser tab, because it can run **uBlock Origin** (lists by URL, EasyList/ABP syntax, most AdGuard syntax, custom rules, cosmetic filtering, element picker, per-site allowlist, backup). WebView cannot.
- A built-in Kanshō extension inside Gecko: captures media requests (m3u8/mpd/mp4) → "Play in Kanshō"; reads page metadata (JSON-LD/OG) → "Save to library"; powers teach-once.
- **Anikku's existing WebView stays** for what extensions need (Cloudflare challenges, "open in WebView"), because extensions share cookies with Android's `CookieManager`/OkHttp. Gecko cookies are separate **[verify whether to bridge]**.
- Escape hatches: open in a Chrome Custom Tab or an external browser (useful for DRM sites).
- Cost: ~+50–70 MB APK (arm64-only build); GeckoView needs updating about monthly.
- Pop-ups blocked by default with "allow once / always for this site".
- Default uBO lists: EasyList, EasyPrivacy, Peter Lowe's, malware domains, cookie notices. No regional lists.

### 2.3 Look & navigation
- Rebrand to **Kanshō** (`applicationId` `dev.lilrajoo.kansho`), new icon.
- Theme: Routines colour schemes (incl. AMOLED) in the existing Mihon-style theming system.
- **Home** start tab with rows: Continue Watching, Recently Added, Favourites, Recommendations.
- Bottom bar proposal: Home · Library · Feed · Browse · More (Updates, History, Browser and Settings in More, or as a configurable tab). Finalised in Phase 3.
- Portrait for app screens, landscape for the player (Anikku already plays in landscape).

### 2.4 Defaults changed for you
- Japanese audio + English subtitles, remembered per series (check what Anikku already stores per anime) **[verify]**.
- Intro-skip button default: 85 s.
- Library update: every 12 h, Wi-Fi only.
- Bulk migration: confirm every series. Checked in Anikku's flow (`mihon/feature/migration`): there is no auto-accept option. Every migration goes through the match list and an explicit "Migrate/Copy" confirmation dialog, and single-series migration opens manual search by default (`migration_smart_search_single_entry` = false). No code change needed.
- minSdk stays at upstream's 26 (decided, M0). Android 14+ is the target device, not a build requirement; raising it would gain nothing and add merge friction with upstream.

### 2.5 Removed or hidden
- Firebase telemetry is **off** (Anikku only includes it with `-Pinclude-telemetry`; we never pass it).
- Upstream's self-updater points at Anikku releases → disabled or pointed at Kansho releases.
- Leftover manga code paths: reviewed in Phase 3; hidden where possible, avoiding large deletions that hurt upstream merges.

---

## 3. Extensions policy
- Kanshō ships **no extension repository and no extensions**. You add repo URLs yourself, as in Anikku.
- Extensions are third-party code running inside the app; they decide where content comes from.
- To test the extension path with legal content, we may write a small test extension for an openly licensed source (e.g. Blender Studio). This is site-specific code, so it **needs your approval**.

## 4. Migration rules to check in Anikku's implementation
Originals kept until success · never transfer progress when episode mapping is uncertain · old source kept as an alternative · history · cancellation. Gaps found become tasks.

---

## 5. Upstream strategy
- Remote `upstream` = `komikku-app/anikku`. Merge upstream into Kanshō periodically.
- Keep Kanshō code in **new files/packages** (`dev.lilrajoo.kansho.*`, `kansho/` modules) and mark small edits inside upstream files with `// KANSHO -->` … `// <-- KANSHO` (the same convention upstream uses for `AY`, `KMK`, `SY`).
- Upstream's `CHANGELOG.md` stays untouched; Kanshō's changelog is `docs/CHANGELOG.md`.

## 6. New modules
```
:kansho:browser      GeckoView runtime, tabs, downloads, built-in extension (JS)
:kansho:adblock      uBO install/update, site allowlist, pop-up policy
:kansho:websource    generic web source + detection + teach-once
:kansho:home         Home rows
```

## 7. Testing etiquette (avoid getting blocked)
- No crawling. Only the pages a test needs; one request at a time; several seconds between requests to the same site; responses cached.
- Normal browser User-Agent; respect robots.txt for automated fetches.
- **Never bypass** bot checks, captchas, logins, region blocks or DRM. If challenged, stop.
- Region and playback tests happen on your phone in Singapore (the cloud server is a data-centre IP).
- Background jobs throttled per site; library/feed refresh follows the configured intervals.

## 8. Build environment
- APKs built in the cloud with the Android SDK command-line tools, `arm64-v8a` only.
- Network needed: `dl.google.com` (Android SDK), `maven.mozilla.org` (GeckoView), `jitpack.io` + `www.jitpack.io` (Anikku dependencies), plus the already-allowed Google Maven / Maven Central / Gradle plugin portal.
- Anikku requires JDK 17+ and Gradle 9.3+ (the wrapper downloads Gradle).

## 9. Known limitations
- Generic detection won't work on every TV/movie site → teach-once / manual.
- Extensions break when sites change; fixing them is the extension authors' job, not Kanshō's.
- DRM content: site player only.
- GeckoView size and update cadence.
- Upstream merges take ongoing effort.

## 10. Roadmap
| Milestone | Content |
|---|---|
| **M0 Fork & build** | Build stock Anikku in the cloud, rebrand (name, ID, icon), disable updater/telemetry, defaults (§2.4), first APK |
| **M1 Look** | Routines themes, Home tab with rows, navigation changes |
| **M2 Browser** | GeckoView tab, tabs/bookmarks/history/downloads, uBO, pop-up policy, Kanshō extension (save page, capture stream) |
| **M3 Website sources** | Generic web source, detection + report, teach-once, test-site runs |
| **M4 Review & polish** | Migration rules audit, per-series language defaults, test-site checklist for all sites |
