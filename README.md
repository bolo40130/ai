# Personal AI — Chinese / Italian Android Assistant

An Android-first personal assistant for Chinese and Italian conversation, practical Italian learning, local conversation memory, speech input/output, and user-authorized voice cloning.

**Target device:** ASUS ROG Phone 7 · Snapdragon 8 Gen 2 · ARM64  
**Current app version:** 0.10.0 · versionCode 11  
**Android:** minSdk 26 · targetSdk 35  
**Application ID:** `com.personalassistant.ai`

> This repository currently produces installable Debug APKs for testing. It is not yet a signed production release, and physical ROG Phone 7 acceptance testing is still required.

## Current implementation

### Local language model

- Runtime: Google LiteRT-LM Android 0.18.0.
- Default model: `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm` (approximately 614 MB).
- Model weights are downloaded separately into app-specific storage; they are **not bundled in the APK**.
- SHA-256 is checked before a downloaded model is used.
- GPU is attempted first, with CPU fallback.
- Text inference runs locally after the model and required assets have been downloaded.

The 0.6B model is a compact compatibility baseline. It can make mistakes and is not equivalent to a large cloud model. Model quality, token speed, memory use, and thermal behavior must be measured on the target phone.

### Chinese / Italian learning mode

- Optional learning-mode switch; ordinary chat remains available.
- Seven topics cover restaurant work, daily life, shopping and ordering, public services/residence procedures, transport/driving, grammar correction, and vocabulary review.
- Selected topic and mode are stored locally.
- Learning instructions prioritize natural everyday Italian, gentle correction, concise Chinese explanations, and one role-play exercise at a time.
- This is prompt-guided tutoring, not a fine-tuned teaching model.
- A local vocabulary notebook supports Italian terms, Chinese meanings, optional example sentences, due-date review, deletion, and an SM-2-inspired Again / Hard / Good / Easy schedule. Vocabulary data is stored in the encrypted local memory store.

### Conversation and long-term memory

- Conversation messages and explicit user-approved facts are stored locally in an encrypted file in app-private storage.
- AES-256-GCM encryption is used, with the key held by Android Keystore. New envelope version 2 authenticates its format marker with GCM AAD.
- Existing Iteration 28 version 1 encrypted stores remain readable and upgrade on their next successful write. Legacy JSON and SharedPreferences migration removes plaintext only after the encrypted replacement is written and verified.
- Storage is bounded to 500 messages (up to 3,000 characters each) and 100 explicit facts (up to 500 characters each).
- Context selection keeps the most recent 16 messages and can add up to 6 relevant older messages and 8 relevant facts, subject to a 4,500-character context limit.
- Local keyword retrieval supports Chinese character/bigram matching, Italian accent normalization, English terms, and mixed Chinese/Italian queries. This is deterministic keyword ranking, not semantic/vector search.
- Supported explicit remember/forget commands are available in Chinese, English, and Italian.
- Disk operations run on a process-wide serial background worker. A decrypted snapshot cache exists only in process memory; no plaintext search index is written to disk.
- Authentication, key, and schema errors fail closed. Existing encrypted data is not silently replaced with an empty store.
- Android backup is disabled. Clearing app data or uninstalling removes local memory and voice profiles. The Keystore key is not exported with the encrypted memory file.

### Speech input and playback

- Speech input currently uses Android's `SpeechRecognizer` service.
- The app requests Chinese/Italian language switching on Android 14+ when the installed recognition provider supports it, but this does **not** guarantee reliable code-switch recognition or offline operation.
- On-device recognition is used when Android reports it is available. Otherwise the system recognizer is asked to prefer offline operation; the recognition provider may still use network services.
- A standalone offline Chinese/Italian ASR engine is the next P0 implementation target. The selected engine and model must pass mixed-language test clips and ROG Phone 7 performance tests before being called complete.
- Text replies can be read with Android system TTS.
- Optional sentence-segment streaming playback is available. Latency and playback quality depend on the phone and installed TTS voice.

### Voice reference profiles and cloning runtime

