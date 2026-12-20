# Kanshō — Project Status

Last updated: 2026-12-20

## Current phase
**Phase 2 — Architecture v2** (fork of Anikku), awaiting approval.

## Done
- Phase 1 requirements approved → `docs/REQUIREMENTS.md` (revision 2 note at the top)
- Website test checklist → `docs/SITE_TEST_CHECKLIST.md`
- Decisions: fork Anikku; app name Kanshō; repo `kansho`
- Anikku history imported (upstream `komikku-app/anikku` @ e7c7793)
- Architecture v2 → `ARCHITECTURE.md`

## Next
1. Approve architecture v2.
2. Allow build hosts (ARCHITECTURE §8).
3. M0: build stock Anikku in the cloud, rebrand, first Kanshō APK.
4. Phase 3: UI/UX for Home, Browser and website sources.

## Blockers
- The cloud build needs `dl.google.com`, `maven.mozilla.org`, `jitpack.io`, `www.jitpack.io`.
- Test sites are not reachable from the cloud session yet.

## Known bugs
None of our own yet.

## README conventions (same as Routines)
Centred header with emoji + badges · "What it does" emoji feature table · Screens as **rendered HTML replicas** in `docs/readme/screens` (rendered to PNG, labelled as replicas, never fake device screenshots) · Colour themes · Install / update · Permissions · Roadmap with checkboxes per version · Building from source · Built with · Credits. Update the roadmap at every release.
