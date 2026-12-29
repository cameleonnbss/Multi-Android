import java.io.File
import java.security.MessageDigest

plugins { id("com.android.library"); kotlin("plugin.compose") }

val generated = rootDir.resolve("build/aemu-module/src/main")
val syncAemu = tasks.register<Exec>("syncAemu") {
    workingDir(rootDir)
    commandLine("python3", rootProject.file("tools/aemu.py").path)
    outputs.upToDateWhen { false }
}
tasks.named("preBuild") { dependsOn(syncAemu) }

// AEmulator keeps one copy of every guest engine file per Android version. Pack each distinct content
// once, as assets/blobs/<sha1>, with assets/engines.idx ("path<TAB>sha1<TAB>size").
val engineSrc = generated.resolve("assets/engines")
val engineOut = rootDir.resolve("build/aemu-module/engineAssets")
val packEngines = tasks.register("packEngines") {
    dependsOn(syncAemu)
    inputs.dir(engineSrc)
    outputs.dir(engineOut)
    doLast {
        val all = inputs.files.files
        val first = all.first().absoluteFile
        val src = generateSequence(first) { it.parentFile }.first { p ->
            all.all { it.absoluteFile == p || it.absolutePath.startsWith(p.absolutePath + File.separator) }
        }
        val o = outputs.files.files.first()
        o.deleteRecursively()
        File(o, "blobs").mkdirs()
        val idx = StringBuilder()
        src.walkTopDown().filter { it.isFile }.sortedBy { it.invariantSeparatorsPath }.forEach { f ->
            val sha = MessageDigest.getInstance("SHA-1").digest(f.readBytes()).joinToString("") { "%02x".format(it) }
            val b = File(o, "blobs/$sha")
            if (!b.exists()) f.copyTo(b)
            val rel = f.relativeTo(src).path.replace('\\', '/')
            idx.append("engines/$rel\t$sha\t${f.length()}\n")
        }
        File(o, "engines.idx").writeText(idx.toString())
    }
}
tasks.named("preBuild") { dependsOn(packEngines) }

android {
    namespace = "com.cameleonnbss.multiandroid.aemu"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        minSdk = 31
        buildConfigField("String", "VERSION_NAME", "\"0.0.0.3-aemu\"")
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    sourceSets["main"].apply {
        manifest.srcFile(generated.resolve("AndroidManifest.xml"))
        kotlin.srcDirs(generated.resolve("kotlin"))
        java.srcDirs(generated.resolve("kotlin"))
        res.srcDirs(generated.resolve("res"))
        jniLibs.srcDirs(generated.resolve("jniLibs"))
        assets.setSrcDirs(listOf(engineOut))
    }

    packaging { jniLibs { useLegacyPackaging = true } }
    androidResources { noCompress += listOf("payload", "tar", "gz", "so", "img") }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.foundation.ExperimentalFoundationApi",
            "androidx.compose.foundation.layout.ExperimentalLayoutApi"
        )
    }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.11.00")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation:1.13.1")
    implementation("androidx.compose.material3:material3:1.5.0")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.tukaani:xz:1.10")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.brotli:dec:0.1.2")
    implementation("com.github.junrar:junrar:7.5.5")
}
