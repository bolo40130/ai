# Voice model fix validation scope

This release candidate contains the Whisper manifest pin refresh, ZONOS3 native-load diagnostics, and the keyboard-safe chat composer update merged in PR #78.

## Integrity anchors

- Upstream asset: `k2-fsa/sherpa-onnx`, release tag `asr-models`, asset `checksum.txt`
- GitHub Release asset SHA-256: `6aba3c6ceb66dcabfbd10d05129fbbe21ccada4d331148444558e61c9ecf237e`
- The app still verifies the downloaded Whisper archive against the archive entry in that manifest before extraction.
- TTS backbone and decoder retain their independent pinned file sizes and SHA-256 values.

## Required CI acceptance

- [ ] JVM unit tests pass
- [ ] Native ARM64 Debug APK builds and packages the ZONOS3 JNI library
- [ ] APK archive, signature, metadata, native architecture, and SHA-256 checks pass
- [ ] Android API 34 instrumentation tests pass
- [ ] Artifact name is `personal-ai-native-tts-debug-apk`

## Required ROG Phone 7 acceptance

- [ ] Whisper manifest verification succeeds and the 116,204,861-byte archive downloads, verifies, extracts, and installs
- [ ] Offline Whisper model initializes and completes one Chinese and one Italian recording
- [ ] ZONOS3 backbone and keep2 decoder both load; if either fails, the UI shows the native failure reason
- [ ] Text entry remains visible above the software keyboard in portrait and landscape
- [ ] Long multiline input remains readable and scrollable

Device checks must be reported separately from CI. A successful CI build does not imply real-device acceptance.
