# AI Italian App — Current Project Handoff

**Verified:** 2026-12-18 (Europe/Rome)  
**Repository:** `bolo40130/ai`  
**Integrated release baseline:** `integration/v1.1-final` @ `d5bdc37bc00ba485c14b9090f6387958ff09e4ea`  
**Active work branch:** `perf/ai-response-latency-model-feasibility`  
**Performance branch HEAD:** `5af62d75f17689cdd085c65fb094a3443f44a4ed` (workstream plan plus Qwen3/SM8550 NPU feasibility findings; no application source changed yet).  
**Release relationship:** isolated performance research/implementation. It is not 1.1.3, is not merged into the release branch, and creates no commitment to ship in 1.1.3.

> GitHub live refs, commits, PRs and CI are authoritative. The previous pre-integration snapshot below contains stale PR #138/#139 status and must not be used as current release status. Sections 3–7 are retained as historical 1.1.2 context; the current performance workstream and acceptance state are in Section 8 and `PERFORMANCE_OPTIMIZATION_PLAN.md`.

> This is the concise live navigation and status file. GitHub branch/PR/CI/artifact state is authoritative. Historical detail is preserved verbatim in [PROJECT_HANDOFF_HISTORY_2026-12-17.md](PROJECT_HANDOFF_HISTORY_2026-12-17.md). Do not use the archive as current status.

## 1. Read first — governing documents

1. `DEVELOPMENT_RULES.md` — binding engineering, parallelization, build and test-reuse rules.
2. `PROJECT_CONTINUITY_PROTOCOL.md` — source-of-truth hierarchy, closeout and new-chat startup.
3. `V1_1_2_DEVELOPMENT_PLAN.md` — active 1.1.2 objective, WP-A–WP-G and release gates.
4. `V1_1_SCOPE_FREEZE.md` — frozen scope and exclusions.
5. `V1_1_2_FINAL_AUDIT_CHECKLIST.md` — acceptance evidence and outstanding checks.
6. Relevant specialist architecture/specification documents for the module being changed.

Do not create a replacement development rule set. Existing handbook and continuity protocol remain binding.

## 2. Live repository and branch state

| Item | Verified state |
|---|---|
| Integrated baseline | `integration/v1.1-final` @ `d5bdc37bc00ba485c14b9090f6387958ff09e4ea` |
| Performance branch | `perf/ai-response-latency-model-feasibility` |
| Performance branch base | Exact integrated baseline SHA above |
| Current performance HEAD | `f31ce2584a922565bec4b059e174b13616f34aa9` |
| Performance PR | Not created; keep work isolated until the user decides |
| 1.1.3 | Not started / no inclusion decision |
| APK build, signing, publishing | Not authorized |

PR #138 and #139 were merged into `integration/v1.1-final` before this performance branch was created. Their old Open/Draft status in the historical text below is superseded by the live integrated baseline above.

## 3. Latest source checkpoint and CI evidence

Latest application-source commits:
- `df77beaa3248aae4e75b3c888dcd824c27890682` extracts the existing speaker-sample acceptance thresholds into a pure Kotlin validator, preserving the thresholds and localized failure messages while rejecting non-finite/out-of-domain metrics.
- `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` adds JVM tests for exact accepted boundaries, insufficient voiced duration/ratio, clipping, quiet/overdriven samples and non-finite metrics.
- The previous Test Center lifecycle fix remains in ancestor commit `3c4db9c965cd1a5b0025641bb66ca7bab45d3150`.

