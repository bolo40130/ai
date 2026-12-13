# Personal AI — Chinese / Italian Android Assistant

An Android-first personal assistant for Chinese and Italian conversation, practical Italian learning, local conversation memory, speech input/output, and user-authorized voice cloning.

**Target device:** ASUS ROG Phone 7 · Snapdragon 8 Gen 2 · ARM64  
**Current app version:** 1.1.1 · versionCode 12 (cloud-provider branch; pending consolidated validation)  
**Android:** minSdk 26 · targetSdk 35  
**Application ID:** `com.personalassistant.ai`

> This repository currently produces installable Debug APKs for testing. It is not yet a signed production release, and physical ROG Phone 7 acceptance testing is still required.

## Cloud AI in 1.1.1

The active cloud design is Gemini as the primary provider, Groq as an explicitly consented text-only backup, and the on-device Qwen model as the offline fallback. Routing and encrypted API-key storage are implemented inside the Android app; no external Python proxy or user-managed server is required. DeepSeek and OpenRouter are not active provider choices in this version. The cloud-provider branch still requires its consolidated build, automated validation and real-device/provider-key acceptance before it can be treated as a release.

## Current implementation

### Local language model

- Runtime: Google LiteRT-LM Android 0.18.0.
- Default model: `litert-community/Qwen3-0.6B/Qwen3-0.6B.litertlm` (approximately 614 MB).
- Model weights are downloaded separately into app-specific storage; they are **not bundled in the APK**.
- SHA-256 is checked before a downloaded model is used.
- The LiteRT artifact is pinned to Hugging Face revision e6687177e00897731e7716267eebd4eba0dde7c2; its expected size is 613,722,264 bytes and its pinned SHA-256 is c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108.
- GPU is attempted first, with CPU fallback.
- Text inference runs locally after the model and required assets have been downloaded.

The 0.6B model is a compact compatibility baseline. It can make mistakes and is not equivalent to a large cloud model. Model quality, token speed, memory use, and thermal behavior must be measured on the target phone.

### Chinese / Italian learning mode

- Optional learning-mode switch; ordinary chat remains available.
- Seven topics cover restaurant work, daily life, shopping and ordering, public services/residence procedures, transport/driving, grammar correction, and vocabulary review.
- Selected topic and mode are stored locally.
- Learner CEFR level (A1/A2/B1/B2) is selectable and stored locally; both local and cloud tutor prompts use it to adapt vocabulary, sentence length, grammar explanations and exercise difficulty.
- Learning instructions prioritize natural everyday Italian, gentle correction, concise Chinese explanations, and one role-play exercise at a time.
- This is prompt-guided tutoring, not a fine-tuned teaching model.
- A CEFR vocabulary library is organized into A1, A2, B1 and B2, with high-frequency groups for daily words, verbs, nouns, adjectives, adverbs, connectors, prepositions and fixed expressions. The current curated catalog contains 276 entries (80 A1, 66 A2, 65 B1 and 65 B2); it is a curated starting set, not a claim to be an exhaustive official frequency list. Each entry includes an Italian word or expression, Chinese meaning, part of speech and short contextual example. Each level can be practiced as a Chinese-to-Italian typing quiz with progress, answer reveal and shuffled practice.
- Incorrect answers are automatically added to a persistent mistake book while remaining in their original CEFR level and category. Three consecutive correct reviews clear the active mistake flag; a new wrong answer resets that streak. Catalog metadata and review progress are stored in the encrypted local memory store, and user-added vocabulary remains supported.
- A learning dashboard reports vocabulary due for review, a conservative repetition-based mastery estimate, and learner-confirmed grammar corrections. The app does not automatically trust every model correction.
- An adaptive daily Italian study plan creates four short tasks for vocabulary, text-based everyday expressions, grammar and role-play. It adjusts focus using due vocabulary and learner-confirmed corrections; pronunciation recording, ASR text-match scores and pronunciation accuracy are not part of the v1.0 learning flow. Daily targets are 10/20/30 minutes, with encrypted task completion and streaks. Missed days do not accumulate overdue tasks, and no notification permission is required.

