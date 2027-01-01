# AI Italian Learning App 1.1.3 — Content, Policy and Layout Plan

Status: planning record for the 1.1.3 product expansion, built on the stable local-offline performance baseline (`perf/local-offline-voice-v1`). This document defines the 1.1.3 delivery boundary for the learning-content and policy layer only.

## 1. Release objective

Deliver a software-only 1.1.3 expansion on top of the already-frozen performance baseline: additional CEFR-aligned curriculum units, supporting vocabulary cards, a pure-JVM missed-question remediation policy, and a view-independent dashboard layout/state policy.

All new logic runs on the plain JVM and is verified by local JUnit4 unit tests. Native runtime, Android Views, widgets, screens, voice profiles and on-device wiring are added in a later device-only step; this package contains no new runtime or model behavior.

## 2. Work packages

### WP-A. Curriculum expansion (`ItalianCurriculum.kt`)

- Append one new unit per existing CEFR level: `a1_u9`, `a2_u9`, `b1_u9`, `b2_u9`, placed immediately after that level's existing `u8` unit so the level progression and mastery prefix chain stay intact.
- Each lesson keeps the existing `lesson(...)` / `q(...)` helper contract: level-appropriate objectives, grammar focus, vocabulary list, patterns, teaching prompt, and three original quiz questions with explanations.
- Themes extend the existing restaurant/service/work scenario pack: table-side service, service-flow recovery, customer needs and dietary communication, and formal operations coordination.
- All Italian and Chinese content is original; topic, scene and grammar labels may follow general textbook patterns, but no protected dialogue, subtitle or audio text is copied.

### WP-B. Vocabulary expansion (`VocabularyCatalog.kt`)

- Add supporting entries through the existing `word(...)` helper only; helper signature and existing entries are unchanged.
- Per-level frequency ranks continue after the current maximum (A1 171, A2 167, B1 138, B2 135). Card IDs keep the `cefr_${level.name}_${italian slug}${idSuffix}` scheme; senses that must stay separate keep an explicit `idSuffix`, matching the existing `tempo_weather` convention.
- Every new card carries the same default review fields as existing entries: `createdAt = 0L`, `dueAt = 0L`, `intervalDays = 0`, `repetitions = 0`, `lapses = 0`, `easeFactor = 2.5`, `isCatalogEntry = true`.
- Existing learner review history, card IDs and migration mapping are preserved unchanged; additions are purely additive.

### WP-C. Teaching depth, remediation and spaced review

- Existing policies reviewed: `ItalianLessonTeachingPlan.kt` (stage plan and stage-progress ordering), `ItalianLearningPolicy.kt` (prompt-level teaching rules), `ItalianCourseQuizMistakePolicy.kt` (wrong-answer eligibility and retention bound), `ItalianStudyPlanner.kt` (daily task plan), `ItalianLearningAdaptation.kt` (weak-word and unresolved-mistake context hints), `VocabularyReview.kt` (SM-2-inspired schedule).
- Gap assessment: existing code retains mistakes and surfaces them as context hints, and the vocabulary schedule handles spaced repetition, but no pure-JVM policy derives a deterministic, ordered remediation plan from a missed quiz item to its vocabulary cards to a lesson recheck gate.
- Add `LessonRemediationPlanPolicy.kt`: an `internal object` with immutable data classes; ordered steps are missed quiz item → vocabulary card review → lesson recheck gate; ordering is deterministic; no persistence format changes. A plain JUnit4 test covers ordering, deduplication and the empty-mistake case.

### WP-D. Dashboard layout and state policy

- Extract view-independent layout decisions from `AppDesignSystem.kt`, `ItalianCourseDashboard.kt` and `ToolCategoryIconView.kt` into `LessonDashboardLayoutPolicy.kt`: section ordering, locked / available / mastered badge flags, and empty-state flag.
- The policy consumes plain data (lesson list, progress map, unresolved-mistake count) and returns plain data; it constructs no Android View, widget, canvas or resource. A JUnit4 test covers section order, locked/available/mastered badge state and the empty state.

## 3. Preservation gates

