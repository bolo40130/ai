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
        val maxAarBytes = 128L * 1024L * 1024L
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
        }

        if (output.isFile && output.length() in 1L..maxAarBytes) {
            if (sha256(output) == expectedSha256) return@doLast
        }
        output.delete()
        output.parentFile.mkdirs()
        val temporary = File(output.parentFile, output.name + ".part")
        val connection = URL(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar"
        ).openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 120_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "PersonalAIAssistant-Gradle")
        try {
            connection.connect()
            check(connection.responseCode == HttpURLConnection.HTTP_OK) {
                "Unexpected HTTP response while downloading sherpa-onnx AAR: ${connection.responseCode}"
            }
            val announcedLength = connection.contentLengthLong
            check(announcedLength <= maxAarBytes) {
                "sherpa-onnx AAR exceeds the 128 MB download limit"
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var downloadedBytes = 0L
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { sink ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        downloadedBytes += count
                        check(downloadedBytes <= maxAarBytes) {
                            "sherpa-onnx AAR exceeds the 128 MB download limit"
                        }
                        digest.update(buffer, 0, count)
                        sink.write(buffer, 0, count)
                    }
                }
            }
            check(downloadedBytes > 0L && (announcedLength <= 0L || downloadedBytes == announcedLength)) {
                "sherpa-onnx AAR download was incomplete"
            }
            val actualSha = digest.digest().joinToString("") { byte -> "%02x".format(byte) }
            check(actualSha == expectedSha256) {
                "sherpa-onnx AAR SHA-256 mismatch: $actualSha"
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
            // acceptance are complete; do not enable shrinking before validation.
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
