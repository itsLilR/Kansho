# Profiles: design note

Goal: separate libraries and progress per person, each with a name and avatar, switchable from More.

## Options

1. **One database file per profile** (recommended). Everything per-person (library, episodes, history, tracks, categories, collections, ratings, TMDB links) lives in the SQLDelight database, so a profile is `kansho_<id>.db` plus its own preference file and cover/download sub-folders. Switching a profile closes the database handle, points `DatabaseHandler` at the new file, clears in-memory caches, and restarts the root navigator.
2. **A `profile_id` column on every table.** Touches ~20 tables, every query and every migration. Too invasive; high risk of leaking one person's data into another's.

## What is needed for option 1

- A `ProfileManager` holding the profile list (name, avatar, id) in app-level preferences, and the active id.
- The `AndroidSqliteDriver` in `AppModule` made swappable per active profile (today it is created once with a fixed file name). Injekt registers `Database` / `DatabaseHandler` as singletons, so switching needs either an app restart or a re-registration plus recreating every singleton that cached a handle. A full activity restart on switch is the safe route.
- Per-profile preferences (library filters, sorting, tracker logins) via a profile-scoped `PreferenceStore` file name; shared settings (theme, TMDB key, sources) stay global.
- Per-profile cover cache, downloads folder and backups. Backups already work per database, so a backup is "the active profile"; a global backup option would list every profile.
- UI: More shows the active profile with a switcher sheet (create, rename, avatar, delete).

## Why not implemented now

Swapping the database driver and every cached singleton is cross-cutting (DI, workers such as library update and downloads that run in the background and must not touch the wrong profile, widgets, notifications) and cannot be verified without running the app on a device. Doing it blind risks corrupting a user's only library, so it is left as a design for a dedicated, device-tested change. Collections, ratings and TMDB data are already inside the database, so they will follow a profile automatically once this exists.
