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

### Resource scheduler repair now merged into main
- The process-wide single-owner priority queue, bounded queue, timeout, cancellation, FIFO within priority, aging and callback-failure cleanup are already implemented.
- Maintenance operations using tryAcquire are intentionally fail-fast; they are not all supposed to queue.
- This repair adds lease acquisition age, oldest waiter/task age, a 120-second investigation warning in device diagnostics, and JVM coverage.
- The scheduler deliberately does not force-release an active lease: JNI/native inference or audio work may still be running, and forced release could permit overlapping heavy models and cause OOM/corruption.
- This is an observability and safe-diagnosis repair, not proof that every long-running native operation can be interrupted. Device stress testing is still needed.

## 3. Current integration state

- PR #21 (Iterations 29–31 memory v2) is merged into `main`.
- PR #22 (Stage 32 resource scheduler diagnostics/lifecycle follow-up) is merged into `main` after PR #21, in dependency order.
- The three repository workflows are manual-dispatch only: standard Android build, native JNI/TTS build, and ZONOS3 feasibility probe. Pushes and PR merges do not trigger them automatically.
- The latest recorded post-merge main commit at the time this review was refreshed is documented in the conversation; subsequent documentation-only commits may advance it.
- No post-merge Gradle build, JVM test run, emulator run, native build, or ROG Phone 7 acceptance run is claimed.
- One ZONOS3 probe was inadvertently triggered during the earlier merge sequence and failed before any recorded job steps. The workflow is now manual-only; no source compile failure can be inferred from that run.
- The user chose a phone-first smoke test without downloading or running models while workflow capacity is exhausted.
- The repository does not include the Gradle wrapper. A local computer build requires JDK 17, Gradle 8.9, Android SDK, and (for the full native artifact) the pinned NDK/CMake/Rust prerequisites.

## 4. Remaining gates after merge

1. **Build the integrated native-enabled Debug APK** from `main`. The basic standard Debug APK does not package the ZONOS3 JNI library and is not the complete voice-cloning test artifact.
2. **Initial ROG Phone 7 smoke test without model inference:** install and launch; navigate all major sections; check learning-mode persistence, memory/history and backup entry points, performance diagnostics, permission handling, background/foreground and Activity recreation. Do not download or load chat/ASR/TTS models during this pass.
3. **Model/audio acceptance later:** download models only when ready; test Chinese/Italian chat and ASR, mixed-language limits, streaming latency, system/native TTS, voice profiles, cancellation, offline mode, RAM/native heap, thermal behavior and battery.
4. **Security and data-safety checks:** validate backup/restore and rollback using disposable test data; back up portable memory before any uninstall because uninstalling removes app-private data.
5. **Production release only after acceptance:** configure a user-controlled signing key, build a signed release APK, verify signature/checksum and test upgrade from the prior version.

Optional neural-vector retrieval, a full MainActivity/ViewModel rewrite, and model-download byte resume remain out of scope unless a concrete release-blocking defect is found. Do not label the app production-ready or device-accepted until the physical-device gate is complete.

## 5. Scope discipline

Do not block the integrated release on optional neural-vector memory retrieval, a full MainActivity/ViewModel rewrite, or model-download byte resume unless a release-blocking defect is found. These are quality follow-ups, not prerequisites to prove the currently implemented core paths. Do not claim production-ready or device-accepted status until the physical-device gate is complete.
