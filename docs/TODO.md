# Kanshō to-do (from the user, 2026-12-20; start after 10:40 pm)

Priority order. Each item: implement, back up the phone, install, test, release.

## Fixes
1. **Home top inset:** "Recently added" heading sits under the status bar (overlaps the clock/icons). Pad Home for the status bar like the Browser fix in 0.5.0.
2. **Browser start page:** new tabs open blank with the address bar focused, not DuckDuckGo. Typing a non-URL still searches.
3. **What's coming screen:** show the README roadmap grouped under its `###` headings (Features / Improvements / Later) as section titles with bullet items, not one numbered list. Make sure it isn't served a stale cached copy (no-cache request).

## Features
4. **Auto-categorise: Anime / TV shows / Movies.** Every library entry is automatically put in one of three built-in categories: Anime, TV shows (western / non-anime series), Movies. Decide using TMDB when matched (type movie vs tv; genre "Animation" + origin country JP → Anime), else source hints (source type/name, genres, single-episode = movie). Runs on add and once for existing entries; the user can change an entry's category by hand and that sticks. Library gets these as tabs.
5. **Favourites that mean something:** Home's "Favourites" row currently just repeats the library. Add a real Favourite toggle (heart on the details screen and long-press menu); the Home row shows only favourites and hides when empty. Home rows per category (Anime / TV shows / Movies) once #4 exists.
6. **TMDB info replaces the website's info:** after "Match with TMDB", use TMDB's title, poster, backdrop, description, genres, year and cast on the entry itself; a setting "Always use TMDB info when matched" (default on); "Unlink" restores the source's info.
7. **Clean titles:** website titles never end with the site name ("Show - SiteName", "Show | SiteName", "Watch Show Online Free"); also clean existing entries once.
8. **Popular / Latest / Trending filters that work on websites:** detect each site's own popular/trending/latest pages; if none, use TMDB popular/trending matched to the site. Only show filters that work for that site.

## Improvements (paused sessions — resume after the above)
9. **Modern browser** (`claude/browser-modern-*`): tab switcher instead of tab chips, slim top bar, toolbars hide on scroll; library live view; episode-progress card on live sites.
10. **Safer migration + Items per row** (`claude/migration-grid-*`).

## Later
11. Separate collections, preferred video server per site with fallback, private tabs, app lock, profiles.
