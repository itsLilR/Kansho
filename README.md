<div align="center">

# 🎬 Kanshō

**A personal anime & movie app for Android: extensions for anime, websites for TV shows and movies, a library, feeds, migration, a built-in browser with uBlock Origin, and an mpv player.**

![Platform](https://img.shields.io/badge/platform-Android%2014%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Status](https://img.shields.io/badge/version-1.10.3-blue)
![Based on](https://img.shields.io/badge/based%20on-Anikku-0877d2)
![Tested on](https://img.shields.io/badge/tested%20on-OPPO%20Find%20X9%20Pro-1BA784)

</div>

---

## ✨ What it does

Kanshō (鑑賞, *watching and appreciating*) is built on [Anikku](https://github.com/komikku-app/anikku). Anime comes from **extensions** you add yourself; TV shows and movies come from **websites** you add by URL, Moebrowser-style. Everything lands in one Mihon-style library with feeds, migration and a YouTube-style player.

| | Feature | Example |
|---|---|---|
| 🧩 | **Anime extensions** | Add an extension repo URL, install extensions, pick a **server**, **language** and **subtitles** per episode |
| 🌐 | **Website sources** | Paste a site's URL; Kanshō finds its search, titles, posters and episodes automatically. If it can't, tap the search box and one result once and it learns the pattern |
| 📚 | **Library** | Shows sorted automatically into **Anime, Anime movies, TV shows and Movies**; your own rating (Not for me / Like / Love) next to the tracker or TMDB score; adjustable items per row |
| 🔎 | **One search, every source** | Library first, then pinned sources, results stream in as they arrive, duplicates merged |
| 📰 | **Feeds & saved searches** | New episodes from your sources in one tab; turn any search into a feed |
| 🔁 | **Migration** | Move entries between sources one by one or in bulk; you confirm every series, and progress is never moved when episodes don't match |
| ▶️ | **mpv player** | Double-tap ±10 s, brightness/volume swipes, speed, picture-in-picture, resume. Japanese audio + English subtitles remembered per series |
| ⏭️ | **Intro skip** | AniSkip times when known; otherwise a **+85 s** button |
| 🧭 | **Built-in browser** | Its own tab with **uBlock Origin**, search suggestions, long-press menus, tab switcher, bookmarks, history and downloads. Spots playable videos and saves pages to your library |
| 🔄 | **Tracker sync** | Optional AniList / MyAnimeList sync, off by default |
| 🔔 | **Update checks** | New episodes checked every 12 h on Wi-Fi, with notifications; the app checks for its own updates every time it opens |
| 🎬 | **TMDB metadata** | Match a show with TMDB for its poster, description, cast and rating (your own free API key) |
| 📈 | **Popular / Latest / Trending** | Works on websites too: uses the site's own pages, or TMDB's trending list |
| 🪟 | **Updates widget** | New episodes on your home screen, with posters and "Ep N new" badges |
| 💾 | **Backups** | Manual and automatic backups, including TMDB matches and ratings; no account, no cloud |
| 🎨 | **Themes** | Routines colour themes in a Mihon-style layout, dark by default, with a pure black (AMOLED) option |

> Kanshō ships **no extensions and no extension repositories**, and never bypasses DRM, subscriptions or region locks. Protected videos play in the website's own player.

## 📱 Screens

Coming after the Phase 3 designs. Like Routines, they will be **rendered replicas** built as HTML from the real Compose layouts (see `docs/readme/screens`), not device screenshots.

## 📲 Install / update

1. Open the [**latest release**](../../releases/latest) on your phone
2. Download the `.apk` and open it
3. Allow installs from your browser if Android asks
4. To update, repeat the steps. Your data is kept because every release is signed with the same key

Kanshō installs **next to** Anikku (different app ID), so both can be used at once.

> **OPPO / ColorOS users:** ColorOS stops background apps aggressively. Allow notifications and exempt Kanshō from battery optimisation, or library update checks may stop silently.

## 🔒 Permissions

| Permission | Why |
|---|---|
| Notifications | New-episode alerts, update progress |
| Install other apps | Installing extensions (they are APKs) |
| Battery optimisation exemption | Keeps ColorOS from killing update checks |
| Storage folder (you pick it) | Automatic backups and downloads |

Everything stays on the phone. There are no accounts, no cloud and no tracking; Firebase telemetry is not included in Kanshō builds.
## 🗺️ Roadmap

### Done
- [x] **M0–M4:** fork and rebrand, Routines look, browser with uBlock Origin, website sources with teach-once, migration audit
- [x] **Browser essentials:** blank start page, search suggestions, long-press menus, ⋮ menu, tab switcher, settings kept
- [x] **Library:** auto categories (Anime / Anime movies / TV shows / Movies), own ratings, items per row, safer migration
- [x] **TMDB:** matching, TMDB info replaces the website's, clean titles, TMDB data in backups
- [x] **Simpler layout:** no Home tab; tabs Library, Updates (with History inside), Browser, Browse, More; one "Add to library" button; tap History again to resume
- [x] **Collections**, **private browser tabs**, **app lock** for private tabs, faster startup
- [x] **Popular / Latest / Trending** on websites, **Updates widget**, update check on every launch

- [x] **Preferred video server per site** with automatic fallback, and **profiles**

### 2.0.1: Features
- [ ] First stable release: version 2.0.1 once the phone test pass is clean

- [x] Continue Watching row at the top of Library: shows you're partway through, with progress; one tap resumes
- [x] New-episode alerts per show: a bell on each show's page, so only the ones you pick notify you
- [x] Skip intro for any show: mark the opening once, then a Skip button appears for every episode (AniSkip still used for anime)
- [x] Next-episode countdown on library cards, e.g. "S2E5 in 3 days", from TMDB air dates
- [x] Mark watched up to here: long-press an episode to mark it and everything before it
- [x] One search across Library and History
- [x] Sleep timer in the player: after this episode, 30 or 60 minutes

### 2.0.1: Improvements
- [x] Automatic backups keep the last 5 and Settings shows when the last one ran
- [x] Faster in-app updates through Android's own installer
- [ ] Polish from the phone test pass: layout, wording and anything that feels off
- [x] Resume-position thumbnails on Continue Watching cards
- [x] Player remembers audio track, subtitle language and speed per show
- [x] Manual "Move to Anime / TV / Movie" override that auto-categorise respects
- [x] Settings clean-up: hide leftover Anikku and manga-era options and wording (e.g. "chapter downloads" in setup)
- [x] Remove dead code and strings from dropped features (Home, Feed, Recently added) for a smaller APK
- [x] One loading and empty-state style across all tabs

### 2.0.1: Fixes
- [x] Teach Kanshō step 1 (pick a show) on a taught site
- [ ] Bugs found while testing Library tabs, Updates/History, Browser, player, TMDB, profiles and backup

## 📝 Changelog

- **1.10.3:** Shikimori's new address, fewer background closes, backup, export and cover choices kept, and exports and saved images no longer keep old data (from Anikku); TMDB credit in About
- **1.10.2:** A video from an extension or website that gets stuck after a jump is now reloaded from the same place
- **1.10.0:** Up next card and intro and credits skipping for more shows; backups include your added websites and extensions; videos from added websites can be jumped through; subtitle, lock screen and Skip button fixes; simpler player top bar and loading placeholders; latest Anikku fixes. Includes everything from the 1.9.0 test versions
- **1.9.0-test12 (pre-release):** The Skip button no longer stays on into the next episode, sync passwords are left out of backups (from Anikku), and the player code is tidied so Anikku updates are easier to take
- **1.9.0-test10 (pre-release):** The lock screen shows the right play or pause button, the player top bar is simpler (autoplay moved to More), and loading screens show placeholders
- **1.9.0-test9 (pre-release):** Anime with no subtitle track no longer gets online subtitles added on top of the ones already in the picture
- **1.9.0-test8 (pre-release):** Videos from websites you added keep playing after you jump forwards or back, instead of spinning forever
- **1.9.0-test7 (pre-release):** Backups now include the websites you added and your extensions, and restoring installs the extensions without a pop-up for each
- **1.9.0-test6 (pre-release):** Up next card with countdown, intro and credits times found online for more shows, the play button names the episode, and the skip and resume buttons stay on screen when the controls are hidden
- **1.9.0-test2 (pre-release):** Episodes from websites you added open again; when a site keeps its video in its own player, its page opens in the Browser tab
- **1.8.1-test2 (pre-release):** Match a website's or your own subtitles to the sound; better subtitle matching for anime; search and episode lists work on more added sites; less work while scrolling the library and playing
- **1.8.0:** Full TV show and movie lists, search and every season on many more added sites, in English and faster; missing subtitles found online and matched to the sound; quality list, hold for 1.5x speed and a better Play in Kanshō; six titles on a library screen; ad blocking works again. Includes everything from the 1.7.7 test versions
- **1.7.7-test10 (pre-release):** Websites you added list English titles only (with a switch) and suggest what TMDB recommends; more website layouts work, with every season, and an empty list says why; six titles fit on a library screen, and lists close the gaps under shorter covers
- **1.7.7-test7 (pre-release):** Fixes a crash when opening Browse with a genre saved in Discover; sites you added while a video was playing find their lists, and sites open with their TV shows and movies instead of a page of categories
- **1.7.7-test6 (pre-release):** Sites you added open faster: TV shows and movies load side by side and without ads, and lists you opened before show straight away; your TMDB key is saved encrypted and stays out of normal backups
- **1.7.7-test5 (pre-release):** Missing subtitles are found online by themselves, and their timing is matched to the sound of the video; ad blocking in the browser works again
- **1.7.7-test4 (pre-release):** Press and hold the player for 1.5x speed (screenshots moved to its More menu); subtitles sorted A to Z with English as the default
- **1.7.7-test3 (pre-release):** The page goes silent when Play in Kanshō opens; pick any quality inside a stream; find free subtitles online; full TV show and movie lists, search and episodes on more added sites; player settings are back under Settings
- **1.7.7-test2 (pre-release):** Play in Kanshō picks the right video, starts at 00:00 and offers to resume; one Sort button in Discover and working genre filters; Extensions tab with your sites below; full TV show and movie lists on added sites
- **1.7.6:** Global search and migration now include your added sites; TV shows / Movies chips beside Popular on added sites; Continue watching folds away as you scroll the library
- **1.7.5:** Trending this month and this year; a Migrate tab beside My sources for moving many shows at once; web sites keep their name in Migrate; sync and backup fixes from upstream (restores keep the date added, library changes sync both ways)
- **1.7.4:** Discover filters: type, genre, trending today/this week, popular this week/month/year/all time; remembered between visits
- **1.7.3:** about 8 MB smaller (torrent server removed; big ad-block lists download on first browser launch); Incognito says "Pauses watch history"
- **1.7.2:** address bar selects the whole address on tap; menus sit off the screen edge; removed the unused global Feed code
- **1.7.1:** Kanshō learns websites by itself while you browse (with Undo and an on/off switch); show pages on single-page sites keep the show's title and poster
- **1.7.0:** next-episode countdown, mark watched up to here, Library search includes History, sleep timer, per-show audio/subtitle/speed memory, manual Anime/TV/Movie override, resume frames for downloads, cleaner empty states, settings clean-up
- **0.16.2:** websites that build their pages with JavaScript now load in Browse, Popular, search and episodes; TMDB posters when a site's own images don't load; pin button beside each source
- **0.16.1:** rounder corners on menus, popups, dialogs, cards and chips
- **0.16.0:** Updates and History rows share one layout (title, episode, time ago); Extensions menu shows pending updates; Discover's "In library" matches by TMDB ID; tidier Collection button on show pages; Teach Kanshō works again (the app's reply to the page was being dropped); browser menu opens on the right
- **0.15.2:** Teach Kanshō: a tap on a show picks it instead of opening it, even on an icon inside the card; browser extension updates now reach installed apps
- **0.15.1:** browser shows one small Play in Kanshō chip instead of repeated video buttons; Teach Kanshō picks up taps reliably
- **0.15.0:** Browse redesigned: Discover (TMDB trending/popular/top rated/upcoming), one search across TMDB, sources and your sites, and a single My sources list; Updates and History swipe, with search and cleaner headers
- **0.14.2:** sites you add show their own icon in Browse and Library
- **0.14.1:** smooth update screen while downloading; failed update downloads retry automatically; tabs now Library, Updates, Browser, Browse, More
- **0.14.0:** bug sweep (updater, backups, profiles, library, browser); uBlock Origin dashboard opens; tidier browser menu
- **0.13.1:** fixed in-app updates failing with "There's a problem with the app file" (an old download was being resumed)
- **0.13.0:** Continue Watching row in Library; per-show new-episode alerts (bell); skip intro/outro for any show; automatic backups keep the last 5 and show when the last one ran
- **0.12.1:** Update now opens Android's own installer, which installs in seconds instead of minutes
- **0.12.0:** Updates and History share one tab (tap it again to resume); four Library tabs: Anime, Anime movies, TV shows, Movies
- **0.11.0:** update screen shows download progress, then Update now; Cancel really stops the download; faster installs; edit profiles; server list suggests a site's servers
- **0.10.0:** preferred video server per site with automatic fallback; profiles (own library and progress per person, switch from More); browser wording tidy-up
- **0.9.0:** Home tab removed (Library first, History tab: tap it again to resume); one "Add to library" button with your rating next to the tracker score; collections; private browser tabs; faster startup
- **0.8.0:** TMDB matches and ratings in backups; Popular / Latest / Trending for websites; new Updates widget
- **0.7.0:** browser essentials and tab switcher; auto categories; ratings; TMDB info replaces the website's; clean titles; update check on every launch; tidier More
- **0.6.0:** TMDB metadata (match a show for poster, cast, seasons)
- **0.5.x:** Browser tab, teach mode, live/list view, seasons; Chrome-style address bar; app-only storage usage
- **0.4.0:** website sources; English-only (smaller app)
- **0.3.0:** browser with uBlock Origin, Play in Kanshō, Cloudflare pass reuse, Routines look, Home rows
- **0.1.x:** Kanshō fork of Anikku, icons, Firebase removed

## 🛠️ Building from source

Requirements: JDK 17+ and the Android SDK (compile SDK 36). Gradle is downloaded by the wrapper.

```
git clone https://github.com/itsLilR/kansho.git
cd kansho
./gradlew assembleDebug        # use gradlew.bat on Windows
```

The debug APK lands in `app/build/outputs/apk/debug/`. Upstream Anikku's build notes are in [`CLAUDE.md`](CLAUDE.md) and [`CONTRIBUTING.md`](CONTRIBUTING.md).

## 🧰 Built with

Kotlin · Jetpack Compose · Material 3 · Voyager · SQLDelight · Injekt · OkHttp · Jsoup · Coil · WorkManager · mpv-android · GeckoView *(planned)* · uBlock Origin *(planned)*

---

<div align="center"><sub>Personal project. Not affiliated with Anikku, Aniyomi, Mihon, any extension author or any website. Kanshō hosts no content.</sub></div>

## Credits

Kanshō is a fork of [**Anikku**](https://github.com/komikku-app/anikku) by komikku-app, based on [Aniyomi](https://github.com/aniyomiorg/aniyomi), [Mihon](https://github.com/mihonapp/mihon), TachiyomiSY and Komikku. Thank you to all their contributors. The original Anikku README is kept in [`docs/upstream/ANIKKU_README.md`](docs/upstream/ANIKKU_README.md).

## License

```
Copyright © 2015 Javier Tomás
Copyright © 2024 The Mihon Open Source Project
Copyright © 2024 The Aniyomi Open Source Project
Copyright © 2026 Kanshō contributors

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
