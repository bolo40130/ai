import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val zonos3Source = providers.gradleProperty("zonos3Source").orNull
val textnormAndroidLib = providers.gradleProperty("textnormAndroidLib").orNull

val sherpaOnnxAar = layout.buildDirectory.file("third_party/sherpa-onnx-2.0.3.aar")
val downloadSherpaOnnxAar by tasks.registering {
    val output = sherpaOnnxAar.get().asFile
    outputs.file(output)
    doLast {
        val expectedSha256 = "4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50"
        fun sha256(file: File): String =
            MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { byte -> "%02x".format(byte) }

        if (output.isFile && output.length() > 0L) {
            if (sha256(output) == expectedSha256) return@doLast
            output.delete()
        }
        output.parentFile.mkdirs()
        val temporary = File(output.parentFile, output.name + ".part")
        val connection = URL(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar"
        ).openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.setRequestProperty("User-Agent", "PersonalAIAssistant-Gradle")
        try {
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { sink -> input.copyTo(sink) }
            }
            val digest = sha256(temporary)
            check(digest == expectedSha256) {
                "sherpa-onnx AAR SHA-256 mismatch: $digest"
            }
            Files.move(
                temporary.toPath(),
                output.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } finally {
            connection.disconnect()
            temporary.delete()
        }
    }
}

android {
    namespace = "com.personalassistant.ai"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.personalassistant.ai"
        minSdk = 26
        targetSdk = 35
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 11
        versionName = "0.10.0"

        if (zonos3Source != null) {
            ndk {
                abiFilters += "arm64-v8a"
            }
            externalNativeBuild {
                cmake {
                    arguments += "-DZONOS3_GGML_DIR=$zonos3Source"
                    if (textnormAndroidLib != null) {
                        arguments += "-DTEXTNORM_ANDROID_LIB=$textnormAndroidLib"
                    }
                    targets += "personal_ai_voice"
                    cppFlags += "-std=c++17"
                }
            }
        }
    }

    if (zonos3Source != null) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }

    signingConfigs {
        create("release") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            storeFile = keystorePath?.takeIf { it.isNotBlank() }?.let { file(it) }
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
        }
    }

    buildTypes {
        getByName("release") {
            // Keep shrinking disabled until explicit R8 keep rules and device
            // acceptance are complete; release is still optimized by the toolchain.
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.0")
    implementation("net.java.dev.jna:jna:5.17.0@aar")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation(files(sherpaOnnxAar))
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}

tasks.named("preBuild").configure {
    dependsOn(downloadSherpaOnnxAar)
}
