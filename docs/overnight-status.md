# Overnight status

## Run 2026-12-20 (scheduled check)
- Sessions kansho-browser2, kansho-tmdb are working; kansho-grid was idle with unpushed work and was nudged.
- No branches pushed yet by any of the three sessions (all had uncommitted changes), so nothing merged, nothing released.
- Nudged all three to commit + push after each compiling step.
- Next run: merge pushed branches into `kansho` (watch .sqm numbering), run spotlessApply + compileReleaseKotlin + testReleaseUnitTest, bump version, release.ps1, gh release. Then assign #12 / #12b.
- Note: main checkout has an uncommitted MainActivity.kt edit (force update check on launch), not mine; left untouched.
