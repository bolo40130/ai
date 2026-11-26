# Personal AI Voice Assistant

Android-first private assistant focused on Chinese and Italian conversation, language learning, local speech, persistent conversation context, and user-authorized voice cloning.

## Implemented in the current development branch

### Local language model
- Runtime: Google LiteRT-LM Android 0.18.0
- Model: `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm`
- Approximate model size: 614 MB
- SHA-256 is verified before loading
- GPU is attempted first; CPU is the fallback
- Model is stored outside the APK in app-specific storage
- Text inference runs locally after the model has been downloaded

The first model is a compatibility baseline, not the final high-capability model.

### Conversation memory
- Recent conversation history is stored in app-private SharedPreferences.
- The latest 24 messages are restored when the app is reopened.
- Recent context is supplied to the local model when a conversation is created.
- A clear-memory control deletes the saved history and resets the active model conversation.
- Android backup is disabled for the app.

### Voice sample preparation
- The app can record a user-authorized reference sample using the phone microphone or import an existing audio file from Android's system file picker (1 second to 5 minutes, up to 100 MB).
- Recorded samples are saved as mono 16 kHz PCM WAV in app-private storage; recordings are capped at 30 seconds. Imported files are copied into app-private storage in their original format.
- The sample is not uploaded or included in GitHub commits. The user can delete it from the app.
- This is preparation only: zero-shot cloned speech synthesis is not yet connected in this build. ZONOS3-Mini accepts up to 60 seconds of reference audio, so the imported five-minute source still needs a local decode/segment-preparation step before cloning.

## Speech
- Speech input requests microphone permission at runtime.
- Android on-device speech recognition is used when the device exposes that service.
- Otherwise the app requests the system speech recognizer with offline recognition preferred; the system provider may still use network services.
- Replies can be read aloud with Android system TTS in Chinese or Italian. The recorded reference sample is not yet used for synthesis; custom multilingual voice cloning remains a later integration step.

The multilingual on-device cloning runtime under evaluation is ZONOS3-Mini (Mandarin Chinese + Italian, GGUF/GGML with CPU/Vulkan backends). Android arm64/Vulkan integration is not yet complete; see [VOICE_CLONING_ARCHITECTURE.md](VOICE_CLONING_ARCHITECTURE.md) for the implementation plan and verified limits.

## Target device

- ASUS ROG Phone 7
- Snapdragon 8 Gen 2
- Android

## Privacy and voice consent

- Chat inference is local after the model is installed.
- The initial model download requires an internet connection.
- System speech recognition behavior depends on the selected Android recognition provider.
- Conversation memory is stored locally in app-private storage.
- Never commit API keys, voice samples, or personal credentials.
- Voice cloning must only use voices with explicit permission.

## Build

GitHub Actions builds a debug APK on pushes and pull requests. The APK is not considered ready for device testing until the workflow completes successfully and uploads the artifact.
