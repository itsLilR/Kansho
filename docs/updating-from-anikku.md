# Updating Kanshō from Anikku

## 1. See what is new

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-upstream.ps1
```

It lists Anikku's new commits and the files that would conflict. It changes nothing.

## 2. Merge on its own branch

```powershell
git switch -c merge/anikku kansho
git merge upstream/master
```

Merge, don't copy commits one by one: git then remembers what has already been taken.

## 3. Fix conflicts

- Kanshō's changes inside Anikku's files are marked `// KANSHO -->` … `// <-- KANSHO`. Keep those blocks and take Anikku's version of the rest.
- **Migrations:** Kanshō numbers its own migrations. If Anikku adds one, give it the next free Kanshō number.
- Keep the app ID `dev.lilrajoo.kansho`, Kanshō's README and its own updater.

## 4. Check

```powershell
./gradlew spotlessApply :app:testReleaseUnitTest
```

Then play a video on the emulator, with subtitles, and open a video from the built-in browser. Merge into `kansho` when both work.

## Keeping future merges easy

- Put new Kanshō code in its own files under `dev/lilrajoo/kansho`, not inside Anikku's files.
- In Anikku's files add only short calls, marked with `// KANSHO`.
- Player features reach Anikku's player through `PlayerHost`. It is implemented in one block in `PlayerViewModel.kt`; if Anikku renames something, fix it there.

| Feature | File in `dev/lilrajoo/kansho/player` |
|---|---|
| Online subtitles, timing, remembered tracks and speed | `PlayerSubtitles.kt` |
| Skip intro and credits, "Up next" | `PlayerSkip.kt` |
| Browser videos: resume position, piece list | `PagePlayback.kt` |
