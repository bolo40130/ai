# NPU Probe and Offline Voice Latency Budget — v1

Status: local-only additive policy implementation. This record separates:

- real JVM policy and engine load-order code added in this wave;
- device-only runtime conditions that must be confirmed on ROG Phone 7;
- planning arithmetic for first-sentence and steady-state latency.

No APK was built, signed, installed, pushed, PR-opened, merged or released.

## 1. Scope boundary

The LiteRT-LM 0.18.0 API exposes a backend hierarchy with CPU, GPU, NPU and GOOGLE_TENSOR variants. On this Snapdragon 8 Gen2 baseline, vendor NPU/QNN/HTP libraries, operator coverage and memory headroom are unverified. NPU is therefore implemented as a controlled probe:

1. The default baseline order remains GPU → CPU.
2. A device-supplied `NpuProbePolicy.DeviceProbeContext` may allow an optional NPU probe attempt before GPU.
3. A retryable ordinary initialization failure continues to GPU → CPU.
4. A fatal LinkageError, OOM or native Error stops the fallback chain.
5. No Qualcomm SDK, forced delegate or fabricated vendor runtime dependency is added.

The TTS/ZONOS3 native JNI currently exposes no backend selector. NPU/HTP speed for speaker embedding or TTS synthesis cannot be enabled from the Kotlin layer until the native runtime exposes a backend or thread parameter; this wave covers the LLM load-order policy and honest latency budget only.

## 2. Code added

### `NpuProbePolicy.kt`

Pure JVM preflight policy:

- `baselineOrder()`: GPU, CPU.
- `evaluate(context)`: returns `SKIPPED_UNSUPPORTED`, `SKIPPED_RESOURCE`, or `READY`.
- `attemptedOrder`: NPU → GPU → CPU only when READY; otherwise GPU → CPU.
- `classifyFailure(error)` and `nextAfterFailure`: retryable failures move to the next baseline candidate; fatal failures stop the chain.

Resource conditions for READY:

- a declared NPU backend in the supported backend list;
- a non-empty native library directory indication;
- no low-memory state;
- at least 2,500 MB available memory;
- thermal state unknown or no warmer than light.

### `VoiceLatencyBudgetPolicy.kt`

Pure JVM timing arithmetic:

- `firstSentence(input)`: sums ASR preprocess, ASR recognition, preparation, LLM first chunk, TTS first-segment PCM ready and playback start.
- Preparation may overlap ASR; its wall contribution is capped at zero when ASR recognition already covers it.
- `steadyStateCompletionMs`: after first audio, later remaining LLM or TTS work determines completion.
- `ttsRtf(synthesisMs, audioSeconds)`: synthesis seconds divided by audio duration; returns null when audio duration is unavailable.
- `PlanningAssumptions`: conservative scenario ranges, explicitly not device measurements.

### `LocalModelEngine.kt`

Additive load-order support:

- `tryLoad(path, backendLabel)` maps `NPU`, `GPU`, `CPU` to the corresponding LiteRT-LM backend; the NPU wrapper receives the app native-library directory explicitly.
- `load(..., probeContext = null)` keeps the existing default GPU → CPU behavior when no probe context is supplied.
- `activeBackend` records the successful backend; `usingGpu` remains for existing behavior.
- Retryable initialization failures continue down the candidate chain; a fatal LinkageError, OOM or native Error stops the chain. The attempted order and final failure reason are recorded in the turn performance metrics.

The device orchestration layer must supply supported-backend and native-library evidence before passing a READY probe context to `load()`.

### `NpuCapabilityDetector.kt` / `NpuCapabilityDetection.kt` (added 2026-12-31)

The Android-side evidence gap is now closed by a production preflight wired into `MainActivity` before model load:

- `NpuCapabilityDetector.detect(nativeLibraryDir, hardware, socModel, declaredBackends)` is safe on every API level and never throws. It lists the accessible native library directory and delegates the decision to the Android-free `NpuCapabilityDetection` for JVM testing.
- A backend token is enabled only when either (a) the runtime declares an NPU backend, or (b) accessible `*.so` files whose names contain `qnn`/`hexagon` are present. SoC identity (`SM8550`/`pineapple`/`qcom`/`qualcomm`) is telemetry only and never enables the probe.
- The resulting `supportedBackends` and `nativeLibraryDirPresent` feed `NpuProbePolicy.DeviceProbeContext`; the machine-readable `reason` is one of `runtime_declared_npu_backend`, `accessible_vendor_npu_libraries:N`, `qualcomm_soc_detected_but_no_accessible_npu_runtime`, or `no_npu_capability_signal`.

Current packaging truth: this module does **not** bundle QNN/HTP libraries and `litertlm-android:0.18.0` does not enumerate an NPU backend, so on the present build the preflight yields no NPU token and the engine remains on GPU → CPU. This is a static/JVM capability result; it is not evidence that NPU initializes or runs on a ROG Phone 7. Real activation, operator coverage, memory/thermal behavior and fallback remain device-only gates in section 6.

## 3. Paper first-sentence budget

