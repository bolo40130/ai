# Local Offline Voice Performance — Branch `perf/local-offline-voice-v1`

Status: local-only, additive-first engineering branch. **No APK was built or signed, no
device install was triggered, no push/PR/merge was performed.** This machine has no Android
SDK, Gradle, kotlinc or emulator; the Kotlin sources and pure-JVM unit tests were verified by
careful source review only. **Tests were not executed in this environment.**

The 2–3 second response class for offline Italian Q&A/translation remains a **target and an
untested hypothesis**. No real-device baseline, TTFT distribution, memory/thermal profile or
A/B benchmark exists yet. Every performance statement below is a measurement plan, not a
measured result.

## Scope preserved (unchanged by this branch)

- LiteRT-LM Android `com.google.ai.edge.litertlm:litertlm-android:0.18.0`; Qwen3-0.6B INT8
  (~614 MB); GPU preferred with CPU fallback; sherpa-onnx 2.0.3 Whisper Tiny INT8 ASR;
  ZONOS3-Mini clone-only TTS; 192-dim speaker embedding; Chinese and Italian voice profiles
  kept isolated.
- `ThinkingConfig(enableThinking = false)`, `maxOutputToken`, system prompt, Conversation
  rebuild on cancel, cancel/cleanup/fail-closed behavior, conversation continuity, Italian
  teaching quality (level adaptation, vocabulary capture, memory context, output budgets).
- No cloud/online dependency added; no recording, embedding or learning data uploaded.
- No on-device model enlarged or swapped; no system/platform TTS fallback introduced; cloned
  voice preserved.
- Residency: no new resident or second-tier model; existing advisor/residency/gate checks and
  fail-closed memory/thermal decisions are reused unchanged.

---

## 1. Per-file change list

### Main sources (`app/src/main/java/com/personalassistant/ai/`)

| File | What changed | Why | Risk | How to revert |
|---|---|---|---|---|
| `LocalModelEngine.kt` | `ModelPerformanceMetrics` extended additively with Stage 0 milestone, heap/native-heap, memory, thermal and throughput-basis fields; existing field names, meaning and units untouched. A `PerformanceTimeline` records worker-start, first-chunk and generation-done marks; Java heap and native-heap peaks are sampled alongside the existing PSS peak path. `sendStreaming` gains two optional nullable `ModelDeviceSnapshot` parameters (`snapshotStart`, `snapshotEnd`) with null defaults. Throughput delegates to `ThroughputPolicy`; candidate order comes from `LocalBackendPolicy`. | Stage 0 instrumentation; honest char-vs-token labeling; keep all existing consumers compiling (named-arg construction only). | Low. New fields default to null; no existing field was renamed or removed; PSS peak sampling, worker mutex, cancel rebuild and callback contract unchanged. Snapshot-dependent fields stay null when no snapshot is supplied. | Revert the engine commit hunk; remove the new helper files in this table. Defaults restore the prior metrics shape and call sites. |
| `PerformanceTimeline.kt` *(new)* | Pure JVM `PerformanceTimeline` with injected clock; milestone marks, non-negative clamped deltas, missing-milestone → null. Holds `ThroughputPolicy`: characters-per-second proxy, optional token-per-second derivation, basis labels and validation. | Testable milestone math and throughput honesty without Android `SystemClock`; unit tests cover null/missing, cancel and error paths. | None to native runtime; no Android import. | Delete file. |
| `LocalBackendPolicy.kt` *(new)* | Pure JVM candidate order GPU→CPU, label/next-candidate helpers, fallback vs non-retryable decision delegated to the existing `ModelLoadFailurePolicy`, and a documented list of unavailable delegates. | Stage 1 policy; ordering and failure classification unit-tested; keeps no LiteRT-LM import so the policy runs on the plain JVM. | None; engine still maps a label to `Backend.GPU()`/`Backend.CPU()` at load time. | Delete file; remove the `LocalBackendPolicy` reference in the metrics construction. |
| `OrderedBoundedQueue.kt` *(new)* | Generic bounded FIFO queue with sequence order, epoch tagging, stale-epoch discard on poll, capacity-reject backpressure, clear and size diagnostics. | Shared bounded conduit for Stage 2 TTS segment handoff and Stage 3 ASR segment queue; no unbounded text/PCM cache. | None to native audio; capacity rejects preserve backpressure semantics. | Delete file; the two pipeline files no longer compile if removed together with them. |
| `VoiceSegmentPipeline.kt` *(new)* | `TtsSegment` record (segment number, language tag, text, epoch, boundary-ready and synth/playback anchors) and `VoiceSegmentOrder.plan`, which preserves `VoiceLanguageSegmenter` fragment order and drops blank fragments. | Stage 2 ordered-segment plan and per-segment timing anchors for a future synth/playback worker split; order and embedding isolation preserved at orchestration layer. | None to native synthesis, model paths, validation, runtime load or embedding wipe. | Delete file. |
| `AsrSegmentPipeline.kt` *(new)* | `AsrSegment` record (segment number, source sample range, epoch, enqueue/decode anchors, transcript), `AsrSegmentOrder.plan`, cancel-between-segments `proceed()` guard, and a `stitch()` that delegates unchanged to `OfflineSpeechChunker.stitch`. | Stage 3 ordered recognition queue metadata and testable cancel policy; decode remains serialized and native; no partial transcript reaches generation. | None to recorder capture, Whisper recognizer or chunker ranges. | Delete file. |
| `ConversationPrepPolicy.kt` *(new)* | Classifies prep steps as safe to overlap remaining ASR versus transcript-dependent (prompt assembly, model streaming send, vocabulary capture). | Stage 3 ordering rule enforced in a pure testable policy; gate leases are not bypassed by this policy. | None; it decides order only, acquires no lease. | Delete file. |