- Three independent profiles: Chinese (`zh`), Italian (`it`), and mixed (`mix`).
- Audio can be recorded or imported through Android's document picker. Imported audio is limited to 5 minutes and 100 MB.
- Local MediaCodec decoding, mono conversion, resampling, voice-activity analysis, and quality scoring prepare a reference segment.
- The reference sent to the speaker encoder is capped at **60 seconds** and converted to 16 kHz mono PCM WAV. The five-minute source is never sent whole to the encoder.
- TEN VAD is downloaded as a pinned ARM64 native library on first use and checked against its expected Git blob hash. If unavailable, the app falls back to energy-based activity detection.
- The native-enabled ARM64 Debug build includes ZONOS3-Mini speaker-encoder/TTS JNI and GGML runtime libraries.
- A successful native build proves that the JNI libraries were compiled and packaged; it does **not** prove that voice cloning or synthesis works on the phone. Native library loading, model assets, voice similarity, Chinese/Italian pronunciation, and thermal/memory behavior still require physical-device verification.
- Voice cloning is only for the user's own voice or a voice for which explicit permission has been obtained.
- Imported voice source audio, prepared reference audio, and speaker embeddings are encrypted at rest with AES-256-GCM using a non-exportable Android Keystore key. Profile (`zh` / `it` / `mix`) and asset kind are authenticated as additional data. Temporary plaintext exists only while decoding/preparing/extracting and is deleted in `finally` cleanup; this is app-level protection, not a guarantee against a compromised/rooted device.

### Streaming and cancellation

- Text responses are streamed into the UI.
- Optional sentence-aware TTS playback segments Italian abbreviations and decimal numbers to reduce unnatural splits.
- The Stop control immediately stops UI/audio playback and suppresses late chunks. LiteRT-LM's current async callback path does not expose a verified hard cancellation handle, so underlying decoding may continue until the callback completes.

## Privacy and network behavior

- Model inference and encrypted memory are designed to run on-device after required model/assets are downloaded.
- Initial model weights, TTS/model assets, and the optional TEN VAD native library require network access.
- Speech recognition privacy/offline behavior depends on the Android recognition provider until the standalone offline ASR engine is integrated.
- Conversation memory and voice source/prepared/embedding files are encrypted at rest using Android Keystore. Short-lived plaintext working files are created only during local audio preparation and native inference, then removed.
- No cloud memory synchronization or plaintext on-disk search index is implemented.
- Android backup is disabled. Uninstalling or clearing app data removes local memory and voice profiles.

## Build and validation

- Standard Android workflow runs JVM unit tests and builds a Debug APK.
- The native workflow builds an ARM64 JNI/TTS-enabled Debug APK against a pinned upstream ZONOS3 source revision.
- Android API 34 emulator instrumentation tests cover Android Keystore-backed memory and voice encryption, legacy migration, authentication/tampering, missing-key behavior, atomic file replacement, atomic memory commands, and recent-context retention.
- The latest UTP-based instrumentation run built both APKs but failed before executing tests: Android Gradle's UTP installer incorrectly rejected the API 34 emulator while attempting split-APK installation. No test assertion failure was reported. The workflow is being changed to install the two APKs with `adb` and invoke AndroidX's instrumentation runner directly.
- CI validates only the jobs that report success. It does not replace installation, audio hardware, native runtime, model quality, offline behavior, or performance testing on the ROG Phone 7.
- Debug artifacts are for testing and are not signed production releases. A controlled signing key is required for a production release.
- Never uninstall an existing installation merely to work around a signing mismatch before backing up any user data; uninstalling clears app-private memory and voice profiles.

## Next P0/P1 work

The target is to complete and verify all P0 and P1 items, not just produce a compiling APK. The next implementation stage adds a dedicated local bilingual ASR engine, followed by real-device voice-cloning validation, semantic memory, encrypted backup/restore, model management, latency/thermal instrumentation, and the learning-system improvements.

See:
- [Bilingual ASR v1 design](docs/superpowers/specs/2026-11-27-bilingual-asr-v1-design.md)
- [Bilingual ASR v1 implementation plan](docs/superpowers/plans/2026-11-27-bilingual-asr-v1-plan.md)

## Main documentation

- [Streaming, memory and latency](STREAMING_MEMORY_STAGE17.md)
- [Voice cloning architecture](VOICE_CLONING_ARCHITECTURE.md)
- [TEN VAD integration](STAGE21_TEN_VAD.md)
- [Audio reference preparation](STAGE20_AUDIO_REFERENCE.md)
- [Italian learning mode](ITALIAN_LEARNING_MODE_STAGE26.md)
- [Local memory v2 design](docs/superpowers/specs/2026-11-27-local-memory-v2-design.md)
- [Local memory v2 implementation plan](docs/superpowers/plans/2026-11-27-local-memory-v2-plan.md)
