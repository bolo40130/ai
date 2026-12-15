#include <jni.h>
#include <android/log.h>

#include "zonos3.h"
#include "zac.h"
#include "server/textnorm.h"

#include <algorithm>
#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <exception>
#include <mutex>
#include <new>
#include <string>
#include <type_traits>
#include <vector>

#define TTS_LOG_TAG "PersonalAITTS"
#define TTS_LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TTS_LOG_TAG, __VA_ARGS__)
#define TTS_LOGI(...) __android_log_print(ANDROID_LOG_INFO, TTS_LOG_TAG, __VA_ARGS__)

namespace {
std::mutex g_tts_mutex;
constexpr size_t kCancelledGenerationSlots = 64;
struct CancelledGenerationRegistry {
    std::array<std::atomic<jlong>, kCancelledGenerationSlots> ids;
    std::atomic<uint64_t> next{0};

    CancelledGenerationRegistry() {
        for (auto &id : ids) id.store(-1, std::memory_order_relaxed);
    }

    void mark(jlong generation_id) {
        for (const auto &id : ids) {
            if (id.load(std::memory_order_acquire) == generation_id) return;
        }
        const size_t slot = static_cast<size_t>(
            next.fetch_add(1, std::memory_order_relaxed) % ids.size());
        ids[slot].store(generation_id, std::memory_order_release);
    }

    bool contains(jlong generation_id) const {
        for (const auto &id : ids) {
            if (id.load(std::memory_order_acquire) == generation_id) return true;
        }
        return false;
    }
};
CancelledGenerationRegistry g_cancelled_generations;

// Best-effort zeroization for temporary speaker-conditioned buffers. These
// vectors can contain biometric-derived embeddings, codec tokens or generated
// voice samples; clear them on every return path, including JNI failures.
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

constexpr size_t kMaxTtsInputUtf8Bytes = 4096;
// Runtime-configurable only for the explicit Voice Center A/B diagnostic.
// Normal synthesis always returns to CFG 1.5 with the upstream default seed (0).
constexpr float kDefaultSpeakerCfgScale = 1.5f;
constexpr float kBaselineSpeakerCfgScale = 1.0f;
constexpr uint32_t kDefaultSamplingSeed = 0u;

// Reaching the hard frame budget without an EOS marker means the utterance was
// cut off by the mobile safety cap, not naturally completed.
constexpr bool tts_generation_was_truncated(int generated_frames, int max_frames, int eos_frame) noexcept {
    return generated_frames >= max_frames && eos_frame < 0;
}
static_assert(tts_generation_was_truncated(180, 180, -1));
static_assert(!tts_generation_was_truncated(90, 180, -1));
static_assert(!tts_generation_was_truncated(180, 180, 179));

float g_speaker_cfg_scale = kDefaultSpeakerCfgScale;
uint32_t g_sampling_seed = kDefaultSamplingSeed;

zonos3_model g_backbone;
zac_model g_decoder;
bool g_backbone_loaded = false;
bool g_decoder_loaded = false;
std::string g_tts_load_error;
zs::TextNormalizer g_text_normalizer;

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

std::string java_string(JNIEnv *env, jstring value) {
    ScopedUtfChars chars(env, value);
    return chars.get() ? std::string(chars.get()) : std::string();
}

void throw_java_oom(JNIEnv *env, const char *message) {
    jclass error_class = env->FindClass("java/lang/OutOfMemoryError");
    if (error_class) {
        env->ThrowNew(error_class, message);
        env->DeleteLocalRef(error_class);
    }
}

void set_tts_load_error(const char *prefix, const char *detail = nullptr) noexcept {
    // The error string is read under g_tts_mutex by nativeGetTtsLoadError().
    // Keep every writer under the same lock, including pre-lock validation and
    // exception handlers that run after the loading lock has unwound.
    try {
        std::lock_guard<std::mutex> lock(g_tts_mutex);
        if (detail) g_tts_load_error = std::string(prefix) + detail;
        else g_tts_load_error = prefix;
    } catch (...) {
        // Never allow diagnostic allocation failure to escape across JNI.
    }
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
    // A/B settings are process-global. Reset them whenever the runtime is
    // unloaded or reloaded so an interrupted diagnostic cannot leak its
    // temporary seed/configuration into the next normal synthesis session.
    g_speaker_cfg_scale = kDefaultSpeakerCfgScale;
    g_sampling_seed = kDefaultSamplingSeed;
}

// Loading can throw after one runtime has already been initialized. Roll back
// every component whose successful load was recorded before reporting failure.
void rollback_failed_tts_load() noexcept {
    try {
        std::lock_guard<std::mutex> lock(g_tts_mutex);
        unload_locked();
    } catch (...) {
        // Never allow cleanup diagnostics to escape across the JNI boundary.
    }
}
} // namespace

