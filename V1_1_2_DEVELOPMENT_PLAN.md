# Version 1.1.2 Development Plan — Speaker Extraction Reliability & Local Chat Performance

## Branch and dependency
- Branch: `feat/v1.1.2-speaker-perf`
- Baseline: `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- This is a stacked follow-up to 1.1.1. The 1.1.1 PR #138 remains Draft and must be integrated first or explicitly used as this branch's parent when the release branches are reconciled. Do not merge 1.1.2 directly into the 1.1.0 integration baseline while its 1.1.1 dependency is unresolved.
- Baseline evidence: Android Cloud AI PR validation run `49196432438` and ARM64 native build run `49196432447` completed successfully on the exact baseline commit. This does not constitute device acceptance.

## Objective
Close the frozen 1.1.2 product scope with emphasis on speaker-profile reliability, bilingual cloned-voice behavior, Test Center diagnostics, UI/navigation/accessibility and a single controlled integration/acceptance cycle. Keep the existing truthful AI response telemetry and backend/status visibility; do not turn 1.1.2 into a model-benchmark or runtime-optimization release.

## Frozen scope
### Included
- Speaker audio import, 5-minute/100-MB bounds, local encryption, audio decode/downmix/resample, VAD/energy selection, prepared 16-kHz mono PCM16 WAV, model download/SHA-256 verification, MECT-B2 encoder load/unload, JNI embedding extraction, 192-float validation, encrypted persistence, profile separation, crash cleanup, resource-gate ownership, Activity lifecycle and progress UI.
- Existing truthful AI response telemetry and basic backend/status visibility only; retain metrics already collected without adding unmeasured or fabricated values.
- Concise in-app Test Center latest-run and per-case diagnostics; no TXT/JSON export, share sheet or portable report workflow.
- Focused JVM and instrumentation-source validation; ordered source integration and user confirmation; a separate user-authorized performance phase before any final APK build; one consolidated ROG Phone 7 acceptance pass.

### Explicitly deferred to a separate post-integration branch
- Fixed-prompt A/B benchmarking, cold/warm model comparisons, local/cloud/hybrid model feasibility, Qwen artifact or runtime changes, CPU/GPU/thread tuning, speculative decoding, model replacement and deep answer-latency optimization.
- After the Stage 1 and Stage 2 exit gates pass, integrate PR #138 first and PR #139 second, then stop and ask the user before building any APK. After the user's explicit go-ahead, create `perf/ai-response-latency-model-feasibility` from that exact stable integration commit and perform performance feasibility/optimization before final APK packaging. Any benchmark APK or device-install build also requires explicit user authorization. The performance work remains outside the frozen 1.1.2 feature scope.

### Excluded from 1.1.2
- Replacing the speaker encoder, ZONOS3 or Qwen model.
- Adding cloud speech/voice services, remote audio upload, a new hosted backend or paid inference.
- Keeping the speaker encoder or all chat models permanently resident.
- Replacing LiteRT-LM with llama.cpp or another runtime.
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

## Post-integration performance branch methodology — deferred, not a 1.1.2 gate
- The shipped local chat model is Qwen3-0.6B in `.litertlm` format and is run through LiteRT-LM, not llama.cpp. Do not apply llama.cpp-only thread pinning/KV-cache flags.
- Current source pins `com.google.ai.edge.litertlm:litertlm-android:0.18.0`; `LocalModelEngine` constructs `Backend.GPU()` first and `Backend.CPU()` as fallback. The current app path does not explicitly select Qualcomm QNN/HTP or configure a CPU thread count. Re-check the exact 0.18.0 API and the pinned model artifact compatibility before any performance-branch implementation; do not infer NPU support from chipset capability alone.
- Current code initializes GPU first, then CPU with runtime-default thread count; it supplies `cacheDir`, but does not explicitly configure CPU thread count or speculative decoding/MTP.
- Current metrics cover end-to-end first chunk, inference first chunk, total inference time, characters/second, queue/context and memory-preparation delays, and PSS. They do not yet provide a controlled cold/warm benchmark suite, model-load duration, backend identity in the result, prompt-size breakdown or a reliable generated-token count.
- Establish a repeatable ROG Phone 7 baseline with fixed short/medium/long prompts, separate cold-load and warm-turn runs, at least five repetitions per case, and matched thermal/battery/background conditions. Record backend, load time, end-to-end and inference first-chunk latency, total time, character throughput, prompt/context length, PSS/peak PSS, thermal state and failures.
- Experiment only with options supported by the exact installed LiteRT-LM version and model artifact: CPU threadCount sweeps, GPU vs CPU, Qualcomm QNN / AI Engine Direct / HTP NPU feasibility, supported warm-up/cache behavior, and speculative decoding only if the Qwen3-0.6B artifact includes compatible draft/MTP support. Treat NPU as an unproven candidate until the exact runtime and model path are verified; if unsupported, record a no-go rather than claiming acceleration. Validate response correctness and Italian-learning behavior as well as speed.
- Do not lower output limits or truncate conversation context by default without paired quality tests. Keep the current user-visible response behavior as the control.
- Adopt an optimization only if repeatable measurements show a material improvement (target: at least 10% median latency/throughput gain in two or more prompt classes) without a material quality regression, >5% severe latency regression in another class, new OOM/crash, or unacceptable thermal behavior. Otherwise retain the current configuration and record the negative result.

## 1.1.2 release phase gates
1. **Functional source closeout:** finish bounded call-graph, native ownership, temp-file, model-integrity, lifecycle, persistence and privacy review; classify each finding and close concrete defects.
2. **Focused validation:** run the selected JVM regressions and compile instrumentation sources on the final source checkpoint; add only targeted tests needed for changed behavior.
3. **UI/navigation closeout:** finish the frozen screen-family, theme, accessibility, interaction-state and task-continuity review for WP-A/WP-B; preserve real behavior and existing callbacks.
4. **Unified test closeout:** verify Test Center full-system and per-module selection, shared history, truthful evidence labels, cancellation/recovery and concise in-app diagnostics.
5. **Ordered source integration and pause:** after PR #138 dependency reconciliation and Stage 1/2 exit, integrate #138 then #139, record the exact integration SHA and stop for user confirmation. Do not build an APK at this point. After authorization, perform the dedicated performance phase first; benchmark APKs and final APK packaging each require explicit authorization. Do not count CI source compilation as APK/device acceptance.

## Separate post-integration performance phase gates
1. After ordered source integration and the user's explicit go-ahead, cut `perf/ai-response-latency-model-feasibility` from the exact stable integration commit, before any final APK packaging.
2. Establish fixed-prompt cold/warm baselines for local, cloud and hybrid candidates; measure first-chunk/end-to-end latency, throughput, memory/PSS, thermal state, quality and cost.
3. Compare model artifacts and supported runtimes only after compatibility, pinning, rollback and resource checks.
4. Adopt changes only when repeated ROG Phone 7 evidence shows material benefit without unacceptable quality, memory, thermal or reliability regressions.

## Required closeout for every work package
Update this plan and the relevant audit checklist with exact files/commits, behavior changes, test evidence, untested conditions, unresolved risks and an explicit goal-direction review. A code commit alone does not close a work package. Re-read `DEVELOPMENT_RULES.md` before each bounded batch and at module boundaries.


## Work-package checkpoint — source audit findings and first reliability/performance iteration (2026-12-14)

### Speaker pipeline review and changes now present in the 1.1.2 branch
- Re-read the active handbook and reviewed the source path across MainActivity import/preparation/extraction, VoiceAudioPreprocessor, VoiceSampleVault, VoiceTemporaryFileCleanup, ModelIntegrityCache, RuntimeResidencyPolicy, JNI bridge and pinned upstream ZONOS3 speaker-encoder implementation.
- Foreground gap fixed: speaker-target peer-runtime eviction now requires a live foreground Activity. The worker re-checks before decrypt, before/after model verification, before native library/model load and after native model load. If backgrounded before JNI inference starts, the job pauses and releases the exclusive lease. Once the synchronous JNI extraction has started, it is allowed to finish, then the existing encrypted save/cleanup path runs; no unsafe mid-inference interruption is attempted.
- Native partial-load cleanup fixed: upstream `spk_load()` can allocate backend/tensor state before an exception. The JNI catch paths now reacquire the global lock and call the null-safe upstream `spk_free()`; a false return also resets model state. JNI unload always calls the null-safe free path, even if `g_loaded` was never set. Kotlin wraps the complete native load/extract boundary in `finally`, including false return, OOM and linkage failure.
- Progress truthfulness fixed: arbitrary 30/38/48/60/84/94 values are removed. The dialog now shows an 8-step workflow milestone bar; model release/load and JNI extraction use indeterminate motion where there is no measurable callback. Native extraction remains explicitly indeterminate. Failure/pause changes the action to Close; success remains visible as 8/8 complete. Stale success callbacks check Activity destruction.
- PCM decode hardening: decoded PCM accepts only PCM16, PCM_FLOAT and PCM8, rejects unknown bit-depth formats rather than silently reading them as PCM16, rejects partial interleaved frames and non-finite float samples, and caps decoded output at both five minutes and 128 MiB.
- Added focused JVM tests for PCM16/PCM_FLOAT/PCM8 downmix, alignment, unsupported formats, NaN and decoded-size bounds. Existing allowlisted temporary-file cleanup tests already cover Chinese/Italian plaintext temp files and preservation of permanent encrypted profiles. Existing Android Keystore/AES-GCM vault instrumentation tests cover atomic replacement, AAD separation and tampering.
- Relevant commits: policy `6c37e5d`; lifecycle/progress `5b12782`, `d83e5a2`, `27ca7d0`; native partial cleanup `848d359`; PCM hardening `c391b8c`; PCM tests `407fad4`. Exact full SHAs are retained in Git history.
- Not yet run: JVM test suite, Android instrumentation, C++ compile, ARM64 packaging, emulator or physical-device extraction. These code changes must not be labelled passed until the authorized validation checkpoint.

### Local chat performance iteration
- Exact current baseline verified from source: `litertlm-android:0.18.0`; Qwen3-0.6B dynamic-INT8 artifact pinned at revision `e6687177e00897731e7716267eebd4eba0dde7c2`, 613,722,264 bytes; GPU-first then CPU fallback; `cacheDir` already enabled; CPU fallback uses LiteRT-LM default thread count.
- The pinned Qwen3 model card says the INT8 artifact has thinking enabled unless `enable_thinking=false`. LiteRT-LM 0.18.0's Kotlin `ConversationConfig` exposes `ThinkingConfig`; the primary chat conversation and local summary conversation now explicitly disable hidden reasoning, leaving the existing 256-token output cap unchanged. This is a deliberate speed-first local fallback behavior change; answer quality and detailed Italian teaching must be checked on the target device.
- Local chat metrics now include selected backend, model-load duration, current-turn request text plus appended memory character count, end-to-end first chunk, inference first chunk, total inference time, character throughput and PSS. The character count does not include the full retained conversation history or system instruction; it is a request-size proxy, not a token count. These are character-based diagnostics, not fabricated token/s measurements.
- Cloud Gemini/Groq already use SSE line-by-line streaming (no full-response buffering was found). The chat UI previously showed first-token time only on the first chunk and immediately overwrote it; it now retains first-chunk latency throughout streaming and reports end-to-end completion time, output character count and end-to-end average characters/second. Local model metrics subsequently replace the generic status with backend/load/inference detail.
- No ROG Phone 7 speed gain has been measured yet. The code instrumentation is in place; the before/after device benchmark remains required.

### Conversation history, draft and interrupted-turn reliability — 2026-12-14
- The active request text is supplied separately from retained memory. Both the full memory context and privacy-limited recent context now apply the same policy to exclude only the final persisted copy of the current user turn.
- De-duplication accepts exact equality, plus a prefix only when the stored content is exactly at the 3,000-character message cap (the known persistence truncation limit). Short prefix matches are not removed.
- Six JVM test cases cover current-turn exclusion, preserving earlier identical turns, nonmatching tails, short-prefix preservation, storage-cap truncation and blank requests. Source added; tests not executed.
- Empty completions are not counted as successful cloud turns and keep the selected tutor image for retry. Error/cancel partial output is persisted and displayed with an explicit incomplete-reply marker.
- Reviewed the process-wide serial memory executor, pending draft replacement/clear rules, history snapshot plus revision ordering, restore-triggered refresh guards and compaction cursor validation. Compaction commit revalidates the target message and requires two later messages to remain, protecting the recent live window when new turns arrive during summary generation.
- Source-only verification. No Android compile, JUnit run, cloud/local request, emulator, APK or physical-device validation was performed. Continue with the chat/AI-teaching screen UI family while retaining these real lifecycle callbacks and state paths.

### High-value model candidate discovered — not adopted yet
- The current LiteRT Community Qwen3-0.6B card lists a newer dynamic INT4 artifact (`Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm`, about 328 MiB) and states that its GPU path requires LiteRT-LM 0.19.0 or newer. The existing app is on 0.18.0 and uses the older INT8 artifact, so this is not a drop-in replacement.
- Published reference measurements report faster GPU decode on Galaxy S26 and Pixel 8a for the newer artifact, but CPU speed is similar and the newer artifact uses more peak memory on those examples. These are not ROG Phone 7 results and cannot be treated as expected user-device performance.
- Candidate migration requires a pinned artifact revision/SHA, runtime 0.19.0 compatibility review, model download migration/rollback, GPU/CPU initialization checks, RAM/thermal headroom and A/B answer-quality evaluation. Keep current INT8 as fallback until the ROG Phone 7 test demonstrates the candidate is stable and faster.
- LiteRT-LM's supported CPU `threadCount` is available for controlled experiments. Do not hardcode a thread count before measuring. Do not enable MTP/speculative decoding unless the exact Qwen artifact is proven to include compatible draft support.

### Direction review
- These changes belong only to the 1.1.2 stacked branch and do not alter the 1.1.1 release candidate.
- No new cloud service, paid endpoint, audio upload, model-residency policy expansion or UI redesign was introduced.
- Next: finish source review of lifecycle/exception edges; inspect exact Qwen artifact compatibility and dependency upgrade path; then implement a repeatable ROG Phone 7 A/B benchmark protocol. Only after the coherent work package is reviewed should the focused JVM tests and one controlled integration build be run.


## Exact source and documentation commits — 1.1.2 first iteration
- `6c37e5d507c5bafab6de0e66f33694c5c336c2fb` — `RuntimeResidencyPolicy.kt`: speaker foreground policy.
- `4b142f44296105849fb98cb112e0960edf30ffbe` — `RuntimeResidencyPolicyTest.kt`: foreground policy tests.
- `5b12782b0094807121534a6b5447100f9fb6652c`, `d83e5a2d448fa4fa0ae2fd735d3eddfacdbe8af3`, `27ca7d0a7baf4ee844052c526745b561673ee097` — `MainActivity.kt`: speaker lifecycle guard, truthful stage milestones, stale callback handling and per-stage foreground checks.
- `848d359c53084f08486394ab56efe3aae65f587f` — `native_voice_jni.cpp`: release partially initialized MECT-B2 state after false returns, OOM, standard and unknown exceptions; always free on explicit unload.
- `c391b8c111e1ffd9238ccf5f8a2c173105a1bb2e`, `2708beecbceeb03409bd29f4ec20e06581ed10da` — `VoiceAudioPreprocessor.kt`: explicit PCM encoding/alignment/finite-value/sample-rate/channel validation and 5-minute/128-MiB decoded bound.
- `407fad4b1ce230d821801cf91403a3b2b31f6eca` — `VoiceAudioPreprocessorTest.kt`: PCM downmix and bound tests.
- `5cf81cd0033ad9d63d7c03bbde11c1c7649de468` — `LocalModelEngine.kt`: direct-answer `ThinkingConfig(false)`, model-load/backend/prompt diagnostics.
- `9d81c4b674c600a3a191e4e9e1fa1b101c68f9ff`, `a99642bc123d74b50867efedc702df10d2e72d76` — `MainActivity.kt`: local backend/load/prompt and shared cloud first-chunk/end-to-end timing UI.
- `1625d88faec36c499424d036db689e752791f35e` — `DEVELOPMENT_RULES.md`: version-neutral active-plan references and 1.1.2 quality gates.
- `eb38f17423f6aab63a3b53e4af5d87491ee744a9`, `195373d9d049155f2f78878e5ec76c449ec12987` — this plan and the 1.1.2 final audit checklist.
- The 1.1.2 branch currently includes the 1.1.1 baseline and progress UI commits through `d1c27af8a6dd62460fc85f9629d2921a8fbda780`; the 1.1.1 PR remains Draft.

## Additional source references reviewed
- LiteRT-LM 0.18.0 Kotlin API: https://github.com/google-ai-edge/LiteRT-LM/blob/v0.18.0/kotlin/java/com/google/ai/edge/litertlm/Config.kt
- Qwen3-0.6B LiteRT model card and artifact compatibility notes: https://huggingface.co/litert-community/Qwen3-0.6B
- Pinned upstream MECT-B2 loader/free implementation: https://github.com/Zyphra/ZONOS3-Mini/blob/a50e14117d99181ba7f28047b451ba03ba1a09a9/servers/ggml/src/spk-encoder.cpp


## Work-package checkpoint — speaker profile integrity and vault recovery (2026-12-14)

### Additional correctness issue found
- The previous `prepareVoiceReference()` wrote a newly prepared encrypted WAV over the active file and only later deleted the old embedding. A process death in that gap could leave an embedding generated from a different reference. Its failure handlers also deleted the previous prepared WAV and embedding even when analysis failed before a replacement had committed.
- TTS paths previously checked only whether an embedding file existed; they did not prove that the embedding belonged to the active prepared reference.
- Voice-vault decryption used `getOrCreateKey()`. If the Android Keystore alias was missing, decryption could create a replacement key and then fail authentication against old files, hiding the true missing-key condition. Key creation was synchronized per vault instance, not across multiple instances.
- Voice-profile deletion performed file and preference I/O on the UI thread.

### Changes now present
- Prepared references use two encrypted slots (`a`/`b`) and an atomic SharedPreferences pointer/generation commit. New preparation writes the inactive slot first; until the pointer commit, the old prepared reference and matching embedding remain active. After commit, the old embedding generation is invalidated before it can be used. Startup reconciliation removes inactive/orphaned slots and legacy prepared files.
- Each embedding stores the generation of the prepared reference from which it was extracted. All TTS entry points now go through `hasUsableVoiceEmbedding()`/`loadVoiceEmbedding()`; mismatched generations, pending invalidation, missing files, malformed 192-float payloads or non-finite values are rejected. Temporary plaintext envelope/embedding buffers and invalid float arrays are wiped.
- Existing 1.1 profiles are migrated once. Legacy migration accepts only an embedding whose file timestamp is not older than the prepared reference, catching the old crash window where a new prepared WAV could coexist with a stale embedding. If stale, the embedding is invalidated and must be re-extracted.
- Import/delete operations set a per-language invalidation marker before removing profile assets. If process death or deletion failure interrupts cleanup, TTS remains blocked and startup recovery retries. Profile deletion now runs on the verification worker instead of blocking the UI.
- The portable restore rollback preference journal now understands Boolean and the new slot/generation/invalidation keys.
- Vault decrypt paths use `getExistingKey()` and never create a key. New key creation is allowed only if no encrypted `.venc` assets exist in the guarded profile directory. A process-wide lock serializes key creation across vault instances. Instrumentation tests use a dedicated test alias, never the production voice-vault alias.
- New tests cover generation matching/stale rejection/legacy timestamp migration; Android instrumentation covers missing-key fail-closed behavior, no ciphertext replacement, and concurrent vault instances. Existing atomic replacement, GCM tamper and AAD isolation tests remain.
- Relevant exact commits: vault fail-closed `ac7531954803231d6beb78d90b1d3d59e848ee1c`; isolated guard directory `5a204defd72add66372b82a10ed1dc0d893b6a61`; missing-key instrumentation test `a46dcefe5a45d2d11bd3cafc83a8052c57a62609`; process-wide key lock `f589cb56df665abb536f0481df59e41ba59a602d`; concurrent-vault test `f011ecd7201a729a66c0f34e401b56cb24f28bd5`; generation policy/test `307cc1d0323e66d1e7ac0967209a839daf52ce07` / `b501f48eef99b18727f91cfbdc884b4a6411f81b`; startup slot recovery `dff1798abee231a140d8ab3e9e9ff065d343b457`; versioned slot commit `4265a4303bec50ffb934aaa9014b0fea35edf76e`; slot reconciliation `23681a5ce9fc6d1c94b4721ddaa220083aedb8c8`; embedding generation binding `3fcb5daca8a32e497e633b207b01648ec82ce000`; TTS generation checks `2a1cbc99310c329990201e224777267c759ec002`; import/delete invalidation `3bcf125d5364072ae319db2f8703d31d68dc98ea`; status `4704ca01eaa27d4b016a9f50f3368a9f140b620e`; restore rollback metadata `59b0d774fbd4b9de6c74d193775c855ce8795647`; slot temp cleanup/test `73d0a7b02e424f4f52d1241eaa947a4769710129` / `3790c929167a585acf34511a77a2c68a5ed0e1da`; legacy timestamp guard/test `6aec24a37346f49b9507945196cbfd5a701b5875` / `2e7cc767116a2f096bd5765e3277e68e7b2ea58b`; stale embedding rejection and memory wiping `c727d45401afa5974303cd40f84a9e86acc56319`; generation precheck `aaf5faa34f0e31ab6093b2769b69e5e6ff3b2a0b`; background-safe async deletion `bbb18112e90c75ff7a38613cc648afb73dcac123`; import status `c46a3bdae8a9949467acbd82df48b4910836faac`; interrupted invalidation recovery `cf9c95d372d9068ca15d6760e6bf5a01c55d5ee2`; operation serialization `baca7528ad38ea1c44682282a7b4449d43838300`; legacy re-extraction preservation `dbd5e3a24dfbe9e77f495e43f71b4b970967c744`; isolated test alias reset `9eb5e6e9ba2208a456f05bb98b2194fe2f96965d`.
- Not yet run: instrumentation tests, JVM tests, Android compile, ARM64 build, restore-rollback fault injection, or ROG Phone 7 device checks. Do not mark the new profile generation flow as passed until these gates run.

### Direction review
- This is reliability work within the requested 1.1.2 speaker-extraction audit. It does not change the cloud model strategy or 1.1.1 release scope.
- Old encrypted voice files are preserved if a new preparation fails before its generation pointer commits. If the Keystore key is missing, old encrypted files remain untouched and the app refuses to create a replacement key over them.
- Next: complete source review of import/delete recovery and every TTS entry point, then run the focused JVM and Android instrumentation suite at the next authorized validation checkpoint.


## Repeatable target-device speed comparison
Use the same model artifact and phone, keep thermal state and power mode comparable, and separate first cold load from warm turns. Run each prompt at least five times after one cold-start sample; record median and slowest run rather than relying on one response.
1. Short Chinese request: `把“我今天要上班”翻译成自然的意大利语，并解释动词。`
2. Short Italian request: `Che differenza c'è tra essere e stare? Rispondi in modo semplice.`
3. Medium tutoring request: `用中文解释 passato prossimo 和 imperfetto 的区别，各给两个日常例句，并指出中文母语者容易犯的错误。`
4. Multi-turn follow-up: ask a second question that refers to the previous answer, to observe context/prompt growth.
- Compare previous thinking-on APK vs the new direct-answer profile on identical prompts. Record cold model load, end-to-end first chunk, inference first chunk, total generation time, output chars, inference chars/s, backend, prompt chars, PSS and thermal state.
- Run the same prompts through Gemini and Groq when configured; record provider, end-to-end first chunk, end-to-end completion time, output chars and network conditions. Do not mix cloud end-to-end throughput with local inference-only throughput.
- No default thread-count, model-artifact or output-token changes until this comparison is complete.


