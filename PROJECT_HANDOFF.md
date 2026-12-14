# AI Italian App — Current Project Handoff

**Verified date:** 2026-12-14 (Europe/Rome)
**Repository:** `bolo40130/ai`
**Active work branch:** `feat/v1.1.2-speaker-perf`
**Application/source checkpoint:** `d166275489fda0691563a9f39517f93a8354df7e`
**Documentation/audit checkpoint before this handoff refresh:** `045e3e2979ca576f2227291f2952d7073178037a`
**Active release:** 1.1.2
**Current phase:** Stage 2 visual-first workstream (WP-A/WP-B) — first Tool Center/theme source batch committed; screen-family visual acceptance remains open. Stage 1 core runtime/test-orchestration exit gate also remains open and is being tracked separately.

> Treat this as a navigation snapshot, not live proof. On resume, verify the live branch tip, PR head/base, workflow runs and combined checks before editing. The source checkpoint above is the latest app-source fix recorded in this handoff.

## Controlling product goal and scope
- Required delivery: complete, integrated, installable ARM64 native-voice APK for ROG Phone 7 acceptance. Every included control must perform real behavior; UI-only/demo/mock output is not acceptable.
- Authoritative brief: `V1_1_2_DEVELOPMENT_PLAN.md`, section `1.1.2 Project Handbook — authoritative delivery contract`.
- Frozen scope: `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md` (WP-A–WP-G).
- Test architecture: `docs/TEST_ARCHITECTURE_V1_1_2.md`.
- UI direction: `docs/UI_DIRECTION_V1_1_2.md`.
- Final checklist/evidence ledger: `V1_1_2_FINAL_AUDIT_CHECKLIST.md`.
- Exclusions: no new product capability, provider integration, curriculum expansion, speculative model migration or unrelated redesign; route new ideas to 1.1.3.

## Dependency and PR state
- 1.1.2 branch is stacked on `feat/v1.1.1-gemini-groq-router`; preserve PR #138 and do not retarget to an older baseline.
- PR #139: https://github.com/bolo40130/ai/pull/139 — Draft; current head at last update was `0747115fdf622baeed85ccb59d5550a6b7b2845e`; base is `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- PR #140 (stale fork-point attempt) was closed after the protocol and handoff were incorporated directly into this active 1.1.2 branch; do not merge the stale PR.

## Implemented source areas (not equivalent to acceptance)
- Speaker import → preparation → MECT-B2 extraction → encrypted persistence/read-back and download continuation have source implementations.
- Silent native ZONOS3 PCM generation/validation exists; this is not AudioTrack playback or audible-quality acceptance.
- AI provider routing/readiness, cloud T01–T04 explicit provider/consent path, local Qwen T05/inference, response metrics and automatic model-activation hooks have source paths.
- Test Center has a serial coordinator, one user-facing suite entry, progress/cancel UI, bounded evidence ledger and shared history.
- Real runner map currently includes: `STORAGE-PERSISTENCE`, `ASR-MODEL-LOAD`, `TTS-NATIVE-PCM`, `SPEAKER-TTS-USABILITY`, `SPEAKER-IMPORT-READBACK`, `OCR-LOCAL-IMAGE`, `AI-T05`, `LOCAL-MODEL-LOAD`, `LOCAL-MODEL-INFERENCE`, `STABILITY-CANCELLATION`.
- `AI-T05` and `LOCAL-MODEL-INFERENCE` intentionally share one real local generation. Cloud `AI-T01`–`AI-T04` remain separately gated by provider selection and explicit confirmation; they are not silently invoked by the full-system suite.
- The OCR automated fixture verifies the bundled local ML Kit pipeline only; it does not prove recognition accuracy on representative real-world images.

## Known functional/acceptance gaps
- `STORAGE-BACKUP-RECOVERY` still has no independent unified runner. Decide whether to implement a safe isolated real runner or explicitly define the necessary user-led/manual acceptance path; do not mark it passed by inference.
- Physical/manual cases remain open: Italian/Chinese real microphone inference, microphone recording, TTS playback state, audible quality/listening and process/task restoration.
- Test-center case-to-runner semantics, individual-module selection, shared history, cancellation and navigation continuity still need focused validation.
- Tool Center category navigation exists, but final Scheme B visual acceptance, every feature-control audit and task-continuity checks remain open.
- Persisted Light/Dark/Follow system and product-wide screen-family redesign remain open.
- ROG Phone 7 performance A/B evidence has not been produced; no speedup claim is allowed.