### Conversation and long-term memory

- Conversation messages and explicit user-approved facts are stored locally in an encrypted file in app-private storage.
- AES-256-GCM encryption is used, with the key held by Android Keystore. New envelope version 2 authenticates its format marker with GCM AAD.
- Existing Iteration 28 version 1 encrypted stores remain readable and upgrade on their next successful write. Legacy JSON and SharedPreferences migration removes plaintext only after the encrypted replacement is written and verified.
- Storage is bounded to 500 messages (up to 3,000 characters each) and 100 explicit facts (up to 500 characters each).
- Context selection keeps the most recent 16 messages and can add up to 6 relevant older messages and 8 relevant facts, subject to a 4,500-character context limit.
- Local retrieval uses corpus-aware BM25 ranking, Chinese character/overlapping-bigram matching, Italian accent normalization, phrase relevance and recency tie-breaking. It runs only over decrypted in-memory candidates; no plaintext index is persisted. Saved vocabulary pairs also expand a Chinese query to its Italian counterpart (and vice versa). This is cross-language lexical retrieval, not neural embedding/vector search.
- Supported explicit remember/forget commands are available in Chinese, English, and Italian.
- Conversation history can be searched and individual turns deleted. Starting a new chat clears conversation messages while preserving explicit facts, vocabulary, grammar corrections and learning progress.
- Disk operations run on a process-wide serial background worker. A decrypted snapshot cache exists only in process memory; no plaintext search index is written to disk.
- Authentication, key, and schema errors fail closed. Existing encrypted data is not silently replaced with an empty store.
- Android Auto Backup is disabled, but the app now provides an explicit portable encrypted backup through the system document picker. The archive includes memory, vocabulary, original/prepared voice audio, 192-d speaker embeddings and profile settings for the two user-facing language profiles plus backward-compatible legacy metadata. It is encrypted independently with PBKDF2-HMAC-SHA256 (310,000 iterations) and AES-256-GCM, so it can be restored on another device; restored app data is re-encrypted with that device's Android Keystore key.
- The backup password is never saved by the app. A password of at least 12 characters is required; losing it makes the backup unrecoverable. The archive excludes large model weights, which can be downloaded again. Restore replaces the current local memory, vocabulary and voice profiles after explicit user action. Wrong-password and malformed-data paths fail before publishing plaintext; handled restore errors roll back the profile files, preferences and memory. An encrypted, Keystore-authenticated recovery journal and persistent encrypted rollback copies now recover interrupted multi-file restores on next startup; Android instrumentation coverage exercises the recovery path.
- Without a manual backup, clearing app data or uninstalling still removes local memory and voice profiles. The Android Keystore key is never exported.

### Speech input and playback

- The default speech-input path is a dedicated local sherpa-onnx 2.0.3 runtime using multilingual Whisper tiny INT8; it does not depend on Android's cloud/system speech provider.
- The approximately 116.2 MB model is downloaded on first use. Interrupted downloads can resume only when the server returns a matching HTTP 206 `Content-Range`; servers that ignore range requests cause a clean restart. The completed archive is verified against the pinned upstream checksum manifest before extraction; only the three required regular files are extracted, and publication uses a staging directory with rollback.
- Model files live in app-private storage. After the model is installed, microphone capture and recognition can run without a network connection.
- Capture uses mono 16 kHz PCM in bounded memory, with a 90-second maximum and no plaintext recording file. Energy-based VAD trims long silence and divides speech into bounded segments.
- Recognition modes are Auto Chinese/Italian, Chinese-only and Italian-only. Auto mode detects a language independently for each segment; this is a practical mixed-language strategy, **not a guarantee of word-level code-switch accuracy inside one uninterrupted segment**.
- Results are inserted into the input field for review; the app does not automatically send unverified transcription to the chat model.
- The offline runtime and UI are integrated in code, but recognition accuracy, cold-start time, thermal behavior and true airplane-mode operation still require a test on the ROG Phone 7 before this feature can be marked accepted.
- Text replies can be read with Android system TTS.
- Optional sentence-segment streaming playback is available. Latency and playback quality depend on the phone and installed TTS voice.

