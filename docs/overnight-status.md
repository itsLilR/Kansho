# Overnight status

## Run 2026-12-20 (scheduled check)
- Sessions kansho-browser2, kansho-tmdb are working; kansho-grid was idle with unpushed work and was nudged.
- No branches pushed yet by any of the three sessions (all had uncommitted changes), so nothing merged, nothing released.
- Nudged all three to commit + push after each compiling step.
- Next run: merge pushed branches into `kansho` (watch .sqm numbering), run spotlessApply + compileReleaseKotlin + testReleaseUnitTest, bump version, release.ps1, gh release. Then assign #12 / #12b.
- Note: main checkout has an uncommitted MainActivity.kt edit (force update check on launch), not mine; left untouched.

## Run 2026-12-21 (scheduled check)
- No linked sessions are running. All claude/* branches on origin are fully merged into `kansho` (0 commits ahead). Nothing to merge.
- Latest release is 0.12.0 (v0.12.0); working tree clean.
- Only unchecked README roadmap item: "Test everything on the phone, then release 2.0.1". Needs the user's phone testing, so no 2.0.1 release was made.
- Next: user tests 0.12.0 on the phone and reports issues; then release 2.0.1.

## Run 2026-12-21 (later scheduled check)
- No linked sessions running; every claude/* branch is fully merged into `kansho`. Nothing to merge or release.
- Latest release is 0.15.1. Remaining unchecked roadmap items need the phone test pass (2.0.1 waits on that).
- Next: user tests 0.15.1 on the phone and reports issues.

## Run 2026-12-21 (afternoon scheduled check)
- No linked Kanshō sessions running; no claude/* branch has unmerged commits. Nothing to merge.
- Latest release is 1.7.4. `kansho` has 2 newer pushed commits (Discover trending month/year, Browse Migrate tab) that are not released yet; the main session owns them, so I did not cut a release in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-21 (night scheduled check)
- No linked sessions running; no claude/* branch has unmerged commits. Nothing to merge.
- Latest published release is 1.7.5. `kansho` already has 1.7.6 committed minutes before this run (release notes drafted); the main session is mid-release, so I did not build or publish in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-22 (morning scheduled check)
- No linked sessions running; no claude/* branch has unmerged commits. Nothing to merge.
- Latest release is 1.7.6. Local `kansho` holds 2 unpushed commits from the main session (full TV/movie list pages; "WIP 1.7.7-test"). The WIP is not a finished release, so I did not build or publish it.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-22 (second scheduled check)
- The main Kanshō session and kansho-tmdb are actively working; the main checkout has uncommitted Discover/Browse edits from the main session. No claude/* branch has unmerged commits, so nothing to merge.
- Latest release is still 1.7.6; I did not build or publish in parallel with the main session's WIP 1.7.7.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-22 (third scheduled check)
- The main Kanshō session is actively working (uncommitted player edits in the main checkout). No other session is running; no claude/* branch has unmerged commits. Nothing to merge.
- Latest full release is 1.7.6; 1.7.7-test3 is a pre-release from the main session. I did not build or publish in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-22 (fourth scheduled check)
- No linked sessions running; no claude/* branch has unmerged commits. Nothing to merge.
- Latest full release is 1.7.6; main session has published pre-releases up to 1.7.7-test6 (idle now). I did not build or publish a release in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-23 (morning scheduled check)
- No linked sessions running; no origin/claude/* branch has unmerged commits. Nothing to merge.
- Latest full release is 1.8.0 and matches the tip of `kansho` (c50e3679ff); working tree clean, so no new release was cut.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-23 (second scheduled check)
- No linked sessions running; no origin/claude/* branch has unmerged commits. Nothing to merge.
- Latest release is 1.8.0 (tip of `kansho`); nothing new to release.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-23 (third scheduled check)
- No origin/claude/* branch has unmerged commits (only an upstream/ branch, not ours). Nothing to merge.
- Latest full release is 1.8.0; `kansho` tip is the main session's 1.8.1-test2 pre-release. I did not cut a release in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).

## Run 2026-12-23 (evening scheduled check)
- No linked sessions running. Only `origin/claude/project-thread-gr1sp4` has 1 commit not in `kansho`; it isn't one of our work-list branches, so I left it unmerged.
- Latest full release is 1.8.0; `kansho` tip is the main session's 1.8.1-test2 pre-release. No release cut in parallel.
- Remaining roadmap items need the user's phone test pass (2.0.1 waits on that).
