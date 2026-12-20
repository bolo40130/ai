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
