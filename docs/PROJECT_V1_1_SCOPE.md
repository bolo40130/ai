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
- The current source baseline contains 32 lessons (eight per CEFR level). This is an expanded 1.1 curriculum scaffold, not a claim that the full CEFR syllabus is already complete; lesson depth, progression quality and practical coverage still require content review.

### B. Vocabulary and fixed-expression library
- Curated high-frequency Italian words and multi-word expressions, organized by CEFR level and useful categories. The 1.1 delivery catalog covers A1, A2, B1 and B2 only.
- There is no fixed vocabulary-count target or upper limit for 1.1. The required catalog size is determined by the actual vocabulary and fixed expressions needed to teach the complete A1–B2 curriculum effectively. Add as many entries as the lessons genuinely require; do not stop at 700, and do not pad the catalog with unrelated or low-value entries merely to reach a number.
- C1/C2 vocabulary expansion is reserved for 1.2+. The vocabulary data model and validation should avoid unnecessary assumptions that B2 is the permanent maximum, so future C1/C2 entries can be added without redesign. Do not add C1/C2 vocabulary as a 1.1 scope requirement.
- Entries should include Chinese meanings and natural Italian example sentences; retain part-of-speech/category and level information.
- Every lesson's required vocabulary and teachable fixed expressions must be represented in the catalog or resolved through an explicit, reliable lemma/inflection alias. Course coverage—not an arbitrary total—is the acceptance criterion. Avoid duplicates, incorrect translations, irrelevant expansion and gaps between lesson content and reviewable vocabulary.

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
- Provider-neutral AI tutoring through the on-device router: Gemini primary, Groq backup and local Qwen3-0.6B offline fallback. Provider-specific behavior is defined in the 1.1.1 architecture document.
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
- A coherent, polished Android UI suitable for daily use, with Chinese-first navigation and consistent visual language. Follow docs/UI_DESIGN_SYSTEM_V1_1_1.md; visual acceptance applies to actual screens and controls, not merely to shared design tokens or source-level color cleanup.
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
- There is no 700-entry target, minimum or maximum. Report current totals and A1/A2/B1/B2 distribution as descriptive progress information only; acceptance depends on complete, high-quality coverage of actual course vocabulary and expressions.
- Curriculum tests must enumerate the actual lesson collection to validate lesson identity/order, supported levels, required learning content, prerequisite/unlock behavior and vocabulary references. Adding lessons must not require rewriting a test's fixed lesson-count expectation.
- Course-to-catalog coverage checks must derive vocabulary and expression references from all current lessons and verify that each required item resolves to a catalog entry or an explicitly declared lemma/inflection alias. Every item introduced as required learning content must be reviewable/capturable. Do not maintain a second hard-coded copy of the course vocabulary list in tests.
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

The current integration source snapshot contains 32 curriculum lessons (eight each at A1, A2, B1 and B2) and 596 vocabulary catalog entries. These are descriptive source counts, not acceptance targets or proof of educational completeness. Lesson depth, naturalness, high-frequency coverage and course-to-catalog quality must still be reviewed. Vocabulary growth must follow the actual A1–B2 teaching requirements, not a preset count. These are implementation snapshots only; the acceptance criteria above remain authoritative until verified in the integrated release.


## 8. 1.1.1 integration delta

The 1.1 scope above remains the functional baseline. The 1.1.1 iteration does not remove its curriculum, vocabulary, camera/OCR, speech, storage, backup or device-diagnostics requirements. It adds a controlled AI provider migration and app-wide visual consistency pass.

- Active AI route: local router → Gemini primary → Groq backup → local Qwen3-0.6B offline fallback.
- Legacy Cloudflare Workers AI and DeepSeek provider paths are retired from the active consumer experience; no OpenRouter or OpenAI API/Realtime provider is added.
- User API keys are opt-in and Android Keystore protected. A hosted/managed cloud path cannot be shown as available until deployed and verified.
- Apply the approved soft rounded-card visual concept across chat, learning, curriculum, vocabulary, OCR, voice/model management and settings.
- 1.1.1 acceptance evidence and staged delivery are defined in V1_1_1_DEVELOPMENT_PLAN.md.