### Voice reference profiles and cloning runtime

- Three independent profiles: Chinese (`zh`), Italian (`it`), and mixed (`mix`).
- Voice-clone reference audio is imported through Android's document picker; the app does not record voice-cloning samples. Imported audio is limited to 5 minutes and 100 MB per language profile.
- Local MediaCodec decoding, mono conversion, resampling, voice-activity analysis, and quality scoring prepare a reference segment.
- The reference sent to the speaker encoder is capped at **60 seconds** and converted to 16 kHz mono PCM WAV. The five-minute source is never sent whole to the encoder.
- TEN VAD is downloaded as a pinned ARM64 native library on first use and checked against its expected Git blob hash. If unavailable, the app falls back to energy-based activity detection.
- The speaker encoder, ZONOS3 backbone and Keep2 decoder are pinned to source revision d78708d60375ab377501bad854bfe111b0b28d63, with independent SHA-256 pins and exact expected file sizes.
- The native-enabled ARM64 Debug build includes ZONOS3-Mini speaker-encoder/TTS JNI and GGML runtime libraries. Mandarin (cmn) and Italian (it) text normalization use the pinned upstream ZONOS3 normalizer before synthesis; mixed-script segments preserve both scripts without forcing one grammar.
- A successful native build proves that the JNI libraries were compiled and packaged; it does **not** prove that voice cloning or synthesis works on the phone. Native library loading, model assets, voice similarity, Chinese/Italian pronunciation, and thermal/memory behavior still require physical-device verification.
- Voice cloning is only for the user's own voice or a voice for which explicit permission has been obtained.
- Imported voice source audio, prepared reference audio, and speaker embeddings are encrypted at rest with AES-256-GCM using a non-exportable Android Keystore key. Profile (`zh` / `it` / `mix`) and asset kind are authenticated as additional data. Temporary plaintext exists only while decoding/preparing/extracting and is deleted in `finally` cleanup; this is app-level protection, not a guarantee against a compromised/rooted device.

### Streaming and cancellation

- Text responses are streamed into the UI.
- Optional sentence-aware TTS playback segments Italian abbreviations and decimal numbers to reduce unnatural splits.
- The Stop control stops audio playback immediately, cancels queued chat/manual-TTS requests when present, calls LiteRT-LM `Conversation.cancelProcess()` for the active generation, suppresses late chunks, and rebuilds the conversation before the next turn. Cancellation timing and native resource release still require device-level stress testing.
- The device performance snapshot reports process PSS, native and Java heap, available system RAM/low-memory status, thermal state, active resource task and lease age, queue depth, oldest queued task and its wait time. A lease held longer than 120 seconds is flagged for investigation; the scheduler deliberately does not force-release an active lease because the underlying JNI/native work may still be running. This is an instantaneous diagnostic, not a continuous profiler.

### Device resource scheduling

