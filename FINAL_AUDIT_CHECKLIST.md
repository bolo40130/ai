# Final audit and release acceptance checklist

This checklist separates source/build evidence from actual ROG Phone 7 runtime acceptance. A successful build is not proof that a native runtime or model works on-device.

## Repository and build state

- [x] PR #21 (memory v2) merged into `main`.
- [x] PR #22 (resource scheduler diagnostics) merged into `main`.
- [x] Keep standard Android validation and native ARM64 voice build available through manual dispatch.
- [x] Disable PR/push triggers so intermediate merges do not consume build capacity; run both workflows only after the integrated release is merged to main.
- [x] Add model inventory policy tests for verification, retained Whisper data and verified-model precedence.
- [x] Add 100-iteration AppWorkGate cancellation-versus-grant race test.
- [x] Add voice temporary-file cleanup tests and model-asset manifest tests.
- [ ] Build the standard Debug APK and pass JVM unit tests.
- [ ] Build the native-enabled ARM64 Debug APK; this is the intended integrated test artifact.
- [ ] Inspect APK package, ABI, manifest and packaged JNI libraries.
- [ ] Run Android API 34 instrumentation tests when runner capacity is available.
- [ ] Publish APK SHA-256 and record the exact source commit used.
- [ ] Review dependency licenses and third-party notices before a production release.

**Artifact selection:** the standard Debug APK does not include the ZONOS3 JNI library. Use the native-enabled artifact named `personal-ai-native-tts-debug-apk` for the integrated ROG Phone 7 feature test. Do not treat the standard APK as the complete voice-cloning build.

**Current validation status:** after the source merges through 2026-11-29, no final-head build, JVM unit-test, emulator, or model-inference pass is claimed. Additional inventory, cancellation-race, voice-cleanup and model-manifest tests have been added but remain unexecuted. The initial phone smoke test is intentionally planned without downloading or running models.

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
- [ ] Verify model inventory states for active transfer, active verification, retained/resumable Whisper data, verified, pending-verification and missing assets; confirm pinned revision and SHA-256 fingerprints.
- [ ] Cancel chat, speaker-encoder, ZONOS3 and Whisper downloads; confirm UI recovery and ASR partial-download continuation.
- [ ] Verify cancellation failures retain DownloadManager IDs and that delete actions never remove files while transfers are still active.
- [ ] Chinese and Italian text chat; stream ordering, first-token latency and response stability.
- [ ] Learning mode quality: natural everyday Italian, gentle correction, role-play and practical vocabulary.
- [ ] Download Whisper and verify Chinese, Italian and mixed-language recognition using real samples.
- [ ] Verify offline ASR in airplane mode after model installation; transcript remains editable before sending.
- [ ] Test system TTS and native ZONOS3 TTS generation/playback.
- [ ] Test long Chinese and Italian manual/streaming speech for bounded chunking, natural joins, no truncation and per-chunk system-TTS fallback.
- [ ] Import source audio up to 5 minutes; prove the selected encoder reference never exceeds 60 seconds.
- [ ] Independently prepare and test zh, it and mix voice profiles.
- [ ] Verify speaker embedding extraction, pronunciation and voice similarity.
- [ ] Stop during generation and playback; check cancellation, background/foreground, incoming-call and Activity teardown behavior.
- [ ] Measure peak RAM/native heap, storage, temperature, battery, cold-start and response latency.
- [ ] Run a sustained 30-minute conversation/voice session and inspect crashes, audio leaks and thermal throttling.

## Security and production release gates

- [ ] Confirm voice consent UX and local data deletion behavior.
- [x] Add JNI-side 60-second / 16 kHz PCM16 speaker-reference bound and scoped clearing of temporary raw audio and extracted embeddings.
- [x] Add JNI-side 4 KiB TTS input bound and scoped clearing of temporary speaker embeddings, codec buffers and generated PCM.
- [x] Wipe the full allocated capacity of native temporary vectors, including unused capacity after vector shrink/erase.
- [x] Catch native allocation failures at JNI boundaries and map them to Java OutOfMemoryError rather than allowing C++ exceptions to escape.
- [x] Zeroize voice-vault and portable-backup streaming plaintext/cipher buffers; wipe decrypted restore-journal bytes and clean known interrupted plaintext voice/backup work files once per app process.
- [x] Handle OutOfMemoryError in chat model load, summary recovery, voice import, audio preprocessing and speaker extraction by releasing native resources instead of attempting more allocations.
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
- Manual pause controls are not provided for Android DownloadManager transfers; the system may pause/resume them automatically under network conditions. Users can cancel and restart these transfers. Whisper has a custom validated byte-range resume path.
- Production signing and physical-device acceptance remain separate release gates.


## 2026-11-29 follow-up — final-release workflow policy

PR #36 changes both Android workflows to `workflow_dispatch` only. Intermediate pull requests and main-branch merges must not automatically start Gradle, emulator or native ARM64 builds.

After the complete integrated release has been merged to `main`, manually run:
1. `Android debug APK` for JVM tests, standard APK integrity, and API 34 instrumentation.
2. `Android native voice and TTS build` for the ARM64 JNI-enabled APK, ELF architecture verification and SHA-256 artifact.

The native-enabled artifact `personal-ai-native-tts-debug-apk` is the required phone-test APK. The standard APK is not a substitute.

**Important:** workflow configuration is not test evidence. No successful final-head build, unit-test, emulator, native build or ROG Phone 7 acceptance result is claimed until the final manual runs and device checks have actually completed.

The source review remains subject to the outstanding ROG Phone 7 acceptance gates below. GitHub-hosted CI cannot prove device-specific ASR/TTS output, thermal behavior, long-session stability or actual memory peaks.
