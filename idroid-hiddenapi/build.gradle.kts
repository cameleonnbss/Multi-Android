plugins { id("com.android.library") }

// Stubs of Android hidden classes that iDroid compiles against; never packed into the APK.
val generated = rootDir.resolve("build/idroid-module/hidden-api")
tasks.named("preBuild") { dependsOn(":idroid:syncIdroid") }

android {
    namespace = "com.cameleonnbss.multiandroid.idroid.hiddenapi"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    enableKotlin = false

    defaultConfig { minSdk = 31 }
    sourceSets["main"].java.directories.add(generated.path)
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    lint { abortOnError = false; checkReleaseBuilds = false }
}
