# Coherence review (after removing Home)

| Area | Change |
|------|--------|
| Bottom tabs | Home tab removed. Tabs are Library, Updates (now on by default), Browse, Browser, More. History stays reachable from More. |
| Start tab | `StartScreen.HOME` removed; default is Library. A stored "HOME" value falls back to the default. |
| Details button | One button, "Add to library" / "In library", adds or removes. The pin chip and "Add to Home" wording are gone; bulk toolbar and history item say "Add to library" again. |
| Home code and strings | `HomeTab` and every `home_*`, `label_home`, `action_add_to_home` and `action_on_home` string deleted. The `pinned` column in `kansho_entry` stays in the DB and in backups, unused. |
| Rating | `PinRateRow` renamed `RatingRow`: own rating (Not for me / Like / Love) beside the tracker score, else the TMDB rating. |
| Library | New "Loved" filter and "My rating" sort in Library's filter/sort sheet. Anime / TV shows / Movies are real categories, so they appear as Library tabs. |
| Left alone | "Pinned sources" in Browse and Mihon's "show home on related" setting are unrelated to the removed Home. |
