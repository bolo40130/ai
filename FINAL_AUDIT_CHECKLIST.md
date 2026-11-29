# Final audit and release acceptance checklist

This checklist separates source/build evidence from actual ROG Phone 7 runtime acceptance. A successful build is not proof that a native runtime or model works on-device.

## Repository and build state

- [x] PR #21 (memory v2) merged into `main`.
- [x] PR #22 (resource scheduler diagnostics) merged into `main`.
- [x] Android workflows changed to manual `workflow_dispatch` only; no automatic push/PR builds.
- [ ] Build the standard Debug APK and pass JVM unit tests.
- [ ] Build the native-enabled ARM64 Debug APK; this is the intended integrated test artifact.
- [ ] Inspect APK package, ABI, manifest and packaged JNI libraries.
- [ ] Run Android API 34 instrumentation tests when runner capacity is available.
- [ ] Publish APK SHA-256 and record the exact source commit used.
- [ ] Review dependency licenses and third-party notices before a production release.

**Artifact selection:** the standard Debug APK does not include the ZONOS3 JNI library. Use the native-enabled artifact named `personal-ai-native-tts-debug-apk` for the integrated ROG Phone 7 feature test. Do not treat the standard APK as the complete voice-cloning build.

**Current validation status:** after the 2026-11-28 merges, no build, unit-test, emulator, or model-inference pass is claimed. The initial phone smoke test is intentionally planned without downloading or running models.

## ROG Phone 7 — initial phone smoke test (no model inference)

- [ ] Install the native-enabled ARM64 Debug APK and confirm the app launches.
- [ ] Confirm the main screen renders without crash, blank sections or stuck loading indicators.
- [ ] Navigate through chat, Italian learning, memory/history, voice-profile and backup sections without loading a model.
- [ ] Toggle Italian learning mode and topics; restart the app and check saved settings.
- [ ] Open performance diagnostics and confirm PSS/heap/thermal/resource-queue fields render without errors.
- [ ] Background and foreground the app; rotate/recreate the Activity if supported; confirm no crash or stale progress overlay.
- [ ] Test permission denial and later permission grant without forcing the user through a crash loop.
- [ ] Confirm model weights are not bundled in the APK and are not downloaded during this smoke test.
- [ ] Create an encrypted portable backup of non-sensitive test data, then verify the archive can be selected for restore. Do not overwrite real data during the first test.
- [ ] Record app version, Android version, free storage, and any crash/ANR symptoms.

Do not uninstall an existing installation merely to work around a signing mismatch before backing up. Debug APKs built on separate GitHub-hosted runners may use different ephemeral debug signing keys; uninstalling clears app-private memory and voice profiles.

## ROG Phone 7 — model and audio acceptance (later, after smoke test)

- [ ] Download/load the local chat model; verify GPU and CPU fallback.
- [ ] Chinese and Italian text chat; stream ordering, first-token latency and response stability.
- [ ] Learning mode quality: natural everyday Italian, gentle correction, role-play and practical vocabulary.
- [ ] Download Whisper and verify Chinese, Italian and mixed-language recognition using real samples.
- [ ] Verify offline ASR in airplane mode after model installation; transcript remains editable before sending.
- [ ] Test system TTS and native ZONOS3 TTS generation/playback.
- [ ] Import source audio up to 5 minutes; prove the selected encoder reference never exceeds 60 seconds.
- [ ] Independently prepare and test zh, it and mix voice profiles.
- [ ] Verify speaker embedding extraction, pronunciation and voice similarity.
- [ ] Stop during generation and playback; check cancellation, background/foreground, incoming-call and Activity teardown behavior.
- [ ] Measure peak RAM/native heap, storage, temperature, battery, cold-start and response latency.
- [ ] Run a sustained 30-minute conversation/voice session and inspect crashes, audio leaks and thermal throttling.

## Security and production release gates

- [ ] Confirm voice consent UX and local data deletion behavior.
- [ ] Verify encrypted memory and voice assets at rest, including restore and failure rollback paths.
- [ ] Confirm Android backup policy does not unintentionally export private memory or voice samples.
- [ ] Configure a production signing key outside the repository.
- [ ] Build a signed release APK and verify its signature and SHA-256.
- [ ] Verify install/upgrade from the prior package version.
- [ ] Do not label a Debug artifact as a final production release.

## Known limitations

