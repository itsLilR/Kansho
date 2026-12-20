# Coherence review (after removing Home)

| Area | Change |
|------|--------|
| Bottom tabs | Library, Browser, Updates, Browse, More. Updates and History are one tab named "Updates" with an Updates / History segmented control (last side remembered). The existing screens are reused (`UpdatesTab.UpdatesContent`, `HistoryTab.HistoryContent`). Tapping the tab while selected resumes the last watched episode on either side. Widget/notification taps open the Updates side, History deep links the History side. More no longer lists Updates or History, and the two nav-bar switches (and `showNavUpdates`/`showNavHistory`) are removed; a stored "History" start screen falls back to Library. |
| Start tab | `StartScreen.HOME` removed; default is Library. A stored "HOME" value falls back to the default. |
| Details button | One button, "Add to library" / "In library", adds or removes. The pin chip and "Add to Home" wording are gone; bulk toolbar and history item say "Add to library" again. |
| Home code and strings | `HomeTab` and every `home_*`, `label_home`, `action_add_to_home` and `action_on_home` string deleted. The `pinned` column in `kansho_entry` stays in the DB and in backups, unused. |
| Rating | `PinRateRow` renamed `RatingRow`: own rating (Not for me / Like / Love) beside the tracker score, else the TMDB rating. |
| Library | New "Loved" filter and "My rating" sort in Library's filter/sort sheet. Anime / TV shows / Movies are real categories, so they appear as Library tabs. |
| Left alone | "Pinned sources" in Browse and Mihon's "show home on related" setting are unrelated to the removed Home. |
| Auto categories | Four: Anime, Anime movies, TV shows, Movies (`LibraryCategorizer`). A one-time re-sort moves anime films out of "Anime" into "Anime movies", only for entries still in the category the old categoriser chose, so manual moves are kept. Library tabs and the filter sheet list them because they are real categories. |
