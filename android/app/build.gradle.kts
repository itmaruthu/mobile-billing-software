import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// The Firebase project that sends the sign-in SMS. Without this file the test build accepts 123456 and the release build lets nobody in.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

val speechCommit = "c2e03f26442ab2e4b9e14c3919a85eede2f86d84"

/** Rust target for each kind of phone. For the emulator: ./gradlew -Pemulator :app:assembleDebug */
val rustTargets = if (providers.gradleProperty("emulator").isPresent) mapOf("x86_64" to "x86_64-linux-android")
    else mapOf("arm64-v8a" to "aarch64-linux-android", "armeabi-v7a" to "thumbv7neon-linux-androideabi")

android {
    namespace = "com.vaaikanakku.app"
    compileSdk = 36
    ndkVersion = "28.2.13676358"
    defaultConfig {
        applicationId = "com.vaaikanakku.grocery"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "0.5"
        buildConfigField("String", "SPEECH_VERSION", "\"${speechCommit.take(8)}\"")
        ndk { abiFilters += rustTargets.keys }
    }
    // Public on purpose: only signs test builds, so that a new one installs over the old and keeps the shop's data.
    signingConfigs.getByName("debug").storeFile = file("debug.keystore")
    buildTypes {
        debug { applicationIdSuffix = ".test" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets["main"].kotlin.srcDir("src/main/kotlin")
    sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("speech-assets"))
    sourceSets["main"].jniLibs.srcDir(layout.buildDirectory.dir("speech-libs${if ("x86_64" in rustTargets) "-emulator" else ""}"))
    testOptions { unitTests {
        isIncludeAndroidResources = true
        all { it.maxHeapSize = "2g"
            it.setForkEvery(1) // view models keep the first test's Application for the life of the process
            it.maxParallelForks = 3
            providers.environmentVariable("ROBOLECTRIC_REPO").orNull?.let { u -> it.systemProperty("robolectric.dependency.repo.url", u) } }
    } }
    packaging { resources.excludes += "META-INF/{AL2.0,LGPL2.1}" }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

/** The Tamil model is 38 MB, so it is fetched at a fixed version and checked, not kept in git. */
val fetchSpeechModel by tasks.registering {
    val out = layout.buildDirectory.dir("speech-assets/speech")
    val files = mapOf(
        "ta.bin" to ("models/ta-te-kn-ml.tzf.gz" to "650a602c38c3472f0edc7aed79419fa059dc1b8887dc2e49e2333503add04853"),
        "vad.bin" to ("models/silero_vad.onnx.gz" to "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13"),
    )
    val from = "https://raw.githubusercontent.com/dkaraush/tinyasr/$speechCommit/"
    inputs.property("commit", speechCommit)
    outputs.dir(out)
    doLast {
        for ((name, source) in files) {
            val bytes = URI(from + source.first).toURL().openStream().use { it.readBytes() }
            val sum = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            check(sum == source.second) { "$name is not the expected file" }
            out.get().file(name).asFile.apply { parentFile.mkdirs() }.writeBytes(bytes)
        }
    }
}

val buildSpeechEngine = rustTargets.map { (abi, target) ->
    tasks.register<Exec>("buildSpeechEngine_$abi") {
        val crate = rootDir.resolve("native")
        val out = layout.buildDirectory.dir("speech-libs${if (abi == "x86_64") "-emulator" else ""}/$abi")
        val cc = target.replace("thumbv7neon-", "armv7a-") + "26-clang"
        val bin = androidComponents.sdkComponents.ndkDirectory.map { it.dir("toolchains/llvm/prebuilt/${if (System.getProperty("os.name").startsWith("Mac")) "darwin" else "linux"}-x86_64/bin").asFile }
        inputs.files(crate.resolve("Cargo.toml"), crate.resolve("Cargo.lock"), crate.resolve("src/lib.rs"))
        outputs.dir(out)
        workingDir = crate
        commandLine("cargo", "build", "--release", "--locked", "--target", target)
        val key = target.replace('-', '_')
        doFirst {
            environment("CARGO_TARGET_${key.uppercase()}_LINKER", bin.get().resolve(cc).path)
            environment("CC_$key", bin.get().resolve(cc).path)
            environment("AR_$key", bin.get().resolve("llvm-ar").path)
            environment("CARGO_TARGET_${key.uppercase()}_RUSTFLAGS", "-Clink-arg=-Wl,-z,max-page-size=16384")
        }
        doLast { crate.resolve("target/$target/release/libvaaispeech.so").copyTo(out.get().file("libvaaispeech.so").asFile, overwrite = true) }
    }
}
androidComponents.onVariants { v ->
    val cap = v.name.replaceFirstChar { it.uppercase() }
    tasks.configureEach {
        if (name in listOf("merge${cap}Assets", "generate${cap}LintReportModel", "lintVitalAnalyze$cap", "generate${cap}LintVitalReportModel", "lintAnalyze$cap")) dependsOn(fetchSpeechModel)
        if (name == "merge${cap}JniLibFolders") dependsOn(buildSpeechEngine)
    }
}

dependencies {
    implementation(project(":core"))
    val compose = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(compose)
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.room:room-ktx:2.8.3")
    ksp("androidx.room:room-compiler:2.8.3")
    implementation("androidx.camera:camera-camera2:1.5.1")
    implementation("androidx.camera:camera-lifecycle:1.5.1")
    implementation("androidx.camera:camera-view:1.5.1")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    implementation("com.google.firebase:firebase-auth:24.0.1")
    implementation("com.google.zxing:core:3.5.3")

    testImplementation(kotlin("test-junit"))
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation(compose)
    testImplementation("androidx.test:core:1.7.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.3.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