- A process-wide gate protects memory-intensive local inference and native voice work; it does not pretend that the phone can safely run every model concurrently.
- Interactive work is queued instead of being silently dropped when the gate is occupied. Priority is initial chat-model load (when required), chat, offline ASR, manual TTS, then exclusive maintenance; requests of equal priority are FIFO.
- The wait queue is bounded to 16 requests. A queued request expires after 120 seconds, and callers receive a rejection callback rather than retaining stale work indefinitely.
- Chat, offline ASR, manual cloned TTS and system-TTS batches, and initial chat-model loading use queued admission. The Stop control can cancel queued chat/TTS work, ASR waiting has an explicit cancel action, and Activity destruction cancels pending requests and releases any lease already reserved for that Activity.
- The fast `tryAcquire` path remains for short maintenance operations that should fail fast. It cannot jump ahead of already queued interactive work. Long-held leases are now observable through elapsed-time diagnostics; no unsafe automatic lease reclamation is attempted.
- Whisper stays warm for up to 60 seconds while the app remains foregrounded, then its native runtime is evicted; it is closed immediately before handing the lease to a non-ASR waiter or when the app backgrounds. Chat and ZONOS3 TTS are mutually exclusive long-lived residents: loading either unloads the other, and speaker-encoder extraction unloads chat, TTS and Whisper before loading its transient encoder. Whisper may temporarily coexist with one primary runtime, but the app no longer intentionally retains chat + ASR + TTS together. Switching between chat and cloned speech therefore incurs a reload. This is serialized admission, not parallel inference; actual peak memory, token latency and thermal behavior still need measurement on the ROG Phone 7.
- After a pinned SHA-256 check, the chat model, speaker encoder and TTS assets reuse a small file-fingerprint marker on later launches; Whisper stores verified file stamps in its model manifest. A changed size or modification time triggers a new full checksum.
- Five-minute voice-reference preprocessing streams PCM16 from disk through VAD and resampling instead of allocating full-recording arrays. Cloned playback uses a fixed-size PCM scratch buffer, and bilingual memory retrieval retains only bounded query-term statistics.

## Privacy and network behavior

- Model inference and encrypted memory are designed to run on-device after required model/assets are downloaded.
- Initial model weights, TTS/model assets, and the optional TEN VAD native library require network access.
- Offline speech recognition is local after the Whisper model is downloaded. Initial model download requires network access; the app's offline ASR path does not send microphone audio to a recognition provider.
- Conversation memory and voice source/prepared/embedding files are encrypted at rest using Android Keystore. Short-lived plaintext working files are created only during local audio preparation and native inference, then removed.
- No cloud memory synchronization or plaintext on-disk search index is implemented.
- Android backup is disabled. Uninstalling or clearing app data removes local memory and voice profiles.

## Build and validation

- Android APK validation runs only on explicit `workflow_dispatch` or after a `release-ready` PR is merged into `main`. Intermediate integration-branch pushes and ordinary PR updates do not consume build runners; reserve the standard and ARM64 builds until functionality and UI integration are ready.
- `android-native-jni.yml` is also manually dispatched after the integrated release is merged. It produces the integrated ARM64 JNI/TTS Debug APK, runs JVM unit tests, verifies the packaged AArch64 library and publishes a SHA-256 checksum.
- The ZONOS3 feasibility probe remains manual-only because it is an exploratory build, not a release gate.
- The standard Android workflow runs JVM unit tests and builds a basic Debug APK. It does **not** package the ZONOS3 JNI library, so it is not the complete voice-cloning test artifact.
- The native Android workflow builds the ARM64 JNI/TTS-enabled Debug APK against pinned ZONOS3 source and text-normalizer revisions. This is the intended integrated test artifact for the ROG Phone 7.
- The API 34 instrumentation job is part of the standard Android workflow and is only run when that workflow is manually dispatched. It covers Android Keystore-backed memory and voice encryption, migration, authentication/tampering, portable backup/restore and recovery paths.
- No post-merge build, unit-test run, emulator run, or phone acceptance run is claimed for the current `main` commit. The user has chosen to reserve workflow capacity and perform initial smoke testing directly on the phone without downloading or running models.
- A successful build or instrumentation run still does not replace audio hardware, native runtime, model quality, offline behavior, or performance testing on the ROG Phone 7.
- Debug artifacts are for testing and are not signed production releases. A controlled signing key is required for a production release.
- GitHub-hosted Debug APK signing keys are ephemeral between workflow runs. A later APK may not install as an in-place update over an earlier one; back up portable memory and voice data before uninstalling, because uninstalling clears app-private data.
- The repository does not currently include the Gradle wrapper. A local computer build therefore requires Android SDK/NDK as applicable, JDK 17, Gradle 8.9, and the native workflow's pinned Rust/NDK prerequisites.
- For a Linux-hosted local build of the complete native-enabled APK without GitHub Actions, run `bash scripts/build-native-debug.sh`. It reproduces the pinned ZONOS3/Rust/NDK steps and prints the APK SHA-256; it compiles code only and does not download or execute model weights.

