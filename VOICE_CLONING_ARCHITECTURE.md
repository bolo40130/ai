# Multilingual voice cloning architecture

## Runtime decision

The project integrates **ZONOS3-Mini** as the native multilingual voice-generation path. The Android implementation targets Mandarin Chinese and Italian, with local speaker conditioning. The current Android native path is CPU-first; Vulkan is not enabled.

Upstream references:
- Model card: https://huggingface.co/Zyphra/ZONOS3-Mini
- Native GGML runtime: https://github.com/Zyphra/ZONOS3-Mini/tree/main/servers/ggml

## Current Android implementation

- The user-facing source profiles are Mandarin Chinese (`zh`) and Italian (`it`). Mixed-language replies select the matching profile at text-segment boundaries; the legacy `mix` profile value remains accepted for backup/schema compatibility and is not a third profile the user needs to record or import.
- Voice-clone samples are imported through Android's system document picker. There is no in-app recording control for voice-clone profiles. The separate microphone capture used for offline speech recognition remains available.
- Each imported file is limited to 5 minutes and 100 MB. The source remains in app-private storage.
- Source audio, prepared reference audio and speaker embeddings are encrypted at rest with AES-256-GCM using a non-exportable Android Keystore key. Profile and asset kind are authenticated as additional data. Temporary plaintext files exist only during local preparation/extraction and are cleaned up afterward; this is app-level protection, not protection against a compromised or rooted device.
- MediaCodec decodes supported input; preprocessing converts it to mono 16 kHz PCM and selects a high-quality speech window.
- The final reference passed to the speaker encoder is strictly capped at **60 seconds**.
- TEN VAD is used when its pinned ARM64 library can be downloaded and loaded; energy-based activity detection is the fallback. Neither method guarantees removal of music, TV, or other speakers.
- JNI integration calls the speaker encoder APIs and stores a 192-value speaker embedding for each language profile.
- JNI lifecycle integration for the ZONOS3 backbone and decoder is present. **Foreground chat + ZONOS3 dual residency is the preferred mode**: loading TTS preserves chat and evicts Whisper first when three-runtime headroom is insufficient; if chat + TTS still fail the safe load preflight, TTS loading is deferred without unloading chat. Loading chat preserves TTS while the post-load memory/thermal guard remains safe; under real pressure, the non-active runtime may be released. Speaker-encoder extraction remains an exclusive preparation operation and releases chat, TTS and Whisper before loading the encoder. Whisper retains its separate 60-second foreground idle-eviction window. Speech is generated as bounded text segments and then played; this is segmented synthesis/playback, not token-level streaming audio.
- The native-enabled ARM64 Debug workflow is manual-dispatch only. As of 2026-11-28, no successful native APK build or ROG Phone 7 acceptance test is claimed. The standard Debug APK does not contain the ZONOS3 JNI library.
- **Clone-only output policy (user decision, 2026-12-15):** ordinary Android/system TTS is not a reading fallback. All user-facing speech playback must use the matching cloned speaker profile. If the profile or native runtime is unavailable, show a clear unavailable/error state and do not silently substitute a default voice.

## Not yet verified on target hardware

A successful native build would not prove the library can be loaded or that generation works correctly on the phone. The following still require ROG Phone 7 acceptance:

- Native library loading and JNI ABI compatibility at runtime.
- Speaker embedding extraction and persistence for both language profiles.
- Chinese, Italian and intra-sentence code-switch speech quality.
- End-to-end TTS latency, peak memory, thermal behavior, battery use and long-session stability.
- Behavior after interruption, app backgrounding, process death and model download failure.
- Coexistence and safe unloading of chat, Whisper and ZONOS3 runtimes under real device memory pressure.

## Privacy and consent

Voice samples are sensitive personal data. Only use the user's own voice or a voice for which explicit permission has been obtained. Audio processing is designed to remain local; imported source samples and derived assets are stored in app-private storage and encrypted at rest. Do not commit recordings, embeddings, credentials or personal model files to the repository.

## Important distinctions

- An imported sample or extracted embedding is not proof of a working clone.
- The speaker encoder produces speaker features; it does not itself synthesize speech.
- Two language profiles are the intended user workflow; the retained legacy `mix` schema value is for compatibility.
- TEN VAD detects speech activity; it is not ASR, speaker separation, language identification or denoising.
- The five-minute import limit and sixty-second encoder-reference limit are separate constraints. The latter must never be exceeded.


## Clone-only product behavior

- Do not expose ordinary AI/system TTS as an alternate reading voice or fallback.
- Do not add a voice selector that switches between ordinary and cloned output. The user's configured cloned speaker is the sole speech identity.
- Chinese and Italian text must route to the corresponding cloned profile; mixed-language content may switch only between the user's own language-specific cloned profiles at segment boundaries.
- Chat auto-speak and explicit read-aloud actions must share the same clone-only generation/playback path.
- Missing/corrupt profile, unavailable model, unsupported language or generation failure must stop playback and show a useful error; never substitute Android's default voice.
- This scope does not remove Android system APIs used for unrelated accessibility or offline ASR microphone capture.