### Test sources (`app/src/test/java/com/personalassistant/ai/`)

| File | Covers |
|---|---|
| `PerformanceTimelineTest.kt` | Queue-wait math; missing milestone → null; negative elapsed clamped to 0; repeated mark keeps first time; first-chunk-to-done requires both marks. |
| `ThroughputPolicyTest.kt` | Char proxy formula and explicit "not token/s" label; token throughput null without token usage; token derivation only when count exposed; basis validation. |
| `ModelPerformanceMetricsTest.kt` | Default char proxy basis with no token usage; explicit token count enables token throughput without changing char proxy; retained existing field names/units; Stage 0 optional samples default to null so cancel/error/destroy paths stay safe. |
| `LocalBackendPolicyTest.kt` | GPU→CPU order; next-candidate advancement and end after CPU; ordinary init exception fallback allowed; linkage/native/fatal errors non-retryable; unavailable delegates documented. |
| `OrderedBoundedQueueTest.kt` | FIFO order; full-queue reject/backpressure; stale epoch head discard; discard stale only; clear; capacity validation. |
| `VoiceSegmentPipelineTest.kt` | zh/it fragment order preserved and numbered; blank fragments dropped; anchors report zero until both endpoints recorded; queue preserves segment order. |
| `AsrSegmentPipelineTest.kt` | Range order and numbering; empty range list; proceed guard under cancel; cancelled loop stops before later segment transcript; stitch reuses chunker rules; transcript/decode-duration anchors; stale epoch discard. |
| `ConversationPrepPolicyTest.kt` | Ready-data prep may overlap ASR; transcript-dependent steps remain blocked; blocked list contains every dependent step. |

### Not modified by this branch

`OfflineAsrRecorder.kt` (capture layer), `OfflineWhisperEngine.kt` decode synchronization and
stream create/release, `OfflineSpeechChunker.kt` ranges and `stitch`, `SpeechSegmenter.kt`,
`VoiceLanguageSegmenter.kt`, `SpeechSequenceGate.kt`, `RuntimeResidencyPolicy.kt`,
`ModelPerformanceAdvisor.kt`, `AppWorkGate.kt`, `NativeVoiceEngine.kt`, `TtsModelStore.kt`,
and all model file paths/validation/embedding handling. `MainActivity.kt` chat, ASR
orchestration, segment synthesis/playback, snapshots and metrics display are unchanged in this
commit wave; the device-orchestration wiring described in Sections 4 and 5 remains a gated
on-device step.

---

## 2. Metric field dictionary

### 2.1 New Stage 0 fields (additive; all nullable unless stated)

