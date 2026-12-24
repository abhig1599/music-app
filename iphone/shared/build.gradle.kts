plugins {
    kotlin("multiplatform")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

// Icons and the font are the Android app's own files, copied in at every build, so there is only one set of them.
val android = rootProject.layout.projectDirectory.dir("../app/src/main/res")
val bringArt = tasks.register<Sync>("bringArt") {
    from(android.dir("drawable")) { include("hi_back.xml", "hi_folder.xml", "hi_next.xml", "hi_pause.xml", "hi_play.xml", "hi_previous.xml", "hi_shuffle.xml", "music_blob_1.xml", "music_blob_2.xml", "music_blob_3.xml", "music_blob_4.xml"); into("drawable") }
    from(android.dir("font")) { into("font") }
    from("files") { into("files") }
    into(layout.buildDirectory.dir("art"))
}

kotlin {
    jvm("desktop") // only to test and draw the screens on a computer
    listOf(iosArm64(), iosSimulatorArm64()).forEach { it.binaries.framework { baseName = "Shared"; isStatic = true } }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.compose.runtime:runtime:1.13.0")
            implementation("org.jetbrains.compose.foundation:foundation:1.13.0")
            implementation("org.jetbrains.compose.material3:material3:1.13.0")
            implementation("org.jetbrains.compose.ui:ui:1.13.0")
            implementation("org.jetbrains.compose.components:components-resources:1.13.0")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
        getByName("desktopTest").dependencies {
            implementation(compose.desktop.currentOs)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
        }
    }
}

compose.resources {
    packageOfResClass = "com.abhi.justmusic.res"
    generateResClass = always
    customDirectory("commonMain", bringArt.map { layout.buildDirectory.dir("art").get() })
}

tasks.withType<AbstractTestTask>().configureEach { testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true } }
