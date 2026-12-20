<div align="center">

# 🎬 Kanshō

**A personal anime & movie app for Android: extensions for anime, websites for TV shows and movies, a library, feeds, migration, a built-in browser with uBlock Origin, and an mpv player.**

![Platform](https://img.shields.io/badge/platform-Android%2014%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Status](https://img.shields.io/badge/status-planning%20(pre--alpha)-orange)
![Based on](https://img.shields.io/badge/based%20on-Anikku-0877d2)
![Tested on](https://img.shields.io/badge/tested%20on-OPPO%20Find%20X9%20Pro-1BA784)

</div>

---
`n## ✨ What it does

Kanshō (鑑賞, *watching and appreciating*) is built on [Anikku](https://github.com/komikku-app/anikku). Anime comes from **extensions** you add yourself; TV shows and movies come from **websites** you add by URL, Moebrowser-style. Everything lands in one Mihon-style library with feeds, migration and a YouTube-style player.

| | Feature | Example |
|---|---|---|
| 🧩 | **Anime extensions** | Add an extension repo URL, install extensions, pick a **server**, **language** and **subtitles** per episode |
| 🌐 | **Website sources** *(planned)* | Paste a site's URL; Kanshō finds its search, titles, posters and episodes automatically. If it can't, tap the search box and one result once and it learns the pattern |
| 📚 | **Library** | Categories, collections, favourites, watch statuses, seasons grouped under one franchise |
| 🔎 | **One search, every source** | Library first, then pinned sources, results stream in as they arrive, duplicates merged |
| 📰 | **Feeds & saved searches** | New episodes from your sources in one tab; turn any search into a feed |
| 🔁 | **Migration** | Move entries between sources one by one or in bulk; you confirm every series, and progress is never moved when episodes don't match |
| ▶️ | **mpv player** | Double-tap ±10 s, brightness/volume swipes, speed, picture-in-picture, resume. Japanese audio + English subtitles remembered per series |
| ⏭️ | **Intro skip** | AniSkip times when known; otherwise a **+85 s** button |
| 🧭 | **Built-in browser** *(planned)* | Tabs, bookmarks, history, downloads and **uBlock Origin**. Spots playable videos and saves pages to your library |
| 🔄 | **Tracker sync** | Optional AniList / MyAnimeList sync, off by default |
| 🔔 | **Update checks** | New episodes checked every 12 h on Wi-Fi, with notifications |
| 💾 | **Backups** | Manual and automatic backups; no account, no cloud |
| 🎨 | **Themes** *(planned)* | Routines colour themes in a Mihon-style layout, dark by default, with a pure black (AMOLED) option |

> Kanshō ships **no extensions and no extension repositories**, and never bypasses DRM, subscriptions or region locks. Protected videos play in the website's own player.
`n## 📱 Screens

Coming after the Phase 3 designs. Like Routines, they will be **rendered replicas** built as HTML from the real Compose layouts (see `docs/readme/screens`), not device screenshots.
`n## 📲 Install / update

1. Open the [**latest release**](../../releases/latest) on your phone
2. Download the `.apk` and open it
3. Allow installs from your browser if Android asks
4. To update, repeat the steps. Your data is kept because every release is signed with the same key

Kanshō installs **next to** Anikku (different app ID), so both can be used at once.

> **OPPO / ColorOS users:** ColorOS stops background apps aggressively. Allow notifications and exempt Kanshō from battery optimisation, or library update checks may stop silently.
`n## 🔒 Permissions

| Permission | Why |
|---|---|
| Notifications | New-episode alerts, update progress |
| Install other apps | Installing extensions (they are APKs) |
| Battery optimisation exemption | Keeps ColorOS from killing update checks |
| Storage folder (you pick it) | Automatic backups and downloads |

Everything stays on the phone. There are no accounts, no cloud and no tracking; Firebase telemetry is not included in Kanshō builds.
## 🗺️ Roadmap

- [x] **Planning:** requirements, test-site checklist, architecture (fork of Anikku)
- [x] **M0 Fork & build:** rebrand to Kanshō, your defaults, Kanshō icons, Firebase removed, signed releases 0.1.0–0.1.3
- [x] **M1 Look:** Routines themes, Home tab with Continue Watching, Recently Added, Favourites and Recommendations rows
- [x] **M2 Browser:** GeckoView browser tab with uBlock Origin, tabs, bookmarks, history, downloads, pop-up control, "Play in Kanshō" and "Save to library"
- [x] **M2 follow-ups:** "Play in Kanshō" inside Kanshō's own player, Cloudflare pass reused by sources
- [x] **English-only:** drop other languages to shrink the app
- [x] **M3 Website sources:** add TV and movie sites by URL with automatic detection and teach-once
- [x] **M3 follow-ups:** teach-once for sites that can't be auto-detected, "Save to library" from the browser, season grouping
- [x] **M4 Review & polish:** migration rules audit, per-series language defaults, full test-site run
### Fixes
- [ ] **Home layout:** "Recently added" no longer hides under the status bar
- [ ] **Browser start page:** blank new tab with the address bar ready to type
- [ ] **Browser settings stay** after restarting the app

### Browser essentials
- [ ] **Search suggestions** from your history, bookmarks and the search engine as you type
- [ ] **Long-press links:** open in new tab, copy, share, download
- [ ] **⋮ menu:** new tab, bookmarks, history, downloads, find in page, desktop site

### Features
- [ ] **Auto categories:** Anime, TV shows and Movies sorted for you
- [ ] **Add to Home + ratings:** pin shows to Home; rate them (Not for me / Like / Love) next to the TMDB rating
- [ ] **TMDB info:** TMDB title, poster, description and cast instead of the website's
- [ ] **Clean titles:** no "- SiteName" endings on website titles
- [ ] **What's coming:** grouped by Fixes / Features / Improvements
- [ ] **Popular / Latest / Trending** filters that work on websites
- [ ] **Updates widget:** glance at new episodes from your home screen

### Improvements
- [ ] **Modern browser:** tab switcher, slim top bar, toolbars that hide on scroll, episode-progress card on live sites
- [ ] **Library live view:** library shows from Live sites open the real page
- [ ] **Safer migration:** only carry progress for confidently matched episodes
- [ ] **Items per row:** choose how many shows/movies sit side by side (Auto, 1–8)

### Later
- [ ] Separate collections, preferred video server per site with fallback, private tabs, app lock, profiles

Progress and next steps: [`PROJECT_STATUS.md`](PROJECT_STATUS.md) · design: [`ARCHITECTURE.md`](ARCHITECTURE.md) · changes: [`docs/CHANGELOG.md`](docs/CHANGELOG.md)
`n## 🛠️ Building from source

Requirements: JDK 17+ and the Android SDK (compile SDK 36). Gradle is downloaded by the wrapper.

```
git clone https://github.com/lilrajoo/kansho.git
cd kansho
./gradlew assembleDebug        # use gradlew.bat on Windows
```

The debug APK lands in `app/build/outputs/apk/debug/`. Upstream Anikku's build notes are in [`CLAUDE.md`](CLAUDE.md) and [`CONTRIBUTING.md`](CONTRIBUTING.md).
`n## 🧰 Built with

Kotlin · Jetpack Compose · Material 3 · Voyager · SQLDelight · Injekt · OkHttp · Jsoup · Coil · WorkManager · mpv-android · GeckoView *(planned)* · uBlock Origin *(planned)*

---

<div align="center"><sub>Personal project. Not affiliated with Anikku, Aniyomi, Mihon, any extension author or any website. Kanshō hosts no content.</sub></div>
`n## Credits

Kanshō is a fork of [**Anikku**](https://github.com/komikku-app/anikku) by komikku-app, based on [Aniyomi](https://github.com/aniyomiorg/aniyomi), [Mihon](https://github.com/mihonapp/mihon), TachiyomiSY and Komikku. Thank you to all their contributors. The original Anikku README is kept in [`docs/upstream/ANIKKU_README.md`](docs/upstream/ANIKKU_README.md).
`n## License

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
