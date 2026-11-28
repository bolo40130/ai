# Resource scheduler v1 — implementation checklist

## Completed in code

- [x] Replace the fail-fast-only gate with a single-owner priority scheduler.
- [x] Keep token-protected, idempotent leases.
- [x] Add a bounded 16-request queue with FIFO ordering inside priority.
- [x] Add 120-second default wait timeout and caller rejection notification.
- [x] Cancel scheduled timeout tasks on successful lease handoff and cover that path in tests.
- [x] Add pending-request cancellation and timeout-task cleanup.
- [x] Prevent fast-path acquisition from bypassing queued work.
- [x] Release a lease if a grant callback throws.
- [x] Queue chat, offline ASR, manual cloned/system TTS, and initial chat-model loading.
- [x] Give prerequisite model loading priority ahead of chat, followed by ASR and TTS.
- [x] Release the warm Whisper native runtime before handing the lease to a non-ASR waiter.
- [x] Serialize Whisper teardown across recognition completion, backgrounding, model deletion and Activity destruction.
- [x] Expand the device snapshot with PSS, native/Java heap, available system RAM, thermal state, active task and queue depth.
- [x] Expose active lease age and oldest queued task/wait time; flag leases held for 120 seconds for investigation without force-releasing possibly active native work.
- [x] Add JVM coverage for active lease age and queue-wait diagnostics.
- [x] Test the scheduler signal used to decide when Whisper should be evicted.
- [x] Cancel pending work on Activity destruction.
- [x] Add explicit ASR cancel-while-waiting behavior.
- [x] Let Stop cancel queued chat and manual-TTS work, including grant-to-main-thread handoff.
- [x] Preserve the queued chat message while the user continues editing the input field.
- [x] Release chat ownership after the prior turn's main-thread state is finalized.
- [x] Add JVM tests for priority, FIFO, cancellation, timeout, queue bounds, concurrent admission and failure cleanup.
- [x] Compile and execute the scheduler test methods with a local Kotlin/JVM harness; repository Gradle/Android tasks remain pending.
- [x] Persist file fingerprints after full SHA-256 verification for the chat model, speaker encoder and TTS assets; cache ASR model file stamps in its verification manifest to avoid repeated multi-hundred-megabyte hashing.
- [x] Keep Whisper warm for a short 60-second foreground idle window, then evict its native runtime; evict immediately when another task is waiting or the app backgrounds.
- [x] Stream PCM16 file reads, VAD resampling and selected-window resampling so five-minute voice imports do not allocate full-recording or full-minute sample arrays.
- [x] Use a fixed-size PCM16 scratch buffer for cloned-audio playback instead of a second full-length waveform copy.
- [x] Bound bilingual memory retrieval to query-term frequency statistics, lazily tokenize Chinese bigrams and cap each retrieval query at 96 unique terms.
- [x] Clear temporary microphone, VAD, ASR, TTS and speaker-embedding buffers on completion, cancellation and failure paths.
- [x] Preserve typed chat text when the local model is not yet ready instead of clearing an unsent message.
- [x] Publish native TTS readiness before releasing its resource lease, preventing a queued speech request from incorrectly falling back to system TTS during the load callback race.
- [x] Unload partially initialized speaker/TTS native runtimes on failure and clear extracted speaker-embedding arrays and serialization bytes on every exit path.
- [x] Remove invalid TTS asset files before calculating redownload storage requirements.
- [x] Perform a source-only diff review; no whitespace errors or unfinished implementation placeholders remain.

## Validation environment note

The latest recorded Actions attempts on the prior PR head completed as failures but exposed no job steps or downloadable job logs; the combined status endpoint returned no status checks. These records do not establish a Gradle/source-code failure. This does not establish a Gradle/source-code failure. Workflow reruns are deferred until Actions capacity/budget is available. During this repair, no new workflow, emulator, Gradle build or test run was started, to avoid consuming the limited Actions budget. The added diagnostics tests are source changes only and have not yet been executed.

## Still required before merge

- [ ] Run Gradle JVM unit tests on the final branch head.
- [ ] Build standard Debug APK.
- [ ] Run API 34 Android instrumentation tests.
- [ ] Build native-enabled ARM64 Debug APK.
- [ ] Review all resulting logs and artifacts; do not treat a workflow that fails before runner allocation as a source-code test result.
- [ ] Install on ROG Phone 7 and test repeated chat/ASR/TTS transitions, queue cancellation, screen rotation/backgrounding and Activity teardown.
- [ ] Measure PSS/native heap and first-token/ASR/TTS latency with warm and cold runtimes.
- [ ] Measure the ASR cold-load tradeoff and decide from device data whether TTS runtime eviction is needed.
- [ ] Perform final diff, privacy, lifecycle, error-path and merge-conflict review.
- [ ] Merge only after required checks are green and device-specific limitations are recorded.
