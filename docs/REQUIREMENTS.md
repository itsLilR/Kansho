# Kanshō — Requirements (Phase 1)

Status: **approved (revision 2)** · Last updated: 2026-12-20

> **Revision 2 (2026-12-20):** Kanshō is a **fork of Anikku**. Anime sources come from **Aniyomi-compatible extensions** (repos added by URL, as in Anikku/Animiru). TV shows and movies use **Moebrowser-style website sources** added by URL with automatic detection (§5). The player is Anikku's **mpv** player instead of Media3. Where this document conflicts with `ARCHITECTURE.md`, the architecture document wins.

Kanshō is a personal Android app for browsing websites, discovering anime and movies, managing a local library, following feeds, migrating entries between sources and watching supported videos. Inspirations: **Mihon** (UI, library, categories), **Moebrowser** (multi-site browser, pinned sources), **Anikku** (feeds, saved searches, migration), **YouTube** (player gestures).

## 1. Platform & delivery
- Android **14+** (minSdk 34), phone. Main test device: OPPO Find X9 Pro.
- **Sideload only** — APKs built in the cloud and installed by the user. No Play Store constraints.
- Local-first: **no mandatory account, backend or cloud sync**.
- **English UI** only.
- Orientation: **portrait** for browsing/app screens, **landscape** for video playback.

## 2. Content scope
- **Primary: anime.** Also movies. Live-action TV shows supported through the same series model.
- Metadata: **AniList** (primary for anime, no key) · **TMDB** (optional, user-supplied free key, for movies) · website metadata (JSON-LD, Open Graph, microdata, HTML heuristics) · manual edits.
- Never bypass DRM, paywalls, logins, geo-restrictions or website terms.

## 3. Test websites
| Site | Purpose |
|---|---|
| archive.org/details/movies | open-licence playback, metadata, search |
| studio.blender.org/films | CC-BY playback |
| nfb.ca | free films, region limits |
| mewatch.sg | mixed free/premium, SG region, DRM fallback |
| viu.com | mixed free/premium, region, DRM fallback |
| bilibili.tv | **anime** in SG (confirmed opens on user's phone) |

Results are recorded with `SITE_TEST_CHECKLIST.md`.

## 4. Navigation & UI
- Bottom bar: **Home · Library · Feed · Browse · More** (History, Settings, Downloads, Backup, About inside More). Start tab: **Home**.
- Material 3, dark by default, Mihon-style layout. **Theme options same as Routines** (incl. pure-black AMOLED) applied in a Mihon style.
- Home rows: Continue Watching, Recently Added, Favourites, Recommendations.

## 5. Websites (sources)
- Add a site by URL. Auto-detect name, icon, search method (OpenSearch → search form → URL pattern), listing pages, RSS/Atom/sitemaps, metadata, episodes and video sources where possible.
- **No hand-written per-site extensions, scripts or selectors.**
- Fallback when detection fails: **"teach once"** — the user taps the search box and one result in the browser; the app generates and stores the pattern. Approved.
- Any unavoidable site-specific code requires explicit approval with a reason.
- Pin, reorder (priority), enable/disable sources.

## 6. Multi-source search
- Order: local library → pinned sources (by priority) → other sources.
- Search all or selected sources; progressive results; per-source progress and errors.
- **Duplicates merged into one card** showing all sources.
- Sort/filter, search history, open in browser or save to library.

## 7. Browser
- Engine chosen in Phase 2 after comparing GeckoView, WebView, Chromium-based options and others.
- Tabs, URL/search bar, back/forward/refresh, bookmarks, history, desktop/mobile mode, fullscreen, persistent cookies/site data, downloads (normal browser downloads only), HTML5 video, global + per-site settings.
- Private tabs: **low priority**.

## 8. Ad & tracker blocking
- Use an existing open-source filtering engine; uBlock Origin-inspired; no claim of full uBO compatibility unless real.
- Subscribe to lists by URL; add/remove/enable/disable; manual + automatic updates; show name, description, rule count, last update; handle invalid/unreachable lists; import/export; custom rules; per-site allowlist and temporary disable.
- **Default lists:** EasyList, EasyPrivacy, Peter Lowe's list, a malware-domains list and a cookie-notice list. **No regional lists by default.**
- **Pop-ups/new windows blocked by default** with an "allow once / always for this site" prompt.
- Network + cosmetic filtering where supported; must not break sites or playback; cached lists, low overhead.

## 9. Library
- Separate Movies and Series (anime/TV). **Seasons grouped under one franchise entry** (AniList sequel/prequel relations), with season sections.
- Categories (Mihon-style tabs, entry can be in several) **and separate collections**.
- Favourites, pinned entries, search, filters, recently added/watched, continue watching.
- Statuses: Plan to Watch, Watching, Completed, On Hold, Dropped.
- Episodes: watched state, progress and playback position. **Watched at 90%.**
- Manual metadata correction.
- **Optional AniList/MyAnimeList progress sync** (off by default, no account required for the app).
- **Background check for new episodes every 12 h, Wi-Fi only (default)**, with notifications.

## 10. Feeds & saved searches
- Feed tab: per-source and combined feeds; posters, titles, source, episode info, dates; sorting, manual + scheduled refresh; progress and errors; open or save.
- Create, rename, delete, reorder, enable/disable feeds; choose sources and refresh intervals.
- Saved searches reusable on their own and convertible to feeds.

## 11. Migration
- Single and bulk; workflow: select → destination → search → preview → confirm.
- **Bulk: every series is confirmed by the user** (no silent auto-accept); suggestions are pre-ranked.
- Preserve metadata, titles, posters, categories, collections, tags, favourites, status, season/episode structure, progress, positions, notes, previous source references.
- **Old source kept as an alternative by default.**
- Never transfer progress when episode mapping is uncertain. Originals kept until success; cancel, retry, history, duplicate prevention, manual migration.

## 12. Player
- Media3/ExoPlayer preferred (confirmed in Phase 2). Direct files, HLS, DASH; embedded streams where possible. Fallback: the site's own player in the browser.
- Anime defaults: **Japanese audio + English subtitles, remembered per series**. User can choose language, **server** and subtitles.
- Multiple servers: **auto-pick the first working server, fall back to the next, remember per source.**
- Gestures: double-tap ±10 s (configurable), swipe brightness/volume, tap to toggle controls; play/pause, seek bar, timestamps, speed, fullscreen, orientation, subtitle/audio tracks, PiP, resume.
- Intro/outro: chapters when present, **AniSkip** (optional online, by MAL ID), user-defined timestamps; auto/manual skip with countdown. **When no intro data exists, show an "+85 s" skip button** (length configurable).

## 13. Recommendations
- Local only by default: continue watching, recently added/watched, similar genres, same franchise, history-based. External services optional (AniList/TMDB).

## 14. Storage & backup
- Room database + DataStore for everything listed in the brief.
- Manual backup/restore **and automatic backups (daily, keep last N, default 5)**.

## 15. Privacy
- App lock, private tabs, profiles: **low priority**, later phase.

## 16. Out of scope (for now)
- Offline video library / episode downloads inside the app.
- Translations.
- Paid streaming services.

## 17. Known risks (to be researched in Phase 2)
- Generic detection fails on JavaScript-heavy sites and behind bot checks → teach-once + manual saving.
- Multi-server anime sites embed scrambled third-party players → site player fallback; per-host extractors only with approval.
- DRM sites (likely mewatch, Viu, parts of Bilibili) → site player only.
- Region limits can only be fully tested on the user's phone in SG.
- Episode numbering differs between sites and AniList seasons → careful mapping, never guess progress.
