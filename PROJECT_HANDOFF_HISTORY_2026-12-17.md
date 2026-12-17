# AI Italian App — Historical Handoff Archive

> Archived verbatim from `PROJECT_HANDOFF.md` on 2026-12-17 before replacing it with a concise live handoff. This file is historical context, not the source of current status. For current work, read `PROJECT_HANDOFF.md` and verify live GitHub/CI state.

---

# AI Italian App — Current Project Handoff

**Verified date:** 2026-12-15 (Europe/Rome)
**Repository:** `bolo40130/ai`
**Active work branch:** `feat/v1.1.2-speaker-perf`
**Latest UI source checkpoint:** `6f05cb74c4c7517691633ac6e63ddeb099fdd414` (TTS module playback action); **latest chat source checkpoint:** `7d07872deacbe857afafb3f312192bad06f499b3`; performance recommendation card: `72b6b83c94a698fdb0b506da286b171e3cee13ee`
**Latest conversation-reliability source checkpoint:** `f8d86a90325fe4897a9ad573829a9ea032b80b2f`
**Latest functional-track source batch:** `54a1cbcfbfa98da904b3b8f106c93c819a4763ad`, `126dc5a262aa099ec08c7c1c665b2d181b3cf69b` (module-suite execution), `d8e4a859a32235d72c60f435f67ee4873b2f3203`, `290c9a6d07bf598685c5fe3093f68aeae8ed86b4`, `38b5766b438f4f010d98ced3a70c0dc662e194e9` (cloud AI/ASR entry points), `72b6b83c94a698fdb0b506da286b171e3cee13ee` (live runtime recommendation), and `6f05cb74c4c7517691633ac6e63ddeb099fdd414` (confirmed native TTS playback-state check)
**Latest version-plan checkpoint:** `9462c4746596ea5995afb8d9a508a2acedad2261` (confirmed native TTS playback-state path recorded)
**Active release:** 1.1.2
**Current phase:** Stage 1 and Stage 2 dual-track development (WP-A–WP-D/WP-A–WP-B) — UI and functional completeness proceed in parallel by independent module; module-level integration and focused acceptance follow each implementation. Both overall exit gates remain open.

> Treat this as a navigation snapshot, not live proof. On resume, verify the live branch tip, PR head/base, workflow runs and combined checks before editing. The UI source checkpoint above is the latest chat-screen source batch. The live branch tip may be a later documentation-only commit; always verify it before editing.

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
- PR #139: https://github.com/bolo40130/ai/pull/139 — Draft/open; latest application source checkpoint `6f05cb74c4c7517691633ac6e63ddeb099fdd414`; latest version-plan checkpoint `9462c4746596ea5995afb8d9a508a2acedad2261`; handoff and audit docs are refreshed after this source batch. Base remains `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`. Preserve the stacked dependency; do not merge.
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
- `STORAGE-BACKUP-RECOVERY` has no automated runner by design: an isolated runner against the production LocalMemoryStore could mutate real learning data. The case is now held as `NEEDS_PHYSICAL_DEVICE_CHECK` with explicit user-led instructions; successful restore must be tested only on a disposable/test dataset or after an independently secured backup. It remains open until evidence is recorded. Source batch: `afd8abb0373732e9292903fbf56311f7bcaa8fef`, `4cef7812be0baed3434d9920ccc749618ca93203`, `1af1ccaf1c48f54bb153dbf83c53108514ead1d0`.
- Physical/manual cases remain open: Italian/Chinese real microphone inference, microphone recording, TTS playback state, audible quality/listening and process/task restoration.
- The shared serial runner, selectable individual-module suites, cancellation path, shared evidence ledger/history and automatic model-activation smoke checks now have source implementations. Focused compile/runtime, cancellation, navigation-continuity and real-device validation remain open.
- Tool Center category navigation exists, but final Scheme B visual acceptance, every feature-control audit and task-continuity checks remain open.
- Persisted Light/Dark/Follow system and product-wide screen-family redesign remain open.
- ROG Phone 7 performance A/B evidence has not been produced; no speedup claim is allowed.

## Latest UI implementation batch — 2026-12-14
- Initial UI batch is now one active track, not a visual-only phase. Per the user's confirmed decision on 2026-12-14, UI refinement and functional implementation/audit proceed in parallel where file ownership and runtime dependencies are independent. For each module use: functional implementation/fix → UI refinement → module integration → focused tests/acceptance. UI may be iterated after real behavior is wired; do not wait for all UI before function work or all functions before UI work. Global integration remains gated by Stage 1 and Stage 2 exit criteria.
- Added `ToolCategoryIconView.kt`: six consistent custom outline icons for AI/models, Voice Center, OCR, storage, settings and Test Center.
- Refined Tool Center landing hierarchy: editorial heading, compact responsive two-column category cards, consistent square-like card proportions, accessible labels and selectable ripple feedback; category pages now use concise divider-separated feature rows while preserving existing click destinations. The learning home now uses a calmer editorial heading and divider-separated action rows instead of a wall of equal-weight cards; all existing learning actions retain their original callbacks.
- Added semantic light/dark color tokens, native dark app/dialog themes, persisted `light` / `dark` / `system` theme resolution and a settings selector. Theme recreation is blocked while detected AI, ASR, TTS, voice import/preparation, backup, model-install or Test Center work is active.
- UI commits: `b2063e2c1bd050cbfcf42e63c09fbf8654742332`, `6883bbec77162ab011965bb2bd084ec32a038a6a`, `ec9f16dc864d9fd8a6d725a8cebd5975127b7b6`, `ac940cdf1caa6e36480d51105eb379ce8f626556`, `9c989dbba218059a1058a84a8d562f312c383b46`, `5c240c1033af3df35edfa042508123672f74b9b1`, `a212d5f79d165d030c62034f6983e905b85fe20d`, `bea14ef2407bae04f6f6fc236d59809081e1ce13`, `54f286065d648a8a40b177f90f2a9021e440654d`, `2523a65d836441c7e3aa3d2dea3672a29e034e49`, `8a5210504a459e0abbb32b59b3bd8190dec54010`, `d166275489fda0691563a9f39517f93a8354df7e`.
- Source only: no Android compile, screenshot review, automated UI test, emulator run or device acceptance has been performed for this batch. The visual system is not yet complete across the other screen families.

## Latest functional-track correction — safe backup/recovery acceptance (2026-12-14)
- `STORAGE-BACKUP-RECOVERY` was registered but had no MainActivity runner. Rather than risk an automated restore against live learning data, it is now explicitly user-led (`physicalDeviceOnly = true`) and remains `NEEDS_PHYSICAL_DEVICE_CHECK` in the unified suite.
- The orchestrator reason now states that the user must choose the backup and verify data before/after; no automated overwrite of real learning data occurs. A focused test asserts that automated evidence cannot mark the case Passed.
- Manual acceptance requires a separate encrypted backup, correct/wrong-password checks, restore only on a disposable/test dataset or after independent protection of current data, and verification that conversations/private facts/local voice profiles remain intact. Backup creation alone is not restore acceptance.
- Source changed: `TestCenterPlan.kt`, `TestCenterOrchestrator.kt`, `TestCenterPlanTest.kt`. Test source only; not executed, not compiled, and not device-accepted.

## Latest bounded source fix
- Fixed bilingual speaker-profile read-back aggregation: the case now passes only if every existing Chinese/Italian profile candidate validates; no profiles means Not tested; any partial failure means Failed.
- Added pure policy and unit-test source, and wired the real MainActivity runner to it.
- Commits: policy `3aef93b1e8ecfe9baac3a9c2fc2a322d78d88ef7`; tests `084012a0f29b26b3a8dc72392c506e1cb9221202`; app wiring `fbf9e3f6151346d46b356bc82881b43458ab8178`.

## Latest conversation reliability module — 2026-12-14
- Completed a bounded source-level pass over the AI chat turn lifecycle and local conversation memory path. The current user message is excluded from both full and privacy-limited model history because it is sent separately as the active request; only the final matching user turn is removed.
- Tightened history de-duplication: remove an exact current-turn match, or a stored 3,000-character prefix only when the persisted message is at the actual storage cap. A shorter historical message that merely prefixes the current message is retained.
- Added six focused `ConversationHistoryPolicyTest` cases for exact exclusion, earlier duplicate preservation, nonmatching tails, short-prefix preservation, true storage truncation and blank requests. Test source is present but has not been executed.
- Empty model completions do not count as successful cloud turns and do not release an attached teaching image; the image and draft remain available for retry. Interrupted/error partial answers are persisted with an explicit incomplete marker and that marker is now also visible in the live chat bubble.
- Reviewed serial memory writes, pending-draft ownership, history snapshot/revision ordering, restore refresh guards and rolling-summary commit cursor checks. Newer drafts are preserved; successful completion clears only its matching draft; compaction commits only when its source message still exists and enough recent messages remain.
- Source commits in this bounded pass: `00080192354a60953668166f2b85c663c6fd51e5` (history matching), `2389b19b4ce2dac5a3e8a9655437abadb162816e` and `3fd367cebc59116b5222972266fab82b9d20c4e9` (focused policy tests), `f8d86a90325fe4897a9ad573829a9ea032b80b2f` (incomplete-reply UI label). Earlier turn-context fixes remain in the same PR.
- This is source review and implementation, not acceptance: JUnit, Android compilation, streaming race tests, cloud/local live calls, emulator, APK and ROG Phone 7 checks remain unperformed. The next bounded UI module is the chat/AI-teaching screen family; inspect and preserve these callbacks before visual refinement.


## Latest chat / AI tutor UI source batch — 2026-12-15

- Inspected the actual chat screen and preserved the existing MainActivity callbacks/state paths for message creation, encrypted conversation restoration, provider routing, local fallback, streaming, image attachment/OCR, voice conversation, stop/cancel, retry retention, copy and TTS playback.
- Source commits: `51990f3eea4bbf0f48898e1df1a0dec6f8c0e8d0` and `758ed835b3a673336c390ce54b224379aafad452`.
- Added a compact tutor identity/header, a grouped runtime-status surface, sender labels outside message bubbles, a more distinct assistant surface in Light/Dark themes, and visible “正在生成回复…” text while the first streamed chunk is pending.
- Source-only. No Android compile, JVM/instrumentation tests, screenshot review, emulator run, APK build or ROG Phone 7 acceptance has been performed. Chat screen-family visual acceptance remains open.
- Next bounded UI task: inspect/validate Light and Dark rendering with keyboard open/closed; verify message alignment, scrolling, composer and attachment/microphone/send/stop controls, image retry, streaming, provider-switch/error/cancel states and TalkBack labels. Preserve real behavior and make focused corrections only.


## Chat composer follow-up — image-only send path — 2026-12-15

- Source review found that an image-only attachment left the primary composer action in voice-chat mode because its state was derived only from text presence.
- Fixed in `0da6c826d0cc9d9a72d7329fc93a855139f71efd`: selected image or text now selects the send action; image-only taps use the existing `sendMessage()` path; preview add/remove refreshes the icon and accessibility label.
- Static source inspection confirmed that `sendMessage()` creates the existing image-analysis prompt for an empty text field and continues through local OCR and the Gemini authorization/routing checks. No runtime test is claimed.
- The chat UI source batch is implemented but not accepted. No Android compile, unit test execution, screenshot review, emulator run or physical-device test has been performed. The current GitHub connection exposes no workflow-dispatch action; the repository's manual validation workflow is reserved for the approved integration checkpoint.
- Do not move to the next screen family yet. Complete rendered Light/Dark and keyboard open/closed review, then focused interaction acceptance for send/attachment, image retry, streaming, cancellation, scroll and accessibility. After this chat module is accepted, ask the user which module to take next.



## Latest chat image attachment lifecycle hardening — 2026-12-15

- Added a direct **移除图片** action beside rotate/crop; all image removal entry points now share one cleanup path that clears image bytes, invalidates OCR ownership and restores edit controls.
- Added monotonic image-operation ownership. Removing/replacing an image invalidates in-flight transforms and preparation tasks; stale success/error callbacks cannot wedge the editing state or overwrite a newer image's UI state.
- Replacement preparation restores rotate/crop/remove controls. Attachment replacement/removal is blocked while a chat turn is actively using the selected image, preventing an in-flight request from losing its image bytes.
- Source commits: `8b0f28fa4bbce02ddd764f12652c2067f5502399`, `59d8be767b6501751804905f55d9a5fec6848402`, `ce4ca4c809a124409822730fe666045c9ee9d387`.
- Static source/diff review only. No Android compile, JUnit execution, screenshot review, emulator run, APK build or ROG Phone 7 acceptance has been performed. Chat module status: **source implemented; runtime and visual acceptance open**.
- Next acceptance: build this exact branch head; exercise image-only send, remove/replace during OCR or image transform, rotate/crop then send, failed Gemini authorization and retry retention, and attachment mutation during an active image request. Review Light/Dark and keyboard open/closed chat screenshots. Keep global integration gated until evidence is recorded.


## Latest functional-track follow-up — speaker TTS usability

- Added a separate speaker TTS eligibility outcome policy, focused unit-test source and a MainActivity runner so speaker usability is not conflated with silent native PCM generation.
- Commits: `d6ceea2a9951fe51831dae7f2db7bea947084250`, `c3e6adc10bcec5b0aebb8bf557c17bf6aa3de5bc`, `45d72b8d5487a1dbc03469ace78557ecb8f140dc`.
- Source/test source only. The test has not been executed; no Android compile, audio playback or device listening acceptance is claimed.

