plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvm("desktop")
    sourceSets {
        named("desktopTest") { dependencies { implementation(kotlin("test")) } }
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
// Another folder for one run: gradlew :sample:run -Pnarrative=build/example
val narrative = providers.gradleProperty("narrative").orNull?.let { rootProject.file(it) } ?: layout.projectDirectory.dir("narrative").asFile
tasks.withType<JavaExec>().configureEach {
    systemProperty("kit.narrative", narrative.path)
}
