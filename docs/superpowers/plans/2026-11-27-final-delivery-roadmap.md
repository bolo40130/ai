# P0/P1 final delivery roadmap

This roadmap is the delivery checklist for the single integrated branch and final APK. Code presence, CI success, and ROG Phone 7 hardware acceptance are tracked separately.

## P0 — release blockers

### 1. Independent offline Chinese / Italian ASR

- [x] sherpa-onnx 2.0.3 pinned ARM64 runtime; Whisper tiny multilingual INT8 model.
- [x] Pinned upstream checksum manifest and archive SHA-256 verification.
- [x] Allow-listed regular-file extraction, staging, atomic publish and rollback.
- [x] Local 16 kHz mono AudioRecord capture, in-memory only, maximum 90 seconds.
- [x] VAD chunking, zh / it / auto-mixed modes, editable transcript before send.
- [x] Model download progress, cancellation and free-space checks.
- [x] Unit coverage for checksum parsing, VAD bounds, silence handling and repeated-word stitching.
- [ ] Final-head CI and emulator instrumentation must pass.
- [ ] ROG Phone 7 airplane-mode, Chinese/Italian/mixed WER, cold-start, real-time factor, memory, thermal and battery tests.
- Limitation: auto-mixed detection is per VAD segment, not word-level code-switching inside one uninterrupted segment. Whisper archive downloads retain partial data and resume with HTTP Range only after strict Content-Range validation; the pinned final SHA-256 remains authoritative. No ETag is used because the release URL and checksum are pinned.

### 2. Voice reference and cloning pipeline

- [x] Separate Chinese (zh), Italian (it) and mixed (mix) reference profiles.
- [x] Import audio up to five minutes / 100 MB; internal high-quality reference segment is capped at 60 seconds.
- [x] Local audio decode, mono conversion, resampling, VAD and quality gates.
- [x] AES-256-GCM encryption for source audio, prepared audio and 192-d speaker embeddings; profile and asset-kind AAD.
- [x] Pinned ZONOS3-Mini native speaker encoder and TTS runtime, separate from the chat model.
- [x] Mandarin and Italian text normalization through the pinned upstream ZONOS3 text normalizer; mixed-script segments avoid a single-language grammar.
- [ ] Native JNI + Rust text-normalizer ARM64 build and packaging must pass on final head.
- [ ] ROG Phone 7 must load models, import each profile, generate and play Chinese/Italian/mixed speech, and verify voice similarity, pronunciation, memory and thermal behavior.
- Permission rule: only the user's own voice or a voice with explicit permission.

### 3. Portable encrypted backup and restore

- [x] Portable envelope independent of Android Keystore: PBKDF2-HMAC-SHA256 (310,000 iterations) + AES-256-GCM.
- [x] Authenticated header, bounded KDF parameters and 512 MB archive cap.
- [x] Memory and vocabulary snapshot export/import; destination device re-encrypts data with its own Keystore key.
- [x] Versioned archive includes all three voice profiles, original/prepared audio, embeddings and metadata; model weights are excluded.
- [x] SAF create/open flows; password confirmation on creation; password is not persisted.
- [x] Allow-listed ZIP entries, bounded extraction, duplicate/path rejection, WAV/embedding/profile metadata validation.
- [x] Stage and verify encrypted voice assets before replacing profile files; handled failures restore old files, preferences and memory.
- [x] JVM cryptographic tests and Android instrumentation tests for memory/vocabulary/voice round-trip and wrong-password rejection.
- [ ] Final-head instrumentation tests must pass.
- [x] Add an encrypted Keystore-authenticated restore journal, persistent encrypted rollback copies, startup recovery and an Android instrumentation test simulating process death.
- [x] Add deterministic injected mid-commit failure test and verify in CI; cross-device restore on two physical devices remains pending.
- Security note: without the user-supplied password, the portable backup cannot be decrypted.

### 4. Data security and lifecycle

- [x] Memory and voice profile data encrypted at rest with Android Keystore.
- [x] Memory envelope v2 authenticates metadata with AES-GCM AAD; v1 compatibility retained.
- [x] Fail-closed handling for memory authentication/schema errors.
- [x] Decrypted memory/search state is process-memory only; no plaintext persistent index.
- [x] Activity destruction cancels/cleans active ASR capture and native handles through serialized workers.
- [x] Add process-death restore recovery and Activity-recreation-safe process-wide operation guards.
- [ ] Test low storage, permission denial, OOM, interrupted downloads, and no data loss on ROG Phone 7.
- [x] Review voice-profile and portable-backup plaintext temporary paths; add per-buffer zeroization, allowlisted process-start cleanup after process death, and stale backup work-tree cleanup. Continue reviewing any newly added temporary paths.

### 5. Physical device acceptance

- [ ] Install the final integrated Debug APK on ROG Phone 7.
- [ ] Verify first-time downloads and airplane-mode operation after installation.
- [ ] Test chat streaming, ASR, TTS, all voice profiles, backup/restore and Italian learning.
- [ ] Record app PSS/RAM, cold-start, TTFT, output throughput, ASR real-time factor, first audio, CPU/thermal state and battery impact.
- [ ] Only after these checks may P0 be marked accepted.