- Existing lesson IDs (`a1_u1`…`u8`, `a2_u1`…`u8`, `b1_u1`…`u8`, `b2_u1`…`u8`) and existing vocabulary card IDs remain byte-for-byte unchanged.
- Review interval, repetition, lapse, ease-factor, mistake-active and correct-streak fields keep their existing names, defaults and semantics; persistence formats and migration policies are untouched.
- Encrypted voice profiles, voice vault and engine files are not read, rewritten or re-serialized by this package.
- Mastery prefix logic, level filters, rank ordering, review queue ordering and existing test contracts remain intact.

## 4. Exclusions

- No new cloud or provider integration; no model or runtime swap; no on-device training or fine-tuning.
- No scraping of third-party audio, video, subtitles or protected lesson text.
- No unrelated visual redesign beyond the policy-level layout work in WP-D; colors, spacing and native view styling are not changed here.
- No changes to performance-layer files (queues, pipelines, warmup, residency, benchmarks, timelines, navigation stack, scenario prompt policy, native `cpp/`, voice vault/engine).
- No branch switch, commit, push, pull request, merge, APK build, signing, device install or test-center packaging in this package.

## 5. Truthfulness gates

- No fabricated performance, mastery or quiz statistics; missing metrics stay null or zero as the existing data model specifies.
- Cold-load timing stays separated from warm first-chunk and end-to-end response timing; this package adds no timing measurement at all.
- Character/s proxy throughput is not reported as token/s; no throughput figures are introduced here.
- A lesson or word is never marked mastered from a single mistake or a single correct answer; mastery remains driven by existing review and lesson-progress rules.

## 6. Deferred device-only items

- Native dashboard and lesson screen rendering from the layout policy outputs.
- Wiring remediation plan steps into the lesson tutor flow and mistake-review queue on device.
- Vocabulary card review UI, spaced-review queue presentation and any new export/Anki card surface.
- On-device verification of lesson progression, unlocked/locked states and empty states against real persisted progress.
- Theme tokens, icon drawing and accessibility touch-target work, which belong to the native UI layer.

## 7. Post-merge hardening: legacy data, exercise backup, NPU preflight, content correctness

Date: 2026-12-31. This section records the P0/P1 fixes made on top of the 1.1.3 content expansion (`feat/v1.1.3-learning-ui`). They only touch `app/src/main` production code/resources and add the named regression/backup/answer/process JUnit tests; no existing test was deleted or weakened.

### 7.1 P0-1 Legacy progress migration (`ItalianLegacyProgressMigration.kt`, `LocalMemoryStore.kt`)

The 1.1.3 curriculum appended lessons `u9`/`u10` to every CEFR level (the original build had 8 units per level). A learner who had already advanced into a later level on the old build can therefore have mastered records after the newly inserted, absent bridge lessons. The strict prefix check (`ItalianCurriculum.hasConsistentMasteryProgress`) could then reject the whole encrypted memory root on read (`validateRoot` → `decrypt` wraps it as "本地记忆解密或完整性校验失败").

Migration policy, deliberately non-destructive:

- The fill applies **only** to inserted lessons beyond the original 8-per-level boundary (`unit > 8`), and only when (a) that level's original prefix `u1..u8` is fully mastered and (b) a later lesson (including a later CEFR level) is already mastered. A genuinely missing original prerequisite is never auto-completed; the strict prefix check keeps rejecting that real gap.
- Each inferred bridge row is written with `mastered = true` and `legacyInferred = true`, while `attempts`, `bestScore` and `masteredAt` stay at their stored values (zero for an absent row). No score, timestamp or attempt count is fabricated, and no existing record is deleted, reset or downgraded.
- The marker is idempotent: re-running normalization never duplicates or overwrites a real mastery row. A real quiz write (`recordItalianCourseAttempt` / `recordItalianCourseQuizResult`) rebuilds the row without `legacyInferred`, so an actual attempt clears the marker naturally.
- The score/mastery consistency rule used by backup validation (`ItalianLegacyProgressMigration.isMasteryScoreConsistent`) exempts only `legacyInferred` rows; real quiz rows keep the strict `mastered == (bestScore >= 67)` rule.
- The migration runs inside `LocalMemoryStore.validateRoot` before the prefix check, so both decrypt and backup restore are covered. `italianCourseProgress()` also reads `legacyInferred`.

