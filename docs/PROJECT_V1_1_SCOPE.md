# Personal AI 1.1 — Frozen Product Scope

**Status:** Scope frozen. This document is the acceptance baseline for Personal AI 1.1.
**Product:** Personal AI, an Android application for learning Italian.
**Primary language of the app:** Simplified Chinese. Italian is the learning language. English may appear only as an auxiliary source-language aid where useful.

## 1. Product objective

Deliver a stable, genuinely usable Android Italian-learning assistant that combines structured CEFR learning, practical AI tutoring, vocabulary and expression capture, spaced review, camera-based learning, and usable speech capabilities. Every visible control and feature represented as available must perform its stated function; placeholder screens and non-functional buttons are not acceptable.

## 2. Included 1.1 scope

### A. Progressive Italian curriculum
- Italian only; CEFR curriculum levels A1, A2, B1 and B2. C1/C2 curriculum courses are not required for 1.1; the 1.1 course progression ends at B2.
- Lessons progress in a defined sequence. Later lessons remain locked until prerequisites are mastered.
- Curriculum content is original and CEFR-aligned. It may use the gradual teaching progression of established textbooks (including *Nuovo Espresso / 新视线意大利语*) as a structural reference, but must not copy protected textbook passages or exercises.
- Each lesson includes learning objectives, grammar explanations, vocabulary, fixed expressions, practical scenarios, guided AI instruction and assessable exercises.
- The current implementation baseline is a 16-lesson scaffold (four per CEFR level). This is an initial 1.1 curriculum milestone, not a claim that the full CEFR syllabus is already complete.

### B. Vocabulary and fixed-expression library
- Curated high-frequency Italian words and multi-word expressions, organized by CEFR level and useful categories. The 1.1 delivery catalog covers A1, A2, B1 and B2 only.
- Target: approximately 700 quality-checked A1–B2 entries for the 1.1 delivery scope. This is a target, not a claim about the current catalog count.
- C1/C2 vocabulary expansion is reserved for 1.2+. The vocabulary data model and validation should avoid unnecessary assumptions that B2 is the permanent maximum, so future C1/C2 entries can be added without redesign. Do not add C1/C2 vocabulary as a 1.1 scope requirement.
- Entries should include Chinese meanings and natural Italian example sentences; retain part-of-speech/category and level information.
- Avoid duplicates, incorrect translations and padding entries merely to reach the target.

### C. Automatic learning capture
- During relevant Italian learning, translation, practical lookup and conversation, identify useful Italian words and fixed expressions and offer/record them in the appropriate level/category.
- Capture should be grounded in explicit Italian–Chinese pairs, not guessed from arbitrary text.
- Preserve existing review progress when duplicates are encountered.
- Save useful example sentences where available.
- Purely unrelated conversations must not be polluted with unsolicited vocabulary lists.

### D. Review and learning continuity
- Captured and curated entries feed the existing spaced-repetition/review workflow.
- Support review of known, due and difficult entries, with incorrect answers available for targeted practice.
- Daily learning tasks should follow the learner's current CEFR level and next available curriculum lesson.
- Learning progress, course mastery and review data must persist safely and be included in learning-data backup/restore. Chat history is not part of the learning-data backup unless explicitly specified by a separate privacy decision.

### E. AI teaching
- DeepSeek-compatible online text tutoring for detailed explanations, translation, grammar correction, practical communication and contextual teaching.
- Local/offline model and speech features where supported by the device; clearly communicate capability and runtime availability rather than presenting unavailable models as active.
- Teaching should adapt explanations and examples to the selected CEFR level and use Chinese explanations with Italian source examples.

### F. Camera and real-world Italian learning
- Photo capture/import and OCR/visual interpretation for Italian menus, signs, notices, labels and everyday documents.
- Explain meaning, vocabulary, grammar and practical context; distinguish uncertain OCR/AI interpretations from verified text.
- Camera learning must connect useful extracted words/expressions to the vocabulary and review system.

### G. Speech
- Provide working speech input and speech output paths, including permission handling and clear fallback behavior when offline recognition/model assets are unavailable.
- Do not claim a downloaded, resident or functioning local speech model unless runtime checks confirm it.
- Speech quality, permissions, model loading and failure states must be testable on a real device.

### H. Usability, UI and device diagnostics
- A coherent, polished Android UI suitable for daily use, with Chinese-first navigation and consistent visual language.
- Settings must be editable and persist changes. All feature entry points must lead to working functionality.
- Provide an understandable local model/runtime status view, including available memory pressure, thermal state where accessible, model residency/load state and a one-tap performance check with practical recommendations.
- Device-specific constraints and unavailable Android APIs must be reported honestly.

## 3. Quality and release acceptance criteria

1. No placeholder-only feature, dead button, or settings control that appears editable but does not save.
2. Core flows work end-to-end: choose level → study lesson → complete assessment → unlock next lesson; capture vocabulary/expression → save example → review later → retain progress after restart.
3. Camera learning produces usable extracted text and explanations and can add suitable vocabulary to the learning system.
4. Speech permissions, recognition, playback, offline-model availability and fallback behavior are validated.
5. Existing data remains intact through upgrades and learning-data backup/restore.
6. Unit tests cover changed logic; instrumented tests cover relevant storage/UI/device integration. Previously passed tests for unchanged modules are retained and are not rerun without a reason.
7. Integration is tested after the planned modules are assembled. Failures trigger focused reruns for affected modules and relevant regression checks, not indiscriminate repetition of every test.
8. Build and verify a release APK with the intended application ID, release signing configuration and native libraries. A debug APK or test APK is not a release deliverable.
9. Complete real-device smoke and core-flow testing on the target Android device (currently ASUS ROG Phone 7, Android 15) before calling 1.1 ready for delivery.

