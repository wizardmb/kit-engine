plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvm("desktop")
    sourceSets {
        named("desktopMain") {
            dependencies {
                implementation(project(":"))
                implementation(libs.compose.foundation)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.witerius.kit.sample.MainKt"
    }
}

// The narrative editor of the demo keeps its cards here, whatever the working directory is.
tasks.withType<JavaExec>().configureEach {
    systemProperty("kit.narrative", layout.projectDirectory.dir("narrative").asFile.path)
}
