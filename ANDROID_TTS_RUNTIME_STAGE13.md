# Android TTS Runtime — Stage 13

## Scope

This stage extends the working Android ARM64 JNI library from speaker-encoder-only code to the actual ZONOS3 model runtime.

Implemented:
- Link the pinned upstream `zonos3` backbone library alongside `zonos3-audio`.
- Compile a separate JNI bridge for lifecycle management of the GGUF backbone and the `keep2_plain` waveform decoder.
- Expose `nativeLoadTtsRuntime(backbonePath, decoderPath)` and `nativeUnloadTtsRuntime()` through `NativeVoiceEngine`.
- Load both models with the upstream CPU APIs: `zonos3_model_load(..., false)` and `zac_load(..., false)`.
- Release partially loaded models on decoder-load failure and unload in reverse order.
- Keep model loading off the Android UI thread; it is disk- and memory-intensive.

## Required model files

The runtime needs two separate upstream GGUF assets:
- `backbone-ptq.gguf` — ZONOS3-Mini quantized language-model backbone.
- `zac-keep2.gguf` — `keep2_plain` causal waveform decoder.

The speaker encoder `spk-encoder.gguf` remains a separate model used to create the 192-dimensional embeddings. The app must also retain the selected per-language profile embedding.

Do not download the entire upstream `gguf/*` bundle by default. Upstream documents the complete folder as approximately 9.3 GB, including optional and full-size decoder assets. The app should download only the two required TTS files plus the speaker encoder, with verified sizes/checksums before enabling synthesis.

## CI gate\n\nThe Stage 12 baseline produced a native-enabled arm64 debug APK successfully. This Stage 13 revision adds the backbone runtime to the linked native library and must pass a fresh native-enabled APK build before it is considered build-verified.\n\n## Explicit limitations

- This stage only loads and unloads the backbone and decoder. It does **not** generate speech yet.
- It does not claim that the models fit in memory or run acceptably on the ROG Phone 7.
- No model download UI or model checksum manifest is included yet.
- No audio output is connected to Android playback yet.
- Runtime validation still requires installation on a physical arm64 Android device.

## Build

The native-enabled build remains:

```bash
./gradlew :app:assembleDebug -Pzonos3Source=/path/to/ZONOS3-Mini/servers/ggml
```

The app links only the upstream `zonos3` and `zonos3-audio` libraries needed for inference and audio decoding; it does not package the CLI or server.
