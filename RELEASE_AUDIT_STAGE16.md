# Stage 16 — Release hardening and project audit

> Historical Stage 16 snapshot. Later stages changed voice generation, cancellation, ASR, memory and resource scheduling. Use the current README and later stage notes for present-day behavior; this file records what was true at Stage 16.

## Changes in this stage

- Move ZONOS3 model downloads to Android's app-specific external-files destination API instead of constructing a raw `file://` destination URI.
- Keep the TTS model store and DownloadManager destination in the same `voice_models` directory.
- Check available storage before downloading missing TTS assets, reserving an additional 200 MiB safety margin.
- Correct stale UI messages that still claimed native speaker-encoder inference was not integrated.
- Use the proper Chinese / Italian / Chinese–Italian mixed profile label throughout reference preparation.
- Fall back to Android system TTS if native generation or AudioTrack playback throws an error.
- Bump the app to version 0.9.1 / versionCode 10.

## Build evidence

Stage 15 commit `b8447a6a467175ece57afb5697afd27faad1fd17` passed:
- Standard Android debug APK build.
- Native-enabled Android arm64 JNI + TTS APK build.
- ZONOS3 Android arm64 C++ and Rust feasibility probe.

The native artifact was downloaded and inspected. It contains:
- `lib/arm64-v8a/libpersonal_ai_voice.so`
- `lib/arm64-v8a/libggml.so`
- `lib/arm64-v8a/libggml-base.so`
- `lib/arm64-v8a/libggml-cpu.so`

This proves the expected native libraries are packaged in the CI artifact. It does not prove model loading, inference, audio quality, or stability on a physical phone.

## Final acceptance gates still requiring a physical ROG Phone 7

1. Install the native-enabled APK, not the standard APK.
2. Download the approximately 45 MB MECT-B2 speaker encoder and verify its checksum.
3. Import and prepare separate Chinese, Italian, and naturally code-switched recordings; extract all three 192-dimensional embeddings.
4. Download the approximately 1.04 GiB backbone + keep2 decoder bundle; verify both SHA-256 checksums.
5. Load both models without an out-of-memory crash.
6. Generate and play a short Chinese utterance, a short Italian utterance, and a Chinese–Italian mixed utterance.
7. Compare the three voices against the source recordings and verify that each profile has the intended speaking style.
8. Measure first-load time, first-audio latency, real-time factor, peak memory, storage, heat, battery use, and recovery after app backgrounding / restart.
9. Test low-storage handling, interrupted downloads, invalid model files, missing profile embeddings, system-TTS fallback, and offline / unavailable speech recognition.

## Project-wide audit — known limitations

### Voice generation
- Whole-utterance CPU generation, not streaming; each request is capped at about 12 seconds.
- At Stage 16 there was no cancel / interrupt control during native generation or playback. Later integration added `Conversation.cancelProcess()` and stale-output suppression; prompt native resource release still requires ROG Phone 7 stress testing.
- No Vulkan acceleration; speed and memory footprint on the target phone are unknown.
- Mixed-profile selection is heuristic: text containing both CJK characters and Latin letters selects `mix`; an explicit user override would be more reliable.
- Three separate embeddings are stored, but distinct audible styles must be validated by listening tests.

### Speech recognition
- Android on-device recognition is preferred when available. If unavailable, the app can invoke the system recognizer; whether it is offline depends on the installed Android speech service and language packs.
- Recognition currently chooses Chinese or Italian from the app mode; it does not robustly auto-detect code-switching in a single utterance.

### Chat and memory
- The local chat model is a small 0.6B-class model; response quality, instruction following, and multilingual fluency may be limited.
- Memory is a bounded recent-message window (up to 24 messages, with a 3,000-character model context), not a semantic long-term memory database.
- The model and native TTS are separate runtimes with separate downloads and memory requirements.

### Packaging and release
- Native voice generation is packaged only in the dedicated arm64 native-enabled APK. The ordinary debug APK is not the correct build for cloned speech.
- The CI artifacts are debug builds, not a signed production release.
- Dependency and model license notices still need a final legal review before public distribution.
- No physical-device test, performance benchmark, or subjective voice-quality sign-off has been completed.

## Release decision

This is a **native-enabled release candidate**, not yet a verified final release. The software build and artifact contents are verified in CI; physical-device acceptance remains the release blocker. Do not merge the draft pull request or describe voice cloning as working on the phone until those tests pass.