### Benchmark scoring rubric and repeatable run procedure

For each of the four fixed prompt classes above, capture one cold-load sample for the first run after model reload, then at least five warm-turn repetitions with the same model artifact, backend, output budget, learning mode and comparable thermal/battery/background conditions. Run the same suite separately for each supported backend; do not mix GPU and CPU results.

Record the median and slowest warm run for end-to-end first chunk, inference first chunk, total generation time and character throughput. Also record model-load time, prompt/context character count, output character count, backend, PSS/peak PSS, thermal state, battery/power mode and any error. Record CPU thread count only if the pinned LiteRT-LM API exposes a supported setting; do not invent or apply llama.cpp-only flags. Cloud results are separate and must include provider, network conditions, end-to-end first chunk and end-to-end completion time.

Score each output from 0–5 on:
- Factual and grammatical correctness (no invented facts; Italian forms and examples are correct).
- Relevance and instruction adherence (answers the requested task without unnecessary drift).
- Chinese explanation clarity (when Chinese is requested; concise, understandable and pedagogically useful).
- Italian naturalness and level appropriateness (natural phrasing and suitable A1/A2 explanation).
- Context continuity (for the follow-up prompt, correctly uses the previous answer without confusing unrelated context).

Keep quality scores separate from speed metrics. A faster run is not an improvement if correctness, explanation quality or context continuity regresses. Retain the current safest configuration if results are inconclusive; adopt tuning only when the median improvement is repeatable in at least two prompt classes and no material quality, stability, memory or thermal regression appears.
 
### Supplemental exact commits for the profile migration path
- `1443fa9736998e418676f65807fec9b9e4284d1c` — add generation-aware profile helpers and stale-embedding protection.
- `a0e2579c87f8e997eba7f870de3af2d861d41689` — invalidate old profile after successful source import.
- `4039b5f7917f917267a214a297a0fa1a26bd6aa5` — clarify profile readiness and extraction status.
- `5561a9a796a7fd8e99992bfe247bfa7950a68e66` — distinguish encrypted source commit from later cleanup failure.
- `065417c3a76e070da267469c64b90f07c8ff292e` — switch instrumentation to a dedicated non-production alias.
- `c24fc3f01fd1794262f3f73fadbe723b0ca1d949` — record profile generation/Keystore work-package checkpoint.
- `494ebd42e27c992820c3a8f8b3f441022d9aa868` — record profile generation acceptance gates.
- `c7e99be80d35adf441af2ae925968118768b97db` — add shared profile integrity and response-latency rules.
- `945e18eccde9c341ea49653f3d46277a7672a227` — add local/cloud response timing acceptance checks.
- `abebacb0becb79848163ee891e0d63e3284fdedd` — record exact commits and streaming metrics.
- `d9665ae486b8104f492fb09b9467756cdc1f7510` — pin full SHAs and add repeatable device benchmark protocol.
- `60457e7a4f01bdfe5016cf3434effba642ac41bf` — add fixed ROG Phone 7 benchmark checklist.


### Final source-review refinements before CI
- `5082b0d1c3c53453d64fe8ef6bd952d6c5e00e71` bounds encrypted embedding file reads to 2 KiB before loading.
- `dba2a6aef1643b5e77b13e1b26301e91bb6f01b8`, `9e5cb9bdeb8ae8a63e27d58c829a58436ed9283a`, `9be10e121657aa45504767fd8e3713d0820bdc96` add a non-mutating Keystore status check and validate that the existing AES-GCM key can initialize; no replacement key is generated by status inspection.
- `89f740582d184cea1b8c502645268e8c3ac37451`, `a66e2d9787e10d3bbaabed4b5a64e845e7667fc3` show missing-key warnings only when encrypted voice assets actually require that key.
- `b2f151a4748e0cab50a31c12e87c8c7c0867f60d` extends cleanup coverage to both encrypted prepared-slot temporary files.
- `ee2a7544ce22f1779100cd6a7f5b4ab702f65397`, `f2ca51ef01bc0a753c84582c250999a90df757a8`, `f8376396518baa147a3303a9a2ee84071cbb67eb`, `63bd1169ad55feb9cfb099b15016526f93d27e5f`, `94499512de9fb36af2d0b7795bbcac001104ffc7`, `d2b119f3dfb20dbabed0338cf9299444e6ae4dda` refine local/cloud timing labels: current-turn request-plus-memory characters are not total conversation context; model load is labeled as the most recent load; local metrics now show end-to-end completion and inference-only throughput separately.
- Source review confirmed `AndroidManifest.xml` sets `android:allowBackup="false"`; voice vault files are internal app storage and the custom portable backup excludes voice samples/embeddings.
- Current 1.1.2 branch head at this checkpoint: `d2b119f3dfb20dbabed0338cf9299444e6ae4dda`.
- Validation remains pending: no Gradle build, JVM test, Android instrumentation test, ARM64 build, emulator run or ROG Phone 7 acceptance has yet run against this 1.1.2 head.


