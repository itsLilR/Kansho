# Kanshō to-do (from the user, 2026-12-20; start after 10:40 pm)

Priority order. Each item: implement, test on the phone if connected (back up first), release.

1. **Browser: empty start page.** New tabs and the Browser tab open on a blank page with the address bar focused (keyboard up), not DuckDuckGo. Typing a non-URL still searches. → browser session (`claude/browser-modern-*`).
2. **TMDB info replaces the website's info.** After "Match with TMDB": offer "Use TMDB info" (title, poster, backdrop, description, genres, year, status, cast) and a setting "Always use TMDB info when matched" (default on). Applied to the library entry itself, not just the dialog; "Unlink" restores the source's info.
3. **Clean titles.** Titles from websites must not end with the site name (e.g. "Show Name - SiteName", "Show Name | SiteName", "Watch Show Name Online Free"). Strip site-name / "watch … online" decorations in `:kansho:websource` detection, for existing entries too (one-time cleanup).
4. **Popular / trending filters that work on websites.** Browse a source by Popular / Latest / Trending. For website sources: detect the site's own popular/trending/latest pages (nav links, URL patterns like /popular, /trending, /most-watched, ?sort=) during detection; if a site has none, fall back to TMDB popular/trending lists matched to the site by search. Only show filters that actually work for that site.
5. Resume paused work: modern browser + live library view (`claude/browser-modern-*`), safer migration + grid columns (`claude/migration-grid-*`).