Known product semantic: `legacyInferred` is a data-layer marker for "historical bridge completion inferred from later progress", not a quiz pass. The current UI does not yet distinguish this from a personally passed lesson; a future presentation change may surface it.

### 7.2 P0-2 Exercise-attempt backup and retention (`ItalianExerciseAttemptHistory.kt`)

`italianExerciseAttempts` (per-lesson array of `{exerciseId, correct, answeredAt}`) was previously neither exported nor validated/restored by the learning backup, and had no write cap.

- Export (`exportLearningSnapshotForBackup`) now includes `italianExerciseAttempts`: unknown lesson keys are dropped, invalid rows are skipped, and each lesson is pruned to the newest `MAX_PER_LESSON = 100` entries before serialization.
- Backup validation (`validateLearningSnapshotForBackup`) accepts the field, rejects unknown lessons / malformed rows / invalid timestamps / non-boolean `correct`, and enforces a raw imported total sanity bound `MAX_BACKUP_TOTAL = 50_000`. A cross-version backup may carry more than the live window; pruning happens on merge.
- Restore (`restoreLearningSnapshotFromBackup`) unions local and imported histories per lesson, de-duplicates identical rows by `exerciseId|answeredAt|correct`, and re-applies the per-lesson newest-100 cap. Repeated imports therefore do not multiply records.
- Live writes (`recordItalianExerciseAttempt`) and `validateRoot` self-heal an over-cap or malformed history by keeping the newest entries; older records beyond the retention window are not retained and are not exported.

### 7.3 P1-3 Real NPU capability preflight (`NpuCapabilityDetector.kt`, `MainActivity.kt`)

The engine already implements NPU-first → GPU → CPU load order (`LocalModelEngine` + `NpuProbePolicy`), but `MainActivity` hard-coded `supportedBackends = emptyList()` and `nativeLibraryDirPresent = (nativeLibraryDir != null)`, so NPU was always skipped.

- `NpuCapabilityDetector.detect(nativeLibraryDir, hardware, socModel, declaredBackends)` performs a real preflight: it scans the accessible native library directory for `*.so` names containing `qnn`/`hexagon`, accepts a runtime-declared NPU backend token (forward-compatible), and records SoC identity (`SM8550`/`pineapple`/`qcom`/`qualcomm`) as telemetry only. SoC match alone never enables NPU.
- The detected tokens and directory presence feed `NpuProbePolicy`; the engine still performs the actual `Backend.NPU` native load and classifies failures, falling back to GPU then CPU on retryable errors. A fatal `LinkageError`/OOM/native error still stops the chain.
- **Current packaging reality:** this repository does not bundle QNN/HTP vendor libraries and the LiteRT-LM 0.18.0 surface does not enumerate an NPU backend, so on the current build the preflight reason is `no_accessible_npu_runtime` / `qualcomm_soc_detected_but_no_accessible_npu_runtime` and NPU remains a controlled skip; production order stays GPU → CPU. This is a JVM/preflight result, **not** a real ROG Phone 7 NPU activation success.

### 7.4 P1-4 Italian answer correctness and completeness (`ItalianLessonExerciseCatalog.kt`)

- Fixed `a2_u10_ex3`: `ho prenotata` is not a valid past participle for `prenotare` (avere auxiliary); the only accepted answer is `ho prenotato`, and the explanation now states that `sono prenotata` is the essere-auxiliary form.
- Added `ItalianLessonAnswerCorrectnessTest` to lock this regression and verify every new `u9`/`u10` exercise has well-formed options/explanations and references only known lessons.

### 7.5 Verification and scope

