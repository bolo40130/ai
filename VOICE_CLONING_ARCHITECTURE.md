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
5. Use the reference sample to extract/cache a speaker embedding locally; reuse that embedding for Chinese and Italian synthesis.
6. Play generated PCM locally. Keep Android system TTS as a fallback if the model is not installed or native inference fails.
7. Test memory use, thermal behavior, latency, and audio quality on the actual ROG Phone 7 before calling the feature production-ready.

## Current implementation status

- [x] Private 16 kHz WAV voice recording.
- [x] Android system file picker for existing audio (1 second to 5 minutes, max 100 MB); imported files are copied into app-private storage.
- [x] Explicit consent confirmation before recording.
- [x] Local sample status and delete control.
- [x] Basic WAV-header validation after app restart.
- [ ] ZONOS3-Mini GGML Android arm64/Vulkan build.
- [ ] Model bundle downloader and checksum verification.
- [ ] Decode imported formats to the model's required PCM sample rate and channel layout; choose/prepare a clean reference segment of at most 60 seconds from the imported five-minute source.
- [ ] Speaker embedding extraction and persistence.
- [ ] Chinese and Italian cloned speech playback.
- [ ] On-device performance and quality validation.

## Important limitation

Recording a voice sample is not itself voice cloning. The current app build can record a short reference WAV or import an existing audio file up to five minutes and 100 MB. Imported files are validated for duration and copied to app-private storage. The model accepts at most 60 seconds of reference audio, so a later preprocessing step must decode the imported source and prepare a suitable segment. The current app still uses Android system TTS until the native ZONOS3-Mini runtime has been integrated and tested.
