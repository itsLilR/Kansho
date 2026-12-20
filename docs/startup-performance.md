# Startup performance

Written without a device attached, so there are no timings: this is a read of the startup path and the changes made.

## What runs at launch
- `App.onCreate` (main thread): Injekt modules, notification channels, theme mode, `MangaCoverMetadata.load()`, `WidgetManager`, WorkManager and `Migrator` set-up. This is the same work as upstream Anikku/Mihon; nothing Kansho-specific blocks here.
- `MainActivity.onCreate`: `Migrator.awaitAndRelease()` blocks (runBlocking) until app-preference migrations finish. There are 11 of them, all preference-only and fast, and they only do work after an app update.
- Splash screen: it was held for **at least 500 ms** (`SPLASH_MIN_DURATION`) even when the app was ready, and up to 5 s while waiting for `ready`. This is the single biggest fixed, avoidable delay.
- Kansho work already on `Dispatchers.IO`: the auto-categorise pass (`AutoCategorizer`, re-run whenever the library size changes) and `CleanTitlesOnce`. They started immediately and competed with the library query for the first screen.
- Update checks (app, extensions) run in `LaunchedEffect`s and are suspend/network calls, so they don't block frames.
- GeckoRuntime and uBlock are **already lazy**: `KanshoBrowser.runtime()` is only called from the Browser tab's composables, which compose only when the tab is selected. Nothing in `App` touches them.
- Release builds are shrunk by R8 (`enableCodeShrink` is on unless `-Pdisable-code-shrink`) and a 3.9 MB `baseline-prof.txt` is in `app/src/main`, with `profileinstaller` present. Note the profile predates the Kansho screens, so Kansho code (browser, websource, TMDB) is not covered by it.

## Changes
- Splash minimum duration 500 ms -> 0: it now leaves when the app is ready.
- Auto-categorise and clean-titles passes wait 4 s before starting, so they don't compete with the first screen.

## Not changed (needs a device to justify)
- `MangaCoverMetadata.load()` on the main thread: reads two preference sets; cheap, but the cover colour/ratio maps are read immediately, so moving it off-thread risks a flash of default colours.
- Regenerating the baseline profile with the macrobenchmark module so it includes Kansho screens. Measure with `adb shell am start -W app.kansho/.ui.main.MainActivity` (TotalTime) before and after.