## P1 — quality and completeness

### 1. Local memory retrieval

- [x] Deterministic Chinese/Italian/English normalization.
- [x] Corpus-aware BM25, Chinese unigrams/bigrams, accent normalization, phrase bonus and recency.
- [x] Search only decrypted in-memory candidates; no disk index.
- [x] Add bilingual query expansion from learner-confirmed saved vocabulary pairs.
- [ ] Evaluate multilingual vector retrieval model/tokenizer candidates. Do not ship an AVX512-only ONNX model or an unverified tokenizer.
- [ ] If a vector model is selected, measure ARM64 compatibility, memory, cold-start and retrieval quality on ROG Phone 7 before enabling it.
- [x] Add explicit memory deletion/search UX and verify cache/index invalidation; neural vector retrieval remains a separately gated experiment.

### 2. Model management

- [x] Separate local chat, ASR and voice-cloning model assets.
- [x] SHA-256 verification for model artifacts; ASR archive extraction uses staging and rollback.
- [x] GPU-first / CPU fallback for the local chat runtime.
- [x] Add unified model inventory, approximate storage estimate and per-model file status.
- [x] Add guarded model deletion and reuse existing download flows for reinstall; preserve active download IDs if DownloadManager cancellation fails, and never delete a destination while a transfer may still be writing.
- [x] Pin chat and ZONOS3 model source revisions; display source revision and expected SHA-256 fingerprints in the inventory, and validate the exact chat-model byte count before hashing.
- [x] Add byte-range resume for ASR downloads with strict HTTP Content-Range checks, exact archive-size checks and final pinned SHA-256 verification; ETag is not relied on.
- [x] Show retained/resumable ASR archive data in the model inventory and distinguish a cancelled/missing second ZONOS3 asset from an active peer download.
- [ ] Add runtime compatibility guards for future model-format/tokenizer changes; source revision and SHA pins do not replace runtime compatibility testing.
- [ ] Test low-storage and network interruption recovery.

### 3. Performance and cancellation

- [x] UI streaming and first-chunk latency measurement.
- [x] First-audio timing path and ASR elapsed-time/segment count.
- [x] UI/audio cancellation and stale-chunk suppression.
- [x] Add model TTFT, total generation time and character throughput metrics at the engine boundary.
- [x] Add process PSS, Java heap and Android thermal-state snapshot diagnostics.
- [x] Add a 100-iteration unit stress test for resource-gate cancellation versus lease grant races.
- [x] Handle chat/voice OutOfMemoryError paths by releasing the affected runtime instead of attempting additional large allocations.
- [ ] Add continuous CPU and battery/power profiling on the target device.
- [ ] Stress-test `Conversation.cancelProcess()` on ROG Phone 7 to confirm native decoding stops promptly, resources are released, and repeated cancel/restart cycles remain stable; do not assume immediate hard interruption from the UI stop.
- [ ] Benchmark chat, ASR and TTS separately and together under thermal load.

### 4. Italian learning

- [x] Chinese/Italian teaching mode with simple natural Italian and gentle correction.
- [x] Practical topic paths including restaurant/customer service, daily life, shopping, public services, transport and grammar.
- [x] Encrypted vocabulary notebook with spaced review.
- [x] Add pronunciation shadowing with a clearly labelled ASR text-match score (not phoneme-level assessment).
- [x] Add an encrypted Italian shadowing error notebook with target/recognized text and scores.
- [x] Add encrypted practice-session count and average text-match progress statistics.
- [x] Add learner-confirmed encrypted grammar-correction history and basic vocabulary mastery statistics.
- [x] Add an adaptive encrypted daily Italian study plan with adjustable 10/20/30-minute targets, four daily tasks, task completion, streak tracking and no accumulated missed-day debt.
- [ ] Validate daily-plan behavior and UI on the final-head emulator and ROG Phone 7.

### 5. Architecture and UX

- [x] Core ASR, memory, encryption, voice vault and backup logic separated into dedicated classes.
- [ ] Split the remaining MainActivity orchestration into lifecycle-aware components/ViewModels.
- [x] Add encrypted conversation history search/deletion and a new-chat action that preserves facts, vocabulary and learning progress.
- [ ] Standardize loading, retry, cancellation, error and empty states.
- [ ] Review accessibility, large text, screen reader labels and permission explanations.
- [ ] Add unified settings and model management screen.

## Final delivery gates

- [ ] All required CI jobs pass on one final commit; cancelled or superseded runs do not count.
- [ ] Code review of the full diff, dependency provenance, privacy and lifecycle paths.
- [ ] PR is made ready for review and squash-merged only after required checks pass.
- [ ] Build and publish one integrated Debug APK artifact from the merged mainline.
- [ ] Provide exact commit, PR/merge link, artifact link, checksums and test report.
- [ ] State clearly which ROG Phone 7 acceptance items still require the user's physical device; do not claim remote hardware testing.
- Production signing requires a user-controlled signing key and is separate from the Debug APK deliverable.
