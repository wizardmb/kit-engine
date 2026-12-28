plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

group = "com.witerius"
version = "0.1.0-SNAPSHOT"

kotlin {
    jvm("desktop")

    sourceSets {
        commonTest.dependencies { implementation(kotlin("test")) }

        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.ui)
            implementation(libs.compose.foundation)
            implementation(libs.coroutines.core)
        }
    }
}
