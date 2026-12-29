plugins { id("com.android.application"); kotlin("plugin.compose") }
android {
    namespace = "dev.droidharmony.hub"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig { applicationId = "dev.droidharmony.hub"; minSdk = 31; targetSdk = 36; versionCode = 2; versionName = "0.2.0" }
    buildTypes { configureEach { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    lint { checkReleaseBuilds = false }
}
dependencies {
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.core:core:1.13.1")
}
kotlin { compilerOptions { optIn.addAll("androidx.compose.material3.ExperimentalMaterial3Api", "androidx.compose.foundation.ExperimentalFoundationApi", "androidx.compose.foundation.layout.ExperimentalLayoutApi") } }
