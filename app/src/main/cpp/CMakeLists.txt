cmake_minimum_required(VERSION 3.22.1)
project(personal_ai_voice LANGUAGES C CXX)

if(NOT DEFINED ZONOS3_GGML_DIR OR NOT EXISTS "${ZONOS3_GGML_DIR}/CMakeLists.txt")
    message(FATAL_ERROR "Pass -DZONOS3_GGML_DIR=<pinned ZONOS3-Mini>/servers/ggml")
endif()

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

# Android devices must not depend on a separately packaged OpenMP runtime.
# The previous APK linked libggml-base.so/libggml-cpu.so against libomp.so,
# but did not ship libomp.so; System.loadLibrary("personal_ai_voice") therefore
# failed even though the JNI library itself was present. Keep the CPU backend
# deterministic and self-contained by disabling OpenMP for this ARM64 build.
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(GGML_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)

# Build the exact upstream runtime as a subdirectory. The app links to its real
# speaker-encoder implementation; no mock encoder or placeholder inference is used.
add_subdirectory("${ZONOS3_GGML_DIR}" zonos3-upstream)

add_library(personal_ai_voice SHARED native_voice_jni.cpp native_tts_jni.cpp)
target_include_directories(personal_ai_voice PRIVATE "${ZONOS3_GGML_DIR}/src")
target_link_libraries(personal_ai_voice PRIVATE zonos3 zonos3-audio android log)

# The upstream server's exact text normalizer is reused without linking its HTTP server.
# Rust is cross-compiled by the native Android workflow; do not invoke the host cargo build.
if(ANDROID)
    if(NOT DEFINED TEXTNORM_ANDROID_LIB OR NOT EXISTS "${TEXTNORM_ANDROID_LIB}")
        message(FATAL_ERROR "Pass -DTEXTNORM_ANDROID_LIB=<aarch64-linux-android>/libzyphra_textnorm.a")
    endif()
    if(NOT TARGET zyphra-textnorm)
        message(FATAL_ERROR "Pinned ZONOS3 source did not define zyphra-textnorm")
    endif()
    set_target_properties(zyphra-textnorm PROPERTIES IMPORTED_LOCATION "${TEXTNORM_ANDROID_LIB}")
    # The pinned upstream target has a host-Cargo build dependency. The Android
    # workflow removes that one dependency after checkout and supplies the ARM64
    # static library through IMPORTED_LOCATION.
    target_sources(personal_ai_voice PRIVATE "${ZONOS3_GGML_DIR}/src/server/textnorm.cpp")
    target_include_directories(personal_ai_voice PRIVATE "${ZONOS3_GGML_DIR}/src/server")
    target_link_libraries(personal_ai_voice PRIVATE zyphra-textnorm)
endif()