## Current execution status — after source-review completion
- **Speaker pipeline source audit:** completed across import, encryption/decryption, PCM decode/downmix, VAD/preparation, MECT-B2 integrity verification, JNI load/extract/free, embedding persistence, all TTS consumers, profile deletion/invalidation, interrupted-process recovery, app lifecycle and resource leases.
- **Concrete source defects:** corrected in this branch, including missing-key replacement behavior, stale embedding/profile pairing, preservation of old profiles when preparation fails before commit, PCM format misinterpretation, production Keystore alias use in tests, and main-thread profile deletion.
- **Chat responsiveness instrumentation:** local Qwen direct-answer mode and backend/load/first-chunk/total/throughput/PSS diagnostics are in place; cloud SSE first-chunk and end-to-end timings are in place. These are measurements, not proof of speed gain.
- **Automated validation:** pending for the 1.1.2 head. The successful Android and ARM64 runs cited above belong only to the 1.1.1 baseline commit `d1c27af8a6dd62460fc85f9629d2921a8fbda780`, not this branch.
- **Device validation:** pending. No new 1.1.2 APK has been installed on ROG Phone 7; no measured speed improvement or speaker-extraction success is claimed.
- The earlier checkpoint's “Next: finish source review” is superseded by this status. Next action is to run the focused JVM and Android instrumentation gates plus the Android/ARM64 CI build for this coherent 1.1.2 work package, then fix only observed failures before the ROG Phone 7 A/B run.


## Additional recovery-order issue found and corrected (2026-12-14)
- A final lifecycle review found that startup inactive-slot cleanup had been placed in the early temporary-file cleanup path, before asynchronous portable-restore journal recovery. That could delete an inactive encrypted speaker slot that a pending restore rollback still needed.
- Moved inactive-slot reconciliation to the restore listener, after successful recovery completion. On recovery failure, cleanup is skipped and rollback assets remain untouched.
- Speaker profile migration, reads and extraction now fail closed while restore recovery or a backup/restore operation is active. Import, prepare, delete, TTS and backup entry points are blocked until the relevant storage operation is complete.
- Added a pure policy gate and JVM coverage for active backup/restore and failed recovery states.
- Exact commits: cleanup ordering `982b045ac4075461f257db2efc5796b97f7ffbe5`; policy gate `6e6cb581a56f2b79f521a783f66fe336a3d460fc`; policy tests `3ebaf5f9a8a758913f0da828e39e82b89493ea0c`; operation guards `a4c1a64d109e1ce4d415ac8dc86f848f8be4c3b0`; active backup/restore gate `a4b31b5cde71248d1e6fbeec2c979f486994ade3`; test `16786c52354094b81b05f99298a79883bfbc101f`; UI/lifecycle integration `e8631d2d3939765fe47f7dbd9c9f396d0858ba86`.
- This corrects the startup ordering before any 1.1.2 APK is delivered. The recovery-order fix itself is source-reviewed but still awaits JVM/Android/restore-fault-injection validation.


## Additional work-package checkpoint — atomic imported-source generations (2026-12-14)

### Defect found during follow-up review
- Imported source audio was encrypted directly over the currently referenced fixed filename, then the SharedPreferences pointer/metadata was committed. If that commit failed or the process died between file replacement and metadata commit, the prior source file could already have been overwritten while metadata still described the old source.
- A related durability edge existed in prepared-reference slot cleanup: Android SharedPreferences may update its in-memory map even when `commit()` returns false. Deleting the previously active slot based on that in-memory pointer could leave the durable old pointer referencing a deleted slot after process restart.

### Changes
- Each imported source is now encrypted to a unique generation filename. The active source filename, metadata and `profile_invalidated` gate are committed together; old prepared/embedding assets cannot remain usable beside a newly committed source.
- Old source generations are removed only after the pointer commit is confirmed. If `commit()` returns false, both encrypted generations are retained; startup reconciles against the durable preferences.
- Added allowlisted cleanup for orphaned imported source generations. It preserves the active source, the other language, unrelated files and temporary suffixes.
- Prepared-reference slot cleanup now runs only after a successful durable pointer commit. If commit fails, both encrypted slots remain; startup reads the persisted pointer and removes the inactive slot safely.
- Startup cleanup now first recovers interrupted invalidation, reconciles imported source generations, then removes inactive prepared slots.
- If the app moves to background while synchronous JNI embedding extraction is running, the returned embedding is no longer committed after JNI returns; the native call itself cannot be interrupted.

### Relevant commits
- Orphan source cleanup helper: `b79419a09eca00e932b10d63dee252a08b7e13ab`
- Orphan source cleanup test: `8e558417f7a71548d83da3392e3b9ac13724253e`
- Atomic source pointer and invalidation gate: `cac37bb9dfc57858e0996b06694f6bdc3df2890e`
- Durable preference commit handling: `3466351ac537e9a68df30b1f3ec1c0aae5766d1c`
- Import commit flag scope correction: `53742cb4efc062e8bace354c37b11d35b3bbc365`
- Startup slot reconciliation and comment correction: `b49f1eb632211431ad9e5ca108eb48c7ef1b8a60`
- Background-after-JNI persistence guard: `369ba645d23dd639c45eb985f9a732d88ac0b2d4`

### Validation boundary
- These changes are source-reviewed and fetched back, but they were committed after the successful CI head `5d08c480f764bf81d10abfdbc362579f48ddf50f`. They are not yet covered by that CI run.
- Next gate must run JVM tests and Android/ARM64 builds for the new head. Android Keystore instrumentation is compiled by the current workflow but is not executed on a hosted device; a device/instrumentation run remains required.
- No ROG Phone 7 audio import, crash-recovery, feature extraction, TTS, or latency benchmark is claimed.

### Direction review
- This remains within 1.1.2 speaker-profile integrity and response measurement; no new user-facing feature scope was added.
- No APK/device speed improvement is claimed until identical prompts are measured on the ROG Phone 7.


### Restore-recovery ordering correction
- Follow-up review found that source/slot reconciliation was initially placed in the early startup temp-cleanup hook, which runs before the asynchronous portable-restore rollback journal is recovered.
- Moved all permanent voice-profile reconciliation to the restore listener. It now runs only after interrupted restore recovery has completed successfully and while no backup restore is active. The early startup hook is limited to known transient/cache cleanup.
- Commit: `15dff4e3105657c4a9882a8e1fb608b3524db7fa`.
- This preserves rollback-owned voice files and preference snapshots until the restore transaction has either recovered or explicitly failed closed.


### Legacy plaintext and Keystore guard follow-up
- The old Italian single-sample path `my_voice_reference.wav` could remain as plaintext after a successful replacement import because it is not one of the encrypted source-generation names. The orphan-source cleanup now removes it only when a new Italian imported source is active; it preserves it when no replacement exists and does not touch it during Chinese-profile cleanup.
- Voice-vault key creation now fails closed if the guard path exists but is not a directory, cannot be listed, or its parent cannot be inspected. It no longer treats a failed directory listing as an empty vault.
- Added tests for legacy plaintext cleanup conditions and an Android instrumentation case for an uninspectable vault directory.
- Commits: legacy cleanup `4446703845bdcfdbfd727f91b6b96aed448df3ae`; cleanup test `fc7a4bbb2c6b954da4e32ad5f776d6c214a3e311`; Chinese-profile preservation assertion `a52214ade960fb7950c9daab884e683a716ec38a`; fail-closed vault directory check `5a0b60cdb07f825cdecf2306b83fc28d132d944a`; instrumentation test `749cd3fc1700468cb2feffb6890d99022f287405`.
- Still requires the latest CI and a real Android Keystore instrumentation run; no device result is implied.


### Import plaintext staging hygiene and resampling limitation
- The source-copy buffer used while importing audio is now wiped in a `finally` block. Import will not commit the new source pointer if the temporary plaintext staging file cannot be deleted; startup cleanup retains a recovery path for interrupted staging.
- Commit: `799a97a003cb6325eb0b84707ee830ec9ec38ba1`.
- The current 16 kHz conversion uses streaming linear interpolation, not a high-order anti-aliasing FIR resampler. This is bounded-memory and fast, but its audio/embedding quality across 44.1/48 kHz sources should be checked on real recordings before replacing it with a more expensive filter. No quality regression or improvement is claimed from source inspection alone.


### Stacked-PR validation routing
- PR #139 is now correctly based on `feat/v1.1.1-gemini-groq-router`, so its review diff contains only the 1.1.2 delta instead of duplicating all 1.1.1 files.
- This exposed workflow filters that previously accepted only `integration/v1.1-final` as a pull-request base. Added the 1.1.1 branch as an allowed base for both standard Android/unit-test validation and ARM64 native validation.
- Commits: cloud validation filter `cf4580296030d82387c889b038822be983aa030f`; native validation filter `2a3942c7f300d4d58a5b0cbf7d51592bae49901a`.
- Fetch-back confirmed both filters. The latest run must still prove both jobs execute on the stacked PR; a skipped workflow is not a pass.


### Interrupted profile deletion and source-path hardening
- Follow-up review found that the earlier invalidation marker recovered prepared audio/embeddings but did not remember whether the user had explicitly requested full profile deletion. A process death between derived-asset cleanup and imported-source deletion could therefore leave the imported audio behind.
- Full deletion now commits a paired `profile_invalidated` + `profile_delete_pending` marker before removing any files. The recovery path removes prepared slots, embeddings, imported encrypted source and the legacy Italian plaintext source, then clears metadata/markers only after file deletion succeeds. Import replacement continues to use invalidation-only semantics and preserves the newly active source.
- The new marker is included in portable-restore preference rollback. Imported source names are allowlisted to the old fixed encrypted filename or a generated UUID filename; arbitrary paths cannot be used for decrypt/delete.
- Added pure policy tests for paired delete markers and source filename allowlisting.
- Commits: deletion transaction/recovery `3fe43c0f66b44f018b94c7006f3bf66afd0b2d4c`; rollback marker `b8b4fce461f3de9c41f65d3e16da882229d01827`; clear markers on successful delete `182b954a04f5f3290453483935b45d6af7a349ac`; source-path allowlist `fa1353607bb7fdf640ba6445aef1a862e2302c94`; policy/test `ff9cb95c9f76375cdc54bfe1680963b71918d170` / `6628d04117b5fb3d666210bf0b8973836d2cda2b`; recovery marker policy/test/use `505a9b01910c9d4d82155a0a7a974b7bea042907` / `226cd7a68a725e1ee68f9f7543af7df01350185e` / `516c2385452311b49b4d1139c1d84bcf51ab0b19`; final delete status/path cleanup `ddad88d0593c4c4489a4503876fde586b816ac45`.
- Still requires CI and a real process-death fault-injection/device test; no deletion recovery pass is claimed yet.


### Source-name validation and recovery-status follow-up
- The imported-source cleanup now receives the active name only after it passes the same allowlist as decrypt/delete. Invalid preference values cannot cause the legacy sample to be treated as superseded.
- The voice status page explicitly reports a missing/invalid imported-source record and asks for re-import rather than silently presenting it as an empty profile.
- Commits: validated active-name cleanup `fe9e64e2e90932f10946480fc1e15723f6ea8a43`; invalid-source status `02111a1828ab2a9b3a389b45ae7dc414c39c20c1`.


### Bounded audio decoder stall handling
- The MediaCodec decode loop previously only detected timeout after input EOS. A decoder that stopped returning input buffers before EOS, or repeatedly returned empty output buffers, could keep the preprocessing worker occupied indefinitely.
- Added a monotonic 60-second no-progress timeout checked on every loop; queued input, output format changes and decoded PCM count as progress. It does not impose a total duration limit beyond the existing five-minute/128 MiB source bounds.
- Commits: `215017eba1ffda79f977bc938280d5c4e5229927`, loop-wide check `cd3700c5990fa227c8964455e893d14700eb97eb`, timeout constant `e2a9b42b62faa4580754ddee8ca2d7645eeb14c2`.


## Automated validation checkpoint — exact branch head 80c8d7f (2026-12-14)
- GitHub Actions validated exact PR head `80c8d7f527318b7245684b14c015d5f1845848bb`.
- Android workflow run `49245749266`: job `android` completed successfully. The workflow step running `testDebugUnitTest`, `assembleDebug` and `assembleDebugAndroidTest` succeeded, and the installable debug APK/test APK artifact was published.
- ARM64 workflow run `49245749269`: `prepare-native` and `build-native-apk` both completed successfully. Native-enabled ARM64 Debug APK metadata, native library and checksum verification passed; artifact published.
- Artifacts: `italian-ai-v1.1-debug-apks` (ID `16730964904`, SHA-256 `c05c50538e798dc2addf8e903d96f95f6e730f4b1baf825857c097a13752f2ad`) and `personal-ai-native-tts-debug-apk` (ID `16730614629`, SHA-256 `7a005254271f85dc5184c74b7b3a65243c5fe4676bd4429e52e42e7f9e967043`). These are CI artifacts, not yet installed or exercised on ROG Phone 7.
- Android workflow assembles the instrumentation APK but does not execute Android Keystore instrumentation tests on a hosted device. Those remain pending alongside process-death/restore fault injection, real imported audio extraction, ZONOS3 PCM playback and the latency A/B benchmark.
- Source-review follow-up confirms the pinned native speaker encoder reads the bounded mono PCM16/16 kHz WAV, returns exactly 192 finite floats, wipes temporary native audio/embedding buffers, and frees partial encoder state on load failure. The Android-side extraction flow releases the encoder in `finally`, rejects stale profile generations, and does not commit if the app moved to background during synchronous JNI extraction.
- Local Qwen direct-answer configuration and performance instrumentation are compiled successfully. This is not a measured speedup. No before/after device benchmark has been run.
- Next: use the published ARM64 APK for a focused ROG Phone 7 acceptance pass, then record measurements and only optimize a demonstrated bottleneck. Do not start another identical build unless source changes.


## User-approved 1.1.2 scope freeze — 2026-12-14

The authoritative scope and delivery boundary is now `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md`. This section supersedes any narrower wording above that could be read as excluding the approved UI/navigation/theme and unified test-center work.

Included in 1.1.2:
- Complete the approved pale-blue UI refinement on actual screens, with crisp low-shadow surfaces and cross-state review.
- Rebuild Tool Center as a responsive two-column category-card grid; category pages use concise vertical lists and feature pages own real operations.
- Organize ASR, TTS, speaker cloning and voice runtime status under Voice Center.
- Simplify speaker cloning to one user-facing import-and-clone workflow that automatically analyzes/prepares audio, extracts the 192-dimensional profile, encrypts/saves it and verifies TTS usability.
- Implement one global Performance & Test Center as the only manual test-launch area: full system test, individual module selection and shared history. Module pages show health/latest results without duplicate manual test buttons.
- Automatically smoke-test a model after install/update/reload; this remains distinct from performance benchmarking.
- Add persisted Light, Dark and Follow system themes with real screen-family adaptation and task continuity.
- Retain the existing speaker reliability and local/cloud responsiveness work, and complete ROG Phone 7 A/B measurements before making device-performance claims.

Scope freeze: no new product feature expansion beyond this list without explicit approval; new ideas move to 1.1.3. Defect, security, compatibility and acceptance-gap fixes remain in scope.

