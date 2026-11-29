# Final audit and release acceptance checklist

This checklist separates source/build evidence from actual ROG Phone 7 runtime acceptance. A successful build is not proof that a native runtime or model works on-device.

## Repository and build state

- [x] PR #21 (memory v2) merged into `main`.
- [x] PR #22 (resource scheduler diagnostics) merged into `main`.
- [x] Configure automatic PR validation (JVM unit tests + standard Debug APK).
- [x] Configure automatic main-branch validation (JVM tests + API 34 instrumentation + native ARM64 APK build).
- [x] Keep expensive native cross-compilation off pull requests; retain manual dispatch for both build workflows.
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


## 2026-11-29 follow-up — automated CI configuration

The CI change in branch `ci/automatic-android-validation` is designed to use the following gates:

- Pull request targeting `main`: standard Android Debug build, JVM unit tests, APK archive/signature verification and checksum artifact. Emulator instrumentation is deliberately skipped on PRs.
- Push to `main` after merge: standard build plus API 34 instrumentation tests, and a separate ARM64 native-enabled build with JVM tests, JNI ELF architecture verification and checksum artifact.
- Manual dispatch remains available for both build workflows. The ZONOS3 feasibility probe remains manual-only.
- Path filters limit automatic runs to app/build/workflow changes. Native cross-compilation is not spent on every PR.

**Important:** workflow configuration is not test evidence. The latest main commit reviewed before this CI change is `0bb0aa13bb379f6cbbb4cdf7d8b561130178fc09`. No successful build, unit-test, emulator, or native build result for that exact commit was available during this review. A successful PR run and post-merge main runs must be observed before calling CI green.

The source review remains subject to the outstanding ROG Phone 7 acceptance gates below. GitHub-hosted CI cannot prove device-specific ASR/TTS output, thermal behavior, long-session stability or actual memory peaks.
