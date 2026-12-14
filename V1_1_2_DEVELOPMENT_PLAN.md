# Version 1.1.2 Development Plan — Speaker Extraction Reliability & Local Chat Performance

## Branch and dependency
- Branch: `feat/v1.1.2-speaker-perf`
- Baseline: `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- This is a stacked follow-up to 1.1.1. The 1.1.1 PR #138 remains Draft and must be integrated first or explicitly used as this branch's parent when the release branches are reconciled. Do not merge 1.1.2 directly into the 1.1.0 integration baseline while its 1.1.1 dependency is unresolved.
- Baseline evidence: Android Cloud AI PR validation run `49196432438` and ARM64 native build run `49196432447` completed successfully on the exact baseline commit. This does not constitute device acceptance.

## Objective
Deliver two bounded work packages without expanding the 1.1.1 release scope:
1. Complete a source-level and test-level audit of the local MECT-B2 speaker-embedding pipeline; fix concrete lifecycle, cleanup, data-integrity, and progress-reporting defects.
2. Establish repeatable local Qwen3-0.6B/LiteRT-LM response benchmarks, then adopt only measured optimizations that improve responsiveness without unacceptable answer-quality, thermal, memory, or stability regressions.

## Frozen scope
### Included
- Speaker audio import, 5-minute/100-MB bounds, local encryption, audio decode/downmix/resample, VAD/energy selection, prepared 16-kHz mono PCM16 WAV, model download/SHA-256 verification, MECT-B2 encoder load/unload, JNI embedding extraction, 192-float validation, encrypted persistence, profile separation, crash cleanup, resource-gate ownership, Activity lifecycle and progress UI.
- Local Qwen3-0.6B LiteRT-LM load path, GPU/CPU backend selection, prompt/context preparation, first-chunk latency, generation throughput, model warm-up/cache behavior, memory/thermal impact and user-visible performance diagnostics.
- Focused JVM and instrumentation tests; one controlled integration build after coherent implementation.

### Excluded unless evidence and a separate scope decision justify it
- Replacing the speaker encoder, ZONOS3 or Qwen model.
- Adding cloud speech/voice services, remote audio upload, a new hosted backend or paid inference.
- Keeping the speaker encoder or all chat models permanently resident.
- Replacing LiteRT-LM with llama.cpp or another runtime merely because unrelated benchmark numbers look attractive.
- Unbounded UI redesign or unrelated 1.1.1 feature expansion.

## Initial source-audit checkpoint — 2026-12-14
### Confirmed strengths
- Voice source/prepared/embedding assets use AES-GCM with language and asset-kind AAD; file encryption/decryption writes to a temporary file and atomically renames only after successful completion.
- Imported source audio is bounded to 5 minutes/100 MB; prepared encoder input is limited to 60 seconds, mono, PCM16, 16 kHz.
- MECT-B2 download uses a pinned revision, exact file-size check and SHA-256 pin; cached verification is bound to expected hash, file length and modification time.
- JNI checks WAV format, input-size bound, loaded-model state, exactly 192 finite embedding values, and serializes encoder load/extract/unload through a native mutex.
- Sensitive PCM and embedding buffers have best-effort clearing; temporary file cleanup targets known interrupted processing paths.
- Local chat already uses a single-thread owner for LiteRT-LM, GPU-first initialization with CPU fallback, writable cacheDir, streaming callbacks, cancellation recovery, and first-chunk/total/characters-per-second/PSS metrics.

### Concrete findings to fix or prove safe
1. Speaker preparation has no foreground policy in `prepareRuntimeFor(Target.SPEAKER_ENCODER)`, unlike CHAT/ASR/TTS. Its final `onReady` checks Activity destruction but not foreground state. A background transition can therefore continue evicting peer models and begin encoder preparation while the app is not visible. Define and test an explicit lifecycle policy: stop before new heavy preparation when backgrounded; if synchronous JNI extraction has already started and cannot safely be interrupted, let that bounded operation finish and atomically save/clean up.
2. The progress dialog displays hard-coded 30/38/48/60/84/94 percentages for stage transitions. These are not measured work percentages and can imply false precision. Replace them with explicit stage milestones (or an indeterminate indicator for operations without a progress callback); never invent native extraction percentages.
3. Kotlin calls `nativeUnloadSpeakerEncoder()` when native load returns false and after extraction, but not when `nativeLoadSpeakerEncoder()` throws (for example OOM or linkage failure). Wrap the whole native load/extract section in one cleanup boundary and verify native partial-load cleanup semantics before changing the C++ free path.
4. The repository has Android Keystore/AEAD vault instrumentation coverage, but no dedicated `VoiceAudioPreprocessor` unit/instrumentation test suite was found in the initial tree. Add deterministic coverage for PCM16/PCM_FLOAT/PCM8 decoding/downmix, resampling, WAV header/bounds, silence/noise/clipping rejection, short/long input and temporary-file cleanup. Keep MediaCodec-specific behavior in instrumentation tests; extract pure logic for JVM tests where practical.
5. Verify download verification/reconciliation under process death, stale DownloadManager IDs, checksum failure and same-size file replacement; the cache intentionally uses file metadata after the first successful SHA-256 and should not be described as re-hashing on every use.
6. Verify that success/failure callbacks cannot update stale Activity UI, that every AppWorkGate lease closes exactly once, and that hidden/dismissed progress UI does not cancel or duplicate the job.

These are source-review findings and test gaps, not claims that the device has reproduced each failure.

## Local-chat performance baseline and optimization method
- The shipped local chat model is Qwen3-0.6B in `.litertlm` format and is run through LiteRT-LM, not llama.cpp. Do not apply llama.cpp-only thread pinning/KV-cache flags.
- Current code initializes GPU first, then CPU with runtime-default thread count; it supplies `cacheDir`, but does not explicitly configure CPU thread count or speculative decoding/MTP.
- Current metrics cover end-to-end first chunk, inference first chunk, total inference time, characters/second, queue/context and memory-preparation delays, and PSS. They do not yet provide a controlled cold/warm benchmark suite, model-load duration, backend identity in the result, prompt-size breakdown or a reliable generated-token count.
- Establish a repeatable ROG Phone 7 baseline with fixed short/medium/long prompts, separate cold-load and warm-turn runs, at least three repetitions per case, and matched thermal/battery/background conditions. Record backend, load time, end-to-end and inference first-chunk latency, total time, character throughput, prompt/context length, PSS/peak PSS, thermal state and failures.
- Experiment only with options supported by the exact installed LiteRT-LM version and model artifact: CPU threadCount sweeps, GPU vs CPU, supported warm-up/cache behavior, and speculative decoding only if the Qwen3-0.6B artifact includes compatible draft/MTP support. Validate response correctness and Italian-learning behavior as well as speed.
- Do not lower output limits or truncate conversation context by default without paired quality tests. Keep the current user-visible response behavior as the control.
- Adopt an optimization only if repeatable measurements show a material improvement (target: at least 10% median latency/throughput gain in two or more prompt classes) without a material quality regression, >5% severe latency regression in another class, new OOM/crash, or unacceptable thermal behavior. Otherwise retain the current configuration and record the negative result.

## Phase gates
1. **Audit and reproduce:** finish call-graph, native ownership, temp-file, model-integrity, lifecycle and test-coverage audit; write exact findings and classify severity.
2. **Speaker reliability fixes:** fix confirmed issues; add pure policy/unit tests and Android instrumentation coverage; fetch back changed source and test files.
3. **Performance instrumentation:** add missing diagnostic dimensions and deterministic benchmark prompts/results schema without changing default inference behavior.
4. **Measured tuning:** run controlled ROG Phone 7 A/B comparisons; apply only evidence-backed backend/thread/cache/MTP/prompt changes.
5. **Integration and acceptance:** one coherent Android Debug + ARM64 native build; inspect reports/artifacts; install on ROG Phone 7; verify speaker profiles separately for Chinese and Italian, failure recovery, background transitions, model speed and thermal/memory stability.

## Required closeout for every work package
Update this plan and the relevant audit checklist with exact files/commits, behavior changes, test evidence, untested conditions, unresolved risks and an explicit goal-direction review. A code commit alone does not close a work package. Re-read `DEVELOPMENT_RULES.md` before each bounded batch and at module boundaries.
