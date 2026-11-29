# Performance, architecture and UI review — 2026-11-28

## Scope and confidence

This is a source-level review of the current `main` head (`e0a6a4a2e8df117bb6bade0872059181708309fd`). It focused on `MainActivity.kt`, `AppWorkGate.kt`, `NativeVoiceEngine.kt`, `TtsModelStore.kt`, `VoiceSampleVault.kt`, and the ZONOS3 JNI generation bridge.

No Gradle build, static analyzer, profiler, emulator or ROG Phone 7 test was run for this review. Findings below are code-path observations and engineering risks, not measured performance results.

## Findings ranked by priority

### P1 — Resource admission is not model-residency management

**Observed**
- `AppWorkGate` admits one heavyweight operation at a time. It protects load/inference/maintenance operations from running concurrently.
- The chat model remains loaded after `LocalModelEngine.load()` until explicitly unloaded.
- The ZONOS3 backbone and decoder remain loaded after `nativeLoadTtsRuntime()` until explicit unload.
- Whisper is evicted after an idle delay, but can be loaded while the chat model remains resident.
- Loading the chat model does not first unload the native TTS runtime; loading TTS does not first unload the chat model. The gate serializes operations but does not prevent these already-loaded runtimes from coexisting.

**Risk**
- The device can accumulate chat + ASR + TTS resident memory even though only one inference operation is active. The ZONOS3 model files alone total about 1.04 GiB on disk; disk size is not a direct measure of RAM use, but the native runtime can still create substantial resident/mapped memory and working buffers.
- On a phone, the result may be memory pressure, slower model loads, LMK process termination or OOM during TTS/ASR.

**Recommended next change**
1. Add an explicit runtime-residency policy separate from `AppWorkGate`.
2. Keep the chat model warm by default for low chat latency, but allow ASR to keep its existing short idle window.
3. Before loading ZONOS3, either unload the chat runtime or require an explicit “keep both loaded” choice after measured memory headroom; do not silently assume the scheduler lease solves RAM pressure.
4. Before loading the chat model, unload ZONOS3 if the device is below a conservative memory threshold.
5. Make the policy use measured process/system memory snapshots and device testing, not hard-coded assumptions about model file sizes.
6. Ensure unload completes before releasing the exclusive lease or starting another runtime.

This is the highest-priority performance design issue, but it should be implemented with lifecycle tests because unloading a runtime during queued work would be unsafe.

### P1 — MainActivity is a large orchestration monolith

**Observed**
- `MainActivity.kt` is over 4,000 lines and currently owns view construction, chat streaming, memory orchestration, ASR capture/inference, voice import/preparation, JNI/TTS lifecycle, DownloadManager state, backup/restore, Italian learning UI, performance diagnostics and Activity teardown.
- Several worker executors and many cross-cutting state flags are coordinated directly in this Activity.

**Risk**
- State ownership and lifecycle interactions are difficult to reason about. A small UI change can accidentally affect audio, backup or model lifecycle behavior.
- The file size itself does not directly make inference slower, but it increases maintenance cost and regression risk.

**Recommended next change**
- Do not perform a large ViewModel rewrite before the first integrated APK/device smoke test.
- After the build is verified, extract in small steps: (1) model/download coordinator, (2) voice/AudioTrack coordinator, (3) ASR coordinator, then (4) memory/learning presentation. Keep the Activity as a thin UI host.
- Each extraction must preserve the existing process-wide resource gate and serialized native teardown rules. Avoid introducing extra executors or duplicate state stores.

### P1 — Main layout can crowd out the chat area on phone-sized screens

**Observed**
- The root view is a vertical `LinearLayout` with many model, voice, memory, learning and diagnostics controls inserted before the chat area.
- Only the conversation itself is placed in a `ScrollView`, and that chat view is assigned the remaining weighted height. The whole settings/control area has no parent scroll container or navigation sections.

**Risk**
- On a phone, the fixed-height controls can consume most or all of the available vertical space. The weighted chat area can become very small, while lower controls may extend beyond the visible screen. This is a layout/UX risk even if all buttons technically exist.

**Recommended next change**
- Do not simply wrap the current root in another `ScrollView`, because that would nest the conversation scroll view and can create poor gesture behavior.
- Separate the app into a compact chat screen and a scrollable “Tools / Settings” screen (or use clear top-level tabs). Keep chat, input, microphone and Stop controls always visible on the chat screen.

### P2 — Main screen has duplicated/overlapping entry points

**Observed**
- A generic “record my voice / delete voice sample” row is shown in addition to separate Chinese and Italian import/record/prepare/extract controls. The generic controls operate on the currently selected language, while the two language-specific rows make that selection less visible.
- There are two Italian progress entry points: one shows shadowing text-match statistics/errors; another shows a broader dashboard with vocabulary and grammar-correction summaries. Their functions are complementary, but their labels overlap and make navigation harder.
- Model downloads, voice setup, memory tools, learning tools and diagnostics are all placed as separate buttons on the same long screen.