Implementation order: reconcile the stacked PR dependency; inventory screen/navigation and runtime ownership; prioritize completion of the WP-A/WP-B visual workstream before the first integration; continue non-conflicting WP-C–WP-F audit and reliability work in parallel; once both visual and runtime/test exit gates are met, perform one coherent integration build; deliver a native ARM64 APK with exact source SHA, checksum and honest device-test status.

The current Tool Center source audit confirms that controls are still built into one long `toolsContent` column and the speaker-clone flow still exposes separate analysis and extraction buttons. These are open implementation items, not completed features.


## Implementation checkpoint — Tool Center navigation batch 1 (2026-12-14)

- Commit: `e06da6b0cacdaf2515fc319e00189324b1889219`.
- Updated `MainActivity.kt` to replace the single long tools column with a two-column category landing page, category pages and individual feature pages.
- Added real navigation for AI/models, Voice Center, OCR shortcut (reuses the existing chat image/OCR flow), data/storage, app settings and performance/diagnostics.
- Split existing content into feature sections for offline ASR, speaker profiles, voice-model management, long-term memory/summaries, conversation history, backup/restore, device diagnostics and local data management.
- This is a navigation foundation using existing controls; it does not yet complete the global full-system/module test runner, automatic model activation tests, automatic one-step speaker-clone workflow, or theme modes.
- Validation for this source commit: Cloud AI PR validation run #697 and ARM64 native workflow run #956 were started; final conclusions must be fetched before marking this batch passed. No device visual acceptance is claimed.


## Implementation checkpoint — automatic speaker-clone workflow (2026-12-14)

- Commit: `fda387e62d1576ea6ff94217be9a2057b0ddb308`.
- Replaced the separate per-language import, prepare and extraction user actions with one import-and-create-profile action.
- A successful encrypted import now schedules local quality analysis/preparation; a committed prepared-audio generation then schedules MECT-B2 extraction.
- The encrypted 192-float embedding is read back through the vault and checked for generation binding, exact dimension and finite values before the UI says it can be used as TTS input.
- The status text explicitly distinguishes profile/decryption readiness from actual ZONOS3 generation and playback. Native PCM generation remains a separate acceptance gate.
- Source review only: no Kotlin compilation, focused unit suite, CI build or ROG Phone 7 test has been run for this commit. Do not start a build for this isolated batch; continue the remaining planned work and validate at the coherent integration checkpoint.

- Follow-up commits `87e2d91b20ce9013211120075b46610b3afd4ee4` and `a84820b827fe69060facdd2ba789fa1eb0bfa716` make the automatic path start preparation directly without flashing a confirmation dialog and fix its explicitly labeled early return. A source-level delimiter scan is clean; compilation and runtime validation remain pending.


### 1.1.2 follow-up: silent native speaker-profile PCM check (2026-12-14)

Implemented in source commits `17b472c5aced80ecdbf22120d332515012b7d123`, `744fb2392ec98daac62940b74c549b5b722946e8`, and `24856deacd7a486897ead390703960e3dfdf74b8`:

- Persist a per-language pending PCM validation after a new encrypted speaker profile passes its 192D decrypt/read-back and generation checks.
- If ZONOS3 is not loaded, wait; trigger a retry after successful native runtime load or when the app returns to foreground.
- With ZONOS3 resident, use the shared MANUAL_TTS lease and actual JNI generation for `cmn` or `it`; validate PCM and wipe temporary buffers. Do not instantiate AudioTrack or play audio.
- Persist and display each language's validation result; clear stale results when a new prepared reference generation replaces the old one.
- Keep foreground, backup/recovery, runtime readiness and cancellation guards. This is not a listening/playback acceptance test.

Validation status: source-level delimiter/string scan passed. Kotlin compile, unit tests, successful CI, installable APK and ROG Phone 7 checks remain unverified; see the final audit checklist for the evidence boundary.


---

# 1.1.2 Project Handbook — authoritative delivery contract (2026-12-14)

> This section is the controlling project brief for all remaining 1.1.2 work. It supersedes the narrower initial objective at the top of this historical plan. If an older checkpoint conflicts with this contract, follow this contract and the linked detailed specifications.

## 1. Product outcome

Deliver a **complete, integrated, installable ARM64 native-voice Android APK for ROG Phone 7 real-device acceptance**. The deliverable must implement every item in the frozen scope below with real behavior, working controls, truthful status and recoverable operations. A navigation shell, static UI, mock result, standard non-native APK, source-only commit or CI build alone is not the 1.1.2 completion deliverable.

The first post-integration action is a status report and confirmation request, not an APK delivery. After the user authorizes the next stage, performance feasibility and optimization take priority; any benchmark build and the eventual ARM64 native-enabled candidate APK require explicit authorization. Report device-only checks honestly and do not label them passed before the user tests them.

## 2. Authoritative documents and precedence

Every development batch MUST read this handbook and `DEVELOPMENT_RULES.md`. The detailed requirements are:

1. `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md` — frozen product scope and delivery boundary.
2. `docs/TEST_ARCHITECTURE_V1_1_2.md` — test-center architecture and test outcomes.
3. `docs/UI_DIRECTION_V1_1_2.md` — product-wide visual direction and approved Tool Center Scheme B reference.
4. `V1_1_2_FINAL_AUDIT_CHECKLIST.md` — executable acceptance checklist and evidence ledger.
5. `DEVELOPMENT_RULES.md` — mandatory engineering, security, CI, test reuse and reporting rules.

Precedence: this handbook defines the release outcome and work packages; the scope-freeze document defines included/excluded product behavior; test/UI documents define their specialist acceptance criteria; the development rules define how work is executed. A checklist item can be marked complete only with evidence. If a conflict is discovered, stop and reconcile the documents before expanding implementation.

## 3. Frozen 1.1.2 work packages — all required

### WP-A — Product-wide UI quality
- Apply one coherent, polished visual language to real Android screens: chat/tutor, learning home, curriculum/lesson, vocabulary/review/mistakes, image/OCR, Voice Center/model management, Tool Center/category/feature pages, Performance & Test Center, AI/provider settings and general settings.
- Preserve the approved cool-blue identity while using clear neutral surfaces, crisp thin borders, restrained elevation and readable typography. Remove washed-out shadows, glow, blur and unintended tonal overlays.
- Tool Center MUST use the approved Scheme B: responsive two-column category-card grid; consistent blue line icons; clear bright titles; short muted descriptions; six frozen categories; correct navigation and back path. Light mode uses the same composition with adapted surfaces.
- Implement persisted Light, Dark and Follow system modes. Dark mode must be intentionally designed, not mechanically inverted. Theme changes must not interrupt active work.
- Review real normal/selected/pressed/disabled/loading/empty/error/success states, accessibility labels, 44–48dp touch targets, font scaling, keyboard/insets, scrolling, navigation and task continuity. Screenshot review is required; token-only changes do not pass.

### WP-B — Tool Center information architecture
- Landing → category → feature page, with correct back navigation and state restoration.
- Frozen categories: AI and models; Voice Center; Image and OCR; Data and storage; App appearance/settings; Performance and Test Center.
- Category pages use concise feature lists; feature pages contain the real operation and status.
- Do not duplicate curriculum, vocabulary or mistake-review learning workflows in Tool Center. OCR reuses the existing chat image-recognition path; do not create a second OCR engine.
- Downloads, audio analysis, model loading, extraction and tests continue or recover across navigation according to lifecycle rules.

### WP-C — Voice Center and one-step speaker cloning
- Voice Center groups offline ASR, TTS, speaker profiles/cloning and voice-runtime/model status.
- One import action per language starts the real pipeline: inspect audio → analyze speech/quality → prepare bounded mono 16-kHz PCM16 reference → obtain/verify MECT-B2 → extract 192-dimensional speaker embedding → encrypt and persist → decrypt/read back and validate generation binding → verify actual TTS profile usability.
- Chinese and Italian profiles are independent. Failed replacement must preserve the previous valid profile. Handle cancellation, restart/process death, background transitions, deletion/recovery, temporary plaintext cleanup and exclusive resource ownership.
- MECT-B2 is a speaker encoder, not a TTS model. Do not automatically download the large ZONOS3 TTS model as part of importing a voice sample.
- Native TTS verification must call the actual JNI generation path and validate real PCM. PCM generation, AudioTrack playback and subjective audible quality are separate gates. Never auto-play imported samples or generated validation speech.
- Progress must show truthful stages and elapsed time. Use indeterminate progress for work with no measured progress callback; never invent percentages.

### WP-D — Unified AI Performance & System Experience Center
- Exactly one global manual test center and one shared history/result store.
- Provide: (1) manual full-system test; (2) manual individual-module tests selected within the same center; (3) automatic lightweight model-activation smoke tests after install/update/reload.
- Full-system coverage includes applicable AI/provider routing, local model, ASR, TTS, speaker cloning, OCR, data/storage and stability checks. Show scope and expected duration; report each case independently.
- Module tests run only the selected module, use real operations, can be cancelled, use shared resource gates and release resources safely.
- AI suite uses fixed revisioned T01–T05 cases: translation, grammar explanation, correction, context retention and offline answer. Gemini, Groq and local Qwen are reported separately with confirmed actual backend/model. Use five warm runs and separate cold-load timing; report median and range, first chunk, completion, character throughput and PSS where available.
- ASR checks real Chinese/Italian inference and audio processing. TTS checks real native PCM; playback-state checks are separate from physical listening. Speaker tests cover extraction, encryption/readback and TTS usability. OCR uses representative local images. Storage tests cover persistence/backup/recovery.
- Model activation smoke test checks exact artifact identity/integrity, runtime load, one minimal real model-specific operation and output validity. It is not a full benchmark and must not auto-run lengthy tests.
- Feature pages show live health/latest result and link to the center; no duplicate manual test-launch controls or independent histories.
- Outcomes must distinguish Passed, Failed, Not tested, Skipped/not applicable, Needs physical-device check and Cancelled. Skipped, stale or device-only evidence is never a pass.

### WP-E — AI responsiveness and local/cloud runtime
- Preserve the provider-neutral router and user consent/security rules. Gemini, Groq and local Qwen are measured independently; no silent paid requests or unapproved provider failover.
- Local Qwen uses the approved direct-answer configuration and reports backend/model, load time, first chunk, total time, output characters/throughput and PSS with accurate labels.
- Cloud streaming reports first streamed chunk and end-to-end completion separately. Do not call character throughput token/s.
- Adopt runtime/model/thread/cache changes only with repeatable ROG Phone 7 evidence and no unacceptable answer-quality, memory, thermal or stability regression. No speedup claim without target-device A/B results.

### WP-F — Privacy, security, persistence and reliability
- Keep voice samples and speaker embeddings local and encrypted at rest; clear transient plaintext/PCM/embedding buffers on all terminal paths as far as platform APIs permit.
- Never upload recordings, speaker embeddings, private learning history or the full vocabulary database as part of tests. Cloud tests require the relevant provider to be explicitly enabled and consented.
- Preserve secrets in Keystore-backed storage; do not log credentials or sensitive audio/embedding contents.
- Keep download revisions, hashes, sizes, ABI and toolchain pins verified. No weakening checks to obtain a green build.
- Background tasks, cancellation, process recovery and navigation must not create duplicate jobs, lose durable state or leak AppWorkGate leases.

### WP-G — Integrated build and delivery
- Reconcile the stacked 1.1.1 dependency; do not merge 1.1.2 directly onto an incompatible baseline.
- Complete source review and focused tests per work package. Reuse prior evidence only if the exact affected inputs/runtime assumptions are unchanged and recorded.
- At one coherent source-integration checkpoint, reconcile and integrate the stacked PRs in dependency order, record the exact integration SHA, verify source/CI evidence, and stop for user confirmation. Do not run standard or ARM64 APK packaging at this checkpoint.
- After user authorization, perform the dedicated post-integration performance branch work first. Build benchmark/test APKs only when explicitly authorized for the required device measurements.
- After performance work and its acceptance decision, obtain explicit authorization before final standard/ARM64 native APK packaging. Verify package/version metadata, ARM64 native library/ELF, signature/integrity and SHA-256. The required final deliverable remains the **ARM64 native-enabled APK**; report CI, emulator and ROG Phone 7 acceptance separately.

## 4. Explicitly excluded from 1.1.2

No new product capabilities beyond WP-A through WP-G. In particular, do not add new cloud/provider integrations, new speech/voice services, new model/runtime migrations without measured justification, new curriculum/content expansion, unrelated features or speculative redesign concepts. Move new ideas to the 1.1.3 backlog. Defects, security/compatibility fixes and work needed to satisfy an already-frozen criterion remain in scope.

## 5. Required development sequence

1. Before each batch, re-read this handbook, development rules, relevant source and checklist; inspect exact branch head and workflow triggers.
2. Keep a single active implementation branch and protect the 1.1.1 dependency. Map each change to one frozen work package and checklist item.
3. Parallelize only independent read-only review, test-gap analysis, documentation and non-conflicting module work. Serialize edits to shared files and Gradle packaging. Do not create merge conflicts or redundant CI runs for artificial parallelism.
4. Implement real behavior first for critical gaps: module tests, model activation checks, task continuity/recovery and functional UI controls. Complete UI screen-family work alongside features when ownership is separable; otherwise do it at the next integration boundary without compromising correctness.
5. After each batch, record exact commit, changed files, behavior, checks actually run, reusable evidence and open risks in the plan/checklist. Never mark source-only work as tested.
6. At the integration checkpoint, merge PR #138 first and PR #139 second only after the Stage 1/2 gates pass; record the exact integration SHA and CI evidence, then pause and ask the user. Do not build, package, sign or publish an APK.
7. After the user's explicit go-ahead, create the dedicated performance branch from that integration SHA and perform the planned model/runtime feasibility and optimization work before final APK packaging. Any benchmark APK needed for ROG Phone 7 measurements requires explicit authorization. Final APK packaging and physical-device acceptance happen only after the user approves that next stage.

## 6. Completion definition — all gates required

1. **Scope gate:** every frozen WP-A–WP-G criterion is implemented; no excluded feature has slipped in.
2. **Functional gate:** every visible control works; no placeholder/demo-only page; navigation, persistence, cancellation and recovery work.
3. **Automated gate:** required focused JVM/unit/instrumentation checks pass; unified module/full-system test architecture is implemented; no skipped test is reported as passed.
4. **Source-integration gate:** PR #138 then PR #139 are integrated on the correct dependency chain, exact SHA is recorded, and applicable source/CI checks pass. Pause for user confirmation; no APK is built at this gate.
5. **Visual gate:** required screen families have actual screenshot review in Light/Dark/Follow system as applicable; interactions and accessibility remain functional.
6. **Performance gate:** after user authorization, the dedicated performance branch completes repeatable baseline/feasibility/optimization work and records whether any change is accepted or rejected. Any benchmark APK/device build requires authorization.
7. **Final build/device/delivery gates:** only after user approval, build and verify the ARM64 native APK, then perform ROG Phone 7 acceptance and publish exact source SHA, APK SHA-256, evidence, installation notes and limitations. Do not use “1.1.2 complete/accepted” until all required gates are accounted for.

