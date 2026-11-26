# Personal AI Voice Assistant

Android-first personal assistant focused on Chinese and Italian conversation, language learning, speech input/output, and user-authorized custom voice support.

## Current milestone: local text model integration

The app now uses Google's LiteRT-LM Android Kotlin runtime and is configured to download the Qwen3-0.6B LiteRT-LM model on demand.

- Runtime: LiteRT-LM Android 0.18.0
- Model: `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm`
- Model size: approximately 614 MB
- Model file SHA-256 is verified before loading
- GPU is attempted first; CPU is the fallback
- Model is stored outside the APK in app-specific external storage
- Chat inference runs locally after the model has been downloaded

The first model is a small baseline for validating the complete Android inference path. It is not intended to be the final high-capability assistant model.

## Target device

- ASUS ROG Phone 7
- Snapdragon 8 Gen 2
- Android

## Privacy notes

- Chat inference is local after the model is installed.
- The initial model download requires an internet connection.
- Android's built-in speech recognition provider may process speech according to the provider's own behavior; this app does not claim that speech recognition is fully offline.
- Never commit API keys, voice samples, or personal credentials.
- Voice cloning must only use voices with explicit permission.

## Build

GitHub Actions builds a debug APK on pushes and pull requests.
