# Kanshō — Project Status

Last updated: 2026-12-20

## Current phase
**M0 (fork & build) in progress** — local development on the user's Windows PC. Releases 0.1.0–0.1.2 published (pre-releases), PR #1 open into `main`.

## Done
- Phase 1 requirements approved → `docs/REQUIREMENTS.md` (revision 2 note at the top)
- Website test checklist → `docs/SITE_TEST_CHECKLIST.md`
- Decisions: fork Anikku; app name Kanshō; repo `kansho`
- Anikku history imported (upstream `komikku-app/anikku` @ e7c7793)
- Architecture v2 → `ARCHITECTURE.md` (**approved 2026-12-20**)
- README in the Routines style

## M0 progress
- [x] Stock Anikku builds locally (JBR 21, SDK 36); `local.properties` + `JAVA_HOME`/`ANDROID_HOME` set
- [x] Rebrand: name Kanshō, `dev.lilrajoo.kansho`, version 0.1.x
- [x] Icon: eye with play-button pupil; alternate icons (Sakura, Matcha, Ocean, Light, AMOLED), TV banners, splash colours
- [x] Updater off (upstream default); **Firebase/telemetry removed entirely** (0.1.2)
- [x] Library update default 12 h, Wi-Fi only; intro skip 85 s (upstream default)
- [x] Release key in `~/.kansho` + `scripts/release.ps1`; icons via `scripts/make-icon-png.ps1`
- [x] CI: upstream-only workflows disabled in repo settings; PR check runs without Anikku secrets
- [x] Bulk migration "confirm each": already the upstream behaviour (no auto-accept exists); documented in ARCHITECTURE §2.4
- [x] minSdk: keep upstream 26 (decided)
- [x] README roadmap + `docs/CHANGELOG.md`; About screen points to lilrajoo/Kansho, Anikku website/Discord/Weblate/privacy links removed
- [ ] Merge PR #1 into `main`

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
