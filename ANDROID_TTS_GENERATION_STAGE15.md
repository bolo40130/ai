# Stage 15 — Native ZONOS3 text-to-speech and playback

## Goal

Turn the downloaded ZONOS3 GGUF assets and one of the user's three private 192-dimensional MECT-B2 speaker embeddings into audible speech on Android.

## Implemented in this branch

- Added NativeVoiceEngine.nativeGenerateSpeech(text, speakerEmbedding) and its JNI implementation.
- Uses the pinned upstream C++ APIs rather than a mock or server:
  - zonos3_build_prompt builds the text + speaker-conditioned prompt.
  - zonos3_generate performs autoregressive audio-code generation.
  - zonos3_prefill_codes adds the silence-prefill rows required by the model's stream layout.
  - zac_decode decodes the sheared audio-code stream to mono float PCM.
  - zac_output_gain and zonos3_soft_limit apply the upstream output-level handling.
- Returns mono float32 PCM at 44.1 kHz through JNI.
- Caps each mobile utterance at 180 generated frames (12 seconds) and rejects prompts that cannot fit the model context.
- The Android app selects zh, it, or mix embedding profiles from the text content and plays native PCM through AudioTrack.
- Android system TTS remains the fallback when the native runtime or matching embedding is unavailable.
- Bumped app version to 0.9.0 and updated the native Android CI workflow to build and upload the TTS-enabled APK.

## Profile selection

- Chinese-only text → zh
- Italian-only text → it
- Text containing both Chinese characters and Latin letters → mix

The mixed profile must be prepared from a real, natural Chinese–Italian mixed recording. The profile selection heuristic is intentionally simple and can be refined later with an explicit user selector.

## Current limits

- This is single-utterance, whole-audio generation, not streaming.
- Output is mono 44.1 kHz PCM, converted to PCM16 for Android playback.
- A request is limited to 180 generated frames (12 seconds) to constrain mobile memory and latency.
- The current native path is CPU-first. Vulkan acceleration is not enabled.
- CI compilation does not prove that the 1.04 GiB model pair fits in memory or performs acceptably on the ROG Phone 7.
- The app must have the native-enabled APK installed, both TTS models loaded, and the matching 192-float profile embedding extracted before cloned playback can run.
- This stage does not create a downloadable APK attachment in the conversation; the CI artifact is published by GitHub Actions after the workflow succeeds.

## Verification gates

1. Ordinary Android APK build.
2. Native-enabled arm64 APK build and artifact upload.
3. Installation and model loading on the actual ROG Phone 7.
4. Speaker embedding extraction for zh, it, and mix.
5. Successful Chinese, Italian, and code-switched audio generation and playback.
6. Memory, thermal, latency, and audio-quality checks.

Do not treat a successful CI build as physical-device validation.