// Loads the actual pinned ZONOS3 GGUF backbone and keep2 waveform decoder.
// Call from a background thread: model loading is disk- and memory-intensive.
extern "C" JNIEXPORT jboolean JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeLoadTtsRuntime(
    JNIEnv *env, jclass, jstring backbone_path, jstring decoder_path) {
    try {
    const std::string backbone = java_string(env, backbone_path);
    const std::string decoder = java_string(env, decoder_path);
    if (backbone.empty() || decoder.empty()) {
        set_tts_load_error("TTS model path is empty");
        return JNI_FALSE;
    }

    std::lock_guard<std::mutex> lock(g_tts_mutex);
    g_tts_load_error.clear();
    unload_locked();

    if (!zonos3_model_load(g_backbone, backbone.c_str(), false)) {
        g_tts_load_error = "Failed to load ZONOS3 backbone model (GGUF)";
        TTS_LOGE("%s: %s", g_tts_load_error.c_str(), backbone.c_str());
        return JNI_FALSE;
    }
    g_backbone_loaded = true;

    if (!zac_load(g_decoder, decoder.c_str(), false)) {
        g_tts_load_error = "Failed to load ZONOS3 keep2 decoder";
        TTS_LOGE("%s: %s", g_tts_load_error.c_str(), decoder.c_str());
        unload_locked();
        return JNI_FALSE;
    }
    g_decoder_loaded = true;
    g_tts_load_error.clear();
    TTS_LOGI("ZONOS3 backbone and keep2 decoder loaded on CPU");
    return JNI_TRUE;
    } catch (const std::bad_alloc &) {
        rollback_failed_tts_load();
        set_tts_load_error("Not enough native memory to load the ZONOS3 runtime");
        TTS_LOGE("Not enough native memory to load the ZONOS3 runtime");
        throw_java_oom(env, "Not enough native memory to load the ZONOS3 runtime");
        return JNI_FALSE;
    } catch (const std::exception &error) {
        rollback_failed_tts_load();
        set_tts_load_error("TTS runtime exception: ", error.what());
        TTS_LOGE("TTS runtime exception: %s", error.what());
        return JNI_FALSE;
    } catch (...) {
        rollback_failed_tts_load();
        set_tts_load_error("TTS runtime failed with an unknown native exception");
        TTS_LOGE("TTS runtime failed with an unknown native exception");
        return JNI_FALSE;
    }
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeGetTtsLoadError(
    JNIEnv *env, jclass) {
    std::lock_guard<std::mutex> lock(g_tts_mutex);
    return env->NewStringUTF(g_tts_load_error.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeUnloadTtsRuntime(
    JNIEnv *, jclass) {
    std::lock_guard<std::mutex> lock(g_tts_mutex);
    unload_locked();
}


// Lock-free cancellation signal; the active generation polls it at frame boundaries.
extern "C" JNIEXPORT void JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeCancelSpeechGeneration(
    JNIEnv *, jclass, jlong generation_id) {
    // Deliberately lock-free: generation holds g_tts_mutex while running inference.
    // Keep exact IDs so an old Activity cannot cancel a newer Activity's speech token.
    g_cancelled_generations.mark(generation_id);
}

/** Configure the serialized Voice Center A/B probe; production resets to CFG 1.5 / seed 0. */
extern "C" JNIEXPORT jboolean JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeSetTtsGenerationConfig(
    JNIEnv *, jclass, jfloat cfg_scale, jint seed) {
    if (!std::isfinite(cfg_scale) ||
        (std::fabs(cfg_scale - kBaselineSpeakerCfgScale) > 0.0001f &&
         std::fabs(cfg_scale - kDefaultSpeakerCfgScale) > 0.0001f) ||
        seed < 0) {
        return JNI_FALSE;
    }
    std::lock_guard<std::mutex> lock(g_tts_mutex);
    g_speaker_cfg_scale = cfg_scale;
    g_sampling_seed = static_cast<uint32_t>(seed);
    TTS_LOGI("TTS diagnostic config set: speaker CFG %.2f, seed %u",
             g_speaker_cfg_scale, g_sampling_seed);
    return JNI_TRUE;
}

/**
 * Generate one utterance from text and a 192-d MECT-B2 speaker embedding.
 * Returns mono float32 PCM at 44.1 kHz. Call from a worker thread.
 */
extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_personalassistant_ai_NativeVoiceEngine_nativeGenerateSpeech(
    JNIEnv *env, jclass, jstring text_value, jfloatArray embedding_value,
    jstring language_value, jlong generation_id) {
    try {
    const std::string text = java_string(env, text_value);
    const std::string language = java_string(env, language_value);
    if (text.empty() || text.size() > kMaxTtsInputUtf8Bytes ||
        (language != "cmn" && language != "it" && language != "mixed") ||
        !embedding_value || env->GetArrayLength(embedding_value) != 192) {
        TTS_LOGE("TTS requires 1..%zu UTF-8 bytes and a 192-value speaker embedding",
                 kMaxTtsInputUtf8Bytes);
        return nullptr;
    }

    std::vector<float> embedding(192);
    ScopedVectorWipe<float> wipe_embedding(embedding);
    env->GetFloatArrayRegion(embedding_value, 0, 192, embedding.data());
    if (env->ExceptionCheck()) return nullptr;
    for (float value : embedding) {
        if (!std::isfinite(value)) {
            TTS_LOGE("Speaker embedding contains non-finite values");
            return nullptr;
        }
    }

    std::lock_guard<std::mutex> lock(g_tts_mutex);
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Discarding speech generation cancelled before native inference");
        return nullptr;
    }
    if (!g_backbone_loaded || !g_decoder_loaded) {
        TTS_LOGE("TTS runtime is not loaded");
        return nullptr;
    }

    // The upstream ZONOS3 language selector is a text-normalization grammar, not a language token.
    // "mixed" deliberately keeps both scripts intact and only collapses line breaks.
    const std::string normalized_text = g_text_normalizer.normalize(text, language);
    zonos3_prompt_options options;
    options.speaker_embedding = embedding.data();
    zonos3_prompt prompt;
    std::string prompt_error;
    if (!zonos3_build_prompt(g_backbone, normalized_text, options, prompt, &prompt_error)) {
        TTS_LOGE("Could not build the TTS prompt");
        return nullptr;
    }
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Speech generation cancelled while preparing the prompt");
        return nullptr;
    }

    // Keep each request bounded for mobile memory and latency. 180 frames = 12 seconds.
    const int available = static_cast<int>(g_backbone.hp.n_ctx_train) - prompt.n_rows;
    const int max_frames = std::min(180, available);
    if (max_frames < 1) {
        TTS_LOGE("TTS prompt exceeds the model context");
        return nullptr;
    }

    zonos3_sampling sampling;
    sampling.seed = g_sampling_seed;
    const float speaker_cfg_scale = g_speaker_cfg_scale;
    std::vector<int32_t> generated;
    ScopedVectorWipe<int32_t> wipe_generated(generated);
    int eos_frame = -1;
    TTS_LOGI("Using speaker CFG scale %.2f and sampling seed %u for embedding-conditioned clone output",
             speaker_cfg_scale, sampling.seed);
    const int generated_frames = zonos3_generate(
        g_backbone, prompt, max_frames, sampling, speaker_cfg_scale,
        generated, eos_frame, true, nullptr,
        [generation_id](int, const int32_t *, int) {
            // ZONOS3 calls this after every generated audio frame. Returning false
            // stops the decode loop without waiting for the whole utterance.
            return !g_cancelled_generations.contains(generation_id);
        }
    );
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Speech generation cancelled at a frame boundary; dropping partial audio");
        return nullptr;
    }
    if (generated_frames <= 0) {
        TTS_LOGE("ZONOS3 text-to-audio generation failed or returned no frames");
        return nullptr;
    }
    if (tts_generation_was_truncated(generated_frames, max_frames, eos_frame)) {
        TTS_LOGE("ZONOS3 reached the %d-frame safety limit without an end-of-audio marker; refusing truncated speech",
                 max_frames);
        return nullptr;
    }

    const int n_codebooks = static_cast<int>(g_backbone.hp.n_codebooks);
    std::vector<int32_t> codes = zonos3_prefill_codes(g_backbone, prompt);
    ScopedVectorWipe<int32_t> wipe_codes(codes);
    codes.insert(codes.end(), generated.begin(), generated.end());
    const int total_frames = prompt.prefill_frames + generated_frames;
    // Prefill-code preparation can take time on mobile CPUs. Avoid entering the
    // non-interruptible waveform decoder if Stop arrived during that preparation.
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Speech generation cancelled before waveform decoding; dropping generated codes");
        return nullptr;
    }

    std::vector<float> audio;
    ScopedVectorWipe<float> wipe_audio(audio);
    if (!zac_decode(g_decoder, codes.data(), total_frames, n_codebooks, eos_frame, audio)) {
        TTS_LOGE("ZAC keep2 waveform decoding failed");
        return nullptr;
    }
    // Waveform decoding is not interruptible inside the upstream decoder. Check
    // immediately afterward so a Stop received during decode does not trigger
    // further PCM processing or allocate/copy a Java float array.
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Speech generation cancelled during waveform decoding; dropping decoded audio");
        return nullptr;
    }

    const size_t drop = std::min(
        audio.size(),
        static_cast<size_t>(prompt.prefill_frames) * zac_samples_per_frame(g_decoder)
    );
    audio.erase(audio.begin(), audio.begin() + drop);
    const float gain = zac_output_gain(g_decoder, -1.0);
    for (float & sample : audio) sample *= gain;
    zonos3_soft_limit(audio.data(), audio.size());

    if (audio.empty() || audio.size() > 44100u * 15u) {
        TTS_LOGE("Decoded audio length is outside the supported 15-second bound");
        return nullptr;
    }
    for (float & sample : audio) {
        if (!std::isfinite(sample)) {
            TTS_LOGE("Decoded PCM contains a non-finite sample; rejecting the utterance");
            return nullptr;
        }
        sample = std::max(-1.0f, std::min(1.0f, sample));
    }

    // Catch a Stop arriving during PCM post-processing before crossing JNI.
    if (g_cancelled_generations.contains(generation_id)) {
        TTS_LOGI("Speech generation cancelled before PCM transfer; dropping output");
        return nullptr;
    }

    jfloatArray result = env->NewFloatArray(static_cast<jsize>(audio.size()));
    if (!result) return nullptr;
    env->SetFloatArrayRegion(result, 0, static_cast<jsize>(audio.size()), audio.data());
    TTS_LOGI("Generated %zu PCM samples (%.2f seconds)", audio.size(), audio.size() / 44100.0);
    return result;
    } catch (const std::bad_alloc &) {
        TTS_LOGE("TTS generation ran out of native memory");
        throw_java_oom(env, "Not enough native memory to generate speech");
        return nullptr;
    } catch (const std::exception &) {
        TTS_LOGE("TTS generation threw a native exception");
        return nullptr;
    } catch (...) {
        TTS_LOGE("TTS generation failed with an unknown native exception");
        return nullptr;
    }
}
