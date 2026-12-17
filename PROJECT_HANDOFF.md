# AI Italian App — Current Project Handoff

**Verified:** 2026-12-17 (Europe/Rome)  
**Repository:** `bolo40130/ai`  
**Active release branch:** `feat/v1.1.2-speaker-perf`  
**Latest application-source commit:** `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` (verify the live PR head for any later documentation-only commits)  
**Current PR:** [#139 — 1.1.2 integrated product, voice, Test Center and UI](https://github.com/bolo40130/ai/pull/139) — Open / Draft / unmerged  
**Required dependency:** [PR #138](https://github.com/bolo40130/ai/pull/138), branch `feat/v1.1.1-gemini-groq-router`, Open / Draft / unmerged. Preserve the stacked order: #138 before #139.

> This is the concise live navigation and status file. GitHub branch/PR/CI/artifact state is authoritative. Historical detail is preserved verbatim in [PROJECT_HANDOFF_HISTORY_2026-12-17.md](PROJECT_HANDOFF_HISTORY_2026-12-17.md). Do not use the archive as current status.

## 1. Read first — governing documents

1. `DEVELOPMENT_RULES.md` — binding engineering, parallelization, build and test-reuse rules.
2. `PROJECT_CONTINUITY_PROTOCOL.md` — source-of-truth hierarchy, closeout and new-chat startup.
3. `V1_1_2_DEVELOPMENT_PLAN.md` — active 1.1.2 objective, WP-A–WP-G and release gates.
4. `V1_1_SCOPE_FREEZE.md` — frozen scope and exclusions.
5. `V1_1_2_FINAL_AUDIT_CHECKLIST.md` — acceptance evidence and outstanding checks.
6. Relevant specialist architecture/specification documents for the module being changed.

Do not create a replacement development rule set. Existing handbook and continuity protocol remain binding.

## 2. Live repository and PR state

| Item | Verified state |
|---|---|
| 1.1.2 branch | `feat/v1.1.2-speaker-perf` |
| 1.1.2 source | `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` (check the live PR head for documentation-only descendants) |
| PR #139 | Open, Draft, unmerged; base is `feat/v1.1.1-gemini-groq-router` |
| PR #138 | Open, Draft, unmerged; base is `integration/v1.1-final` |
| Specialist PR #141 | Merged into 1.1.2 branch |
| Specialist PR #142 | Merged into 1.1.2 branch |
| Specialist PR #143 | Merged into 1.1.2 branch |
| 1.1.2 latest focused CI | Run `50016971585`, exact HEAD above, **success** |

PR #141 voice regression hardening, #142 AI routing regression hardening and #143 Test Center regression hardening are closed/merged. Do not treat them as still-active Draft workstreams.

## 3. Latest source checkpoint and CI evidence

Latest application-source commits:
- `df77beaa3248aae4e75b3c888dcd824c27890682` extracts the existing speaker-sample acceptance thresholds into a pure Kotlin validator, preserving the thresholds and localized failure messages while rejecting non-finite/out-of-domain metrics.
- `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` adds JVM tests for exact accepted boundaries, insufficient voiced duration/ratio, clipping, quiet/overdriven samples and non-finite metrics.
- The previous Test Center lifecycle fix remains in ancestor commit `3c4db9c965cd1a5b0025641bb66ca7bab45d3150`.

Validation status:
- Previous exact-head run [50016971585](https://github.com/bolo40130/ai/actions/runs/50016971585) passed on the earlier source SHA `3c4db9c` only.
- Run [50020140881](https://github.com/bolo40130/ai/actions/runs/50020140881) for `fbb36d6` was cancelled after the PR head advanced.
- Latest observed run [50020449965](https://github.com/bolo40130/ai/actions/runs/50020449965) was pending for the then-current PR head `56da7e4`; verify the live run state before claiming validation.
- No fresh test pass is currently claimed for the speaker quality-gate change.

**Evidence boundary:** this workflow did not execute instrumentation tests on an emulator, did not establish a fresh final standard APK or ARM64 native APK, and did not perform ROG Phone 7 acceptance. Do not promote focused CI success into those evidence levels.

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

### Stage 3 — controlled integration and delivery
Only after Stage 1 and Stage 2 exit gates pass:
1. Reconcile and review the exact #138 dependency head/checks.
2. Integrate #138 first, then #139, preserving dependency history and recording the exact resulting integration SHA.
3. From that coherent integration commit, run the planned standard + ARM64 native-enabled build gates once.
4. Verify downloadable APK artifacts, package/version, ABI/JNI contents, signature, ZIP integrity and SHA-256.
5. Perform only the necessary emulator checks, then one consolidated ROG Phone 7 acceptance pass. Keep device-only/manual outcomes explicit.

**Not currently verified for latest application source `fbb36d6` and its documentation-only descendants:** final standard APK, ARM64 native-enabled APK, fresh emulator instrumentation execution, and ROG Phone 7 physical acceptance. Older APK/build evidence is not current-head release evidence.

## 6. Deferred post-integration performance branch

Planned branch: `perf/ai-response-latency-model-feasibility`.

Create it only after 1.1.2 integration, candidate APK delivery and device acceptance, from the exact stable integration commit. Follow the benchmark methodology in the development plan/checklist: fixed prompts, cold/warm separation, repeated runs, latency, throughput, memory/PSS, thermal state, quality and cost. Do not delay 1.1.2 with these experiments and do not create the branch early.

## 7. Next bounded task

1. Re-read the governing handbook and current audit checklist sections for the next WP-C/WP-D gap.
2. Compare the relevant source and test paths against current HEAD `3c4db9c`; identify the smallest real correctness or evidence gap.
3. In parallel only where file ownership is independent, continue the current chat screen-family WP-A/WP-B closeout. Avoid concurrent edits to shared `MainActivity.kt`.
4. Implement one bounded batch, run only the affected checks under the existing test-reuse policy, and record exact SHA/evidence.
5. Update this handoff at the next coherent batch closeout. Do not start release packaging, merge PRs or create the performance branch prematurely.

## 8. New-chat startup instruction

Continue the AI Italian app from the repository, not from chat assumptions. Read this handoff and the governing documents listed in §1. Verify the live branch, HEAD, PR dependencies and latest CI before editing. If live state differs, inspect the commits/changed files since the recorded SHA and reconcile this file first. Follow `DEVELOPMENT_RULES.md`; do not rerun tests whose complete impact set is unchanged, do not expand frozen scope, and continue with the next smallest deliverable batch.

## Speaker sample quality-gate regression seam — 2026-12-17
- Source commit `df77beaa3248aae4e75b3c888dcd824c27890682` extracts the existing speaker-sample acceptance checks into `VoiceAudioPreprocessor.validateSelectedWindowQuality`. Existing thresholds and localized failure messages are preserved; non-finite/out-of-domain metrics now fail closed.
- Test commit `fbb36d6c64e7ec54efb1140dd2c86926e17a6234` adds focused JVM coverage for exact accepted boundaries, insufficient voiced duration/ratio, clipping, quiet/overdriven audio and non-finite metrics.
- PR #139 remains Open / Draft; its base remains PR #138's feature branch at `d1c27af8a6dd62460fc85f9629d2921a8fbda780`.
- Focused validation Run `50020140881` was created for exact HEAD `fbb36d6c64e7ec54efb1140dd2c86926e17a6234`; status is pending at this update. No test pass is claimed until the run completes.
- No audio algorithm, threshold, model setting, user flow, APK, native source or device behavior was changed. MediaCodec decoding and temporary-file cleanup remain device/instrumentation evidence items; this JVM seam validates only the acceptance policy.