## 7. Current implementation ledger — do not mistake partial progress for completion

As of the current branch checkpoint:
- Tool Center category/navigation foundation exists; full visual acceptance and every feature-path audit remain open.
- Automatic speaker import/preparation/extraction and MECT-B2 download continuation have source implementations; real ROG Phone 7 end-to-end acceptance remains open.
- Silent native PCM validation and a user-confirmed AudioTrack playback-state probe now have source paths; neither is runtime/device accepted, and neither proves subjective audible quality.
- Shared local test history, selectable individual-module suites through the shared serial orchestrator, and automatic model-activation smoke checks after successful local-model load now have source implementations; compile/runtime and target-device validation remain open.
- Initial persisted Light/Dark/Follow system theme source and Tool Center visual refinement now exist; product-wide screen-family adaptation, screenshot review and runtime/build validation remain open.
- A standard Debug APK and ARM64 native-enabled Debug APK have been built in CI for an intermediate source commit. These are development artifacts, not the final integrated 1.1.2 candidate and not device-accepted.
- Do not mark any item complete based solely on a source commit. Update this ledger and the final audit checklist as evidence changes.

## 8. Mandatory closeout template for every work package

- Work package / checklist IDs:
- Exact branch and source commit:
- Files changed:
- User-visible behavior implemented:
- Source review:
- Focused tests run (exact command/test IDs and result):
- CI workflow/job/run and exact tested SHA:
- APK artifact/checksum (if applicable):
- Reused evidence and why inputs are unchanged:
- Not tested / device-only checks:
- Remaining risks and next bounded action:
- Scope-direction check: confirms no 1.1.3 expansion.



## Stage-gated delivery sequence (mandatory execution order)

This section turns the WP-A–WP-G scope into explicit development stages. It does not add scope or supersede the frozen acceptance criteria.

**User-directed sequencing adjustment — 2026-12-14:** WP-A/WP-B visual implementation is the prioritized coding stream and may proceed before Stage 1 is closed. Stage 1 runtime/test work remains open and may continue in parallel only where file ownership and runtime resources do not conflict. This is not permission to integrate early: the first coherent integration remains blocked until both the WP-A/WP-B visual gate and the WP-C–WP-F runtime/test gate are satisfied.

### Stage 0 — Baseline and scope lock
- Verify this branch remains based on the required 1.1.1 dependency and that the 1.1.1 implementation is preserved.
- Re-read this handbook, DEVELOPMENT_RULES.md, scope freeze, UI direction, test architecture and final audit checklist before each development batch.
- Inventory existing implementation, open defects, test evidence and current CI for the exact source SHA.
- Mark every target as implemented, partial, missing, or awaiting physical-device evidence. Do not duplicate working components.
- Exit gate: a traceable gap list mapped to WP-A–WP-G and no unapproved 1.1.3 work.

### Stage 1 — Core runtime, test orchestration and reliability (WP-C, WP-D, WP-E, WP-F)
- Complete the real Voice Center/ASR/TTS/speaker workflows and their failure, cancellation, retry and resource-release paths.
- Shared test-center entry, serial full-system/module orchestration, selectable module suites, per-case evidence persistence and truthful outcome normalization have source implementations; verify all runner adapters and lifecycle behavior during focused integration.
- Three lightweight model-activation smoke checks now run after a successful local-model load callback (including a manual reload after install/update); ordinary app startup does not trigger them. Verify exact install/update/reload coverage and runtime behavior at integration.
- Complete provider identity, local-model and performance measurements without claiming ROG Phone 7 performance before physical A/B evidence.
- Verify privacy, encryption, model integrity, lifecycle and storage protections.
- Exit gate: every testable WP-C–WP-F requirement has a real execution path and focused automated evidence; non-automatable cases remain explicitly Not tested / Needs physical-device check. A registry or screen alone does not pass this gate.

### Stage 2 — Product-wide visual and navigation integration (WP-A, WP-B)
- Apply the frozen visual direction consistently to all in-scope screen families, with persisted Light/Dark/Follow system behavior.
- Finish the two-column Scheme B Tool Center, its six frozen categories, category/feature pages, back navigation and real control wiring.
- Review empty/loading/error/success states, accessibility, keyboard/insets, touch targets and screenshots.
- Exit gate: all in-scope screens are visually coherent and every visible control has a real action or an explicit disabled reason.

### Stage 3 — Source integration checkpoint (WP-G)
- Freeze one candidate source SHA after Stages 1 and 2.
- Reconcile PR #138 and PR #139, integrate #138 first and #139 second, and record the exact resulting integration SHA.
- Verify the source diff, dependency chain, focused CI evidence and integration metadata. Do not start APK packaging, signing or artifact publication.
- Exit gate: source integration is coherent and applicable source/CI checks pass. Stop and ask the user before any APK build or next-stage work.

### Stage 4 — Post-integration performance branch (user-authorized)
- After the user's explicit go-ahead, create `perf/ai-response-latency-model-feasibility` from the exact stable integration SHA.
- Run the fixed-prompt cold/warm baseline, backend/model feasibility and optimization plan before final APK packaging.
- A benchmark APK or device-install build is allowed only after the user explicitly authorizes that build.
- Keep performance experiments isolated; adopt only measured improvements that preserve answer quality, memory, thermal behavior and reliability.
- Exit gate: performance findings and accepted/rejected changes are documented with exact source and device evidence.

### Stage 5 — Final APK and ROG Phone 7 acceptance (user-authorized)
- Only after the performance phase and a further user go-ahead, build the standard and ARM64 native-enabled APK from the selected exact source SHA.
- Verify package/version, ABI/native libraries, signature/integrity and SHA-256; then perform the consolidated ROG Phone 7 install, voice, model, lifecycle, memory and thermal acceptance.
- Exit gate: the exact artifact and device results are reproducible and explicitly reported. CI/emulator success cannot substitute for physical-device acceptance.

### Batch and build cadence
- Work stage by stage; do not jump ahead when an earlier stage has unresolved dependencies.
- Parallelize only independent tasks. Serialize edits to shared files and shared runtime state.
- Commit a coherent batch rather than one commit per tiny edit. Keep focused source checks and unit tests during development; defer all APK packaging until the user-authorized performance/final-build stages.
- After each batch, report the exact source SHA, changed work package, evidence actually obtained, remaining gaps and next stage task. Never claim source edits, a page opening, CI compilation, emulator behavior or physical-device behavior as interchangeable proof.


## Implementation checkpoint — first UI batch within dual-track development (2026-12-14)

- Branch: `feat/v1.1.2-speaker-perf`.
- UI source commits: `b2063e2c1bd050cbfcf42e63c09fbf8654742332`, `6883bbec77162ab011965bb2bd084ec32a038a6a`, `ec9f16dc864d9fd8a6d725a8cebd5975127b7b6`, `ac940cdf1caa6e36480d51105eb379ce8f626556`, `9c989dbba218059a1058a84a8d562f312c383b46`, `5c240c1033af3df35edfa042508123672f74b9b1`, `a212d5f79d165d030c62034f6983e905b85fe20d`, `bea14ef2407bae04f6f6fc236d59809081e1ce13`, `54f286065d648a8a40b177f90f2a9021e440654d`, `2523a65d836441c7e3aa3d2dea3672a29e034e49`, `8a5210504a459e0abbb32b59b3bd8190dec54010`, `d166275489fda0691563a9f39517f93a8354df7e`.
- Added six consistent custom outline category icons; refined the Tool Center landing header and responsive two-column card grid; changed category feature navigation to concise divider-separated rows; redesigned the learning home with an editorial heading and divider-separated action rows while preserving existing callbacks.
- Added semantic light/dark palette tokens, native dark application/dialog styles, persisted Light/Dark/Follow system selection and a safe theme-recreation guard for detected active work.
- Validation: source review only. No Android compile, automated UI test, screenshot comparison, emulator run or physical-device acceptance has been completed for this batch.
- Remaining WP-A/WP-B work: redesign and validate the other screen families, verify theme adaptation and task continuity, then complete visual screenshot review. This checkpoint does not close Stage 2.
- Integration remains blocked until both Stage 1 runtime/test and Stage 2 visual/navigation gates are satisfied.

## Stage 1 source checkpoint — real bilingual ASR language probe (2026-12-14)

- Added a user-started Italian/Chinese microphone test in the unified test center. It uses the existing in-memory 16 kHz OfflineAsrRecorder and the real resident Sherpa-ONNX Whisper engine with an explicit language hint.
- The prompt is fixed and the result checks required phrase keywords. A non-empty transcript alone is not counted as a language pass.
- Recording is never started automatically. Android microphone permission is requested through the permission flow; the user must press Start and then Stop (or wait for VAD silence).
- PCM samples and the temporary transcript are held only in memory and cleared after inference. The ledger stores only outcome, timing, device/model metadata and non-sensitive diagnostic reason; it never stores PCM or transcript text.
- The model load/release check remains a separate ASR case. Microphone capture and language-phrase recognition are separate Italian/Chinese cases; accuracy remains device-dependent and must still be exercised on ROG Phone 7.
- Source implementation only at this checkpoint. No JVM tests, Android compile, CI build, emulator run or physical-device test is claimed.


## Stage 1 source checkpoint — AI inference and model activation (2026-12-14)

- AI-T01–T04 now have a real sequential cloud executor. The user selects one eligible provider (Gemini or Groq) and explicitly confirms four fixed synthetic requests. The executor does not auto-enable, retry or fail over to another provider. Each case records provider/model identity, end-to-end duration, first-token latency, answer-marker outcome and provider failure details. Prompt and answer text are not persisted.
- AI-T05 now uses the real local Qwen streaming inference path. One inference writes both AI-T05 and LOCAL-MODEL-INFERENCE case records; it does not run a duplicate generation.
- Added conservative fixed-case answer checks and focused JVM test source. The policy source compiled locally with kotlinc and seven local smoke assertions passed. This is not Android application compilation or CI evidence.
- The three MODEL-ACTIVATION checks are now triggered only after the LocalModelEngine reports a newly completed successful load. The path checks the verified artifact identity, records runtime initialization, then attempts one minimal local inference. If the app is backgrounded, the model is no longer resident, or the work gate is unavailable, inference remains Not tested. The activation path is not called on ordinary startup and does not launch the full benchmark suite.
- Latest source checkpoint: `65ae504061a67997149c49c924a199f3e9647725`. No workflow run or combined commit status is associated with this SHA. Android build, emulator execution and ROG Phone 7 evidence remain unavailable.
- Stage 1 remains open: the shared full-system orchestrator, complete cross-module execution sequencing and latest-source Android validation are not yet complete. Keep all Stage 1 acceptance checkboxes open.


## Stage 1 source checkpoint — serial test-center orchestration core (2026-12-14)

- Added `TestCenterOrchestrator` as a side-effect-free serial coordinator over the frozen `TestCenterPlan` definitions. It accepts explicit per-case runner adapters and emits progress, per-case results and one terminal result snapshot.
- Runner results are normalized to the registered case identity and passed through `TestCenterPlan.resolveOutcome`; a passing result without evidence is downgraded to Not tested.
- Missing runner adapters remain Not tested. AI-T01–T04 remain Not tested in this generic suite until the user separately selects a provider and confirms the existing cloud test flow. No cloud requests are issued by the coordinator.
- Physical-device-only cases are held as Needs physical-device check; the coordinator does not automatically request microphone access or trigger listening tests.
- Cancellation invokes the active runner's cancellation hook and marks the active/remaining cases Cancelled. Duplicate completion callbacks are ignored.
- Added focused JVM test source for serial ordering, result identity, cloud consent gating, physical-device gating, missing runners, evidence enforcement, cancellation and duplicate callbacks.
- The coordinator core has been syntax-compiled locally with Kotlin against minimal type stubs. The repository JUnit suite, Android app build, CI, emulator and physical-device tests have not been run for this checkpoint.
- This is not yet a user-facing one-tap suite: MainActivity adapters, persisted progress UI and wiring to the existing independent runners remain outstanding. Keep Stage 1 acceptance unchecked.
- Source checkpoint before documentation update: `7d086273195fce59519cc21473d0b0736be012f6`.


## Stage 1 source checkpoint — first MainActivity suite integration (2026-12-14)

- Added a user-facing “运行统一测试流程” entry in the unified performance/test-center screen.
- The screen runs the frozen full-system case list through `TestCenterOrchestrator`, displays per-case progress and a live result summary, supports cancellation and persists every case result into the existing bounded evidence ledger and shared history.
- Connected the existing real storage persistence probe through a completion callback. The probe still writes, reads and removes only a random temporary preference; it does not touch user learning data. Its result is persisted by the coordinator listener, avoiding a duplicate ledger write.
- All other cases are intentionally visible in the same run but remain Not tested until their real runner adapters are connected. Cloud cases remain behind the separate provider-consent flow; physical-device-only cases remain Needs physical-device check.
- This is the first functional UI integration, not completion of the full-system suite. Only STORAGE-PERSISTENCE is currently wired as an automatic runner. MainActivity Android compilation and runtime behavior have not been verified.
- Source commit: `1c691146de10453b83c28a7ca1b199fb4f92601f`. Latest-source CI, APK and device tests remain absent.


## Stage 1 source checkpoint — bilingual speaker-profile read-back truthfulness (2026-12-14)

- Frozen requirement addressed: WP-C language-profile independence and WP-D truthful per-case outcomes.
- Source changes: `TestCenterPlan.resolveProfileReadbackOutcome(candidateCount, verifiedCount)` now returns Not tested when no profile exists, Passed only when every existing candidate profile passes, and Failed for any partial or complete validation failure. Invalid counts are rejected.
- `MainActivity.runTestCenterSpeakerProfileReadbackCheck` now uses that policy. A valid Italian profile can no longer mask a failed/corrupt Chinese profile (or vice versa); the result reason lists verified and failed languages without exposing embedding values.
- Added focused unit test coverage for no profile, one valid profile, both valid profiles, partial success and total failure.
- Commits: `3aef93b1e8ecfe9baac3a9c2fc2a322d78d88ef7` (policy), `084012a0f29b26b3a8dc72392c506e1cb9221202` (tests), `fbf9e3f6151346d46b356bc82881b43458ab8178` (application wiring).
- Evidence level: source + test source only. The repository JUnit suite, Android compile, CI, APK and ROG Phone 7 behavior have not been run for this checkpoint. Keep Stage 1 exit gate open.
- Goal-direction review: this is a correctness fix inside frozen WP-C/WP-D; no new feature, provider, model, curriculum or 1.1.3 scope was introduced.

