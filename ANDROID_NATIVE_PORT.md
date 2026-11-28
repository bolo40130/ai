# Stage 10 — Android native ZONOS3 porting gate

## Current truth
The Android app currently prepares private voice references and can download a speaker-encoder GGUF, but it does not execute ZONOS3 inference. Playback remains Android system TTS. Do not describe the current APK as having working voice cloning.

## Upstream facts checked 2026-11-26
The upstream ZONOS3-Mini GGML implementation is a C++/ggml CPU/CUDA/Metal/Vulkan runtime. Its documented CMake build also builds the `zyphra-textnorm` Rust submodule with Cargo. Upstream documents desktop builds, not an Android NDK/JNI recipe; Android arm64 is therefore a porting task, not a guaranteed supported target.

Embedding-based cloning uses a MECT-B2 speaker encoder and a 192-dimensional embedding. The `spk-encoder.gguf` file alone is not a complete speech-synthesis runtime: a compatible backbone GGUF and `zac-keep2.gguf` decoder are also required. Upstream documents the complete GGUF folder at approximately 9.3 GB. Before adding an in-app download flow, measure the minimum compatible bundle and quantization rather than assuming the 45 MB encoder is sufficient.

References:
- https://github.com/Zyphra/ZONOS3-Mini
- https://github.com/Zyphra/ZONOS3-Mini/tree/main/servers/ggml
- https://github.com/Zyphra/ZONOS3-Mini/blob/main/servers/ggml/README.md

## Implementation sequence
1. Pin the upstream commit and submodule revisions; record runtime, submodule and model licenses separately.
2. Audit CMake targets, C++ standard, Rust/Cargo dependencies, text normalization, GGML operators and filesystem assumptions.
3. Build a reproducible `arm64-v8a` CPU-only shared library with a pinned Android NDK. Add Vulkan only after CPU correctness and required operator coverage are established.
4. Resolve cross-compilation of the Rust text normalizer. Do not silently change tokenization semantics.
5. Add a narrow JNI API: initialize(modelDirectory), createSpeakerEmbedding(referenceWav), synthesize(text, profile, embedding, outputCallback), cancel(), release().
6. Persist each profile's 192 finite float values privately with encoder/checkpoint identity. Regenerate when the encoder changes.
7. Stream generated PCM locally through Android AudioTrack. Do not expose an unauthenticated LAN service.
8. Keep zh, it and mix independent. Use a natural continuous bilingual sample for mix; do not assume separate embeddings guarantee distinct delivery styles without listening tests.

## ROG Phone 7 acceptance tests
Measure initialization success, peak resident memory, minimum storage, time to first audio, real-time factor in Chinese and Italian, thermal throttling, cancellation, lifecycle recovery, low-storage/OOM handling and listening quality for all three profiles.

## Exit criteria
- Android arm64 CPU library builds in CI.
- JNI extracts exactly 192 finite floats from each valid reference sample.
- A compatible backbone and decoder generate cloned PCM on the physical target phone.
- System-TTS fallback is clearly labelled and never represented as cloning.
- Model sizes, checksums, licenses and device-test results are recorded.

This stage is a feasibility and integration gate. Importing audio or downloading a GGUF file is not evidence that voice cloning works.
