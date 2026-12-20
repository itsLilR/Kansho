# Kanshō — Project Status

Last updated: 2026-12-20

## Current phase
**Phase 2 done → starting M0 (fork & build)**. Development moves from the cloud session to a local Claude Code session on the user's Windows PC.

## Done
- Phase 1 requirements approved → `docs/REQUIREMENTS.md` (revision 2 note at the top)
- Website test checklist → `docs/SITE_TEST_CHECKLIST.md`
- Decisions: fork Anikku; app name Kanshō; repo `kansho`
- Anikku history imported (upstream `komikku-app/anikku` @ e7c7793)
- Architecture v2 → `ARCHITECTURE.md` (**approved 2026-12-20**)
- README in the Routines style

## Handoff to the local session (read first)
- Working branch: `claude/trusting-noether-2z43mu` (no `main` yet; ask the user before creating one).
- Add the upstream remote after cloning: `git remote add upstream https://github.com/komikku-app/anikku` then `git fetch upstream`.
- Upstream `CLAUDE.md` / `AGENTS.md` describe Anikku's build; Kanshō rules are in `ARCHITECTURE.md` (§5 upstream strategy, §7 testing etiquette).
- User preferences: brief explanations; explain each feature, list files, build, fix errors, give phone test steps, and wait for approval before major stages. Never claim untested things work.
- User's phone: OPPO Find X9 Pro (ColorOS), Android 14+, sideload only. Routines (`C:\Users\<user>\.routines`) shows how they sign releases (PowerShell scripts).

## Next (M0 — fork & build)
1. Build stock Anikku locally (`./gradlew assembleDebug` or `assemblePreview`; JDK 17+, compileSdk 36) and confirm it runs on the phone.
2. Rebrand: app name **Kanshō**, `applicationId` `dev.lilrajoo.kansho` (debug suffix `.dev`), new icon, disable upstream self-updater, keep telemetry off (never pass `-Pinclude-telemetry`).
3. Defaults (ARCHITECTURE §2.4): intro skip 85 s, library update 12 h Wi-Fi only, bulk migration confirm-each; check per-series audio/subtitle memory.
4. Decide minSdk (requirement says Android 14+; upstream is 26 — raising it is optional).
5. Release signing key + release script (like Routines), first Kanshō APK, update README roadmap and `docs/CHANGELOG.md`.
6. Then Phase 3: UI/UX for Home, Browser and website sources.

## Blockers
- None for local builds. Test sites to be checked from the user's connection, following the testing etiquette.

## Known bugs
None of our own yet.

## README conventions (same as Routines)
Centred header with emoji + badges · "What it does" emoji feature table · Screens as **rendered HTML replicas** in `docs/readme/screens` (rendered to PNG, labelled as replicas, never fake device screenshots) · Colour themes · Install / update · Permissions · Roadmap with checkboxes per version · Building from source · Built with · Credits. Update the roadmap at every release.
