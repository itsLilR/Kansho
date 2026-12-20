plugins {
    id("mihon.library")
    kotlin("android")
}

android {
    namespace = "mihon.telemetry"

    sourceSets {
        getByName("main") {
            // KANSHO --> Firebase removed: always the no-op telemetry
            kotlin.srcDirs("src/noop/kotlin")
            manifest.srcFile("src/noop/AndroidManifext.xml")
            // <-- KANSHO
        }
    }
}

dependencies {
    // Better logging (EH)
    implementation(sylibs.xlog)
}