- Command run from the repository root with the project toolchain: `source /home/user/.doubao/agent_mode/workspace/toolchain/env.sh && gradle compileDebugKotlin testDebugUnitTest lintDebug`.
- Result: `BUILD SUCCESSFUL`; **680 JUnit tests, 0 failures / 0 errors / 0 skipped** (including the new migration, exercise-history, answer-correctness and NPU-detection classes); debug **lint error count = 0** (pre-existing warnings remain).
- Existing voice, model-scheduling and encrypted-memory behavior was not changed in this wave; the encrypted store keeps its format and all prior data, and migration is additive/idempotent.
- No APK was built, no branch merged, no PR opened; push is limited to the authorized `feat/v1.1.3-learning-ui` via SSH without force-push.

### 7.6 Remaining device-only acceptance (not provable on the cloud JVM)

- On ROG Phone 7 (Snapdragon 8 Gen2): confirm whether an accessible QNN/HTP runtime exists in the installed app/native path; if not, NPU stays skipped and GPU/CPU is the real path.
- If an NPU backend is present: verify `Backend.NPU` initialization, Qwen3-0.6B operator coverage, crash-free load, memory/thermal headroom, and that a retryable NPU failure correctly falls back to GPU then CPU; compare TTFT/first-sentence latency and memory against GPU/CPU on the same fixed sentence set.
- Verify on a real upgraded install (old encrypted memory + old progress) that the app reads without resetting scores/history and that inferred bridge lessons are distinguishable/acceptable in the UI.
- Verify backup export → uninstall/reinstall or second device → restore preserves course progress, the `legacyInferred` marker and exercise history, and that repeated restore does not duplicate attempts.

## 8. Round-2 hardening (2026-12-31)

The learning snapshot JSON pipeline (export/validate/restore plus vocabulary serialization, study-plan validation and set parsing) was extracted from `LocalMemoryStore` into the Android-free `LearningSnapshotCodec` so the migration→backup→restore path is JVM-testable. `LocalMemoryStore` keeps the same public method signatures and delegates to the codec; the encrypted file/Keystore persistence and destination-root validation remain in the store.

### 8.1 P0-1 Inferred bridge rows with zero attempts now pass backup validation

- A migration-inferred bridge lesson is `mastered=true`, `bestScore=0`, `attempts=0`, `legacyInferred=true`. The backup validator previously required `attempts >= 1` for every progress row, so an upgraded user's export could not be re-validated/restored.
- Validation now accepts `attempts == 0` only when `legacyInferred=true`; real quiz rows still require `attempts in 1..100000` and the strict score/mastery consistency rule.
- Added `LearningSnapshotBackupRegressionTest` end-to-end: run the real `ItalianLegacyProgressMigration.normalize` on a legacy A1 map (original 8 units + a later mastered lesson), export, validate, and restore into an empty root, asserting inferred rows survive with `attempts=0` and original scores are untouched. A non-inferred zero-attempt row is still rejected.

### 8.2 P0-2 NPU construction/init failures fall back to GPU/CPU

- `Backend.NPU(nativeLibraryDir)` construction is now inside the guarded `try` in `LocalModelEngine.tryLoad`; a constructor throw closes any partial engine and is returned as a candidate failure instead of escaping the per-backend loop and aborting the whole load. OOM is rethrown and keeps its fatal memory-pressure handling.
- New pure `NpuBackendFailurePolicy` classifies per candidate: NPU vendor-library failures (QNN/Hexagon/HTP/FastRPC/CDSP, including wrapped causes) and ambiguous non-OOM NPU init errors are recoverable (`vendor_npu_library` / `npu_initialization_recoverable`); a shared LiteRT-LM core failure (`core_litert_runtime`, e.g. missing `liblitertlm.so`) remains fatal; GPU/CPU keep `Exception`-retryable vs `LinkageError`/`Error`-fatal semantics. The engine records the kind in its internal failure reason.
- See `NPU_PROBE_AND_LATENCY_BUDGET_V1.md` §9 for the three distinct capability levels. JVM classification is **not** real-device NPU verification.

### 8.3 P1-3 Backup format compatibility and corruption recovery

