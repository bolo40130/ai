#include <jni.h>
#include <android/log.h>

#include "zonos3.h"
#include "zac.h"

#include <mutex>
#include <string>

#define TTS_LOG_TAG "PersonalAITTS"
#define TTS_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TTS_LOG_TAG, __VA_ARGS__)
#define TTS_LOGI(...) __android_log_print(ANDROID_LOG_INFO, TTS_LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_tts_mutex;
zonos3_model g_backbone;
zac_model g_decoder;
bool g_backbone_loaded = false;
bool g_decoder_loaded = false;

std::string java_string(JNIEnv *env, jstring value) {
    if (!value) return {};
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

void unload_locked() {
    if (g_decoder_loaded) {
        zac_free(g_decoder);
        g_decoder_loaded = false;
    }
    if (g_backbone_loaded) {
        zonos3_model_free(g_backbone);
        g_backbone_loaded = false;
    }
}
} // namespace

// Loads the actual pinned ZONOS3 GGUF backbone and keep2 waveform decoder.
// Call from a background thread: model loading is disk- and memory-intensive.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeLoadTtsRuntime(
    JNIEnv *env, jclass, jstring backbone_path, jstring decoder_path) {
    const std::string backbone = java_string(env, backbone_path);
    const std::string decoder = java_string(env, decoder_path);
    if (backbone.empty() || decoder.empty()) return JNI_FALSE;

    std::lock_guard<std::mutex> lock(g_tts_mutex);
    unload_locked();

    if (!zonos3_model_load(g_backbone, backbone.c_str(), false)) {
        TTS_LOGE("Failed to load ZONOS3 backbone: %s", backbone.c_str());
        return JNI_FALSE;
    }
    g_backbone_loaded = true;

    if (!zac_load(g_decoder, decoder.c_str(), false)) {
        TTS_LOGE("Failed to load ZONOS3 keep2 decoder: %s", decoder.c_str());
        unload_locked();
        return JNI_FALSE;
    }
    g_decoder_loaded = true;
    TTS_LOGI("ZONOS3 backbone and keep2 decoder loaded on CPU");
    return JNI_TRUE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeUnloadTtsRuntime(
    JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_tts_mutex);
    unload_locked();
}