**Recommended next change**
- Remove or demote the generic voice row after confirming old single-profile data migration is preserved; keep the two explicit Chinese/Italian profile sections as the primary controls.
- Merge the two progress entry points into one Italian learning dashboard with clearly named actions for shadowing errors, grammar corrections and vocabulary review.
- Group model management, voice setup, memory/backup and learning tools into compact sections or secondary screens. Keep chat and microphone/send/stop controls immediately accessible.
- Do not remove any capability; simplify navigation only.

### P2 — “Streaming voice” is segmented synthesis, not token-level streaming audio

**Observed**
- Chat text is streamed to the UI.
- Text-to-speech collects sentence/character-bounded segments, queues a small number of tasks, then calls `nativeGenerateSpeech()` for a complete segment. The JNI bridge generates and decodes the segment into a complete float PCM array before Android playback.
- Native generation is bounded to at most 180 generated frames, and the JNI bridge rejects decoded output longer than 15 seconds.

**Risk**
- The UI wording can imply that audio is streamed directly from the model token by token. In reality, it is chunked/segment-based synthesis and playback; first-audio latency depends on segment completion and CPU inference.
- Whole-segment PCM and native intermediate buffers add transient memory, although the current duration cap bounds the returned PCM array.

**Recommended next change**
- Keep the bounded segment design for the first stable release. Rename explanatory UI/status text to “分句生成并播放” or “句段式语音” rather than implying true token-level audio streaming.
- Measure first-audio latency, real-time factor, peak PSS and thermal behavior on the ROG Phone 7 before attempting lower-level streaming changes.

### P2 — Third “mix” voice profile may be unnecessary product surface

**Observed**
- The main screen exposes two source profiles: Chinese and Italian. Mixed-language output is split by language segment and selects the corresponding Chinese or Italian embedding.
- The vault/backup schema and some documentation still accept or describe a third `mix` profile.

**Recommendation**
- Treat `zh` and `it` as the only user-facing recording profiles, matching the product requirement.
- Retain the `mix` schema value for backward compatibility until backup/import data and any older profile files have been audited. Do not delete it in a cleanup-only change.
- Update labels and documentation so a user is not led to believe that a third mixed-language recording is required.

## Keep as-is for now

- Model weights are not bundled into the APK. Keeping the chat, ASR and voice weights as separately downloaded assets is the correct choice for APK size and should remain.
- The process-wide resource gate and its fail-fast path for maintenance tasks: it is not redundant; it prevents concurrent heavyweight native work.
- The short ASR idle eviction: it is a useful compromise between dictation responsiveness and retaining Whisper memory indefinitely.
- The 64 KiB streaming encryption buffers in the voice vault: they bound memory for large source recordings and are preferable to reading up to 100 MB into a single byte array.
- The separate encrypted stage summaries and rolling conversation compaction: they serve different purposes and should not be collapsed into one summary store.
- The native TTS duration/context limits: they are important safety bounds for a mobile CPU path until hardware measurements justify changes.

## Proposed order of work

1. Complete native-enabled APK build and verify the ARM64 JNI library is packaged.
2. Run the lightweight ROG Phone 7 smoke test without downloading models; specifically verify that the chat area and its input controls remain visible and usable.
3. Implement and test a runtime-residency policy before asking the user to load all three models.
4. Measure chat, ASR and TTS separately, then test combinations while recording PSS, thermal state, first-token/first-audio latency and recovery after cancellation.
5. Split chat from tools/settings navigation, then merge overlapping voice and Italian-learning entry points without deleting features.
6. Extract Activity responsibilities incrementally only after the integrated app has a known-good baseline.

## Release caution

Do not claim the memory policy is fixed, the UI has been simplified, or native streaming is optimized based on this review alone. This document records findings and a safe implementation order; runtime changes require targeted tests and physical-device evidence.

## Follow-up implementation status (2026-11-28)

The recommendations above have since been translated into a small, stacked set of draft PRs. These are **source changes, not verified fixes**:

- **Voice-clone UI — PR #27:** removes the in-app voice-clone recorder and makes Android document-picker import the only source-audio path. Chinese and Italian remain separate user-facing profiles. Offline ASR microphone capture remains. The legacy `mix` schema value and detection of the old single-sample file are retained for compatibility.
- **Runtime residency — PR #28:** adds an explicit policy that unloads ZONOS3 before loading chat, unloads chat before loading ZONOS3, and unloads chat, TTS and warm Whisper before speaker-encoder extraction. Whisper keeps its 60-second foreground idle-eviction window. Three JVM policy tests were added but have not been executed. No measured PSS reduction or device evidence is available.
- **Chat/tools navigation — PR #29:** separates the chat screen from an independently scrollable tools/settings screen, avoiding nested conversation/tool scrolling.
- **Phone-sized chat controls — PR #30:** splits input/send/stop and microphone/read/segmented-voice actions into two rows; the smoke-test guide was updated. Italian learning entry labels were clarified.
- **Still outstanding:** `MainActivity.kt` remains a large orchestration monolith. Modularization is deliberately deferred until a native-enabled APK has a known-good build and a first device smoke-test baseline. True token-level audio streaming is also not implemented; synthesis remains bounded, sentence/segment-based playback.

All four PRs are stacked in dependency order and remain draft. GitHub Actions capacity is exhausted, so no Gradle build, JVM test run, APK artifact or ROG Phone 7 verification has been completed. Do not mark the original P1 findings as device-resolved until those checks pass.