## Validation state at last verification
- Repository JUnit suite for the new policy: not run.
- Latest-source Android compile/instrumentation: not run.
- At application-source checkpoint `6f05cb74c4c7517691633ac6e63ddeb099fdd414`, the live pull-request workflow query returned 0 runs and combined commit status returned 0 entries. No standard Android compile/JUnit or ARM64 native build evidence exists for this source. The latest known successful native-enabled ARM64 Debug build is older commit `b4a792db484e3677c4d36e00766f159d47a313c1` (run `49332400608`); it is not the current candidate and must not be delivered as final.
- Earlier standard/native CI results belong to earlier commits and are not proof for current source.
- Final ARM64 APK artifact and SHA-256: not available/verified.
- Emulator and ROG Phone 7 acceptance: not completed.

## Next bounded tasks — dual-track, module-by-module
1. Functional track: continue Stage 1 case-to-runner audit, with priority on safe `STORAGE-BACKUP-RECOVERY` behavior, TTS bilingual profile coverage and real runner/manual acceptance gaps. Never label unexecuted cases passed.
2. UI track: next bounded family is chat/AI teaching. Inspect its actual callbacks and loading/streaming/error/empty/cancel states, then refine the real screen without replacing working behavior with static placeholders.
3. For each module, close the loop: implement/fix real behavior → refine its UI → connect the module → run focused checks and record evidence/gaps. Avoid simultaneous edits to shared files.
4. Continue theme coverage, accessibility, dialogs, system bars, keyboard/insets, loading/error/empty/success states and task-continuity safeguards as each screen family is touched; reserve cross-app polish for final visual pass.
5. Keep PR #139 Draft and preserve PR #138 dependency. Do not perform global integration until Stage 1 runtime/test and Stage 2 visual/navigation gates both pass; do not merge stale PR #140.

## Required new-chat resume instruction
Read `DEVELOPMENT_RULES.md`, the active 1.1.2 handbook, frozen scope, test architecture, UI direction, `PROJECT_CONTINUITY_PROTOCOL.md`, this handoff and the final checklist. Verify live branch, HEAD, PR base/head and CI. Reconcile this file before editing. Continue only the next bounded task inside WP-A–WP-G; do not expand scope.

## Evidence levels
- Source: partial implementations exist; not all frozen criteria complete.
- Tests: incomplete and commit-specific; latest source not fully validated.
- Build: no verified build for the current candidate.
- APK: no final verified ARM64 APK.
- Device acceptance: not completed.

## Latest Stage 1 source batch — independent module test-suite execution — 2026-12-15

- Added a shared `runTestCenterSuite(cases, title)` path. The full-system button still runs the complete frozen registry; each module detail page now launches its own `TestCenterPlan.individualModuleCases(module)` subset through the same serial orchestrator.
- Module suites reuse existing real runners, cancellation, per-case evidence persistence and shared history. Cloud AI cases still require their separate consent path; physical-device-only cases remain Needs physical-device check; unconnected runners remain Not tested.
- Source commits: `54a1cbcfbfa98da904b3b8f106c93c819a4763ad`, `126dc5a262aa099ec08c7c1c665b2d181b3cf69b`.
- Static source verification: latest MainActivity blob `2694246de8d6d383ff4f903534b28f3bafd81b1c`; branch and PR #139 head `126dc5a262aa099ec08c7c1c665b2d181b3cf69b`. Full-system and module-suite entry points are present; no old method references remain.
- Not verified: compile, JUnit, UI screenshots, emulator, CI, APK, device. This is not a claim that every module runner is implemented or that the Test Center is accepted.
- Continue Stage 1/WP-D gaps and the existing chat UI acceptance gate. Do not merge PR #139 or bypass PR #138.


## Chat image preparation/send ordering — 2026-12-15

- Added `tutorImagePreparationInProgress` to distinguish image decoding/compression from image editing. The composer now refuses to send while the selected image is still being prepared, preserving the text draft until the attachment is ready.
- Preparation state is cleared on the active operation's success, failure, executor rejection or explicit removal; stale operations cannot clear the state of a newer selection.
- Source commit: `7d07872deacbe857afafb3f312192bad06f499b3`.
- Static source review only; compile, tests, rendered UI, emulator, CI, APK and device acceptance remain open. Add this race to the pending chat acceptance checks.


## Latest Stage 1 source batch — in-center cloud AI and bilingual ASR — 2026-12-15

- AI-routing module details now expose the existing explicit-consent Gemini/Groq T01–T04 path. Provider eligibility is rechecked, four requests require a second confirmation, and results remain provider-specific in the shared Test Center ledger/history. The full-system suite still does not silently send cloud requests.
- ASR module details now expose Italian and Chinese real-microphone checks through the existing runtime preparation, permission, recording, Whisper inference and cancellation path.
- Actual microphone language results now carry `PHYSICAL_DEVICE` evidence. A successful capture separately records `ASR-DEVICE-RECORDING` with non-sensitive sample-count/device metadata only; PCM and transcript are not persisted.
- Source commits: `d8e4a859a32235d72c60f435f67ee4873b2f3203`, `290c9a6d07bf598685c5fe3093f68aeae8ed86b4`.
- Static source review only. No Kotlin compile, JUnit, instrumentation, emulator, CI, APK or ROG Phone 7 acceptance is claimed. Manual microphone/recognition outcomes remain unverified until exercised on the target device.


## ASR evidence classification follow-up — 2026-12-15

- The real-microphone probe now detects common Android emulator build fingerprints and records `EMULATOR` evidence there. Only non-emulator devices are eligible to satisfy the device-only pass policy.
- Source commit: `38b5766b438f4f010d98ced3a70c0dc662e194e9`.
- Static source only; no compile, JVM test, emulator run or ROG Phone 7 acceptance is claimed.


## Performance Center live recommendation — 2026-12-15

- Added a live plain-language runtime recommendation card to the unified performance/Test Center screen. It refreshes with the existing live device snapshot and interprets current memory pressure, thermal state and last persisted chat+ASR/three-runtime test results.
- The recommendation is advisory only; the UI explicitly states it will not automatically load or unload models.
- Source commit: `72b6b83c94a698fdb0b506da286b171e3cee13ee`.
- Source-only verification; build, screenshot, emulator, CI, APK and ROG Phone 7 checks remain open.


## Latest functional/UI refinement — 2026-12-15

- Performance/Test Center now displays a plain-language runtime recommendation derived from live memory pressure, thermal state, model residency and the most recently persisted chat+ASR / three-runtime probe outcomes. It is advisory and does not change model residency automatically.
- Source commit: `72b6b83c94a698fdb0b506da286b171e3cee13ee`.
- Plan/checklist documentation commits: `39d9922b4e9bce08e3461dfd0e0c4e59c2c8c414`, `761522ca60de7e2780305d5146eedc2892ff67e4`, `6c4327862ddc5229cc1a39681c1bb8ee92040cc1`; this status reconciliation follows.
- Current branch and PR #139 remain open/Draft and stacked on the 1.1.1 router branch. No merge or final build has occurred.
- All changes in this batch are source/documentation only. Kotlin/Android compile, unit tests, screenshot review, emulator, CI, ARM64 APK and ROG Phone 7 acceptance remain unverified.


## Live repository reconciliation — 2026-12-15 (supersedes earlier 70a79f checkpoint)