| Field | Definition | Unit | Source milestone / source | Caveat |
|---|---|---|---|---|
| `requestQueuedAtMs` | Elapsed-realtime timestamp when the request entered the model worker. | ms (elapsedRealtime) | `PerformanceTimeline.REQUEST_QUEUED`; defaults to worker start when no earlier request timestamp exists | Null only if the turn never reached the worker; wall-clock timestamp, not a duration. |
| `workerStartedAtMs` | Timestamp the single worker begins active generation setup. | ms (elapsedRealtime) | `PerformanceTimeline.Milestone.WORKER_START` | Distinct from queue admission; queue wait is derived by the existing `workerQueueWaitMs`/`queueAndContextMs` fields. |
| `generationDoneAtMs` | Timestamp the terminal callback (`onDone`) completed and metrics were assembled. | ms (elapsedRealtime) | `PerformanceTimeline.Milestone.GENERATION_DONE` | Absent on cancel/error paths that do not reach normal completion; do not derive total latency from it on those paths. |
| `heapUsedKb` | Java heap used at metrics assembly. | KiB | `Runtime.totalMemory() − freeMemory()`, end of turn | Java heap only; does not describe native or model asset memory. |
| `heapPeakKb` | Largest Java-heap sample retained through the turn. | KiB | Sampled on the existing PSS cadence and at finish | Coarse periodic sampling; between-sample peaks are not captured. |
| `nativeHeapKb` | Native heap allocated at finish. | KiB | `Debug.getNativeHeapAllocatedSize() / 1024` (device-only API) | Null when the sample cannot be read; unavailable on plain JVM tests. |
| `nativeHeapPeakKb` | Largest native-heap sample retained through the turn. | KiB | Same native heap source, peak tracked like PSS peak | Periodic sample only; device-only. |
| `availableMemoryMbStart` | Approximate available memory at turn start. | MB | `ModelDeviceSnapshot.availableMemoryMb`, supplied via `snapshotStart` | Null until MainActivity supplies the snapshot; engine does not read `ActivityManager` itself. |
| `availableMemoryMbEnd` | Approximate available memory at turn end. | MB | `ModelDeviceSnapshot.availableMemoryMb`, `snapshotEnd` | Same caveat as start. |
| `lowMemoryStart` | Low-memory flag at turn start. | Boolean | `ModelDeviceSnapshot.lowMemory`, `snapshotStart` | Policy classification from the existing advisor snapshot. |
| `lowMemoryEnd` | Low-memory flag at turn end. | Boolean | `ModelDeviceSnapshot.lowMemory`, `snapshotEnd` | Same. |
| `thermalStatusStart` | Thermal status code at turn start. | Integer (platform thermal enum code) | `ModelDeviceSnapshot.thermalStatus`, `snapshotStart` | Platform code; decode to readable state on device before display. |
| `thermalStatusEnd` | Thermal status code at turn end. | Integer | `ModelDeviceSnapshot.thermalStatus`, `snapshotEnd` | Same. |
| `tokenCount` | Real token usage when a real runtime API supplies it; otherwise null. | tokens | The 0.18.0 callbacks (`MessageCallback.onMessage/onDone/onError`, `ResponseCallback.onNext/onDone/onError`) carry no usage/finish-reason metadata. Token totals are available only from `Conversation.getTokenCount(): Int` (cumulative KV-cache total, no prompt/completion split) or the experimental `Conversation.getBenchmarkInfo(): BenchmarkInfo`, gated by `ExperimentalFlags.enableBenchmark`. | Must not be fabricated from character count; any future token basis must read one of those real APIs. |
| `throughputBasis` | `character_per_second` or `token_per_second`. | enum string | `ThroughputPolicy` | Char/s remains the default proxy and must never be relabeled as token/s; a future token basis may use `getTokenCount()` or enabled `getBenchmarkInfo()` only. |
| `backendCandidateOrder` | Ordered backend labels attempted for the turn. | string list | `LocalBackendPolicy.candidateOrder()` | Static policy order; records attempted policy, not a per-run success log. |
| `backendFailureReason` | Candidate failure classification when a backend fell back or aborted. | string, nullable | Reserved; populated by a future device wiring step | Null on a successful first-candidate load. |

Derived getters on the metrics object:

| Getter | Definition | Unit | Caveat |
|---|---|---|---|
| `tokensPerSecond` | Tokens / second; null unless `tokenCount` is a positive number. | token/s | Not computed on the char-proxy path. |
| `hasTokenUsage` | True only when a positive token count was available. | Boolean | Drives whether token throughput may be displayed. |

