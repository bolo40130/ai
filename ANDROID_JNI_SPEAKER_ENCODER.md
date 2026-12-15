# Stage 12 — JNI speaker-encoder integration

## What is implemented

- Android JNI shared-library source calling the real upstream ZONOS3 MECT-B2 implementation.
- Native loader for the pinned `spk-encoder.gguf`.
- Strict WAV input validation: RIFF/WAVE, PCM16, mono, either 16 kHz or 44.1 kHz, at least 25 ms and no more than 60 seconds. The 44.1 kHz path lets the pinned MECT-B2 model apply its embedded resampling kernel.
- Native inference via upstream `spk_load` and `spk_embed`, CPU backend initially.
- Output validation: exactly 192 finite float32 values.
- Kotlin integration for each independent `zh`, `it`, and `mix` prepared WAV.
- Each embedding is persisted privately as a 768-byte little-endian float32 file, with separate profile filenames.
- Optional native-enabled APK build: the normal app build remains usable without the native library; the dedicated CI build supplies the pinned upstream source path.

## Build

The workflow checks out ZONOS3-Mini at `a50e14117d99181ba7f28047b451ba03ba1a09a9`, including its pinned GGML and Rust submodules, then runs:

```sh
gradle assembleDebug -Pzonos3Source="$PWD/upstream/servers/ggml"
```

The Gradle property enables CMake and packages `libpersonal_ai_voice.so` for `arm64-v8a`.

## Safety and limits

- The JNI path is CPU-only at this stage. Vulkan/GPU acceleration is not enabled.
- This implements speaker embedding extraction only, not text-to-speech synthesis.
- A saved embedding does not prove a distinct delivery style; the three profiles remain separately stored so their audible differences can be evaluated later.
- No claim of successful phone execution is made until the generated APK is installed and tested on the ROG Phone 7.
- The native-enabled APK is produced only if the dedicated GitHub Actions build succeeds.