- Current full export is `format=2`; it includes `italianExerciseAttempts` and per-progress `legacyInferred`. Validation accepts formats 1 and 2 and rejects higher formats.
- `exportLegacyCompatible()` emits `format=1` stripped of v2-only fields (`italianExerciseAttempts` and each `legacyInferred`) so a pre-1.1.3 build's field whitelist can import it. Synthetic zero-evidence inferred bridge rows (no attempts, no score) that the old curriculum did not ship are omitted from the downgrade export; all real attempts/scores are retained and the marker is removed. This is a downgrade-only transform; the current build always writes the full fidelity `format=2` snapshot.
- Recovery validation rejects missing `vocabulary`, wrong field types (e.g. non-boolean `mastered`/`correct`), negative timestamps, unknown lessons and malformed JSON. `MemoryCrypto` tests add a wrong-key (key invalidation) authentication failure; ciphertext tamper, wrong AAD and bad IV were already covered.
- Keystore-key invalidation and on-disk ciphertext corruption at the store level (file retained, memory not reset) remain Android/device verification; the AES-GCM primitives and failure behavior are JVM-covered.

### 8.4 P1-4 Cross-device restore clears a real-quiz `legacyInferred` marker

- Course-progress merge previously OR-ed `legacyInferred`, so a real quiz record on a second device could leave the inferred marker stuck after restore. The merged row now clears the marker when there is real quiz evidence (`mergedAttempts > 0` or `mergedBestScore >= 67`), matching the normal quiz write path. Two inferred-only sides keep the marker. Covered by restore merge tests.

### 8.5 P1-5 NPU truthfulness

- `NpuActivationStage` / `NpuActivationEvidence` distinguish `LIBRARY_FILES_PRESENT`, `BACKEND_INITIALIZED` and `INFERENCE_ACCELERATED`; only the last may claim real acceleration. No JVM test or report labels the current build as NPU-successful.

### 8.6 P2-6 Exercise-history merge and retention

- Existing coverage already included newest-100 retention, equal-timestamp tie handling, de-duplication, export sanitization, JSON round-trip and idempotent repeated import. Added a cross-device restore test: two devices' histories merge and the per-lesson cap retains the newest 100 (newest timestamp present, oldest trimmed).

### 8.7 P2-7 Italian explanation corrections

- `a2_u10_ex3`: the bare `ho prenotata` remains incorrect for `avere`, but the explanation now states the real exception — agreement with a preceding direct-object pronoun (`la prenotazione? L'ho prenotata`), while `essere` auxiliaries agree with the subject (`sono prenotata`).
- `a1_u10_ex2`: distinguishes `per il centro` (bus destination) from the idiomatic `andare in centro` and `al centro` (a specific center, e.g. `andare al centro commerciale`).
- `b2_u10_ex3`: clarifies `del servizio = di + il servizio` as a genitive/attributive complement modifying `fattibilità`, not a generic direct-object modifier.
- Added answer-correctness lock assertions for these explanations; all 12 u9/u10 catalog exercises were re-reviewed and their answers/explanations are self-consistent.

### 8.8 Round-2 verification and remaining device items

- Command: `source /home/user/.doubao/agent_mode/workspace/toolchain/env.sh && gradle compileDebugKotlin testDebugUnitTest lintDebug`.
- Result: **BUILD SUCCESSFUL**; **699 JUnit tests, 0 failures / 0 errors / 0 skipped** (up from 680; +19 new/extended cases); debug **lint error count = 0** (warnings only).
- Existing voice, model-scheduling and encrypted-memory behavior was not changed; the encrypted memory format is unchanged and migration remains additive/idempotent.
- Device-only / unresolved: real ROG Phone 7 NPU library presence, `Backend.NPU` init, operator coverage, fallback timing and measured acceleration; Keystore key loss / corrupted on-disk envelope end-to-end behavior; real upgrade install with old encrypted data and cross-device restore on physical devices; the downgrade `format=1` export cannot be exercised against an actual old binary here (old curriculum lesson ids and old strict validation differ), so its backward-import claim is limited to the field-stripping/shape rules encoded in tests.
- No APK built, no branch merged, no PR opened; pushed to the authorized `feat/v1.1.3-learning-ui` via SSH fast-forward only, without force-push.

## 9. Round-3 review fixes (legacy progress, inferred-mastery state machine, legacy export, NPU stages)