The planning assumptions below apply to a short Italian restaurant or everyday phrase with warm, resident runtimes. Cold-start model loading, first-process initialization and disk validation are excluded from first-sentence response time.

| Phase | Planning low (ms) | Planning high (ms) | Link note |
|---|---:|---:|---|
| ASR preprocess / VAD / decode | 50 | 150 | Recorder segment ready to Whisper input |
| ASR recognition | 300 | 900 | Short Italian phrase on CPU; device thread count remains an A/B test |
| Preparation | 0 | 120 | Memory, level/topic, prompt snapshot; safe steps may overlap ASR |
| LLM first chunk | 200 | 700 | Worker start to first streamed text chunk; includes prefill and first decode |
| TTS first-segment PCM ready | 300 | 900 | First sentence text boundary to first playable audio frame |
| TTS playback start | 50 | 150 | PCM ready to first speaker frame |
| **First-sentence total** | **900** | **2,920** | Sum of wall-clock phases |

Formula:

```text
firstSentenceMs =
  asrPreprocessMs +
  asrRecognizeMs +
  preparationWallMs +
  llmFirstChunkMs +
  ttsFirstSegmentReadyMs +
  ttsPlaybackStartMs

preparationWallMs =
  if preparationOverlapsAsr:
      max(0, preparationMs - asrRecognizeMs)
  else:
      preparationMs
```

Classification in policy:

- ≤ 1,500 ms: 快速;
- 1,501–3,000 ms: 目标区间;
- > 3,000 ms: 需要优化.

Worked serial example from the JVM test: ASR preprocess 80 ms, ASR recognition 500 ms, preparation 100 ms, LLM first chunk 400 ms, TTS first segment ready 500 ms, playback start 80 ms. First-sentence wall time is 1,660 ms; with remaining LLM 600 ms and remaining TTS 450 ms, steady completion is 1,660 + max(600, 450) = 2,260 ms. A 500 ms synthesis for 2.0 audio seconds has RTF 0.25.

The high estimate 2,920 ms stays inside the existing 2–3 second target as a planning ceiling, not a measured guarantee.

## 4. Overall steady-link budget

After the first sentence starts, LLM generation and TTS remaining work overlap:

```text
steadyCompletionMs = firstSentenceMs + max(llmRemainingMs, ttsRemainingMs)
```

TTS real-time factor:

```text
RTF = synthesisSeconds / generatedAudioSeconds
```

- RTF < 1.0: synthesis keeps up with playback.
- RTF ≥ 1.0: playback will stall or the queue will grow unless later segments catch up.
- Audio duration must be measured from the decoded PCM; missing duration leaves RTF null.

Queue and cancellation rules remain governed by `TtsSegmentPolicy`: bounded pending segments, epoch/sequence ordering, stale-epoch discard and separate synthesis/playback worker names.

## 5. External speed evidence and non-transferable parts

Public TTS numbers from other devices or server GPUs inform architecture and metric choice, not expected ROG Phone 7 speed:

- Qwen3-TTS reports 97 ms first-packet latency for the 0.6B 12Hz tokenizer under internal vLLM, torch.compile and CUDA Graph conditions; this is not an Android CPU/NPU number.
- ZONOS3-Mini reports sub-570 ms first audio on Pixel 9 browser and sub-150 ms on an M3 MacBook Air; those device, runtime and browser conditions differ from the project's Kotlin/JNI offline path.
- ARM single-thread comparisons show the same TTS model can be far slower on a Raspberry Pi-class device than on a recent flagship phone; model RTF cannot be copied across SoCs, memory bandwidth or runtime backends.

For the project, the transferable conclusions are:

1. Measure first-audio latency separately from total synthesis time.
2. Measure RTF against actual audio duration.
3. Keep ASR, LLM and TTS remaining phases visible rather than reporting one end-to-end total.
4. Treat NPU as a probe until memory, thermal, operator coverage, crash-free load and speed are measured on device.

## 6. Device acceptance gates

Before NPU can be marked successful on ROG Phone 7, record for each backend (CPU, GPU, NPU probe):

- supported-backend declaration and native library source;
- cold-load model initialization time;
- resident warm-turn TTFT and first TTS segment;
- first-sentence playback latency;
- steady-state completion after first audio;
- TTS RTF and audio seconds per wall-clock second;
- PSS, Java heap, native heap and available memory peak;
- thermal status and any throttling;
- fallback reason and partial-engine close behavior;
- Italian WER, speaker similarity, artifacts, repeats and truncation.

Adopt NPU as an active candidate only when it is crash-free, memory-safe, no warmer than the baseline, and no slower than GPU/CPU on the same fixed Italian sentence set. Otherwise retain GPU → CPU as the production order.

## 7. Remaining device-only wiring

- ~~Pass real supported-backend and native-library evidence into `NpuProbePolicy`.~~ Done in 2026-12-31 via `NpuCapabilityDetector` + `MainActivity`; the remaining device-only part is confirming that an actual QNN/HTP runtime is present and that `Backend.NPU` loads and covers the model operators.
- Feed start/end memory and thermal snapshots into the existing performance metrics.
- Split TTS synthesis and playback workers over the bounded segment queue.
- Wire reference-embedding reuse and unchanged-audio skip rules into the native extraction worker.
- Expose TTS backend/thread selection in native runtime only after the ZONOS3/encoder JNI surface supports it.
- Run CPU thread-count A/B at 2, 4 and 6 threads and record medians plus p95, not a single fastest observation.

