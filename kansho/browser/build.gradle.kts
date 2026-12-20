plugins {
    id("mihon.library")
    id("mihon.library.compose")
    kotlin("android")
    kotlin("plugin.serialization")
}

android {
    namespace = "dev.lilrajoo.kansho.browser"
}

dependencies {
    api(projects.kansho.adblock)
    implementation(projects.core.common)
    implementation(projects.i18nKansho)
    implementation(projects.presentationCore)

    implementation(compose.activity)
    implementation(compose.foundation)
    implementation(compose.material3.core)
    implementation(compose.material.icons)
    implementation(compose.ui.util)
    implementation(kotlinx.coroutines.android)

    testImplementation(libs.bundles.test)
    testRuntimeOnly(libs.junit.platform.launcher)
}