Verified against source rather than applied blindly. Several ChatGPT-review claims were confirmed and fixed; one explanation (`del servizio`) was already correct and was left unchanged.

### 9.1 P0-1 Missing fields on old course-progress rows

- **Confirmed defect.** `LocalMemoryStore.validateRoot()` rejected a persisted `italianCourseProgress` row that omitted `attempts`/`bestScore` because `optInt(..., -1)` fell outside `0..100000` / `0..100`; `migrateLegacyCourseProgress()` only filled synthetic bridge rows for inserted u9/u10 lessons and did not normalize pre-existing rows.
- New pure helper `ItalianCourseProgressSchema.normalize(lessonId, item)` fills explicit defaults for missing `attempts`/`bestScore`/`mastered`/`masteredAt`/`lastAttemptAt` and infers `legacyInferred=true` only when `mastered=true` but `bestScore<67` and no explicit marker exists. Existing scores, mastery and timestamps are preserved.
- **Wrong-typed present values are not coerced.** A string/non-integral value for an integer/boolean field throws `IllegalArgumentException` naming the field and lesson id. Because validation runs before `writeRoot()` persists, the original encrypted file is not overwritten.
- `LocalMemoryStore.migrateLegacyCourseProgress()` normalizes every existing row before building the migration map; `LearningSnapshotCodec` normalizes on export and validate so backup export/restore cannot reintroduce the missing-field rejection.
- Added `LegacyCourseProgressCompatibilityTest` (missing attempts/bestScore, missing mastered/timestamps, preservation, idempotency, every wrong-type field, codec export→validate→restore, wrong-type rejection).

### 9.2 P0-2 Failed real quizzes must not clear inferred mastery

- **Confirmed defect on the write path.** `recordItalianCourseAttempt()` / `recordItalianCourseQuizResult()` rebuilt the row without `legacyInferred`, so any real attempt—even a failing one—cleared the marker while `mastered` stayed true and `bestScore` stayed below the threshold; backup validation then failed.
- Single state machine `ItalianCourseMastery.nextLegacyInferred(previous, score)`: the marker survives a score below `MASTERY_THRESHOLD_PERCENT` and clears only at/above the threshold. Both write paths now use `ItalianCourseProgressSchema.applyRealAttempt(...)` + `toJson(...)` (also removed duplicated inline logic).
- **Confirmed over-broad merge.** `LearningSnapshotCodec.restore()` previously cleared the marker when `mergedAttempts>0`; it now uses `mergeLegacyInferred(current, incoming, mergedBestScore)` and clears only when the merged best score reaches the real-passing threshold. Failed attempts do not clear it.
- Tests cover inferred→failed→export→validate→restore, inferred→pass, two-device inferred/failed merge, and repeated restore of the same backup.

### 9.3 P1-1 Format-1 export now removes all new-curriculum-scoped data

- **Confirmed defect.** `exportLegacyCompatible()` only removed exercise history and the `legacyInferred` key; it did not drop u9/u10 rows from `italianCourseProgress`, `italianLessonStageProgress`, `italianLessonStageStarted`, or `italianCourseQuizMistakes`, which a strict old build could reject.
- New `LearningSnapshotCodec.legacyLessonIds` (the original 8 units per level) and `filterForLegacyCurriculum()` filter all four collections by old lesson id, strip `legacyInferred`, and verify continuity against the **old** curriculum ordering (the check must not iterate the current 10-unit list, since a removed u9 would otherwise look like a missing prerequisite). Real scores/attempts/timestamps for old lessons are retained.
- Test builds all A1–B2 lessons plus stage/start/mistake collections, exports format=1, asserts u9/u10 are gone across every key and the filtered payload validates; a non-contiguous old prefix is rejected instead of shipping an invalid backup.
- Residual: filtering is keyed on the lesson-id/field shapes known from the old build; a genuinely unknown top-level field in a pre-1.1.3 binary cannot be asserted from this repo and remains a device/old-binary item.

### 9.4 P1-2 / P1-3 NPU conversation creation, first inference and exception narrowing

