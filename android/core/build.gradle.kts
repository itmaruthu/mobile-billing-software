import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins { kotlin("jvm") }

kotlin { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

dependencies { testImplementation(kotlin("test-junit")) }

tasks.test {
    // The engine built for this computer: cargo build --release in native/
    systemProperty("java.library.path", rootDir.resolve("native/target/release"))
    inputs.property("speech", providers.environmentVariable("SPEECH_TEST_DIR").orElse(""))
    testLogging.showStandardStreams = true
}
