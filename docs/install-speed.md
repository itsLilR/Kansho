# Why installing Kanshō takes minutes

Findings from the 0.9.x arm64 release APK (`app-arm64-v8a-release-unsigned.apk`) and the install code. No device was
attached while writing this, so **nothing below is a measured install time**; sizes are measured, times are reasoning.

## What the APK contains (arm64-v8a, 137 MB)

| Part | Raw | In the APK |
|---|---|---|
| Native libs (35 `.so`) | 223 MB | 95 MB (deflated) |
| of which `libxul.so` (GeckoView) | 153 MB | 64 MB |
| `libavcodec`, `libgojni`, `libmpv`, `libcrashtools`, … | ~70 MB | ~31 MB |
| 4 dex files | 34 MB | 14 MB |
| GeckoView `omni.ja` (already zip) | 15 MB | 14 MB |
| uBlock Origin assets (≈600 files, filter lists) | ~17 MB | ~3 MB |

The updater already downloads only the APK for the phone's ABI (`ReleaseServiceImpl`), so users get 137 MB, not the
216 MB universal APK. Anyone who sideloads the universal APK installs about 80 MB more and is slower.

## Suspects, in the order I think they matter

1. **Package verification / Play Protect (most likely the "minutes").** Android hands every sideloaded APK to the
   verifier. Play Protect (and vendor scanners such as Samsung's, Xiaomi's, Oppo's) scans the whole file, and for an
   app it has never seen it may upload it for analysis. That cost scales with APK size and happens *inside* the
   install; it cannot be changed from the app. Test: turn off Play Protect "Scan apps with Play Protect" (Play Store →
   profile → Play Protect → settings) and time an update.
2. **Extracting native libs (`useLegacyPackaging = true`).** With compressed libs the installer inflates and writes
   223 MB of `.so` files into app storage, and keeps the compressed copy in the APK as well. On flash storage that is
   several seconds to a minute or so on slow phones, not minutes by itself, but it also doubles the storage written
   (APK 137 MB + 223 MB of libs).
3. **dex2oat.** 34 MB of dex is verified/compiled at install. The baseline profile is tiny (25 KB) so compilation is
   quick (verify plus profile-guided methods); expect tens of seconds on a slow CPU, not minutes. After an update the
   background job may recompile later, which feels like slow first launch rather than slow install.
4. **Copying into the PackageInstaller session.** The updater streams the file once (137 MB). This is I/O-bound and a
   few seconds. It wrote with an unknown length (`openWrite(..., -1)`), so the system could not preallocate.

## Options

| Option | APK size (arm64) | Install work | Verdict |
|---|---|---|---|
| **Now: compressed libs** (`useLegacyPackaging = true`) | 137 MB | inflate + write 223 MB libs | current |
| Uncompressed, page-aligned libs (`useLegacyPackaging = false`, `extractNativeLibs=false`) | about **266 MB** (+129 MB: 95 MB deflated → 223 MB raw) | no extraction, libs mmap'd from the APK; storage use drops (no second copy) | faster install, but the download nearly doubles and Play Protect scans 2× the bytes, so it may not feel faster. **Not applied.** |
| Compress only non-Gecko libs | not possible with AGP: the setting is global (`extractNativeLibs` is one manifest flag and uncompressed libs must be page-aligned, all or nothing) | | would need Gecko shipped outside the APK |
| Ship GeckoView as a separate download (on-demand module or first-run download) | main APK about **70 MB** | install is much faster; browser tab downloads about 64 MB once | biggest real win, but a feature-sized change |
| Single ABI only (drop x86/x86_64 releases) | no change for arm64 users | none | already per-ABI |
| Install session tweaks (size known up front, `fsync`, `INSTALL_SCENARIO_FAST` on Android 13+) | none | removes some copy/optimisation work | **applied**, small and safe |

## What changed in the code

`AppUpdateDownloadJob.installSession` now declares the APK size to the installer, uses a sized `openWrite`, `fsync`s
the stream and, on Android 13+, sets `INSTALL_SCENARIO_FAST` (which asks the system to skip install-time
optimisation work and do it later). These cut a little I/O and compile time; they do not touch verification.

## Recommendation

1. Time one install with Play Protect scanning off. If that turns minutes into seconds, the cause is the scan and the
   remedy is user-side (or a smaller APK).
2. If it is still slow, the next lever is size: split GeckoView out of the base APK. Switching to uncompressed libs
   trades install CPU for +129 MB download and storage; only do it if the installer is measured to be CPU-bound on
   extraction.
