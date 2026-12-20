pluginManagement {
    resolutionStrategy {
        eachPlugin {
            val regex = "com.android.(library|application)".toRegex()
            if (regex matches requested.id.id) {
                useModule("com.android.tools.build:gradle:${requested.version}")
            }
        }
    }
    repositories {
        gradlePluginPortal()
        google()
        mavenCentral()
        maven(url = "https://www.jitpack.io")
    }
}

dependencyResolutionManagement {
    versionCatalogs {
        create("kotlinx") {
            from(files("gradle/kotlinx.versions.toml"))
        }
        create("androidx") {
            from(files("gradle/androidx.versions.toml"))
        }
        create("compose") {
            from(files("gradle/compose.versions.toml"))
        }
        create("sylibs") {
            from(files("gradle/sy.versions.toml"))
        }
        // AY -->
        create("aniyomilibs") {
            from(files("gradle/aniyomi.versions.toml"))
        }
        // <-- AY
    }
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        google()
        maven(url = "https://www.jitpack.io")
        // KANSHO -->
        // GeckoView, for the built-in browser
        maven(url = "https://maven.mozilla.org/maven2") {
            content { includeGroup("org.mozilla.geckoview") }
        }
        // <-- KANSHO
    }
}

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "Anikku"
include(":app")
include(":core-metadata")
include(":core:archive")
include(":core:common")
include(":data")
include(":domain")
include(":i18n")
include(":i18n-aniyomi")
// KMK -->
include(":i18n-kmk")
include(":i18n-ank")
// KANSHO -->
include(":i18n-kansho")
// <-- KANSHO
include(":flagkit")
// KMK <--
// SY -->
include(":i18n-sy")
// SY <--
// AM -->
include(":i18n-animiru")
// <-- AM
include(":macrobenchmark")
include(":presentation-core")
include(":presentation-widget")
include(":source-api")
include(":source-local")
include(":telemetry")
// KANSHO -->
include(":kansho:adblock")
include(":kansho:browser")
include(":kansho:websource")
include(":kansho:tmdb")
// <-- KANSHO
