plugins {
    id("com.android.application") version "9.5.3" apply false
    kotlin("plugin.compose") version "2.5.0" apply false
}
// this folder is a standalone build: it never depends on the root project
allprojects { layout.buildDirectory.set(rootDir.resolve("build/$name")) }