### 2.2 Retained existing fields — unchanged in name, meaning and unit

`timeToFirstChunkMs`, `totalMs`, `chunkCount`, `characterCount`, `processPssKb`,
`processPssDeltaKb`, `peakProcessPssKb`, `queueAndContextMs`, `inferenceTimeToFirstChunkMs`,
`memoryPreparationMs`, `workerQueueWaitMs`, `backendName`, `modelLoadMs`, `promptCharacterCount`,
and the derived `charactersPerSecond`. The existing PSS peak sampling path is intact; new heap
and native-heap sampling run alongside it and do not replace it.

---

## 3. Real-device measurement template (to be executed on ROG Phone 7, Snapdragon 8 Gen 2)

Environment record (every report row): device model, SoC, Android version, LiteRT-LM version
`0.18.0`, model file name + SHA-256 checksum, ASR model file/checksum, TTS backbone/decoder
file checksums, available free memory before the run, backend in use, app version/build.

### 3.1 Prompt set (fixed, frozen across rounds)

- 5 Italian Q&A turns across restaurant-work topics at A1/A2/B1; 5 Italian→Chinese translation
  turns; 5 Chinese→Italian turns; 2 mixed-language follow-up turns. Prompts are stored verbatim;
  no wording changes between cold and warm rounds.

### 3.2 Rounds

- **Cold start**: app process killed before each round; 5 rounds.
- **Warm repeat**: process kept alive; 10 consecutive rounds after warm-up rounds excluded.
- Record median and p95 for every latency/throughput/memory field; do not report means alone.

### 3.3 Per-turn recorded metrics

| Metric | Definition | Unit |
|---|---|---|
| TTFT (`timeToFirstChunkMs`) | Worker start to first streamed model chunk. | ms |
| End-to-end latency | Request queue admission to generation done. | ms |
| Char throughput | Characters / second over generation; label `char/s (proxy)`. Char/s stays the default proxy on the callback text path. | char/s |
| Token throughput | Only from a real API: cumulative `Conversation.getTokenCount()` or enabled experimental `getBenchmarkInfo()`; otherwise leave null and do not estimate from characters. | token/s |
| PSS end, PSS delta, PSS peak | Existing process PSS path, unchanged. | KiB |
| Java heap end / peak | New Stage 0 heap samples. | KiB |
| Native heap end / peak | New Stage 0 native heap samples. | KiB |
| Available memory start/end, low-memory start/end | Snapshot-fed memory state. | MB / Boolean |
| Thermal status start/end | Platform thermal enum at both ends; readable state decoded on device. | enum code |
| TTS first-segment PCM ready time | Boundary-ready to first segment PCM synthesized. | ms |
| TTS first-segment playback time | First PCM ready to first audio frame played. | ms |
| Total TTS playback | First playback start to last segment playback end. | ms |
| Segment anchors | Per segment: boundary-ready, synth start/end, playback start/end, segment number, language tag. | ms |

### 3.4 Quality / subjective fields (separate from performance numbers)

Recorded per turn and never averaged into latency: timbre consistency against the cloned voice,
pronunciation correctness (Italian and Chinese), fragment continuity and order, embedding
isolation between zh and it profiles, no dropped/duplicated segment, cancel behavior, and
continuity after cancellation.

### 3.5 Failure-closed observations

Record any GPU→CPU fallback, native/linkage failure, memory-pressure eviction decision, thermal
throttle event, queue backpressure stall, and whether pending PCM/segments were discarded on
epoch switch.

---

## 4. Adoption and rejection criteria

A change defaults to **adopt-on-device** only when all conditions below hold; otherwise it stays
flagged as rejected or unproven and remains documented as a negative result rather than deleted.

