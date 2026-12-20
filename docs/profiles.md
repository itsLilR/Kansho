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

## Implemented (safe version)

- `ProfileStore` (plain SharedPreferences) keeps the profile list and the active id. The default profile uses the original database file, so existing libraries are untouched. Other profiles use `tachiyomi_<id>.animedb` (or the encrypted equivalent).
- The database name is read when the process starts; switching saves the new id and restarts the app (alarm + exit), so no singleton ever points at the wrong database and background workers always use the active profile.
- Per-profile: library, progress, categories, collections, ratings, TMDB data, custom covers/backgrounds (folder suffix). Shared across profiles: app settings, preferences, tracker logins, downloads, extensions, the TMDB key.
- Backups and restores operate on the active profile's database, so they keep working unchanged.
- UI: More > profile row opens a dialog to switch, create (name + emoji avatar) and delete profiles. Renaming and editing an avatar after creation are not in the UI yet (`ProfileStore.update` exists).
- Not covered by tests: the store needs an Android context; verify on a device (create, switch, add a show, switch back, restore a backup).
