# Personal AI 1.1 — Frozen Product Scope

**Status:** Scope frozen. This document is the acceptance baseline for Personal AI 1.1.
**Product:** Personal AI, an Android application for learning Italian.
**Primary language of the app:** Simplified Chinese. Italian is the learning language. English may appear only as an auxiliary source-language aid where useful.

## 1. Product objective

Deliver a stable, genuinely usable Android Italian-learning assistant that combines structured CEFR learning, practical AI tutoring, vocabulary and expression capture, spaced review, camera-based learning, and usable speech capabilities. Every visible control and feature represented as available must perform its stated function; placeholder screens and non-functional buttons are not acceptable.

## 2. Included 1.1 scope

### A. Progressive Italian curriculum
- Italian only; CEFR levels A1, A2, B1 and B2.
- Lessons progress in a defined sequence. Later lessons remain locked until prerequisites are mastered.
- Curriculum content is original and CEFR-aligned. It may use the gradual teaching progression of established textbooks (including *Nuovo Espresso / 新视线意大利语*) as a structural reference, but must not copy protected textbook passages or exercises.
- Each lesson includes learning objectives, grammar explanations, vocabulary, fixed expressions, practical scenarios, guided AI instruction and assessable exercises.
- The current implementation baseline is a 16-lesson scaffold (four per CEFR level). This is an initial 1.1 curriculum milestone, not a claim that the full CEFR syllabus is already complete.

### B. Vocabulary and fixed-expression library
- Curated high-frequency Italian words and multi-word expressions, organized by A1–B2 and useful categories.
- Target: approximately 700 quality-checked entries for the 1.1 delivery scope. This is a target, not a claim about the current catalog count.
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
- Batch small related changes; do not run the full test suite for every minor edit.
- Use stage-gated checks: module-level tests for meaningful changes, then integration/regression tests at integration gates, then final release and device validation.
- Preserve evidence of passed tests. Do not repeat tests for unchanged code/modules unless code, dependencies, interfaces, build environment or integration context changes.
- A failure in a later module does not invalidate unrelated earlier test results. Re-run only the affected tests and necessary regression coverage.
- Do not merge a branch or describe a feature as complete solely because its screen exists or it compiles.

## 5. Explicitly out of scope for 1.1

- Teaching additional languages.
- Copying or reproducing protected textbook chapters, audio or exercises.
- Unrelated product concepts or features that do not directly support Italian learning.
- Expanding into video processing or unrelated media-management features.
- Claiming full offline generative AI, speech recognition or visual understanding on every device without verified model/runtime support.

## 6. Change control

This scope is frozen for the 1.1 delivery cycle. New ideas are recorded for a later version (1.2+) unless they are necessary to satisfy a requirement already listed above, fix a defect, address security/privacy, or make an in-scope feature actually usable. Any proposed scope change must identify the user problem, impact on schedule/testing/device compatibility, and whether it replaces or adds work. No silent scope expansion.

## 7. Current implementation snapshot (not acceptance claims)

The current development line contains work for CEFR selection, an initial curriculum, vocabulary capture, spaced review integration and vocabulary expansion. The latest reported catalog milestone is 470 entries, with a target of approximately 700. The 16-lesson curriculum is an initial scaffold. These are implementation snapshots only; the acceptance criteria above remain authoritative until verified in the integrated release.
