# M4 gap review — REQUIREMENTS.md vs the code

Reviewed 2026-12-20 from the source tree (nothing was run on a device). **done** = implemented in code and reachable from the UI; **partial** = exists but differs from the requirement; **missing** = not found. "Unverified" means not exercised on a phone yet; see `docs/SITE_TEST_CHECKLIST.md`.

Fixed in this milestone are marked ✅ M4.

## Ranked gaps

| P | Gap | Status |
|---|---|---|
| 1 | Bulk migration auto-accepted every match (§11 "every series confirmed") | ✅ M4 fixed |
| 1 | No per-series audio/subtitle language; default was "system language" (§12) | ✅ M4 fixed |
| 2 | Watched threshold 85% instead of 90% (§9) | ✅ M4 fixed (default; existing installs keep their saved value) |
| 2 | Auto-backup default 12 h, keep 4 (§14: daily, keep 5) | ✅ M4 fixed (default) |
| 2 | Migration progress transfer for unmatched episode numbers marks everything ≤ last-read watched (§11 "never transfer progress when mapping is uncertain") | open — inherited Mihon behaviour in `MigrateMangaUseCase` |
| 2 | Season grouping under one franchise entry via AniList relations (§9) | open — M3 follow-up, websource side |
| 2 | Multi-source search merging duplicates into one card (§6) | open — verify; Aniyomi global search lists per source |
| 3 | Separate "collections" besides categories (§9) | missing |
| 3 | Per-source server memory / auto-fallback to next server (§12) | partial — Aniyomi has video selection, no per-source memory |
| 3 | minSdk 26, requirement says Android 14+ (§1) | partial — deliberate, harmless |
| 3 | Room/DataStore (§14) | n/a — SQLDelight + preferences by design (Anikku base) |
| 3 | Private tabs, app lock, profiles (§7, §15) | low priority, not done |
| 3 | TMDB metadata with user key (§2) | missing |

## By requirement

| § | Requirement | Status | Where |
|---|---|---|---|
| 1 | Sideload, local-first, English-only, portrait/landscape | done | M0/M3 notes in README |
| 3 | Test sites checklist | partial | `docs/SITE_TEST_CHECKLIST.md` (on-device, not run) |
| 4 | Bottom bar Home·Library·Feed·Browse·More, Home start, themes incl. AMOLED | done | `dev/lilrajoo/kansho/home/HomeTab.kt`, `domain/ui/model/StartScreen.kt`, `AppTheme.kt` |
| 4 | Home rows | done (unverified) | `HomeTab.kt` |
| 5 | Add website by URL with detection, pin/enable | done | `kansho/websource` (M3) |
| 5 | Teach-once fallback | missing | M3 follow-up |
| 6 | Multi-source search, progressive, per-source errors | done via Aniyomi global search | `ui/browse/anime/source/globalsearch` |
| 6 | Duplicates merged into one card | partial/unverified | see ranked gaps |
| 7 | Browser (GeckoView), tabs, downloads | done | `kansho/browser` |
| 8 | Ad/tracker blocking, lists, pop-up block | done | `kansho/adblock` |
| 9 | Library, categories, favourites, filters, statuses | done (Aniyomi library) | `ui/library/anime` |
| 9 | Watched at 90% | ✅ M4 | `PlayerPreferences.progressPreference` |
| 9 | Tracker sync optional, off by default | done | trackers need login |
| 9 | Library update 12 h, Wi-Fi only, notify | done | `LibraryPreferences.autoUpdateInterval` (default 12), `autoUpdateDeviceRestrictions` |
| 10 | Feeds & saved searches | done (Anikku feed tab) | `ui/browse/anime/source/feed` |
| 11 | Workflow select→destination→search→preview→confirm | done | `mihon/feature/migration/**` |
| 11 | Every series confirmed by the user | ✅ M4 | `MigratingManga.confirmed`, `MigrationListScreenModel.migrateMangas` |
| 11 | Copies progress/positions, categories, trackers, notes, favourite/status | done | `MigrateMangaUseCase` flags CHAPTER/CATEGORY/TRACK/NOTES/EXTRA |
| 11 | Old source kept as alternative by default | partial | the "Copy" action keeps it; "Migrate" replaces. Default choice is the user's per-item pick |
| 11 | Cancel, retry, history, duplicate prevention | partial | cancel/skip exist; no migration history screen |
| 12 | mpv player (replaces Media3), direct/HLS/DASH, gestures, PiP, speed, tracks | done | `ui/player` |
| 12 | Japanese audio + English subs default | ✅ M4 | `AudioPreferences` "jpn", `SubtitlePreferences` "eng" (new installs/unset prefs) |
| 12 | Remembered per series | ✅ M4 | `series_language` table (`46.sqm`), `SeriesLanguage.kt`, `PlayerViewModel.userSelectAudio/Sub` |
| 12 | Server choice, auto-pick first working, remember per source | partial | see ranked gaps |
| 12 | AniSkip, user timestamps, +85 s skip button | done | `GesturePreferences.defaultIntroLength` = 85; AniSkip in player settings |
| 13 | Local recommendations | partial | Home "Recommendations" row; external optional |
| 14 | Manual backup/restore | done | `data/backup` |
| 14 | Daily auto-backup, keep 5 | ✅ M4 | `BackupPreferences` 24 h, `BackupCreator.MAX_AUTO_BACKUPS` |
| 16 | Out of scope: offline library | n/a — Anikku's downloader remains available; not removed |

## Notes
- Per-series language is remembered when the user picks a track from the player sheet. Tracks with no language tag (`und`) are not remembered. Remembered language is tried first and the global list stays behind it as fallback.
- Unit tests added: `SeriesLanguageTest` (language resolution). The migration confirm gate is UI-state logic with no existing test harness; verify on device (checklist A1).

## Migration progress safety (follow-up)

The inherited Mihon behaviour marked target episodes watched "up to the last-read number" when they had no match on the old entry. That contradicted "never transfer progress when mapping is uncertain". Now `ChapterProgressMatcher` (used by `MigrateMangaUseCase`) copies read/bookmark/history only for episodes with the same recognized number, unique on both sides. Unmatched or ambiguous episodes are left untouched. Chapters have no per-episode season field (seasons are separate entries), so season is implicitly matched by migrating the same season entry. Covered by `ChapterProgressMatcherTest`.