## Cross-session continuity

- Mandatory startup, recovery and handoff rules: `PROJECT_CONTINUITY_PROTOCOL.md`.
- Current verified project snapshot: `PROJECT_HANDOFF.md`.
- The handoff is a navigation aid; live repository/PR/CI evidence takes precedence. Reconcile it before every resumed batch.

## Development execution policy — dual-track module-by-module (confirmed 2026-12-14)

- UI design/refinement and functional implementation/audit are parallel workstreams within the frozen WP-A–WP-G scope. Neither workstream waits for the entire other workstream to finish.
- Work is parallelized only where file ownership, runtime state and integration boundaries are independent. Shared files and device/build resources remain serialized.
- Each bounded module follows the same closeout loop: (1) implement or fix real behavior and identify actual states/callbacks; (2) refine the UI for that behavior, including loading/empty/error/success/disabled states; (3) connect the module end-to-end; (4) run focused checks and record exact evidence, untested paths and remaining risks.
- UI is iterative: after functional wiring or real-device feedback, refine layout, hierarchy, spacing, motion, accessibility and theme behavior. The first visual pass is not treated as immutable final design.
- Do not defer all UI until all functions are complete; do not defer all functional work until all UI is complete. Do not replace real behavior with static/demo screens to accelerate visual progress.
- Overall Stage 1 runtime/test and Stage 2 visual/navigation exit gates remain independently mandatory. This module-level integration does not authorize premature global integration or final APK packaging. Preserve the PR #138 dependency and frozen WP-A–WP-G scope.
- Current status: Tool Center and Learning home first visual batch is source-implemented; the functional runner audit and remaining screen-family redesign are both in progress. Latest UI source has not yet been compiled or accepted on emulator/device.


## Functional-track checkpoint — safe backup/recovery acceptance (2026-12-14)

- Audit confirmed that STORAGE-BACKUP-RECOVERY is registered in the frozen full-system plan, but no unified runner is wired in MainActivity. The existing PortableAppBackup implementation reads/merges real learning data; constructing an isolated runner against the production LocalMemoryStore could mutate user data. No destructive or live-data round-trip runner was added.
- The case is now explicitly marked physicalDeviceOnly and titled as requiring user confirmation. The serial orchestrator holds it at NEEDS_PHYSICAL_DEVICE_CHECK and explains that the user must select the backup file and verify before/after data; the unified suite will not overwrite real learning data automatically.
- Added a focused TestCenterPlan test asserting the case remains user-led and cannot be promoted to Passed by automated evidence.
- Manual acceptance procedure: (1) create a password-protected backup to a separate file; (2) verify the archive can be read with the correct password and rejects a wrong password without changing current data; (3) perform a successful restore only on a disposable/test dataset or after the user has independently secured the current dataset; (4) verify vocabulary/course/stage/quiz progress while confirming conversations, private facts and local voice profiles remain intact; (5) record device, app version, backup source and observed outcome. Do not treat backup creation alone as restore acceptance.
- Source changes: TestCenterPlan.kt, TestCenterOrchestrator.kt, and TestCenterPlanTest.kt. Test source has been added but not executed; no Android compile, instrumentation run, emulator or ROG Phone 7 acceptance is claimed.
- This is a safe acceptance-path correction within frozen WP-D/WP-F, not a new feature. The case remains open until user-led evidence is recorded.


## Chat / AI tutor UI source batch — 2026-12-15

- The next UI screen family identified by the handoff is the real chat and AI-teaching screen. Existing callbacks and state paths were inspected before visual changes: message creation, encrypted conversation restoration, streaming updates, provider routing, local fallback, image attachment/OCR, voice conversation, stop/cancel, retry retention, copy and clone-only speech playback remain in the existing MainActivity flow.
- Source commits: `51990f3eea4bbf0f48898e1df1a0dec6f8c0e8d0` and `758ed835b3a673336c390ce54b224379aafad452`.
- Added a compact tutor identity/header, grouped runtime status surface, sender labels outside message bubbles, a clearer assistant bubble surface for Light/Dark themes, and a visible pending text while the first streamed chunk is being prepared.
- This is a source-level UI refinement only. No Android compile, JVM/instrumentation test, screenshot review, emulator run, APK build or physical-device acceptance has been performed for these commits. The screen-family visual gate remains open.
- Next bounded task: review the chat screen in Light/Dark modes and keyboard open/closed; verify message alignment, scrolling, composer/attachment/microphone/send/stop controls, image retry, streaming, provider-switch/error/cancel states and TalkBack labels. Preserve existing behavior; make only focused fixes, then run the authorized focused validation gate. Do not start the global integration build yet.


### Chat composer follow-up — image-only send path — 2026-12-15

- Source review found that the composer action was derived only from text presence. With an image attached and an empty text field, the primary action still displayed the voice-chat icon and invoked continuous voice chat instead of sending the image.
- Fixed in `0da6c826d0cc9d9a72d7329fc93a855139f71efd`: composer action now derives from text or selected-image presence; image-only taps call the existing `sendMessage()` path; preview add/remove refreshes the icon and accessibility label. Existing OCR, Gemini consent/routing, image retention and retry behavior remain the send path.
- Source-level path inspection confirms image-only messages are converted by `sendMessage()` into the existing image-analysis prompt and still pass through local OCR and the existing Gemini authorization gate. This is not a runtime test.
- The chat UI source batch is implemented, but visual/functional acceptance is still open: no Android compile, unit test execution, screenshot review, emulator run or device test is available for this batch. The manual Android build workflow is deliberately reserved for the approved integration checkpoint; there is no dispatch capability in the current GitHub connection.
- Continue this same chat module through a rendered Light/Dark + keyboard-open/closed review and focused interaction acceptance before selecting the next screen family.


### Chat image attachment lifecycle hardening — 2026-12-15

- Added a direct **移除图片** action beside the existing rotate/crop controls, while keeping the attachment-menu removal path. All removal entry points now share `removeTutorImageAttachment()`, which clears the prepared image, invalidates OCR ownership, resets the editing gate and restores edit-control availability.
- Fixed stale asynchronous image work with a monotonic `tutorImageOperationGeneration`. Removal, replacement and each edit/preparation operation advance ownership; stale transform/preparation success and error callbacks can no longer mutate the current attachment UI or overwrite the status of a newer image.
- Preparing a replacement image resets stale edit UI state and restores rotate/crop/remove controls. This prevents a prior removed image's transform from leaving later attachments stuck in the "editing" state or with disabled controls.
- Attachment replacement/removal is blocked while a chat turn is actively using the selected image, avoiding clearing image bytes while the in-flight provider request may still read them.
- Source commits: `8b0f28fa4bbce02ddd764f12652c2067f5502399`, `59d8be767b6501751804905f55d9a5fec6848402`, `ce4ca4c809a124409822730fe666045c9ee9d387`.
- Static source/diff review confirms the ownership guards and existing OCR/send/provider consent path remain connected. No Android compile, JUnit execution, rendered screenshot review, emulator run, APK build or ROG Phone 7 acceptance has been performed. The chat module remains **source implemented / runtime and visual acceptance open**.
- Next acceptance gate: build the exact branch head; exercise image-only send, add/replace/remove while OCR and transform are pending, rotate/crop then send, failed Gemini authorization with retained image, retry, and attempted attachment mutation during an active image request. Also review chat Light/Dark and keyboard open/closed screenshots. Do not start global integration or claim the chat module accepted until this evidence exists.


## Stage 1 follow-up — independent module test-suite execution — 2026-12-15

