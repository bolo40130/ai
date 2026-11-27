plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val zonos3Source = providers.gradleProperty("zonos3Source").orNull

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
    // JNA is used only to call the small, pinned TEN VAD native library.
    implementation("net.java.dev.jna:jna:5.17.0@aar")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
