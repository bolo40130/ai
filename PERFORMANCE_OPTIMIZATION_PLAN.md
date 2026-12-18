# Performance Optimization Workstream

**Branch:** `perf/ai-response-latency-model-feasibility`  
**Base:** `integration/v1.1-final` @ `d5bdc37bc00ba485c14b9090f6387958ff09e4ea`  
**Device target:** ASUS ROG Phone 7, Snapdragon 8 Gen 2 / SM8550, ARM64  
**Release relationship:** isolated experiment branch; no automatic merge or 1.1.3 scope commitment.

## User-approved priorities

1. Establish reproducible baseline, then Qualcomm QNN/HTP NPU-first inference with GPU then CPU fallback.
2. Measure and optimize the existing streamed sentence-level TTS pipeline; do not rebuild sentence segmentation unnecessarily.
3. Keep Whisper Tiny INT8; move toward incremental audio chunk delivery/ASR and safe overlap with prompt/context preparation.
4. Keep Qwen3 0.6B as the fast resident tier. Load other heavy runtimes on demand under memory and thermal gates; do not make three full models resident by default.

Teaching content, Italian correctness, translation quality, cancellation, privacy and offline operation are non-negotiable.

## Repository facts at branch creation

- `LocalModelEngine.kt` currently exposes only GPU/CPU selection; `backendName` is derived from a Boolean and reports GPU or CPU.
- Existing `ModelPerformanceMetrics` records first chunk, total time, chunk/character counts, PSS samples, queue/context time, worker wait, backend and model load time. It does **not** establish token throughput: callback chunks are not tokenizer tokens.
- `ModelLoadFailurePolicy.kt` currently has a GPU-to-CPU fallback predicate; fallback must be generalized without masking fatal native runtime/linkage faults or OOM.
- `ModelPerformanceAdvisor.kt` already reads memory/thermal/residency state and currently permits chat + ASR + TTS residency under some conditions. The user-approved two-heavy-runtime policy needs an explicit, reviewed residency contract.
- `SpeechSegmenter.kt` already finds safe Italian/Chinese boundaries and protects abbreviations/decimals. Preserve it unless measurements show a concrete defect.
- `OfflineWhisperEngine.kt` currently accepts a complete recording, computes VAD ranges, and decodes each range serially. `OfflineSpeechChunker.kt` is materialized-buffer based; the recorder/ASR boundary needs incremental handoff.
- `app/build.gradle.kts` pins sherpa-onnx AAR 2.0.3. LiteRT-LM dependency and Android NDK settings must be inspected before any Qualcomm dependency change.

## Stage 0 — Baseline and observability

### Scope
- Reuse and extend `ModelPerformanceMetrics`; avoid duplicate telemetry systems.
- Add a benchmark record model/recorder for run ID, model artifact/hash, runtime/dependency versions, backend, prompt fixture ID, input/output token counts, cold/warm state, load time, TTFT, decode duration, token throughput, PSS peak/delta, thermal start/max/end, and failure/fallback reason.
- Keep token counting separate from callback chunk counting. Prefer runtime-provided token usage if available; otherwise use the exact tokenizer for the pinned Qwen artifact and document any approximation.
- Capture Android thermal status and process PSS at bounded intervals; sampling must not materially perturb inference.
- Use fixed Chinese, Italian and mixed-language prompt fixtures with identical system prompt, context, generation limit and sampling settings across backend comparisons.

### Measurement protocol
- Cold load: at least 5 independent runs after process/model teardown.
- Warm inference: at least 10 runs after warm-up.
- Report P50 and P90, not best-case values.
- Record TTFT (request dispatch to first non-empty model output), decode tok/s (generated tokens divided by post-first-token decode time), model load time, PSS peak/delta, first-sentence-to-audio-start, and user-stop-to-first-assistant-output.
- Record thermal state at start, maximum and end. Mark any run with Moderate-or-higher thermal status, low-memory state, or observed performance collapse as thermally constrained/throttled; do not compare it as a clean run.
- Preserve prompt/model artifacts and exact source SHA with every report.

### Exit gate
A baseline report is reproducible and includes P50/P90 for cold and warm runs, valid token counts, memory peak and thermal flags. If no approved device-test build is available, source instrumentation may be prepared, but device baseline remains **pending**. No invented measurements.

## Stage 1 — Qualcomm NPU-first inference

