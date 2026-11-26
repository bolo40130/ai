# Stage 11 — Android arm64 feasibility probe

## Scope and honesty

This stage adds a reproducible CI probe, not a JNI implementation and not a claim that the app has voice cloning. It tests the two native prerequisites independently:

1. the ZONOS3 C++ model and speaker-encoder targets compile with the Android NDK for `arm64-v8a`;
2. the Rust text-normalization static library compiles for Android's `aarch64-linux-android` target.

The existing Android app continues to use Android system TTS until a later stage integrates and tests a real runtime.

## Pinned upstream inputs

The probe pins ZONOS3-Mini to commit `a50e14117d99181ba7f28047b451ba03ba1a09a9` (2026-11-17) and initializes only the required submodules from that commit:

- `servers/ggml/ggml`: `a05c9922613c6a2230dbb1d0de679519ecafb4f0`
- `third_party/zyphra-textnorm`: `170c571e75034c9a9f3bece9885c36d8dae77df2`

The optional FuseAlign submodule is not needed for this build probe.

## Verified build facts

- The GGML runtime CMake project sets `CMAKE_CXX_STANDARD 17`. C++23 is required only by the optional desktop shell, not by the core runtime.
- The GGML submodule is pinned by the ZONOS3 repository. Its CMake configuration disables native host CPU tuning when cross-compiling; the probe also explicitly sets `GGML_NATIVE=OFF`.
- The speaker encoder is part of the `zonos3-audio` library and the `spk-encoder-cli` target.
- `zyphra-textnorm` uses Rust edition 2024 and requires Rust 1.88 or newer. Its crate manifest has no runtime dependencies. The current upstream CMake Cargo custom command does not pass a Rust target triple and assumes a host build, so this probe cross-compiles the crate directly rather than pretending the upstream full server build is already Android-ready.
- The upstream CMake project also defines a host-oriented HTTP server and CLI. This probe intentionally builds the C++ inference and speaker-encoder targets, not the HTTP server target.

## CI probe

The workflow uses Android NDK 27.2.12479018, API 26, Android ABI `arm64-v8a`, and a stable Rust toolchain with the `aarch64-linux-android` target. It compiles:

- C++ targets: `zonos3` and `spk-encoder-cli`
- Rust target: `zyphra-textnorm` static library

A green workflow proves these prerequisites compile. It does **not** yet prove that the full server links on Android, that JNI is integrated, that GGUF inference works, or that the ROG Phone 7 can generate audio within its memory and thermal limits.

## Next gate after a green probe

1. Add a small Android shared-library target that links the verified C++ libraries and Rust text-normalizer library.
2. Resolve the upstream Cargo target-directory/target-triple integration cleanly, preferably with a small maintained CMake patch rather than hidden environment assumptions.
3. Expose and test a minimal JNI call for loading the speaker encoder and extracting exactly 192 finite float values from a valid prepared WAV.
4. Only then add full backbone + `zac-keep2.gguf` synthesis and AudioTrack streaming.
5. Measure RAM, storage, first-audio latency, real-time factor, thermals and quality on the actual ROG Phone 7.

## Current status

- [x] Upstream source and submodule revisions pinned for the probe.
- [x] Android NDK/Rust cross-build workflow added.
- [ ] CI C++ Android arm64 probe passes.
- [ ] Rust Android target probe passes.
- [ ] JNI shared library and on-device embedding extraction.
- [ ] Full local cloned-speech generation.
