# Regenerating the baseline profile

`app/src/main/baseline-prof.txt` predates the Kanshō screens (browser, website sources, TMDB), so those paths run uncompiled on first launch. It can only be regenerated on a device or emulator (API 28+), not headless:

1. Build and install the benchmark variant on a connected device: `.\gradlew.bat :app:assembleBenchmark`.
2. Run `.\gradlew.bat :macrobenchmark:connectedBenchmarkAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=tachiyomi.macrobenchmark.BaselineProfileGenerator`.
3. Pull the generated `*-baseline-prof.txt` from `macrobenchmark/build/outputs/connected_android_test_additional_output/` and merge it into `app/src/main/baseline-prof.txt` (keep the existing rules).

`BaselineProfileGenerator` now also opens Library, Browser and Browse before the existing Updates, History and Settings steps.
