# Project status review — 2026-11-28

## 1. Original product goal

Deliver one integrated, stable, mostly offline, single-user native Android assistant for the ROG Phone 7 (Snapdragon 8 Gen 2), not a collection of separate demos or branches.

Required user-facing capabilities:
- Natural Chinese and Italian conversation in one assistant, including mixed Chinese/Italian turns.
- Italian learning mode with simple everyday Italian, Chinese support when needed, gentle corrections, role-play, practical vocabulary and review.
- Local speech input with reliable Chinese and Italian recognition; mixed-language handling must be clearly described and measured.
- Local speech output and custom voice cloning for the user's own voice or a voice with explicit permission.
- Separate Chinese and Italian voice reference imports, while allowing mixed-language responses in one conversation.
- Audio import limit of 5 minutes; the cloning pipeline internally selects at most 60 seconds for the speaker reference.
- Encrypted local long-term memory, conversation history, summaries and user-controlled deletion.
- Streaming responses and speech, low perceived latency, bounded RAM use and safe serialization of heavyweight runtimes.
- Model weights downloaded into app-private storage rather than bundled in the APK; after required downloads, core conversation and speech paths should work offline.
- One integrated Debug APK for testing. A production release requires a user-controlled signing key.

## 2. Current implementation state

### Chat and conversation
- Android-native app using LiteRT-LM; the documented default Qwen3 0.6B model is a compact compatibility baseline, not a high-capability model.
- Model assets are downloaded separately and verified; GPU-first with CPU fallback.
- Text generation streams into the UI, with first-token and throughput metrics.
- Stop cancels the conversation and suppresses late chunks, but the roadmap still flags that underlying native decode may continue briefly; hard cancellation needs device verification.

### Speech recognition
- Offline sherpa-onnx 2.0.3 + multilingual Whisper tiny INT8 path is implemented.
- Local 16 kHz mono capture, bounded in-memory audio, VAD segmentation, editable transcript, zh/it/auto modes.
- Auto-mixed language detection is per VAD segment. It is not guaranteed word-level code-switching inside one uninterrupted segment.
- Model download/checksum/extraction and unit coverage exist; final-head CI, emulator tests and ROG Phone 7 accuracy/latency/thermal measurements remain.

### Voice cloning and playback
- ZONOS3-Mini ARM64/JNI voice pipeline is implemented in source.
- Separate zh, it and mix profiles; imports up to 5 minutes / 100 MB, with the internal reference capped at 60 seconds.
- Audio preprocessing, VAD, encrypted source/prepared audio and speaker embeddings are implemented.
- Native build/package validation and physical-device generation, pronunciation, similarity, memory and thermal acceptance remain.

### Memory and backup
- Local encrypted memory uses Android Keystore AES-GCM; envelope v2 authenticates metadata and retains v1 read compatibility.
- Serialized background memory operations, in-process decrypted snapshot cache, deterministic bilingual retrieval, recent-turn retention and rolling compaction are implemented in code.
- Explicit stage summaries remain separate from rolling conversation compaction.
- Portable encrypted backup/restore covers memory, vocabulary and voice profiles; model weights are excluded and can be downloaded again.
- Final-head instrumentation and real cross-device restore checks remain.

### Italian learning
- Learning topics, vocabulary review, learner-confirmed correction history, shadowing text-match scoring, error notebook and adaptive daily study plan are implemented.
- The shadowing score is ASR text matching, not phoneme-level pronunciation assessment.
- Final UI/emulator/device validation remains.

### Resource scheduling repair in this branch
- The process-wide single-owner priority queue, bounded queue, timeout, cancellation, FIFO within priority, aging and callback-failure cleanup are already implemented.
- Maintenance operations using tryAcquire are intentionally fail-fast; they are not all supposed to queue.
- This repair adds lease acquisition age, oldest waiter/task age, a 120-second investigation warning in device diagnostics, and JVM coverage.
- The scheduler deliberately does not force-release an active lease: JNI/native inference or audio work may still be running, and forced release could permit overlapping heavy models and cause OOM/corruption.
- This is an observability and safe-diagnosis repair, not proof that every long-running native operation can be interrupted. Device stress testing is still needed.

## 3. Current integration state

- PR #21: Iterations 29–31 memory v2, draft, base main.
- PR #22: follow-on resource scheduler/Stage 32 integration, draft, based on PR #21 head. It is 76 commits ahead of PR #21's head and should be retargeted to main only after PR #21 merges.
- PR #22 has no workflow runs yet. The latest recorded PR #21 workflows ended in failure but exposed no job steps or downloadable logs; this is inconclusive, not evidence of a source compile failure.
- No new CI, emulator, Gradle or native build was started during this repair to preserve the limited workflow budget.
- No ROG Phone 7 device test has been claimed.

## 4. Remaining gates before merge

1. **Resolve PR #21 validation:** obtain usable runner capacity/logs; pass JVM tests, standard Debug build and API 34 instrumentation for encrypted memory, migration, tamper handling and retrieval.
2. **Validate PR #22 on its final head:** run scheduler and full JVM tests, standard Debug build, API 34 instrumentation, native-enabled ARM64 Debug build; review lifecycle, cancellation, resource ownership and dependency provenance.
3. **Resolve any conflicts and perform one final integrated diff review:** privacy, data-loss paths, plaintext temporary-file cleanup, memory/RAM bounds, model management, accessibility and error/retry states.
4. **ROG Phone 7 acceptance:** airplane-mode operation after downloads; Chinese/Italian/mixed ASR quality; chat TTFT/throughput; TTS startup and voice similarity; repeated chat/ASR/TTS transitions; cancellation, backgrounding, rotation and Activity teardown; backup/restore; PSS/native heap, heat and battery.
5. **Integrate:** merge PR #21, retarget PR #22 to main, pass final checks, then squash-merge PR #22. Build one Debug APK from the resulting main commit and publish its checksum and test report.

## 5. Scope discipline

Do not block the integrated release on optional neural-vector memory retrieval, a full MainActivity/ViewModel rewrite, or model-download byte resume unless a release-blocking defect is found. These are quality follow-ups, not prerequisites to prove the currently implemented core paths. Do not claim production-ready or device-accepted status until the physical-device gate is complete.