### Feasibility gate before dependency or backend changes
- Verify the pinned LiteRT-LM Android artifact/API and exact version in Gradle/version catalog.
- Verify Qualcomm Dispatch / QNN / QAIRT / HTP support for Android ARM64 SM8550, including compatible runtime libraries, ABI, NDK, packaging/licensing and model conversion requirements.
- Verify the exact Qwen3 0.6B model artifact, quantization and operator coverage. Generic LiteRT-LM compatibility is not proof of HTP delegation.
- Confirm that the runtime can report/verify actual NPU execution or delegate partitioning; initialization success alone is insufficient.
- If the exact model/runtime path is unsupported, record a no-go with evidence. Do not silently substitute another model or weaken teaching quality.

### Implementation contract
- Replace the Boolean backend state with an explicit backend identity: NPU, GPU, CPU.
- Attempt NPU, then GPU, then CPU only for recoverable backend-specific initialization errors.
- Treat core runtime/linkage failures and OOM separately; clean partially initialized resources before fallback.
- Preserve cancellation, conversation recreation, serialized worker ownership and model lifecycle.
- Keep GPU/CPU paths intact and expose the actual selected backend and fallback reason in diagnostics.

### Exit gate (target, not a claimed result)
- Actual Qwen inference on SM8550 HTP is evidenced, not inferred from successful initialization.
- Target vs GPU baseline: TTFT P50 improves >=15%, decode tok/s improves >=20%; no material Italian teaching regression.
- PSS peak <=110% of GPU baseline; 10 consecutive requests without crash/OOM; no Severe thermal status.
- If a speed metric improves while another regresses >10%, investigate and do not declare pass.
- GPU and CPU fallback are independently verified.

## Stage 2 — streamed sentence TTS

### Scope
- Preserve existing `SpeechSegmenter`, `SpeechSequenceGate`, cancellation and bounded queue semantics.
- Add per-segment timestamps: text-ready, queue-start, synthesis-finished, playback-start and playback-finished.
- Separate queue wait, synthesis duration and playback duration in diagnostics.
- Change scheduling/buffering only when the measurements identify a bottleneck. Do not fragment Italian sentences or omit content to improve latency.
- Keep ZONOS3 clone-only behavior and existing language/profile failure semantics.

### Exit gate
- First sentence can begin playing before LLM completion for multi-sentence responses, with P95 and sample count reported.
- TTFT regression <=5%; decode throughput regression <=10%; total spoken-response duration no worse than baseline.
- No missing, duplicated, reordered or truncated segments; cancellation and stop remain reliable.
- PSS peak <=110% of baseline and no Severe thermal state.

## Stage 3 — incremental ASR and safe overlap

### Scope
- Add bounded, ordered chunk handoff from recorder/VAD to the existing sherpa-onnx recognizer.
- Reuse the current 16 kHz PCM, VAD and Whisper Tiny INT8 model. Retain the full-recording compatibility path until parity is proven.
- Decode completed chunks while recording continues; wipe temporary PCM after decode and preserve session cancellation/lifecycle behavior.
- Prepare prompt, learning-level/topic and encrypted-memory context while ASR runs.
- Only allow actual LLM/ASR compute overlap when the selected backend, memory headroom and thermal status make it safe. Prefer NPU chat + CPU ASR; do not assume GPU+CPU overlap is beneficial.
- Do not submit partial/incomplete recognized text as a final user request. True incremental prefill/KV continuation requires explicit runtime/API support and separate validation.

### Exit gate
- Relative to the full-recording baseline, user-stop-to-first-assistant-output P50 target improves >=30%.
- ASR word/error quality remains within the agreed parity tolerance on fixed Chinese/Italian fixtures.
- LLM decode throughput during overlap >=90% of the Stage 1 standalone baseline.
- No lost, duplicated or out-of-order audio chunks; PSS peak <=110%; no Severe thermal status.

## Global constraints and release decision

- Reuse unchanged modules and prior passing tests only when source/config/dependency inputs match.
- Keep shared hot files (`LocalModelEngine.kt`, `MainActivity.kt`, `AppWorkGate.kt`) on a serialized edit path; independent analysis and test preparation may run in parallel.
- No broad test-suite repetition for documentation-only or unaffected code.
- No APK build, signing, publishing or device-install build is authorized by this workstream start. Ask separately before any benchmark/device APK build.
- This branch is not 1.1.3. At completion, provide exact commit, changed files, test evidence, benchmark results, device limitations and a go/no-go recommendation. The user decides whether to create a PR or include any subset in 1.1.3.
