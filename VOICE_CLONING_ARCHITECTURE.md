# Multilingual voice cloning architecture

## Decision

Evaluate **ZONOS3-Mini** as the primary on-device voice-cloning runtime instead of PocketTTS or ZipVoice.

Reasons:
- It lists Mandarin Chinese and Italian among its 43 supported languages.
- It performs zero-shot cloning from a short reference audio sample.
- Its weights are published under Apache-2.0.
- The native GGML runtime supports CPU and Vulkan backends and uses GGUF files.
- The model authors report on-device/browser performance on phones. This is a feasibility signal, not proof that it will run well on every Android device.

Official references:
- Model card and supported languages: https://huggingface.co/Zyphra/ZONOS3-Mini
- Native GGML runtime and model file requirements: https://github.com/Zyphra/ZONOS3-Mini/tree/main/servers/ggml
- Model announcement and on-device performance discussion: https://www.zyphra.com/our-work/zonos3-mini

## Android integration plan

1. Keep the reference recording in app-private storage. The current recorder writes mono 16 kHz PCM WAV and limits each take to 30 seconds.
2. Build the upstream GGML runtime for Android arm64-v8a with Vulkan enabled, using the Android NDK. Confirm all required kernels and operators are supported before enabling the GPU path.
3. Package the native runtime as an Android library/JNI bridge or a loopback-only native service. Do not expose an unauthenticated listener to the LAN.
4. Download the minimum compatible GGUF bundle into app-private storage with pinned SHA-256 checksums and resumable downloads.
5. Keep separate Mandarin-Chinese and Italian reference samples. Extract and cache one speaker embedding per language; use the Chinese embedding for Chinese synthesis and the Italian embedding for Italian synthesis. Do not merge the two recordings, even when they are from the same speaker.
6. Play generated PCM locally. Keep Android system TTS as a fallback if the model is not installed or native inference fails.
7. Test memory use, thermal behavior, latency, and audio quality on the actual ROG Phone 7 before calling the feature production-ready.

## Current implementation status

- [x] Private 16 kHz WAV voice recording.
- [x] Separate Chinese and Italian audio-import choices; each language has its own imported file, metadata, and prepared 16 kHz reference WAV. Each can be prepared independently. Audio is 1 second to 5 minutes, max 100 MB, and copied into app-private storage.
- [x] Explicit consent confirmation before recording.
- [x] Local sample status and delete control.
- [x] Basic WAV-header validation after app restart.
- [ ] ZONOS3-Mini GGML Android arm64/Vulkan build.
- [ ] Model bundle downloader and checksum verification.
- [ ] Add automatic speech-activity / quality scoring to find the cleanest spoken segment instead of relying on the user's manual start time.
- [ ] Build and integrate the Android arm64-v8a GGML/JNI speaker-encoder runtime; the downloaded GGUF is not yet executable by the current Kotlin app.
- [ ] Load the verified GGUF and extract/save the raw 192-float MECT-B2 speaker embedding locally.
- [ ] Speaker embedding extraction and persistence (two independent embedding files: Chinese and Italian).
- [ ] Chinese and Italian cloned speech playback.
- [ ] On-device performance and quality validation.

## Important limitation

Recording a voice sample is not itself voice cloning. The current app build can record a short reference WAV or import separate Chinese and Italian audio files, each up to five minutes and 100 MB. Each language's imported file and prepared reference WAV are stored independently in app-private storage. The MECT-B2 speaker encoder expects 16 kHz audio and accepts at most 60 seconds. Chinese and Italian reference recordings are deliberately kept separate so later synthesis can use the corresponding language-specific voice embedding. The app can now decode supported audio through Android MediaCodec, downmix and resample it to 16 kHz mono WAV, and let the user choose a start time for a segment up to 60 seconds. The 45.4 MB speaker-encoder GGUF can now be downloaded and SHA-256 verified locally. It is only a model file at this stage: Android arm64-v8a GGML/JNI runtime integration is still required before the app can execute it and extract/save the raw 192-float embedding. Automatic speech-activity selection and cloned speech synthesis are also still pending. The current app still uses Android system TTS until the native ZONOS3-Mini runtime has been integrated and tested.
