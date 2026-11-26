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
5. Keep three independently selectable reference profiles: Mandarin Chinese (`zh`), Italian (`it`), and natural Chinese–Italian code-switching (`mix`). The mixed sample should be a continuous, natural recording with real language switches, not two files concatenated together. Preserve separate prepared WAVs and evaluate separate profile embeddings. Note that a speaker encoder may capture speaker identity more strongly than delivery style; do not assume three embeddings will automatically reproduce three distinct speaking states without listening tests.
6. Play generated PCM locally. Keep Android system TTS as a fallback if the model is not installed or native inference fails.
7. Test memory use, thermal behavior, latency, and audio quality on the actual ROG Phone 7 before calling the feature production-ready.

## Current implementation status

- [x] Private 16 kHz WAV voice recording.
- [x] Three independent audio-import choices: Chinese, Italian, and Chinese–Italian mixed speech. Each profile has its own imported file, metadata, and prepared 16 kHz reference WAV. Each can be prepared independently. Audio is 1 second to 5 minutes, max 100 MB, and copied into app-private storage.
- [x] Explicit consent confirmation before recording.
- [x] Local sample status and delete control.
- [x] Basic WAV-header validation after app restart.
- [x] ZONOS3-Mini GGML Android arm64 CPU build for the backbone and speaker/audio dependencies; Vulkan remains a separate optimization and is not enabled.
- [x] Model bundle downloader and checksum verification (two minimum TTS GGUF assets; Stage 14).
- [ ] Add automatic speech-activity / quality scoring to find the cleanest spoken segment instead of relying on the user's manual start time.
- [x] Implement Android arm64-v8a JNI bridge source and Kotlin integration against the real upstream `spk_load` / `spk_embed` MECT-B2 APIs (CPU-first; native-enabled APK CI passed).
- [x] Build the native-enabled arm64 debug APK in GitHub Actions; install and runtime verification on the ROG Phone 7 remain pending.
- [x] Implement extraction and private persistence of the 192-float MECT-B2 embedding for all three profiles; physical-device verification remains pending.
- [ ] Verify speaker embedding extraction and persistence on-device for all three profiles; test whether the encoder preserves meaningful delivery differences.
- [x] Add JNI lifecycle entry points to load/unload the real ZONOS3 backbone and keep2 decoder (model loading compiles in CI; no synthesis method or playback yet).\n- [ ] Chinese, Italian, and mixed Chinese–Italian cloned speech playback, including natural intra-sentence language switching.
- [ ] On-device performance and quality validation.

## Important limitation

Recording a voice sample is not itself voice cloning. The current app build can record a short reference WAV or import three independent profiles—Chinese, Italian, and mixed Chinese–Italian speech—each up to five minutes and 100 MB. Each profile's imported file and prepared reference WAV are stored independently in app-private storage. The MECT-B2 speaker encoder expects 16 kHz audio and accepts at most 60 seconds. Chinese, Italian, and mixed-language reference recordings are deliberately kept separate so later synthesis can select the corresponding profile. A separate reference profile is not yet proof of a distinct speaking-style embedding; this must be verified after the encoder is integrated. The app can now decode supported audio through Android MediaCodec, downmix and resample it to 16 kHz mono WAV, and let the user choose a start time for a segment up to 60 seconds. The 45.4 MB speaker-encoder GGUF can now be downloaded and SHA-256 verified locally. It is only a model file at this stage: Android arm64-v8a GGML/JNI runtime integration is now present and the native-enabled APK builds in CI; physical-device execution is still required before claiming extraction works on the phone. Automatic speech-activity selection and cloned speech synthesis are also still pending. Native ZONOS3 text-to-speech generation and AudioTrack playback are now implemented in the Stage 15 branch. They are not yet build-verified or physically tested on the ROG Phone 7; Android system TTS remains the fallback when a profile or native runtime is unavailable.