Validation status:
- Earlier source-gate Run [50020563902](https://github.com/bolo40130/ai/actions/runs/50020563902) passed at ancestor SHA `9dc29d4`; it validated the speaker sample quality-gate tests and the then-configured bounded suite only.
- Vocabulary recall fix commits `d9a35e5`, `e2d5e01`, `87fa5c3`, `c69e2ec` and `c7e6f15` hide the Italian example until answer submission/reveal and add the focused regression to CI.
- Exact application-source Run [50158062422](https://github.com/bolo40130/ai/actions/runs/50158062422) passed on SHA `c7e6f15a0e455768f766224adc59d5134172dabf`. Its command explicitly selected `VocabularyReviewTest`; logs confirm main Kotlin compilation, bounded JVM regressions, Android instrumentation Kotlin-source compilation and `BUILD SUCCESSFUL`.
- Run `50157760752` was cancelled before a job ran; it is not evidence. The successful `50158062422` run is the replacement exact-source validation.
- Later commits `f262582` and `35b7c68` / `8acbc62` / `0af48ec` update handoff/checklist documentation only; no application source changed after the tested `c7e6f15` checkpoint.

**Evidence boundary:** Run `50278011006` compiled the instrumentation sources and validated script syntax; it did not execute Android instrumentation on an emulator, build either APK, compile/package the ARM64 native voice library, or perform ROG Phone 7 acceptance. Do not promote focused CI success into those evidence levels.

## 4. Product scope and user-confirmed decisions

The 1.1.2 release contract remains the frozen WP-A–WP-G scope in `V1_1_2_DEVELOPMENT_PLAN.md`; no unapproved 1.1.3 features.

Important confirmed decisions:
- Voice-clone samples are imported through Android's document picker; no in-app voice recording UI.
- Speech output is cloned ZONOS3 voice only. No Android/system/ordinary TTS fallback and no voice switching. Missing/invalid profile or runtime must produce a clear unavailable/error state.
- Chinese and Italian cloned profiles remain language-specific; mixed-language output stops on the first required-profile or generation/playback failure.
- Test Center keeps one unified entry, full-system and per-module selection, shared in-app history and concise diagnostics. No TXT/JSON report export, share sheet or separate report workflow.
- Backup/recovery that could mutate live learning data remains user-led/manual; do not automate restore against live LocalMemoryStore.
- OCR fixture checks prove the local ML Kit path only, not real-world OCR accuracy.
- Fixed-prompt local/cloud/hybrid performance experiments, model/runtime feasibility and tuning are deferred to the dedicated post-1.1.2 branch.

## 5. Remaining 1.1.2 release gates

Status below reflects the latest verified evidence, not an assumption that source presence means acceptance.

### Stage 1 — functional correctness and runtime evidence
Continue bounded WP-C–WP-F source/call-path audit and close only concrete gaps:
- Voice import/preprocessing, speaker extraction, encrypted persistence/read-back, recovery and temporary-file/resource cleanup.
- Clone-only Chinese/Italian synthesis, PCM/JNI validity, speech segmentation, queue failure propagation, interruption and lifecycle recovery.
- Test Center full-system/per-module selection, exact runner-to-case evidence, shared history, cancellation and recovery.
- AI provider routing, local model activation/inference, truthful timing and failure handling.
- Model download integrity/retry and lifecycle/resource/privacy checks.

Use the current audit checklist to identify which items lack evidence. Do not add broad new test suites by default; follow `DEVELOPMENT_RULES.md` §2.1 and run only checks affected by the actual changes. Reuse prior passing evidence only when the exact relevant source/config/dependency/test inputs remain unchanged and the evidence is traceable to its tested SHA.

### Stage 2 — UI, navigation and accessibility
Close the frozen WP-A/WP-B screen-family review, including:
- Current screen-family functional/UI completion; continue from the chat screen-family work rather than restarting app-wide design.
- Light/Dark/Follow System coverage, navigation/back behavior and task continuity.
- Loading/error/empty/success states, dialogs, keyboard/insets, touch targets, accessibility/font scaling and TalkBack.
- Screenshot/runtime review for the affected screens.

Do not claim app-wide UI completion from design tokens or isolated source inspection.

### Stage 3 — controlled source integration and pause
Only after Stage 1 and Stage 2 exit gates pass:
1. Reconcile and review the exact #138 dependency head/checks.
2. Integrate #138 first, then #139, preserving dependency history and recording the exact resulting integration SHA.
3. Verify source/CI evidence and integration metadata only.
4. Do not build, package, sign or publish any APK.
5. Stop and ask the user before proceeding.

**Not currently verified for latest application source `c259df2` and its descendants:** fresh emulator instrumentation execution, final standard APK, ARM64 native-enabled APK and ROG Phone 7 physical acceptance. Focused CI success is source validation only; older APK/build evidence is not current-head release evidence.

## 6. User-authorized post-integration performance branch

Planned branch: `perf/ai-response-latency-model-feasibility`.

After source integration is complete, pause for the user's confirmation. Once authorized, create the performance branch from the exact stable integration commit and perform the planned fixed-prompt cold/warm, backend/model feasibility and optimization work before final APK packaging. Any benchmark APK or device-install build requires explicit user authorization. Keep experiments isolated and retain negative results; do not assume a speedup or NPU path without measurements.

## 7. Next bounded task — refreshed 2026-12-18

1. Re-read the governing handbook, frozen scope, test architecture and current audit checklist before each bounded batch.
2. The current branch HEAD may include documentation-only descendants; latest application-source SHA is `c259df223a35fcdd747e01cc8fdd344a9d1baf65` (validated by Run `50265295408`). Always check the live branch ref before the next batch. PR #139 remains Open/Draft, stacked on PR #138; PR #138 remains Open/Draft and unmerged.
3. Exact-head focused Run `50263083239` passed on `f50e439`: bounded JVM regressions, Android instrumentation Kotlin-source compilation and instrumentation script syntax. The preceding Whisper native-linkage recovery checkpoint passed Run `50190988993`; chat-model LinkageError recovery passed Run `50180176470` on the tested source/test content from `b786ef7`.
4. Runtime recovery fixes now cover both local chat-model loading and Whisper JNI linkage failures. Chat model failure cleanup/terminal callback is covered by `ModelLoadFailurePolicyTest`; Whisper now reports a terminal ASR error while retaining its existing PCM wipe and AppWorkGate release in `finally`.
5. Source review covered chat model load/unload, Whisper engine close/idle eviction, TTS runtime load/unload, cloned-audio generation/playback and model-switch state. No additional deterministic source defect was established in those paths.
6. Voice Center renders independent status text inside the Chinese and Italian profile cards. `voiceSampleStatusText(language)` is shared with the existing global process/status line; both cards refresh independently. Follow-up commit `c259df223a35fcdd747e01cc8fdd344a9d1baf65` refreshes the cards after stale PCM validation and profile state transitions. Exact-head focused Run `50265295408` passed (bounded JVM regressions, instrumentation-source compilation and script syntax). This is source/CI evidence only, not UI runtime acceptance. Next high-value work: continue the frozen WP-C/WP-E evidence audit only where a concrete acceptance item can be closed; prioritize Android runtime evidence for native load failure/retry and then the consolidated emulator UI/instrumentation pass. Do not invent more source changes to replace missing device evidence.
7. Model downloads are user-confirmed working normally. Do not add a persistent WorkManager transfer subsystem or reopen download implementation without a reproducible failure.
8. Keep shared `MainActivity.kt` ownership serial. Do not rerun unaffected tests or launch overlapping CI runs. Documentation-only updates do not require application builds.
9. Do not merge PR #138/#139 until WP-A/WP-B and WP-C–WP-F exit gates are satisfied. After ordered integration, stop and ask the user; do not build/package/sign/publish an APK. Performance optimization on `perf/ai-response-latency-model-feasibility` is the next user-authorized stage before final APK work. Any benchmark APK also requires explicit authorization.

## 8. New-chat startup instruction

Continue the AI Italian app from the repository, not from chat assumptions. Read this handoff and the governing documents listed in §1. Verify the live branch, HEAD, PR dependencies and latest CI before editing. If live state differs, inspect the commits/changed files since the recorded SHA and reconcile this file first. Follow `DEVELOPMENT_RULES.md`; do not rerun tests whose complete impact set is unchanged, do not expand frozen scope, and continue with the next smallest deliverable batch.

## Speaker sample quality-gate regression seam — 2026-12-17
- Source commit `df77beaa3248aae4e75b3c888dcd824c27890682` extracts the existing speaker-sample acceptance checks into `VoiceAudioPreprocessor.validateSelectedWindowQuality`. Existing thresholds and localized failure messages are preserved; non-finite/out-of-domain metrics now fail closed.
- Test commit `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` adds focused JVM coverage for exact accepted boundaries, insufficient voiced duration/ratio, clipping, quiet/overdriven audio and non-finite metrics.
- PR #139 remains Open / Draft; its base remains PR #138's feature branch at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- Focused validation Run `50020140881` was created for exact HEAD `fbb36d6c64e7ec54efb1140dd2c86926e17a6234`; status is pending at this update. No test pass is claimed until the run completes.
- No audio algorithm, threshold, model setting, user flow, APK, native source or device behavior was changed. MediaCodec decoding and temporary-file cleanup remain device/instrumentation evidence items; this JVM seam validates only the acceptance policy.


## Voice import / decoder / encrypted-vault source audit — 2026-12-17

- Re-read the current PR HEAD implementation for VoiceAudioPreprocessor, VoiceSampleVault, VoiceTemporaryFileCleanup, and the MainActivity import → prepare → MECT-B2 extraction → encrypted embedding commit/read-back call path.
- Source review confirms MediaExtractor and MediaCodec are released in decodeToMonoPcm16's finally; decoder idle timeout and decoded-size/duration bounds remain enforced. The raw mono decode file is deleted in prepare's finally, while caller-owned decrypted source and prepared plaintext WAV files are deleted in the preparation worker's finally.
- Source review confirms the MECT-B2 worker deletes its decrypted encoder WAV, clears embedding/byte arrays, releases the exclusive work lease, and unloads the encoder in a finally path. The encrypted embedding is authenticated-read-back and checked for 192 finite floats before pointer commit; previous pointer metadata is restored and checked on commit/read-back failure.
- VoiceSampleVault uses AES-256-GCM with profile/asset-kind AAD, bounded streaming buffers, same-directory temporary output, fd.sync(), authenticated doFinal() before atomic rename, and temporary-file deletion in finally. Existing Android instrumentation tests cover cross-profile/asset rejection, tamper detection, preservation of an existing destination, key-loss fail-closed behavior, concurrent key creation and atomic replacement.
- VoiceTemporaryFileCleanup is allowlist-based; startup cleanup removes known transient artifacts, and orphan imported-source cleanup is tied to profile/restore reconciliation. Existing JVM tests cover allowlist boundaries and preservation of permanent/unrelated files.
- No concrete source correctness defect was found in this bounded pass; no production code was changed. Remaining evidence gaps are real MediaCodec import/decode execution and failure-path behavior on Android, actual imported-file quality, native MECT-B2 extraction and resource behavior, and ROG Phone 7 listening/lifecycle acceptance. Source inspection is not a substitute for these runtime checks.
- Exact current PR HEAD focused validation: Run 50020563902 passed. No emulator execution, APK build, ARM64 native packaging or physical-device acceptance is claimed.


## Chat screen-family source review — 2026-12-17

- Reviewed the current MainActivity chat construction, message rendering/actions, composer, draft persistence, streaming updates, navigation and foreground/background handling against the chat-specific visual direction and continuity requirements.
- Source findings: the root applies edge-to-edge system-bar/IME insets; the composer remains in the chat screen's bottom layout; IME-driven viewport changes re-anchor the scroll view while the input has focus. The input supports 1–4 lines and the Send IME action; attachment, dictation and send/voice controls expose distinct accessibility descriptions. Assistant message actions are icon-only with 44dp targets. The live view tree is bounded to 200 child rows while encrypted conversation history remains stored separately. Draft writes are serialized through the process-wide memory executor and flushed on Activity stop; initial load restores a non-empty pending draft.
- No concrete source correctness defect was established in this pass; no MainActivity code or instrumentation tests were changed. Existing navigation/touch-target instrumentation source covers message actions and composer controls; the earlier emulator result 49552574819 is a historical checkpoint at SHA 3a34d6a and is not current-head UI acceptance.
- Still not visually/runtime accepted: chat screenshots in Light, Dark and Follow System with keyboard open/closed; real IME behavior and scroll continuity across supported keyboards; TalkBack announcements/focus order; dynamic waiting/streaming/provider-switch/error/cancel states; and large-font scaling on device. The focused run 50020563902 compiled instrumentation sources only and did not execute them.
- Current release branch after this review remains PR #139 Open/Draft, stacked on PR #138. This is a source-review checkpoint only; no APK, emulator, or physical-device claim is made.
- Next bounded UI task: continue the next frozen screen family after chat, while preserving the explicit chat screenshot/IME/TalkBack evidence gaps for the consolidated visual acceptance pass. Do not edit MainActivity concurrently with another workstream.


## Learning home / curriculum entry source review — 2026-12-17

- Continued WP-A review into the learning landing screen and curriculum entry. The learning home uses a restrained editorial hero, a live learning overview and concise task rows rather than repeating the Tool Center card grid. Its destinations are wired to the existing vocabulary notebook, curriculum map, due review, mistake book, quiz mistakes, learning dashboard, daily plan, role-play, grammar, reading/writing, voice and image-learning flows.
- Curriculum source review confirms stage tiles distinguish completed, started, available and prerequisite-locked states; the entry action is disabled when prerequisites are unmet and rechecks the prerequisite in the serialized memory operation before opening the lesson stage.
- Existing navigation instrumentation verifies the curriculum entry opens the real course map and that the first unlocked lesson opens its workspace. This is source/test-definition evidence; the older emulator run is not promoted to current-head screenshot or visual acceptance.
- No concrete source correctness defect was established in this bounded review; no production code was changed. Remaining WP-A evidence includes screenshots and visual review for learning home, curriculum/lesson, vocabulary/review, Light/Dark/Follow system, larger font scales, TalkBack, and persisted completion states on a current integrated candidate.
- Project retrospective: the work remains sequential on the single stacked release PR because MainActivity is a shared hotspot and no isolated parallel owner is assigned. No duplicate test/build was launched; the last focused run compiled instrumentation sources only. No scope drift, artificial code change or premature packaging was introduced.


## Vocabulary review queue selection fix — 2026-12-17

- Source review found a concrete UI/data-order mismatch in `showVocabularyQueue`: rows were rendered from `orderedCards` but row clicks started `showVocabularyQuiz(cards, index, 0)` using the original un-ordered list. In the mistake queue, where due and future items can be interleaved by source due-date order, tapping a visible word could start a different word.
- `VocabularyReview.orderQueue(cards, now)` now owns the exact due-first → dueAt → descending lapse ordering and is used by the screen. The row click now passes `orderedCards`, the same list that produced the visible row. No review scheduling policy or persisted data format changed.
- Added `VocabularyReviewTest.reviewQueueOrdersDueWordsBeforeFutureWordsAndKeepsLapsePriority` to cover mixed due/future cards and lapse tie-breaking.
- Commits: `9f373d0cbd981d61586d6026ce5502ce50511b68` (pure queue ordering helper), `66cc40d6106d398ae6a9f08efebfafc6ee1fa179` (JVM regression test), `e56575e12585504df129669c9962d761349e81b4` (UI uses the same ordered list for row selection).
- Application-source checkpoint `e56575e12585504df129669c9962d761349e81b4` was validated by focused Run `50022458303` (**success**). The `focused-tests` job completed: bounded JVM regressions (including the vocabulary queue ordering regression), Android instrumentation Kotlin source compilation, and instrumentation shell-script syntax validation. No emulator instrumentation, APK build, ARM64 native packaging or device acceptance was performed.
- No APK build, emulator run or device acceptance was started. Next check is the focused `VocabularyReviewTest` plus the bounded instrumentation-source compile at an authorized manual validation checkpoint; then continue vocabulary/review screen-family audit.

- Focused Run `50022458303` completed successfully for source checkpoint `e56575e`; its scope is bounded JVM regressions + instrumentation-source compilation + script syntax only.


## Vocabulary / review / mistake / quiz screen-family source review — 2026-12-17

- Reviewed the vocabulary notebook and search, CEFR level/category entry, due-review queue, mistake queue, personal vocabulary list/add flow, recall flow, typed-answer quiz and contextual-meaning quiz, together with `LocalMemoryStore` read/write/scheduling methods.
- Confirmed queue selection now uses the same `orderedCards` sequence that renders the visible rows. Due review and mistake rows both route to the selected card. Queue ordering is deterministic: due first, then due timestamp, then descending lapse count.
- Confirmed typed-answer quiz records a pending grade once, blocks progression while saving, shows a saving state, and exposes retry after persistence failure; progression occurs only after successful save. Contextual-meaning quiz follows the same save/retry gate. The review write is synchronized and persists the scheduled card before returning. Mistake-book state is derived from the persisted `mistakeActive` flag; correct streak clears it after the configured threshold.
- Search normalizes Italian case/spacing and Chinese text, caps rendered results at 100, reports empty results, and opens a recall detail. Personal word creation validates required fields and deduplicates bilingual identity, preserving distinct meanings for the same Italian lemma.
- No additional concrete production defect was established in this source-only pass; no further application code changed. Do not claim UI/IME/TalkBack/large-font visual acceptance from source review.
- Focused Run `50022458303` completed **successfully** for source checkpoint `e56575e12585504df129669c9962d761349e81b4`: bounded JVM regressions (including `reviewQueueOrdersDueWordsBeforeFutureWordsAndKeepsLapsePriority`), instrumentation Kotlin source compile, and instrumentation shell syntax. No emulator instrumentation, APK build, ARM64 native packaging or ROG Phone 7 acceptance.
- Remaining evidence: current integrated candidate screenshots and real interaction checks for vocabulary search/keyboard, category navigation, due/mistake row selection, save failure/retry, process recreation and persistence, Light/Dark/Follow system, large fonts and TalkBack.


## Learning dashboard vocabulary mastery count correction — 2026-12-17

- Source review of learning dashboard found its `初步熟练` count required `repetitions >= 3 && lapses == 0`. `lapses` is a lifetime counter and is intentionally retained after recovery; the mistake-book policy clears `mistakeActive` after three consecutive correct reviews. The old dashboard condition therefore permanently excluded recovered words.
- Added `VocabularyReview.isMastered(card)` as `repetitions >= 3 && !mistakeActive`; the dashboard now uses this single policy helper. Added JVM regression `masteryCountsRecoveredMistakesButNotActiveMistakesOrUnpracticedWords` covering under-practiced, still-active and recovered-with-historical-lapses cards.
- Commits: `b8782a1c4617c25f6cc50da30ebf19e81dbe7d3b` (mastery policy), `de87f251202a5233be323501d9d544503cf67020` (tests), `ccb3dd51aa1281adbe4c1da253cd8b778522e1c0` (dashboard UI).
- Focused validation Run `50047407672` passed on exact PR HEAD `ccadba6ac9479bb66729e634fbd48ae913fe675d`, including this mastery regression in the bounded JVM suite, Android instrumentation Kotlin-source compilation and script syntax. This did not execute emulator instrumentation or build an APK/native library.
- No APK build, emulator run or physical-device acceptance has been started for this change.

## Daily study plan / course mistake / grammar history source review — 2026-12-17

- Reviewed daily plan derivation and persistence, selected CEFR-level/course-linked prompts, task details and completion, daily target choices, course quiz mistake resolution, and confirmed grammar-correction recording/history/clear paths.
- Source findings: daily task IDs remain stable across day generation and retain the legacy `shadowing` key; task completion is explicit, idempotent and persisted by date; daily target is bounded to 10/20/30 minutes; streak is preserved through today/yesterday and resets after a missed day; task prompts are derived from current CEFR level and next unlocked lesson without rewriting stored completion IDs. Course quiz mistakes are read only for known lesson/question IDs and resolved records remain in storage but are excluded from the active queue. Grammar corrections are saved only after explicit user confirmation and history is bounded.
- No additional concrete defect established in daily plan/course mistake/grammar paths in this source-only pass. Runtime visual/interaction acceptance remains pending.


## Learning dashboard mastery correction — validation closed 2026-12-17

- The dashboard now counts a word as initially mastered when it has at least three scheduled successful repetitions and is not currently marked as an active mistake. Historical lifetime lapses no longer permanently exclude a recovered word.
- Implementation/test/UI commits: `b8782a1c4617c25f6cc50da30ebf19e81dbe7d3b`, `de87f251202a5233be323501d9d544503cf67020`, `ccb3dd51aa1281adbe4c1da253cd8b778522e1c0`.
- Exact PR HEAD `ccadba6ac9479bb66729e634fbd48ae913fe675d` was validated by focused Run `50047407672` (**success**): bounded JVM regressions, Android instrumentation Kotlin-source compilation and shell syntax validation.
- This is not emulator execution, an APK/native build or dashboard device acceptance. Verify the count and process-recreation behavior on the current integrated candidate.

## Tool Center source review — 2026-12-17

- Reviewed Tool Center home/category construction, six frozen category definitions, category/feature page routing, back navigation and OCR entry.
- Confirmed the source implements the six-category Scheme B entry structure; feature navigation returns feature → category → Tool Center home. OCR reuses the existing tutor attachment/chat image-recognition path and does not add a separate recognition engine.
- The category tile row normalizes child minimum heights after layout. No concrete source defect was established in this source-only pass; no production code was changed.
- Remaining evidence: current-candidate screenshots and actual interaction/back-stack checks across Light/Dark/Follow system, font scaling and TalkBack. Source review does not constitute visual or runtime acceptance.


## Unified Test Center orchestration / evidence-ledger source review — 2026-12-17

- Reviewed `TestCenterPlan`, `TestCenterOrchestrator`, `TestCenterResultLedger` and their focused JVM tests at the current 1.1.2 source checkpoint.
- The frozen plan separates full-system cases from the three lightweight model-activation cases, supports individual module selection, versions case definitions, and reuses only evidence matching the exact case ID/revision/module.
- The coordinator executes serially, requires explicit authorization for AI-T01–T04, holds physical-device-only cases for user-led checks, leaves missing runners NOT_TESTED, normalizes returned identity to the registered definition, ignores duplicate/late callbacks, and records remaining cases as CANCELLED after cancellation.
- Outcome resolution prevents automated/emulator evidence from passing physical-device-only cases and prevents a pass with no evidence. Summary logic keeps partial/skipped/not-tested/device-needed/cancelled outcomes distinct from a complete pass.
- The evidence ledger stores bounded test metadata only (no prompts, transcripts, audio, embeddings or learning content), handles unknown/corrupt schema data without crashing, and retains newest entries within capacity.
- No concrete source correctness defect was established in this bounded review; no production code was changed.
- Exact PR source checkpoint `ccadba6ac9479bb66729e634fbd48ae913fe675d), Run `50047407672`, explicitly executed `TestCenterPlanTest` and `TestCenterOrchestratorTest` alongside the bounded JVM suite; logs confirm `:app:compileDebugKotlin`, `:app:testDebugUnitTest`, `:app:compileDebugAndroidTestKotlin` and `BUILD SUCCESSFUL`.
- Remaining evidence: run the Android instrumentation suite on an emulator/current integrated candidate; verify the installed Test Center UI, real runner mapping, progress/cancel/history behavior, process recreation and failure localization. This CI did not execute instrumentation tests, build an APK or package ARM64 native voice.


## Test Center stale-evidence provenance fix — validation closed 2026-12-17

- A bounded source audit found that Test Center's reusable-result lookup previously matched case ID, revision and module, but did not require the result's source/build provenance to match the currently running app. That could allow a historical PASS from another build to appear as current evidence.
- Fixed `TestCenterPlan.latestCompatibleResults` to fail closed when current source/build identity is unavailable or unknown, and to reuse a result only when case ID, revision, module, source SHA and build SHA all match. Historical ledger entries remain intact; they are simply not promoted as current-compatible evidence.
- Source commit: `b933e15e9a8c9bae5e5362b06267de575841adeb` (require exact build provenance for reused Test Center evidence). Regression-test commit: `0455ebe5b193b907c14ddacbb0d2a07430248bec` (reject stale evidence across builds).
- Focused Run `50139936623` completed **successfully** for the source change. Focused Run `50139971711` completed **successfully** for the test change; its job log confirms `:app:compileDebugKotlin`, the bounded `:app:testDebugUnitTest` selection (including `TestCenterPlanTest` and the other configured regression classes), `:app:compileDebugAndroidTestKotlin`, and `BUILD SUCCESSFUL`.
- The new tests cover mismatched source SHA, mismatched build SHA, missing provenance, and unknown current build identity. The focused workflow also validated instrumentation shell-script syntax.
- Evidence boundary: Android instrumentation sources were compiled but instrumentation was not executed on an emulator. These runs did not build an APK, package the ARM64 native voice library, or verify behavior on ROG Phone 7. Current-candidate Test Center runtime/UI and device acceptance remain open. PR #139 remains Open/Draft and PR #138 remains its required dependency; no merge or final APK build is authorized by this result.


## Test Center screen / runner wiring source review — 2026-12-17

- Reviewed the current Test Center screen construction, module detail dialogs, suite launch/cancel callbacks, per-case result lookup, shared history rendering and device snapshot refresh lifecycle in `MainActivity.kt`.
- Confirmed the full-system action and per-module action both route through `runTestCenterSuite` / `TestCenterOrchestrator`; module-specific cloud AI requests remain separately consent-gated, and ASR microphone / TTS playback checks require explicit user actions. Module latest-status lookup now inherits the exact current source/build provenance requirement from `TestCenterPlan.latestCompatibleResults`.
- Confirmed the user-facing history is a single chronological view that combines the bounded case ledger and legacy operational diagnostics. The old standalone `showSharedTestHistory` helper has no call sites in the current source; it is not a second visible history entry.
- Superseded by the later 2026-12-17 Test Center entry-consolidation change below: the separate user-facing model-coexistence launch/cancel controls have been removed. The legacy `runOneTapModelPerformanceTest` implementation and its backing state remain dormant with no UI call site; it is not a second manual test entry. Do not treat this source observation as runtime UI acceptance.
- The device snapshot refresh callback is removed when its dialog closes, and dismissal requests cancellation of an active coexistence probe. Suite-dialog dismissal similarly cancels an active orchestrator run. These are source observations, not lifecycle runtime evidence.
- Remaining evidence: current-candidate emulator execution, screenshots and interaction checks for module selection, full-suite progress/cancel, history ordering, theme variants, large fonts and TalkBack. No emulator instrumentation, APK build, ARM64 native packaging or ROG Phone 7 acceptance is claimed by this review.


## Vocabulary recall answer-leak fix and Test Center entry consolidation — 2026-12-17

- Fixed the standard Chinese-to-Italian vocabulary quiz: the Italian example context is now hidden before recall, then becomes visible only after the learner submits an answer or explicitly reveals the answer. The reveal path still grades the card as AGAIN; ordinary correct/wrong grading, mistake-book persistence and spaced-repetition scheduling are unchanged.
- Added the pure presentation policy `VocabularyReview.shouldShowItalianContext` and regression coverage in `VocabularyReviewTest.italianExampleContextStaysHiddenUntilAnswerIsSubmittedOrRevealed`.
- Source commits: `d9a35e5ffedcfe4f3aba13550153ccd7bdc452b8` (presentation policy), `e2d5e016991a2593429bf657e7dd897bbb0a0cee` (regression test), `87fa5c347d1e4b3285bc55fc6465bbd740be43b9` (quiz UI), `c69e2ec7dc51118c455358ebec4bf5c1e32b69d0` (include VocabularyReviewTest in focused CI selection).
- Test Center source review found the device diagnostics page still exposed a separate manual `开始模型共存检查` action outside the frozen shared orchestrator. Removed that duplicate manual launch/cancel path from the UI; live device snapshot, read-only historical diagnostics, central history and the unified full-system/module entry points remain. The legacy runner implementation is currently dormant and was not deleted as part of this bounded UI change. Dedicated three-model stress/performance validation remains deferred to the WP-E device evidence stage.
- UI consolidation commit: `2bf01077a403e50a5e7700a53fb6b8a53ff9d31f`.
- CI: run `50156875665` failed during external Gradle dependency resolution before source compilation/tests; it is an infrastructure failure, not a source-test result. Run `50157221112` succeeded on the earlier UI checkpoint but its exact Gradle command omitted `VocabularyReviewTest`, so it did not validate the new recall-context regression. Run `50157760752` was cancelled before a job executed and provides no test evidence. The later exact-head run `50158062422` succeeded on `c7e6f15a0e455768f766224adc59d5134172dabf`; its log confirms `:app:testDebugUnitTest` explicitly included `VocabularyReviewTest`, and `:app:compileDebugAndroidTestKotlin` completed. The job ended `BUILD SUCCESSFUL`. This validates the bounded JVM selection and instrumentation-source compilation, not emulator execution.
- Evidence boundary: no emulator instrumentation, APK build, ARM64 native packaging or ROG Phone 7 acceptance is established by these source changes. The standard vocabulary quiz runtime appearance still requires current-candidate UI verification.

 
## Focused validation follow-up — vocabulary regression selection — 2026-12-17

- Run 50157221112 completed **successfully** at the earlier source checkpoint 2bf01077a403e50a5e7700a53fb6b8a53ff9d31f. Logs confirm main Kotlin compilation, the previously configured bounded JVM test selection, Android instrumentation Kotlin-source compilation and BUILD SUCCESSFUL. Its command line did **not** include VocabularyReviewTest, so it does not validate the newly added recall-context regression.
- The first run after changing the workflow selection, 50157361608, was cancelled before a job executed. A fresh run 50157760752 is now pending for the newer source checkpoint 4e2301e18ebab4669996640e69d5717a2aeb63c8; this checkpoint also defers inserting the Italian example text into the view until answer submission/reveal, not merely hiding a populated view.
- The updated workflow .github/workflows/v112-focused-tests.yml explicitly includes VocabularyReviewTest. Confirm the fresh run's checked-out head and Gradle command/log before marking the regression executed.


## 2026-12-17 exact-head vocabulary recall validation and Test Center consolidation

- Current branch HEAD at this checkpoint: `c7e6f15a0e455768f766224adc59d5134172dabf`; PR #139 remains Open/Draft/unmerged, based on PR #138 branch at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- Vocabulary recall fix commits: `d9a35e5ffedcfe4f3aba13550153ccd7bdc452b8` (presentation policy), `e2d5e016991a2593429bf657e7dd897bbb0a0cee` (regression test), `87fa5c347d1e4b3285bc55fc6465bbd740be43b9` (quiz UI does not populate Italian example text before answer completion), `c69e2ec7dc51118c455358ebec4bf5c1e32b69d0` (focused workflow selects VocabularyReviewTest), and `c7e6f15a0e455768f766224adc59d5134172dabf` (accessible announcement/description after reveal).
- UI behavior reviewed at current HEAD: initial prompt is the Chinese meaning; the Italian example TextView starts empty, has no content description and is GONE. Italian example text and accessibility description are populated only after answer submission or explicit reveal. The reveal path remains graded AGAIN; normal correct/wrong grading, mistake persistence and spaced-repetition saving are unchanged.
- Regression `VocabularyReviewTest.italianExampleContextStaysHiddenUntilAnswerIsSubmittedOrRevealed` verifies the presentation policy.
- Run `50157760752` was cancelled before a job ran; it is not a pass/fail test result. Exact-head Run [50158062422](https://github.com/bolo40130/ai/actions/runs/50158062422) passed on `c7e6f15a0e455768f766224adc59d5134172dabf`. Its Gradle command explicitly included `--tests com.personalassistant.ai.VocabularyReviewTest`; logs confirm main Kotlin compilation, bounded JVM unit tests, Android instrumentation Kotlin-source compilation and `BUILD SUCCESSFUL`.
- Test Center consolidation: the separate user-facing model-coexistence launch/cancel controls are removed; the unified full-system and per-module Test Center remain the manual launch paths with shared history. The legacy three-model runner function remains dormant with no UI call site; its performance/stress use is deferred to WP-E/device evidence, not exposed as a second test center.
- Remaining evidence: run the current-candidate vocabulary screen on emulator/device to confirm visual concealment/reveal behavior and accessibility announcement; execute current Test Center navigation/progress/cancel/history checks on an emulator. This focused CI did not execute instrumentation, build an APK, package ARM64 native voice, or complete ROG Phone 7 acceptance.


## Speaker extraction lifecycle / native cleanup source audit — 2026-12-17

- Reviewed `RuntimeResidencyPolicy`, `RuntimeResidencyPolicyTest`, the `prepareRuntimeFor(SPEAKER_ENCODER)` eviction path, the complete speaker extraction call path in `MainActivity.kt`, and `native_voice_jni.cpp` load/unload handling.
- Confirmed speaker preparation requires a live foreground Activity before peer-runtime eviction and re-checks foreground ownership before decrypting the prepared WAV, hashing/verifying the encoder asset, loading the native encoder, and beginning JNI extraction. Eviction callbacks also re-check before unloading peer runtimes.
- Confirmed the JNI extraction is synchronous and is not force-interrupted. If the Activity backgrounds while JNI is running, the returned embedding is rejected before encryption/pointer commit; the finally path clears embedding/plaintext buffers, deletes the decrypted WAV, closes the exclusive `AppWorkGate` lease, and settles progress UI. Executor rejection and preflight failure also close the lease.
- Confirmed progress uses explicit stage milestones and an indeterminate indicator for native model load/extraction; no invented native percentage is displayed.
- Confirmed Kotlin wraps native load/extraction in a cleanup boundary, attempts unload after false/exception/OOM/linkage paths once load was attempted, and C++ `nativeLoadSpeakerEncoder` resets the native model on false return and caught native exceptions. The reset helper invokes `spk_free` and clears loaded/path state.
- Existing `RuntimeResidencyPolicyTest.speakerPreparationRequiresLiveForegroundActivity` covers the pure foreground policy. This pass was source review only; it did not run a new CI job, Android instrumentation, ARM64 build or physical-device lifecycle test. Do not mark the corresponding runtime/device acceptance as complete.
- Remaining WP-C evidence: actual background/foreground transitions during eviction, encoder load, synchronous JNI extraction and encrypted save on ROG Phone 7; verify native cleanup/resource release and absence of plaintext residue under real device pressure.


## Speaker profile generation / recovery source audit — 2026-12-17

- Reviewed `VoiceProfileGenerationPolicy`, its JVM regression suite, and the `MainActivity` import, prepared-reference generation, embedding eligibility/read-back, invalidation, deletion and startup-recovery call paths.
- Confirmed source filenames are allowlisted by language and UUID shape before becoming paths; arbitrary preference values are rejected. Chinese and Italian profile state is keyed independently.
- Confirmed profile use fails closed during backup/restore recovery, invalidation or deletion; embedding eligibility requires existing encrypted prepared/embedding assets and matching nonblank generation IDs. Legacy 1.1 migration only occurs when timestamp ordering permits the embedding to be associated with the prepared reference; stale embeddings are rejected rather than revived.
- Confirmed import commits the new source pointer and invalidation gate together, then removes old derived assets; failed cleanup leaves the profile locked for startup recovery. Prepared audio uses inactive slots and generation metadata; embedding is encrypted/read-back verified before active pointer update, with previous pointer restoration on failed commit/verification. Profile deletion persists invalidation/delete-pending markers before file deletion and resumes cleanup on startup.
- Existing `VoiceProfileGenerationPolicyTest` covers generation mismatch, missing/blank metadata, invalidation/deletion gates, legacy timestamp migration, clone-only language requirements, path allowlisting and deletion recovery marker policy. Existing `VoiceSampleVaultInstrumentedTest` covers authenticated profile/asset AAD, tamper detection, atomic replacement, existing-target preservation, missing-key fail-closed behavior and concurrent key creation.
- No additional concrete source correctness defect established in this bounded pass. This was source review only; the instrumentation tests have not been executed on the current integrated candidate, and real process-death/restore failure injection plus ROG Phone 7 acceptance remain open.

## TTS clone-only synthesis / PCM / playback source audit — 2026-12-17

- Reviewed VoiceLanguageSegmenter and its JVM tests, SpeechSegmenter / SpeechSequenceGate tests, NativeTtsPcmDiagnostics and its JVM tests, the streaming/manual speakText call paths, playClonedAudio, and native_tts_jni.cpp.
- Confirmed mixed Chinese/Italian text is split into language-specific runs and each run requires its matching language-specific profile; multi-run playback fails closed if any configured language profile is missing. Single-language playback also requires the matching usable profile and loaded native runtime. No Android/system TTS fallback is invoked.
- Confirmed native TTS checks 192 finite embedding values, supported language codes, model readiness, generation cancellation, bounded frame count, truncation/EOS, decoded PCM duration and finite normalized samples. Temporary native vectors use scoped wiping; generated Java PCM and decrypted embeddings are cleared after playback/failure.
- Confirmed PCM diagnostics reject empty/silent, non-finite, out-of-range, wrong-rate and over-15-second samples. Playback uses a bounded scratch buffer, checks AudioTrack writes and playback-head completion, discards stale epochs/cancelled generations, and releases/recreates a failed AudioTrack rather than reporting false success.
- Confirmed a failed streaming segment aborts subsequent queued segments through SpeechSequenceGate; text response is not cancelled by speech failure. Manual mixed-language speech stops at the first failed segment and reports that speech is unavailable.
- Existing JVM tests cover language segmentation, sentence/chunk boundaries, sequence abort and PCM acceptance/rejection. No additional concrete source correctness defect established in this bounded pass.
- Evidence boundary: this is source/test-definition review only. Existing JVM tests were not rerun in this audit pass; no native ARM64 build, emulator AudioTrack execution, audible-quality check or ROG Phone 7 listening acceptance is claimed.
## Model download / integrity / interrupted recovery source audit — 2026-12-17

- Reviewed `OfflineAsrModelManager`, `VerifiedDirectoryPublisher`, `InterruptedModelInstallRecovery`, `ModelDownloadStoragePolicy`, `ModelInventoryPolicy`, `ModelIntegrityCache`, `TtsModelStore`, the current `MainActivity` DownloadManager reconciliation/enqueue/verification/delete paths, and the focused JVM tests.
- Whisper release resolution is pinned to the expected GitHub repository/tag and requires exactly one checksum manifest and archive asset. Asset sizes are bounded; download URLs must be HTTPS `github.com` release paths. The GitHub Release digest authenticates the checksum manifest; the manifest independently authenticates the archive; archive SHA-256 is checked before extraction.
- Whisper transfer supports strict HTTP 206 `Content-Range` resume, restarts from zero when a server ignores Range with HTTP 200, rejects malformed/mismatched ranges, oversized or short responses, and syncs downloaded bytes. Storage preflight reserves extraction space. Extraction accepts only required regular files, rejects duplicates, bounds each file and checks copied lengths.
- Whisper publication stages extracted files, hashes the three required files, writes verification metadata, preserves the previous directory until final installed verification succeeds, and rolls back on publication failure. Startup install recovery restores a previous directory after an interrupted rename and discards stale staging before a new install. Partial `.part` archives are intentionally retained for verified resume after process death; a persistent foreground WorkManager transfer is not implemented.
- ZONOS3 assets are pinned to an immutable upstream revision, exact byte counts and SHA-256 values. DownloadManager task IDs are persisted independently for backbone/decoder; startup and resume reconcile terminal states, preserve IDs on transient query failure, verify downloaded files before publishing verified state, and only load the native runtime when both assets validate. The two assets share the app-specific `voice_models` destination used by `TtsModelStore`.
- The MECT-B2 speaker encoder uses a persisted DownloadManager task ID, storage preflight, exact length and SHA-256 validation, and durable pending-language continuation so a verified download can resume the selected profile workflow after Activity/process recreation.
- Existing tests cover interrupted directory publication/recovery, rollback, model inventory precedence, TTS immutable asset metadata, integrity-cache invalidation by size/mtime, storage arithmetic, release-manifest parsing, content-range parsing and retry classification. This audit did not execute those tests or any real transfer.
- No additional production-code correctness defect was established in this source-only pass. Important unclosed evidence: actual large-file downloads on device/network, HTTP 200/206/ignored-Range and truncated/oversized response fault injection, DownloadManager completion/query races across process death, low-storage behavior, checksum mismatch/retry, and verified resume on ROG Phone 7. The existing model lifecycle architecture doc's statement that download edge-case test expansion remains outstanding still applies.
- No application source changed in this audit pass; no CI was launched. Do not mark the global model-download acceptance item complete from source review alone.

## Runtime load failure recovery audit — 2026-12-18

- User confirmed that model downloads are currently working normally in the app. Download continuation/WorkManager is therefore not a current user-reported blocker; do not expand 1.1.2 with a new persistent download subsystem absent a reproducible failure. Keep the existing download implementation and source-audit notes as background, not a release blocker.
- Re-read `DEVELOPMENT_RULES.md`, `V1_1_2_DEVELOPMENT_PLAN.md`, the frozen scope and current audit checklist. Deep performance tuning/model replacement remains post-integration scope; this batch is limited to failure-path correctness and resource-lease recovery.
- Reviewed `RuntimeResidencyPolicy`, `ModelPerformanceAdvisor`, `AppWorkGate`, `MainActivity.prepareRuntimeFor`, `loadLocalModelWithLease`, `loadNativeTtsModels`, `LocalModelEngine.load/tryLoad/unload/close`, `NativeVoiceEngine`, and native TTS load/unload mutex handling.
- Found a concrete chat-model load failure gap: `LocalModelEngine.tryLoad` previously closed a partially initialized GPU candidate only for `OutOfMemoryError` and ordinary `Exception`; a `LinkageError` could escape the worker. The outer `load` handler also did not catch `LinkageError`, so no terminal status callback was guaranteed. Since MainActivity releases the model-load `AppWorkGate` lease from that terminal callback, a native linkage failure could leave the UI loading state and heavyweight-work lease stranded.
- Fixed in `e72a9614168344adead0b29330d8736830b53517` and follow-up diagnostics commits `f77e11d966e42ea85d273a5673facebeaeb56dd7`, `a25ba9c28a955d80a03afffe61e93050d35792fd`, `8308b45f4dd2ffd594bebfc555bf749a4e3cd475`: always close a partially initialized candidate on any thrown failure; allow CPU fallback only for ordinary `Exception`; propagate fatal errors; catch `LinkageError` at the model-load boundary, clear partial model state and emit a terminal, sanitized user-facing error. The terminal callback allows MainActivity to release the existing lease.
- Added `ModelLoadFailurePolicyTest` for ordinary backend fallback, no fallback on linkage/OOM/fatal errors, actionable diagnostics, missing-message fallback and removal of private `/data/app` install paths. Added the test to the bounded focused CI selection.
- Exact source checkpoint: `b786ef7506d86fedb47e97a6be2733bd6f76714a`. Focused workflow Run `50180068466` was pending at documentation time; earlier intermediate runs were cancelled by subsequent PR-head updates and are not validation evidence. Verify the exact-head run before claiming a pass.
- Scope boundary: no download code changed; no model architecture, model artifact, GPU/CPU tuning, thread count or performance behavior changed. No APK, ARM64 native packaging, emulator instrumentation or physical-device acceptance is claimed.


## Whisper native-linkage failure recovery — 2026-12-18

- Exact source commit: `cc040b6e591ca8e40f0f55ac9aeadeeb43730e1b`.
- `MainActivity` offline ASR worker now catches `LinkageError` separately from ordinary `Exception` and posts an actionable terminal Whisper native-runtime failure state instead of leaving the UI at “recognizing”.
- The new catch remains inside the existing worker `try/finally`; the established PCM zeroing and offline-ASR lease release path is preserved.
- Exact-head focused CI Run `50190988993` passed. It ran the bounded JVM regressions and compiled Android instrumentation Kotlin sources; it did not execute instrumentation, build an APK, package ARM64 JNI or test a physical device.
- No change was made to model downloads, native model assets, decoder behavior or retry policy. User confirmed downloads are currently working.
- Remaining evidence: induce a native linkage failure on an Android build/device, verify the terminal UI state, resource release and successful subsequent retry. No such runtime/device test is claimed.


## Documentation consistency checkpoint — 2026-12-18

- Resolved an outdated conflict in `docs/TEST_ARCHITECTURE_V1_1_2.md`: its 2026-12-16 portable-report/export request contradicted the later frozen 1.1.2 scope and current Test Center acceptance contract.
- Current 1.1.2 behavior is in-app latest-run/per-case diagnostics only; TXT/JSON export, share sheet, document picker and report-generation workflow are out of scope.


## Independent bilingual Voice Center status checkpoint — 2026-12-18

- Application-source commit: `f50e4394804c637b577fa586fa03a1a384d2b630`.
- Chinese and Italian profile cards now each render their own live status text. The status helper takes an explicit language and preserves the existing imported-file, 16 kHz preparation, encrypted-key, 192-dimensional embedding, invalidation and TTS PCM validation details.
- The existing global Voice Center status line remains bound to the selected language for operation-level progress and feedback; it is not replaced by the two profile cards.
- Exact-head focused CI Run `50263083239` passed: bounded JVM regression tests, Android instrumentation Kotlin-source compilation and instrumentation shell-script syntax.
- Evidence boundary: no emulator instrumentation execution, screenshot/theme/TalkBack review, APK build, ARM64 native packaging or ROG Phone 7 acceptance is claimed. Verify both card states and accessibility announcements in the consolidated runtime pass.


## Exact-head Voice Center refresh validation — 2026-12-18

- Latest application-source commit: `c259df223a35fcdd747e01cc8fdd344a9d1baf65`.
- The Chinese and Italian profile cards refresh independently after stale PCM validation and the relevant profile state transitions; the selected-language global status line remains available for operation progress.
- Exact-head GitHub Actions Run [50265295408](https://github.com/bolo40130/ai/actions/runs/50265295408) completed successfully. The focused-tests job passed setup, instrumentation script syntax validation, bounded JVM regressions and Android instrumentation Kotlin-source compilation.
- This is not emulator instrumentation execution, APK packaging, ARM64 native packaging or ROG Phone 7 acceptance.
- Parallelization rule reconfirmed from `DEVELOPMENT_RULES.md` §2: independent source review, test-gap analysis, documentation review and native toolchain preparation may proceed in parallel when they do not write the same files or contend for the same resource. Shared `MainActivity.kt` edits remain serial; APK packaging waits for the coherent integration checkpoint.
- Specialist PRs #141, #142 and #143 are already merged into the 1.1.2 branch; do not reopen them as pending workstreams.
- Next: run independent bounded audits for (a) Test Center execution/history/cancellation, (b) provider routing and truthful telemetry, (c) screen-family UI/navigation/accessibility evidence, and (d) ARM64 native build readiness. Consolidate only concrete source defects; do not manufacture edits to replace missing emulator/device evidence.

## 2026-12-18 bounded Test Center, provider-routing and UI-runtime audit

- Rechecked the active stacked branch relationship: feat/v1.1.2-speaker-perf is 787 commits ahead of feat/v1.1.1-gemini-groq-router and 0 commits behind. PR #138 and PR #139 remain Open/Draft; #139 still depends on #138. Do not merge out of order or retarget to the older integration baseline.
- Re-read the current Test Center registry, orchestrator, evidence ledger, MainActivity runner wiring and focused CI workflow. The app attaches real runners for STORAGE-PERSISTENCE, ASR-MODEL-LOAD, TTS-NATIVE-PCM, SPEAKER-TTS-USABILITY, SPEAKER-IMPORT-READBACK, OCR-LOCAL-IMAGE, AI-T05, LOCAL-MODEL-LOAD, LOCAL-MODEL-INFERENCE and STABILITY-CANCELLATION. AI-T05 and LOCAL-MODEL-INFERENCE share one cached local generation so the same inference is not repeated in one suite.
- Confirmed the remaining full-suite cases are deliberately not auto-run: AI-T01–T04 require a separately selected provider and a second explicit confirmation; microphone, audible-quality, AudioTrack playback acceptance and backup/recovery remain user-led/physical-device checks. Missing runners remain NOT_TESTED. The orchestrator serializes cases, ignores duplicate/late callbacks, invalidates the active generation on cancellation, invokes runner cancellation and records the remaining cases as CANCELLED. No deterministic defect was found in this bounded source review.
- Rechecked provider routing and transport: Gemini remains primary; Groq is eligible only with its independent enablement, data consent, key and free-tier confirmation, and only as a configured fallback after Gemini quota/outage conditions. Image requests remain Gemini-only. Runtime failover is blocked after partial output and for image requests. API keys are sent in headers, not query strings/logs; the client does not retry automatically. No deterministic routing defect was found.
- UI/runtime evidence gap was made more precise. The existing instrumentation source contains a six-category Tool Center sizing test, but the current focused emulator script does not select it. The focused script currently selects cloud-settings navigation, chat message/composer touch targets and two learning-data regressions. It does not currently execute Voice Center bilingual status-card transitions, Test Center navigation/module selection/progress/cancel/history, theme variants, large-font/TalkBack checks or screenshot comparison. No emulator instrumentation execution is implied by source compilation.
- Native workflow readiness was rechecked: the workflow pins NDK 27.2.12479018, Rust 1.100.1, the ZONOS3 upstream revision and ARM64 target; native preparation and Gradle packaging are separated. It is intentionally not an automatic PR #139 build. The integrated ARM64 build remains a controlled integration/manual gate.
- Current application-source checkpoint remains c259df223a35fcdd747e01cc8fdd344a9d1baf65; exact-head focused Run 50265295408 succeeded for bounded JVM regressions, instrumentation Kotlin-source compilation and script syntax. This remains source/CI evidence only, not emulator execution, integrated APK, ARM64 packaging or ROG Phone 7 acceptance.
- No application source was changed in this audit pass because no deterministic source defect was established. Next bounded action: strengthen the emulator acceptance selection for the missing Tool Center / Voice Center / Test Center screen paths where safe, then close Stage 1 and Stage 2 gates on one coherent integration candidate. Keep MainActivity edits serial and avoid rerunning unchanged JVM suites.

## 2026-12-18 emulator acceptance coverage expansion

- Added two bounded Android instrumentation cases in `ToolsSettingsUiInstrumentedTest.kt`: Voice Center navigation verifies separate Chinese/Italian profile cards and polite live status regions; Test Center navigation verifies the single full-system entry, module selector, shared-history entry and AI module details while confirming cloud T01–T04 remain separately consent-gated.
- Expanded the focused emulator script to include the existing six-category Tool Center sizing test plus the new Voice Center and Test Center navigation tests. Existing cloud settings, chat touch-target and bounded learning-data checks remain selected.
- Instrumentation test source commit: `2eb5f71fdd8d1cdaa6cdb3d88fd63dc3201d4e27`; focused script commit: `b6c0abda29252c634ce28f3314166e89ff9c9468`.
- Exact-head focused validation Run `50267588931` was created for PR #139 and was pending at the latest status check. Do not count it as passed until its final conclusion and Gradle logs are checked. Even if source validation passes, this workflow compiles instrumentation sources and validates script syntax; it does not execute the emulator.
- These tests avoid starting the full Test Center suite or sending cloud requests. They are intended to improve the later controlled emulator gate without consuming provider quota or touching user learning data.
- Remaining: await exact-head CI; at the controlled integration checkpoint run the expanded focused emulator selection, then separately complete theme/font/TalkBack/screenshot and physical-device acceptance.
## 2026-12-18 latest focused UI gate correction and theme coverage

- Run `50267588931` completed successfully at the then-current focused-test source: bounded JVM regressions, instrumentation Kotlin-source compilation and script syntax all passed. It did not boot an emulator or execute instrumentation.
- Review of the new Test Center instrumentation found that case IDs such as `AI-T01` are embedded in longer evidence-row text. The accessibility-node helper initially used exact equality, which could not find these IDs. Updated it to substring matching in commit `11f4e145809a2c4913467eb2868a83bc1a8644fd`; this is a test-only correctness fix.
- Existing `AppDesignSystemInstrumentedTest` already covers Light/Dark semantic palettes, WCAG AA contrast checks and Follow system resolution. Added both tests to the focused emulator filter in commit `1c51bb765fa8c0ceeae8f917c4337cc15f729a95`, alongside the six-category Tool Center sizing, provider settings, bilingual Voice Center, Test Center navigation/module/history, chat touch targets and learning-data regressions.
- Exact-head Run `50268858419` for `11f4e14` was still running at the latest status check. New exact-head Run `50269032715` for `1c51bb7` was queued/pending behind it. Neither is counted as passed yet; inspect both final conclusions before closing this source-validation step.
- The expanded focused emulator filter is still only a script selection until the controlled integration workflow runs. The `android-build.yml` emulator job is intentionally restricted to manual dispatch or approved integration/release checkpoints; do not run it against the stacked feature branch and do not build APKs before Stage 1/2 gates.
- Remaining visual/device gates include actual emulator execution, screen screenshots in Light/Dark/Follow system, large-font and TalkBack inspection, keyboard/insets and navigation/task continuity, then ARM64 native build and ROG Phone 7 acceptance.
## 2026-12-18 CI queue status correction

- Run `50268858419` for source `11f4e145` remains In Progress in the bounded Gradle step at the latest poll; its syntax-validation step already succeeded. No final conclusion is available yet.
- Run `50269032715` for source `1c51bb7` was later reported Cancelled while queued behind the earlier run. The API response did not expose a cancellation reason. Do not treat it as a pass or failure of the Kotlin sources.
- Current branch HEAD is docs-only commit `5fa598ead5b262b2b6a391934180b2f2506effe6`; application/instrumentation source checkpoint remains `11f4e145` plus the focused script/theme-filter change `1c51bb7`. Documentation commits do not establish new application validation.
- The expanded emulator selection includes Light/Dark/Follow system tests, but these have not run on an emulator. Once the older focused source run completes, decide whether a fresh exact-head source-validation run is necessary; do not stack repeated Gradle runs while one is still active.
## 2026-12-18 focused source validation final result

- Run `50268858419` completed successfully for exact source `11f4e145809a2c4913467eb2868a83bc1a8644fd`. Job log confirms `:app:testDebugUnitTest` for the bounded selected regression classes, `:app:compileDebugAndroidTestKotlin`, and `BUILD SUCCESSFUL in 1m 57s`; its instrumentation script syntax step also passed.
- This successful run includes the new Voice Center and Test Center instrumentation source and the corrected substring-based accessibility helper. It does not include the later theme-test additions to the emulator filter and does not execute instrumentation on an emulator.
- Run `50269032715` for `1c51bb7` was Cancelled while queued; no source-test failure was reported. The only post-run script change was adding two existing `AppDesignSystemInstrumentedTest` methods to the focused filter. The exact filter/case selection was independently checked with `bash -n` and passed.
- Current docs HEAD has moved after these source changes. The current source/test evidence remains `11f4e14` (CI success); the later focused-filter-only commit `1c51bb7` has local shell-syntax evidence but no new GitHub Gradle run. No emulator execution, APK, ARM64 build or ROG Phone 7 acceptance is implied.

## 2026-12-18 latest exact PR-head validation refresh

- Current branch / PR #139 HEAD: `be4190174b3361a5894bf1bce6b99cf843009a1b`; this is a documentation-only descendant of exact CI-tested PR HEAD `4d2b278cb2e2ef5893c53863f1217951be6fefbb`. PR #139 remains Open/Draft/unmerged and PR #138 remains Open/Draft/unmerged. The stacked dependency is unchanged: #138 → #139.
- Latest focused CI [Run 50278011006](https://github.com/bolo40130/ai/actions/runs/50278011006) completed successfully on exact PR HEAD `4d2b278`. Job `focused-tests` passed the bounded selected JVM regressions, `:app:compileDebugAndroidTestKotlin`, and instrumentation script `bash -n` syntax validation.
- Latest app/test source checkpoint remains `11f4e145`; the focused instrumentation selection script is at `1c51bb7`. Run `50269032715` for the script-filter commit was cancelled with no jobs; the later PR-head run `50278011006` revalidated script syntax and test-source compilation. Neither run executed the emulator test cases.
- Source review of Test Center confirms one serial orchestrator, explicit cloud consent gating, physical-device cases marked for manual checks, and missing runners reported as `NOT_TESTED`. Existing runner coverage is partial; the unimplemented cases must remain visibly NOT_TESTED rather than being represented as passed.
- Remaining Stage 1/2 blockers are unchanged: full runner-to-case evidence/behavior checks, current UI screen-family runtime and screenshot review, Light/Dark/Follow system emulator execution, large-font/TalkBack, keyboard/insets, back navigation/task continuity, and actual emulator instrumentation.
- No APK build, native packaging, merge or device acceptance was performed in this checkpoint.


## 2026-12-18 exact-head source validation and dependency audit

- Live PR metadata rechecked: PR #139 remains Open/Draft/unmerged at HEAD `c177d24ce2f1ced140d4633286289e30deb5f1f7`, based on `feat/v1.1.1-gemini-groq-router`; PR #138 remains Open/Draft/unmerged at dependency HEAD `d1c27af8a6dd62460fc85f9629d2921a8fbda780`, based on `integration/v1.1-final`. Preserve the #138 → #139 order.
- Exact current PR #139 HEAD Run [50279668673](https://github.com/bolo40130/ai/actions/runs/50279668673) completed successfully. Job `focused-tests` passed instrumentation-script `bash -n`, bounded JVM regressions (including `VoiceAudioPreprocessorTest`, speaker/profile, Test Center, routing and recovery selections) and `:app:compileDebugAndroidTestKotlin`.
- The workflow did **not** boot an emulator or execute instrumentation cases; it did not assemble a standard APK or package the ARM64 native library. Do not classify it as UI runtime, emulator, APK or device acceptance.
- The current PR #139 HEAD is five documentation-only commits beyond exact previously tested HEAD `4d2b278`; the compare confirms no application/test source changed in those five commits. The current run independently validates the exact current HEAD and current focused-test workflow.
- Bounded speaker-preprocessing source/test review: JVM tests cover PCM16/PCM_FLOAT/PCM8 conversion and stereo downmix, non-finite float rejection, unsupported encoding and incomplete-frame rejection, decoded-size limits, 16-kHz/44.1-kHz resampler passband/alias behavior, same-rate identity, short input and sample-quality boundaries. The production pipeline still relies on Android MediaCodec and file-level WAV generation; those device/runtime paths are not proven by these JVM tests. Keep MediaCodec format compatibility, malformed/truncated source handling, actual prepared-WAV inspection and cleanup under the consolidated Android acceptance gate; do not duplicate already-passing JVM cases without a source change.
- Dependency blocker: PR #138's current head `d1c27af` is 66 commits ahead of the last explicitly documented successful validation checkpoint `d1bbfc0`. The current head includes later provider-settings/MainActivity and policy changes; the only runs returned for the current PR head are the earlier Cloud AI and ARM64 runs associated with the older checkpoint. Treat PR #138 current-head validation as **not established** until its latest source is validated. Its own description also states that real Gemini/Groq smoke tests have not been run and require the user's API keys and explicit confirmation; do not trigger billable provider calls without that consent.
- No source defect was established in this bounded preprocessing review. No source change, merge, performance branch, APK build, signing or publication was performed.
- Next: obtain exact-current-head validation for PR #138 (including the post-`d1bbfc0` provider/settings changes); continue only concrete Stage 1/2 gaps on #139; then run the expanded focused emulator selection and actual screen-family/theme/accessibility review at the controlled integration candidate. Keep user-led cloud/device acceptance explicitly gated.


## Documentation synchronization after the 2026-12-18 audit

- The exact-head audit above was recorded in handoff commit `fef5c2ea4f00ac043572ed3d073567e61779ec82` and checklist commit `ccede50527a9418489158ffea2970611596c640e`.
- Current branch HEAD is now `ccede50527a9418489158ffea2970611596c640e`; the two documentation updates are present. No application or instrumentation source changed after the validated PR #139 source/test checkpoint, so Run `50279668673` remains reusable for unchanged source/test inputs.
- PR #139 remains Open/Draft/unmerged and stacked on PR #138. Do not treat this documentation-only head movement as a new application validation or as a release-gate pass.


## 2026-12-18 stacked PR dependency refresh after cloud failover audit

- Upstream PR #138 advanced from `d1c27af8a6dd62460fc85f9629d2921a8fbda780` to `1324f2db32a29fbcbafc4bcdfc47812c53befeef` with a bounded Gemini-to-Groq failover eligibility fix and regression test source. The upstream fix allows Groq only for provider quota, HTTP 5xx or transient socket/DNS/connectivity failures; invalid credentials, permission/client/model errors, malformed output and TLS trust failures do not qualify.
- PR #139 still reports base SHA `d1c27af` and head SHA `83acb169548d4d37eb65d1ae186eb0e1e1566e5b`; comparison shows the head is 7 commits behind the advanced upstream branch and the PR is currently not mergeable. The upstream code fix is **not yet part of PR #139's tree** and must not be reported as integrated or validated there.
- Exact PR #139 head Run [50280463954](https://github.com/bolo40130/ai/actions/runs/50280463954) completed successfully. Its bounded JVM suite and Android instrumentation Kotlin-source compilation passed; log confirms `:app:testDebugUnitTest`, `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin` and `BUILD SUCCESSFUL`. It did not run emulator instrumentation or create an APK/native package.
- Next dependency-safe action: validate the new upstream PR #138 source/test changes. Once PR #138 is accepted/merged, synchronize PR #139 onto the exact new base, serially reconcile the shared `MainActivity.kt` change, then run focused source checks before considering further integration. Do not force-update or merge the stacked branch while the upstream validation gate is open.
- No cloud provider request, merge, APK build, signing, performance branch or device acceptance was performed.


## 2026-12-18 upstream workflow guard and in-flight native build note

- Upstream PR #138 current HEAD advanced to `5e7221fddfe816fcd5a719aaa3ff49e6d20abd7c`. It includes the typed Gemini failover eligibility fix, regression tests and workflow changes that remove APK assembly from automatic Cloud AI PR validation and require explicit stable-branch `workflow_dispatch` for future native APK packaging.
- PR #139 still uses base SHA `d1c27af8a6dd62460fc85f9629d2921a8fbda780`; the upstream source fix/workflow guard are not yet in its tree. Preserve the stacked dependency and do not merge or force-update while PR #138 validation is unresolved.
- A native PR workflow run `50281384529` was started before the workflow guard was committed. It completed native preparation and is currently executing the native-enabled ARM64 Debug APK Gradle step. The connected GitHub controls in this session do not expose a workflow-cancel operation. Do not treat any resulting artifact as a release candidate or as authorized user acceptance; the new workflow prevents future automatic PR APK builds.
- The standard APK validation run `50281384559` was cancelled. The updated Cloud AI workflow now runs source/unit validation only; the updated native workflow requires an explicit dispatch against `integration/v1.1-final`.
- User's sequencing remains unchanged: complete 1.1.2 integration, pause for confirmation, then performance feasibility/optimization, and only after that separate authorization may any APK be built.


## 2026-12-18 latest upstream source checkpoint

- Upstream PR #138 advanced again to `332f5f58f460aeaf1e1eeb2b10cd50419d514be4`. Its current source includes the guarded Gemini-to-Groq fallback classifier and regression cases for client/auth/model errors, quota, HTTP 5xx and socket timeout. Its workflow changes keep automatic PR validation source-only and reserve native APK packaging for explicit stable-branch dispatch.
- No exact-current-head CI result is available yet for the upstream changes. The older PR #139 Run 50280463954 remains valid only for the unchanged PR #139 source/test checkpoint; it does not validate the upstream fix.
- PR #139 still has base SHA `d1c27af` and is not mergeable against the advanced PR #138 head. Do not merge; synchronize only after upstream validation/acceptance and resolve shared MainActivity changes serially.
- Pre-existing native run `50281384529` is still in the native-enabled APK Gradle step under the old workflow policy. Treat this as an unintended in-flight build, not a release artifact; the updated workflow prevents future automatic PR packaging.


## 2026-12-18 final workflow guard and historical artifact status

- Upstream PR #138 latest source/docs HEAD is now `d500b00b178aa25149d96e662e94a4ca7dc2d641`. The current branch contains the Gemini failover eligibility fix, its HTTP/quota/socket regression cases, and a single-flight/lifecycle-safe real-provider test screen. Exact-current-head CI has not yet been returned.
- The old pre-guard native workflow Run `50281384529` completed and uploaded artifact `personal-ai-native-tts-debug-apk` (ID `17220336016`). It predates the final lifecycle-safe provider-test and socket-timeout test changes, and it was produced by the previous automatic PR workflow condition. It is not the authorized post-performance release APK and must not be used for final user acceptance.
- After the workflow guard, Run `50282071889` skipped both native preparation and APK packaging on the PR event. Automatic Cloud AI PR validation no longer assembles APKs; the pending follow-up validation run was cancelled during workflow update churn, not reported as a test failure.
- Future native APK packaging requires explicit `workflow_dispatch` against `integration/v1.1-final`. User's order remains: 1.1.2 integration → pause and ask → performance feasibility/optimization → separate APK authorization.
- PR #139 still uses base SHA `d1c27af` and is not mergeable against the advanced upstream branch. The upstream changes are not part of this PR's tree yet; keep #139 open/draft and synchronize only after PR #138 current-head validation and acceptance.


## 2026-12-18 final provider-settings hardening checkpoint

- Upstream PR #138 advanced to `6d5cdc2e5c5bb283c3bc1ffe4098205e4a21ee0b`. Since the previous checkpoint it adds a single-flight/lifecycle-safe provider smoke-test screen (one test at a time, both test buttons disabled during execution, client cancelled on Activity destruction) and clearer UI disclosure that invalid credentials/permissions/model/request errors are not sent to Groq.
- The current upstream source also contains typed fallback eligibility for quota/HTTP 5xx/transient socket/DNS/connectivity errors, excludes TLS trust failures, and includes JVM test source for HTTP status/quota/socket-timeout classification.
- Exact-current-head CI is still not available. Do not mark the latest provider settings/test changes as CI-passed until the focused source/JVM workflow logs are available.
- Historical native APK artifact from Run 50281384529 remains explicitly non-release/non-acceptance; the updated native workflow was observed skipping both jobs on PR Run 50282071889.
- PR #139 remains stacked on old base SHA `d1c27af` and not mergeable against the advanced PR #138 branch. No source from this upstream fix has been synchronized into PR #139 yet.


## 2026-12-18 latest upstream quota-pause guard

- Upstream PR #138 current HEAD is `e05bd17a5b68aa243a32b791fb985f0d8d5a983c`. Its provider settings now also prevent the real-model smoke-test button from bypassing a persisted quota pause: the affected button stays disabled until the user explicitly confirms local quota recovery, and quota is rechecked when a previously opened confirmation is accepted.
- The current exact-head PR #138 focused validation attempt Run `50282458154` was cancelled during a subsequent branch update; no test failure was reported. No completed CI run yet validates the quota-pause guard and latest lifecycle changes.
- PR #138 remains Open/Draft and mergeable against `integration/v1.1-final`; PR #139 remains Open/Draft, base SHA `d1c27af`, and not mergeable against the advanced upstream branch. Keep the stack order and do not merge.
- The updated workflows remain source-only for automatic PR validation and skip native APK preparation/packaging on PR events. The one earlier pre-guard APK artifact is documented as non-release and not authorized for user acceptance.


## 2026-12-18 upstream dependency validation and sync assessment

- Upstream PR #138 branch `feat/v1.1.1-gemini-groq-router` now points to `387511a78e1f3aea995f9270fd5a885a86ac3e0c`. Its application-source checkpoint `e05bd17a5b68aa243a32b791fb985f0d8d5a983c` passed exact-head Run [50282668119](https://github.com/bolo40130/ai/actions/runs/50282668119): `testDebugUnitTest`, `compileDebugKotlin`, and `compileDebugAndroidTestKotlin`; Gradle reported `BUILD SUCCESSFUL`. The two commits after the validated source SHA update only PR #138 documentation/checklist evidence.
- PR #138 remains Open / Draft / unmerged. No live Gemini/Groq requests, emulator instrumentation, APK assembly, ARM64 native packaging or device acceptance occurred.
- PR #139 remains Open / Draft / unmerged at HEAD `a0deab71968b6603558c61b0fe9ad4de4007c234`; its recorded base SHA is still `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. The upstream branch has advanced 24 commits from that base (compare: `d1c27af...387511a`).
- PR #139's app/test source checkpoint is `83acb169548d4d37eb65d1ae186eb0e1e1566e5b`; Run [50280463954](https://github.com/bolo40130/ai/actions/runs/50280463954) passed its bounded JVM tests, main Kotlin compilation and instrumentation Kotlin-source compilation. The seven commits from that source checkpoint to current PR HEAD `a0deab7` are documentation-only; no repeat of the unchanged source suite is required.
- The 24 upstream commits change eight paths relative to the old base. Three source files overlap the 1.1.2 branch: `MainActivity.kt`, `CloudTutorProviderClient.kt`, and `CloudProviderSettingsActivity.kt`; the cloud client test and two workflow files also need to be carried forward. The current 1.1.2 tree still has the old `CloudProviderFailure` shape and does not contain `fallbackEligible`; do not claim the new failover privacy guard is present in PR #139.
- Merge-base comparison confirms this is a real source reconciliation task, not just stale PR metadata. Preserve the 1.1.2 feature behavior, bring forward the #138 provider eligibility/single-flight/quota fixes, and resolve shared files serially. Do not overwrite the 1.1.2 MainActivity with the #138 version.
- Stage 1/2 runtime and UI gates remain open. No source merge or APK build is authorized by this dependency validation alone. After all Stage 1/2 gates pass, integration order remains #138 then #139; after integration, record the exact SHA and pause for the user's confirmation.


## 2026-12-18 follow-up upstream policy alignment

- PR #138 now has a follow-up source/test delta at `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f`: HTTP 408 and 425 are explicitly classified as transient failover-eligible responses, preserving the existing 1.1.2 `CloudProviderFailoverPolicy` behavior while retaining the typed `fallbackEligible` gate.
- New deterministic cases were added to `CloudTutorProviderClientTest`. The preceding Run `50282668119` passed at `e05bd17a` but predates this delta; no workflow run has yet been returned for `b7d9c0d`.
- PR #139 remains based on `d1c27af` and does not contain the new classifier. Its source checkpoint `83acb169` remains separately validated by Run `50280463954`.
- Do not synchronize/merge until the new #138 validation is available and the Stage 1/2 gates are complete. No APK or device acceptance is implied.


## 2026-12-18 router reconciliation implementation note

- When the #138 dependency is synchronized, preserve the 1.1.2 `CloudProviderFailoverPolicy` abstraction rather than replacing the entire 1.1.2 chat dispatcher with the upstream MainActivity implementation.
- Carry `CloudProviderFailure.fallbackEligible` and the transport classifier (HTTP 408/425/429, HTTP 5xx, explicit quota details, transient socket/DNS/connectivity; TLS/auth/permission/model/client failures excluded) into the 1.1.2 client model.
- Adapt `CloudProviderFailoverPolicy.mayFailoverToGroq` to require `failure.fallbackEligible` in addition to its existing Gemini-only, no-partial-output and no-image guards. Keep `geminiFailoverAllowed` one-shot state in MainActivity or equivalent; do not duplicate status-code policy in the Activity.
- Retain 1.1.2's current Test Center, voice, task lifecycle, and response telemetry behavior in MainActivity. Resolve only the overlapping router callback/eligibility sections serially, then run focused client/policy/router JVM tests and Kotlin compilation.



## 2026-12-18 latest upstream exact-source validation and dependency refresh

- PR #138 current branch HEAD is `c0756cdb74b7398dd92f2cabb8979a6ef960dd92`. Its source/test parent checkpoint `b7d9c0d7a4d6c2c2073d53ed80f072d0a183488f` adds typed failover eligibility for HTTP 408/425/429, HTTP 5xx, explicit quota details and transient network exceptions; TLS/auth/permission/model/client failures remain excluded. The current HEAD commit `c0756cdb` is documentation-only after that source/test checkpoint.
- Cloud AI PR validation Run [50288632940](https://github.com/bolo40130/ai/actions/runs/50288632940) is completed/success for exact PR head `c0756cdb`. Its checked-out PR merge ref contains the `b7d9c0d` source/test checkpoint. Logs confirm `:app:compileDebugKotlin`, `:app:compileDebugAndroidTestKotlin`, `:app:testDebugUnitTest`, and `BUILD SUCCESSFUL`. Gradle invocation contains no APK assembly task; artifact `17222462391` is `cloud-ai-pr-test-results` (JVM XML only). The workflow step label still says APK publication but is stale/misleading.
- The earlier Run `50288184503` ended with overall conclusion `cancelled`, although its Gradle step completed successfully and uploaded JVM XML. Do not count that workflow as a green run; Run `50288632940` is the completed successful validation.
- Native workflow for the current upstream head was skipped; no APK/native packaging was produced by this validation.
- PR #139 remains Open/Draft/unmerged at `a6ebe23f724393a3860f9e0780699174a3cc4f30`. Current compare from upstream `feat/v1.1.1-gemini-groq-router` to this branch reports 826 commits ahead / 30 behind, diverged, with merge base still `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. This is not a clean fast-forward; perform an explicit, reviewed dependency merge/reconciliation.
- Source comparison confirms #139's `CloudTutorProviderClient.kt` still has the old `CloudProviderFailure` shape and no `fallbackEligible`; #139's `CloudProviderSettingsActivity.kt` lacks the upstream single-flight/lifecycle-safe test guard. The upstream branch adds the typed field/classifier and settings lifecycle/quota protections. The 1.1.2 `CloudProviderFailoverPolicy` is its own abstraction and must be preserved/adapted, not replaced wholesale.
- Three shared source paths require serial reconciliation: `MainActivity.kt`, `CloudTutorProviderClient.kt`, `CloudProviderSettingsActivity.kt`. Preserve the 1.1.2 Test Center, voice, task lifecycle and telemetry behavior; carry upstream failover eligibility, 408/425 compatibility, one-shot Groq gate, provider smoke-test single-flight/lifecycle and quota pause protections.
- Stage 1/2 emulator instrumentation execution, screenshots/theme/font/TalkBack/keyboard/navigation/task-continuity acceptance remain open. No live cloud-provider tests, APK build, ARM64 packaging, merge or ROG Phone 7 acceptance is established.
- Continue with documentation/source review and focused serial reconciliation planning only. Do not merge until Stage 1/2 gates pass. After ordered #138 then #139 integration, record exact SHA and pause for user confirmation; do not build APK or create the performance branch before that confirmation.



## 2026-12-18 typed failover reconciliation — source changes

- Ported the upstream `CloudTutorProviderClient` typed failure classification into 1.1.2 without replacing 1.1.2 routing architecture. `CloudProviderFailure.fallbackEligible` defaults false; quota/temporary outage HTTP 408/425/429/5xx and transient socket/DNS/connect exceptions are explicitly eligible; TLS, authentication, permission, model/client and other non-transient failures remain ineligible.
- Ported the upstream focused `CloudTutorProviderClientTest` additions, retaining the existing 1.1.2 quota single-request and no-synthetic-cancellation coverage. New cases cover HTTP 400/401/403/404 rejection, 408/425/429/500/503 and quota-detail acceptance, plus SocketTimeout eligibility.
- Adapted 1.1.2 `CloudProviderFailoverPolicy` to require `failure.fallbackEligible` rather than independently inferring eligibility from status codes. Updated policy tests to prove an HTTP 503 status alone is insufficient without the typed classifier flag.
- Updated MainActivity's existing 1.1.2 Gemini failover token to `compareAndSet(true, false)`, so eligibility is consumed once when the fallback attempt begins. Preserved the existing 1.1.2 `TutorPromptPolicy`, image guard, local-Qwen fallback and Test Center wiring.
- Commits: `33a1b09` client classifier; `62f2a95` client regression tests; `30fa0b6` policy adapter; `c88c4fc` policy tests; `06c667a` one-shot MainActivity gate.
- Current PR #139 HEAD: `06c667adf9b1c8f262e8dfb9c7e91076b6dd243d`. No workflow run was returned for this commit via push or pull_request event at the time of this checkpoint. These changes are source-only until focused JVM tests and Kotlin compilation pass.
- Remaining upstream reconciliation: `CloudProviderSettingsActivity.kt` single-flight, quota-pause test guard, lifecycle cancellation and button-state restoration. Port these into 1.1.2 while preserving its additional local-Qwen fallback controls and free-tier consent. Then run focused tests and Android source compilation.
- PR #139 still diverges from PR #138; no branch merge/rebase, PR merge, APK build, native packaging or performance branch creation has occurred.



## 2026-12-18 provider-settings lifecycle reconciliation — source only

- Provider-settings source commit: `93f62adffc4a2dd88fd6b44a41daa8c163a89f2c`. After the follow-up handoff/checklist documentation commits, current PR #139 HEAD is `17bce0ef6348a1a609aed8ec4e65d1219b56b037`. The updated settings file blob is `5bfb1befa2c2a359f0d0bcfbedaf9ce0fe9bb32b`.
- Adapted the upstream provider-test single-flight and lifecycle protections into the 1.1.2 `CloudProviderSettingsActivity.kt` without replacing the 1.1.2 local-Qwen fallback controls, free-tier confirmation controls or provider data-disclosure copy.
- Both provider test buttons are tracked and disabled during an active test. A second test is rejected; quota-paused providers cannot be tested until the user clears the local pause.
- The positive confirmation action re-reads the current API key and revalidates consent, free-tier confirmation and quota state immediately before sending. This prevents a stale confirmation dialog from bypassing a subsequently withdrawn authorization or quota pause.
- Completion/error/cancellation callbacks are guarded by active-client identity and Activity lifecycle state. A single settled path closes the client and restores eligible buttons; `onDestroy` cancels/closes an active client.
- This is source-only. The GitHub Actions lookup returned no pull_request or push run for exact source SHA `93f62ad`. The available GitHub connector exposes no workflow-dispatch action, so no CI run was manually dispatched. Do not mark compile/JVM tests passed.
- PR #139 remains Open/Draft/unmerged and currently reports mergeable=false. PR #138 remains Open/Draft/unmerged. Latest compare of #139 against its upstream branch is diverged: 838 ahead / 30 behind, merge base `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. No merge/rebase has been attempted.
- Next: trigger the existing focused PR validation through a normal GitHub PR synchronize event or an authorized repository workflow dispatch; inspect the exact run SHA and run the bounded JVM suite plus Kotlin source compilation. Do not build an APK, native package, sign, release, create the performance branch or merge before Stage 1/2 gates and the user's explicit authorization sequence.

## 2026-12-18 stacked-branch workflow safety and validation checkpoint

- Reviewed the 30 upstream commits missing from the 1.1.2 branch. They touch eight paths total: two workflow files, three provider/router source files, one provider client test file, and two upstream documentation/checklist files. The 1.1.2 branch remains genuinely diverged; do not merge or force-update it.
- Exact file comparison confirms `CloudTutorProviderClient.kt` and `CloudTutorProviderClientTest.kt` are byte-for-byte identical to the current upstream branch. `MainActivity.kt` and `CloudProviderSettingsActivity.kt` intentionally retain 1.1.2-specific Test Center, voice, local-Qwen, disclosure and free-tier behavior; do not replace either file wholesale.
- Updated `.github/workflows/cloud-ai-pr-validation.yml` at commit `c04aa3e21d5f76836e67fd35a59111ec7afaac24`: PR #139 and feature-branch source changes now run only `testDebugUnitTest`, `compileDebugKotlin`, and `compileDebugAndroidTestKotlin`; the workflow uploads JVM XML only. It does not assemble standard or Android-test APKs.
- Hardened `.github/workflows/android-native-jni.yml` at commit `4abfd710d5e44139db72da45a4eb65e676f7c0e3`: native APK preparation and packaging now require a manual `workflow_dispatch` on `integration/v1.1-final` with the required boolean input `authorize_native_apk=true`. Push and pull-request events no longer start this APK workflow. This guard does not itself authorize a build; the user must separately authorize the dispatch after the performance stage.
- Source-only validation Run [50354265566](https://github.com/bolo40130/ai/actions/runs/50354265566) was created for exact workflow/source checkpoint `c04aa3e21d5f76836e67fd35a59111ec7afaac24`; status was in progress at this handoff update. Confirm its final conclusion before marking tests passed.
- Current PR #139 remains Open/Draft/unmerged and mergeable=false. It remains 842 commits ahead / 30 behind upstream, merge base `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. Stage 1/2 runtime and visual acceptance are still open. No merge, APK build, native packaging, signing, release or performance branch creation has occurred.

- Additional APK safeguard, commit `72a26184d76172f5a828b16c258bb9fcf97a6316`: `.github/workflows/android-build.yml` now requires manual `workflow_dispatch` on `integration/v1.1-final` with `authorize_android_validation=true` for both standard APK creation and emulator execution. Automatic push and PR-merge triggers were removed. Both standard and native APK workflows are fail-closed until the post-performance authorization stage.

- Source-only validation Run `50354265566` completed successfully for checkpoint `c04aa3e21d5f76836e67fd35a59111ec7afaac24`: `testDebugUnitTest`, `compileDebugKotlin`, and `compileDebugAndroidTestKotlin` all passed; only JVM XML reports were uploaded. This does not cover subsequent scheduler changes or emulator/device acceptance.
- Test Center scheduler hardening: `TestCenterOrchestrator.executeRunner` now catches `Exception`, not `Throwable`, so fatal JVM/ART errors are not converted into ordinary test failures. Regression test `fatalErrorFromRunnerIsNotConvertedIntoAnOrdinaryFailedCase` added. Source commit `ed3f3697c01d6544c65ffe4e339b2684cf5728be`; test commit/current head `a370262a475c5aa237b771cb5e78fc2efea401f9`.
- New source-only validation Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) is running against exact head `a370262a475c5aa237b771cb5e78fc2efea401f9`; do not mark this scheduler change validated until the run concludes successfully.

- Reconciled the stacked branch ancestry with a non-force two-parent merge commit `c42f0a73bb388778cb46b38ecf502353641c977a`: first parent is feature checkpoint `036fd6163a65409f9dfb5e22caee08f0d87046b4`, second parent is current upstream PR #138 head `c0756cdb74b7398dd92f2cabb8979a6ef960dd92`. The branch tree preserves the stricter 1.1.2 workflow guards and source-specific implementation; imported current upstream `FINAL_AUDIT_CHECKLIST.md` and `V1_1_1_DEVELOPMENT_PLAN.md` blobs. Verified the upstream client/test files were identical, and the settings/MainActivity 1.1.2 variants contain the upstream lifecycle/failover behavior plus 1.1.2 additions.
- After reconciliation, PR #139 is GitHub-mergeable and compare is ahead 852 / behind 0, merge base `c0756cdb74b7398dd92f2cabb8979a6ef960dd92`. It remains Draft and unmerged; do not merge until Stage 1/2 runtime/visual evidence is complete.
- Scheduler validation Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) is still running against source/test checkpoint `a370262a475c5aa237b771cb5e78fc2efea401f9`; the later merge commit contains no source/test changes. Confirm final conclusion before marking scheduler fix passed.

- Test Center cancellation cleanup hardening: `cancel()` now catches only ordinary `Exception` from the runner hook and schedules `finishCancelledRemainder()` in `finally`, so fatal errors propagate without skipping cancellation finalization. Added tests for ordinary cancellation exceptions and fatal error propagation after finalization. Source commit `ec7d3c7955ba6b311de89c2a8850acfad2e2a5bc`; test/current code checkpoint `62fd997f0261821e77c9f461c34c06390ca0ca0c`.
- Earlier scheduler validation Run [50369314715](https://github.com/bolo40130/ai/actions/runs/50369314715) was cancelled by the workflow's `cancel-in-progress` concurrency policy when a newer source commit arrived; it is not a pass. Run [50369746249](https://github.com/bolo40130/ai/actions/runs/50369746249) is queued for the latest source/test checkpoint `62fd997f0261821e77c9f461c34c06390ca0ca0c`; await its final result.


## 8. Current authorized performance workstream

Read `PERFORMANCE_OPTIMIZATION_PLAN.md` for the detailed four-stage plan and measurable exit gates.

### User-confirmed priority order
1. Stage 0 baseline measurement and observability.
2. Stage 1 Qualcomm QNN/HTP NPU-first Qwen3 inference, with GPU then CPU fallback.
3. Stage 2 measure and optimize the existing streamed sentence-level TTS pipeline.
4. Stage 3 incremental Whisper Tiny chunk recognition and safe overlap with prompt/context preparation.

### Source facts verified at the performance branch base
- `LocalModelEngine.kt`: backend state is currently a Boolean; load path tries GPU and then CPU. Existing performance metrics count callback chunks/characters, not true tokenizer tokens.
- `ModelLoadFailurePolicy.kt`: current fallback predicate is GPU-to-CPU and must be generalized without masking fatal runtime/linkage errors or OOM.
- `ModelPerformanceAdvisor.kt`: memory and thermal gates exist, but the current policy can permit chat + ASR + TTS residency in some conditions; reconcile this with the approved two-heavy-runtime limit.
- `SpeechSegmenter.kt`: safe streaming sentence boundaries already exist. Preserve unless measurements demonstrate a concrete defect.
- `OfflineWhisperEngine.kt`: currently accepts a complete recording, computes VAD ranges and decodes serially. Incremental recorder-to-ASR delivery is not yet implemented.
- No current baseline benchmark values are established in this branch.

### Work completed
- Created the isolated branch from exact integration SHA `d5bdc37bc00ba485c14b9090f6387958ff09e4ea`.
- Added `PERFORMANCE_OPTIMIZATION_PLAN.md` at commit `f31ce2584a922565bec4b059e174b13616f34aa9`; recorded exact app dependency/model revision and Qualcomm NPU correctness blocker at `5af62d75f17689cdd085c65fb094a3443f44a4ed`.
- No application source changes, tests, APK builds, device installs or performance measurements have been performed in this workstream yet.

### Next bounded batch
Continue the bounded Stage 0 observability design and investigate a supported Qwen3-0.6B SM8550 model/runtime pairing. Current public evidence reports Qwen3 NPU output corruption on SM8550; related KV-cache fix was verified on SM8850 only. Do not add a one-line NPU backend switch to the current generic model. Device baseline remains pending until an explicitly authorized test build/device run is available.

### Authorization boundaries
- The user authorized creation and development of this isolated performance branch.
- This does **not** authorize APK builds, signing, publishing or device-install packages.
- No PR or merge to `integration/v1.1-final` or 1.1.3 without a later user decision.
- Keep Qwen3 0.6B as the fast resident tier; do not make three complete model runtimes resident by default.