- Frozen requirement: WP-D requires individual module suites to be selectable and launched from the same Test Center, with per-case evidence and truthful outcomes.
- Source commits: `54a1cbcfbfa98da904b3b8f106c93c819a4763ad` (reuse the shared serial suite runner for an arbitrary case subset; route each module's registered cases through it) and `126dc5a262aa099ec08c7c1c665b2d181b3cf69b` (label module-specific progress, completion and history with the selected suite title).
- The full-system entry still uses the default complete case list. A module details page now launches `TestCenterPlan.individualModuleCases(module)` through the same orchestrator, cancellation path, evidence ledger and shared history. Cloud cases remain consent-gated; physical-device-only cases remain explicitly held; missing runner adapters remain Not tested.
- Static source verification at branch head `126dc5a262aa099ec08c7c1c665b2d181b3cf69b` confirmed the full-system entry, selected-module case subset, shared runner and dynamic module labels are wired; no stale full-system method reference remains.
- Evidence boundary: source-only. No Kotlin/Android compilation, JUnit execution, screenshot review, emulator run, CI build, APK or ROG Phone 7 acceptance is claimed. This closes the missing module-suite launch wiring at source level only; runner coverage and runtime behavior remain subject to the integration gate.
- Next: continue Stage 1 functional gaps and the chat screen-family acceptance work within WP-A–WP-G. Preserve the PR #138 dependency; do not start an intermediate APK build or claim global Test Center completion.


## Chat image preparation/send ordering — 2026-12-15

- Follow-up static review found a race in the composer: while a selected image was still being decoded/compressed, a user could send accompanying text before the image became available, producing a text-only turn while the user expected the selected image to be included.
- Added an explicit `tutorImagePreparationInProgress` state. It is set when preparation starts and cleared on current-generation success, failure, queue rejection or explicit image removal. Stale callbacks cannot clear a newer operation's state.
- `sendMessage()` now keeps the draft intact and blocks sending until image preparation completes. This is separate from the existing transform/editing guard.
- Source commit: `7d07872deacbe857afafb3f312192bad06f499b3`.
- Evidence boundary: static source inspection only. No Kotlin/Android compile, JUnit, screenshot, emulator, CI, APK or ROG Phone 7 acceptance. Include the pending-image send case in the existing chat acceptance set.


## Stage 1 source checkpoint — Test Center cloud AI and bilingual ASR entry points — 2026-12-15

- Added an in-center, AI-routing-module action for the existing Gemini/Groq AI-T01–T04 suite. It routes through the existing provider eligibility check, provider selection, explicit four-request confirmation, cancellation, quota handling and shared result ledger. It does not silently send cloud requests from full-system or ordinary module runs.
- Added direct Italian and Chinese real-microphone ASR actions to the ASR module detail page. They reuse the existing permission, Whisper preparation, in-memory AudioRecord capture, recognition and cancellation flow.
- Corrected the evidence class for actual microphone-driven language probes from AUTOMATED to PHYSICAL_DEVICE. A successful/failed language probe now carries the evidence required by the frozen physical-device-only case policy.
- Each successful capture now also writes a separate `ASR-DEVICE-RECORDING` result using only non-sensitive sample-count/device metadata; it never stores the PCM or transcript. Capture failure/cancellation is recorded independently from language-recognition outcome.
- Source commits: `d8e4a859a32235d72c60f435f67ee4873b2f3203` (AI cloud suite entry) and `290c9a6d07bf598685c5fe3093f68aeae8ed86b4` (bilingual ASR actions and truthful physical-device evidence).
- Static verification confirmed the buttons call the existing consent-gated cloud suite and real microphone checks, cloud results use the shared ledger, and device-only ASR results use `PHYSICAL_DEVICE` evidence. No compile, JVM test, Android instrumentation, emulator, APK or ROG Phone 7 run has been performed. All runtime/device outcomes remain open.


### ASR evidence classification follow-up — 2026-12-15

- The bilingual microphone probe now classifies Android emulator fingerprints as `EMULATOR`, not `PHYSICAL_DEVICE`. Only a non-emulator device can satisfy the frozen device-only evidence policy.
- Source commit: `38b5766b438f4f010d98ced3a70c0dc662e194e9`. This remains static-source evidence only; emulator/device runtime checks and JVM tests are still open.


## Performance Center live recommendation — 2026-12-15

- WP-A/WP-D usability refinement: the device diagnostics/Test Center screen now presents a plain-language "当前运行建议" card directly below live memory, thermal and chat-model status.
- The card refreshes with the existing three-second live snapshot and calls `ModelPerformanceAdvisor.recommendation` using the current measured device snapshot plus the most recently persisted chat+ASR and three-runtime probe outcomes.
- The copy explicitly states that advice does not automatically load or unload models. No residency policy or runtime behavior was changed.
- Source commit: `72b6b83c94a698fdb0b506da286b171e3cee13ee`.
- Evidence boundary: source review only. No Android/Kotlin compilation, UI screenshot review, emulator run, CI, APK or ROG Phone 7 acceptance. Visual hierarchy and recommendation correctness must be checked on the target device.


## Stage 1 source checkpoint — explicit native TTS playback-state check — 2026-12-15

- Added a Voice/TTS module-detail action that asks for confirmation before generating and playing a short local ZONOS3 utterance. It reuses the saved language-bound speaker embedding, native PCM validation and existing AudioTrack playback path; it does not record audio, upload data or persist generated PCM.
- The check writes the frozen `TTS-PLAYBACK-STATE` case to the shared Test Center ledger only after the playback path returns with the playback head at its target frame. Timeout, early stop, AudioTrack write errors and cancellation do not become passes.
- The case is physical-device-only. Common emulator fingerprints are recorded as `EMULATOR`, which the existing outcome policy prevents from becoming Passed. The existing silent `TTS-NATIVE-PCM` check remains unchanged and does not play audio.
- Source commit: `6f05cb74c4c7517691633ac6e63ddeb099fdd414`.
- Evidence boundary: static source review only. No Kotlin compile, JUnit, instrumentation, emulator, APK or ROG Phone 7 playback/listening acceptance has been performed. Subjective audible quality remains a separate manual gate.


## Chat read-aloud UI copy refinement — 2026-12-15

- User confirmed that the everyday chat/read-aloud interface should stay concise and should not label the output as a "cloned voice" or expose implementation details.
- Restored the continuous voice-chat TalkBack/content description to describe the user action only (recognize/send, read AI reply, continue listening). The speech engine remains clone-only; this is a copy/accessibility-label change, not a change to speech routing or fallback behavior.
- Source commit: `4123aca4ca81366f12af8d2ae763a9e1a8f53ed3`.
- Evidence boundary: source update only. Kotlin compilation, accessibility/TalkBack review, screenshots, APK and device acceptance remain open.


## User priority reaffirmation — cloned voice fidelity and concise chat UI (2026-12-15)

- User reaffirmed that the remaining voice priority is not merely completing clone generation/playback, but improving and verifying actual similarity to the imported speaker and the audible quality/accuracy of generated speech.
- Keep this within the frozen 1.1.2 speaker/TTS acceptance scope: assess source-audio quality and preparation, 16-kHz conversion (now using the streaming windowed-sinc resampler described in the 2026-12-15 implementation note; execute its focused tests and measure target-device processing time), MECT-B2 embedding extraction/read-back, ZONOS3 synthesis, and actual playback. Change synthesis/preprocessing parameters only after source review and repeatable Chinese/Italian listening comparisons; do not claim a similarity score unless a validated metric and reference protocol exist.
- Required listening comparison on ROG Phone 7: use the same short and long Chinese/Italian scripts for the imported reference and generated clone; assess identity/timbre similarity, pronunciation, prosody, pauses, intelligibility, long-text consistency and bilingual profile separation. Record subjective listening separately from PCM validity and AudioTrack completion.
- No new voice features are authorized: no in-app recording, ordinary/system TTS, voice switching or automatic upload of source audio/embeddings.
- Chat and read-aloud UI remains concise: message-level speaker icon/action only; no visible clone-technology label or explanatory copy in the everyday chat flow. Technical profile/runtime diagnostics remain in Voice Center/settings.
- Next bounded voice batch: inspect the actual ZONOS3 generation defaults and audio-preparation path, identify only evidence-backed quality changes, add focused tests where possible, then perform the target-device listening comparison. Do not start a build until the coherent integration checkpoint.
- Evidence boundary: this is a priority/acceptance clarification, not proof that voice similarity has improved. No new compile, test, APK or device acceptance is claimed.


## Speaker-reference resampling quality refinement — 2026-12-15

- Replaced the two-point linear interpolation with a streaming 64-tap Blackman-windowed sinc low-pass resampler (1024 fractional phases, fixed ring buffer). TEN VAD uses it to produce 16 kHz input. For MECT-B2, an already-16-kHz source remains 16 kHz; other source rates are prepared at 44.1 kHz so the pinned encoder can use its embedded torchaudio-derived 44.1-to-16-kHz kernel.
- TEN VAD remains on a separate 16-kHz stream; the prepared MECT-B2 WAV uses the sample rate selected above. No full-minute PCM array is allocated; the resampler keeps a bounded input ring and a fixed output scratch buffer.
- Added focused JVM test source for in-band tone preservation, suppression of a tone just above destination Nyquist, same-rate sample preservation and single-sample input handling.
- Reviewed the pinned ZONOS3 registry: the native bridge currently inherits upstream v2 sampling defaults (temperature 0.75, top-k 80, top-p 0.69, min-p 0, repetition penalty 2.4/window 96/codebooks 6). Speaker-conditioned prompt construction supplies the MECT-B2 embedding; loudness/fmax/speaking-rate condition buckets remain unspecified (unknown), and silence prefill inherits the upstream default. These defaults are not changed in this batch.
- This is a source-level signal-path alignment improvement, not evidence of improved perceived voice similarity. The new JVM tests have not been executed; Kotlin compilation, native build, CI, APK, and ROG Phone 7 listening remain unverified. Next: run the focused test suite and inspect generated/reference audio on-device before considering further synthesis-condition changes.


## MECT-B2 model-resident resampling alignment — 2026-12-15

- Pinned upstream source review confirmed `spk_embed` accepts mono float32 at either 16 kHz or 44.1 kHz. At 44.1 kHz it applies the torchaudio-derived polyphase kernel stored in the speaker-encoder GGUF; at 16 kHz it uses the supplied samples directly.
- Updated Android reference preparation to preserve an already-16-kHz source as 16 kHz and prepare all other source rates at 44.1 kHz. TEN VAD remains a separate 16-kHz stream. The prepared WAV is still mono PCM16 and capped at 60 seconds.
- Updated JNI WAV validation to accept only 16 kHz or 44.1 kHz, enforce the corresponding 25-ms minimum and 60-second byte bound, and pass the actual WAV sample rate to `spk_embed`.
- This supersedes the earlier assumption that every prepared MECT-B2 WAV must be 16 kHz and the earlier description of the generic FIR as the final encoder resampler. The generic FIR is used for TEN VAD and conversion to 44.1 kHz when required; MECT's embedded kernel performs the canonical 44.1-to-16-kHz conversion.
- Source commits: preprocessor/rate selection `4433a86311f55d5e68abd74832c83893dd485ef8`, JNI `05d9d43fcd0414cf899bc5e39d7b11925fe2d546` and 25-ms validation `793094165f2751c3a3827a6441060381894bb0e7`, UI reporting `002a7c1c920df665f5c549bcc19eb4c07b672c25`, comment cleanup `7cef18c1e6a03d60f9850cf238b5c374d5265c3d`; rate-policy tests `92622f0a1677429c0a17b3e4c9e6dfe4a96f6a5a` and 48-to-44.1-kHz anti-alias test `48de4da8f24891f474a015e12bcbaac7535d418d`.
- Validation remains pending: no Kotlin/JVM tests, Android compile, native build, APK or ROG Phone 7 listening has been verified.


## Speaker CFG quality candidate — 2026-12-15
- Native ZONOS3 generation previously passed `cfg_scale=1.0`, which explicitly disables the speaker-CFG twin. The pinned upstream API supports speaker CFG for both reference-code and 192-D embedding speaker prompts; its own embedding-mode harness compares plain generation with `speaker_cfg_scale=1.5` using a fixed seed.
- The Android native bridge now uses `kSpeakerCfgScale=1.5f` for cloned output as a quality candidate. This activates the unconditioned twin and should be treated as an A/B candidate, not a proven similarity improvement; it adds inference work and may increase generation latency / memory pressure on the phone.
- The existing 12-second frame budget, language-specific embeddings, no-system-TTS-fallback behavior and chat UI remain unchanged. No numeric similarity score or subjective quality pass is claimed.
- Required validation: native ARM64 compile; compare 1.0 vs 1.5 on identical Chinese and Italian short/long scripts with the same seed on ROG Phone 7; record timbre similarity, pronunciation, prosody, pauses, intelligibility, latency and peak memory. If CFG causes instability or no audible identity benefit, revert to 1.0.
- Upstream basis: pinned ZONOS3 `zonos3_generate` builds a speaker-CFG twin when scale differs from 1.0; upstream web harness compares embedding mode at 1.0 and 1.5. App candidate source commit: `15333d4a9f4b61d3b8f05b27978df43610004668`.

## CFG A/B diagnostic workflow
The Voice Center TTS diagnostics now include an explicit matched-seed CFG comparison: select a usable Chinese or Italian profile, confirm playback, then hear CFG 1.0 followed by CFG 1.5 using the same fixed text and sampling seed. The test restores the normal CFG 1.5 / seed 0 configuration afterward and reports generation latency / PCM duration. It does not score similarity automatically. This is a source-only feature until Kotlin/JNI builds and ROG Phone 7 listening are completed.


## User-directed remaining-work sequence — functional closeout before one final manual acceptance (2026-12-15)

The user requested that software-side functional completion be prioritized and that their ROG Phone 7 testing be consolidated into one final acceptance pass. This is a sequencing decision within the frozen 1.1.2 contract; it does not remove any WP-A–WP-G requirement.

1. Finish software functional closeout across WP-C–WP-F: voice import/preparation/extraction and recovery, bilingual profile binding and native PCM, unified test runner adapters and truthful outcomes, model activation, provider consent/routing, storage/privacy and lifecycle/resource cleanup.
2. Run focused JVM/source/Android validation proportionate to each changed boundary. Do not repeatedly request user-led device tests or rerun expensive emulator gates for unrelated changes.
3. After software functionality is closed, finish remaining WP-A/WP-B visual/navigation work, including persisted themes, actual screen-family adaptation and interaction/accessibility review.
4. Freeze one candidate source SHA and run the controlled final focused, standard Android and ARM64 native build/inspection gates for that exact source.
5. Give the user one consolidated ROG Phone 7 test package and acceptance checklist. Keep microphone, real playback/listening, CFG A/B, latency, memory, thermal and TalkBack outcomes open until actual device evidence is supplied.

Do not turn this sequence into a scope reduction: cloud tests still require explicit provider consent, user-sensitive backup/restore remains manually controlled, and physical-device-only cases must never be shown as automated passes. New capabilities remain in the 1.1.3 backlog.


## Functional closeout checkpoint — durable recovery and traceable test evidence (2026-12-15)

- The process-wide storage lock now explicitly includes active restore, interrupted restore recovery and failed rollback; app operations that can touch memory, voice assets or model/test runtime are gated until storage is safe.
- Speaker one-step workflow continuation is durable across process death. Import records the next stage; preparation atomically hands off to extraction; encoder download/verification resumes extraction; successful encrypted 192D read-back clears the continuation only after the PCM-validation pending state is committed. Resume recognizes an already committed usable embedding and finalizes it without repeating native extraction.
- The existing immediate transition from `prepareVoiceReference(autoExtract = true)` to `extractVoiceEmbedding(language)` was confirmed by source review and retained. The final callback is already in the preparation function's completion/finally path; no duplicate callback is required.
- Every new `TestCaseResult` now captures generated source/build SHA metadata by default, while legacy stored entries remain readable with null provenance. Focused tests cover the defaults and ledger round trip.
- Focused validation Run `49582053349` passed on branch HEAD `0d9c19a488e9182485bd84a0048f7758bb7557bb`. The standard app build at app-source checkpoint `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2` remains pending in Run `49582028617`; do not mark the source build complete until that exact run passes.


## Voice pipeline bounded review — resampling tests and truncated-output protection (2026-12-15)

- Reconciled the earlier Tool Center emulator failure against its exact tested commit. Root cause was the stale “联网 AI（免费额度优先）” section key being used for the active “个人云端模型” feature. Commit 3795876bcb39f33ee4d86430101df09704d32029 corrected both the section key and category mapping; the settings-navigation assertion was retained.
- Focused emulator Run 49552574819 passed all 5/5 selected instrumentation tests at 3a34d6a015abe61296b1af090de94aed232fc415. A 65-commit ancestry review found no later changes to MainActivity.kt, CloudProviderSettingsActivity.kt, AppDesignSystem.kt or ToolsSettingsUiInstrumentedTest.kt; this result remains reusable for that unchanged navigation path. It is not a full-suite or whole-app emulator pass.
- Focused source validation Run 49583120063 passed on b233cc16a88a15f55b2c39299367c4ff8bfeb351, including VoiceAudioPreprocessorTest, SpeechSegmenterTest, the bounded policy suites, Android instrumentation-source compilation and shell syntax. The subsequent change in this batch is native C++ only; those JVM/test-source inputs are unchanged.
- Standard Debug build Run 49582028617 passed at app-source checkpoint 05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2, including testDebugUnitTest, assembleDebug, assembleDebugAndroidTest, APK metadata, ZIP integrity, v2 signature and SHA-256 checks. Artifact 16901217208 is an intermediate standard APK, not the ARM64 native-voice deliverable.
- Source review of pinned ZONOS3 a50e14117d99181ba7f28047b451ba03ba1a09a9 confirmed zonos3_slot_sample stops at max_frames even when no end-of-audio token was generated; eos_frame remains -1 in that case. The JNI bridge previously accepted those partial codes and decoded them as if they were complete speech.
- Fixed this concrete long-utterance correctness gap in native_tts_jni.cpp, commit bcf9a50d564247adf97ee2c9c0f5d8020da72331: a result that reaches the configured frame cap without an EOS marker is now rejected before decode/playback. Compile-time assertions cover capped/no-EOS, below-cap/no-EOS and capped/with-EOS boundaries. All Kotlin callers already treat a null JNI result as a synthesis failure, stop the current sequence and clear their buffers/leases; no system-TTS fallback is introduced.
- This guard prevents silent playback of truncated chunks; it does not prove that the current 42-CJK/90-Latin chunk heuristics always fit under 12 seconds. Actual long Chinese, Italian and mixed-language speech duration/chunk continuity still requires target-device listening.
- Validation boundary: JVM resampling/segmentation tests passed at b233cc1 and remain input-valid; the new C++ guard has source review and compile-time assertions only. The latest native ARM64 build (49556211584, checkpoint fbb252b) predates this C++ change and is not current. Run the ARM64 native compile/package/ELF/integrity gate at the next controlled integration checkpoint.
- Scope review: this is a WP-C speech-completeness defect fix. No 1.1.3 capability or unrelated feature was added. Next: continue WP-C/WP-D software closeout and preserve one consolidated ROG Phone 7 acceptance pass.


## Test Center evidence truthfulness and CI trigger checkpoint — 2026-12-15

- Model activation identity checks now capture their start timestamp before the check. Model runtime load records no synthetic 0-ms duration or fabricated start timestamp when the loader does not expose a measured interval; the result remains valid but its timing is unknown. Source change: f6233af19b50dfccdc06e1d0b68fb80fbbecce48, syntax correction: 167c81307cdce243357edffd853b86126f7fd2f6.
- The unified Test Center completion summary now includes the skipped count and distinguishes an all-skipped result from a not-tested result. Source change: e7cb4959042e21ba7ea33b0923c6326def1d0404. Focused validation Run 49610700632 is in progress on this exact HEAD; do not mark the change tested until its job concludes.
- Standard Android build Run 49609754561 passed at 167c81307cdce243357edffd853b86126f7fd2f6. It ran testDebugUnitTest, assembleDebug and assembleDebugAndroidTest; APK metadata, ZIP integrity, v2 signature and SHA-256 checks passed. APK SHA-256: d05ba68a902c3397db2242794554a1cb245a6660d2256d51c5943fc64fbb3f2f. Artifact 16912804379 is a standard intermediate APK, predating the final Test Center summary copy update and not containing the ARM64 native-voice delivery gate.
- An earlier standard build Run 49609697441 failed at f6233af because the first edit to the activation-result call had one extra closing parenthesis (Kotlin MainActivity.kt line 11936). This was a source-edit syntax error, not a runtime/product test failure; it was corrected in 167c813. The corrected standard build Run 49609754561 passed.
- CI trigger audit found the previous feature-branch push filters still included app source paths, contradicting the handbook's controlled-build policy. android-build.yml and android-native-jni.yml now accept push builds only on integration/v1.1-final and only for CI/workflow gate paths. Feature-source pushes remain build-free; workflow_dispatch and approved release-ready merges remain available. Native workflow run 49609932557 was correctly skipped for the workflow-only correction commit marked [skip-native].
- Current source HEAD at this checkpoint: e7cb4959042e21ba7ea33b0923c6326def1d0404. PR #139 remains Draft/open and stacked on PR #138. Latest focused source validation Run 49610700632 is pending/in progress; latest completed focused source validation Run 49609964769 passed at eade965258bfaf70df5e6cde772fb895c858e94f.
- Current native C++ truncation guard remains source-reviewed but not ARM64-compiled. The latest native build Run 49556211584 predates it. Do not treat either standard APK as the final native-enabled candidate.
- Direction review: all changes are WP-C/WP-D correctness and truthful reporting, plus CI policy enforcement. No 1.1.3 features added. Continue functional closeout before the final visual integration and one consolidated ROG Phone 7 acceptance pass.


## Functional verification checkpoint — bilingual TTS playback runner and responsive theme UI (2026-12-15)

- Re-audited the Test Center's explicit native TTS playback action. It enumerates every configured Chinese/Italian profile, refuses to start if any configured profile is incomplete or invalid, and uses deterministic Italian-then-Chinese order. A single configured profile is tested alone; no configured profile remains Not tested.
- For each profile, the action independently decrypts and validates the matching 192-float embedding, generates a language-specific utterance through the real ZONOS3 JNI bridge, validates 44.1-kHz PCM, and (in playback mode) waits for AudioTrack's playback head to reach the queued target before continuing to the next profile.
- Cancellation and foreground checks occur at each profile boundary and around generation/playback. AudioTrack cancellation/early-stop/timeout handling remains shared with the production playback path. Per-language embedding and PCM arrays are cleared in finally; playClonedAudio clears its bounded PCM conversion buffer and the supplied waveform; the manual TTS work lease is released in the outer finally.
- One revision-2 TTS-PLAYBACK-STATE result stores both language summaries in its reason. Emulator evidence is downgraded by the existing physical-device policy; subjective listening remains a separate manual gate.
- VoiceProfileGenerationPolicyTest covers deterministic bilingual ordering, single-language setup, and rejection when one configured language is incomplete. The exact-head focused validation run 49653466345 / job 152932484371 passed on source SHA dacb46ccbc72d046836ea58550b1c90756749279. Its command ran the selected JVM regression classes and :app:compileDebugAndroidTestKotlin; it did not execute Android instrumentation or AudioTrack playback.
- The same focused run also compiled the latest responsive Tool Center and theme contrast instrumentation sources and passed the selected policy/UI-related JVM regressions. Tool Center cards now wrap content while preserving a minimum touch area and row alignment; semantic secondary/muted/accent tokens and gradient-header text use stronger theme-aware contrast.
- Validation boundary: source review and the focused JVM/source-compilation gate passed. No full Android APK build, ARM64 native build, emulator execution of the TTS playback runner, ROG Phone 7 playback, human listening, or memory/thermal benchmark is claimed. PR #139 remains Draft/open and correctly targets feat/v1.1.1-gemini-groq-router; do not merge until the remaining WP-C–WP-G gates and dependency integration are complete.
- Next: continue software-side WP-C–WP-F closeout and stale checklist reconciliation. Keep TTS first-audio latency and memory optimization deferred until the 1.1.2 feature set is closed, as directed by the user.


## Unified cloud-test orchestration refinement — 2026-12-15

- Source review found that Gemini/Groq AI-T01–T04 already required explicit provider selection, a second user confirmation, eligibility/credential rechecks, fixed synthetic prompts, quota handling, cancellation and per-case ledger records, but the four-request serial loop was implemented outside TestCenterOrchestrator. This did not fully satisfy the frozen requirement that eligible test executions share the same coordinator.
- TestCenterOrchestrator.start now accepts a narrow allowlist of explicitly authorized cloud case IDs. Without that allowlist, AI-T01–T04 remain Not tested; physical-device-only cases remain protected independently. The allowlist is intersected with the four registered cloud IDs.
- The confirmed Gemini/Groq suite now constructs provider-specific runners and executes them through TestCenterOrchestrator. It shares the coordinator's progress, cancellation, serial completion, per-case result listener and history path. Provider eligibility and credentials are rechecked before each request; quota/network failure prevents the remaining fixed prompts from being sent; no automatic provider switch or retry is introduced. The CHAT work lease is released on completion, cancellation or Activity destruction.
- Added TestCenterOrchestratorTest coverage for all four cloud cases running only after explicit authorization and for partial authorization leaving the other cases Not tested.
- Source commits: orchestrator allowlist ed08fa7a4ea21c518c1e6974b03eb8848f2b7a18; authorization tests 3be6c4bd4aef0f95948f01d17e637e235eeeceb8; shared cloud runner refactor e606015e86f630f20ba582d7494287c12a6aca10; active-orchestrator guard 5fb564343b11a22f2664a8c734746b98a40b037c; serial stream-settlement guard 7de495fbccfaa70da627585702e508f88c288dc8.
- Validation status at this note: focused validation run 49658441726 is still in progress for exact source SHA 7de495fbccfaa70da627585702e508f88c288dc8. No pass is claimed yet. The gate is configured to run TestCenterOrchestratorTest and compile Android instrumentation sources; it does not execute live Gemini/Groq requests.
- Scope review: this closes a WP-D architecture gap without changing the user-approved cloud-consent policy or adding provider/model capabilities. Live provider tests remain opt-in and quota-sensitive; ROG Phone 7 acceptance and full standard/ARM64 integration gates remain separate.

## User-confirmed Test Center diagnostics and deferred TTS performance work — 2026-12-16

### 1.1.2 scope clarification — concise in-app diagnostics

The existing WP-D unified Test Center remains the single manual test entry and shared history. The user does not need portable TXT/JSON reports. The app should show just enough structured information to identify where a failure occurred.

Required 1.1.2 closeout:
- Make the Test Center entry easy to find from Tool Center; clearly label it **性能与测试中心**.
- Keep one full-system test action and one individual-module selector. Do not add duplicate test buttons or separate histories to feature pages.
- Preserve the existing per-case evidence ledger and shared run history. Show latest run time, summary counts, each case's status, evidence type, duration, model/backend and clear reasons for Failed / Not tested / Skipped / Needs physical-device check / Cancelled.
- In a failure view, prioritize module + case ID + outcome + reason/error. Device/app/model context may be shown compactly where it helps distinguish environment issues.
- Do not implement TXT/JSON export, Android document picker, share sheet or a separate report-generation workflow unless the user asks for it later.
- Do not display unmeasured TTS stage metrics as if collected. Stage-level latency, memory and thermal instrumentation remain deferred.

### Deferred dedicated TTS performance and fidelity work

The user's direction is to finish the frozen 1.1.2 functional scope first. The following are recorded as a post-1.1.2 dedicated work package, not an expansion of the current release:
- Diagnose the full TTS path with per-stage timings: runtime/model initialization, saved speaker-feature read/decrypt, text preparation, native synthesis, decode, playback startup and completion.
- Establish repeatable ROG Phone 7 cold/warm tests using the same text and saved speaker profile; record median and slowest runs, memory/PSS, thermal state, backend and failure details.
- Investigate why short cloned-voice requests take seconds/tens of seconds. Do not assume the model, CPU, JNI, buffering or playback is the cause until measurements isolate it.
- Evaluate inference-engine optimizations, ARM64 kernels, quantization, supported acceleration, persistent model/runtime state, feature caching and true streaming. Keep system/ordinary TTS out of scope; speech output remains clone-only.
- Compare replacement candidates only after the baseline is reproducible. Preserve ZONOS3, original imported reference audio and existing encrypted speaker assets; model-specific embeddings must be versioned and must not be treated as cross-model compatible.
- Keep voice similarity, Italian pronunciation/prosody, first-audio latency, total generation time, long-text continuity, memory and thermal behavior as separate acceptance dimensions.
- No model replacement, speaker-encoder replacement, new cloud speech provider or performance claim is authorized by this documentation entry alone.

### Post-integration performance branch — user-confirmed sequence

- Do not create or start this branch before 1.1.2 source integration is complete. First close the Stage 1/2 exit gates, integrate PR #138 then #139, record the exact integration SHA, and pause for the user's confirmation. Do not build an APK at this point.
- After the user's explicit go-ahead, create a dedicated branch from that exact commit for AI answer responsiveness and model feasibility. Keep the stable integration branch unchanged while experiments proceed. Any benchmark APK or device-install build requires separate explicit authorization.
- Phase A: measure the current baseline on ROG Phone 7 and supported cloud routes. Separate queue/setup/model-load, first visible token/chunk, end-to-end response, output throughput, memory/PSS, thermal state, network and model identity. Separate cold and warm runs.
- Phase B: compare candidate local models, cloud models and hybrid routing using fixed Chinese/Italian prompts and equivalent output budgets. Evaluate answer quality, latency, memory, thermal stability, privacy, operating cost, offline behavior and provider availability.
- Phase C: evaluate runtime and pipeline optimizations (persistent model state, prompt/context reduction, streaming/buffering, ARM64 kernels, quantization and supported acceleration) only where baseline measurements identify a bottleneck. Include a Qualcomm QNN / AI Engine Direct / HTP NPU compatibility gate for the ROG Phone 7 chipset, pinned LiteRT-LM version and exact Qwen artifact; test an NPU path only if that complete stack is supported.
- Keep text-answer responsiveness separate from cloned-TTS generation/playback. TTS first-audio latency, long-text continuity, voice fidelity, pronunciation/prosody, memory and thermal behavior remain distinct measurements.
- Preserve the existing ZONOS3 model, imported reference audio and encrypted speaker assets. Any replacement must use versioned model-specific speaker features and pass matched-device quality and resource comparisons before adoption.
- Do not merge experimental model/runtime changes into the stable release automatically. Promote only measured, reviewed improvements through a separate integration PR with rollback capability.

### Boundary between 1.1.2 and the later performance branch

The user's latest sequencing decision supersedes earlier pre-integration benchmark scheduling:
- During 1.1.2, retain and validate the already-implemented truthful response telemetry and basic backend/status visibility as part of the existing product behavior. Do not invent metrics.
- Do not spend the remaining 1.1.2 integration window tuning local-model speed, changing model artifacts/runtime versions, comparing candidate models, changing CPU/GPU settings, or running the multi-prompt performance bake-off.
- Move the fixed-prompt A/B benchmark, Qwen INT4/LiteRT-LM feasibility study, local/cloud/hybrid model comparison, runtime optimization experiments and model-selection decision to the dedicated post-integration performance branch.
- These experiments remain outside the frozen 1.1.2 feature scope, but the user's delivery sequence places them after source integration and before final APK packaging. Do not silently treat them as completed 1.1.2 tests.



1.1.2 is not complete until the existing approved functional work and the in-app Test Center diagnostic acceptance above are implemented and validated. The deferred optimization itself must not block 1.1.2.




## Sequencing correction — 2026-12-17
- The original objective text above was superseded: model benchmarking and tuning are not 1.1.2 deliverables. Preserve only the existing truthful telemetry/basic backend visibility in 1.1.2.
- After stable source integration, pause for user confirmation. Once authorized, create `perf/ai-response-latency-model-feasibility` from the exact integration commit and run the fixed-prompt, cold/warm, local/cloud/hybrid feasibility study there before final APK packaging. Any benchmark APK/device build requires separate explicit authorization.
- Do not create that branch early, do not mix performance experiments into the release branch, and do not let deferred experiments block 1.1.2 closeout.
- Speaker-profile safety follow-up: commit `de0cd641b48b4d2d0f0180e6dee4d83b36b0272f` restores both previous embedding pointer fields on failed activation/read-back; if rollback cannot be confirmed it attempts to mark the profile invalidated and retains the old encrypted file. Its first CI run `49946850979` failed before tests because the Sherpa-ONNX AAR download returned HTTP 504. The next exact-source descendant checkpoint `aec12caf1e15b3a13b2a31bd49d87bd62dadb264` passed focused validation in Run `49947189110`.


## Unified in-app history checkpoint — 2026-12-17

- Commit `da4b017adb472d72d381fa6525f99e280611cc33` consolidates the user-facing test-history entry into one view. It combines case-level Test Center evidence with legacy operational diagnostics in a single chronological list, while retaining the existing bounded local stores for compatibility.
- The Performance & Test Center now exposes one history action instead of separate “shared run history” and “case evidence” actions. The latest full-run summary remains separate and clearly labelled; recent case counts are explicitly not represented as a single-run result.
- Focused validation Run `50015859246` passed on the exact source commit: bounded JVM regression suite and Android instrumentation-source compilation. It did not execute instrumentation on an emulator or build an APK.
- This is source-level WP-D progress only. Installed APK navigation, accessibility and display behavior remain for the consolidated build/emulator/device acceptance gates.


## Runtime failure recovery follow-up — 2026-12-18

- Chat-model native linkage recovery was implemented across `LocalModelEngine`, `ModelLoadFailurePolicy` and its focused JVM tests. The worker now cleans partially initialized candidates, avoids CPU fallback for fatal linkage/OOM/Error cases, emits a terminal sanitized load status and allows the existing MainActivity callback to release its model-load lease. Focused Run `50180176470` passed on docs-only descendant `37e1d9f`; the tested application/test source content is from `b786ef7`.
- Whisper offline ASR now catches `LinkageError` separately and reports a terminal native-runtime error. The catch is within the existing worker `try/finally`, preserving PCM wipe and offline-ASR lease release. Exact source commit `cc040b6e591ca8e40f0f55ac9aeadeeb43730e1b` passed focused Run `50190988993`.
- A bounded source review also covered Whisper engine close/idle eviction, TTS native runtime load/unload, cloned-audio generation/playback and chat-model unload/switch state. No further deterministic source defect was established in this pass.
- User confirmed model downloads work normally; do not expand the frozen scope with a new persistent WorkManager downloader absent a reproducible failure.
- Still open: induced Android native-linkage failure/retry, actual emulator instrumentation, ARM64 native-enabled integrated APK, and ROG Phone 7 acceptance. Focused CI is not evidence for those runtime gates.
- Scope review: these changes close failure-reporting/resource-release gaps without changing models, normal fallback behavior, download architecture, performance tuning or the frozen WP-A–WP-G deliverable.


## Voice Center bilingual status card checkpoint — 2026-12-18

- Application-source commit `f50e4394804c637b577fa586fa03a1a384d2b630` adds independent live status text to the Chinese and Italian profile cards.
- The extracted `voiceSampleStatusText(language)` preserves the existing per-language diagnostics: imported source file, prepared 16 kHz reference, encryption-key availability, 192-dimensional embedding freshness, profile invalidation and TTS PCM validation. The global status line remains for operation-level progress.
- Exact-head focused CI Run `50263083239` passed the bounded JVM regressions, Android instrumentation Kotlin-source compilation and shell syntax validation.
- This closes the source implementation gap for per-language status visibility only. WP-A/WP-C visual, accessibility and lifecycle acceptance remains open until verified on the integrated runtime candidate; no APK, ARM64 or physical-device evidence is implied.