## 4. Development and test rules

- Develop independent modules in parallel where interfaces permit.
- Batch small related changes; do not run the full test suite for every minor edit. Complete a coherent batch of related curriculum/catalog changes before running the corresponding stage-gate tests.
- Use stage-gated checks: module-level tests for meaningful changes, then integration/regression tests at integration gates, then final release and device validation.
- Preserve evidence of passed tests. Do not repeat tests for unchanged code/modules unless code, dependencies, interfaces, build environment or integration context changes.
- A failure in a later module does not invalidate unrelated earlier test results. Re-run only the affected tests and necessary regression coverage.
- Do not merge a branch or describe a feature as complete solely because its screen exists or it compiles.

### 4.1 Dynamic data-driven tests

- Tests for vocabulary and curriculum content must derive their inputs from the actual catalog/curriculum data, not hard-coded totals, fixed lesson counts, or manually maintained lists of every entry.
- Vocabulary tests must dynamically validate every entry's required fields, allowed CEFR level, normalized-headword uniqueness, valid category/part of speech, non-empty Chinese meaning and natural Italian example, and any rank/identifier constraints that the data model requires.
- Per-level totals and overall totals must be calculated from the current data. Do not assert that the catalog must contain exactly 470, 505, 700, or any other fixed number. Growth beyond the target must not fail functional tests.
- The approximately 700-entry 1.1 target is a separate progress/acceptance metric, not a brittle exact-count unit test. Report current totals and A1/A2/B1/B2 distribution from the catalog at validation time.
- Curriculum tests must enumerate the actual lesson collection to validate lesson identity/order, supported levels, required learning content, prerequisite/unlock behavior and vocabulary references. Adding lessons must not require rewriting a test's fixed lesson-count expectation.
- Course-to-catalog coverage tests must derive vocabulary references from all current lessons and verify that each reference resolves to a catalog entry or an explicitly declared lemma/inflection alias. Do not maintain a second hard-coded copy of the course vocabulary list in tests.
- Cross-feature tests should validate behavior and invariants (capture → deduplicate/preserve progress → save → schedule/review → persist after restart), not the current number of words or lessons.
- Keep release-scope assertions separate from data-integrity tests: for 1.1, report and verify A1–B2 coverage; future C1/C2 vocabulary belongs to 1.2+ and must not be required for 1.1 acceptance.
- When the catalog or curriculum grows, existing data-driven tests should automatically cover the new entries/lessons. Update tests only when the product rules or data schema intentionally change, not merely because counts increase.


### 4.2 Development-first batching and serialized validation

- The default priority during the 1.1 implementation cycle is to complete and integrate coherent product functionality before launching broad validation runs. Do not trigger a new full Android CI build after every small content or code change.
- Work should proceed in coherent batches by feature area (curriculum, vocabulary, capture/review, AI tutoring, camera/OCR, speech, settings/device diagnostics and persistence). Within a batch, complete the implementation, wiring, error handling, user-facing states and documentation before its planned validation gate.
- Lightweight checks needed to prevent obvious breakage may be used during development. Full Android build/test validation is deferred to planned stage gates, unless a change affects security, data integrity, a critical interface, or an active blocker that must be diagnosed immediately.
- Run resource-intensive Android CI/build jobs serially by default: one Android build/test job at a time across the project branches. Do not launch parallel retries against Maven Central or other shared dependency repositories. Wait for the active job to finish before starting the next branch's validation.
- Reuse Gradle dependency/build caches where safely available. Preserve successful results for unchanged modules; do not rebuild or retest unaffected code merely to refresh a status badge.
- If a run fails due to external repository throttling (for example HTTP 429), do not classify it as a product-code failure. Wait for the active job and cooldown, then retry only the failed job once the serialized queue is clear. Avoid repeated rapid retries.
- Validation order follows the integration dependency chain: validate the earliest prerequisite/base branch first, then its dependent feature branches in order, and finally the integrated release candidate. Do not validate multiple dependent branches simultaneously.
- Development-first does not mean shipping unverified code. Before merging the integrated release candidate or delivering an APK, complete the required unit, integration, release-build, signing and real-device acceptance gates in Section 3.
- Keep a visible implementation checklist and distinguish implemented, integrated, CI-validated, release-built and real-device-verified states. Never label work complete based only on code being committed or a screen being present.

## 5. Explicitly out of scope for 1.1

- Teaching additional languages.
- Copying or reproducing protected textbook chapters, audio or exercises.
- Unrelated product concepts or features that do not directly support Italian learning.
- Expanding into video processing or unrelated media-management features.
- Claiming full offline generative AI, speech recognition or visual understanding on every device without verified model/runtime support.

## 6. Change control

This scope is frozen for the 1.1 delivery cycle. New ideas are recorded for a later version (1.2+) unless they are necessary to satisfy a requirement already listed above, fix a defect, address security/privacy, or make an in-scope feature actually usable. Any proposed scope change must identify the user problem, impact on schedule/testing/device compatibility, and whether it replaces or adds work. No silent scope expansion.

## 7. Current implementation snapshot (not acceptance claims)

The current development line contains work for CEFR selection, an initial curriculum, vocabulary capture, spaced review integration and vocabulary expansion. A later vocabulary feature branch has reported 505 entries, with a 1.1 target of approximately 700 A1–B2 entries; that branch is not automatically equivalent to an integrated/released catalog. The 16-lesson curriculum is an initial scaffold. These are implementation snapshots only; the acceptance criteria above remain authoritative until verified in the integrated release.