| Optimization | Adopt when (device evidence) | Reject / rollback when |
|---|---|---|
| Stage 0 milestone + heap/native-heap instrumentation | TTFT and throughput do not regress; added sampling overhead is below the measurement noise floor; cancel/error/destroy paths emit safe nulls; fields display correctly. | Sampling measurably slows generation; field labels misreport char as token; any crash on cancel or Activity destroy. |
| Backend candidate policy GPU→CPU | GPU then CPU fallback order behaves as before; retryable init failure falls back; linkage/native/fatal error does not retry; partial candidate is closed before the next attempt; no memory leak across fallback. | TTFT or memory worsens on CPU fallback; fatal errors are retried and crash; a candidate leaks native resources. |
| Stage 2 ordered synth/playback queue | Segment order and zh/it fragment order preserved; embedding isolation verified; bounded queue backpressure behaves like the prior paced path; first-segment playback latency improves without total playback regression; epoch switch discards pending PCM cleanly. | Reordering, mixed embeddings, audio gaps/overlap, unbounded queue growth, or synthesis failure no longer aborts only this utterance while the text reply still completes. |
| Stage 3 ordered ASR segment queue + safe prep overlap | Segment order preserved; stitch wording unchanged; decode still serial; cancel between segments releases correctly; no generation runs on a partial transcript; prep overlap does not touch prompt assembly/send/vocabulary capture; ASR and memory/thermal stay within thresholds. | Any partial-transcript generation, range/transcript misalignment, recorder lifecycle regression, or lease bypass. |

Unproven experiments: kept in the repository history and listed in this document with the
measured or missing evidence; they are not removed to hide a negative result.

### 4.1 Device-orchestration wiring still pending

The pure queue, segment, policy and timeline primitives are in place. The following remain
device-side changes that this branch does not compile-verify: splitting the MainActivity single
paced speech worker into a synthesis worker and a playback worker over the bounded queue;
feeding `snapshotStart`/`snapshotEnd` into `sendStreaming`; wiring ASR segments through the
ordered queue in the orchestration layer; and applying the safe-prep overlap from
`ConversationPrepPolicy`. Each must be validated on device against the criteria above before
adoption.

Additive follow-up policy files (scope frozen in `docs/PERF_SCOPE_FREEZE_V1.md`) likewise remain
pending device-orchestration wiring: `SpeakerReferencePolicy.kt` (multi-clip reference selection
and equal-weight aggregation), `VoiceExtractionSpeedPolicy.kt` (extraction stage order, prepared-
reference skip rule, stage/overall budgets and buffer reuse hints), and `VoiceOutputControlPolicy.kt`
(sanitized speech-rate and pitch control). They are pure JVM decisions only; the vault-to-policy
reference list, native extraction worker timers, generation-marker reuse check, and TTS control
hand-off are gated on-device steps covered by that document's Section 4.

---

## 5. No-go log and device-only gates

### 5.1 Backend / delegate no-go at LiteRT-LM 0.18.0

Verified against the real source imports and usages: the only `Backend` references in main
sources are `Backend.GPU()` and `Backend.CPU()` inside `LocalModelEngine.tryLoad`. The 0.18.0
API also exposes an `NPU` wrapper and a `GOOGLE_TENSOR` variant, but this branch instantiates
neither; GPU then CPU remain the active candidates. No delegate class, dependency or SDK entry
for the following exists in this baseline:

| Delegate | Reason it is a no-go on this branch |
|---|---|
| NNAPI | No NNAPI delegate, enum value, builder or config switch appears in the 0.18.0 Kotlin API; `BackendType` lists only CPU/GPU/NPU. Operator coverage for Qwen3-0.6B INT8 is unverified, and no NNAPI `EngineConfig` backend is constructed. |
| NPU | The NPU wrapper backend exists in the 0.18.0 API (`Backend.NPU(nativeLibraryDir: String = "")`), but on this Snapdragon 8 Gen2 baseline no vendor NPU native library dir is bundled or verified, `ModelInfo.supportedBackends` has not been probed for NPU, and Qwen3-0.6B INT8 operator coverage on the NPU is unverified. NPU therefore remains off and a non-active candidate; no NPU `Engine` is built. |
| QNN | There is no direct QNN delegate object or constructor in the 0.18.0 Kotlin API; Qualcomm appears only through the `NpuBrand.QUALCOMM` metadata label. QNN SDK model conversion, ABI, runtime packaging and licensing are a separate heavy project and are not referenced as a dependency here. |
| HTP | There is no Hexagon Tensor Processor (HTP) delegate object or constructor in the 0.18.0 Kotlin API; it would require QNN/HTP runtime support and verified operator coverage, neither of which exists on this baseline, so execution stays fail-closed to GPU then CPU. |

No Qualcomm SDK integration, forced delegate or invented class name was added.

