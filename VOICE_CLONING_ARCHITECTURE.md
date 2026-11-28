# Multilingual voice cloning architecture

## Runtime decision

The project integrates **ZONOS3-Mini** as the native multilingual voice-generation path under development. Its upstream model supports Mandarin Chinese and Italian and provides zero-shot voice conditioning. The Android integration is CPU-first; Vulkan is not enabled in the current Android path.

Upstream references:
- Model card: https://huggingface.co/Zyphra/ZONOS3-Mini
- Native GGML runtime: https://github.com/Zyphra/ZONOS3-Mini/tree/main/servers/ggml

## Current Android implementation

- Three independent reference profiles: Mandarin Chinese (`zh`), Italian (`it`), and mixed Chinese–Italian (`mix`).
- Each profile has independent source audio, prepared WAV, embedding and metadata.
- User may import an audio file up to 5 minutes / 100 MB. The source remains in app-private storage.
- MediaCodec decodes supported input; preprocessing converts it to mono 16 kHz PCM and selects a high-quality speech window.
- The final reference passed to the speaker encoder is strictly capped at **60 seconds**.
- TEN VAD is used when its pinned ARM64 library can be downloaded and loaded; energy-based activity detection is the fallback. Neither method guarantees removal of music, TV, or other speakers.
- JNI integration calls the upstream speaker encoder APIs and stores a 192-value speaker embedding per profile.
- JNI lifecycle integration for the ZONOS3 backbone and keep2 decoder is present.
- Native generation/playback code and a native-enabled ARM64 debug APK build in CI. The current TTS generation path is CPU-first and has a bounded utterance length.
- Android system TTS remains the fallback path.

## Not yet verified on target hardware

A successful native build does not prove the library can be loaded or that generation works correctly on the phone. The following still require ROG Phone 7 acceptance:

- Native library loading and JNA/C ABI compatibility at runtime.
- Speaker embedding extraction and persistence for all three profiles.
- Whether the three profiles reproduce meaningful differences in pronunciation, cadence or delivery.
- Chinese, Italian and intra-sentence code-switch speech quality.
- End-to-end TTS latency, peak memory, thermal behavior, battery use and long-session stability.
- Behavior after interruption, app backgrounding, process death and model download failure.

## Privacy and consent

Voice samples are personal biometric-like data. Only use the user's own voice or a voice with explicit permission. Source recordings, prepared references and speaker embeddings are encrypted at rest with AES-256-GCM using a non-exportable Android Keystore key; profile and asset-kind metadata are authenticated as additional data. Temporary plaintext may exist during local decoding, preparation or inference and is removed by the relevant cleanup paths. This app-level protection is not a guarantee against a compromised or rooted device. Do not commit recordings, embeddings, credentials or personal model files to the repository.

## Important distinctions

- A recorded/imported sample is not proof of a working clone.
- The speaker encoder produces speaker features; it does not itself synthesize speech.
- Three profile embeddings may capture speaker identity without reliably preserving three different speaking styles.
- TEN VAD detects speech activity; it is not ASR, speaker separation, language identification or denoising.
- The five-minute import limit and sixty-second encoder-reference limit are separate constraints. The latter must never be exceeded.
