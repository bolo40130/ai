# Bilingual offline ASR v1 — implementation plan

## Task 1 — Runtime acquisition and supply-chain checks
- Add a Gradle-managed download of sherpa-onnx Android AAR v2.0.3.
- Verify the pinned AAR SHA-256 before making it a compile dependency.
- Keep the AAR out of Git history; document its upstream license and provenance.
- Ensure standard and native-enabled builds resolve the same pinned runtime.

## Task 2 — Model catalog and safe installation
- Add a model catalog for Whisper multilingual tiny INT8 and Qwen3-ASR 0.6B evaluation.
- Implement resumable/restart-safe downloads, checksum validation, allow-listed archive extraction, atomic publication, and cleanup.
- Keep model data in app-private storage and expose disk-space requirements.

## Task 3 — ASR engine abstraction
- Add a speech-recognition interface independent of Android SpeechRecognizer.
- Implement sherpa-onnx Whisper inference with explicit zh/it/auto modes.
- Serialize JNI calls, run off the UI thread, and release streams/recognizers deterministically.
- Add a model benchmark harness before enabling Qwen3-ASR.

## Task 4 — Audio capture and mixed-language segmentation
- Capture 16 kHz mono PCM through AudioRecord.
- Add bounded ring buffering and VAD-based segmentation.
- Compare single-pass and short overlapping windows for mixed-language speech.
- Preserve punctuation, spaces, timestamps, and language labels when stitching.
- Keep the first release honest: if a clip cannot be reliably segmented, show one-pass transcript and mark the language as uncertain rather than fabricating per-word certainty.

## Task 5 — UI integration
- Add independent Auto/mixed, Chinese, and Italian recognition modes.
- Show local model installation state and progress.
- Use the local engine first; expose Android recognition only as a clearly labelled optional fallback.
- Add stop/retry and transcript editing before sending.

## Task 6 — Tests and acceptance
- Add JVM tests for catalog, checksum, extraction, mode mapping, chunking, stitching, and cancellation.
- Add Android instrumentation tests for AudioRecord lifecycle, model load/release, permission denial, and cleanup.
- Add deterministic bilingual regression fixtures.
- Run CI, then perform airplane-mode and performance tests on the ROG Phone 7.
- Do not mark P0 complete until device acceptance is recorded.
