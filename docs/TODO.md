# Kanshō to-do (from the user, 2026-12-20; start after 10:40 pm)

Priority order. Each item: implement, back up the phone, install, test, release.

## Fixes
0. **Back up Kanshō data (top priority):** include the `tmdb_link`, `tmdb_info` (incl. saved originals) and `kansho_entry` (Add to Home pins, ratings, manual-category flag) tables in backups and restore them: extend the backup proto with new optional fields (high field numbers, `// KANSHO`) on BackupAnime, so old backups still restore. Make sure the TMDB key (`kansho_tmdb_key`, a normal app pref) stays in backups. Unit test: a backup round-trip keeps pins, ratings and TMDB links.
1. **Home top inset:** "Recently added" heading sits under the status bar. Pad Home for the status bar like the Browser fix in 0.5.0.
2. **Browser start page:** new tabs open blank with the address bar focused, not DuckDuckGo. Typing a non-URL still searches.
3. **Browser settings stay:** any browser setting the user changes (search engine, pop-ups, ad blocking, etc.) must persist across app restarts.

## Browser essentials (user priority)
4. **Search suggestions in the address bar:** as the user types, show a dropdown of suggestions: matching history and bookmarks first (with favicon/title), then the search engine's live suggestions (DuckDuckGo `https://duckduckgo.com/ac/?q=`), and "go to <domain>" when it looks like a site. Tapping fills/opens; an arrow fills the bar to keep editing.
5. **Long-press on links:** a menu with Open in new tab, Open in background tab, Copy link, Share link, Download link (GeckoView `onContextMenu`). Long-press images: Open image in new tab, Save image, Copy image link.
6. **⋮ menu:** back/forward/reload, New tab, Bookmarks, History, Downloads, Find in page, Desktop site, Share, Settings.

## Features
7. **Auto-categorise: Anime / TV shows / Movies.** Every library entry goes into Anime, TV shows (western / non-anime series) or Movies automatically: TMDB when matched (movie vs tv; Animation + origin JP → Anime), else source hints (genres, single episode → movie). On add and once for existing entries; a manual change sticks. Library gets these as tabs; Home gets a row per category.
8. **Home pins + ratings (replaces "Favourites"):** two buttons on the details screen:
   - **Add to Home**, a pin: pinned shows get their own Home row ("On your Home"), hidden when empty.
   - **Rate**: the user's own rating (thumbs: Not for me / I like this / Love this, like Netflix), shown with the TMDB rating (★ 8.4) when matched. Home can sort/filter by "Loved". The TMDB rating is pulled automatically once matched.
9. **TMDB info replaces the website's info:** title, poster, backdrop, description, genres, year, cast and rating on the entry itself; setting "Always use TMDB info when matched" (default on); "Unlink" restores the source's info.
10. **Clean titles:** no "- SiteName" / "Watch … Online Free" decorations; clean existing entries once.
11. **What's coming screen:** grouped by the README's `###` headings with bullets; no stale cache.
12. **Popular / Latest / Trending filters that work on websites** (site's own pages, else TMDB lists matched to the site).

## New
12b. **Better "Updates" home-screen widget:** Anikku's existing widget feels plain. Make a Kanshō Glance widget: a compact list/grid of shows with new episodes (poster, title, "Ep 7 new", time ago), tap opens the episode/details; a header with count and refresh; sizes 2×2 (count + top 2 posters), 4×2 (row of posters with badges), 4×4 (list). Material You colours that follow the app theme. Replace or sit beside the old one.

## Improvements (paused sessions — resume after the above)
13. **Modern browser look** (`claude/browser-modern-*`): tab switcher, slim top bar, toolbars hide on scroll; library live view; episode-progress card. Coordinate with #2–#6, which touch the same `:kansho:browser` files: do #2–#6 in THIS session.
14. **Safer migration + Items per row** (`claude/migration-grid-*`).

## Later
15. Separate collections, preferred video server per site with fallback, private tabs, app lock, profiles.

## Versioning
When everything above "Later" is shipped and tested, the release is **2.0.1**. Until then: 0.x.