- **Confirmed partial defect.** `createConversation(loaded)` ran outside the candidate loop, so a Conversation-construction failure on NPU/GPU did not advance to CPU. Conversation creation is now inside the per-backend guarded block; the failed engine is closed and the next candidate is attempted. Classification uses new `LoadStage` values (`CONSTRUCT`/`INITIALIZE`/`CONVERSATION`/`FIRST_INFERENCE`).
- **Confirmed over-broad catch.** `NpuBackendFailurePolicy` previously treated any non-OOM `Throwable` as a recoverable NPU error. It now stops on `ThreadDeath` and `VirtualMachineError` (including `StackOverflowError`/`OutOfMemoryError`), separates thrown `errorType`, deepest `causeType` and inferred `nativeSource` (`VENDOR_NPU`/`CORE_RUNTIME`/`NONE`), and keeps shared LiteRT core failures fatal. Vendor linkage wrapped in a `RuntimeException` is still detected through the cause chain.
- **No mid-stream replay.** A first-inference failure after user-visible tokens have streamed must not silently switch backend and replay the answer; the streaming callback path does not perform automatic backend replacement. `FIRST_INFERENCE` classification is for a controlled pre-output probe / load-time decision only. Real controlled-probe inference, resource-release timing and fallback latency remain ROG Phone 7 native/device items; JVM tests simulate only policy/order.
- Tests added for severe JVM errors, conversation-stage NPU recovery, first-inference classification, wrapped core failure, and GPU/CPU stage behavior.

### 9.5 P1-4 Recovery error classification (no reset, original file preserved)

- Added read-only `MemoryRecoveryDiagnostics` categorizing `KEY_UNAVAILABLE`, `CIPHERTEXT_AUTHENTICATION_FAILED` (wrong key/tampered ciphertext/AAD share one AEAD failure), `JSON_CORRUPT`, `SCHEMA_INVALID`, `FILE_INVALID`, `UNKNOWN`. `LocalMemoryStore.decrypt()` appends the category code and keeps the original cause; it never deletes or resets the encrypted file. No automatic key reset or overwrite was added. Keystore key invalidation and on-disk ciphertext corruption end-to-end remain device items.

### 9.6 P2 Exercise-history hardening and Italian copy

- `ItalianExerciseAttemptHistory.identityKey` is now length-prefixed (`<len>:<id>:<time>:<correct>`) so an exercise id containing the old `|` separator cannot collide. Added tests for separator-containing ids, same-timestamp different results, exact dedupe and equal-timestamp overflow tie-break. Existing newest-100/merge/backup tests retained.
- `a2_u10_ex3`: the unnatural `sono prenotata` essere example is replaced by `Sono arrivata` / `Sono partita`; `prenotare` is explicitly `avere`.
- `a1_u10_ex2`: `al centro` is corrected to cover the common “city center / center area” meaning (not only a concrete facility), while `andare in centro` remains the usual “go downtown” phrase; `per il centro` stays the bus destination.
- `b2_u10_ex3` (`del servizio`) was already grammatically correct in round 2; no change, and its lock assertion remains.
- Exercise-id ownership validation and parse-skip counters were not changed: strict ownership could discard valid cross-version history and a skip counter needs a product/UI surface; recorded as future hardening.

### 9.7 Round-3 verification

- Command: `source /home/user/.doubao/agent_mode/workspace/toolchain/env.sh && gradle compileDebugKotlin testDebugUnitTest lintDebug`.
- Result: **BUILD SUCCESSFUL**; **724 JUnit tests, 0 failures / 0 errors / 0 skipped** (up from 699; +25 new/extended cases); debug **lint error count = 0** (201 warnings, unchanged category).
- No new test framework, native binary or model dependency was required. No APK, no PR, no merge; push is SSH fast-forward only after authorization.
- Device-only / unresolved: real upgrade with legacy encrypted data and physical cross-device restore; Keystore key loss / ciphertext corruption UX; ROG Phone 7 NPU library presence, `Backend.NPU`/`Engine`/`Conversation` init, controlled first-inference probe, actual fallback timing and measured acceleration; downgrade `format=1` import against an actual old binary.
