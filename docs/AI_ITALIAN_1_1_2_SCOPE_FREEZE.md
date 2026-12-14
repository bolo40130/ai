# AI Italian Learning App 1.1.2 — Frozen Scope and Delivery Plan

Status: user-approved scope freeze, 2026-12-14. This document defines the 1.1.2 delivery boundary.

## 1. Release objective

Deliver an integrated, installable ARM64 native-voice APK for real-device evaluation on the user's ROG Phone 7. All included controls must perform real operations. A UI-only/demo APK, successful compilation alone, or a mocked result is not an acceptable delivery.

## 2. Frozen work packages

### A. UI quality and consistency
- Complete the approved pale-blue/white design on actual screens, not only shared tokens.
- Remove washed-out shadows, glow, blur and tonal overlays from ordinary cards; use crisp borders and restrained elevation only for real floating surfaces.
- Review chat, learning home, curriculum/lesson, vocabulary/review, OCR, voice/model management, Tool Center, test center and settings.
- Verify loading, empty, error, selected, pressed and disabled states, accessibility, font scaling, touch targets, keyboard/insets and navigation.

### B. Tool Center information architecture
- Tool Center landing page: responsive two-column grid of rounded category cards.
- Categories: AI and models; Voice Center; Image and OCR; Data and storage; App appearance/settings; Performance and Test Center.
- Category page: concise vertical list of feature entries.
- Feature page: actual operations and status; avoid deeper nesting unless necessary.
- Do not duplicate primary learning workflows such as curriculum, vocabulary and mistake review inside Tool Center.

### C. Voice Center and voice cloning
- Voice Center groups speech recognition (ASR), speech synthesis (TTS), speaker cloning and voice runtime status.
- Voice cloning has one user-facing flow: import audio, automatically analyze quality/speech, prepare reference audio, extract speaker features, encrypt/save profile and verify profile usability through TTS.
- Remove the confusing user-facing split between analysis/preparation and feature extraction. Show truthful stage, elapsed time, failure and recovery state; use indeterminate progress when the native layer cannot report real percentage.
- Preserve existing valid profile on failed replacement; handle import, delete, restart recovery, lifecycle/background changes and secure temporary-data cleanup.
- Chinese and Italian speaker profiles remain separate and must not be mixed.
- A feature-completion verification (e.g. new profile usability) is an automatic workflow check, not a duplicate manual test center.

### D. Unified test architecture
- One global **AI Performance & System Experience Center** is the only manual test-launch area.
- Full system test: one action runs the complete applicable test plan across AI/providers, local models, ASR, TTS, speaker profiles, OCR, data/storage and stability.
- Individual module test: choose and run one module suite from the same center without running unrelated suites.
- Model activation smoke test: automatic after model install, update or reload; checks artifact identity/integrity, runtime load, minimal real inference and output validity. It is not a full benchmark.
- Feature pages show health, current operation and latest relevant result; no duplicate manual test-launch buttons or separate incompatible test histories.
- All executions share orchestration, progress, cancellation, recovery and result history. Navigation must not silently cancel work.
- Outcomes: Passed, Failed, Not tested, Skipped/not applicable, Needs physical-device check, Cancelled. Never count skipped or stale evidence as passed.

### E. AI response and model performance
- Measure cloud Gemini/Groq and local Qwen separately with fixed prompt revisions and confirmed backend/model identity.
- Record cold load separately from warm first-chunk and end-to-end response, throughput, memory/PSS and errors.
- Use repeatable runs and report median/range; do not claim phone speed gains until same-device measurements exist.
- Reuse existing model residency, ASR and TTS diagnostics where valid; do not confuse device diagnostics with full AI chat performance.

### F. Appearance modes
- Add persisted Light, Dark and Follow system choices; Light remains default for new users.
- Design a real dark palette; do not invert light colors mechanically.
- Adapt all major screen families, controls, dialogs, status/navigation bars and accessibility states.
- Theme changes must not interrupt recording, playback, model downloads/inference, speaker extraction or tests.

### G. Integration and delivery
- Complete code review and focused tests by work package; reuse only evidence whose full input/runtime scope is unchanged.
- At the coherent integration checkpoint, run required JVM, Android and ARM64 native gates without competing Gradle packaging jobs.
- Verify native libraries, APK integrity and checksum. Distinguish CI build, emulator checks and physical-device acceptance.
- Deliver version, exact source SHA, APK checksum, installation notes, known limitations and a test report. Do not claim ROG Phone 7 acceptance until it is actually performed.

## 3. Explicit exclusions / 1.1.3 backlog

- New product features not listed above.
- New learning curriculum/content expansion unrelated to 1.1.2 reliability or UI acceptance.
- Additional provider/model integrations or unrelated redesign concepts.
- Any proposed scope expansion must be recorded for 1.1.3 and approved separately. Defect, security, compatibility and acceptance-gap fixes remain allowed within 1.1.2.

## 4. Delivery order

1. Reconcile stacked branch/PR and current CI evidence; protect the 1.1.1 dependency.
2. Source audit and implementation map for UI, tool navigation, voice flow, test orchestration and themes.
3. Implement independent modules in small batches; parallelize read-only review and non-conflicting work, serialize edits to shared files.
4. Implement and integrate unified test center and automatic model activation checks.
5. Complete theme and screen-family visual integration.
6. Run focused regression suites and then the controlled full integration build.
7. Review APK/package evidence and provide the ROG Phone 7 test build.
8. Keep 1.1.3 closed until the 1.1.2 APK has been tested and feedback is assessed.

## 5. Non-negotiable truthfulness gates

- Code written != tested; compile success != functional acceptance.
- CI unit tests do not prove real JNI loading, intelligible speech, audible playback or device performance.
- No fabricated progress percentages, model-ready states, benchmark values or passed test results.
- No default upload of recordings, speaker embeddings, private learning history or vocabulary data.
