# Bilingual offline ASR v1 — implementation plan

## Task 1 — Runtime acquisition and supply-chain checks
- Add a Gradle-managed download of sherpa-onnx Android AAR v2.0.3.
- Verify the pinned AAR SHA-256 before making it a compile dependency.
- Keep the AAR out of Git history; document its upstream license and provenance.
- Ensure standard and native-enabled builds resolve the same pinned runtime.

## Task 2 — Model catalog and safe installation
- [x] Add Whisper multilingual tiny INT8 as the shipping model; keep Qwen3-ASR 0.6B as an unevaluated candidate, not a selectable runtime.
- [x] Implement validated HTTP byte-range resume (require HTTP 206 and exact Content-Range start/total), clean restart when the server ignores Range, pinned checksum-manifest verification, archive checksum validation, allow-listed regular-file extraction, atomic publication/rollback, and cleanup.
- [x] Keep model data in app-private storage and check required free disk space.
- [ ] Add automated HTTP range-resume tests for valid partial responses, ignored/malformed ranges, truncated responses, cancellation, checksum mismatch, and rollback.

## Task 3 — ASR engine abstraction
- [x] Implement sherpa-onnx Whisper inference with explicit zh/it/auto modes.
- [x] Serialize inference on a dedicated worker, run off the UI thread, and release streams/recognizers deterministically.
- [ ] Extract a provider interface before adding a second runtime; currently the UI is directly wired to Whisper.
- [ ] Add a model benchmark harness before enabling Qwen3-ASR.

## Task 4 — Audio capture and mixed-language segmentation
- [x] Capture 16 kHz mono PCM through AudioRecord with a 90-second cap and in-memory buffering.
- [x] Add energy-based VAD segmentation with bounded chunks and silence trimming.
- [x] Stitch non-overlapping chunks without deleting repeated words; preserve Chinese adjacency and Latin word spacing.
- [ ] Compare single-pass and overlapping windows using recorded bilingual regression fixtures.
- [ ] Add word timestamps and per-segment language labels if the runtime exposes reliable metadata.
- Mixed-language detection is segment-level only; it is not word-level code-switch recognition.

## Task 5 — UI integration
- [x] Add independent Auto/mixed, Chinese, and Italian recognition modes.
- [x] Show local model installation state and download progress.
- [x] Use the local engine by default; keep transcript editable before sending.
- [x] Add stop/cancel and retry behavior (native decode cancellation is observed between segments, not a hard interrupt).
- [ ] Remove or clearly label the legacy Android SpeechRecognizer path after verifying no other UI path invokes it.

## Task 6 — Tests and acceptance
- [x] Add JVM tests for model catalog validation, checksum parsing, mode mapping, VAD silence trimming/chunk bounds, and chunk stitching.
- [ ] Add injectable archive/download tests for traversal, duplicate entries, symlinks, truncated entries, checksum mismatch, cancellation, and rollback.
- [ ] Add Android instrumentation tests for AudioRecord lifecycle, model load/release, permission denial, and cleanup.
- [ ] Add deterministic Chinese/Italian audio regression fixtures with word error rate and language accuracy.
- [ ] Run final CI on the latest head.
- [ ] Perform airplane-mode, cold-start, real-time factor, thermal, memory and power tests on the ROG Phone 7.
- P0 remains incomplete until all required CI checks pass and target-device acceptance is recorded.
