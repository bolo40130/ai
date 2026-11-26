# Personal AI — Chinese / Italian Android Assistant

An Android-first personal assistant for Chinese and Italian conversation, practical Italian learning, local conversation memory, speech input/output, and user-authorized voice cloning.

**Target device:** ASUS ROG Phone 7 · Snapdragon 8 Gen 2 · ARM64

## Current implementation

### Local language model
- Runtime: Google LiteRT-LM Android 0.18.0.
- Default model: `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm` (approximately 614 MB).
- The model is downloaded separately into app-specific storage; it is not bundled in the APK.
- SHA-256 is checked before the model is used.
- GPU is attempted first, with CPU fallback.
- Text inference is local after the model and required assets are downloaded.

The 0.6B model is a compact compatibility baseline. It may make mistakes and is not equivalent to a large cloud model.

### Chinese / Italian learning mode
- Optional learning-mode switch; ordinary chat remains available.
- Seven topics: restaurant work, daily life, shopping and ordering, public services/residence procedures, transport/driving, grammar correction, and vocabulary review.
- The selected topic and mode are stored locally.
- Learning instructions prioritize natural everyday Italian, gentle correction, concise Chinese explanations, and one role-play exercise at a time.
- The tutoring policy is covered by JVM unit tests.
- This is prompt-guided tutoring, not a fine-tuned teaching model. A structured spaced-repetition vocabulary notebook is not yet implemented.

### Conversation and long-term memory
- Conversation messages and explicit user-approved facts are stored in an app-private JSON file.
- The store is bounded (up to 500 messages and 100 explicit facts).
- Keyword-based context selection supplies relevant history and facts to the local model.
- Supported explicit remember/forget commands are available in Chinese, English, and Italian.
- Memory is local and app-private, but the JSON file is **not encrypted**.
- Android backup is disabled. Clearing app data removes the local memory and voice profiles.

### Speech input and playback
- Speech input uses Android's SpeechRecognizer service.
- The app selects Italian or Chinese recognition language; it does not yet provide reliable automatic Chinese–Italian code-switch recognition.
- On-device recognition is used when Android reports it is available. Otherwise the system recognizer is asked to prefer offline operation; the provider may still use network services.
- Text replies can be read with Android system TTS.
- Optional sentence-segment streaming playback is available. The exact latency and playback quality depend on the phone and installed TTS voice.

### Voice reference profiles and cloning runtime
- Three independent profiles: Chinese (`zh`), Italian (`it`), and mixed Chinese–Italian (`mix`).
- Audio can be recorded or imported through Android's document picker. Imported audio is limited to 5 minutes and 100 MB.
- Local MediaCodec decoding, mono conversion, resampling, voice-activity analysis, and quality scoring prepare a reference segment.
- The reference sent to the speaker encoder is capped at **60 seconds** and converted to 16 kHz mono PCM WAV. The five-minute source is never sent whole to the encoder.
- TEN VAD is downloaded as a pinned ARM64 native library on first use and checked against its expected Git blob hash. If unavailable, the app falls back to energy-based activity detection.
- ZONOS3-Mini speaker-encoder JNI and TTS native build targets are included. The native-enabled debug APK builds in CI.
- Native generation, native library loading, voice similarity, Chinese/Italian pronunciation, and thermal/memory behavior still require physical-device verification. Do not assume that a successful compile proves cloning works on the phone.
- Voice cloning is only for the user's own voice or a voice for which explicit permission has been obtained.

### Streaming and cancellation
- Text responses are streamed into the UI.
- Optional sentence-aware TTS playback segments Italian abbreviations and decimal numbers to reduce unnatural splits.
- The Stop control immediately stops UI/audio playback and suppresses late chunks. LiteRT-LM's current async callback path does not expose a verified hard cancellation handle, so underlying decoding may continue until the callback completes.

## Privacy and network behavior
- Model inference, local memory, and reference-audio preprocessing are designed to run on-device after required assets have been downloaded.
- Initial model, TTS assets, and the optional TEN VAD native library require network access.
- Speech recognition privacy/offline behavior depends on the Android recognition provider.
- Voice samples and embeddings are kept in app-private storage and are not intended to be uploaded.
- Memory and local voice files are not encrypted at rest by this implementation.

## Build and validation
- GitHub Actions runs JVM unit tests and builds a debug APK.
- The native workflow also builds the ARM64 JNI/TTS-enabled debug APK against a pinned upstream ZONOS3 source revision.
- CI success validates compilation and included JVM tests only. It does not validate installation, audio hardware, native runtime behavior, model quality, offline operation, or performance on the ROG Phone 7.
- Debug artifacts are for testing and are not signed production releases.
- A release build still requires a controlled signing key and a physical-device acceptance pass.

## Main documentation
- [Streaming, memory and latency](STREAMING_MEMORY_STAGE17.md)
- [Voice cloning architecture](VOICE_CLONING_ARCHITECTURE.md)
- [TEN VAD integration](STAGE21_TEN_VAD.md)
- [Audio reference preparation](STAGE20_AUDIO_REFERENCE.md)
- [Italian learning mode](ITALIAN_LEARNING_MODE_STAGE26.md)
