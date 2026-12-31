plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

group = "com.witerius"
version = "0.1.0-SNAPSHOT"

kotlin {
    jvm("desktop")

    sourceSets {
        commonTest.dependencies { implementation(kotlin("test")) }
        named("desktopTest") { dependencies { implementation(compose.desktop.currentOs) } }

        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.ui)
            api(libs.compose.foundation)
            implementation(libs.coroutines.core)
            implementation(libs.serialization.json)
        }
    }
}