## Next P0/P1 work

The target is to complete and verify all P0 and P1 items, not just produce a compiling APK. The local bilingual ASR path, portable encrypted backup path, BM25 + saved-vocabulary query expansion, language-aware TTS normalization, text-based Italian expression practice, learner-confirmed grammar-correction history, encrypted restore-recovery journal and bounded priority resource scheduler are implemented in code. Whisper retains its foreground idle-eviction window; chat and ZONOS3 TTS follow an explicit mutually-exclusive residency policy, while speaker-encoder extraction unloads chat, TTS and Whisper first. Switching between chat and cloned speech requires reloading the selected runtime. The model inventory now distinguishes active transfers, active verification, retained/resumable Whisper data, verified assets, pending verification and missing models; it displays pinned source revisions and SHA-256 fingerprints. The ZONOS3 two-file flow distinguishes an active peer download from a cancelled/missing peer and offers the correct retry action. Chat, speaker-encoder and ZONOS3 cancellation preserve task tracking on DownloadManager errors, while Whisper supports validated HTTP byte-range resume and partial-data retention. Chat and voice workflows now handle memory exhaustion by releasing native resources rather than launching another allocation-heavy fallback. Voice and portable-backup crypto buffers are wiped, and interrupted plaintext voice/backup work is cleaned at process startup. Native speech uses bounded language-aware chunks (shorter CJK segments) in both streaming and manual playback, with per-segment system-TTS fallback. Remaining P0/P1 acceptance work is: latest-head Gradle/CI and emulator tests after the integrated release is merged; physical ROG Phone 7 testing for ASR/TTS/voice similarity, cold-start, resident-model memory, heat and battery; measurement-driven memory policy refinement if needed; explicit user-controlled pause/resume for DownloadManager transfers (currently system-managed pause/resume plus cancel/restart, while Whisper has byte-range resume); continuous CPU/battery profiling and target-device cancellation stress testing; optional vector retrieval only after an ARM64-compatible tokenizer/model is proven; and modularization/accessibility review.

See:
- [Bilingual ASR v1 design](docs/superpowers/specs/2026-11-27-bilingual-asr-v1-design.md)
- [Bilingual ASR v1 implementation plan](docs/superpowers/plans/2026-11-27-bilingual-asr-v1-plan.md)

## Main documentation

- [Development rules and accelerated validation workflow](DEVELOPMENT_RULES.md)

- [Streaming, memory and latency](STREAMING_MEMORY_STAGE17.md)
- [Voice cloning architecture](VOICE_CLONING_ARCHITECTURE.md)
- [TEN VAD integration](STAGE21_TEN_VAD.md)
- [Audio reference preparation](STAGE20_AUDIO_REFERENCE_QUALITY.md)
- [Phone-local smoke test (Chinese, no model inference)](docs/PHONE_LOCAL_SMOKE_TEST_zh-CN.md)
- [Final audit checklist](FINAL_AUDIT_CHECKLIST.md)
- [Italian learning mode](ITALIAN_LEARNING_MODE_STAGE26.md)
- [Local memory v2 design](docs/superpowers/specs/2026-11-27-local-memory-v2-design.md)
- [Local memory v2 implementation plan](docs/superpowers/plans/2026-11-27-local-memory-v2-plan.md)
- [Resource scheduler v1 design](docs/superpowers/specs/2026-11-28-resource-scheduler-v1-design.md)
- [Resource scheduler v1 implementation plan](docs/superpowers/plans/2026-11-28-resource-scheduler-v1-plan.md)
- [P0/P1 final delivery roadmap](docs/superpowers/plans/2026-11-27-final-delivery-roadmap.md)