## Latest UI implementation batch — 2026-12-14
- Prioritized WP-A/WP-B visual work before the first integration, per user decision. Non-conflicting Stage 1 audit work may continue in parallel; do not perform the first integration until both workstreams meet their gates.
- Added `ToolCategoryIconView.kt`: six consistent custom outline icons for AI/models, Voice Center, OCR, storage, settings and Test Center.
- Refined Tool Center landing hierarchy: editorial heading, compact responsive two-column category cards, consistent square-like card proportions, accessible labels and selectable ripple feedback; category pages now use concise divider-separated feature rows while preserving existing click destinations. The learning home now uses a calmer editorial heading and divider-separated action rows instead of a wall of equal-weight cards; all existing learning actions retain their original callbacks.
- Added semantic light/dark color tokens, native dark app/dialog themes, persisted `light` / `dark` / `system` theme resolution and a settings selector. Theme recreation is blocked while detected AI, ASR, TTS, voice import/preparation, backup, model-install or Test Center work is active.
- UI commits: `b2063e2c1bd050cbfcf42e63c09fbf8654742332`, `6883bbec77162ab011965bb2bd084ec32a038a6a`, `ec9f16dc864d9fd8a6d725a8cebd5975127b7b6`, `ac940cdf1caa6e36480d51105eb379ce8f626556`, `9c989dbba218059a1058a84a8d562f312c383b46`, `5c240c1033af3df35edfa042508123672f74b9b1`, `a212d5f79d165d030c62034f6983e905b85fe20d`, `bea14ef2407bae04f6f6fc236d59809081e1ce13`, `54f286065d648a8a40b177f90f2a9021e440654d`, `2523a65d836441c7e3aa3d2dea3672a29e034e49`, `8a5210504a459e0abbb32b59b3bd8190dec54010`, `d166275489fda0691563a9f39517f93a8354df7e`.
- Source only: no Android compile, screenshot review, automated UI test, emulator run or device acceptance has been performed for this batch. The visual system is not yet complete across the other screen families.

## Latest bounded source fix
- Fixed bilingual speaker-profile read-back aggregation: the case now passes only if every existing Chinese/Italian profile candidate validates; no profiles means Not tested; any partial failure means Failed.
- Added pure policy and unit-test source, and wired the real MainActivity runner to it.
- Commits: policy `3aef93b1e8ecfe9baac3a9c2fc2a322d78d88ef7`; tests `084012a0f29b26b3a8dc72392c506e1cb9221202`; app wiring `fbf9e3f6151346d46b356bc82881b43458ab8178`.

## Validation state at last verification
- Repository JUnit suite for the new policy: not run.
- Latest-source Android compile/instrumentation: not run.
- CI runs and combined status checks for the latest UI source checkpoint `d166275489fda0691563a9f39517f93a8354df7e`: none returned for push or pull_request events; combined status is empty.
- Earlier standard/native CI results belong to earlier commits and are not proof for current source.
- Final ARM64 APK artifact and SHA-256: not available/verified.
- Emulator and ROG Phone 7 acceptance: not completed.

## Next bounded tasks — visual-first, no early integration
1. Continue WP-A/WP-B screen-family implementation beyond Tool Center: chat, learning home/curriculum, vocabulary/review, OCR, Voice Center, provider settings, Test Center and general settings.
2. Complete Light/Dark/Follow system adaptation for each screen family, including dialogs, status/navigation bars, keyboard/insets, accessibility and task-continuity safeguards.
3. In parallel where file ownership permits, continue Stage 1 case-to-runner audit and close real runner/manual acceptance gaps; do not label them passed by inference.
4. Review the current UI batch for Kotlin/resource consistency, then run focused build/UI checks when a controlled validation environment is available. Do not claim compilation or screenshots until actually produced.
5. Perform the first coherent integration only after the visual workstream and Stage 1 runtime/test workstream both satisfy their exit gates; preserve PR #138 dependency and do not merge the stale PR #140.

## Required new-chat resume instruction
Read `DEVELOPMENT_RULES.md`, the active 1.1.2 handbook, frozen scope, test architecture, UI direction, `PROJECT_CONTINUITY_PROTOCOL.md`, this handoff and the final checklist. Verify live branch, HEAD, PR base/head and CI. Reconcile this file before editing. Continue only the next bounded task inside WP-A–WP-G; do not expand scope.

## Evidence levels
- Source: partial implementations exist; not all frozen criteria complete.
- Tests: incomplete and commit-specific; latest source not fully validated.
- Build: no verified build for the current candidate.
- APK: no final verified ARM64 APK.
- Device acceptance: not completed.