### 5.2 Confirmed 0.18.0 API constraints (verified by bytecode + tagged source)

Source register: E1 Maven AAR, E4 tagged source root, E5 `Config.kt`, E6 `Engine.kt`,
E7 `Conversation.kt`, E10 `ModelInfo.kt`, E12 `Benchmark.kt`.

- **Backend variants** — `Backend.CPU(threadCount: Int? = null, deprecated numOfThreads)`,
  `Backend.GPU()`, `Backend.NPU(nativeLibraryDir: String = "")`,
  `Backend.GOOGLE_TENSOR()`; `BackendType` = CPU/GPU/NPU. There is no NNAPI delegate
  class/enum and no QNN/HTP delegate constructor. Sources: E1, E4, E5, E10.
  - E1: https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/0.18.0/litertlm-android-0.18.0.aar
  - E4: https://github.com/google-ai-edge/LiteRT-LM/tree/v0.18.0/kotlin/java/com/google/ai/edge/litertlm
  - E5: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Config.kt
  - E10: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/ModelInfo.kt
- **EngineConfig** — fields: `modelPath`, `backend`, `visionBackend`, `audioBackend`,
  `maxNumTokens`, `maxNumImages`, `cacheDir`, `activationDataType`. There is no thread-count
  field on the config; threads live only on `Backend.CPU.threadCount`. `maxNumTokens` is KV-cache
  capacity (input + output tokens). `cacheDir` is a filesystem cache (`":nocache"` disables it);
  there is no prompt/prefix KV-persistence setting. Source: E5, E6.
  - E6: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Engine.kt
- **Callbacks carry no usage metadata** — `MessageCallback.onMessage/onDone/onError` and
  `ResponseCallback.onNext/onDone/onError` deliver no token, usage or finish-reason data. Token
  counts are available only from `Conversation.getTokenCount(): Int` (cumulative KV total, no
  prompt/completion split) or experimental `Conversation.getBenchmarkInfo(): BenchmarkInfo`,
  gated by `ExperimentalFlags.enableBenchmark`. Sources: E7, E12.
  - E7: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Conversation.kt
  - E12: https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Benchmark.kt
- **Threading / concurrency** — no public Executor, Dispatcher, thread-pool, thread-affinity or
  parallel-decoding API exists. Treat one active inference per `Conversation`; multiple
  Conversations are allowed per Engine. Sources: E6, E7.
- **Fallback and lifecycle** — the API provides no automatic GPU→CPU fallback; fallback must be
  app-level: catch init failure, close the partial candidate, then construct a new `Engine` with
  another `Backend` (the path this policy models). There is no hot reload, no conversation/KV
  persistence to disk, and `initialize()` runs once. Sources: E6, E7.
- **Context budget** — `ConversationConfig` has no prompt/context-length setter; the context
  ceiling is read-only `ModelInfo.maxContextTokens()`. Source: E10.

### 5.3 Device-only gates not covered by pure-JVM tests

- Real LiteRT-LM native load, GPU→CPU fallback timing, native resource release across fallback.
- Real process PSS peak, Java heap and native heap peaks; actual available-memory and low-memory
  behavior under pressure.
- Real thermal start/end state and throttling behavior on the Snapdragon 8 Gen 2 device.
- Whisper Tiny INT8 decode latency per segment; per-stream create/release and PCM buffer zeroing.
- TTS PCM synthesis, playback, buffer flush on done/error/cancel, and pending-PCM discard on
  epoch switch; cloned-voice quality and embedding isolation in real audio.
- Queue backpressure under real audio arrival rates; thread/worker lifecycle on the device.
- Memory-pressure eviction order (chat priority; ASR evicted before TTS load) under real pressure.
- Model file integrity/checksum validation and runtime JNI load/release in `NativeVoiceEngine`
  and `TtsModelStore`.
- End-to-end 2–3 second response-class confirmation; cold/warm TTFT, latency and p95 distributions.
- Activity destroy, background stop and system-voice-cancel native cleanup paths.

### 5.4 Local execution note

This branch was developed on a machine without Android SDK, Gradle, kotlinc or an emulator.
Unit tests are pure policy/helper classes with no Android framework and no native engine; they
were **not compiled or executed locally**. Results must be confirmed with the project's normal
local Gradle/JVM test run and the device smoke test documented in the repository test
architecture before any performance claim is made.
