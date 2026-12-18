#include <jni.h>
#include <android/log.h>

#include "spk-encoder.h"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstring>
#include <exception>
#include <fstream>
#include <limits>
#include <mutex>
#include <new>
#include <string>
#include <type_traits>
#include <vector>

#define LOG_TAG "PersonalAIVoice"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_mutex;

// Clear temporary raw voice samples and biometric-derived embeddings on every
// exit path. This is best-effort process-memory hygiene, not a substitute for
// the encrypted-at-rest voice vault.
template <typename T>
class ScopedVectorWipe {
public:
    explicit ScopedVectorWipe(std::vector<T> &values) : values_(values) {}
    ~ScopedVectorWipe() {
        static_assert(std::is_trivially_copyable<T>::value,
                      "ScopedVectorWipe is only for trivially copyable buffers");
        // Re-establish live trivial elements across the full allocation before
        // wiping. Writing through data() beyond size() would address storage that
        // is reserved but no longer contains live vector elements after erase().
        if (values_.size() < values_.capacity()) values_.resize(values_.capacity());
        volatile unsigned char *data =
            reinterpret_cast<volatile unsigned char *>(values_.data());
        const size_t bytes = values_.size() * sizeof(T);
        for (size_t i = 0; i < bytes; ++i) data[i] = 0;
    }
    ScopedVectorWipe(const ScopedVectorWipe &) = delete;
    ScopedVectorWipe &operator=(const ScopedVectorWipe &) = delete;

private:
    std::vector<T> &values_;
};

constexpr uint32_t kMaxReferencePcmBytes = 44100u * 2u * 60u;
spk_model g_model;
bool g_loaded = false;
std::string g_model_path;

void reset_speaker_model_locked() {
    // spk_free() is null-safe and also releases partially initialized backend
    // state. This matters when upstream spk_load() exits via an exception.
    spk_free(g_model);
    g_loaded = false;
    g_model_path.clear();
}

class ScopedUtfChars {
public:
    ScopedUtfChars(JNIEnv *env, jstring value)
        : env_(env), value_(value),
          chars_(value ? env->GetStringUTFChars(value, nullptr) : nullptr) {}
    ~ScopedUtfChars() {
        if (chars_) env_->ReleaseStringUTFChars(value_, chars_);
    }
    const char *get() const { return chars_; }
    ScopedUtfChars(const ScopedUtfChars &) = delete;
    ScopedUtfChars &operator=(const ScopedUtfChars &) = delete;

private:
    JNIEnv *env_;
    jstring value_;
    const char *chars_;
};

std::string to_string(JNIEnv *env, jstring value) {
    ScopedUtfChars chars(env, value);
    return chars.get() ? std::string(chars.get()) : std::string();
}

uint16_t u16(const unsigned char *p) {
    return static_cast<uint16_t>(p[0] | (static_cast<uint16_t>(p[1]) << 8));
}
uint32_t u32(const unsigned char *p) {
    return static_cast<uint32_t>(p[0]) |
           (static_cast<uint32_t>(p[1]) << 8) |
           (static_cast<uint32_t>(p[2]) << 16) |
           (static_cast<uint32_t>(p[3]) << 24);
}

void throw_java_oom(JNIEnv *env, const char *message) {
    jclass error_class = env->FindClass("java/lang/OutOfMemoryError");
    if (error_class) {
        env->ThrowNew(error_class, message);
        env->DeleteLocalRef(error_class);
    }
}

bool read_pcm16_mono_speaker_wav(const std::string &path, std::vector<float> &audio, uint32_t &sample_rate_out) {
    std::ifstream file(path, std::ios::binary);
    if (!file) return false;
    unsigned char header[12];
    if (!file.read(reinterpret_cast<char *>(header), sizeof(header))) return false;
    if (std::memcmp(header, "RIFF", 4) != 0 || std::memcmp(header + 8, "WAVE", 4) != 0) return false;

    bool have_fmt = false, have_data = false;
    uint16_t format = 0, channels = 0, bits = 0;
    uint32_t sample_rate = 0;
    std::vector<unsigned char> pcm;
    ScopedVectorWipe<unsigned char> wipe_pcm(pcm);
    while (file && !(have_fmt && have_data)) {
        unsigned char chunk[8];
        if (!file.read(reinterpret_cast<char *>(chunk), sizeof(chunk))) break;
        const uint32_t size = u32(chunk + 4);
        if (size > 64u * 1024u * 1024u) return false;
        if (std::memcmp(chunk, "fmt ", 4) == 0) {
            if (size < 16 || size > 64) return false;
            std::vector<unsigned char> fmt(size);
            if (!file.read(reinterpret_cast<char *>(fmt.data()), size)) return false;
            format = u16(fmt.data());
            channels = u16(fmt.data() + 2);
            sample_rate = u32(fmt.data() + 4);
            bits = u16(fmt.data() + 14);
            have_fmt = true;
        } else if (std::memcmp(chunk, "data", 4) == 0) {
            if (size > kMaxReferencePcmBytes) return false;
            pcm.resize(size);
            if (!file.read(reinterpret_cast<char *>(pcm.data()), size)) return false;
            have_data = true;
        } else {
            file.seekg(size, std::ios::cur);
        }
        if (size & 1u) file.seekg(1, std::ios::cur);
    }
    const bool supported_rate = sample_rate == 16000 || sample_rate == 44100;
    const uint64_t minimum_pcm_bytes = ((static_cast<uint64_t>(sample_rate) + 39u) / 40u) * 2u;
    const uint64_t maximum_pcm_bytes = static_cast<uint64_t>(sample_rate) * 2u * 60u;
    if (!have_fmt || !have_data || format != 1 || channels != 1 ||
        !supported_rate || bits != 16 || pcm.size() < minimum_pcm_bytes ||
        pcm.size() > maximum_pcm_bytes || pcm.size() % 2 != 0) return false;
    sample_rate_out = sample_rate;

    audio.resize(pcm.size() / 2);
    for (size_t i = 0; i < audio.size(); ++i) {
        const int16_t sample = static_cast<int16_t>(u16(pcm.data() + i * 2));
        audio[i] = static_cast<float>(sample) / 32768.0f;
    }
    return true;
}
} // namespace

