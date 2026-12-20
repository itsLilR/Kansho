plugins {
    id("mihon.library")
    kotlin("android")
    kotlin("plugin.serialization")
}

android {
    namespace = "dev.lilrajoo.kansho.tmdb"
}

dependencies {
    implementation(projects.sourceApi)
    implementation(projects.core.common)
    implementation(kotlinx.bundles.serialization)
    implementation(kotlinx.coroutines.android)

    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
