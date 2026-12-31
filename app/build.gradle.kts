plugins { id("com.android.application"); kotlin("plugin.compose") }
val out = rootDir.resolve("build")
android {
    namespace = "com.cameleonnbss.multiandroid"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { applicationId = "com.cameleonnbss.multiandroid"; minSdk = 31; targetSdk = 28; versionCode = 11; versionName = "0.7.0"; ndk { abiFilters += "arm64-v8a" } }
    // the key the app on the phone was signed with: with another one Android would want it removed first, and HarmonyOS' data with it. build.sh sets these
    signingConfigs { create("own") { val pass = System.getenv("MULTIANDROID_KEY_PASS") ?: "android"; storeFile = file(System.getenv("MULTIANDROID_KEY") ?: out.resolve("debug.jks").path); storePassword = pass; keyPassword = pass; keyAlias = System.getenv("MULTIANDROID_KEY_ALIAS") ?: "msh" } }
    buildTypes { configureEach { signingConfig = signingConfigs["own"]; isMinifyEnabled = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro") } }
    sourceSets["main"].apply { jniLibs.directories.add(out.resolve("jni").path); assets.directories.add(out.resolve("assets").path) }
    packaging { jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/*.so" } } // libmsh.so is a program: it has to lie in the file system
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    androidResources { generateLocaleConfig = true; ignoreAssetsPattern = "!.DS_Store"; noCompress += listOf("zst") } // the languages are the folders res/values-*; iDroid's bundles keep their _CodeSignature folders
    lint { checkReleaseBuilds = false }
}
dependencies {
    implementation(project(":shared"))
    implementation(project(":aemu"))
    implementation(project(":idroid"))
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.core:core:1.13.1")
    implementation("com.github.luben:zstd-jni:1.5.7-3@aar")
    implementation("org.tukaani:xz:1.10")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
kotlin { compilerOptions { optIn.addAll("androidx.compose.material3.ExperimentalMaterial3Api", "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi", "androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.foundation.layout.ExperimentalLayoutApi") } }