- The default Qwen3 0.6B model is a compact compatibility baseline, not a large-capability assistant.
- Mixed-language ASR detects language per VAD segment; word-level switching inside one uninterrupted segment is not guaranteed.
- The Italian shadowing score is ASR text matching, not phoneme-level pronunciation assessment.
- Memory retrieval is bounded lexical/BM25-style matching with Chinese/Italian query expansion, not neural-vector retrieval.
- The scheduler's 120-second lease-age warning is a diagnostic snapshot, not an automatic watchdog or forced lease reclaim.
- Stop cancels the LiteRT-LM conversation and suppresses late UI chunks, but hard native decode termination and resource-release timing require phone stress tests.
- Native voice/TTS source code and ARM64 build workflow exist; successful phone-side loading, pronunciation, similarity and thermal behavior are not yet accepted.
- The Italian tutor is prompt-guided rather than fine-tuned.
- Production signing and physical-device acceptance remain separate release gates.


## 2026-11-29 final source review (main: 7afc002af4d2d8048eebbffee6fac70e6c0c2155)

### Repository state
- PRs #23–#30 are merged; PR #31 contains this audit update.
- Repository visibility is public as of the 2026-11-29 follow-up check.
- The latest main commit reviewed here includes import-only voice profiles, mutually exclusive chat/TTS residency, separated chat/tools navigation, and two-row chat controls.
- All workflows are manual-dispatch only. A later native-enabled build completed successfully on main commit `7afc002af4d2d8048eebbffee6fac70e6c0c2155` (run #269, artifact `personal-ai-native-tts-debug-apk`, 35,111,448 bytes, SHA-256 `9e6a0ce3f15450c4c619c433b5f0b619317afa488e01704e8fac12e609c782d1`). This proves compilation and packaging of the ARM64 JNI library, not runtime operation or test-suite success.

### Static review observations
- Android manifest requests only microphone and Internet permissions; app backup is disabled. User-selected audio and backup files are accessed through the system document picker.
- Memory and voice assets use Android Keystore-backed AES-GCM at rest. Portable backups use a separate password-derived encryption key and bounded archive handling. Restore has an encrypted recovery journal and rollback path.
- Native TTS and speaker-encoder JNI entry points validate required inputs and serialize native model access with native mutexes. This source review does not prove ABI compatibility, absence of native crashes, or correct model output.
- Chat and TTS are mutually exclusive long-lived residents by policy. Whisper has a foreground idle-eviction path and may temporarily coexist with one primary runtime.
- Activity teardown intentionally waits for in-flight native work before releasing model resources. Native generation is synchronous and cannot be forcibly interrupted; a stuck native call can therefore delay teardown/resource release. This requires device stress testing.
- MainActivity remains a large Activity coordinating UI, storage, downloads, ASR, TTS, memory and lifecycle. This is a maintainability and regression risk; avoid broad refactoring until a passing APK baseline exists.
- No onTrimMemory-driven runtime eviction was found in the reviewed Activity source. Android may reclaim the process under pressure; graceful recovery and reload behavior need device validation.
- targetSdk is 35. Insets, edge-to-edge behavior, permission denial/regrant, configuration changes and background/foreground transitions must be checked on the actual Android version of the target phone.
- The native-enabled workflow builds and packages the ARM64 JNI library but does not run JVM or instrumentation tests. The standard workflow runs tests but does not include ZONOS3 JNI. Both workflows need successful evidence before release acceptance.

### Release gate — not yet passed
- [x] Native-enabled ARM64 APK builds from the exact main commit and its SHA-256 is recorded (run #269; see checksum above).
- [ ] Standard JVM unit tests pass on the same source commit (not covered by native-enabled run #269).
- [ ] Android instrumentation tests pass, especially Keystore, migration, tamper detection and interrupted restore recovery (not covered by native-enabled run #269).
- [ ] APK inspection confirms package ID, min/target SDK, ARM64 JNI library, permissions and absence of bundled model weights.
- [ ] ROG Phone 7 install/launch, navigation, permission, backup/restore and lifecycle smoke tests pass.
- [ ] Chat, Whisper, ZONOS3 TTS and speaker encoder are exercised individually and in repeated switching sequences; peak PSS/native heap, temperature, battery and reload latency are recorded.
- [ ] Stop/cancel, incoming call, screen off, app backgrounding, Activity recreation and 30-minute sustained use complete without crash, ANR, audio leak or corrupted data.
- [ ] Offline mode is verified after all required model assets are downloaded.
- [ ] Upgrade/signature behavior and encrypted backup recovery are verified before using real personal data.

**Conclusion:** source review only. The repository is not yet certified as stable for daily use. Do not install it as a replacement for a trusted daily-use app, and do not use irreplaceable memory/voice data until the build and device gates above pass.
