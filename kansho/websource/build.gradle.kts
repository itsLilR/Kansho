plugins {
    id("mihon.library")
    kotlin("android")
    kotlin("plugin.serialization")
}

android {
    namespace = "dev.lilrajoo.kansho.websource"
}

dependencies {
    compileOnly("org.jspecify:jspecify:1.0.0")
    implementation(projects.sourceApi)
    implementation(projects.core.common)
    implementation(kotlinx.bundles.serialization)
    implementation(kotlinx.coroutines.android)
    implementation(libs.jsoup)

    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
