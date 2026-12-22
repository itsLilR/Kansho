plugins {
    id("mihon.library")
    kotlin("android")
}

android {
    namespace = "dev.lilrajoo.kansho.adblock"
    // Keeps _locales, see app/build.gradle.kts.
    androidResources.ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:!CVS:!thumbs.db:!picasa.ini:!*~"
}

dependencies {
    // arm64-only build of GeckoView. Pinned to 153: 154+ pull androidx libraries that need AGP 9.1 / compileSdk 37.
    api("org.mozilla.geckoview:geckoview-arm64-v8a:153.0.20260810162159")
}