- Live repository: `bolo40130/ai`; active branch: `feat/v1.1.2-speaker-perf`.
- Live PR: [#139](https://github.com/bolo40130/ai/pull/139), Open / Draft; base `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`; exact live PR head SHA at reconciliation: `6248f1cc3f10c182fbdc1ad40abd60c738704cdc`. Preserve PR #138 dependency; do not merge or retarget.
- Compared the latest behavioral application-source checkpoint `6f05cb74c4c7517691633ac6e63ddeb099fdd414` with live head `6248f1cc3f10c182fbdc1ad40abd60c738704cdc`: 4 commits ahead, 0 behind. Changed paths since that source checkpoint are handoff/plan/audit documentation plus a MainActivity KDoc-only clarification of the existing TTS PCM/playback distinction. No application behavior changed after `6f05cb74c4c7517691633ac6e63ddeb099fdd414`.
- Current source checkpoint includes the later chat reliability and UI work, Gemini/Groq routing/failover policy, conversation-history context policy, Test Center module-suite wiring, consent-gated cloud tests, bilingual physical-microphone ASR checks, performance recommendation, and explicit native TTS playback-state action. All remain source-level evidence only.
- Latest-head GitHub Actions query: 0 pull-request runs and 0 push runs for `6248f1cc3f10c182fbdc1ad40abd60c738704cdc`; combined commit status has 0 entries (state `pending`). No current-head Android compile, JUnit, instrumentation, CI build, APK or device acceptance is verified. Older successful builds remain inapplicable.
- PR #139 remains Open / Draft, 48 changed files, 363 commits; PR #138 remains the required stacked dependency.
- Stage 1 source audit: the speaker preparation path now checks foreground state before heavy work and before committing extracted features, uses indeterminate progress for native extraction, and unloads MECT-B2 in a `finally` block even when native load throws/returns false. This addresses the earlier source-review concerns, but tests and device behavior remain unverified.
- TTS bilingual coverage gap: `runTestCenterTtsPcmCheck(playAudio = true)` currently chooses only the first usable profile in fixed `it`-then-`zh` order. A successful playback therefore covers one language only; it cannot by itself prove both Chinese and Italian playback. The final gate requires evidence for both languages, so the implementation must either run both in one guarded sequence or provide separately attributable per-language results before `TTS-PLAYBACK-STATE` is accepted.
- Test Center: 10 ordinary automated case IDs have corresponding real runner adapters; cloud AI T01–T04 remain separately consent-gated; physical/manual cases remain held. `STORAGE-BACKUP-RECOVERY` intentionally has no automated runner because restoring into the live LocalMemoryStore could mutate real user data; it is marked physical/manual and must use a disposable dataset or an independently secured backup.
- Chat remains source-implemented but not accepted: no Light/Dark or keyboard open/closed screenshots, no runtime interaction, and no exact-head build. Image-only send, attachment remove/replace generation guards, pending-image send ordering, streaming/interruption history and provider status still need focused validation.
- UI remains partial: Tool Center/Learning home and chat received source refinements; full screen-family visual acceptance, accessibility/font-scale, settings persistence and navigation continuity remain open.
- Next bounded task: continue source-level Stage 1 correctness review and focused test-gap closure without expanding frozen WP-A–WP-G; keep the chat screen-family acceptance gate open. Do not start global integration or final APK packaging until Stage 1 runtime/test and Stage 2 visual/navigation gates pass. Ask the user before any real-data restore test or ROG Phone 7 manual acceptance.
- Evidence levels at this live head: Source = implemented/partially audited; Tests = not run on this head; Build/CI = no run; APK = no verified candidate artifact; Device acceptance = not completed.


## Voice/TTS focused continuation — 2026-12-15
- User priority: focus AI voice cloning and spoken output (AI speaking), especially reliable cloned voice and Chinese/Italian朗读.
- Source audit confirmed the app already has a real local ZONOS3 native synthesis path, MECT-B2 speaker embeddings, encrypted per-language voice assets, AudioTrack PCM playback and Android system TTS fallback. Current voice profile UI imports an existing authorized audio file; it does not yet provide in-app recording. The native TTS model pair is approximately 1.04 GiB; target-device memory, thermal and latency behavior remain unverified.
- Fixed the known TTS playback evidence gap in source: playback-state checks now enumerate every configured language profile in deterministic Italian-then-Chinese order, refuse to run if any configured profile is incomplete/invalid, synthesize a distinct utterance per profile, validate PCM, play each through AudioTrack and wait for each playback head target. One configured profile is checked once; two configured profiles must both pass before the single result can pass.
- Added a pure policy helper and JVM test coverage for deterministic ordering, single-language setup, empty setup and refusing to hide an incomplete second profile.
- Bumped `TTS-PLAYBACK-STATE` to revision 2 and estimated duration 30 seconds. Human listening acceptance remains a separate requirement; AudioTrack completion is not proof of voice naturalness or intelligibility.
- Implementation commits: `3137de7782e68e97d87c26f96c30659846cc9565`, `1c51ed7634e6032c85f2640c31bc3c5aff3967d8`, `8a93e0a26c407ef167b5bca7257ef66e5339a014`, `f6f808eda5e65355a427fd8afef90b21a2356739`, `67b32f4e43541c06d1049daa47da4abf401c82e3`, `cca7fc7f2488fcd0cfcb4876d6b57c81abe55c96`.
- Static source review only. Latest source commit has no GitHub Actions push run. No Kotlin compile, JVM tests, instrumentation, native build, APK or ROG Phone 7 playback/listening acceptance has been run or verified.
- User decisions (2026-12-15): (1) do NOT add in-app recording; Android document-picker import is the only voice-clone sample input. (2) Do NOT build ordinary AI/system-TTS reading or switch between ordinary and cloned voices. Voice output is clone-only. Next bounded voice work: improve import validation/error feedback, speaker extraction reliability, cloned-voice accuracy and Chinese/Italian cloned-voice reading, including chat auto-speak. If clone/model is unavailable, report that state clearly; never silently substitute an ordinary voice. The separate offline-ASR microphone capture remains in scope. Keep 1.1.2 delivery gates; do not claim device-ready cloned speech until native ARM64 build and real-device bilingual playback/listening gates pass.


## Voice profile input decision — 2026-12-15
- User explicitly confirmed that in-app recording is not needed; importing an existing audio file is sufficient.
- Keep Android system document-picker import as the only voice-clone sample acquisition flow. Do not implement an in-app recorder or additional recording UI.
- Preserve the existing separate microphone capture for offline ASR; this decision applies only to voice-clone profile creation.
- Focus remaining work on imported-audio validation, speaker extraction reliability, cloned-voice similarity/pronunciation/prosody and bilingual ZONOS3 synthesis/playback, plus chat auto-speak through the clone only. Ordinary TTS fallback and voice switching are out of scope.


## Voice output scope decision — clone-only (2026-12-15)
- [x] User confirmed ordinary AI reading is unnecessary; concentrate on cloned-voice accuracy and reading.
- [x] No ordinary/system TTS reading path as a user-facing fallback; no automatic or manual switching between ordinary and cloned voices.
- [ ] Audit existing playback/chat controls so every speech action requires a valid cloned voice profile and uses the matching language profile.
- [ ] When clone profile/model/runtime is unavailable, show a clear actionable unavailable/error state; do not play an unrelated default voice.
- [ ] Prioritize voice similarity, Chinese/Italian pronunciation, prosody, pauses, long-text stability, interruption and chat auto-speak quality.
- Offline ASR microphone capture is unaffected. Voice-clone samples remain import-only; no in-app recording UI.


## Clone-only playback implementation checkpoint — 2026-12-15
- User confirmed ordinary AI/system TTS reading is unnecessary. Cloned voice is the only supported speech output; do not switch between ordinary and cloned voices.
- MainActivity's system-TTS playback fallback helpers are now fail-closed adapters: they release any queued lease and report that clone playback is unavailable; they do not call `TextToSpeech.speak`.
- Streaming/chat auto-speak fallback and manual read-aloud fallback no longer invoke Android system speech. Missing language profile/model or native generation/playback failure stops speech and reports an unavailable/error state.
- Mixed-language manual reading now stops on the first failed clone segment rather than continuing via a substitute voice. Successful segments use the corresponding `zh` or `it` cloned profile.
- Source commits: `b46363d4ee838283181ad86deb95a0184007bbbc`, `34547f68fb706b01bb2f496df7d5480392520dee`, `49ceda649eb2442c2edab2d76417e8bc03c07670`.
- The Android `TextToSpeech` object/lifecycle scaffolding still exists in MainActivity, but the inspected playback paths no longer invoke `TextToSpeech.speak`; removing all unused initialization/stop scaffolding is a separate cleanup, not required for the fail-closed output behavior.
- Source-only checkpoint: no Kotlin compile, JUnit, Android instrumentation, native build, APK or ROG Phone 7 playback/listening verification has been run for these commits. Verify exact branch head and run focused checks before claiming runtime behavior.


## Clone-only implementation progress (2026-12-15)
- Removed Android `TextToSpeech` engine initialization, listener, utterance callbacks, lifecycle shutdown and every direct system-TTS `speak()` call from `MainActivity`.
- Chat message read-aloud and streaming auto-speech now use the native cloned-voice path only. Missing language profile/runtime or native synthesis/playback errors report an unavailable state; no default voice is substituted.
- Added `VoiceProfileGenerationPolicy.canUseClonedOutput` and unit-test cases requiring the native runtime plus every matching language profile.
- Renamed the former system-voice language setting to speech-recognition default language; cloned reading chooses its language profile from the text and does not rely on that setting.
- Source changes are committed, but Kotlin/JUnit/Android/native builds and device listening have not yet been run. Verify actual clone voice accuracy and playback on ROG Phone 7 before claiming acceptance.


## Latest clone-only voice checkpoint — 2026-12-15
- Current source checkpoint: `ac53377226b1bc37104dfddfa5175c0811d32814`.
- `MainActivity` no longer imports, initializes, speaks through, or shuts down Android `TextToSpeech`; manual AI-message read-aloud and streaming chat auto-speech are clone-only.
- Missing model/profile and native synthesis/playback errors stop the clone path with an explicit reason. Chinese and Italian text require the matching cloned profile; mixed-language read-aloud stops when a required profile is missing or fails.
- Voice settings now explicitly explain clone-only output and that missing language profiles do not fall back to a system voice. The speech-language preference is labeled as an ASR default only.
- Imported-sample quality errors now guide the user to select a better existing audio file; no in-app voice recorder has been added. Offline ASR microphone capture remains unchanged.
- `VoiceProfileGenerationPolicy.canUseClonedOutput` and its JVM test source enforce native-runtime availability plus all required language profiles.
- No Kotlin compilation, JUnit execution, Android instrumentation, native ARM64 build, APK artifact or ROG Phone 7 subjective listening acceptance is verified. Current-head GitHub Actions push/PR run lists were empty.

- Earlier UI-copy commit `94dde1e035dddc60fb2b639c5aceeac95ab1393c` added clone-specific wording to the continuous voice-chat accessibility description; this was superseded by source commit `4123aca4ca81366f12af8d2ae763a9e1a8f53ed3`, which restores concise action-only wording per the user's preference.


## Chat read-aloud interface copy decision — 2026-12-15
- User preference: keep everyday chat/read-aloud UI concise; do not label the playback button or continuous-chat accessibility description with "cloned voice" or other implementation detail.
- Updated the continuous voice-chat contentDescription to describe only the action. The actual speech implementation remains clone-only, with no ordinary/system voice fallback or switching.
- Source commit: `4123aca4ca81366f12af8d2ae763a9e1a8f53ed3`; plan/checklist documentation commits: `60dd0851f4032123ac26e2a40ecc170145c5c0fc`, `4203b34eca9554b4ce0d3ecb6a793fdb89324232`.
- No Kotlin compile, TalkBack/device review, CI, APK or ROG Phone 7 acceptance has been run for this copy change.


## Cloned voice fidelity priority reaffirmed — 2026-12-15
- User clarified that the remaining focus is actual voice similarity and audible quality/accuracy, not merely a working clone pipeline. Follow the updated 1.1.2 plan/checklist: review audio preparation/resampling, MECT-B2 features, ZONOS3 synthesis defaults and real AudioTrack output; then compare imported reference vs generated Chinese/Italian speech on ROG Phone 7 with fixed short/long scripts.
- Keep subjective listening separate from PCM validation and playback-head completion; do not invent a numeric similarity percentage.
- Chat UI remains minimal: message speaker icon/action only, no visible "clone voice" labels; keep diagnostics in Voice Center/settings. Clone-only routing and no ordinary/system TTS fallback remain unchanged.
- No in-app recorder, voice switching or upload of source audio/embeddings. No quality improvement, build, APK or device acceptance is claimed by this documentation update.
- Plan commit: `a5767ee7c0f2578e745b42e924eb972750ab83da`; audit commit: `b6db767d95a1fbc40abafa93355b227fea9fbba5`.


## Speaker-reference resampling implementation — 2026-12-15

- Source commit: `0eb34e5c0ab76a29c7457241a28f48c3eeea57a8`. `VoiceAudioPreprocessor` uses `StreamingPcm16Resampler`, a 64-tap Blackman-windowed sinc low-pass converter with 1024 fractional phases and a fixed ring buffer, for TEN VAD's 16-kHz stream and for source-rate conversion where needed. MECT-B2 reference WAVs now preserve already-16-kHz input or use 44.1 kHz to activate the encoder GGUF's embedded canonical resampling kernel.
- Test source commits: `976019f9461bd97ef24c3d6e0fe2d415ab18c489`, `47246f6933a1f7dc8c4fa13f3f5a8636505c5000`. Added passband, near-Nyquist anti-alias, same-rate identity and single-sample boundary tests. These tests are written but not executed.
- Upstream pinned ZONOS3 registry reviewed: sampling defaults are temperature 0.75, top-k 80, top-p 0.69, min-p 0, repetition penalty 2.4, window 96, codebooks 6. Current JNI bridge uses these defaults and leaves loudness/fmax/speaking-rate condition buckets unknown; no unverified tuning was applied.
- The resampler change is not proof of improved speaker similarity or audible quality. Still required: run focused JVM tests and Kotlin compile, measure import/preparation performance on device, build native ARM64 APK, and complete fixed-script Chinese/Italian reference-vs-clone listening on ROG Phone 7. No APK or device pass is claimed.
- Chat UI, clone-only output, import-only samples and no-system-TTS-fallback decisions remain unchanged.


## Exact candidate-head reconciliation after resampler work — 2026-12-15
- Live PR #139 remains Open / Draft; base `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`; branch/PR head at this reconciliation: `7775ae1340c0cd3b06a5acee372036d4bddc8e77`.
- The resampler implementation and focused test-source changes are included in this head, followed by plan/audit/handoff documentation reconciliation. No branch retarget, merge or APK packaging occurred.
- Exact-head GitHub Actions push runs: 0; pull-request runs: 0; combined commit status entries: 0. No Kotlin/JVM test execution, Android compile, native ARM64 build, APK or ROG Phone 7 acceptance is verified.
- Next bounded action: run `VoiceAudioPreprocessorTest` plus Kotlin compile at this exact source head, then evaluate import processing time and listen to matched reference/generated Chinese and Italian samples. Keep synthesis defaults unchanged until those comparisons provide evidence.


## MECT-B2 model-resident reference resampling — 2026-12-15
- Upstream pinned `spk_embed` accepts 16 kHz or 44.1 kHz input. At 44.1 kHz it uses the exact torchaudio-derived polyphase kernel stored in the speaker-encoder GGUF; at 16 kHz it bypasses resampling.
- App preparation now keeps already-16-kHz sources at 16 kHz and writes all other selected source rates as 44.1-kHz mono PCM16. TEN VAD continues to consume its separate 16-kHz stream. JNI validates both supported sample rates and passes the actual sample rate into `spk_embed`.
- This supersedes the previous handoff statement that the prepared encoder WAV was always 16 kHz and the earlier assumption that the generic FIR was used for the final encoder resampling. The FIR now handles TEN VAD and source-to-44.1 conversion; the model-resident kernel performs canonical 44.1-to-16 conversion.
- Source commits: `4433a86311f55d5e68abd74832c83893dd485ef8`, `05d9d43fcd0414cf899bc5e39d7b11925fe2d546`, `793094165f2751c3a3827a6441060381894bb0e7`, `002a7c1c920df665f5c549bcc19eb4c07b672c25`, `92622f0a1677429c0a17b3e4c9e6dfe4a96f6a5a`, `48de4da8f24891f474a015e12bcbaac7535d418d`, `7cef18c1e6a03d60f9850cf238b5c374d5265c3d`.
- No Kotlin/JVM test execution, Android compile, native build, APK or target-device listening is verified. Next validation is focused tests + Kotlin/native compile, then target-device bilingual listening.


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


## Latest branch checkpoint — 2026-12-15
- Current branch head after speaker CFG candidate and chat-copy cleanup: `d0211c166481e01ea4ac121ca4879fa47c2ffe60` (PR #139 head matches; base remains `d1c27af8a6dd62460fc85f9629d2921a8fbda780`).
- Current source changes include MECT-B2 model-resident 44.1-kHz resampling alignment, native speaker CFG candidate scale 1.5, and chat speaker-button/status wording cleanup. Chat-area source scan found no clone terminology between the chat playback handlers; Voice Center keeps technical setup/diagnostics.
- Exact-head push runs: 0; pull-request runs: 0; combined commit statuses: 0. No Kotlin/JVM tests, Android compile, native ARM64 compile, APK packaging, or ROG Phone 7 listening has been verified. CFG 1.5 remains an unvalidated quality candidate and may increase inference time/memory.

## Latest bounded speech-path audit — 2026-12-15
- Reviewed the active branch's `native_tts_jni.cpp`, `NativeVoiceEngine.kt`, `MainActivity.kt`, `SpeechSegmenter.kt` and `VoiceLanguageSegmenter.kt`.
- The JNI bridge has one `zonos3_generate` call site and it uses the shared `kSpeakerCfgScale=1.5f` candidate. Manual read-aloud, streaming chat speech and Test Center synthesis all route through the same native generation API; the diagnostic calls therefore also use 1.5, not a separate A/B baseline.
- App text segmentation currently caps Chinese-containing pending text at 42 characters and Italian-only text at 90 characters; JNI separately caps generated frames at 180 (documented in source as about 12 seconds) and rejects decoded PCM above 15 seconds. Character limits are practical guards, not a guarantee of speech duration or a proof that every utterance fits the frame budget.
- Added focused `SpeechSegmenterTest` coverage for Italian `dott.` abbreviation handling and long Italian text chunk bounds/content continuity. Test source commit: `e8574d252955099bb0299f908107b84a38be1601`.
- Next acceptance remains a matched-seed 1.0-vs-1.5 comparison on ROG Phone 7, with fixed Chinese/Italian short and long scripts and measured latency/peak memory plus subjective timbre, pronunciation, prosody, pauses and intelligibility.
- No Kotlin/JUnit execution, Android compile, ARM64 native build, APK or physical-device listening is claimed. Exact-head workflow/status evidence is still absent for the previously tracked candidate SHA; refresh the live PR head before any delivery claim.

## Voice Center matched-seed CFG A/B control — 2026-12-15
- Added a Voice Center-only comparison action; the existing Test Center TTS playback-state check remains separate. The user selects an existing usable Chinese or Italian speaker profile and explicitly confirms playback.
- The diagnostic generates and plays two samples in sequence using the exact same profile embedding, language, text and fixed sampling seed `20261215`: CFG 1.0 first, CFG 1.5 second. The pinned upstream `zonos3_sampling.seed` field is explicitly set for both calls.
- The native config setter accepts only CFG 1.0 or 1.5 and serializes changes with the native inference mutex. The app acquires the exclusive process work lease for the complete comparison and restores production defaults (CFG 1.5, seed 0) in `finally`, including cancellation/error paths.
- PCM buffers are released after each sample's playback rather than retaining both outputs simultaneously. No recording, network transfer or generated-audio persistence is involved.
- The test reports generation latency and PCM duration, but does not calculate or claim a voice-similarity score. Subjective listening is still required; run Chinese and Italian comparisons separately on ROG Phone 7, then compare reference audio.
- Source commits: native config `967d8552d8f4b51a232dfe246f04323f0d2bc985`, Kotlin bridge `108822eb8ec56ed2f5c28f3e5a50f8867ee6c5e1`, Voice Center action `228843d7c0d73d250af18813d382921464557ded`, lower-peak sequential buffer handling `8c98e5ec311f2e7c76252388ae389c62a3510ff4`, cancellation ordering `2d1c219a89a7b20715d50dc546934b19dd38b9f6`.
- No Kotlin/JVM tests, Android compile, native ARM64 build, APK or device listening is claimed.

## Latest Voice Center CFG A/B implementation checkpoint — 2026-12-15
- Branch head before this handoff refresh: `cb6a335ddafe8dc0580b62cfc30a7472f1797ccf`; PR #139 remains Open / Draft with base `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- Implemented a Voice Center-only matched-seed CFG A/B action for a selected usable `zh` or `it` speaker profile. It uses the same embedding, language, fixed script and seed `20261215`, plays CFG 1.0 first and CFG 1.5 second, and reports synthesis latency and PCM duration.
- Native diagnostic config changes are serialized by `g_tts_mutex`; the app holds the exclusive `AppWorkGate` lease for the complete pair. The native config is restored to production CFG 1.5 / seed 0 in `finally`, including cancellation and error paths.
- PCM is generated and played one variant at a time; each output buffer is zeroed before generating the next variant. This avoids retaining both generated outputs together.
- Source commits: `967d8552d8f4b51a232dfe246f04323f0d2bc985`, `108822eb8ec56ed2f5c28f3e5a50f8867ee6c5e1`, `228843d7c0d73d250af18813d382921464557ded`, `8c98e5ec311f2e7c76252388ae389c62a3510ff4`, `2d1c219a89a7b20715d50dc546934b19dd38b9f6`.
- Exact candidate-head CI evidence checked at `cb6a335ddafe8dc0580b62cfc30a7472f1797ccf`: zero push runs, zero pull-request runs, zero combined status entries. The native and Android workflows intentionally do not run on this feature branch; they are reserved for the integration checkpoint or manual dispatch, and no dispatch action is available through the current GitHub connection.
- No Kotlin/JVM tests, Kotlin compile, Android build, native ARM64 build, APK or ROG Phone 7 listening is claimed. Next gate: build on the approved integration/manual-dispatch path, then run Chinese and Italian A/B listening on device and compare each result with the original imported reference audio.

## Voice Center placement correction — 2026-12-15
- The matched-seed CFG A/B button is placed directly in the `我的声音（仅保存在本机）` Voice Center section, below the Chinese and Italian profile controls. It is not a Test Center control.
- The Test Center retains only its separate PCM / AudioTrack playback-state diagnostic. This keeps subjective voice-parameter comparison beside the user's speaker profiles and model setup.
- UI placement source commit: `965b0412d4c4e4e27cae576d72ca845277e2f78c`.
- No build or device acceptance is implied. Branch head before this handoff refresh: `965b0412d4c4e4e27cae576d72ca845277e2f78c`.


## CFG A/B runtime-config recovery hardening — 2026-12-15
- Source review found that the diagnostic CFG/seed are process-global. The A/B flow restores CFG 1.5 / seed 0 in its normal finally path, but a process interruption or failed restore could leave a temporary configuration in memory until the process exits.
- `unload_locked()` now always resets the native diagnostic configuration to CFG 1.5 / seed 0. This covers explicit runtime unload, reload preflight and failed-load rollback, so reloading the native runtime cannot inherit an interrupted A/B seed/configuration.
- Commit: `c111375607ebdaa9e90bc84ca1bd797043c337b6`.
- Source-only correction. No native compile, Android build, JUnit, APK or ROG Phone 7 verification has been run for this commit.


## 1.1.2 release-readiness reconciliation — 2026-12-15
- Live PR #139 is Open / Draft; its base remains `feat/v1.1.1-gemini-groq-router`. Latest feature-branch source checkpoint before this note: `9f463388ea631723075985074a048a00ed2c1c84`.
- CFG A/B source review: Kotlin path sets the generation ID before applying per-run config; native cancellation remains lock-free while generation holds `g_tts_mutex`; config setter, generation and unload are serialized; Activity `onStop()` calls the TTS probe cancellation path; PCM/embedding buffers are wiped and the exclusive lease is closed in worker cleanup. Runtime unload now resets CFG 1.5 / seed 0. This is static source review only.
- Current release blockers, not completed by source commits: (1) execute focused JVM tests including `VoiceAudioPreprocessorTest`, `SpeechSegmenterTest`, clone-only readiness and TestCenterPlan coverage; (2) compile Android/Kotlin and build JNI for ARM64 at one exact candidate SHA; (3) run Android unit/instrumentation workflows and verify APK package/version/ABI/signature/integrity/SHA-256; (4) install on ROG Phone 7 and verify bilingual profile import/readback, native PCM, AudioTrack playback, background/cancel/recovery, TalkBack and long-text segmentation; (5) complete reference-vs-generated Chinese/Italian subjective listening and matched-seed CFG 1.0/1.5 latency/memory/thermal comparison, then decide whether 1.5 remains the release default; (6) finish remaining cross-app release acceptance for UI/themes, Tool Center navigation/task continuity, unified test-center truthful evidence, local/cloud AI responsiveness and backup/privacy/recovery.
- CI for exact source SHA `9f463388ea631723075985074a048a00ed2c1c84`: push workflow runs 0; pull-request workflow runs 0; combined commit statuses 0. No workflow_dispatch capability is available through the current GitHub connection. No tests, compile, native build, APK or physical-device pass is claimed.
- The audit checklist contains historical and repeated open checkboxes from earlier work-package snapshots; do not treat its raw unchecked-item count as the count of distinct remaining release tasks. Use the frozen WP-A–WP-G gates and the concrete blockers above as the release summary.

## UI and AI performance audit — 2026-12-15

- Re-read the frozen 1.1.2 scope, development rules, AppDesignSystem.kt, current MainActivity.kt, TestCenterPlan.kt, TestCenterOrchestrator.kt, the two existing UI instrumentation suites and the performance advisor/diagnostic paths.
- UI source status: shared pale-blue/white and deliberately designed dark semantic palettes exist; Light/Dark/Follow system preference is persisted and resolved before Activity view construction; system bars use the selected palette; Tool Center has six category definitions, a two-column landing grid and category/feature navigation; learning home and tool actions use shared spacing, typography, borders and 44dp minimum tool-button sizing.
- UI acceptance gap: the existing navigation and settings instrumentation suites exercise real navigation and selected visible controls, but there is no dedicated appearance-mode instrumentation suite or screenshot/golden visual regression suite in the current test tree. Full screen-family checks for chat, lesson/curriculum, vocabulary/review, OCR, Voice Center, Tool Center, Test Center and settings still need actual-device/emulator visual review, including loading/empty/error/selected/disabled states, font scaling, touch targets, TalkBack, keyboard/insets and dialog/system-bar contrast.
- Theme-change behavior is guarded: the current UI refuses to recreate the Activity while AI, model, voice, backup/restore, playback or test work is active. This protects active work from interruption, but means the user must wait for active work to finish before changing themes; verify this interaction and retain the no-interruption guarantee.
- Added AppDesignSystemInstrumentedTest.kt in commit e5b4fd04f1aa4c21908702a43c5203facf920ea0. It covers persisted Light/Dark palette resolution, Follow system resolution against Android's current night configuration, and the shared tool-button 44dp/action-preservation contract. This is test source only; it has not been compiled or executed.
- Performance source status: local response telemetry exposes backend name, latest model-load timing, prompt/request-plus-memory character count, queue wait, memory-preparation time, inference first-chunk and total time, inference characters/second, end-to-end first chunk/total/throughput, PSS delta and peak PSS where supplied. Cloud provider test cases capture first-chunk and end-to-end timing separately. Device diagnostics also report available memory, app PSS, thermal state and model residency.
- Performance acceptance gap: telemetry is not a controlled benchmark. There is no verified ROG Phone 7 cold-vs-warm benchmark series with fixed short/medium/long prompts, repeat counts, backend/model identity and matched thermal/battery conditions. No measured latency/throughput or memory improvement is claimed. The legacy model-coexistence probe remains a distinct diagnostic from the unified case registry and should be reconciled with the frozen single-center orchestration before release.
- Test architecture source status: the versioned registry includes AI routing, local model, ASR, TTS, speaker profiles, OCR, storage and stability cases; the serial orchestrator truthfully records missing runners as not tested. The runner map and individual-module/shared-history behavior still need exact source-to-case and runtime verification.
- Next bounded work: (1) run the new appearance instrumentation suite only at the authorized focused validation gate; (2) complete the visual review by screen family and fix only concrete defects; (3) reconcile the legacy model-coexistence action with the unified test center without losing the useful device-residency diagnostic; (4) prepare the fixed ROG Phone 7 benchmark protocol and collect actual measurements before adopting tuning. No build, test pass, benchmark gain or device acceptance is implied by this audit.


## Chat message action touch targets — 2026-12-15
- Source review found the assistant message copy and read-aloud icon controls were laid out at 40dp, below the frozen UI direction's 44dp practical minimum.
- Updated both controls to 44dp without changing their callbacks, icon-only presentation, accessibility labels or clone-only speech routing. Commit: `92e9eafa57bf7e6fc59e5eb542011b5c7b95f93f`.
- Added `MainActivityNavigationInstrumentedTest.chatMessageActionsMeetMinimumTouchTarget`, which creates an in-memory assistant-message fixture and asserts both visible controls measure at least 44dp. Commit: `fcbb28dae0d3f4f4295e91a401f2141decdef69e`.
- Current-head focused CI is running; until it completes, the new instrumentation source is not yet compile-verified. This workflow compiles instrumentation Kotlin but does not execute the emulator test.
- Remaining chat acceptance: run the test on emulator, inspect keyboard open/closed and Light/Dark/Follow system screenshots, verify TalkBack announcements and streaming/loading/error/cancel behavior. No rendered screenshot, emulator interaction or device acceptance is claimed.


## Chat read-aloud status copy refinement — 2026-12-15
- A further chat-area scan found the single-language path still exposed implementation-specific phrasing ("using your Chinese/Italian voice") in progress and completion statuses, unlike the already-neutral mixed-language path.
- Replaced those two chat status strings with `正在生成语音…` and `朗读完成。`. The speaker action remains icon-only with `朗读 AI 回复`; Voice Center retains its allowed profile and diagnostic detail. Clone-only routing, explicit unavailable/error behavior and no-system-TTS-fallback are unchanged.
- Source commit: `c61b06cb46fcdf25ff66da1a285bf73126dcca09`. This is a copy/UI consistency fix only; no synthesis or playback behavior changed.
- Current-head CI is pending. The 44dp touch-target instrumentation test is source-added; its compilation and emulator execution must be reported separately. No emulator screenshots, TalkBack run or physical-device acceptance is claimed.


## Retired provider cleanup checkpoint — 2026-12-15
- Latest source checkpoint before this note: `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`.
- Cloudflare Android removal fixes passed focused CI run `49518940435` at source SHA `150971375e7928251b5a2ab619edf0e3771b9f7f`: bounded JVM regressions and instrumentation Kotlin-source compilation succeeded. This is not an APK, native ARM64 or device pass.
- The PR #139 tree at `1509713` contains no retired-provider-named paths. The current source diff removes the retired clients, stores, proxy and workflow. One negative prompt-regression assertion retains a vendor string solely to verify that it is absent from generated tutor instructions; it is not runtime wiring. Historical implementation notes are not active provider wiring.
- Removed obsolete provider-name exclusions from `docs/FREE_CLOUD_AI_ARCHITECTURE.md`; its active topology now states only Gemini, Groq and local Qwen3. Documentation commit: `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`.
- Cloudflare upgrade cleanup intentionally retains the old preference namespace/key and dedicated Keystore alias solely to remove retired local state and migrate the prior `fallback_to_local` preference. It does not remove Gemini/Groq keys or learning/chat data. The remote Cloudflare Worker is not inspected or disabled by this Android-source change.
- Latest PR head is `2b714ca73da76ea7dfb7e1b0d288032fe5d2d2d7`; no workflow run is configured for this docs-only commit. PR #139 remains Open / Draft, base unchanged.
- Remaining gates: full current-head Kotlin/Android build, native ARM64 build, runtime/instrumentation execution, APK inspection and ROG Phone 7 acceptance. Do not treat the focused CI pass as full release validation.


## Chat multi-message actions and composer source audit — 2026-12-15
- Latest source checkpoint reviewed: `557a619b0fd4b413b4127d12887343baadb15128`.
- Focused GitHub Actions run `49521346609` completed successfully at this exact HEAD. Its bounded JVM regressions passed and Android instrumentation Kotlin sources compiled, including the expanded `chatMessageActionsMeetMinimumTouchTarget` case. The test creates two assistant messages and one user message; checks every assistant copy/read-aloud action is at least 44dp, clickable and focusable; and checks the user-message row has no assistant action row.
- Validation boundary: this workflow compiles instrumentation sources but does not execute them on an emulator. No emulator, TalkBack, screenshot or ROG Phone 7 acceptance is claimed.
- Additional chat composer source review: edge-to-edge is enabled and root insets apply the larger of system-bar and IME bottom insets; the chat scroll view re-anchors to the latest message after layout-height changes while the input has focus. Attachment and dictation controls have 44dp layout bounds; the send ImageButton has 44dp layout bounds; the visible Stop Button receives a 44dp minimum height from the recursive button styling pass. The source review found no concrete defect requiring a code change in this pass.
- Remaining chat gates: execute the multi-message instrumentation test on emulator; inspect keyboard open/closed and Light/Dark/Follow system states; verify TalkBack and streaming/loading/error/cancel behavior. Full Android build, native ARM64 build, APK and device acceptance remain unverified.


## Focused CI task-level evidence clarification — 2026-12-15
- Job log for run `49521346609` confirms the executed Gradle task set included `:app:compileDebugKotlin`, `:app:testDebugUnitTest` (with the workflow's bounded `--tests` list), and `:app:compileDebugAndroidTestKotlin`; the log ends with `BUILD SUCCESSFUL`.
- This upgrades the evidence from merely source compilation: main Android Kotlin compilation and the selected JVM unit-test suite both ran successfully at source SHA `557a619b0fd4b413b4127d12887343baadb15128`.
- The instrumentation test source compiled but was not run on an emulator. This run did not build an APK or compile native ARM64 JNI. Later PR HEAD changes `12a160c` and `127cdfb` are documentation-only updates; the CI evidence remains explicitly tied to source SHA `557a619`.


## Periodic development-handbook retrospective — 2026-12-15
- Exact application/source HEAD reviewed: `e8d5ae561cfe05e637544bc7e1533784591f14b8`; PR #139 remains Open / Draft on `feat/v1.1.1-gemini-groq-router`.
- Focused CI run `49522168383` / job `152464273628` completed successfully at this exact HEAD. Logs confirm `:app:compileDebugKotlin`, bounded `:app:testDebugUnitTest`, and `:app:compileDebugAndroidTestKotlin`; Gradle ended with `BUILD SUCCESSFUL`.
- New `chatComposerActionsMeetMinimumTouchTarget` instrumentation source is therefore compile-verified. It checks attachment, dictation and voice-chat actions for >=44dp dimensions, clickable and focusable. The workflow did not execute instrumentation on an emulator and did not build an APK or native ARM64 library.
- Retrospective finding: the previous proposed UI / voice / AI-provider / Test-Center parallel tracks were a target structure, not active concurrent development. The inspected branch inventory contains many historical branches; that alone does not prove active workers. Current PR #139 is the only verified active integration line. Recent UI work touches the shared `MainActivity.kt`, making immediate implementation-branch splitting conflict-prone.
- Decision: amend `DEVELOPMENT_RULES.md` with a periodic retrospective cadence (milestone or about 3–5 bounded tasks), required review topics and evidence-based parallel-work rules. Keep shared-file edits, Gradle packaging and shared emulator/device sessions serialized. Use isolated branches only after ownership/file boundaries and integration points are explicit.
- Remaining chat gates: run instrumentation on emulator; inspect Light/Dark/Follow system screenshots with keyboard open/closed; verify TalkBack and streaming/loading/error/cancel behavior. Overall 1.1.2 gates remain: full current-source Android build, native ARM64 build, runtime tests, APK inspection and ROG Phone 7 acceptance.


## Focused emulator regression selection repair — 2026-12-15
- Latest source/config HEAD: `be523ab99072d37bcfffc923249e6c6068503a9b` (PR #139, Open / Draft).
- Audit found `.github/scripts/run-android-instrumentation.sh` still selected the deleted `DeepSeekTutorSettingsStoreInstrumentedTest` and a renamed/nonexistent `ToolsSettingsUiInstrumentedTest` method. The chat composer/message action tests were also absent from the focused emulator filter.
- Replaced stale selections with existing current tests: `ToolsSettingsUiInstrumentedTest#toolsCenterOpensCurrentGeminiGroqSettings`, `MainActivityNavigationInstrumentedTest#chatMessageActionsMeetMinimumTouchTarget`, `MainActivityNavigationInstrumentedTest#chatComposerActionsMeetMinimumTouchTarget`, plus the two existing bounded `LocalMemoryStoreInstrumentedTest` regressions.
- Added `bash -n` validation of the emulator script and added the script path to the focused CI trigger. CI run `49523825733` / job `152470046719` is in progress; the shell syntax step has passed, Gradle focused validation is running.
- Important boundary: this CI run does not boot an emulator or execute instrumentation. The refreshed script is now prepared for the controlled emulator workflow, but the selected instrumentation tests remain not executed.


## Focused validation success — 2026-12-15
- Run `49523975060` validated PR source HEAD `99c0d8fa49b06ea4f68a53e7ccbd7b4ea4cad224`; final job conclusion: `success`.
- Log confirms `:app:compileDebugAndroidTestKotlin`, `:app:testDebugUnitTest`, and `BUILD SUCCESSFUL` (1m 45s Gradle execution); shell syntax check `bash -n .github/scripts/run-android-instrumentation.sh` also passed.
- The workflow still does not assemble APKs, boot an emulator, or execute instrumentation tests. The refreshed focused emulator filter is syntax-checked only; runtime test execution remains open.
- Maintenance warnings recorded: `gradle/gradle-build-action@v3` deprecated in favor of `gradle/actions/setup-gradle`; `actions/setup-java@v4` deprecated in favor of `@v5`; Node.js 20 compatibility warnings; Gradle 8.9 deprecated by Kotlin Gradle Plugin; existing Android API deprecation warnings and GitHub cache restore 400 warnings. These are non-fatal in this run and should be handled in a dedicated CI maintenance change, without mixing unrelated application changes.


## Parallel workstream activation and retrospective — 2026-12-15

- PR #139 remains the sole integration/release source of truth at prior source HEAD `97ce4dd44a4941179b67374063114942f02c1029`; it remains Open / Draft and is not merged.
- Three genuinely isolated implementation branches and Draft PRs were activated from integration base `792e91f`: Voice #141 (`work/voice-regression-hardening-2026-12-15`), AI routing #142 (`work/ai-routing-regression-hardening-2026-12-15`), and Test Center #143 (`work/test-center-regression-hardening-2026-12-15`). Each owns a distinct test file; MainActivity and shared Gradle packaging remain integration-owned.
- Focused validation passed independently: integration Run `49527470428` at `97ce4dd`; Voice Run `49527526786` at `43c0eaf`; AI routing Run `49527536431` at `d1dedfa`; Test Center Run `49527538850` at `d53b77d`. Each executed the bounded JVM suite and compiled instrumentation sources; none booted an emulator or built an APK/native ARM64 artifact.
- Review of Test Center uncovered a real cancellation/startup-exception race. PR #143 now includes source fix and regression test at `a379500a642643f29158e819e67784a03b337aa2`; Run `49529207323` was in progress at handoff time. Do not mark this fix validated until that run completes.
- PR #141 and #142 remain test-only regression hardening, with their successful bounded CI evidence recorded in their PR descriptions. They are still Draft and unmerged.
- Retrospective: the initial parallel split successfully avoided shared-file conflicts and produced four independent green focused runs. A gap was discovered in Test Center's cancellation/error interleaving and fixed on its owned branch. The current three streams are isolated but still bounded; they are not yet full module feature-completion tracks. Continue only where code review identifies a concrete risk or frozen-scope deliverable. Avoid creating more branches or expanding tests without a named acceptance gap.
- Remaining gates: finish PR #143 race-fix CI; review branch ancestry and focused diffs before any integration; run selected instrumentation tests on an emulator; complete visual/accessibility checks; build standard Android and native ARM64; inspect candidate APK; perform ROG Phone 7 acceptance. No PR was merged and no release APK was produced.


## Delivery-gate and parallel-work retrospective — 2026-12-15 (latest)

- Reviewed integration HEAD `77ef0fbf7aab78a34645408851e08dcde6c5a900`; PR #139 remains Open / Draft. Specialist PRs #141 Voice, #142 AI routing and #143 Test Center remain Open / Draft and unmerged.
- Test Center cancellation/startup-exception race fix `a379500a642643f29158e819e67784a03b337aa2` passed focused CI Run `49529207323`. Integration focused validation Run `49530008965` passed bounded JVM tests and instrumentation-source compilation at `63bc588`.
- Standard Debug APK Run `49529997428` passed. Package `com.personalassistant.ai`, version `0.10.0` / versionCode `11`, minSdk 26, targetSdk 35; ZIP integrity, APK v2 signature and AndroidX instrumentation-runner packaging passed. APK SHA-256: `497198ee7f02b3e4d2f8f00060b9635718f0bcbc92762a227ec922bffbb7007a`. Artifacts: `16872947729` standard APK and `16872962622` instrumentation APKs.
- Native ARM64 Run `49529997440` passed. ZONOS3 ARM64 preparation and native-enabled APK build succeeded; verifier confirmed `lib/arm64-v8a/libpersonal_ai_voice.so`, AArch64 ELF, required JNI exports (`nativeLoadSpeakerEncoder`, `nativeExtractSpeakerEmbedding`, `nativeGenerateSpeech`), no packaged `libomp.so` dependency, APK metadata, ZIP integrity and v2 signature. Native APK SHA-256: `455414abf5eed11af6ee82d27de08fb6ea3455cf07cd6b7337b2084d17369df9`; artifact `16873263218`.
- The APKs above were built from application-source checkpoint `63bc5889cacf9683e08df66b47c864d4732cf061`. Integration HEAD `77ef0fb` only changes CI workflow gating, so it does not change those app-source inputs.
- Added explicit `[run-emulator]` gating for the 1.1.2 integration branch; normal pushes do not boot an emulator. The marker commit also includes `[skip-native]` to avoid a duplicate native build. Standard APK validation Run `49531487764` and focused CI Run `49531501276` are running at this checkpoint; the dependent focused emulator job is pending the standard build. No emulator pass is claimed yet.
- Ancestry review confirms specialist branches forked from `792e91f`; the integration branch is four commits ahead, with those integration commits limited to workflow/docs files and no overlap with specialist-owned test/source files. Keep all PRs Draft and unmerged pending emulator and integration review.
- Remaining acceptance: execute focused instrumentation on emulator; inspect all screen families, TalkBack, font scaling and keyboard/insets; ROG Phone 7 voice import/extract/save/reload and Chinese/Italian playback; controlled latency/memory/thermal benchmark and subjective CFG A/B; final candidate build and device acceptance.


## Focused emulator gate result and correction — 2026-12-15

- Focused emulator run `49531487764` completed: standard Debug APK build passed, but the emulator instrumentation job failed 1 of 5 tests. Four tests passed: chat composer touch target, chat message action touch target, due-vocabulary rescheduling, and lesson-stage persistence/prerequisites.
- The single failure was `ToolsSettingsUiInstrumentedTest.toolsCenterOpensCurrentGeminiGroqSettings` at the assertion that the current Gemini/Groq settings entry is visible.
- Root cause was confirmed by inspecting the exact tested source at workflow-gate commit `77ef0fbf7aab78a34645408851e08dcde6c5a900`: the AI & Models feature pointed to the retired `联网 AI（免费额度优先）` section instead of the active `个人云端模型` section containing the Gemini/Groq settings button.
- The integration source at checkpoint `3795876bcb39f33ee4d86430101df09704d32029` now maps `云端 AI 服务` to `个人云端模型`. This is a concrete source correction, not a test relaxation. Focused source CI Run `49536229613` passed at that checkpoint, but did not execute instrumentation.
- Next gate: rerun the same focused emulator suite against the corrected current integration HEAD. Keep the settings navigation assertion intact; do not weaken or delete it. If it passes, continue with visual/accessibility and device acceptance. If it fails again, inspect the new failure before changing code.
- The earlier emulator result remains recorded as failed; it must not be retroactively reported as passed. The candidate must be rebuilt from the corrected source checkpoint before acceptance.


## No-wait parallel development rule and retrospective — 2026-12-15

- User explicitly confirmed: do not let an emulator/CI/device acceptance wait stop all other independent project work. Continue useful, scope-approved tasks in parallel while the acceptance lane is monitored.
- Added controlling rule 20 to `DEVELOPMENT_RULES.md` in commit `4c9d40187fb4a344bcca93e9bc77a9a6d1359712`: maintain independent lanes where practical, define file ownership and focused evidence, do not expand frozen 1.1.2 scope, and perform handbook retrospectives every 3–5 bounded tasks / each milestone / immediately on drift or recurring blockers.
- Retrospective against `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md`: project remains within the approved 1.1.2 goal. No new capability is authorized. Existing open work includes chat attachment lifecycle acceptance, Voice profile/cleanup regression hardening, Test Center cancellation behavior, UI/accessibility and device evidence preparation.
- Current known acceptance lane: focused emulator workflow Run `49544130957` was last observed with its emulator job `in_progress`; no pass/fail may be claimed until a terminal job result and test evidence are available. Standard build/unit test and APK integrity checks for that run had passed. Logs were temporarily unavailable while the job was running.
- Independent lanes to continue without waiting: (A) review and harden chat image attachment/OCR lifecycle with isolated tests; (B) review Voice bilingual profile and temporary-file safety with isolated tests; (C) prepare UI/accessibility and ROG Phone 7 acceptance evidence without editing shared integration files. Prioritize one bounded task at a time per owned file set and reuse unchanged verified modules.
- PR #139 remains the sole integration line. PRs #141–#143 remain Draft/unmerged pending current-base reconciliation, focused checks and integration review. Do not treat a mergeable flag as sufficient evidence.
- Next actions: re-query emulator run status; in parallel, inspect exact current integration source and test coverage for chat attachment lifecycle, choose one concrete missing regression case, implement only in an isolated work branch/file set, run the focused test, and record its SHA/evidence. Reassess the handbook after 3–5 bounded tasks or sooner if scope/ownership/CI behavior changes.


## Post-retrospective parallel work update — 2026-12-15

- Focused emulator Run `49544130957` is terminal: standard build/JVM validation passed; instrumentation ran 5 tests with 4 passed and 1 failed. The failure was the test's wait for `CloudProviderSettingsActivity`.
- Downloaded and inspected diagnostics artifact `16883865016`. `failure-logcat.txt` proves the click did launch `CloudProviderSettingsActivity`: ActivityTaskManager logged START, then lifecycle CREATED, STARTED and RESUMED, and the system displayed the Activity. No app crash or ActivityNotFoundException occurred. The failing `Instrumentation.ActivityMonitor` therefore produced a false negative despite successful navigation.
- Opened Draft PR #144 (`work/emulator-activity-lifecycle-gate-2026-12-15`, commit `259b6b0edaf27b578de2a0ffcefe15a496b031fb`): test-only replacement of the timing-sensitive ActivityMonitor with `ActivityLifecycleMonitorRegistry` observation of the resumed destination. Existing title and provider-card assertions remain. Focused source validation Run `49549306633` is in progress; no emulator pass is claimed yet.
- Opened Draft PR #145 (`work/tutor-ocr-ownership-regressions-2026-12-15`, commit `fa8f5c998dccbdac43a5be90b8083b3fbe2e823d`): test-only addition of two independent OCR ownership invalidation cases (superseded active request; cleared active-request slot). Existing replacement/removal/background/destroyed-Activity coverage remains. Focused validation was not yet visible at the time of this update.
- Both specialist PRs are isolated from production source and do not touch `MainActivity.kt`. Keep Draft/unmerged until focused checks pass and branch ancestry is reconciled.
- This is an example of the no-wait rule in practice: while the emulator gate was resolved from diagnostics, independent OCR lifecycle regression coverage continued on its own branch.


## Emulator failure full diagnosis and user-confirmed process rule — 2026-12-15

- User explicitly requested that an emulator failure be investigated end-to-end before repair, rather than fixing only the first visible assertion. Added controlling rule 21 to `DEVELOPMENT_RULES.md` in commit `77992da701889008c3bee93860d218da91da95ea`.
- Re-inspected the complete instrumentation job log for failed emulator run `49544130957`, all five test results, and downloaded diagnostic artifact `16883865016` (9 files, including full logcat, instrumentation report, activity/package dumps and ADB state).
- Only one of five focused instrumentation tests failed: `ToolsSettingsUiInstrumentedTest.toolsCenterOpensCurrentGeminiGroqSettings`. The other four tests passed: chat composer touch target, chat message action touch target, vocabulary rescheduling, and lesson-stage persistence/prerequisites.
- The failing click did start `CloudProviderSettingsActivity`. Exact timeline from logcat: launch requested at 13:08:47.723; lifecycle reached CREATED at 13:08:53.462, STARTED at 13:08:53.526 and RESUMED at 13:08:53.606; system reported the Activity displayed at 13:08:56.355 (launch time +8.873s). The old ActivityMonitor assertion had only a 5-second wait. Thus the failure is a test timing/observation defect under emulator load, not a production navigation failure. No app crash or ActivityNotFoundException was found.
- Emulator load was materially degraded: the app skipped hundreds of frames (including 409, 241 and 124-frame bursts), OpenGL frame durations reached multiple seconds, and MediaProvider reported an internal media scan lasting 210,073ms. ADB initially returned repeated exit-code-1 responses during startup but eventually reached the device state. The diagnostics command `dumpsys activity instrumentation` itself returned `Unknown command`; the full activity dump and logcat were still captured, so this is a non-blocking diagnostics-script cleanup candidate, not the cause of the test failure.
- Root-cause fix is isolated to test code in Draft PR #144: commit `a87a1e63c4a167defaabcaabce206f9eaeba40ff` replaces the 5-second ActivityMonitor wait with an `ActivityLifecycleCallback` and a 30-second CountDownLatch wait for the target Activity to reach RESUMED. Existing title, Gemini and Groq assertions remain unchanged. No production navigation code was changed.
- PR #144 focused validation Run `49550559523` was in progress at this handoff update; do not mark it green until its job completes. A subsequent emulator run is still required after focused source validation and safe base synchronization.
- Independent Draft PR #145 OCR ownership regression tests passed focused CI Run `49549483995`; it adds separate checks for superseded active-request ownership and a cleared active-request slot. It remains unmerged and is not an emulator acceptance result.
- Current integration branch gained only the development-rule and handoff documentation commits in this diagnosis batch; application code was not changed by those documentation commits. Keep specialist PRs Draft/unmerged until their exact diffs, ancestry and focused evidence are reconciled.
- Next: finish PR #144 focused validation; safely synchronize PR #144/#145 with the latest documentation-only integration base; rerun focused source validation only if its actual inputs changed; integrate the corrected test; then run the single focused emulator gate on the corrected integration checkpoint and inspect the complete result before further repair. Do not start a second emulator run until the first new result is fully diagnosed.


## 1.1.2 parallel regression integration checkpoint — 2026-12-15

- Integrated the emulator lifecycle observer correction from PR #144 into the release branch at commit `d8f478b3670af44cebdcbf393fd42b99515a8e4f`. The correction uses `ActivityLifecycleCallback` and a 30-second wait for `CloudProviderSettingsActivity` to reach RESUMED; title, Gemini and Groq assertions remain intact.
- Completed the full root-cause review for emulator run `49544130957`: four of five tests passed; the sole failure was a 5-second observer timeout under severe emulator load. The system launched and resumed the destination; no production navigation crash was found. Evidence and full diagnosis are recorded above and in Development Rules section 21.
- Merged four independent regression PRs into the integration branch:
  - PR #141 voice temporary cleanup boundary tests, merge commit `ad95fc62e52a3d2c6f416a26bbed3d04f794fcb3`.
  - PR #142 Gemini/Groq routing regression tests, merge commit `949fb92c5d157bbdf2aea7f1af9057bdb1433015`.
  - PR #145 OCR active-request ownership boundary tests, merge commit `784d92261cb589288a0090bb1bbb8e212c0b6d52`.
  - PR #143 Test Center runner cancellation/startup-exception ownership fix and regression tests, merge commit `3275033a2f2f276a4af07e3cc57afe2b189b7ce0`.
- Post-sync focused validation succeeded for all four PRs: #141 Run `49553278258`, #142 Run `49553445405`, #143 Run `49553290177`, #145 Run `49553658871`. The OCR workflow command was updated to explicitly include `TutorOcrRequestPolicyTest`; the #145 successful log confirms that exact class ran, along with bounded regressions and Android instrumentation-source compilation.
- First post-sync OCR attempt Run `49552111287` failed only because Maven Central returned HTTP 429 for `jsr305:3.0.2`. No OCR test assertion or compiler failure occurred. The bounded retry after adding the OCR test to the focused test list passed.
- Standard APK + focused emulator gate Run `49552574819` was built from source checkpoint `3a34d6a015abe61296b1af090de94aed232fc415`. Standard build passed: package `com.personalassistant.ai`, version `0.10.0 (11)`, minSdk 26, targetSdk 35, ZIP integrity, APK v2 signature and instrumentation-runner packaging. Standard APK SHA-256: `747318f5b3f368ab252208e4e9256fda728e6448f43eba453ed9fe833d5b28ca`, artifact `16885638606`. Its focused emulator job was still running at the time of this note; do not mark it passed until its per-test report is available.
- Native ARM64 build Run `49553586619` passed at checkpoint `43a3f7e839e230bf6cc6a719d5fd1b47e064b4f7` (before PR #143's Test Center source fix). It verified the native APK metadata, ARM64 library packaging, AArch64 ELF, dependency scan, archive integrity and APK v2 signature. Native APK SHA-256: `cdae0401f0951cde4046ca3d7a6a45a282af4bcb3d2005ddac0d489d254e3a5f`, artifact `16887480226`. This is a successful earlier native checkpoint, not final proof for the post-PR #143 HEAD.
- Current integration HEAD when the new final build began: `3275033a2f2f276a4af07e3cc57afe2b189b7ce0`. Standard build Run `49554453387` and PR #139 focused validation Run `49554475799` were in progress at handoff time. Rebuild the native ARM64 APK on this integrated HEAD using the controlled workflow-file trigger; do not reuse the pre-PR #143 native APK as final.
- Scope remains frozen at 1.1.2; no product features were added. Continue to distinguish source/CI/emulator/native APK evidence from ROG Phone 7 physical acceptance. Remaining high-priority gates include final-head standard/native APK verification, complete emulator result review, ROG Phone 7 cloned playback and voice-quality A/B listening, thermal/memory/latency checks, and UI/TalkBack acceptance.


## Focused emulator lifecycle gate passed — complete diagnostic review — 2026-12-15

- Emulator run `49552574819` passed at exact source checkpoint `3a34d6a015abe61296b1af090de94aed232fc415`: all 5/5 focused instrumentation tests passed. Instrumentation runtime reported `Time: 163.891` and `OK (5 tests)`.
- The previously failing `ToolsSettingsUiInstrumentedTest.toolsCenterOpensCurrentGeminiGroqSettings` now passes with the lifecycle callback/30-second wait. Logcat records `CloudProviderSettingsActivity` displayed in about 6.525 seconds; the original 5-second observer limit was too short.
- The other four passing tests were chat composer touch target, chat message action touch target, vocabulary rescheduling persistence and lesson-stage persistence/prerequisites. All five test names and individual success codes are in artifact `16886196797`.
- Full success diagnostics were downloaded and inspected (5 files; logcat ~1.84 MB). No app `FATAL EXCEPTION`, app ANR, `am_crash`, SIGSEGV or OutOfMemoryError was found. Emulator infrastructure was still heavily degraded: app/UI processes reported skipped-frame bursts up to 578 and 472; Android system, SystemUI and phone processes emitted ANR records. The app itself completed all five tests successfully. The destination settings Activity display time was ~6.5s.
- Two diagnostics collector issues were found, not test failures: `dumpsys activity instrumentation` is unsupported on this API 34 image, and unrestricted `dumpsys meminfo` timed out. Updated `.github/scripts/run-android-instrumentation.sh` in commit `fbb252bd665f859c173f3b00c134f513a7ab89c8` to collect supported `dumpsys activity activities`, `dumpsys activity processes` and package-targeted `dumpsys meminfo com.personalassistant.ai`, including on failure. Local `bash -n` passed; focused CI for this script update is running.
- The emulator pass is specific to source checkpoint `3a34d6a`, which contains PR #144's lifecycle fix but predates the later Test Center orchestrator fix PR #143. PR #143's exact focused JVM regression passed; no claim that this emulator run exercised the Test Center runner race is made.
- Latest integrated app-source checkpoint after all four specialist PRs: `3275033a2f2f276a4af07e3cc57afe2b189b7ce0`. Standard APK Run `49554453387` passed at that source checkpoint with SHA-256 `cf30a87992985f6266bd1ee468d29accca1db947cfdce770c030add8d80a4d7c`, artifact `16887175600`.
- Native ARM64 build Run `49553586619` passed at earlier checkpoint `43a3f7e`, before PR #143; its artifact is not final. A final-source native rebuild was triggered on `e0a2b0fc8631d827d58f8d888782128b728b71d4` (Run `49555423304`), and a subsequent diagnostics-script-only checkpoint `fbb252b` also triggered standard/native validation (Runs `49556211755` / `49556211584`). These runs are in progress; prefer the latest exact-source successful artifact, and do not call the older native APK final.
- No new emulator run is required solely for the diagnostics-script correction. The script's shell syntax is checked by the focused workflow. Keep the successful 5/5 emulator result as reusable evidence for the unchanged five-test set, with its exact source SHA and known emulator-load caveat.


## Final integrated build and diagnostic-tooling checkpoint — 2026-12-15

- Latest standard Android Debug build Run `49556211755` passed on source checkpoint `fbb252bd665f859c173f3b00c134f513a7ab89c8`. APK metadata/ZIP/v2 signature/instrumentation-runner checks passed. SHA-256: `e5d98d8578e68c83268a1c4f257dcf2ab2fd3b47910c593c1985d2152d58c709`, artifact `16888061285`.
- Latest native ARM64 build Run `49556211584` passed on the same checkpoint `fbb252bd665f859c173f3b00c134f513a7ab89c8`. ZONOS3 native preparation and APK packaging passed; the packaged `libpersonal_ai_voice.so` is AArch64, required JNI exports are present, no `libomp.so` dependency is present, and metadata/ZIP/v2 signature checks passed. SHA-256: `06ac12d7127acf4a74264ac7bac06fd90f87875d24d0d5d2d7d5c21147b4c4a9`, artifact `16886197958`.
- Downloaded and extracted the exact native APK artifact to `/mnt/data/AI_Italian_1.1.2_native_debug.apk`; local file hash matches CI exactly and local ZIP integrity passed. This is a Debug APK, not a Release-signed package.
- Latest focused source validation Run `49557280269` passed at branch checkpoint `4d71c75c1b0d14cf78219be25b6bbb605fe7a12f`. It includes instrumentation shell syntax validation, bounded JVM regressions (including `TutorOcrRequestPolicyTest`) and Android instrumentation-source compilation.
- The successful focused emulator run remains Run `49552574819` at source SHA `3a34d6a015abe61296b1af090de94aed232fc415`: all 5/5 selected instrumentation tests passed. Full logcat/diagnostic artifact review found no app crash or app ANR, but substantial emulator/system-service load. The run did not exercise PR #143's Test Center orchestrator fix; that fix is covered by its focused JVM test.
- The later commits after `e0a2b0f` only changed emulator diagnostics collection and project documentation; application source was unchanged. Standard and native APKs at `fbb252b` therefore represent the same integrated application source as `e0a2b0f`, now with the improved test harness.
- Remaining acceptance is physical-device work: install the native Debug APK on ROG Phone 7, import/extract/reload separate Chinese and Italian profiles, verify cloned playback and interruption/recovery, complete matched-seed CFG A/B listening, and measure latency/memory/thermal behavior. Also complete the remaining visual/TalkBack review. CI and emulator evidence are not substitutes for these checks.


## User-directed functional closeout before one final manual acceptance — 2026-12-15

- User instruction: finish software-side functional completeness first; the user will perform manual testing once, at the end. Do not request repeated intermediate APK installs or fragmented device tests.
- Sequence for the remaining work is now: (1) finish the software functional closeout within WP-C–WP-F, including workflow/recovery/runner wiring and source correctness; (2) complete remaining WP-A/WP-B visual/navigation work; (3) run the controlled final focused/standard/native build gates on one exact candidate SHA; (4) provide one consolidated ROG Phone 7 acceptance checklist and APK. This changes priority/order only; it does not remove any frozen 1.1.2 requirement.
- Latest application-source checkpoint: `36541998a977df9f37e76d74148d98f747dd2790`. Latest branch HEAD after this handoff/rule documentation is recorded separately below when reconciled.
- Functional fixes in this batch:
  - `TestCenterPlan.latestCompatibleResults` now reuses evidence only when case ID, current revision and module all match. Module summaries no longer display an old revision as a current pass.
  - MainActivity module summaries use that compatibility filter.
  - Silent native TTS PCM validation now covers every configured valid Chinese/Italian profile, not only the first available profile. Existing deterministic bilingual selection policy tests cover both-language ordering and incomplete-profile rejection.
  - Speaker profile read-back now counts every existing/imported/interrupted profile candidate, then validates usability and decrypts it. A damaged profile cannot be silently omitted because another language is valid. The executor always releases its exclusive lease and returns a terminal result on unexpected failure.
  - The pending MECT-B2 auto-extraction marker is retained after encoder download verification and cleared only after the new encrypted 192D profile passes read-back and its PCM-validation continuation state is committed. A background/resource pause therefore does not lose the one-step workflow continuation.
- Focused Android workflow Run `49572406666` passed on source SHA `3c09d45ed1ff2fb67f93ffbf633e6ae298d06d04`; it includes the stale-evidence, bilingual PCM and speaker-readback corrections, but predates the final pending-marker change.
- Current-source Android workflow Run `49573167125` is running on exact source SHA `36541998a977df9f37e76d74148d98f747dd2790`. Do not report its outcome until the complete job finishes and logs are checked.
- The previous successful emulator result (5/5 selected tests) and standard/native APK artifacts remain evidence for their exact earlier source checkpoint only. They are not final artifacts for the newly changed application source.
- Remaining software functional closeout: complete the WP-C–WP-F source audit and focused validation; verify all visible in-scope controls and failure/retry/cancel/recovery paths; ensure cloud cases remain consent-gated and hardware/manual cases remain explicitly device-only. Do not add features outside WP-A–WP-G.
- Remaining non-software acceptance: ROG Phone 7 microphone/ASR, cloned audio playback/listening, bilingual profile end-to-end import/extract/save/reload, interruption/recovery, CFG 1.0/1.5 A/B, local/cloud latency and memory/thermal measurements; visual theme/screenshot/TalkBack review. These will be consolidated for the user's one final manual test pass.
- A reusable workflow rule was added to `DEVELOPMENT_RULES.md` section 22 in commit `210a201fd53493ae39b81bc6874eb48fa091c2cb`: functional closeout first, one consolidated final user-led device acceptance, while retaining focused engineering checks and all device-only release gates.
- Scope-direction review: still 1.1.2 WP-A–WP-G only; no 1.1.3 capability or unrelated project work was introduced.


## Functional-closeout retrospective — 2026-12-15

- Reviewed `DEVELOPMENT_RULES.md` sections 16, 18, 20, 21 and 22; the authoritative 1.1.2 Project Handbook, frozen WP-A–WP-G scope, test architecture, final checklist and current handoff.
- Scope direction remains correct: all source changes are defect/correctness/reliability fixes for already-frozen WP-C/WP-D criteria. No 1.1.3 capability or unrelated project was touched.
- The previous four bounded implementation tasks exposed concrete correctness gaps: stale test evidence could be reused across case revisions; silent native TTS PCM validated only the first available language; profile read-back could omit an invalid existing profile; and the MECT-B2 download continuation marker was cleared before extraction completion. These have been corrected in application source.
- The user-requested sequencing is now durable in `DEVELOPMENT_RULES.md` section 22, this handoff, the development plan and final checklist: software functional closeout first, remaining visual/navigation work second, one controlled candidate build, then one consolidated user-led ROG Phone 7 acceptance pass.
- Current application-source SHA: `36541998a977df9f37e76d74148d98f747dd2790`. Latest branch HEAD after documentation-only updates: `615d17e221ae174330c6a53ebf3b0dd493784ed7`.
- Android workflow Run `49572406666` passed at source SHA `3c09d45ed1ff2fb67f93ffbf633e6ae298d06d04`, covering the stale-evidence, bilingual PCM and speaker-readback fixes. Run `49573167125` is still running against the latest application-source SHA and includes the MECT-B2 continuation correction. No new emulator run has been launched.
- PR #139 remains Draft/open and stacked on PR #138; PR #138 remains Draft/open. Do not merge either as part of this source-only closeout batch.
- No need to weaken any test or trigger another emulator gate at this point. Once Run `49573167125` finishes, inspect the full Gradle/unit-test log. If it passes, continue with the next bounded WP-C/WP-D functional audit; if it fails, follow rule 21 before repair.
- Remaining work is not being redefined as “only device testing”: finish software-side WP-C–WP-F gaps and then WP-A/WP-B visual/navigation work. Hardware, listening, performance/thermal and accessibility outcomes remain separate final acceptance evidence.


## Functional closeout checkpoint — recovery gates, Test Center provenance and focused validation — 2026-12-15

- Application-source checkpoint for the current batch: `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2`. Current branch HEAD is `0d9c19a488e9182485bd84a0048f7758bb7557bb`; the only difference after the app-source checkpoint is the additional provenance-default unit test in `TestCenterPlanTest.kt`.
- The current batch completes several WP-C/WP-D correctness items:
  - A process-wide `AppStorageCoordinator.storageOperationsBlocked` gate now covers active backup/restore, interrupted restore recovery and failed rollback. MainActivity applies it to memory loading and mutation, voice import/delete/preparation/playback, local and cloud test probes, ASR/TTS/OCR, model activation and Test Center tasks.
  - Speaker profile continuation is durable across import, preparation, encoder download/verification and extraction. If a process dies after the encrypted 192D profile and generation pointer are committed but before the continuation marker clears, resume decrypts and validates the saved profile and finalizes the pending PCM-check state instead of repeating native extraction.
  - TTS usability checks include incomplete imports, interrupted profile generations, invalidation and deletion markers in their candidate set; they cannot silently omit a damaged profile because another language is valid. The worker releases its exclusive lease on terminal paths.
  - Test results now default `sourceSha` and `buildSha` from generated `BuildConfig` fields populated by `GITHUB_SHA` (local builds safely use `local-unknown`). Existing ledger encoding persists those fields. This makes the exact code/build revision traceable alongside app/device/model/backend/timing/outcome/evidence fields already carried by `TestCaseResult`.
- Full source review confirmed the one-step path already invokes `extractVoiceEmbedding(language)` from the successful `prepareVoiceReference` completion/finally path. A redundant extra callback was mistakenly placed inside the extraction worker during an attempted follow-up; CI caught the out-of-scope `autoExtract` reference at Run `49581097413` / `49581118283` on SHA `41ce1c8ec6aa7bbbfaabda733970887443afc34a`. The complete call chain was re-read, the misplaced block was removed in `7cf9093e7c895ac931cfe2f452ea5dd085275f25`, and the existing correct immediate handoff was preserved. No production workflow is dependent on that redundant block.
- Latest focused PR validation Run `49582053349` passed on exact branch HEAD `0d9c19a488e9182485bd84a0048f7758bb7557bb`: bounded JVM regressions passed, including `VoiceProfileGenerationPolicyTest`, `TestCenterPlanTest`, `TestCenterOrchestratorTest`, `TutorOcrRequestPolicyTest` and voice cleanup tests; `compileDebugAndroidTestKotlin` passed; instrumentation shell syntax passed.
- Push build Run `49582028617` is queued for app-source checkpoint `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2`. Do not claim app compile, APK artifact or integrity validation for the current source until that run reaches a terminal result and its full log is inspected. Run `49581918131` is an older pre-provenance build attempt and is not the final candidate.
- The one-step workflow is software-wired; actual ROG Phone 7 microphone, encoder download, bilingual extraction, native ZONOS3 PCM, audible playback/listening, background interruption and reload remain physical acceptance gates. No emulator run was launched for this batch.
- PR #139 remains Draft/open and unmerged. No 1.1.3 capability or unrelated project was introduced.
- Next: inspect Run `49582028617` to confirm app compile/unit/build/APK integrity at the exact source checkpoint. Then continue the remaining WP-C–WP-F software audit before WP-A/WP-B visual/navigation closeout; preserve one consolidated final ROG Phone 7 acceptance pass.


## Intermediate source-build validation and provenance rebuild — 2026-12-15

- Android build Run `49581918131` completed successfully at source SHA `7cf9093e7c895ac931cfe2f452ea5dd085275f25`: `testDebugUnitTest`, `assembleDebug`, `compileDebugAndroidTestKotlin` and `assembleDebugAndroidTest` passed. Standard APK metadata, package/version, min/target SDK, ZIP integrity and APK v2 signature checks passed. Artifact `16900286672` (standard Debug APK ZIP) and instrumentation APK artifact `16900331678` were uploaded. This checkpoint includes the storage lock, speaker recovery and TTS candidate corrections, but predates the BuildConfig source/build SHA fields; it is an intermediate validation artifact, not the current provenance-enabled candidate.
- Focused validation Run `49582053349` passed on branch HEAD `0d9c19a488e9182485bd84a0048f7758bb7557bb`, including `VoiceProfileGenerationPolicyTest`, `TestCenterPlanTest`, `TestCenterOrchestratorTest`, `TutorOcrRequestPolicyTest`, voice cleanup tests and Android instrumentation-source compilation.
- Current app-source checkpoint with generated source/build provenance fields: `05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2`. The current branch HEAD after a test-only commit and documentation updates is newer; the app source is unchanged after this checkpoint.
- Build Run `49582028617` is currently validating that provenance-enabled app-source checkpoint. Its final app compile, JVM tests, APK metadata/signature/integrity and artifact upload must be inspected before this candidate is marked built.
- No emulator or physical-device test was run in these validations. The previous successful 5/5 emulator result remains tied to its older exact SHA; no new emulator pass is claimed.


## Current continuation checkpoint — 2026-12-15 (Europe/Rome)

- Live branch: feat/v1.1.2-speaker-perf; current source commit: bcf9a50d564247adf97ee2c9c0f5d8020da72331. PR #139 remains Draft/open and stacked on PR #138 / feat/v1.1.1-gemini-groq-router; do not merge or retarget.
- Tool Center failure diagnosis is complete. At failed SHA 77ef0fbf7aab78a34645408851e08dcde6c5a900, sectionTitles omitted 个人云端模型 while the category feature looked up that key, so its section was null and the settings button was never mounted. Commit 3795876bcb39f33ee4d86430101df09704d32029 fixed the source mapping. Focused emulator Run 49552574819 later passed all five selected tests at 3a34d6a015abe61296b1af090de94aed232fc415; a 65-commit ancestry review confirms no later changes to MainActivity, CloudProviderSettingsActivity, AppDesignSystem or the relevant instrumentation test. Reuse this pass only for that unchanged navigation path.
- Latest focused source validation Run 49583120063 passed on b233cc16a88a15f55b2c39299367c4ff8bfeb351: bounded JVM regressions (including voice preprocessor and speech segmentation), instrumentation-source compilation and instrumentation script syntax. The only later source change in this batch is native C++.
- Standard Debug APK Run 49582028617 passed at 05a3d3afe304bc4b0d1a7692f197ac1f7859fdc2; standard APK artifact 16901217208 and instrumentation APK artifact 16902066857 were uploaded. This is an intermediate standard APK, not the final native-enabled delivery.
- Functional audit found a long-speech completeness defect: pinned ZONOS3 stops generation at max_frames even without EOS. JNI previously accepted and decoded this partial result. Fixed in bcf9a50: reject frame-cap/no-EOS output before decoding. Kotlin call sites already handle null synthesis results as errors and release PCM/embedding buffers and leases. This is a WP-C correctness fix, not a new feature.
- Native validation is now the immediate downstream gate for that change. Latest native build Run 49556211584 at fbb252b predates the fix and cannot validate it. Do not reuse it as the current native candidate; compile/package the ARM64 native APK at the next controlled integration checkpoint.
- Voice resampling and segmentation JVM tests passed in Run 49583120063. Actual duration, chunk transitions, timbre similarity, pronunciation/prosody, CFG A/B, microphone/ASR, audible playback, memory/thermal and TalkBack remain ROG Phone 7/manual acceptance items.
- Next bounded work: continue the WP-C/WP-D functional source audit (long-text segmentation failure propagation, Test Center runner adapters/outcomes, model activation and lifecycle/resource cleanup), then finish WP-A/WP-B visual/navigation review. Preserve the user-requested single consolidated ROG Phone 7 acceptance pass. No 1.1.3 scope added.

### Retrospective — 2026-12-15

- Scope direction remains within frozen WP-A–WP-G. No feature expansion or unrelated project work.
- The previous emulator failure was not an emulator flake: the feature-to-section key mismatch was a genuine product wiring defect. The fix was made at source and later passed the focused 5/5 emulator gate.
- No repeated emulator run is justified for this specific path because all relevant UI/test files remain unchanged after its successful run. Reuse is narrowly scoped; it does not certify the rest of the app.
- Current native C++ fix must be validated by the next ARM64 build; standard Debug and focused JVM evidence are separate.
- Keep one integration/release PR, serialize native/Gradle packaging, avoid artificial builds, and continue independent source/test audits while the device gate remains pending.


## Superseding continuation checkpoint — 2026-12-15 (Europe/Rome)

- Current application-source HEAD: e7cb4959042e21ba7ea33b0923c6326def1d0404; subsequent commits in this continuation are documentation-only. PR #139 remains Open/Draft, base feat/v1.1.1-gemini-groq-router; PR #138 dependency remains intact.
- Additional WP-D truthfulness fixes: model activation records no longer report an invented 0-ms load duration; the identity-check timestamp is captured before the check. Main Test Center completion now reports skipped count and explicitly distinguishes an all-skipped result from not-tested. Latest exact-head focused validation Run 49610700632 is still in progress; do not call the e7cb change passed until it completes.
- Standard build Run 49609754561 succeeded at 167c81307cdce243357edffd853b86126f7fd2f6. Full JVM suite, standard APK build, Android instrumentation APK build, package/version metadata, ZIP integrity, v2 signature and checksum passed. Standard APK SHA-256: d05ba68a902c3397db2242794554a1cb245a6660d2256d51c5943fc64fbb3f2f; artifact 16912804379. It is intermediate standard APK evidence, not the current exact-head final APK and not the ARM64 native-voice deliverable.
- One earlier build Run 49609697441 failed at f6233af due a Kotlin syntax typo in the first activation-timing edit. The exact compile log points to MainActivity.kt line 11936; corrected in commit 167c813, whose standard build passed. Do not confuse that transient source-edit error with a product/runtime regression.
- CI workflow correction: android-build.yml and android-native-jni.yml now limit push builds to integration/v1.1-final and CI/workflow paths only. Ordinary feature source pushes are build-free. The native workflow skip on the workflow-policy commit was expected via [skip-native]. This prevents repeated packaging during functional closeout.
- Current source includes native JNI guard bcf9a50: if ZONOS3 reaches max_frames without EOS, partial speech is rejected before decode/playback. This has source review and compile-time boundary assertions only; no ARM64 compile/package evidence yet. Latest native build 49556211584 predates this guard.
- Latest completed focused source validation Run 49609964769 passed at eade965258bfaf70df5e6cde772fb895c858e94f, including voice resampling/segmentation, Test Center orchestration/policy, cloud client and instrumentation-source compilation. Run 49610700632 is the newer exact-head validation for e7cb.
- The earlier Tool Center navigation emulator pass 49552574819 remains reusable only for the unchanged five-case path; it is not a full app emulator pass.
- Next: wait for Run 49610700632; if successful, continue WP-C/WP-D source audit and functional closure. Then complete WP-A/WP-B visual/navigation work. Only after coherent source closure should the controlled standard + ARM64 native candidate build run. Keep one consolidated ROG Phone 7 manual acceptance pass; no 1.1.3 scope added.

### Retrospective — 2026-12-15

- Confirmed current work remains within frozen 1.1.2 WP-C/WP-D: speech completeness, truthful test evidence and workflow policy.
- A real long-speech truncation path was found in the pinned upstream frame-cap behavior and guarded at JNI; native verification remains explicitly open.
- Reuse of the 5/5 Tool Center emulator result is narrow and evidence-based because its relevant source/test files are unchanged. No redundant emulator rerun was launched.
- The build workflow was over-triggering on feature-branch source changes. The trigger policy is now corrected; the one already-started standard build was allowed to finish and produced an intermediate artifact, not a release claim.
- The first activation timing edit caused a transient compile failure, fully diagnosed from logs and corrected; the corrected standard build passed. Continue to treat failed evidence honestly and avoid repeat build triggers.
- Current exact-head focused validation remains pending. No new code edits should be made to the same MainActivity area until that run completes unless a critical defect is found.


## Speech queue failure-propagation checkpoint — 2026-12-15

- Functional audit found that streaming TTS displayed a stop/failure message but could continue already queued chunks after a synthesis or playback failure. Mixed-language recursive segments had the same propagation gap.
- Added a per-response `SpeechSequenceGate`. Failed native synthesis, missing/mismatched profile, PCM validation failure, playback failure or OOM aborts the remaining speech queue for that response. The completed text reply remains intact and its CHAT lease still waits for queued tasks to drain; the speech error does not cancel the underlying text generation.
- The active speech gate is also aborted on explicit Stop and background transition. Mixed-language child segments stop on the first failure.
- Test-first commit: `00129c1740d23790fde17d48e5e45af8bda60bda`. Focused Run `49625908005` failed at the expected missing-symbol boundary (`SpeechSequenceGate` unresolved in `SpeechSegmenterTest`), confirming the new test was active.
- Implementation commit: `0bad5d959b1982f1466c78d8f325b8efd4acfe69`. Source diff is limited to `MainActivity.kt` and the new `SpeechSequenceGate.kt`; focused validation for this implementation SHA is still required. No Android APK, native ARM64 build, emulator run or physical-device result is claimed.
- Next: run focused JVM regressions and Android instrumentation-source compilation on the implementation SHA; inspect any failure across the complete speech queue/lifecycle path rather than patching only the assertion. Then continue remaining WP-C/WP-D gaps before WP-A/WP-B visual closeout.

## User request — concise in-app Test Center diagnostics (2026-12-16)

- User clarified that a portable report is not needed. Do not add TXT/JSON export, share sheets, or a separate report-generation workflow.
- Keep the existing unified Test Center, per-case evidence ledger and shared history. The in-app history is the diagnostic surface; it should show the failing module/case ID, outcome, duration, evidence type, model/backend and actionable reason/error. The latest run summary should make pass/fail/not-tested/skipped/needs-device/cancelled counts easy to read.
- Tool Center entry is named **性能与测试中心** for discoverability. Keep full-suite and individual-module tests; do not create duplicate test systems.
- TTS stage-level latency, memory/thermal instrumentation and voice-fidelity optimization remain deferred to a dedicated post-1.1.2 work package. Do not imply those metrics are currently collected.
- Previous report-export implementation was removed in response to the user's clarification. No APK or ROG Phone 7 acceptance is claimed until a build and physical-device check are actually completed.

## Current continuation checkpoint — 2026-12-16 (Europe/Rome)

- Current PR #138 status: Open/Draft/unmerged; head `feat/v1.1.1-gemini-groq-router` at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`, base `integration/v1.1-final`. Preserve this dependency; do not merge it until its latest changes and required checks are reviewed.
- Current PR #139 status: Open/Draft/unmerged; head `feat/v1.1.2-speaker-perf` at `fb4c00d6722be00baeb99ee42748eaeefefb0503`, base `feat/v1.1.1-gemini-groq-router`. Its source-validation checkpoint is `f0af006834842ea87be3c69a69cb48252df62c3e`; subsequent commits through `fb4c00d` are documentation-only.
- Exact source-validation evidence: Run `49846769384` passed on `f0af006`. It ran script syntax validation, bounded JVM regressions and Android instrumentation-source compilation. It did not build an APK or execute emulator instrumentation.
- The latest source changes before that run include the concise Test Center failure-localization details and history formatting. The user explicitly does not want TXT/JSON export, share sheets or portable reports. Keep diagnostics in-app and concise.
- Current Test Center policy and the post-integration AI performance/model-feasibility branch sequence are recorded in `DEVELOPMENT_RULES.md` and `V1_1_2_DEVELOPMENT_PLAN.md`. Do not create the performance branch before 1.1.2 has passed its integration/acceptance gates; create it from the exact stable integration commit afterward.
- The last APK/native ARM64 build evidence is from older source checkpoints and cannot validate the current native JNI truncation guard or current candidate. No current-head APK, current-head native ARM64 package or current-head emulator execution is established by Run `49846769384`.
- Integration remains blocked by the documented Stage 1 WP-C–WP-F functional/runtime gate and Stage 2 WP-A/WP-B visual/navigation/accessibility gate. Do not remove these gates or infer completion from source commits or focused CI.
- Continue with bounded source-level closeout and stale-checklist reconciliation. Keep one consolidated final standard + ARM64 candidate build and one consolidated ROG Phone 7 acceptance pass; do not run redundant builds or request repeated tests for unchanged modules.


## 2026-12-16 continuation — Test Center summary and speaker-profile transaction safety

- Exact current source checkpoint at this note: `c4b5f7573f7b2a9314e151d679113e671101cf01` (confirm live PR HEAD before continuing).
- Test Center now persists a bounded latest-run summary in app-private preferences and shows timestamp plus passed/failed/not-tested/skipped/needs-device/cancelled counts. Per-case history now includes revision and timestamp. No report export/share workflow was added; no prompts, responses, audio, PCM, embeddings or credentials are stored in this summary.
- Speaker embedding replacement now writes a new UUID-addressed encrypted `.venc` file, decrypts and validates the 192-float candidate before committing `embedding_file_id_<language>` and `embedding_generation_<language>`. A failed candidate write/verification or preference commit leaves the old pointer/file active. After successful activation, the previous embedding is deleted; startup restore-listener reconciliation removes orphaned encrypted generations only after restore recovery succeeds.
- `PortableAppBackup.profilePreferenceKeys()` now includes `embedding_file_id_<language>` so rollback snapshots preserve the active immutable-file pointer.
- Focused validation passed for `755719e3fbfa89577132f920b89ca36fe2afebbd` (run `49877685193`). A newer run for `22cd6db6a5a5e6197ffc9512dd04a1ed07a670d7` was still running when last checked; run `49879939783` for `c4b5f7573f7b2a9314e151d679113e671101cf01` was queued/pending. Neither run constitutes an APK build or runtime instrumentation execution.
- Next: inspect the latest focused CI outcome; add/verify targeted tests for immutable embedding pointer selection, failed commit preserving old active profile, orphan cleanup after restore recovery, and rollback pointer restoration. Then continue WP-C/WP-D and final WP-A/WP-B review. Do not mark the related audit items complete until evidence exists.


## Current continuation checkpoint — 2026-12-17 (Europe/Rome)

- PR #138 remains Open/Draft/unmerged at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`, base `integration/v1.1-final`. Preserve the dependency and do not merge without reviewing the exact current gate evidence.
- PR #139 remains Open/Draft/unmerged, base `feat/v1.1.1-gemini-groq-router`. Latest source commit: `de0cd641b48b4d2d0f0180e6dee4d83b36b0272f`.
- Exact-head focused validation for previous head `4173498c817f386ef8fe8f94773580712b0c6e61) passed Run `49880163381`: bounded JVM regressions and Android instrumentation-source compilation. It did not build an APK or execute emulator instrumentation.
- Speaker embedding pointer activation received a further safety fix in `de0cd641`: snapshot the prior embedding-generation and immutable-file-ID values; after attempting activation, require both commit success and pointer read-back; on any activation/profile/read-back failure, restore both prior values and verify rollback. If rollback cannot be confirmed, set the language profile invalidation marker (fail-closed) and retain the prior encrypted file. The old encrypted file is deleted only after activation and read-back validation succeeds.
- Exact-head focused CI for `de0cd641` is Run `49946850979`, currently in progress at the last check; Android SDK setup and the bounded Gradle/JVM/instrumentation-source task are underway. Do not mark the fix validated until the run concludes successfully.
- `PortableAppBackup.profilePreferenceKeys()` includes `embedding_file_id_<language>` in its allowlist, but source inspection found no call site for the private `writeRestoreJournal()` method in the current code. The restore-journal writer/rollback snapshot path is therefore dormant and must not be counted as active protection. The public portable backup/restore path is learning-only and explicitly leaves device-local voice profiles untouched. The active speaker replacement safety is the pointer rollback in `MainActivity`.
- Scope sequencing is corrected in `V1_1_2_DEVELOPMENT_PLAN.md`: 1.1.2 retains existing truthful telemetry/basic backend visibility only. Fixed-prompt A/B, local/cloud/hybrid model feasibility and runtime/CPU/GPU tuning are deferred to `perf/ai-response-latency-model-feasibility`, created only from the exact stable integration commit after acceptance.
- The previous successful standard/native APK evidence remains tied to older source checkpoints. No APK, ARM64 native build, emulator execution or ROG Phone 7 acceptance is established for `de0cd641).
- Continue bounded WP-C/WP-D correctness review and WP-A/WP-B visual/navigation/accessibility closeout. Keep PR #138/#139 unmerged until the full release gates are satisfied; do not create the performance branch yet.


## 2026-12-17 continuation — Test Center history and exact-head validation

- Current source checkpoint: `da4b017adb472d72d381fa6525f99e280611cc33` (the subsequent documentation-only commit does not change application source).
- PR #138 remains Open/Draft/unmerged at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`, base `integration/v1.1-final`. Its exact-head Android native voice/TTS build Run `49196432447` and Cloud AI validation Run `49196432438` both passed on 2026-12-14; this is baseline evidence, not current 1.1.2 package evidence.
- PR #139 remains Open/Draft/unmerged, stacked on `feat/v1.1.1-gemini-groq-router`. Source commit `de0cd641` received an initial CI failure only because the external Sherpa-ONNX AAR endpoint returned HTTP 504 during dependency download, before JVM tests ran. Exact-source descendant `aec12caf1e15b3a13b2a31bd49d87bd62dadb264` passed focused validation in Run `49947189110`.
- Test Center history UI was consolidated in `da4b017`: one in-app entry now displays the latest-run summary, recent case-level evidence and recent operational diagnostics together. The underlying bounded legacy store is retained for compatibility; users no longer need to choose between two history screens. No report export/share workflow was added.
- Exact-head focused validation Run `50015859246` passed on `da4b017adb472d72d381fa6525f99e280611cc33`: instrumentation script syntax, selected JVM regressions and Android instrumentation-source compilation. It did not build standard/ARM64 APKs or execute emulator instrumentation.
- The speaker-pointer rollback source change is included in this validated ancestry. It restores the previous generation and immutable file-ID preferences if new activation/read-back fails; if rollback cannot be confirmed, it attempts fail-closed invalidation and keeps the previous encrypted file. A dedicated SharedPreferences commit-failure fault-injection test is still absent; do not claim that rare disk-failure branch is runtime-proven.
- The portable-backup journal's pointer allowlist remains backward-compatibility recovery for historical journals; current portable backup imports learning progress only and does not replace voice profiles. Do not treat the unused journal writer as a current voice-profile transaction test.
- Remaining active work: finish WP-C/WP-D source gaps, reconcile WP-A/WP-B visual/navigation/accessibility gates, then one controlled standard + ARM64 APK build, necessary emulator validation and one consolidated ROG Phone 7 acceptance pass. Do not merge PR #138/#139 or create the post-integration performance branch yet.