## 8. Verification status

On 2026-12-31 the full local Gradle command `source /home/user/.doubao/agent_mode/workspace/toolchain/env.sh && gradle compileDebugKotlin testDebugUnitTest lintDebug` succeeded: **680 JUnit tests, 0 failures/errors/skipped**, and debug **lint error count 0** (warnings only). The NPU preflight decision logic is covered by `NpuCapabilityDetectionTest` (6 cases); together with the legacy-progress migration and exercise-history backup tests this closes the JVM-side hardening.

The NPU runtime itself is **not** verified on a ROG Phone 7 and no NPU success may be reported from these JVM tests. On the current packaging there is no bundled QNN/HTP library and no SDK-declared NPU token, so the production path remains GPU → CPU until the device gates in section 6 pass. The earlier 643-case baseline and the standalone-policy note are superseded by the 680-case full Gradle run above.

## 9. Round-2 fallback hardening and three-level capability truthfulness (2026-12-31)

`NpuBackendFailurePolicy` (pure JVM) separates the failure class of a candidate load and `LocalModelEngine.tryLoad` now keeps **backend construction** (`Backend.NPU(nativeLibraryDir)`) inside the guarded block and closes a partially built engine on failure.

- **NPU vendor-library failure is recoverable.** A `LinkageError`/wrapped throwable whose causal chain mentions QNN/Hexagon/HTP/FastRPC/CDSP (`vendor_npu_library`) — or any ambiguous non-OOM NPU initialization error (`npu_initialization_recoverable`) — advances the chain to GPU then CPU instead of aborting the whole load.
- **Shared LiteRT-LM core failure stays fatal.** A message matching the LiteRT/TensorFlow core (`core_litert_runtime`, e.g. a missing `liblitertlm.so`) is not fixed by switching compute backend, so GPU/CPU are not retried for that root cause. GPU/CPU preserve the historical split: an ordinary `Exception` may advance to the next baseline candidate; a `LinkageError`/`Error` is fatal. `OutOfMemoryError` is always fatal.
- The engine records the classified kind in its internal backend-failure reason (`NPU[VENDOR_NPU_LIBRARY]:…`), and the partial candidate is closed before the next attempt.

### Three distinct capability levels (must not be conflated)

`NpuActivationEvidence` / `NpuActivationStage` makes the distinction explicit:

1. `LIBRARY_FILES_PRESENT` — vendor `*.so` files exist in the accessible native directory (file existence only).
2. `BACKEND_INITIALIZED` — `Backend.NPU` construction and `Engine.initialize()` returned on the device.
3. `INFERENCE_ACCELERATED` — a **real model inference** was observed running on the NPU with device-side evidence. `canClaimInferenceAcceleration()` is true only at level 3.

JVM tests (`NpuBackendFailurePolicyTest`) cover classification and the stage gate only. They never load native code, never initialize a real NPU, and never prove accelerated inference; level 2/3 remain ROG Phone 7 device items (section 6). The report must separate “file present / backend initialized / real inference accelerated.”

The full Gradle command was re-run after this change: **699 JUnit tests, 0 failures / 0 errors / 0 skipped**, debug lint error count 0 (warnings only).

## 10. Round-3 conversation stage, severe-error narrowing and probe boundary (2027-01-01)

Round 3 extends candidate usability beyond `Engine.initialize()`:

- `NpuBackendFailurePolicy.LoadStage` distinguishes `CONSTRUCT`, `INITIALIZE`, `CONVERSATION`, `FIRST_INFERENCE` and `UNKNOWN`. `LocalModelEngine.load()` now creates the `Conversation` inside the per-backend guarded attempt; a conversation failure closes that engine and advances to GPU/CPU, while a fatal core/severe error aborts.
- Severe JVM errors (`ThreadDeath`, `VirtualMachineError`, including `OutOfMemoryError` and `StackOverflowError`) are **never** classified as recoverable NPU library failures, regardless of stage. Classification separately reports `errorType`, deepest `causeType` and `nativeSource` (`VENDOR_NPU` / `CORE_RUNTIME` / `NONE`); vendor detection is no longer a single substring over the top-level message.
- `FIRST_INFERENCE` is a controlled pre-output probe concept. The engine does not automatically switch backend and replay after user-visible tokens have streamed; a mid-stream failure surfaces a retryable error and the next load/turn can use another backend. JVM tests simulate policy decisions and ordering only.

The three capability levels from section 9 still apply: file presence, backend initialization and real accelerated inference are distinct, and only device-side inference evidence can claim level 3. Nothing in this round establishes real ROG Phone 7 NPU acceleration.

Re-run result after round 3: **724 JUnit tests, 0 failures / 0 errors / 0 skipped**, debug lint error count 0 (warnings only). Conversation creation, first-inference probe, native resource release timing and fallback latency remain ROG Phone 7 device verification items.
