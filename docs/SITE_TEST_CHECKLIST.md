# Website Test Checklist (on-device)

**Who does this:** you, on the OPPO Find X9 Pro. These checks need a real phone, real sites and (for region items) a Singapore connection, so they can't be run from the build machine. Everything marked 👤 below needs you; nothing here has been run yet.

## How to run a pass (per site, ~15 min)
1. Install the latest build. In **Browse → Websites → Add website**, enter the site's address (it is listed in the register at the bottom). Note what was detected (name, icon, search method) in section 2.
2. If you see a bot check, open the site in the Kanshō browser, pass it yourself, then add it again. Never bypass logins, DRM or region limits; 🚫 is a valid result.
3. Work through sections 1 → 5 of the template. Tick only what you actually saw. Record failures with a one-line note (what you tapped, what happened).
4. Fill the site's row in the register, then copy section 6 (summary) into a message to me or into `docs/`.

## Also check these app-level items once (👤)
| # | Check | Result |
|---|---|---|
| A1 | Bulk migration: nothing moves until you confirm each match (menu → Confirm this match); unconfirmed ones are left untouched | |
| A2 | Migration keeps progress, categories and trackers; "Copy" keeps the old entry | |
| A3 | In the player, pick a different audio/subtitle language on one series, close and reopen it: the choice is remembered; another series still uses Japanese audio + English subs | |
| A4 | Episode counts as watched at 90% | |
| A5 | Automatic backup runs daily and keeps the last 5 | |
| A6 | Library update runs every 12 h on Wi-Fi only and notifies | |

Which template items need you: all of them. 5.2/5.3/5.9 need DRM-capable and region-specific sites (mewatch, Viu, Bilibili need a Singapore connection); 1.3 needs a free account where the site offers one.

---


Copy the template below for every website tested. Record results honestly:
✅ works automatically · 🟡 works with manual help · ❌ not supported · 🚫 not allowed (DRM / account / region / terms) · ⏳ not tested yet.

Rule: never bypass DRM, paywalls, logins or geo-restrictions. A 🚫 result is a valid, expected outcome.

---

## Template

**Site:** <name> — <URL>
**Tested on:** <date> · App version <x.y.z> · Device <model> · Android <ver> · Region/VPN: <country, none>
**Content model:** free / mixed free+premium / account required / region-locked

### 1. Access & browsing
| # | Check | Result | Notes |
|---|---|---|---|
| 1.1 | Home page loads and renders correctly | | |
| 1.2 | Navigation, scrolling, menus, JS-heavy pages work | | |
| 1.3 | Cookies/login persist after app restart (only if free account exists) | | |
| 1.4 | Mobile vs desktop mode both usable | | |
| 1.5 | Region block or bot check (e.g. Cloudflare) encountered? | | |
| 1.6 | Ad blocking on: site still works (no broken layout/player) | | |
| 1.7 | Ad blocking: ads/trackers/pop-ups blocked (count from blocker log) | | |

### 2. Source detection (adding the site by URL)
| # | Check | Result | Notes |
|---|---|---|---|
| 2.1 | Site name + icon detected | | |
| 2.2 | Search method detected (OpenSearch / search form / URL pattern / none) | | method: |
| 2.3 | Search works without manual help | | |
| 2.4 | "Teach once" fallback needed? Did it work? | | |
| 2.5 | Listing/browse pages detected (for feeds) | | |
| 2.6 | RSS/Atom/sitemap found (for feeds) | | |

### 3. Metadata detection (on a title page)
Record which source supplied each field: JSON-LD / Open Graph / microdata / HTML heuristics / external (TMDB etc.) / manual.
| # | Field | Result | Source |
|---|---|---|---|
| 3.1 | Title | | |
| 3.2 | Poster / thumbnail | | |
| 3.3 | Description | | |
| 3.4 | Year | | |
| 3.5 | Genre(s) | | |
| 3.6 | Movie vs TV type | | |
| 3.7 | Seasons / episodes list | | |
| 3.8 | Canonical URL stable (same item = same URL) | | |

### 4. Library, feeds & migration
| # | Check | Result | Notes |
|---|---|---|---|
| 4.1 | Save title to library from browser | | |
| 4.2 | Save title from search result | | |
| 4.3 | Manual metadata edit saved | | |
| 4.4 | Feed shows new/recent items | | |
| 4.5 | Saved search → feed refresh finds new matches | | |
| 4.6 | Migration to/from this site finds the correct match | | |
| 4.7 | Duplicate detection against other sites | | |

### 5. Playback
| # | Check | Result | Notes |
|---|---|---|---|
| 5.1 | Video type found: MP4/WebM direct / HLS / DASH / embedded iframe / none | | type: |
| 5.2 | DRM present (Widevine etc.)? → if yes, site player only, mark 🚫 for internal | | |
| 5.3 | Plays in internal player (mpv) | | |
| 5.4 | Plays in the site's own player inside the app browser | | |
| 5.5 | Fullscreen works (internal / site player) | | |
| 5.6 | Subtitles found and selectable | | format: |
| 5.7 | Multiple audio tracks / qualities selectable | | |
| 5.8 | Resume position saved and restored | | |
| 5.9 | Picture-in-picture works | | |
| 5.10 | Intro/outro skip data available (chapters etc.) | | |

### 6. Summary
- **Works automatically:**
- **Needs manual handling:**
- **Not supported / not allowed:**
- **Bugs filed:**
- **Site-specific code needed?** (needs approval — explain why)

---

## Test site register

| Site | Model | Browse | Search | Metadata | Feed | Internal play | Site play | Subs | Last tested |
|---|---|---|---|---|---|---|---|---|---|
| mewatch.sg | mixed, SG region | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
| archive.org/details/movies | free, open licences | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
| studio.blender.org/films | free, CC-BY | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
| nfb.ca | free, some region limits | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
| viu.com | mixed, region-dependent | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
| bilibili.tv | anime, free+premium, SEA | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | ⏳ | — |
