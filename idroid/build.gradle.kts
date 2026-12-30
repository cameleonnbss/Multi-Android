import java.io.File

plugins { id("com.android.library") }

// iDroid (tiann/iDroid, GPL-3.0) is fetched at build time from its pinned tag v0.14.1 by
// tools/idroid.py, renamed to com.cameleonnbss.multiandroid.idroid, and compiled into
// Multi-Android as this module. No external app is needed to start iOS.
val generated = rootDir.resolve("build/idroid-module/src/main")
val syncIdroid = tasks.register<Exec>("syncIdroid") {
    workingDir(rootDir)
    commandLine("python3", rootProject.file("tools/idroid.py").path)
    outputs.upToDateWhen { false }
}
tasks.named("preBuild") { dependsOn(syncIdroid) }

android {
    namespace = "com.cameleonnbss.multiandroid.idroid"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    enableKotlin = false

    defaultConfig {
        minSdk = 31
    }

    sourceSets["main"].apply {
        manifest.srcFile(generated.resolve("AndroidManifest.xml"))
        java.srcDirs(generated.resolve("java"))
        res.srcDirs(generated.resolve("res"))
        jniLibs.srcDirs(generated.resolve("jniLibs"))
        assets.srcDirs(generated.resolve("assets"))
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += "**/*.so"
        }
    }
    androidResources { ignoreAssetsPattern = "!.DS_Store" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    compileOnly(project(":idroid-hiddenapi"))
    implementation(fileTree(generated.resolve("libs")) { include("*.jar") })
}
