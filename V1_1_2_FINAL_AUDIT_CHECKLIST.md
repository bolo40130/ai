# Version 1.1.2 Final Audit Checklist

# Current source-validation checkpoint — 2026-12-18

- Latest application/test source SHA: `11f4e145809a2c4913467eb2868a83bc1a8644fd`.
- Latest PR-head focused CI: [Run 50278011006](https://github.com/bolo40130/ai/actions/runs/50278011006) on exact PR HEAD `4d2b278cb2e2ef5893c53863f1217951be6fefbb` — completed successfully.
- Verified steps: selected bounded JVM regressions; Android instrumentation Kotlin-source compilation; emulator script syntax validation.
- The focused emulator filter script was updated at `1c51bb765fa8c0ceeae8f917c4337cc15f729a95`; its own Run `50269032715` was cancelled before jobs executed. The later exact PR-head Run `50278011006` passed the script syntax and source-compilation steps, but did not execute emulator tests.
- Evidence classification: source/CI validation only. This does **not** check off emulator instrumentation execution, standard APK build, ARM64 native APK packaging, or ROG Phone 7 acceptance.
- Voice Center bilingual profile cards, Test Center navigation/module/history coverage, accessibility helper and theme-focused test selection are included in the tested PR-head contents.
- Do not rerun unchanged bounded JVM/source-compilation checks. Reuse this evidence only while tested source/configuration/test inputs remain unchanged.



## Speaker extraction — source and automated validation
- [ ] Foreground/background policy covers every peer-runtime eviction and the transition into encoder loading.
- [ ] Speaker preparation re-checks foreground ownership before decrypt, checksum, native library/model load and JNI start; a background transition before JNI start pauses cleanly.
- [ ] If Activity backgrounds before JNI starts, no additional model eviction or encoder load begins; the exclusive lease is released exactly once.
- [ ] If Activity backgrounds after synchronous JNI extraction begins, the bounded operation completes or reports a real error, encrypted save is atomic, temporary plaintext is removed, and the lease is released exactly once.
- [ ] Progress UI uses truthful stage milestones; native extraction remains indeterminate unless native code provides a real progress callback.
- [ ] Model load false/exception/OOM/linkage paths always attempt safe encoder cleanup; native partial-initialization semantics are documented and tested.
- [ ] Upstream `spk_load` exception after partial backend/tensor allocation is followed by null-safe `spk_free`; JNI unload frees partial state even when the loaded flag was never set.
- [ ] WAV parser rejects malformed/truncated headers, unsupported formats, oversized PCM, invalid duration and non-finite/out-of-range samples.
- [ ] MediaCodec output accepts only PCM16/PCM_FLOAT/PCM8, rejects unknown encodings and partial interleaved frames, and enforces the five-minute/128-MiB decoded PCM cap.
- [ ] PCM conversion JVM tests cover stereo downmix for PCM16, PCM_FLOAT and PCM8, float NaN, frame alignment, unsupported bit depth and decoded-size bounds.
- [ ] PCM16, PCM_FLOAT and PCM8 decode/downmix; resampling produces valid mono PCM16 16 kHz output and correct RIFF sizes.
- [ ] VAD and energy fallback paths cover silence, music/noise, low voiced ratio, clipping, low/high volume, short audio and maximum-length audio.
- [ ] Model download verifies pinned revision, exact length and SHA-256; failed/corrupt assets are rejected and retry state recovers after process death.
- [ ] Chinese and Italian profiles remain isolated; profile/kind AAD mismatch and tampering are rejected.
- [ ] Encrypted embedding decrypts to exactly 192 finite floats (768 bytes); old valid profile is not destroyed by a failed replacement.
- [ ] Process-death cleanup removes only known temporary plaintext files and never permanent encrypted user assets.
- [ ] No duplicate extraction on repeated taps; no stale callbacks update a destroyed/recreated Activity.
- [ ] AppWorkGate ownership is released exactly once for success, failure, executor rejection, OOM, background pause and Activity destruction.

## Speaker extraction — ROG Phone 7 physical-device acceptance
- [ ] Import and prepare a Chinese sample; inspect duration, voiced ratio, clipping and prepared WAV format.
- [ ] Extract and save Chinese 192-float profile; close/reopen app and decrypt/validate profile.
- [ ] Repeat independently for Italian; verify one profile never overwrites the other.
- [ ] Test malformed audio, silent/noisy audio, clipped audio, short audio, maximum allowed audio and corrupted model file.
- [ ] Test backgrounding during peer-model eviction, encoder load, JNI extraction and encrypted save.
- [ ] Test repeated taps, hide progress, Activity recreation and process restart.
- [ ] Confirm encoder is unloaded after success and all failure paths; verify no stuck exclusive resource lease.
- [ ] Inspect logcat for native load/free errors and verify no sensitive audio/embedding contents are logged.

## Deferred post-integration branch — local chat performance baseline and tuning

> User-directed sequencing (2026-12-18): these benchmark and tuning items remain outside the frozen 1.1.2 scope. After #138/#139 source integration, pause and ask the user; do not build an APK. Once authorized, cut the dedicated performance branch from the exact integration SHA and complete performance feasibility/optimization before final APK packaging. Any benchmark APK/device build requires explicit authorization.
- [ ] Fixed short/medium/long benchmark prompts and a scoring rubric are versioned with the plan.
- [ ] Cold model-load time and warm-turn latency are measured separately.
- [ ] At least five warm repetitions per prompt/backend/configuration after a separate cold-load sample, under comparable thermal and battery conditions; report median and slowest run.
- [ ] Record backend, CPU thread count, prompt/context size, end-to-end first chunk, inference first chunk, total response time, characters/second, PSS/peak PSS and thermal state.
- [ ] GPU and CPU configurations are compared; CPU threadCount sweep uses only supported LiteRT-LM API.
- [ ] Qualcomm QNN / AI Engine Direct / HTP NPU feasibility is investigated against the exact ROG Phone 7 chipset, pinned LiteRT-LM version and Qwen3-0.6B artifact; compare NPU only if a supported compatible path is proven, otherwise record a clear no-go rather than claiming NPU acceleration.
- [ ] MTP/speculative decoding is tested only if exact model artifact/runtime supports it; default remains unchanged otherwise.
- [ ] Compare answer correctness, Chinese explanations, Italian grammar corrections and context continuity before/after tuning.
- [ ] No default output-token or context truncation is introduced without paired quality evidence.
- [ ] Adopt only repeatable improvements meeting the plan threshold; document negative experiments and retain the safest configuration when gains are inconclusive.
- [ ] Re-run changed JVM tests and only the user-authorized benchmark/final build gate; do not launch overlapping Gradle packaging jobs.

## Integration, performance-first sequencing and delivery
- [ ] Re-read development handbook, 1.1.1 dependency status and this plan before integration.
- [x] Historical intermediate Android Debug CI, JVM tests and ARM64 native build passed on integration commit `e0a2b0fc8631d827d58f8d888782128b728b71d4` (standard Run `49555423184`; native Run `49555423304`). This is not current-head release evidence.
- [x] Historical intermediate artifact metadata, ARM64 ABI, SHA-256 and included native libraries were verified (native APK SHA-256 `4fc15dbdae61f65716a15a067f92b966c62e09d8d7969787fcfcb569ae90295b`). This is not the final integrated candidate.
- [ ] Complete ordered #138/#139 source integration and record exact integration SHA.
- [ ] Pause after integration and obtain user authorization before any APK build.
- [ ] After authorization, create the performance branch and complete the benchmark/CPU/GPU/QNN-NPU feasibility plan before final APK packaging.
- [ ] Obtain explicit authorization for any benchmark APK/device-install build and again before final APK packaging.
- [ ] Install the final authorized ARM64 native-enabled APK on ROG Phone 7 and complete the physical-device checks above.
- [ ] Report source review, unit tests, instrumentation, CI build, emulator and physical-device acceptance as separate statuses.


## 1.1.2 source-review checkpoint (2026-12-14)
- [ ] Run the new PCM unit tests and the existing cleanup/vault tests at the next authorized focused validation gate.
- [ ] Build the JNI cleanup changes for ARM64 and verify native symbols/ELF/APK integrity at the integration gate.
- [ ] Verify on ROG Phone 7 that backgrounding before JNI pauses, backgrounding during JNI completes safely, and no exclusive lease or plaintext file remains.
- [ ] Compare old vs new local Qwen direct-answer mode using identical prompts; record first-chunk latency, total time, chars/s, backend, model-load time, prompt size, PSS and thermal state.
- [ ] Do not claim a speed improvement until target-device A/B results are recorded.
- [ ] Evaluate the newer Qwen3 dynamic-INT4 artifact only after exact revision/SHA pinning and LiteRT-LM 0.19.0+ compatibility checks; keep current INT8 as rollback until device acceptance.


## Chat responsiveness — additional streaming measurement
- [ ] First-chunk latency remains visible after subsequent chunks arrive.
- [ ] Cloud Gemini/Groq completion reports end-to-end time, output characters and end-to-end average characters/second.
- [ ] Local completion reports selected backend, model-load duration, prompt character count, inference first chunk, total inference time, character throughput and PSS.
- [ ] Metrics distinguish end-to-end latency from inference-only latency; do not label character throughput as token/s.
- [ ] Compare direct-answer mode against the prior thinking-enabled local Qwen behavior using identical Chinese/Italian tutoring prompts.


## Speaker profile consistency and Keystore recovery
- [ ] Prepared reference is written to the inactive encrypted slot; the active slot pointer and generation commit only after the new encrypted file is complete.
- [ ] Failed preparation before generation commit preserves the previous prepared reference and matching embedding.
- [ ] After a new prepared generation commits, every TTS entry point rejects the previous embedding until a new embedding is saved for that generation.
- [ ] Process death before slot commit keeps the old profile usable and startup removes the orphan candidate; process death after slot commit keeps the new reference active and rejects stale embedding.
- [ ] Import/delete invalidation marker blocks TTS during interrupted cleanup and startup recovery removes stale prepared/embedding assets.
- [ ] Legacy 1.1 profile migration only accepts a matching timestamp order; an embedding older than the prepared reference is rejected and re-extraction is required.
- [ ] Missing Keystore alias: decrypt fails with a clear missing-key error, no replacement alias is created, encrypted file bytes remain unchanged, and new encryption is blocked while existing encrypted assets remain.
- [ ] Concurrent VoiceSampleVault instances cannot race to create/replace the same alias.
- [ ] Instrumentation tests use an isolated test alias and never delete the production voice-vault alias.
- [ ] Voice profile deletion runs off the UI thread and reports recoverable failure without falsely claiming deletion succeeded.
- [ ] Restore rollback journal snapshots/restores prepared slot, generation, embedding generation and invalidation marker values, including Boolean type.


## Deferred post-integration branch — ROG Phone 7 local/cloud response benchmark prompts

> Run this benchmark after 1.1.2 integration on the separate AI response/model-feasibility branch. Do not start it on the release branch or delay 1.1.2 closeout for these experiments.
- [ ] Run the fixed short Chinese translation prompt, short Italian explanation prompt, medium Chinese grammar explanation prompt and one multi-turn follow-up.
- [ ] Separate cold model load from warm turns; repeat warm prompts at least five times and record median/slowest result.
- [ ] Compare old thinking-enabled local APK and new direct-answer local profile using identical prompts.
- [ ] Record backend, load time, end-to-end first chunk, inference first chunk, total time, output chars, inference chars/s, prompt chars, PSS and thermal state.
- [ ] If Gemini/Groq are configured, record provider and end-to-end first-chunk/completion timings separately from local metrics.


## Keystore status and metric interpretation
- [ ] Keystore status inspection does not create or replace a key; it verifies that the existing AES-GCM key can initialize.
- [ ] Missing-key warning appears only when encrypted voice assets exist; raw legacy audio without encrypted assets is not falsely reported as undecryptable.
- [ ] Encrypted speaker embedding reads are capped at 2 KiB before allocation.
- [ ] Local status distinguishes recent model-load time, current-turn request-plus-memory character count, inference-only throughput and end-to-end throughput. It must not imply that request-size characters include the full retained conversation.
- [ ] Cloud status keeps end-to-end first-chunk/completion timing distinct from local inference-only metrics.
- [ ] App system backup is disabled and custom portable backup excludes private voice samples and speaker embeddings.


## Startup restore ordering and profile access lock
- [ ] Startup temp cleanup does not delete rollback journal files or inactive profile slots needed by portable-restore recovery.
- [ ] Inactive prepared-slot reconciliation runs only after restore recovery succeeds.
- [ ] If restore recovery fails, rollback assets are preserved and profile cleanup remains blocked.
- [ ] Profile migration, import, preparation, extraction, deletion and TTS profile reads are blocked during active backup/restore or restore recovery.
- [ ] After successful restore, profile slot reconciliation runs and the voice status is refreshed.


## Imported-source transaction and durable slot-pointer recovery
- [ ] Import writes a unique encrypted source generation and never overwrites the active source before metadata commit.
- [ ] Source pointer, duration/display metadata and invalidation gate commit in one preference transaction.
- [ ] If metadata commit fails, old and new encrypted source files remain until startup reconciles against durable preferences.
- [ ] After a successful commit, orphan source cleanup keeps only the active language source and does not touch the other language or unrelated files.
- [ ] If prepared-slot pointer commit fails, both encrypted slots remain; startup removes the inactive slot using persisted preferences.
- [ ] If app backgrounds during synchronous JNI embedding extraction, the result is not persisted after JNI returns.
- [ ] Test import interruption before encryption, after encryption/before pointer commit, after pointer commit/before invalidation completion, and SharedPreferences commit failure.

- [ ] Startup temp cleanup does not mutate permanent voice assets before portable-restore rollback recovery completes.
- [ ] Permanent source/slot reconciliation runs only after restore recovery succeeds and no backup restore is active.

- [ ] Replacing the legacy Italian `my_voice_reference.wav` removes it only after a new Italian imported source is active; importing Chinese audio must preserve it.
- [ ] Missing-key recovery refuses key creation if the voice directory cannot be inspected or is not a directory.

- [ ] Import staging buffer is wiped on success and all exception paths; plaintext staging deletion failure prevents source-pointer commit.
- [ ] Validate 44.1 kHz and 48 kHz mono/stereo recordings through decode, downmix, 16 kHz resampling and MECT-B2 extraction; inspect the prepared WAV and compare embedding stability before considering a higher-quality anti-alias resampler.

- [ ] PR #139 base is the 1.1.1 development branch and the review diff contains only the 1.1.2 delta.
- [ ] Cloud validation runs `testDebugUnitTest`, `assembleDebug` and `assembleDebugAndroidTest` on PR #139.
- [ ] Native workflow runs both preparation and ARM64 APK packaging on PR #139; skipped status does not count as validation.

- [ ] Full profile deletion commits both invalidation and delete-pending markers before deleting files.
- [ ] Process death after marker commit, after prepared-asset deletion, and during imported-source deletion resumes deletion at next startup.
- [ ] Recovery clears metadata/markers only after all known encrypted source, prepared and embedding files are deleted.
- [ ] Import replacement sets invalidation only (not delete-pending) and preserves the newly active source.
- [ ] Portable restore rollback preserves/restores the delete-pending Boolean.
- [ ] Corrupt or path-traversal imported filename values are rejected and never used as file paths.

- [ ] Orphan cleanup preserves only a filename that passes the imported-source allowlist; invalid preference paths are never used as active paths.
- [ ] Missing/invalid imported-source metadata is shown as a repair/re-import state, not as a valid empty profile.

- [ ] Simulate or use malformed/stalled decoder input and confirm the worker exits after 60 seconds without progress, releases MediaCodec/MediaExtractor, deletes transient PCM and releases the exclusive work lease.


## Exact-head CI evidence (80c8d7f)
- [x] Android unit-test/build workflow completed successfully for exact head `80c8d7f527318b7245684b14c015d5f1845848bb` (run `49245749266`).
- [x] ARM64 native workflow completed successfully for exact head `80c8d7f527318b7245684b14c015d5f1845848bb` (run `49245749269`); native ELF/ABI/checksum verification succeeded.
- [x] Debug APK and ARM64 native APK artifacts were published.
- [ ] Run Android Keystore instrumentation tests on a real Android device/emulator; current CI only assembles the instrumentation APK.
- [ ] ROG Phone 7: import Chinese and Italian references, prepare WAV, extract 192D embeddings, relaunch and verify persistence, synthesize/play PCM, test delete/recovery and background interruptions.
- [ ] ROG Phone 7: compare identical local Qwen prompts across at least five repetitions, warm/cold model, GPU/CPU backend, first-token latency, completion time, output length and PSS. Compare cloud provider only when user has opted in and network is stable.


## User-approved 1.1.2 scope-freeze acceptance additions — 2026-12-14

### Tool Center and navigation
- [ ] Tool Center landing page is a responsive two-column grid of category cards.
- [ ] Category pages use concise lists; each feature opens a real feature page with working controls.
- [ ] Learning-first workflows (curriculum, vocabulary, mistakes) are not duplicated in Tool Center.
- [ ] Navigation/back behavior is correct and does not interrupt downloads, recording, model loading, extraction or tests.

### Voice Center and speaker cloning
- [ ] ASR, TTS, speaker cloning and runtime health are grouped in Voice Center.
- [ ] User imports one audio sample and starts one clone workflow; analysis/preparation/extraction are automatic stages.
- [ ] Chinese and Italian profiles remain independent; failed replacement preserves the previous valid profile.
- [ ] Encrypted save, restart recovery, TTS profile binding and actual native PCM/playback checks are covered.
- [ ] Progress is truthful; no invented percentage for synchronous JNI extraction.

### Unified test center
- [ ] One global manual full-system test entry exists.
- [ ] Individual module suites are selected and launched only from the same test center.
- [ ] Feature pages show status/latest result but no duplicate manual test-launch controls or separate histories.
- [ ] Model install/update/reload triggers a lightweight real activation smoke test, not the full benchmark.
- [ ] Shared history records source SHA, model/backend, device, timing, outcome and evidence type.
- [ ] Skipped, stale and device-only checks are never shown as passed.

### Appearance
- [ ] Light, Dark and Follow system modes are persisted.
- [ ] Dark palette is intentionally designed, not mechanically inverted.
- [ ] Chat, learning, vocabulary, OCR, voice/model, Tool Center, test center and settings are visually checked.
- [ ] Theme changes preserve active work and navigation state.

### Integration and delivery
- [ ] Focused code/test evidence is recorded per work package.
- [ ] One coherent standard + ARM64 native integration checkpoint passes.
- [ ] APK integrity, native library architecture and checksum are verified.
- [ ] ROG Phone 7 checks are separately reported; CI is not presented as physical-device acceptance.


### Implementation evidence — Tool Center navigation batch 1
- [x] Source change committed: responsive two-column category grid and category/feature page navigation.
- [x] Existing feature controls moved into their relevant pages; OCR shortcut reuses the existing image flow.
- [ ] Android unit/build CI for commit `e06da6b0cacdaf2515fc319e00189324b1889219` completes successfully.
- [ ] Verify category-to-feature/back navigation and retained task state on emulator/ROG Phone 7.
- [ ] Split any remaining multi-operation feature pages where one page still contains unrelated controls.


## Follow-up — Tool Center Kotlin compile repair (2026-12-14)

- Source commit: `d7c5699443172333c613ae84b64b68651c18f69b`.
- Removed the duplicate local `styleToolButtons(View)` declaration that caused conflicting overloads and ambiguous calls in `MainActivity.kt`.
- Replaced the invalid `minHeight` property assignment on the category tile with Android View's `minimumHeight` property.
- The prior exact-head CI runs for `862f392a80b1488a5a6a1a299d4467f180702c56` failed at Kotlin compilation in both standard and native-enabled APK workflows. The ARM64 preparation job succeeded; native-enabled APK compilation failed at the same Kotlin errors before native packaging.
- Validation of the repair commit is still pending. No APK artifact, compile pass, or device acceptance is claimed for `d7c56994`.
- Remaining confirmed scope gaps: one-step speaker-clone flow; global full-system/module test runner and shared history; model activation smoke tests; persisted Light/Dark/Follow system theme; full visual redesign and screenshot review.


## Implementation evidence — automatic speaker-clone workflow (2026-12-14)

- Source commit: `fda387e62d1576ea6ff94217be9a2057b0ddb308`.
- [x] The per-language user action is now a single import-and-create-profile entry; separate manual analysis and extraction buttons were removed.
- [x] After a successful encrypted import and profile invalidation commit, the app automatically starts local audio analysis/preparation.
- [x] After preparation commits the new generation and encrypted prepared asset, the app automatically starts MECT-B2 192D extraction.
- [x] After encrypted embedding save, the app reopens/decrypts the profile and checks dimension, finite values and prepared-generation binding before reporting it as a valid TTS input.
- [x] Import/preparation work gates are released before the next stage is scheduled; failures do not advance to the next stage.
- [ ] Actual ZONOS3 native generation and PCM validation are still a separate pending gate; the profile read-back check is not represented as a successful speech-generation test.
- [ ] Kotlin compilation, focused tests and ROG Phone 7 end-to-end testing have not been run for this source commit. No CI/build/device pass is claimed.

- Follow-up source commits: `87e2d91b20ce9013211120075b46610b3afd4ee4` removed the confirmation-dialog dependency from the automatic path; `a84820b827fe69060facdd2ba789fa1eb0bfa716` corrected the labeled early-return in the extracted preparation lambda. A delimiter/string-aware source scan found balanced Kotlin delimiters and no stale manual-action labels; this is not a Kotlin compiler result.


## Follow-up — automatic speaker-encoder download continuation (2026-12-14)

- Source commits: `2577dae08a038aad881ca2af4efc9f605f9ba6ba` and `bea1de38c15f9c3745b3796b40ec1995c6851245`.
- When a prepared Chinese or Italian voice sample reaches the speaker-extraction stage without the pinned MECT-B2 encoder, the app now persists the pending language and starts the existing DownloadManager transfer automatically.
- The existing fixed file-size/SHA-256 verification remains authoritative. Only after successful verification does the callback resume extraction for the pending language.
- Download failure, insufficient storage, transfer-start failure, explicit cancellation and model deletion clear the pending continuation; the UI reports that the workflow paused and existing valid profiles are retained.
- A pending language is stored in private voice preferences so DownloadManager completion can resume after Activity/process recreation.
- Evidence level: source implementation only. No Kotlin compilation, unit test, CI pass, APK artifact or ROG Phone 7 validation is claimed. Native ZONOS3 PCM generation/playback is still a separate pending gate; this change does not auto-download the approximately 1.12 GB TTS runtime.


## Follow-up — silent native PCM validation for saved speaker profiles (2026-12-14)

- Source commits: `17b472c5aced80ecdbf22120d332515012b7d123`, `744fb2392ec98daac62940b74c549b5b722946e8`, and `24856deacd7a486897ead390703960e3dfdf74b8`.
- A newly encrypted Chinese or Italian 192D profile now records a pending native TTS check. If ZONOS3 is not resident, the pending state is retained; a successful model load or foreground resume retries it.
- When the runtime is resident, the app acquires the MANUAL_TTS work lease, decrypts only the matching language embedding, invokes the real JNI `nativeGenerateSpeech()` with `cmn` or `it`, validates the returned float PCM through `NativeTtsPcmDiagnostics.validate()`, and zeroes both PCM and embedding buffers.
- This check does not create an AudioTrack and does not play audio. The result is stored separately for each language and surfaced in the voice-profile status. New reference audio clears the previous generation's PCM result.
- The probe is gated by foreground/runtime/backup state and the shared work gate. It requests native generation cancellation on backgrounding and Activity destruction; an interrupted foreground transition retains the pending check.
- Evidence level: source implementation plus a string/comment-aware Kotlin delimiter scan (balanced, 12,948 lines at the checked blob). No Kotlin compilation, unit-test pass, successful CI run, APK artifact or ROG Phone 7 validation is claimed. Real listening/playback remains a separate acceptance step.


## Follow-up — shared on-device test history (2026-12-14)

- Source commits: `c57f5b16042432914b54c492739a5d2be5f72912`, `88cbd851e71f22f1962c813f2a492ac712dffee6`, `79a3df79d9aa11b8446d36c6ef1df120b637d291`, and `8a7954c5b1e8d3f25dbe47b13501d00fd826f018`.
- Added a shared local history view in the device performance diagnostics. It retains the latest 20 records, newest first.
- The existing full model co-residency/performance run and the silent Chinese/Italian speaker-profile PCM checks now write their outcomes into this shared history. Cancelled and failed outcomes are distinguished from completed checks.
- The history stores only timestamp, test category, outcome and a bounded diagnostic summary. It does not store prompts, audio, speaker embeddings or learning records.
- Evidence level for that earlier batch: source implementation plus balanced Kotlin delimiter scan. Subsequent batches add real storage and speaker-profile read-back runners, plus a native TTS PCM runner; the latest TTS runner has not yet been compiled or executed. Other per-module runners and automatic model activation checks remain outstanding. No ROG Phone 7 validation is claimed.


---

## Project-handbook control and final 1.1.2 release gate

The controlling project objective, frozen WP-A–WP-G scope, delivery sequence and completion definition are in `V1_1_2_DEVELOPMENT_PLAN.md` under **1.1.2 Project Handbook — authoritative delivery contract**. Before changing implementation or marking checklist items, re-read that section and `DEVELOPMENT_RULES.md` section 16.

- [ ] WP-A Product-wide UI: actual screen-family redesign, Light/Dark/Follow system, screenshot and interaction/accessibility review.
- [ ] WP-B Tool Center: approved Scheme B two-column grid, six categories, category/feature pages, correct back navigation and persistent background tasks.
- [ ] WP-C Voice Center: real ASR/TTS grouping; one-step Chinese/Italian speaker-clone pipeline; MECT-B2 verified extraction; encrypted profile recovery; real JNI PCM validation; separate AudioTrack/listening acceptance.
- [ ] WP-D Unified test center: one global full-system entry, independent module suites, automatic model activation smoke tests, shared history, truthful outcomes and cancellation/recovery.
- [ ] WP-E AI responsiveness: T01–T05 fixed prompt suite, Gemini/Groq/local Qwen separately identified, cold/warm measurements and ROG Phone 7 A/B evidence before performance claims.
- [ ] WP-F Privacy/reliability: local encrypted voice data, no sensitive test uploads, secure secret handling, bounded work, correct lifecycle/resource cleanup and pinned model/toolchain integrity.
- [ ] WP-G Integration/delivery: dependency-safe integration; required focused tests; standard + ARM64 native gates on one exact commit; APK metadata/ABI/signature/integrity/SHA-256; installable native APK and honest test report.
- [ ] Every visible control performs its advertised real operation; no placeholder/demo-only feature page or fabricated progress/result.
- [ ] Final report includes exact source SHA, CI run/job IDs, artifact URL, APK SHA-256, test evidence, untested/device-only checks and known limitations.
- [ ] ROG Phone 7 physical-device acceptance is completed and recorded before declaring 1.1.2 accepted.

## WP-D — unified test-center implementation checkpoint
- [ ] Integrate the versioned TestCenterPlan registry with the single global test-center UI and shared executor.
- [ ] Wire each declared module suite to a real operation; declarations alone are not executed test evidence.
- [ ] Persist complete per-case evidence metadata and outcomes in the shared history.
- [ ] Trigger the three-case lightweight activation suite only after a successful model install, update or reload.
- [ ] Verify cancellation, background navigation continuity and resource-gate release for every executor.
- [ ] Keep physical-device-only ASR recording, TTS playback/listening and lifecycle checks as Needs physical-device check until performed on ROG Phone 7.


## Stage-gate acceptance tracking

### Stage 0 — Baseline and scope lock
- [ ] Required 1.1.1 dependency/base confirmed; no unrelated branch retargeting.
- [ ] Handbook, rules, scope freeze, UI direction, test architecture and audit list reviewed for this batch.
- [ ] Existing implementations and evidence classified; gaps mapped to WP-A–WP-G.
- [ ] No unapproved 1.1.3 scope.

### Stage 1 — Core runtime, orchestration and reliability (WP-C–WP-F)
- [ ] Voice Center, ASR/TTS and speaker workflows have real success/failure/cancel/retry paths.
- [ ] Unified full-system executor runs real operations and reports every case honestly.
- [ ] Independent module runners are connected to real module operations.
- [ ] Per-case evidence ledger is persisted and displayed; sensitive user content is excluded.
- [ ] Model activation smoke suite runs after successful install/update/reload only.
- [ ] Provider identity, local model and performance evidence is correctly attributed.
- [ ] Privacy, encryption, integrity, lifecycle and resource-release checks pass.

### Stage 2 — Visual/navigation integration (WP-A–WP-B)
- [ ] Persisted Light/Dark/Follow system theme works across all in-scope screens.
- [ ] Scheme B Tool Center contains all six frozen categories and working feature pages.
- [ ] Navigation/back behavior and task continuity work.
- [ ] Empty/loading/error/success states, accessibility, touch targets and insets reviewed.
- [ ] Screenshot review completed for key screens in both themes.

### Stage 3 — Integrated regression (WP-G)
- [ ] One candidate source SHA selected after Stages 1–2.
- [ ] Focused tests pass before integration build.
- [ ] Standard Android and ARM64 native workflows pass for the same SHA.
- [ ] Native libraries, package/version, ABI, signature and APK integrity verified.

### Stage 4 — Final APK delivery
- [ ] Exact ARM64 native-enabled APK artifact retrieved and verified.
- [ ] Source SHA, CI run/job, artifact URL and APK SHA-256 recorded.
- [ ] Package/version/ABI/signature and installation instructions recorded.
- [ ] Known limitations and untested items clearly reported.

### Stage 5 — ROG Phone 7 physical acceptance
- [ ] Install/upgrade, permissions, recording, ASR, TTS, speaker profiles and model lifecycle tested.
- [ ] Memory/thermal/resource behavior and foreground/background transitions tested.
- [ ] Every visible in-scope control tested.
- [ ] Physical-device-only outcomes and evidence recorded; no emulator substitution.

## Implementation evidence — unified test-center runner batch (2026-12-14)

This is a source-status record, not a passed acceptance gate. Keep the Stage 1 checkboxes above open until the latest source has focused validation and every frozen runner is connected.

- Storage persistence runner: source-implemented; writes, reads and removes a random temporary preference without touching learning data.
- Speaker profile read-back runner: source-implemented; read-only decrypts existing prepared references and embeddings, validates generation pairing and language-bound encryption, wipes temporary buffers and removes temporary plaintext. It never replaces or invalidates saved profiles.
- TTS native PCM runner: source-implemented; requires the native TTS runtime to be already loaded and one eligible Chinese/Italian profile. It calls real ZONOS3 JNI, validates actual PCM, supports explicit and lifecycle cancellation, clears embedding/PCM buffers and records one case result. It does not play audio; playback and audible quality remain separate.
- OCR local-image runner: source-implemented; generates a deterministic `CIAO MONDO` bitmap fixture and runs the bundled on-device ML Kit OCR path. It records only whether non-empty text was returned, never persists the recognized text, and recycles/wipes temporary image resources. Its cancellation is cooperative after ML Kit's non-interruptible task completes; this proves the OCR pipeline, not real-world photo accuracy.
- Local Qwen inference runner: source-implemented in `6d4d5c39d9372f74ddacd1894d8532732a84131f`; requires the model to already be loaded and its pinned integrity marker to be valid. It sends a fixed Italian-learning prompt only to the local Qwen engine, records non-empty output status and runtime metrics/backend, supports user and lifecycle cancellation with session recovery, and never stores the prompt or generated answer. Model load/reload remains a separate activation check.
- Stability cancellation/recovery runner: source-implemented in `80c35f9cd8ed7030fbacf94525d1b3c2cd73d824`; requires verified local Qwen already loaded, sends a fixed local prompt, cancels after the first output chunk, waits for LiteRT-LM recovery and checks the engine is ready with no generation active. Lifecycle backgrounding cancels the probe; prompt/output text is not stored. It has not yet been compiled or run.
- Still outstanding: ASR real-language fixtures/recording, AI routing T01–T05 runner, shared full-system coordinator and automatic model-activation triggers.
- Standard Android CI run 49332400549 and ARM64 native CI run 49332400608 both passed for application-source checkpoint b4a792db484e3677c4d36e00766f159d47a313c1. The native artifact belongs to that earlier checkpoint and does not include the later TTS runner.
- Current source head: 80c35f9cd8ed7030fbacf94525d1b3c2cd73d824. No CI run or APK build is claimed for this latest source. The workflow trigger policy now reserves Android/ARM64 builds for integration/release gates or explicit workflow dispatch.


## Stage 1 source checkpoint — bilingual ASR language probe (2026-12-14)

- [x] Source runner added for user-started Italian and Chinese microphone phrase checks, using the existing in-memory recorder and real Whisper inference.
- [x] Keyword-based phrase validation added; empty/nonmatching transcripts cannot pass.
- [x] Audio samples and transcript are not persisted; only non-sensitive case evidence is recorded.
- [ ] Focused JVM policy tests have not yet been executed.
- [ ] Current branch has not been compiled or run through CI for this change.
- [ ] Italian/Chinese microphone capture and recognition still require ROG Phone 7 validation.


## Stage 1 source checkpoint — AI inference and model activation (2026-12-14)

- AI-T01–T04 have a source-implemented sequential cloud executor for one explicitly selected Gemini or Groq provider. It asks for a separate confirmation before four synthetic requests, records each case independently, and does not retry or silently fail over.
- AI-T05 uses the real local Qwen inference path and shares one generation with LOCAL-MODEL-INFERENCE. Prompt and answer content are not persisted.
- A focused pure Kotlin policy compiled locally and seven smoke assertions passed. This does not establish Android app compilation.
- MODEL-ACTIVATION-IDENTITY, MODEL-ACTIVATION-LOAD and MODEL-ACTIVATION-INFERENCE now have an automatic source path after a newly successful local-model load callback only. Inference is marked Not tested when lifecycle or resource conditions prevent safe execution.
- Latest source: `65ae504061a67997149c49c924a199f3e9647725`. No CI run or commit status exists for this SHA. Android build and physical-device checks remain open.
- **This is source-status documentation only. Keep the Stage 1 checkboxes above unchecked** until the latest source is compiled and focused automated evidence is available, all runners are coordinated, and physical-device-only checks are recorded separately.


## Stage 1 source checkpoint — serial orchestration core (2026-12-14)

- [x] Add a serial coordinator contract with progress, per-case result and completion callbacks.
- [x] Normalize executor results to the frozen case identity and enforce evidence before Passed.
- [x] Keep cloud-provider cases behind their separate explicit-consent flow.
- [x] Keep physical-device-only cases out of automatic execution.
- [x] Add cancellation handling and ignore duplicate runner callbacks.
- [x] Add focused JVM test source for the coordinator's safety and sequencing rules.
- [ ] Attach the coordinator to MainActivity with a real entry point, live progress/cancel UI and per-case ledger persistence.
- [ ] Connect each eligible independent module runner through a completion callback adapter.
- [ ] Execute the repository JUnit suite and validate the latest Android source/CI build.
- [ ] Complete ROG Phone 7 physical-device checks.
- The source-only coordinator syntax check passed against minimal Kotlin type stubs; this is not a JUnit run or Android build. Keep the Stage 1 exit gate open.


## Stage 1 source checkpoint — first MainActivity suite integration (2026-12-14)

- [x] Add a user-facing unified-suite entry to the performance/test-center screen.
- [x] Display per-case progress and final outcome counts.
- [x] Support suite cancellation and persist each generated case result to the bounded evidence ledger/shared history.
- [x] Connect the real temporary-storage persistence probe through a completion callback.
- [ ] Connect all remaining eligible runners; currently non-connected cases are explicitly Not tested.
- [ ] Run Android compilation and the repository JUnit suite against the latest source.
- [ ] Validate dialog lifecycle, cancellation and evidence display on an emulator and ROG Phone 7.
- The suite is deliberately partial: one automatic runner is wired. Do not mark the unified full-system acceptance gate complete.


## Stage 1 focused correctness fix — bilingual speaker-profile read-back
- [x] Add an explicit policy that requires every existing language profile candidate to pass read-back before the combined case can pass.
- [x] Add unit test source for zero candidates, one valid profile, both valid profiles, partial success and total failure.
- [x] Wire the policy into the real unified test-center read-back runner; partial bilingual failure is reported as Failed.
- [ ] Execute the repository JUnit test for `TestCenterPlanTest` on the exact candidate SHA.
- [ ] Compile the latest Android source and complete the controlled Stage 3 build at the planned integration checkpoint.
- [ ] Verify both language profiles and failure behavior on ROG Phone 7.

## Cross-session continuity acceptance
- [ ] Continuity protocol and current handoff are present on the active release branch.
- [ ] Handoff records the exact application-source checkpoint and separately identifies test/build/APK/device evidence.
- [ ] New-session startup verifies live branch, HEAD, PR dependency and CI before implementation.
- [ ] No completion claim is based only on chat history or source presence.

## Test Center — safe backup/recovery manual acceptance
- [ ] Unified suite reports STORAGE-BACKUP-RECOVERY as NEEDS_PHYSICAL_DEVICE_CHECK, not Passed, until user-led evidence is recorded.
- [ ] Create a password-protected backup to a separate file and verify correct-password readability.
- [ ] Verify a wrong password is rejected and current learning data remains unchanged.
- [ ] Perform successful restore only on a disposable/test dataset or after independently securing the current dataset; never use an automated runner against live user data.
- [ ] Verify vocabulary, course mastery, stage progress and quiz mistakes after restore.
- [ ] Verify conversations, private facts and local Chinese/Italian voice profiles remain unchanged.
- [ ] Record device/app version, backup source, test steps and actual result. Backup creation alone does not pass restore acceptance.


## Implementation evidence — in-center AI cloud and bilingual ASR checks (2026-12-15)

- AI-routing module now exposes Gemini/Groq T01–T04 through the existing separate provider eligibility and explicit confirmation flow. Cloud results are written to the shared Test Center ledger; no cloud requests are automatically sent by full-system execution.
- ASR module now exposes Italian and Chinese real-microphone probes. A successful physical microphone capture records `ASR-DEVICE-RECORDING`; language results use `PHYSICAL_DEVICE` evidence so device-only cases cannot be passed by automated/emulator evidence.
- Source commits: `d8e4a859a32235d72c60f435f67ee4873b2f3203`, `290c9a6d07bf598685c5fe3093f68aeae8ed86b4`.
- [ ] Compile and execute focused JVM tests for the changed source.
- [ ] Run Android instrumentation/emulator checks at the approved integration gate.
- [ ] Exercise Italian, Chinese and recording checks on ROG Phone 7; verify permission denial, cancellation, short capture, background interruption and resource release.
- [ ] Verify Gemini/Groq selection, consent recheck, quota failure, cancellation and provider-specific result attribution using explicitly authorized test accounts.
- Evidence boundary: source-only; none of the above runtime or device checks are claimed passed.


### ASR physical-evidence guard — source follow-up

- [x] Source distinguishes common emulator fingerprints from non-emulator devices before assigning microphone evidence.
- [ ] Verify on emulator that a successful mic probe remains NEEDS_PHYSICAL_DEVICE_CHECK.
- [ ] Verify on ROG Phone 7 that real microphone capture and bilingual keyword checks record PHYSICAL_DEVICE evidence.
- Source commit: `38b5766b438f4f010d98ced3a70c0dc662e194e9`. Source checkbox only; runtime acceptance remains open.


## WP-A / WP-D — Performance Center recommendation card

- [x] Source: live plain-language recommendation rendered from current memory/thermal/model residency snapshot and persisted model coexistence test outcomes.
- [ ] Review recommendation and layout in Light/Dark/Follow system on ROG Phone 7.
- [ ] Verify refresh behavior during active model loading/testing and after process recreation.
- [ ] Compile and include in the final ARM64 native-enabled APK.


## WP-C / WP-D — explicit native TTS playback-state action

- [x] Source: TTS module detail exposes a user-confirmed local native-voice playback check.
- [x] Source: playback result is tied to the frozen TTS-PLAYBACK-STATE case and requires AudioTrack playback-head completion.
- [x] Source: emulator evidence cannot be normalized to a physical-device pass.
- [ ] Compile and run focused JVM/Android checks.
- [ ] Verify playback state, cancellation, timeout, AudioTrack error/recreation and resource release on emulator.
- [ ] Verify on ROG Phone 7 with Chinese and Italian profiles; separately perform subjective audible-quality listening acceptance.
- [x] Ensure Test Center playback-state evidence covers both Chinese and Italian profiles. Current source iterates every configured profile in deterministic order and fails closed if any configured profile is incomplete; exact-head policy tests and focused CI passed. Real playback remains a separate open gate.
- Source commit: `6f05cb74c4c7517691633ac6e63ddeb099fdd414`. Source checkboxes only; runtime/device acceptance remains open.


## Bilingual TTS playback evidence — 2026-12-15
- [x] The Test Center playback-state runner enumerates every configured Chinese/Italian profile and refuses to pass when any configured profile is incomplete or invalid (source-reviewed at dacb46c; focused VoiceProfileGenerationPolicyTest passed).
- [x] For each configured profile, independently decrypt the matching 192-value embedding, synthesize a language-specific utterance, validate PCM, play through AudioTrack, and wait for the playback head to reach its target (source-reviewed; runtime playback not yet executed).
- [x] Source review confirms cancellation/foreground checks at each profile boundary, AudioTrack interruption handling, per-language PCM/embedding zeroization and one lease release after both sequential profile runs. Runtime/emulator/device verification remains open.
- [x] Confirmed source records both language summaries in one TTS-PLAYBACK-STATE revision 2 result; a single-language setup validates only the one configured profile. Runtime evidence remains pending.
- [ ] This automated playback-state result does not replace separate human listening checks for Chinese and Italian naturalness, pronunciation, volume and intelligibility.
- Source-only implementation commits: `3137de7782e68e97d87c26f96c30659846cc9565`, `1c51ed7634e6032c85f2640c31bc3c5aff3967d8`, `8a93e0a26c407ef167b5bca7257ef66e5339a014`, `f6f808eda5e65355a427fd8afef90b21a2356739`, `67b32f4e43541c06d1049daa47da4abf401c82e3`, `cca7fc7f2488fcd0cfcb4876d6b57c81abe55c96`.
- No Kotlin compile, JUnit, instrumentation, native build, APK or ROG Phone 7 playback/listening acceptance is claimed.


## Voice profile input scope decision — 2026-12-15
- [x] User confirmed voice-clone samples should be imported from existing audio files; in-app voice recording is explicitly out of scope.
- [x] Keep Android document-picker import as the sole voice-clone sample acquisition path.
- [ ] Improve import validation and user-readable failure feedback; do not add recorder UI.
- [ ] Verify extraction, cloned-voice bilingual synthesis/playback and chat auto-speak on the supported device; ordinary TTS fallback is explicitly out of scope.
- Note: the separate microphone capture used for offline ASR is unaffected.


## Voice output scope decision — clone-only (2026-12-15)
- [x] User confirmed ordinary AI reading is unnecessary; focus exclusively on cloned-voice accuracy and reading.
- [x] No ordinary/system TTS fallback and no switching between ordinary and cloned voices.
- [ ] Audit all speech entry points: only generate/play when the matching cloned voice profile and native runtime are available.
- [ ] Missing profile/model/runtime must produce a clear unavailable/error state, never silently play a default voice.
- [ ] Validate voice similarity, Mandarin/Italian pronunciation, prosody, pauses, long-text consistency, interruption/recovery and chat auto-speak.
- [ ] ROG Phone 7 subjective listening acceptance for each configured language.
- Offline ASR microphone capture remains in scope; voice-clone samples remain document-picker import only.


## Clone-only playback implementation — 2026-12-15
- [x] User decision recorded: no ordinary AI/system TTS reading and no switching between ordinary and cloned voices.
- [x] MainActivity streaming/chat auto-speak fallback adapter no longer invokes system TTS; it reports clone-unavailable state.
- [x] Manual read-aloud fallback adapter no longer invokes system TTS; missing/corrupt language profile stops with a clear status.
- [x] Mixed-language manual playback stops on first failed clone segment instead of substituting a default voice.
- [ ] Compile latest MainActivity and run focused Kotlin/JUnit tests.
- [ ] Verify manual and chat auto-speak with both `zh` and `it` profiles on device.
- [ ] Verify missing profile, corrupt embedding, model-not-loaded, JNI generation failure, AudioTrack failure, cancellation and app backgrounding all stop without ordinary-voice playback.
- [ ] Subjective ROG Phone 7 listening review: similarity, pronunciation, prosody, pauses, long text and bilingual switching between the user's own cloned language profiles.
- Source commits: `b46363d4ee838283181ad86deb95a0184007bbbc`, `34547f68fb706b01bb2f496df7d5480392520dee`, `49ceda649eb2442c2edab2d76417e8bc03c07670`. No runtime/build/device pass is claimed.


## Clone-only source audit (2026-12-15)
- [x] Removed Android TextToSpeech runtime creation and lifecycle from `MainActivity`.
- [x] Removed direct system-TTS playback invocation and fallback path.
- [x] Clone-only readiness policy requires native runtime and all matching language profiles.
- [ ] Run Kotlin compilation and focused JVM unit tests.
- [ ] Run ARM64 native build and Android instrumentation/device playback tests.
- [ ] Listen to Chinese and Italian cloned speech on ROG Phone 7 and assess similarity, pronunciation, prosody, pauses and long-text consistency.


## Latest clone-only voice source checks — 2026-12-15
- [x] Android system `TextToSpeech` engine/listener/lifecycle removed from `MainActivity`.
- [x] Manual AI-message read-aloud and streaming chat auto-speech use only cloned ZONOS3 output.
- [x] Missing model/profile and generation/playback failures do not substitute a default voice.
- [x] Voice settings text explains clone-only output and import-only sample acquisition.
- [x] Imported-audio quality errors guide selection of a better existing file rather than an in-app recorder.
- [x] JVM test source added for clone-only runtime/profile readiness.
- [ ] Execute focused JVM tests and Kotlin compilation.
- [ ] Verify native ARM64 build and real-device cloned playback.
- [ ] Subjectively assess Mandarin and Italian voice similarity, pronunciation, prosody, pauses and long-text consistency on ROG Phone 7.


## Chat read-aloud copy — 2026-12-15
- [x] Continuous voice-chat accessibility copy describes the action without exposing the cloned-voice implementation detail.
- [x] Clone-only speech routing is unchanged; no ordinary/system TTS fallback or voice switch was introduced.
- [ ] Review the control with TalkBack and verify the concise label on-device.
- [ ] Run Kotlin compilation and the focused affected tests at the next authorized validation checkpoint.
- Source commit: `4123aca4ca81366f12af8d2ae763a9e1a8f53ed3`. This copy refinement is source-only and is not runtime/device acceptance.


## Cloned voice fidelity priority — 2026-12-15
- [x] User reaffirmed actual cloned-speaker similarity and audible speech quality/accuracy as the remaining voice priority.
- [x] Everyday chat/read-aloud UI must remain concise and avoid clone-technology labels; diagnostics stay in Voice Center/settings.
- [ ] Review the complete real audio path: imported source quality, PCM preparation/resampling, MECT-B2 extraction, ZONOS3 synthesis defaults and AudioTrack playback.
- [ ] Compare reference and generated Chinese/Italian speech on ROG Phone 7 using fixed short and long scripts; assess timbre/identity similarity, pronunciation, prosody, pauses, intelligibility, long-text consistency and language-profile separation.
- [ ] Keep subjective listening, PCM validity and AudioTrack completion as separate evidence. Do not invent a numeric similarity score without a validated metric/protocol.
- [ ] Apply only source-reviewed, evidence-backed audio-quality changes and rerun affected tests; no new APK/device pass is implied by this note.
- This priority clarification does not authorize in-app recording, ordinary/system TTS, voice switching or source-audio/embedding uploads.
- Plan update commit: `a5767ee7c0f2578e745b42e924eb972750ab83da`.


## Speaker-reference resampler — source change, validation pending (2026-12-15)
- [x] TEN VAD input uses the streaming windowed-sinc low-pass resampler to produce 16 kHz audio.
- [x] MECT-B2 reference WAV preserves 16 kHz input or uses 44.1 kHz input so the pinned model can apply its embedded canonical resampler.
- [x] JNI validates both supported rates and forwards the actual WAV sample rate to upstream `spk_embed`.
- [x] Focused JVM test source added: passband tone, near-Nyquist anti-alias suppression, identity-rate exactness and one-sample boundary.
- [x] Pinned upstream ZONOS3 sampling defaults reviewed; no generation parameters changed without listening evidence.
- [ ] Execute `VoiceAudioPreprocessorTest` (including rate policy) and compile the Android/Kotlin source at the exact candidate head; build the native JNI library.
- [ ] Confirm import/preparation runtime and processing time on the target device.
- [ ] Compare original and generated Chinese/Italian voice samples on ROG Phone 7; PCM and playback completion do not substitute for listening.
- Source commits: resampler `0eb34e5c0ab76a29c7457241a28f48c3eeea57a8`; test additions/refinement `976019f9461bd97ef24c3d6e0fe2d415ab18c489`, `47246f6933a1f7dc8c4fa13f3f5a8636505c5000`.
- No test execution, build, APK or device acceptance is claimed.


## MECT-B2 upstream resampling parity — source change, validation pending (2026-12-15)
- [x] Pinned upstream `spk_embed` contract reviewed: 16 kHz direct input or 44.1 kHz input with the model-resident torchaudio-derived resampling kernel.
- [x] Prepared reference WAV now uses 16 kHz only when the decoded source is already 16 kHz; otherwise it is prepared at 44.1 kHz. TEN VAD remains 16 kHz.
- [x] JNI parser accepts only mono PCM16 16/44.1 kHz WAV, checks the correct 25-ms minimum and 60-second cap, and passes the file's actual sample rate to `spk_embed`.
- [x] Voice Center status reports the prepared WAV rate; tests cover rate selection and invalid rates.
- [ ] Run JVM tests, Kotlin compilation and native ARM64 compilation; no exact-head build/CI run is available yet.
- [ ] Measure reference preparation on the ROG Phone 7 and complete Chinese/Italian reference-vs-clone listening.
- Source commits: `4433a86311f55d5e68abd74832c83893dd485ef8`, `05d9d43fcd0414cf899bc5e39d7b11925fe2d546`, `793094165f2751c3a3827a6441060381894bb0e7`, `002a7c1c920df665f5c549bcc19eb4c07b672c25`, `92622f0a1677429c0a17b3e4c9e6dfe4a96f6a5a`, `48de4da8f24891f474a015e12bcbaac7535d418d`, `7cef18c1e6a03d60f9850cf238b5c374d5265c3d`.
- No test execution, build, APK or device acceptance is claimed.


## Speaker CFG quality candidate — 2026-12-15
- Native ZONOS3 generation previously passed `cfg_scale=1.0`, which explicitly disables the speaker-CFG twin. The pinned upstream API supports speaker CFG for both reference-code and 192-D embedding speaker prompts; its own embedding-mode harness compares plain generation with `speaker_cfg_scale=1.5` using a fixed seed.
- The Android native bridge now uses `kSpeakerCfgScale=1.5f` for cloned output as a quality candidate. This activates the unconditioned twin and should be treated as an A/B candidate, not a proven similarity improvement; it adds inference work and may increase generation latency / memory pressure on the phone.
- The existing 12-second frame budget, language-specific embeddings, no-system-TTS-fallback behavior and chat UI remain unchanged. No numeric similarity score or subjective quality pass is claimed.
- Required validation: native ARM64 compile; compare 1.0 vs 1.5 on identical Chinese and Italian short/long scripts with the same seed on ROG Phone 7; record timbre similarity, pronunciation, prosody, pauses, intelligibility, latency and peak memory. If CFG causes instability or no audible identity benefit, revert to 1.0.
- Upstream basis: pinned ZONOS3 `zonos3_generate` builds a speaker-CFG twin when scale differs from 1.0; upstream web harness compares embedding mode at 1.0 and 1.5. App candidate source commit: `15333d4a9f4b61d3b8f05b27978df43610004668`.


### Chat speech controls — 2026-12-15
- The assistant-message speaker button is icon-only and its accessibility label is now `朗读 AI 回复`; chat playback progress, success and failure messages use ordinary wording such as `正在生成语音…` / `朗读完成` / `语音暂不可用`, without exposing clone-engine terminology.
- Voice Center remains the place for speaker-profile import, model setup and technical diagnostics. No ordinary/system TTS fallback was added; clone-only routing remains enforced internally.
- Source commits: chat action/status copy `431a95b8e5bf3c8f3894225368415fe07215e43a`, remaining error copy `90fae77058b53797dec4b2d400ec314ef0006e72`.

- [x] Chat playback button accessibility text is `朗读 AI 回复`; chat playback status/errors do not expose clone-engine terminology.
- [ ] Verify the icon-only control and TalkBack announcement on the target device; confirm no technical voice-engine labels appear in chat while Voice Center retains diagnostics.

## Bilingual speech segmentation and CFG acceptance — 2026-12-15
- [x] Confirmed all native synthesis callers use the shared JNI `zonos3_generate` path and the current speaker-CFG candidate is 1.5.
- [x] Confirmed manual and streaming paths apply language-aware segmentation before cloned-profile synthesis.
- [x] Added Italian abbreviation and long-text segmentation regression test source (`e8574d252955099bb0299f908107b84a38be1601`).
- [ ] Execute `SpeechSegmenterTest` and the other affected voice JVM tests.
- [ ] Verify actual speech duration and chunk transitions with long Chinese, Italian and mixed-language scripts; character limits alone do not prove the generated audio fits the native frame budget.
- [ ] Run same-seed CFG 1.0 vs 1.5 A/B on ROG Phone 7; compare similarity/listening rubric, latency and peak memory before retaining 1.5 as the release default.
- [ ] Build JNI for ARM64 and complete device playback/listening acceptance.
- Source-only audit and test additions; no test execution, build, APK or device acceptance is claimed.

## Matched-seed CFG A/B diagnostic — source implementation
- [x] Add a Voice Center-only comparison action for a selected usable Chinese or Italian profile.
- [x] Compare CFG 1.0 then 1.5 with identical profile, language, text and fixed seed `20261215`.
- [x] Serialize runtime config changes through the native inference mutex and use the exclusive app work lease during the pair.
- [x] Restore production defaults (CFG 1.5 / seed 0) on success, failure and cancellation.
- [x] Release each PCM buffer after its playback to avoid holding both A/B outputs in memory.
- [ ] Compile Kotlin and native JNI at the exact candidate head; run focused voice tests.
- [ ] Use the control on ROG Phone 7 for both Chinese and Italian profiles; compare subjective timbre, pronunciation, prosody, pauses, intelligibility, latency and thermal/memory behavior.
- [ ] Compare generated output with the original imported reference audio; decide whether CFG 1.5 should remain default or revert to 1.0.
- The diagnostic is a source implementation only. It does not create an objective similarity score and has not been built or run on device.

## Voice Center CFG A/B source implementation — 2026-12-15
- [x] Add an explicit Voice Center comparison action for a selected usable Chinese or Italian profile.
- [x] Generate CFG 1.0 then CFG 1.5 with identical profile, language, text and fixed seed `20261215`.
- [x] Serialize native configuration changes with the inference mutex and hold the app's exclusive work lease across the comparison.
- [x] Restore normal generation defaults (CFG 1.5 / seed 0) in all completion, error and cancellation paths.
- [x] Release and zero each PCM buffer before generating the next variant.
- [ ] Compile Kotlin and native JNI and run focused voice JVM tests at the approved integration/manual-dispatch checkpoint.
- [ ] Use the control on ROG Phone 7 for Chinese and Italian; listen for identity/timbre, pronunciation, prosody, pauses and intelligibility, and compare with the original imported sample.
- [ ] Measure both generation latency and peak memory/thermal behavior; retain CFG 1.5 only if audible quality justifies its extra cost.
- Source implementation only. Exact-head feature-branch push/PR workflow runs and commit statuses are empty; no APK or device acceptance is claimed.

- [x] Place the CFG A/B listening control beside the Chinese/Italian speaker profiles in the Voice Center; keep Test Center's PCM/AudioTrack playback check separate.
- UI placement commit: `965b0412d4c4e4e27cae576d72ca845277e2f78c`.


## CFG A/B configuration recovery — source checkpoint
- [ ] Verify on ARM64 that explicit native runtime unload/reload resets CFG to 1.5 and seed to 0, including after cancelling or interrupting the Voice Center A/B diagnostic.
- [ ] Verify a failed native model load also leaves the diagnostic config at CFG 1.5 / seed 0 before a subsequent successful load.
- Source guard added in `c111375607ebdaa9e90bc84ca1bd797043c337b6`; native build and device validation remain open.


## Chat message action touch targets — 2026-12-15
- [x] Raise assistant-message copy and read-aloud icon controls from 40dp to the frozen 44dp minimum; preserve icon-only UI and existing callbacks.
- [x] Add an instrumentation assertion for both visible assistant-message actions' measured width and height.
- [ ] Compile the exact-head instrumentation source and execute the new test on an emulator.
- [ ] Complete chat screenshots in Light/Dark/Follow system with keyboard open/closed; verify TalkBack, streaming/loading/error/cancel states and task continuity.
- Source commits: `92e9eafa57bf7e6fc59e5eb542011b5c7b95f93f` (44dp UI) and `fcbb28dae0d3f4f4295e91a401f2141decdef69e` (instrumentation test source). CI execution and emulator acceptance are pending.


## Chat read-aloud status copy refinement — 2026-12-15
- [x] Use implementation-neutral progress/completion text in the single-language chat read-aloud path (`正在生成语音…`, `朗读完成。`).
- [x] Preserve the icon-only `朗读 AI 回复` action, Voice Center diagnostics, clone-only routing and fail-closed error behavior.
- [ ] Verify the current exact-head focused CI, including JVM regressions and Android instrumentation source compilation.
- [ ] Execute the chat touch-target test on emulator and complete Light/Dark/Follow system screenshots, keyboard/IME and TalkBack review.
- Source commit: `c61b06cb46fcdf25ff66da1a285bf73126dcca09`; source-level change only until CI/runtime evidence is available.


## Retired provider cleanup checkpoint — 2026-12-15
- Latest source checkpoint before this note: `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`.
- Cloudflare Android removal fixes passed focused CI run `49518940435` at source SHA `150971375e7928251b5a2ab619edf0e3771b9f7f`: bounded JVM regressions and instrumentation Kotlin-source compilation succeeded. This is not an APK, native ARM64 or device pass.
- The PR #139 tree at `1509713` contains no retired-provider-named paths. The current source diff removes the retired clients, stores, proxy and workflow. One negative prompt-regression assertion retains a vendor string solely to verify that it is absent from generated tutor instructions; it is not runtime wiring. Historical implementation notes are not active provider wiring.
- Removed obsolete provider-name exclusions from `docs/FREE_CLOUD_AI_ARCHITECTURE.md`; its active topology now states only Gemini, Groq and local Qwen3. Documentation commit: `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`.
- Cloudflare upgrade cleanup intentionally retains the old preference namespace/key and dedicated Keystore alias solely to remove retired local state and migrate the prior `fallback_to_local` preference. It does not remove Gemini/Groq keys or learning/chat data. The remote Cloudflare Worker is not inspected or disabled by this Android-source change.
- Latest PR head is `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`; no workflow run is configured for this docs-only commit. PR #139 remains Open / Draft, base unchanged.
- Remaining gates: full current-head Kotlin/Android build, native ARM64 build, runtime/instrumentation execution, APK inspection and ROG Phone 7 acceptance. Do not treat the focused CI pass as full release validation.


## Chat multi-message action CI and composer source audit — 2026-12-15
- [x] Focused CI run `49521346609` succeeded at exact source HEAD `557a619b0fd4b413b4127d12887343baadb15128`: bounded JVM regressions passed and instrumentation Kotlin sources compiled.
- [x] Multi-message test source covers two assistant messages and one user message; checks all assistant copy/read-aloud controls are >=44dp, clickable and focusable; checks user messages have no assistant-only action row.
- [x] Source-review chat IME/insets path: edge-to-edge root applies system-bar/IME insets, and the chat scroll view re-anchors after height changes while the input has focus.
- [x] Source-review composer controls: attachment/dictation/send have 44dp layout bounds; visible Stop Button is styled with >=44dp minimum height.
- [ ] Execute the instrumentation test on an emulator; CI only compiles instrumentation sources and does not run the test.
- [ ] Review Light/Dark/Follow system screenshots with keyboard open/closed; verify TalkBack and streaming/loading/error/cancel states.
- [ ] Complete ROG Phone 7 acceptance and remaining Android/native build, APK and release gates.
- No screenshot, emulator, TalkBack, APK or physical-device pass is claimed by this source audit.


## Composer touch-target CI and handbook retrospective — 2026-12-15
- [x] Focused CI run `49522168383` succeeded at exact PR HEAD `e8d5ae561cfe05e637544bc7e1533784591f14b8`.
- [x] Job log confirms `:app:compileDebugKotlin`, bounded `:app:testDebugUnitTest`, and `:app:compileDebugAndroidTestKotlin`; final Gradle status: `BUILD SUCCESSFUL`.
- [x] New composer test source checks attachment, dictation and voice-chat controls for >=44dp dimensions, clickable and focusable.
- [ ] Execute composer and message-action instrumentation tests on emulator; the focused CI workflow compiles instrumentation sources but does not run them.
- [ ] Complete chat visual/TalkBack/IME review and remaining full Android/native/APK/ROG Phone 7 gates.
- Handbook retrospective decision: do not claim active parallel implementation based on proposed tracks or historical branch inventory. PR #139 remains the verified integration line; isolate workstreams only after file ownership and integration boundaries are explicit. See `DEVELOPMENT_RULES.md` section 18 and `PROJECT_HANDOFF.md` dated retrospective.


## Focused emulator test filter repair — 2026-12-15
- [x] Removed stale references to retired DeepSeek instrumentation test and outdated Tools Settings test method from the focused emulator filter.
- [x] Added the chat message action and composer touch-target tests to the focused emulator filter.
- [x] Added CI shell syntax validation (`bash -n`) for `.github/scripts/run-android-instrumentation.sh`.
- [ ] Await focused CI run `49523825733` for Gradle/JVM/instrumentation-source validation.
- [ ] Execute the updated filter on an Android emulator; current focused source-validation workflow does not run instrumentation.


## Focused validation evidence — 2026-12-15
- [x] Run `49523975060` passed on source HEAD `99c0d8f`.
- [x] `bash -n` instrumentation script syntax check passed.
- [x] Bounded JVM unit tests passed.
- [x] `:app:compileDebugAndroidTestKotlin` passed.
- [ ] Emulator instrumentation tests have not run; current workflow only validates source and shell syntax.
- [ ] APK/native ARM64 build and device acceptance remain open.
- [ ] Track CI maintenance warnings: deprecated Gradle action, setup-java v4, Node 20 runtime, Gradle 8.9 and Android API deprecations, cache restore 400.


## Standard and native APK verification — 2026-12-15

- [x] Standard Debug APK Run `49529997428` passed: package/version/SDK metadata, ZIP integrity, APK v2 signature, AndroidX instrumentation-runner packaging and SHA-256.
- [x] Standard APK SHA-256: `497198ee7f02b3e4d2f8f00060b9635718f0bcbc92762a227ec922bffbb7007a`; artifact `16872947729`.
- [x] Native ARM64 Run `49529997440` passed: ZONOS3 Rust preparation, native-enabled APK packaging, AArch64 ELF, required JNI exports, packaged dependency scan (no `libomp.so`), metadata, ZIP integrity, APK v2 signature and SHA-256.
- [x] Native APK SHA-256: `455414abf5eed11af6ee82d27de08fb6ea3455cf07cd6b7337b2084d17369df9`; artifact `16873263218`.
- [x] Both APK artifacts were built from app-source checkpoint `63bc5889cacf9683e08df66b47c864d4732cf061`; later `77ef0fb` changes workflow gating only.
- [ ] Execute the focused instrumentation filter on Android Emulator. Explicit `[run-emulator]` gate added; build Run `49531487764` and focused source validation Run `49531501276` were in progress at the time of this update.
- [ ] ROG Phone 7 installation/runtime acceptance, voice profile import/extract/save/reload, Chinese/Italian cloned playback, performance/thermal benchmark and subjective CFG A/B remain open.
- These are Debug APK build gates, not final Release APK or physical-device acceptance.


## Current integrated validation evidence — 2026-12-15

- [x] Standard Debug APK and bounded JVM tests passed on integration checkpoint `e0a2b0fc8631d827d58f8d888782128b728b71d4` (Run `49555423184`); package `com.personalassistant.ai`, version `0.10.0 (11)`, minSdk 26, targetSdk 35, ZIP integrity, APK v2 signature and instrumentation-runner packaging verified. Standard APK SHA-256: `ec9e85aec3193cf9bbe876f746a5b100d9c300256c601bc8336a7c51176866dd`.
- [x] Native ARM64 APK passed on the same exact integration checkpoint `e0a2b0fc8631d827d58f8d888782128b728b71d4` (Run `49555423304`): pinned ZONOS3 native preparation, AArch64 ELF, required JNI exports, no `libomp.so` dependency, APK metadata, ZIP integrity and v2 signature. Native APK SHA-256: `4fc15dbdae61f65716a15a067f92b966c62e09d8d7969787fcfcb569ae90295b`.
- [x] Focused Android emulator gate passed 5/5 in Run `49552574819` at source checkpoint `3a34d6a015abe61296b1af090de94aed232fc415`. It covered Tools/Gemini/Groq navigation, chat composer and message action touch targets, vocabulary rescheduling persistence and lesson-stage persistence/prerequisites. The Test Center cancellation fix from PR #143 was merged later and passed its focused JVM regression; it was not one of the five emulator tests.
- [x] Full emulator success diagnostics inspected. No app crash/ANR was found; system services and emulator UI were heavily loaded. Settings Activity displayed in ~6.5s and the lifecycle-aware test passed. The diagnostics collector was corrected to use supported Activity/process dumps and package-targeted meminfo; shell syntax validation is running on the latest workflow checkpoint.
- [ ] Install the native-enabled APK on ROG Phone 7 and complete voice import/extraction, bilingual cloned playback, interruption/recovery, subjective listening and performance/thermal acceptance.
- [ ] Complete remaining Light/Dark/Follow system screenshots, TalkBack and real-device interaction review.
- This is Debug CI/emulator evidence, not a signed release APK or physical-device acceptance.


## Latest integrated validation checkpoint — 2026-12-15 (post specialist merges)

- [x] PR #141 Voice cleanup boundary tests, PR #142 Gemini/Groq routing regressions, PR #143 Test Center cancellation ownership fix, and PR #145 OCR active-request ownership regressions are integrated into the 1.1.2 branch. Each received a successful post-sync focused validation; PR #145's successful retry explicitly ran `TutorOcrRequestPolicyTest`. Its earlier failed attempt was a Maven Central HTTP 429 dependency-download failure, not a test assertion or source failure.
- [x] Focused emulator gate Run `49552574819` passed all 5/5 selected instrumentation tests at source SHA `3a34d6a015abe61296b1af090de94aed232fc415`. The lifecycle-aware Gemini/Groq settings navigation test passed; the four other tests covered chat touch targets and learning-data persistence. This run predates PR #143's Test Center source fix, which is covered by its focused JVM regression.
- [x] Standard Debug APK Run `49556211755` passed on source checkpoint `fbb252bd665f859c173f3b00c134f513a7ab89c8`; metadata, ZIP integrity, APK v2 signature and instrumentation-runner packaging passed. APK SHA-256: `e5d98d8578e68c83268a1c4f257dcf2ab2fd3b47910c593c1985d2152d58c709`; artifact `16888061285`.
- [x] Native ARM64 Debug APK Run `49556211584` passed on the same source checkpoint. The pinned ZONOS3 native preparation and APK packaging passed; `libpersonal_ai_voice.so` is AArch64, required JNI exports are present, no `libomp.so` dependency is present, and metadata/ZIP/v2-signature checks passed. APK SHA-256: `06ac12d7127acf4a74264ac7bac06fd90f87875d24d0d5d2d7d5c21147b4c4a9`; artifact `16886197958`.
- [x] Downloaded both APK artifacts and independently verified their embedded SHA-256 files against the actual APK bytes and ZIP integrity. Native APK is available as the ARM64-enabled Debug build; it is not a Release-signed package.
- [x] Latest focused source validation Run `49557916066` passed at branch HEAD `623793a7eecae30a5eef4ffd1896986769b4783d`, including shell syntax validation, bounded JVM regressions and Android instrumentation-source compilation.
- [x] Compared the APK build checkpoint `fbb252b` with current branch HEAD `623793a`: the only later changes are `PROJECT_HANDOFF.md` and this audit checklist; no application source changed after the verified APKs.
- [ ] Install the native-enabled Debug APK on ROG Phone 7; verify Chinese and Italian profile import/preparation/extraction/save/reload independently, cloned playback, interruption/recovery, and no leaked temporary plaintext or stuck exclusive lease.
- [ ] Complete matched-seed CFG 1.0 vs 1.5 A/B listening on ROG Phone 7 for both languages; compare identity/timbre, pronunciation, prosody, intelligibility, latency, peak memory and thermal behavior. Keep the candidate setting only if listening evidence justifies it.
- [ ] Complete visual review in Light/Dark/Follow system, keyboard/IME states, TalkBack and real-device navigation/task continuity.
- [ ] Keep PR #139 Open/Draft until the physical-device and remaining UI/accessibility acceptance gates are complete. CI, focused JVM/source validation, APK inspection and emulator results are separate evidence and do not imply physical-device acceptance.


## Functional closeout batch — evidence correctness and bilingual voice validation — 2026-12-15

- [x] Module-level latest-result lookup now requires exact case ID, current case revision and module identity; stale historical evidence remains in history but cannot satisfy a newer case. Focused policy tests added for stale revision and wrong-module evidence.
- [x] Silent native TTS PCM validation now selects all configured usable languages using the same completeness gate as playback. It no longer validates only the first available profile. Existing policy tests verify deterministic Chinese/Italian coverage and rejection of an incomplete configured language.
- [x] Speaker profile read-back now discovers all existing/imported/interrupted language profile candidates before validation. Invalid or corrupted profiles are counted as failures rather than silently omitted. Exclusive work lease is released in a worker-level finally path, including unexpected exceptions.
- [x] MECT-B2 auto-extraction continuation remains pending after model download verification and is cleared only after encrypted embedding save/read-back succeeds and the follow-up PCM-validation state is committed.
- [x] Android build/unit-test workflow Run `49572406666` passed on SHA `3c09d45ed1ff2fb67f93ffbf633e6ae298d06d04` (includes the first three fixes; this exact run predates the pending-continuation fix).
- [ ] Android build/unit-test workflow Run `49573167125` for SHA `36541998a977df9f37e76d74148d98f747dd2790` completes successfully; inspect full job logs and all test results before marking the continuation fix validated.
- [ ] Continue WP-C–WP-F functional closeout; keep cloud provider tests consent-gated and physical-device/manual checks explicitly open.
- [ ] Complete remaining WP-A/WP-B visual/navigation work after the software functional closeout, then run one final standard + ARM64 native candidate build on the same exact source SHA.
- [ ] Consolidate the ROG Phone 7 microphone/ASR, cloned playback/listening, bilingual profile import/extract/save/reload, interruption/recovery, CFG A/B, latency/memory/thermal, UI theme and TalkBack checks for the user's single final manual acceptance pass.


## Functional closeout — recovery lock, speaker continuation and evidence provenance — 2026-12-15

- [x] Unified storage-operation lock now covers active backup/restore, interrupted recovery and failed rollback across memory, voice, cloud/local probes and Test Center actions.
- [x] Speaker profile continuation survives process death through import, preparation, encoder verification and extraction. A committed encrypted 192D profile is read back and finalized instead of being extracted again if the process died before the continuation marker cleared.
- [x] TTS usability/read-back candidate discovery includes invalid, interrupted and deletion-pending profiles; invalid candidates cannot be hidden by a valid profile in the other language.
- [x] Test result defaults record the exact build/source SHA through BuildConfig; a focused unit test verifies provenance defaults and ledger round-trip coverage remains.
- [x] Focused PR validation Run `49582053349` passed on branch HEAD `0d9c19a488e9182485bd84a0048f7758bb7557bb`: bounded JVM regressions, Android instrumentation-source compilation and shell syntax.
- [ ] Push app build Run `49582028617` completes for app-source checkpoint `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2`; inspect unit tests, Kotlin/Android compile, APK metadata, archive/signature and SHA-256 before marking built.
- [ ] Continue remaining WP-C–WP-F software functional closeout; hardware-only voice, microphone, audible playback, latency, memory and thermal checks remain for one final user-led ROG Phone 7 pass.


## Provenance-enabled build checkpoint

- [x] Intermediate app-source build Run `49581918131` passed at `7cf9093e7c895ac931cfe2f452ea5dd085275f25`, including JVM tests, standard APK build, Android instrumentation-source compile and APK integrity/signature verification. This APK predates the source/build SHA metadata fields and is not the current candidate.
- [x] Focused regression Run `49582053349` passed at branch HEAD `0d9c19a488e9182485bd84a0048f7758bb7557bb`.
- [ ] Provenance-enabled app-source build Run `49582028617` completes at `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2`; verify the final artifact and BuildConfig SHA fields before marking current build complete.


## Superseding voice and navigation evidence checkpoint — 2026-12-15

- [x] Corrected the Tool Center mapping from the retired cloud section key to “个人云端模型” in commit 3795876bcb39f33ee4d86430101df09704d32029; the original settings-navigation assertion remains intact.
- [x] Focused emulator Run 49552574819 passed all 5/5 selected tests at 3a34d6a015abe61296b1af090de94aed232fc415. Later ancestry review found no changes to the Tool Center/navigation implementation or its instrumentation test; reuse is limited to this unchanged path and these five cases.
- [x] Focused source validation Run 49583120063 passed at b233cc16a88a15f55b2c39299367c4ff8bfeb351, including VoiceAudioPreprocessorTest and SpeechSegmenterTest, bounded JVM regressions, Android instrumentation-source compilation and script syntax.
- [x] Reviewed the pinned ZONOS3 frame-generation semantics: hitting max_frames without eos_frame is a hard-cap stop, not proof of natural speech completion.
- [x] Added JNI rejection of frame-capped/no-EOS output in bcf9a50d564247adf97ee2c9c0f5d8020da72331; no partial PCM is decoded or played as a completed utterance.
- [ ] Compile and package the updated JNI source for ARM64; verify exported JNI symbols, AArch64 ELF, dependency scan, APK metadata, signature, archive integrity and SHA-256.
- [ ] On ROG Phone 7, exercise long Chinese, Italian and mixed-language text; confirm no clipped final words, correct chunk order, cancellation/recovery and natural playback.
- [ ] Complete matched-seed CFG 1.0/1.5 listening, compare with imported references, and measure latency, peak memory and thermal behavior.
- Evidence boundary: the standard Debug APK Run 49582028617 passed at 05a3d3a but predates the JNI guard and is not the final candidate. Native Run 49556211584 at fbb252b also predates the guard. Do not mark the new native change built until the ARM64 gate runs.


## Test Center reporting and CI policy checkpoint — 2026-12-15

- [x] Activation identity evidence now records a real check-start timestamp; model-load timing remains null when no measured duration/start event is exposed. No fabricated 0-ms load metric.
- [x] Main Test Center summary now displays skipped count and labels an all-skipped result separately from not-tested.
- [x] Corrected APK/native workflow push filters to integration-only workflow/CI files; ordinary feature-source pushes no longer launch builds.
- [x] Standard Debug APK Run 49609754561 passed at source 167c81307cdce243357edffd853b86126f7fd2f6. APK SHA-256 d05ba68a902c3397db2242794554a1cb245a6660d2256d51c5943fc64fbb3f2f; artifact 16912804379. This is intermediate standard APK evidence only.
- [ ] Focused source validation Run 49610700632 on current HEAD e7cb4959042e21ba7ea33b0923c6326def1d0404 must complete successfully before marking the latest Test Center UI copy change validated.
- [ ] ARM64 native build must include JNI truncation guard commit bcf9a50d564247adf97ee2c9c0f5d8020da72331.
- [ ] Final integration build, native APK integrity/ELF/dependency checks, emulator release scope and ROG Phone 7 acceptance remain open.

## Test Center concise in-app diagnostics — acceptance checklist (2026-12-16)

### Required 1.1.2 behavior
- [ ] Tool Center exposes a clearly named **性能与测试中心** entry in the installed candidate APK.
- [ ] Full-system and individual-module tests remain available from the single central Test Center.
- [ ] Latest run summary is visible in-app with timestamp and passed/failed/not-tested/skipped/needs-device/cancelled counts.
- [ ] Per-case history shows case ID/revision, module, outcome, duration, evidence type, model/backend and actionable failure or skip reason.
- [ ] A failure can be localized from the visible module + case + reason without exporting a file.
- [ ] No TXT/JSON export, document picker, report share action or separate report-generation workflow is required.
- [ ] Missing performance values are not fabricated; TTS stage-level timings remain explicitly outside current collection.

### Deferred post-1.1.2 TTS performance work
- [ ] Add per-stage TTS timing and memory/thermal instrumentation.
- [ ] Run fixed-text cold/warm benchmark repetitions on ROG Phone 7 with the same saved speaker profile.
- [ ] Isolate model load, profile-feature read/decrypt, preprocessing, native synthesis, decode and playback latency.
- [ ] Evaluate ARM64 inference optimization, quantization, supported acceleration, runtime/cache residency and true streaming.
- [ ] Compare candidate models on speed, similarity, Italian pronunciation/prosody, long-text continuity, memory and thermal stability.
- [ ] Preserve ZONOS3 and source voice assets until a candidate passes all acceptance gates.

Evidence boundary: the existing Test Center UI, per-case evidence ledger and shared history are the intended diagnostic path. Source changes still require focused CI, APK build and ROG Phone 7 visibility/functional acceptance before being marked complete.





## 2026-12-16 exact-head continuation note

- Test Center latest-run summary was added to the app UI and its bounded metadata is persisted locally; no export/share/report workflow is in scope. The focused validation for commit `755719e3fbfa89577132f920b89ca36fe2afebbd` passed (run `49877685193`).
- Speaker embedding replacement now uses immutable UUID-addressed encrypted files and commits the active file pointer only after decrypt/read-back validation. The restore rollback preference allowlist includes the new `embedding_file_id_<language>` pointer. Startup orphan cleanup is gated on successful restore recovery.
- Current candidate HEAD to re-check: `c4b5f7573f7b2a9314e151d679113e671101cf01`. Runs `49879691055` (older intermediate source) and `49879939783` (current checkpoint) were not yet confirmed successful at note time. Do not mark source validation complete until the exact current HEAD run finishes.
- Still required: targeted transaction/recovery tests, full exact-head standard + ARM64 APK builds, executed emulator instrumentation, and ROG Phone 7 acceptance. The old checklist entries are intentionally not bulk-checked; deferred model/performance experiments remain for the post-integration branch.


## 2026-12-17 source checkpoint — speaker pointer rollback and unified history

- [x] Latest speaker pointer rollback implementation is present in the validated source ancestry; focused JVM regression and instrumentation-source compilation passed on descendant checkpoint `aec12caf1e15b3a13b2a31bd49d87bd62dadb264` (Run `49947189110`). The earlier `de0cd641` run failed before tests because the Sherpa-ONNX AAR endpoint returned HTTP 504; do not classify that infrastructure failure as a source-test failure.
- [x] User-facing Test Center history now has one entry point combining latest-run summary, case evidence and operational diagnostics (source commit `da4b017adb472d72d381fa6525f99e280611cc33`).
- [x] Exact-head focused validation Run `50015859246` passed on `da4b017`: bounded JVM regressions and Android instrumentation-source compilation.
- [ ] Execute the Android instrumentation suite on an emulator; compilation alone is not execution.
- [ ] Build standard Debug and ARM64 native APKs from the final integrated source SHA; older APK artifacts do not validate this candidate.
- [ ] Verify the unified history entry and concise failure-localization details in the installed app, then complete one consolidated ROG Phone 7 acceptance pass.
- Evidence boundary: no APK build, emulator execution or physical-device acceptance is claimed for `da4b017`. The user-visible history is source-implemented and CI-compiled only.

## Speaker sample quality-gate JVM seam — 2026-12-17
- [x] Existing voiced-duration, voiced-ratio, clipping and RMS acceptance thresholds are centralized in a pure Kotlin validator without changing the configured thresholds or user-facing failure messages.
- [x] Added focused JVM cases for exact accepted boundaries, insufficient voiced duration/ratio, clipping outside range, quiet/overdriven samples and non-finite metrics.
- [x] `VoiceAudioPreprocessorTest` quality-gate cases passed in focused Run `50020563902` on exact source HEAD `9dc29d4fd4e2e041dc1adca47ec5c001f6a39527`; bounded JVM regressions, instrumentation-source compilation and script syntax passed.
- [ ] MediaCodec decoder integration, real imported-file quality, temp-file cleanup under decoder failure and ROG Phone 7 extraction/listening remain unverified; this JVM validator does not cover them.


## 2026-12-17 exact-HEAD validation and voice pipeline source audit

- [x] Focused source validation Run [50020563902](https://github.com/bolo40130/ai/actions/runs/50020563902) passed on exact PR HEAD `9dc29d4fd4e2e041dc1adca47ec5c001f6a39527`: bounded JVM regressions (including the speaker sample quality-gate tests), Android instrumentation Kotlin-source compilation and instrumentation shell-script syntax.
- [x] Source-reviewed the current import → MediaCodec decode → preprocessing → encrypted prepared WAV → MECT-B2 extraction → encrypted 192D embedding read-back/pointer commit path. Decoder/extractor release, raw/decrypted plaintext cleanup, buffer clearing, exclusive lease release, AES-GCM authentication and atomic encrypted-file publication are present in the inspected call paths.
- [ ] Execute representative Android MediaCodec import/decode cases, including decoder error/timeout and partial-output cleanup; the focused source workflow does not execute this path.
- [ ] Verify actual imported-file quality and MECT-B2 extraction/read-back on Android, including memory/resource behavior.
- [ ] Complete ROG Phone 7 bilingual profile import/extraction, clone playback/listening, interruption/recovery and lifecycle acceptance.
- Evidence boundary: this source audit found no concrete production defect and made no source changes. The successful focused run is not an emulator, APK, ARM64 native build or physical-device pass.


## Chat screen-family source review — 2026-12-17

- [x] Source-reviewed the current MainActivity chat screen construction, composer, message actions, draft persistence, streaming updates, navigation and foreground/background handling against the approved chat art direction.
- [x] Confirmed edge-to-edge system-bar/IME insets, focused-input scroll re-anchoring after viewport height changes, multiline 1–4-line composer, Send IME action, accessible labels for attachment/dictation/send, 44dp assistant-message actions, bounded live message views and encrypted history retention, plus serialized pending-draft persistence/restoration.
- [ ] Capture and review chat screenshots in Light, Dark and Follow System with keyboard closed/open; verify real IME resize and scroll continuity on device.
- [ ] Verify TalkBack announcements/focus order, large-font scaling, and waiting/streaming/provider-switch/error/cancel states on an emulator/device.
- Evidence boundary: no concrete source defect was established and no production code was changed. Historical emulator Run 49552574819 tested SHA 3a34d6a, not current PR HEAD; Run 50020563902 only compiled instrumentation sources and did not execute chat UI tests.


## Learning home / curriculum entry source review — 2026-12-17

- [x] Source-reviewed the learning landing hierarchy and confirmed its task rows route to existing frozen learning workspaces; no duplicate Tool Center card-grid pattern was imposed.
- [x] Source-reviewed curriculum stage state labels and prerequisite enforcement; locked stages are disabled in the UI and prerequisites are rechecked before entering a stage.
- [x] Existing instrumentation source covers navigation to the real curriculum map and opening the first unlocked lesson workspace.
- [ ] Capture/review current integrated-candidate screenshots for learning home, curriculum and lesson workspace in Light, Dark and Follow System; verify large fonts, TalkBack, scrolling, dialogs and persisted progress states.
- Evidence boundary: source review found no concrete defect and made no production changes. Existing navigation test definitions and historical emulator evidence do not replace current integrated-candidate visual/device acceptance.


## Vocabulary review queue selection fix — 2026-12-17

- [x] Corrected the visible-row/quiz-selection mismatch: both rendering and row click now use the same `orderedCards` sequence.
- [x] Extracted deterministic due-first → dueAt → descending-lapse ordering into `VocabularyReview.orderQueue` without changing the schedule algorithm or persisted data.
- [x] Added JVM regression `reviewQueueOrdersDueWordsBeforeFutureWordsAndKeepsLapsePriority` for mixed due/future queue entries and lapse tie-breaking.
- [x] Focused Run `50022458303` completed successfully for source checkpoint `e56575e12585504df129669c9962d761349e81b4`: bounded JVM regressions, Android instrumentation Kotlin source compile, and instrumentation shell-script syntax validation.
- [ ] Validate actual row-to-word selection and review persistence in an emulator/current integrated candidate. This fix has not had emulator or physical-device execution.
- Evidence boundary: implementation and test source are committed; the regression test has not yet been executed. Prior Run `50020563902` predates the changed files and is not evidence for this fix.

- Final status: Run `50022458303` completed successfully for source checkpoint `e56575e12585504df129669c9962d761349e81b4`; the queue-ordering JVM regression, instrumentation-source compilation and script syntax all passed. It did not execute emulator instrumentation.


## Vocabulary / review / mistakes / quiz screen-family source review — 2026-12-17

- [x] Source-reviewed notebook, search, CEFR/category navigation, due queue, mistake queue, personal vocabulary, recall, typed-answer quiz, contextual-meaning quiz and LocalMemoryStore persistence/scheduling paths.
- [x] Confirmed visible queue row and selected quiz item share the same ordered list after the queue selection fix.
- [x] Confirmed answer submission is gated on successful persistence; failure leaves a retry path and blocks progression. Contextual-meaning quiz uses equivalent save/retry gating.
- [x] Confirmed synchronized store update persists schedule, mistake flag and recovery streak; search has normalized bilingual matching, bounded results and explicit empty state; personal vocabulary validates required fields and deduplicates bilingual identity.
- [ ] Current-candidate visual/runtime checks: keyboard/search, category navigation, due/mistake row selection, persistence after process recreation, save failure/retry, Light/Dark/Follow system, large fonts and TalkBack.
- Evidence: focused Run `50022458303` succeeded for source checkpoint `e56575e12585504df129669c9962d761349e81b4` (bounded JVM regressions, instrumentation-source compilation, script syntax). No emulator test, APK build, ARM64 native package or device acceptance is implied.


## Learning dashboard vocabulary mastery count correction — 2026-12-17

- [x] Define one vocabulary mastery policy: at least three successful scheduled repetitions and no currently active mistake.
- [x] Replace dashboard's lifetime `lapses == 0` condition with `VocabularyReview.isMastered`.
- [x] Add regression coverage for unpracticed, active-mistake and recovered-with-historical-lapses states.
- [x] Focused Run `50047407672` passed on exact PR HEAD `ccadba6ac9479bb66729e634fbd48ae913fe675d`, covering bounded JVM regressions (including this mastery regression), Android instrumentation Kotlin-source compilation and instrumentation-script syntax. This did not execute emulator instrumentation or build an APK/native library.
- [ ] Verify dashboard count on current integrated candidate and after process recreation; no emulator/device evidence exists.

## Daily study plan / course mistake / grammar history source review — 2026-12-17

- [x] Source-review daily plan generation, CEFR/course prompt derivation, explicit task completion persistence, target selection and streak calculation.
- [x] Source-review course quiz mistake identity validation, active/resolved filtering and resolution persistence.
- [x] Source-review grammar correction confirmation, bounded encrypted history, display and clear actions.
- [ ] Verify these screens and state transitions visually/runtime in Light/Dark/Follow system, larger font and TalkBack on the current integrated candidate.
- Evidence boundary: source review only; no new runtime/visual pass claimed.


## 2026-12-17 exact-head dashboard and Tool Center audit update

- [x] Learning dashboard mastery policy is centralized as at least three successful scheduled repetitions and no currently active mistake; recovered words with historical lifetime lapses now count as initially mastered.
- [x] Regression coverage includes unpracticed, active-mistake and recovered-with-historical-lapses cases. Focused Run `50047407672` passed on exact PR #139 HEAD `ccadba6ac9479bb66729e634fbd48ae913fe675d`.
- [x] Source-reviewed Tool Center's six-category Scheme B structure, feature/category/home back paths, category tile sizing and OCR reuse of the existing tutor/chat image-recognition path. No new OCR engine or concrete source defect was found.
- [ ] Execute the dashboard and Tool Center interactions on a current emulator/integrated candidate; verify process recreation, back stack, Light/Dark/Follow system, font scaling and TalkBack.
- Evidence boundary: Run `50047407672` covered bounded JVM tests, Android instrumentation Kotlin-source compilation and script syntax only. No emulator instrumentation, APK build, ARM64 native packaging or ROG Phone 7 acceptance is claimed.


## 2026-12-17 unified Test Center source audit

- [x] Source-reviewed the versioned Test Center case registry, full-system/module/activation selection, revision-compatible evidence reuse, serial orchestrator, cancellation/late-callback handling, cloud-consent gate, physical-device gate, outcome normalization and summary semantics.
- [x] Source-reviewed the bounded metadata-only result ledger, schema validation, corrupt/unknown-schema handling and newest-entry retention.
- [x] Exact source checkpoint `ccadba6ac9479bb66729e634fbd48ae913fe675d`, focused Run `50047407672`, explicitly ran `TestCenterPlanTest` and `TestCenterOrchestratorTest`; Gradle logs confirm main Kotlin compile, bounded JVM unit tests, Android instrumentation Kotlin-source compile and `BUILD SUCCESSFUL`.
- [ ] Execute Android instrumentation on an emulator/current integrated candidate; verify Test Center UI visibility, real runner mapping, progress/cancel/history behavior, process recreation and actionable failure localization.
- Evidence boundary: source review found no concrete production defect. The successful focused run did not execute emulator instrumentation, produce an APK, package ARM64 native voice or complete ROG Phone 7 acceptance.


## 2026-12-17 Test Center stale-evidence provenance correction

- [x] Require exact current source SHA and build SHA in addition to case ID, revision and module before reusing a prior Test Center result.
- [x] Fail closed when current build identity is missing/unknown; retain historical ledger records without treating them as current-compatible evidence.
- [x] Add regression coverage for old source SHA, old build SHA, missing provenance and unknown current build identity.
- [x] Source fix commit: `b933e15e9a8c9bae5e5362b06267de575841adeb`; regression tests: `0455ebe5b193b907c14ddacbb0d2a07430248bec`.
- [x] Focused Run `50139936623` succeeded for the source change; focused Run `50139971711` succeeded for the test change. The latter log confirms main Kotlin compilation, bounded JVM unit tests including `TestCenterPlanTest`, Android instrumentation Kotlin-source compilation and `BUILD SUCCESSFUL`.
- [ ] Execute Android instrumentation on an emulator/current integrated candidate and verify Test Center result reuse/history behavior after process recreation.
- [ ] Verify the integrated Test Center UI, runner mapping, progress/cancel/history behavior and actionable failure localization on the current candidate.
- Evidence boundary: these focused runs did not execute instrumentation, build an APK, package ARM64 native voice or complete ROG Phone 7 acceptance. No final APK or device pass is claimed.


## 2026-12-17 Test Center screen / runner wiring source review

- [x] Source-reviewed the Test Center screen, module detail actions, full-suite progress/cancel wiring, provenance-aware latest-result lookup, shared history rendering and device snapshot refresh lifecycle.
- [x] Confirmed full-suite and per-module runs use the shared serial orchestrator; cloud AI remains separately consent-gated, while ASR microphone and TTS playback checks require explicit user actions.
- [x] Confirmed the visible history is a single chronological view combining the bounded case ledger and legacy operational diagnostics; the old standalone history helper has no current call sites.
- [x] Superseded: the separate legacy `开始模型共存检查` launch/cancel controls were removed from the device diagnostics UI. Full-system and per-module manual runs now remain within the unified Test Center/shared history. The old runner implementation is dormant without a UI call site; its performance/stress use is deferred to WP-E/device evidence.
- [ ] Run current-candidate emulator interaction checks for full-suite/module selection, progress/cancel, history ordering, theme variants, large fonts and TalkBack.
- Evidence boundary: source review only. No emulator instrumentation, APK build, ARM64 native packaging or ROG Phone 7 acceptance is claimed.


## 2026-12-17 vocabulary recall answer-leak and Test Center consolidation

- [x] Hide Italian example context during the initial Chinese-to-Italian recall prompt.
- [x] Reveal Italian example context only after answer submission or explicit answer reveal; preserve existing grading, mistake-book and scheduling behavior.
- [x] Add `VocabularyReview.shouldShowItalianContext` and JVM regression `italianExampleContextStaysHiddenUntilAnswerIsSubmittedOrRevealed`.
- [x] Remove the separate manual `开始模型共存检查` launch/cancel controls from the device diagnostics UI; retain live device state, read-only historical diagnostics and the unified full-system/module test entry points.
- [x] Add `VocabularyReviewTest` to the bounded JVM test selection in `.github/workflows/v112-focused-tests.yml`.
- [x] Exact-head focused Run `50158062422` checked out source SHA `c7e6f15a0e455768f766224adc59d5134172dabf`, explicitly selected `VocabularyReviewTest`, passed the bounded JVM suite and compiled Android instrumentation sources. It did not execute instrumentation.
- [ ] Run current-candidate UI verification to confirm the Italian example is not visible before answer submission/reveal.
- [x] Retain the legacy three-model stress runner as dormant internal implementation with no user-facing launch path; dedicated performance validation is deferred to WP-E/device evidence.
- CI note: run `50156875665` failed at external Gradle dependency resolution before source compilation/test execution (many artifacts unavailable across configured repositories); do not classify it as a code/test failure or pass. Run `50157221112` was in progress at the time of this note; record its final result and exact tested HEAD when available.
- Evidence boundary: no emulator execution, APK, ARM64 native packaging or ROG Phone 7 acceptance is claimed by this source change.


## 2026-12-17 vocabulary regression CI follow-up

- [x] Run 50157221112 passed main Kotlin compilation, its existing bounded JVM test selection and Android instrumentation Kotlin-source compilation at source checkpoint 2bf01077a403e50a5e7700a53fb6b8a53ff9d31f.
- [x] Confirmed from the exact Gradle command that Run 50157221112 did not execute VocabularyReviewTest; do not use it as evidence for the new recall-context regression.
- [x] Workflow now includes VocabularyReviewTest. Commit 4e2301e18ebab4669996640e69d5717a2aeb63c8 also avoids placing Italian example text in the view until the learner submits or reveals the answer.
- [x] Superseded: Run 50157760752 was cancelled before a job executed. Exact-head Run 50158062422 passed on c7e6f15a0e455768f766224adc59d5134172dabf and its command explicitly selected VocabularyReviewTest; see the completed evidence section below.
- Run 50157361608 was cancelled before a job executed and provides no test evidence.


## 2026-12-17 vocabulary recall answer-leak fix and focused validation

- [x] Chinese-to-Italian recall initially shows the Chinese prompt and answer input only; Italian example text is not inserted into the view until answer submission or explicit answer reveal.
- [x] After submit/reveal, show the Italian example and expose an accessibility description/live-region announcement.
- [x] Preserve answer grading, reveal-as-AGAIN behavior, mistake-book persistence and spaced-repetition scheduling.
- [x] Add `VocabularyReview.shouldShowItalianContext` and regression `VocabularyReviewTest.italianExampleContextStaysHiddenUntilAnswerIsSubmittedOrRevealed`.
- [x] Exact-head focused Run [50158062422](https://github.com/bolo40130/ai/actions/runs/50158062422) passed on `c7e6f15a0e455768f766224adc59d5134172dabf`; Gradle explicitly selected `VocabularyReviewTest`, completed bounded JVM tests, compiled Android instrumentation sources and ended `BUILD SUCCESSFUL`.
- [x] Removed the separate user-facing manual model-coexistence launch/cancel controls; full-system and individual-module tests remain within the unified Test Center/shared history.
- [ ] Verify the actual vocabulary quiz UI on a current emulator/integrated candidate, including answer reveal and TalkBack announcement.
- [ ] Verify unified Test Center full-system/module navigation, progress, cancellation and history on a current emulator.
- Evidence boundary: Run `50157760752` was cancelled before a job ran; it is not evidence. Run `50158062422` is the successful exact-head replacement. Neither run executed Android instrumentation, built an APK, packaged ARM64 native voice, or completed ROG Phone 7 acceptance.


## 2026-12-17 speaker extraction lifecycle / native cleanup source audit

- [x] Source-reviewed foreground ownership before peer-runtime eviction and before prepared-WAV decrypt, model SHA verification, native encoder load and JNI extraction.
- [x] Source-reviewed synchronous JNI lifecycle: extraction is not force-interrupted; a background transition before return prevents the result from being encrypted/committed as a new profile.
- [x] Source-reviewed cleanup on the extraction worker: embedding and plaintext byte buffers are cleared, decrypted WAV is deleted, exclusive `AppWorkGate` lease is closed and progress callbacks are settled on success/failure/cancellation. Executor rejection and preflight failure also close the lease.
- [x] Source-reviewed truthful stage-based progress; native load/extraction is indeterminate rather than showing fabricated percentages.
- [x] Source-reviewed Kotlin native load/extract cleanup and C++ `nativeLoadSpeakerEncoder` failure handling/reset path. Existing pure-policy test `speakerPreparationRequiresLiveForegroundActivity` covers the foreground gate.
- [ ] Execute foreground/background transitions during eviction, native load, synchronous JNI extraction and save on ROG Phone 7; verify real native cleanup, memory pressure behavior and no plaintext residue.
- Evidence boundary: source review only; no new CI run, Android instrumentation, ARM64 build or physical-device acceptance was performed in this audit pass.


## 2026-12-17 speaker profile generation / recovery source audit

- [x] Source-reviewed language-specific imported-source filename allowlisting and path traversal rejection.
- [x] Source-reviewed fail-closed profile eligibility during backup/restore recovery, invalidation and deletion; prepared-reference and embedding generation matching; legacy migration timestamp guard.
- [x] Source-reviewed import pointer/invalidation transaction, inactive prepared-slot handling, embedding encrypted read-back before active pointer update, and old-pointer rollback on failed verification/commit.
- [x] Source-reviewed durable invalidation/delete-pending markers and startup recovery of interrupted cleanup.
- [x] Reviewed existing JVM policy coverage (`VoiceProfileGenerationPolicyTest`) and Android Keystore/AEAD instrumentation coverage (`VoiceSampleVaultInstrumentedTest`).
- [ ] Execute current-candidate instrumentation and process-death/restore failure-injection checks; complete bilingual profile recovery and deletion checks on ROG Phone 7.
- Evidence boundary: no new code change or test run in this source-only audit pass; no runtime or device acceptance is claimed.

## 2026-12-17 TTS clone-only synthesis / PCM / playback source audit

- [x] Source-reviewed mixed Chinese/Italian language segmentation and matching language-specific profile selection; missing profiles fail closed with no system-TTS fallback.
- [x] Source-reviewed native TTS input/embedding validation, generation cancellation, frame/EOS truncation limits, PCM bounds and scoped native buffer cleanup.
- [x] Source-reviewed PCM diagnostics and existing JVM tests for empty/silent, non-finite, out-of-range, wrong-rate and over-duration samples.
- [x] Source-reviewed streaming segment abort, manual multi-segment failure handling, AudioTrack write errors, playback-head completion, cancellation/epoch handling and failed-track recreation.
- [ ] Execute current ARM64 native synthesis and AudioTrack playback on emulator/current candidate; verify Chinese, Italian and mixed-language speech audibly on ROG Phone 7.
- Evidence boundary: source/test-definition review only; no new tests were run in this pass, no ARM64 build or emulator playback was executed, and no physical-device listening acceptance is claimed.
## 2026-12-17 model download / integrity / interrupted recovery source audit

- [x] Source-reviewed Whisper dynamic Release/checksum-manifest/archive integrity chain, bounded asset metadata, HTTPS release URL validation, strict Range/Content-Range resume, HTTP 200 restart behavior, response length bounds and synced writes.
- [x] Source-reviewed Whisper safe extraction, required-file completeness, file SHA-256 metadata, staged publication, previous-directory retention, rollback and interrupted-publication recovery.
- [x] Source-reviewed ZONOS3 immutable revision/size/SHA manifest, DownloadManager task-ID persistence/reconciliation, integrity verification before native loading and app-specific storage destination.
- [x] Source-reviewed MECT-B2 speaker-encoder DownloadManager continuation, storage preflight and exact-size/SHA validation.
- [x] Reviewed existing focused JVM tests for directory recovery, publication rollback, model inventory states, integrity-cache metadata, storage arithmetic, release manifest parsing, content-range parsing and retry classification.
- [ ] Run deterministic HTTP transfer/fault-injection tests for 200/206, ignored Range, invalid Content-Range, truncated/oversized bodies, checksum mismatch and cancellation/resume.
- [ ] Execute full Whisper archive download/verification/extraction/resume on ROG Phone 7; verify ZONOS3 and MECT-B2 DownloadManager completion/reconciliation after process death and low-storage conditions.
- [x] User confirmed model downloads currently work normally; no persistent foreground WorkManager transfer expansion is required for 1.1.2 absent a reproducible download failure.
- Evidence boundary: source-only audit. No tests were run, no network transfer, APK build, emulator instrumentation or physical-device acceptance is claimed. Keep global model-download acceptance unchecked.

## 2026-12-18 runtime load failure recovery checkpoint

- [x] Source-reviewed the chat model load and runtime residency path, including the interaction between partial GPU initialization cleanup, CPU fallback, terminal status callbacks and the `AppWorkGate` model-load lease.
- [x] Fixed fatal native `LinkageError` handling so partial candidates are closed, fatal linkage failures do not trigger CPU fallback, and the outer load operation reports a terminal sanitized error rather than leaving the load state/lease pending.
- [x] Added `ModelLoadFailurePolicyTest` and included it in the focused JVM CI selection.
- [x] Chat-model LinkageError recovery source/test checkpoint passed focused CI Run `50180176470` on docs-only descendant `37e1d9f` (tested application/test content is from `b786ef7`); cancelled intermediate runs are not evidence.
- [ ] Validate an induced native-linkage failure on an Android build/device and confirm the UI exits loading state, the lease is released, and a later normal load can be retried.
- User clarification: model downloads are working normally; do not add persistent WorkManager download infrastructure or treat download continuity as a current blocker without a reproducible failure.
- Evidence boundary: source fix and regression-test source added; CI result pending. No APK/native packaging, emulator instrumentation or ROG Phone 7 acceptance is claimed.


## 2026-12-18 Whisper native-linkage failure recovery

- [x] Added a dedicated `LinkageError` catch to the offline Whisper worker so Sherpa/ONNX JNI linkage failures produce a terminal, actionable ASR UI state rather than leaving “recognizing” visible.
- [x] Confirmed the new catch remains within the existing worker cleanup boundary; PCM clearing and `AppWorkGate` lease release remain in `finally`.
- [x] Exact source commit `cc040b6e591ca8e40f0f55ac9aeadeeb43730e1b` passed focused CI Run `50190988993` (bounded JVM regressions and Android instrumentation Kotlin-source compilation).
- [ ] Induce a native-linkage failure on an Android build/device; verify terminal UI state, PCM cleanup, lease release and successful subsequent retry.
- [ ] Execute Android instrumentation on an emulator/current integrated candidate; compilation is not execution.
- Evidence boundary: no APK build, ARM64 JNI packaging, emulator execution, or ROG Phone 7 acceptance is claimed. No model-download code changed.


## Independent bilingual Voice Center status — 2026-12-18

- [x] Add separate live status text to the Chinese and Italian profile cards; each card queries its own language-specific import, preparation, encryption, embedding and TTS validation state.
- [x] Preserve the existing global selected-language status line for operation-level progress and feedback.
- [x] Exact-source focused CI Run `50263083239` passed on application-source commit `f50e4394804c637b577fa586fa03a1a384d2b630`: bounded JVM regressions, Android instrumentation Kotlin-source compilation and shell syntax validation.
- [ ] On the integrated emulator/device candidate, verify both cards display independent states after import, extraction, delete, failed replacement, process recreation and backup/restore lock transitions.
- [ ] Verify TalkBack announces each card's status updates without duplicate or misleading announcements; inspect Light/Dark/Follow system layouts, font scaling and narrow-screen wrapping.
- Evidence boundary: source implementation and focused CI only. No emulator instrumentation execution, screenshot review, APK build, ARM64 native packaging or ROG Phone 7 acceptance is claimed.

## 2026-12-18 Test Center, routing and UI-runtime audit clarification

- [x] Rechecked current Test Center case registry, real runner map, shared evidence ledger and cancellation/late-callback behavior. Ten real runner entries are wired; AI-T05 and LOCAL-MODEL-INFERENCE share one cached local inference.
- [x] Confirmed AI-T01–T04 remain separately provider-selected and explicitly confirmed; no cloud requests are silently launched by the full-system suite.
- [x] Confirmed microphone, audible-quality, playback acceptance and backup/recovery remain user-led/physical-device gates; missing runners remain NOT_TESTED.
- [x] Rechecked Gemini-primary / consent-gated Groq fallback / local-Qwen routing, image-only Gemini handling, no failover after partial output and no automatic transport retries. No deterministic source defect found in this bounded pass.
- [x] Rechecked native workflow toolchain pins and controlled trigger policy. No current integrated ARM64 build is implied.
- [ ] Add/execute emulator coverage for the Tool Center category sizing/navigation path, Voice Center Chinese/Italian status cards and Test Center navigation/module selection/progress/cancel/shared history.
- [ ] Execute Light/Dark/Follow system, large-font, TalkBack and screenshot review on the coherent integrated candidate.
- [ ] Run emulator instrumentation; source compilation is not execution.
- Evidence boundary: exact-head focused Run 50265295408 remains bounded JVM + instrumentation-source compilation + script syntax only. No emulator execution, integrated APK, ARM64 native packaging or ROG Phone 7 acceptance is claimed.

## 2026-12-18 emulator acceptance coverage expansion

- [x] Add Android instrumentation source for separate Chinese/Italian Voice Center profile cards and live status regions.
- [x] Add Android instrumentation source for Tool Center → Test Center navigation, full-system entry visibility, module selector, shared-history entry and AI module detail; the test does not start tests or send cloud requests.
- [x] Expand focused emulator selection to include six-category Tool Center sizing, Voice Center status cards and Test Center navigation, retaining existing settings/chat/learning regressions.
- [ ] Verify exact-head focused validation Run `50267588931` final conclusion and logs.
- [ ] Execute the expanded instrumentation selection on the coherent integrated emulator candidate; compilation is not execution.
- Evidence boundary: instrumentation source commits `2eb5f71` and `b6c0abd` are authored; Run `50267588931` was pending at the latest check. No emulator execution, APK, ARM64 packaging or ROG Phone 7 acceptance is claimed.
## 2026-12-18 latest focused UI gate correction and theme coverage

- [x] Run `50267588931` succeeded for bounded JVM regressions, instrumentation source compilation and script syntax; no emulator execution.
- [x] Corrected the Test Center accessibility-node test helper to find case IDs inside longer evidence-row text (`11f4e145`).
- [x] Added existing Light/Dark semantic palette + WCAG AA and Follow system instrumentation tests to the focused emulator selection (`1c51bb7`).
- [ ] Verify Run `50268858419` (source `11f4e14`) and Run `50269032715` (source `1c51bb7`) final conclusions.
- [ ] Execute expanded focused instrumentation on the controlled integration emulator; feature-branch source validation does not run an emulator.
- [ ] Complete actual screenshot, large-font, TalkBack, keyboard/insets and navigation/task-continuity review.
- Evidence boundary: no APK build, ARM64 packaging, emulator execution or ROG Phone 7 acceptance is claimed by these focused-source runs.
## 2026-12-18 CI queue status correction

- [ ] Run `50268858419` (`11f4e14`) is still In Progress at the latest poll; await its final result.
- [ ] Run `50269032715` (`1c51bb7`, includes theme tests in the emulator filter) was Cancelled while queued; cancellation reason unavailable.
- Current branch HEAD `5fa598e` is documentation-only; no new application validation is implied.
- Do not claim the expanded emulator tests ran. Decide on a fresh focused source-validation run after the active Gradle job completes.
## 2026-12-18 focused source validation final result

- [x] Run `50268858419` succeeded at exact source `11f4e14`; job log confirms bounded selected JVM regressions, Android instrumentation Kotlin-source compilation and `BUILD SUCCESSFUL in 1m 57s`.
- [x] The new Voice Center/Test Center instrumentation source and substring case-ID lookup helper are included in that successful run.
- [x] The focused filter's two additional existing theme checks (Light/Dark semantic palette + WCAG AA, Follow system) passed a local `bash -n` syntax check after Run `50269032715` was cancelled while queued.
- [ ] Run the expanded focused instrumentation on the controlled integration emulator; the successful source-validation run did not execute instrumentation.
- [ ] Complete actual screenshot, large-font, TalkBack, keyboard/insets and navigation/task-continuity review.
- Evidence boundary: `1c51bb7` filter addition was not covered by a new GitHub Gradle run, though its shell syntax was checked locally. No APK, ARM64 packaging or ROG Phone 7 acceptance is claimed.

## Exact PR-head source validation — 2026-12-18 refresh

- [x] Run `50278011006` passed on exact PR HEAD `4d2b278`; bounded JVM regressions, Android instrumentation Kotlin-source compilation and instrumentation script syntax passed.
- [ ] Execute the focused instrumentation filter on the API 34 emulator. CI source compilation is not emulator execution.
- [ ] Review actual screenshots and runtime behavior for Light/Dark/Follow system, Tool Center, Voice Center, Test Center, keyboard/insets, large fonts and TalkBack.
- [ ] Verify back navigation and task continuity across model loading, download, recording, extraction and tests.
- [ ] Complete current-candidate Stage 1/2 exit gates before source integration.
- [ ] After ordered #138/#139 integration, stop and ask the user. No APK build, package, signing or publication at this checkpoint.


## 2026-12-18 exact-head validation and stacked dependency refresh

- [x] Reconfirmed PR #139 is Open/Draft/unmerged at `c177d24ce2f1ced140d4633286289e30deb5f1f7`; PR #138 is Open/Draft/unmerged at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. Required integration order remains #138 then #139.
- [x] Exact current PR #139 HEAD Run [50279668673](https://github.com/bolo40130/ai/actions/runs/50279668673) passed bounded JVM regressions, Android instrumentation Kotlin-source compilation and instrumentation script syntax validation.
- [x] Confirmed current PR #139 HEAD is five documentation-only commits beyond `4d2b278`; the latest run validates the current PR HEAD and the focused test workflow.
- [x] Audited current `VoiceAudioPreprocessorTest` coverage: PCM16/float/8-bit conversion/downmix, invalid float and frame/encoding rejection, size bounds, resampler passband/alias checks at 16 kHz and 44.1 kHz, identity/short input and quality-gate boundaries are covered by the bounded JVM suite.
- [ ] Execute the expanded focused Android instrumentation selection on the controlled API 34 emulator candidate; the latest CI compiled instrumentation sources and checked shell syntax only.
- [ ] Inspect actual MediaCodec decode and prepared WAV output for supported PCM formats, malformed/truncated audio, bounds and temporary-file cleanup on Android.
- [ ] Complete Light/Dark/Follow system screenshots, large-font, TalkBack, keyboard/insets, back navigation and task-continuity runtime review.
- [ ] Validate PR #138 at its current HEAD `d1c27af`: its latest source is 66 commits beyond the last explicitly documented passing checkpoint `d1bbfc0`; do not treat the older Cloud AI/native runs as current-head validation.
- [ ] Run Gemini/Groq live smoke tests only after the user supplies/chooses the API credentials and explicitly confirms the provider requests; no billable cloud calls are authorized by this audit.
- Evidence boundary: Run 50279668673 is bounded source/JVM + instrumentation-source compilation + script syntax only. No emulator instrumentation, APK build, ARM64 packaging, merge or ROG Phone 7 acceptance is claimed.


## 2026-12-18 stacked dependency synchronization gate

- [x] Exact PR #139 HEAD Run [50280463954](https://github.com/bolo40130/ai/actions/runs/50280463954) passed bounded JVM tests, main Kotlin compilation and Android instrumentation-source compilation.
- [x] Confirmed Run 50280463954 did not execute emulator instrumentation, assemble an APK or package ARM64 native libraries.
- [x] Upstream PR #138 advanced to `1324f2db32a29fbcbafc4bcdfc47812c53befeef` and contains the new typed cloud failover eligibility fix/test source.
- [ ] Validate PR #138's new exact-head source/test changes; the GitHub API has not yet exposed a current-head workflow run for this update.
- [ ] Synchronize PR #139 onto the accepted exact PR #138 base. Current PR #139 base SHA remains `d1c27af`, seven commits behind the advanced upstream branch, and the PR currently reports not mergeable.
- [ ] Reconcile the shared `MainActivity.kt` change serially after base synchronization, then rerun only affected focused checks.
- Evidence boundary: the upstream fix is not yet in PR #139's tree. No merge, emulator execution, APK/native packaging, signing or ROG Phone 7 acceptance is claimed.


## 2026-12-18 refreshed PR #138 → PR #139 dependency gate

- [x] PR #138 exact application-source HEAD `e05bd17a5b68aa243a32b791fb985f0d8d5a983c` passed Run [50282668119](https://github.com/bolo40130/ai/actions/runs/50282668119): JVM unit tests + main Kotlin compilation + Android instrumentation Kotlin-source compilation; `BUILD SUCCESSFUL`.
- [x] PR #138 branch now has documentation-only descendants through `387511a78e1f3aea995f9270fd5a885a86ac3e0c`; source SHA remains the tested `e05bd17a`.
- [x] PR #139 app/test source at `83acb169548d4d37eb65d1ae186eb0e1e1566e5b` passed Run [50280463954](https://github.com/bolo40130/ai/actions/runs/50280463954). Its current HEAD `a0deab7` is seven documentation-only commits beyond that source checkpoint.
- [x] Compared the dependency delta: upstream #138 has 24 commits beyond PR #139's recorded base `d1c27af`; upstream changes eight paths, including three shared source files (`MainActivity.kt`, `CloudTutorProviderClient.kt`, `CloudProviderSettingsActivity.kt`).
- [ ] Synchronize #139 onto the validated #138 dependency head and serially reconcile the three shared source files; #139 still lacks typed `fallbackEligible` handling.
- [ ] Re-run only the focused affected JVM/source checks after reconciliation; preserve the already-passing unchanged #139 evidence.
- [ ] Complete actual emulator instrumentation, screenshots, theme/font/TalkBack/keyboard/navigation and task-continuity acceptance before Stage 1/2 exit.
- Evidence boundary: both PRs have bounded source/JVM validation at their recorded source checkpoints. No emulator instrumentation execution, APK, ARM64 native packaging, merge or ROG Phone 7 acceptance is established.

The Cloud AI validation upload-step label remains stale: it says APK publication but uploads JVM XML only. Do not infer an APK artifact from that label.


## 2026-12-18 upstream transient-status alignment follow-up

- [x] PR #138 source/test update adds HTTP 408 and 425 to the typed transient failover classification to preserve the pre-existing 1.1.2 policy.
- [x] Added regression cases for both status codes.
- [ ] Exact-head CI for PR #138 HEAD `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f` is pending; Run `50282668119` predates this delta and must not be used as proof for it.
- [ ] Carry the updated classifier into PR #139 during serial dependency reconciliation; the current 1.1.2 source still lacks the upstream typed field.


## 2026-12-18 serial router merge recipe

- [ ] During dependency synchronization, keep the 1.1.2 `CloudProviderFailoverPolicy` abstraction and make it consume typed `CloudProviderFailure.fallbackEligible` plus the existing Gemini/no-partial/no-image guards.
- [ ] Carry the #138 client classifier for 408/425/429, 5xx, explicit quota details and transient network exceptions; continue excluding TLS trust and auth/permission/model/client failures.
- [ ] Reconcile only the overlapping router callbacks in `MainActivity.kt`; preserve 1.1.2 voice/Test Center/telemetry behavior. Do not wholesale replace the 1.1.2 dispatcher.
- [ ] Focused validation after reconciliation: `CloudTutorProviderClientTest`, `CloudProviderFailoverPolicyTest`, `CloudAiRouterPolicyTest`, plus main/instrumentation Kotlin compilation as applicable.


## 2026-12-18 latest upstream source validation and sync status

- [x] PR #138 current exact PR head `c0756cdb74b7398dd92f2cabb8979a6ef960dd92` has completed successful Cloud AI validation Run [50288632940](https://github.com/bolo40130/ai/actions/runs/50288632940). Its source/test checkpoint is `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f`; the descendant `c0756cdb` is docs-only. Logs confirm `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `:app:testDebugUnitTest`, and `BUILD SUCCESSFUL`.
- [x] Confirmed Run `50288632940` does not assemble APKs or run emulator instrumentation; artifact `17222462391` contains JVM test XML only. Native workflow was skipped.
- [x] Corrected evidence interpretation: Run `50288184503` is overall `cancelled` despite its successful Gradle step; it is not counted as a green workflow.
- [x] PR #139 current HEAD after source and handoff updates is `e11f6b133e28b93667cc7c636f2b5ee99c611666`; compare against its upstream base reports 838 ahead / 30 behind and diverged from merge base `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- [x] Source review and serial reconciliation now cover `MainActivity.kt`, `CloudTutorProviderClient.kt`, `CloudProviderFailoverPolicy.kt`, tests and `CloudProviderSettingsActivity.kt`; preserve 1.1.2 router, Test Center, local-Qwen fallback, free-tier confirmation and disclosure behavior.
- [ ] Run only focused affected JVM tests and Kotlin compilation after reconciliation; no exact-head validation run has been returned for the latest source commit.
- [ ] Execute Stage 1/2 emulator instrumentation and complete actual UI screenshots/theme/font/TalkBack/keyboard/navigation/task-continuity acceptance.
- [ ] Only after Stage 1/2 gates pass, integrate #138 then #139. Record exact integrated SHA and stop for user confirmation. No APK, ARM64 packaging, signing, release or performance branch before the user's subsequent explicit authorizations.

Evidence boundary: Run 50288632940 is source/JVM validation only. It does not establish emulator execution, APK/native packaging, live provider calls or physical-device acceptance. The workflow's artifact-upload step label is stale; it uploads XML results only.


## 2026-12-18 typed failover source reconciliation

- [x] Add `CloudProviderFailure.fallbackEligible` with fail-closed default and explicit quota/outage/transient-network classification.
- [x] Add client regression coverage for 400/401/403/404 rejection, HTTP 408/425/429/5xx and quota detail eligibility, plus SocketTimeout eligibility.
- [x] Adapt the 1.1.2 `CloudProviderFailoverPolicy` to consume typed eligibility, preserving its image/partial-response/provider guards.
- [x] Make MainActivity consume the Gemini-to-Groq eligibility token exactly once via `compareAndSet`; preserve the 1.1.2 router, local-Qwen fallback and Test Center paths.
- [x] Port provider-settings single-flight, lifecycle cancellation, quota pause guard and button restoration while retaining 1.1.2 local fallback and free-tier consent UI. Source commit: `93f62adffc4a2dd88fd6b44a41daa8c163a89f2c`.
- [ ] Run focused JVM tests and Kotlin compilation for the reconciled client/policy/MainActivity/settings changes; no validation pass is claimed yet. Exact provider-settings source commit `93f62ad` and latest PR #139 HEAD `e11f6b1` have no returned pull_request/push workflow run.
- [ ] Complete Stage 1/2 runtime and visual acceptance before any integration merge.
- [ ] Preserve the user's release order: no APK/native packaging or performance branch before integration and explicit user authorization.


## 2026-12-18 provider-settings lifecycle reconciliation — validation pending

- [x] Add per-provider test-button tracking and one-active-client single-flight guard.
- [x] Disable both provider test buttons while a test is active; restore buttons according to each provider's quota-pause state after settlement.
- [x] Re-check API key, consent, free-tier confirmation and quota pause after the confirmation dialog, immediately before dispatch.
- [x] Guard asynchronous callbacks by active-client identity and Activity lifecycle; close active client during settlement and Activity destruction.
- [x] Preserve 1.1.2 local-Qwen fallback setting, free-tier confirmation UI and data-disclosure wording.
- [ ] Exact-head CI for `93f62adffc4a2dd88fd6b44a41daa8c163a89f2c`: no pull_request or push workflow run was returned. Do not mark compilation or JVM tests passed.
- [ ] Run bounded JVM regressions and `:app:compileDebugKotlin` / `:app:compileDebugAndroidTestKotlin` through the existing focused validation workflow; inspect exact checked-out SHA.
- [ ] Continue Stage 1/2 runtime and visual acceptance; no integration merge until both gates pass.

Evidence boundary: this checkpoint is source-only. It is not a build, JVM test, instrumentation, APK, ARM64 native packaging or device acceptance result. No APK/native build, signing, release, performance branch creation or PR merge is authorized at this stage.

## 2026-12-18 workflow guard and source-validation checkpoint

- [x] Reviewed the 30 upstream-only commits: the delta touches eight paths. `CloudTutorProviderClient.kt` and `CloudTutorProviderClientTest.kt` now match upstream byte-for-byte; retain the deliberate 1.1.2-specific differences in `MainActivity.kt` and `CloudProviderSettingsActivity.kt`.
- [x] Updated the 1.1.2 cloud validation workflow at checkpoint `c04aa3e21d5f76836e67fd35a59111ec7afaac24`: PR/feature-branch validation runs only `testDebugUnitTest`, `compileDebugKotlin`, and `compileDebugAndroidTestKotlin`; it uploads JVM XML only and contains no APK assembly task.
- [x] Hardened native packaging workflow at commit `4abfd710d5e44139db72da45a4eb65e676f7c0e3`: both native jobs require manual dispatch on `integration/v1.1-final` and `authorize_native_apk=true`. No push or pull-request event can start native APK packaging. The required input is a technical guard, not user authorization to build at this stage.
- [ ] Source-only validation Run [50354265566](https://github.com/bolo40130/ai/actions/runs/50354265566) for checkpoint `c04aa3e21d5f76836e67fd35a59111ec7afaac24` was in progress at the time of this update. Inspect final workflow conclusion and exact SHA before marking tests/compilation passed.
- [ ] Complete Stage 1/2 actual emulator instrumentation, screenshot/theme/font/TalkBack/keyboard/navigation/task-continuity evidence.
- [ ] Keep PR #139 Open/Draft and do not merge while it is diverged (842 ahead / 30 behind, merge base `d1c27af8a6dd62460fc85f9629d2921a8fbda780`) or while Stage 1/2 gates are open.
- [ ] After Stage 1/2 pass, integrate #138 then #139, record exact integration SHA and pause for the user's confirmation. No APK, signing, release or performance branch before the subsequent explicit authorizations.

Evidence boundary: Run 50354265566 is source-only validation. It cannot establish APK/native packaging, emulator instrumentation execution, cloud live tests or ROG Phone 7 acceptance.

### Additional standard APK workflow safeguard

- [x] Updated `.github/workflows/android-build.yml` at commit `72a26184d76172f5a828b16c258bb9fcf97a6316`: standard APK creation and emulator execution both require manual dispatch on `integration/v1.1-final` with `authorize_android_validation=true`.
- [x] Removed automatic push and PR-merge triggers from the standard APK workflow. The only remaining entry is the explicit, guarded dispatch.
- [ ] Do not dispatch this workflow before the performance phase is complete and the user separately authorizes APK/device validation.

### Validation and Test Center exception-safety update

- [x] Run [50354265566](https://github.com/bolo40130/ai/actions/runs/50354265566) passed at exact checkpoint `c04aa3e21d5f76836e67fd35a59111ec7afaac24`: JVM unit tests and both Android Kotlin source-set compilations succeeded. Scope is source-only; no APK or emulator instrumentation was produced.
- [x] `TestCenterOrchestrator.executeRunner` now catches `Exception` rather than `Throwable`; fatal errors must not be silently downgraded into ordinary test-case failures. Added regression test `fatalErrorFromRunnerIsNotConvertedIntoAnOrdinaryFailedCase`.
- [ ] Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) is pending/in progress for exact scheduler source+test head `a370262a475c5aa237b771cb5e78fc2efea401f9`. Confirm final conclusion before marking this fix validated.

### Stacked branch ancestry reconciliation

- [x] Created non-force two-parent merge commit `c42f0a73bb388778cb46b38ecf502353641c977a`, with feature checkpoint `036fd6163a65409f9dfb5e22caee08f0d87046b4` and current #138 upstream head `c0756cdb74b7398dd92f2cabb8979a6ef960dd92` as parents.
- [x] Kept 1.1.2-specific stricter workflow guards and implementation; imported current upstream `FINAL_AUDIT_CHECKLIST.md` and `V1_1_1_DEVELOPMENT_PLAN.md`. Verified upstream client/test source files byte-identical and verified 1.1.2 MainActivity/settings variants retain typed failover and lifecycle-safe provider test behavior.
- [x] PR #139 compare now reports ahead 852 / behind 0, merge base `c0756cdb74b7398dd92f2cabb8979a6ef960dd92`; GitHub reports mergeable=true.
- [ ] PR #139 remains Draft/unmerged. Do not merge until all Stage 1/2 emulator, visual, accessibility and navigation evidence is complete.
- [ ] Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) remains the exact source/test validation for scheduler hardening checkpoint `a370262a475c5aa237b771cb5e78fc2efea401f9`; final conclusion pending. The later two-parent merge commit changed docs/ancestry only.

### Test Center cancellation exception-safety follow-up

- [x] `cancel()` catches ordinary `Exception` from the runner cancellation hook, not fatal `Throwable`; schedules cancellation remainder finalization in `finally` so a fatal error can propagate without leaving the test run unfinalized.
- [x] Added regression coverage for ordinary cancellation-hook exceptions and fatal cancellation-hook error propagation after the cancellation remainder is finalized.
- [ ] Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) was cancelled when a newer source commit superseded it; it is not evidence of success.
- [ ] Run [50369746249](https://github.com/bolo40130/ai/actions/runs/50369746249) is queued for exact source/test checkpoint `62fd997f0261821e77c9f461c34c06390ca0ca0c`. Do not mark the scheduler changes validated until this run succeeds.