extern "C" JNIEXPORT jboolean JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeLoadSpeakerEncoder(
    JNIEnv *env, jclass, jstring model_path) {
    try {
    const std::string path = to_string(env, model_path);
    if (path.empty()) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(g_mutex);
    if (g_loaded && g_model_path == path) return JNI_TRUE;
    if (g_loaded) reset_speaker_model_locked();
    if (!spk_load(g_model, path.c_str(), false)) {
        reset_speaker_model_locked();
        LOGE("Failed to load MECT-B2 speaker encoder: %s", path.c_str());
        return JNI_FALSE;
    }
    g_model_path = path;
    g_loaded = true;
    LOGI("MECT-B2 speaker encoder loaded (CPU)");
    return JNI_TRUE;
    } catch (const std::bad_alloc &) {
        {
            std::lock_guard<std::mutex> lock(g_mutex);
            reset_speaker_model_locked();
        }
        LOGE("Speaker encoder load ran out of native memory");
        throw_java_oom(env, "Not enough native memory to load the speaker encoder");
        return JNI_FALSE;
    } catch (const std::exception &error) {
        {
            std::lock_guard<std::mutex> lock(g_mutex);
            reset_speaker_model_locked();
        }
        LOGE("Speaker encoder load threw an exception: %s", error.what());
        return JNI_FALSE;
    } catch (...) {
        {
            std::lock_guard<std::mutex> lock(g_mutex);
            reset_speaker_model_locked();
        }
        LOGE("Speaker encoder load failed with an unknown native exception");
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeUnloadSpeakerEncoder(
    JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_mutex);
    const bool was_loaded = g_loaded;
    reset_speaker_model_locked();
    if (was_loaded) LOGI("MECT-B2 speaker encoder unloaded");
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeExtractSpeakerEmbedding(
    JNIEnv *env, jclass, jstring wav_path) {
    try {
    const std::string path = to_string(env, wav_path);
    if (path.empty()) return nullptr;
    std::vector<float> audio;
    ScopedVectorWipe<float> wipe_audio(audio);
    uint32_t sample_rate = 0;
    if (!read_pcm16_mono_speaker_wav(path, audio, sample_rate)) {
        LOGE("Speaker reference audio is not a valid mono PCM16 16/44.1 kHz WAV");
        return nullptr;
    }

    std::lock_guard<std::mutex> lock(g_mutex);
    if (!g_loaded) {
        LOGE("Speaker encoder is not loaded");
        return nullptr;
    }
    std::vector<float> embedding;
    ScopedVectorWipe<float> wipe_embedding(embedding);
    if (!spk_embed(g_model, audio.data(), static_cast<int64_t>(audio.size()),
                   static_cast<int>(sample_rate), embedding) || embedding.size() != 192) {
        LOGE("MECT-B2 embedding extraction failed");
        return nullptr;
    }
    for (float value : embedding) {
        if (!std::isfinite(value)) {
            LOGE("Embedding contains non-finite values");
            return nullptr;
        }
    }
    jfloatArray result = env->NewFloatArray(192);
    if (!result) return nullptr;
    env->SetFloatArrayRegion(result, 0, 192, embedding.data());
    return result;
    } catch (const std::bad_alloc &) {
        LOGE("Speaker embedding extraction ran out of native memory");
        throw_java_oom(env, "Not enough native memory to extract the speaker embedding");
        return nullptr;
    } catch (const std::exception &) {
        LOGE("Speaker embedding extraction threw a native exception");
        return nullptr;
    } catch (...) {
        LOGE("Speaker embedding extraction failed with an unknown native exception");
        return nullptr;
    }
}
