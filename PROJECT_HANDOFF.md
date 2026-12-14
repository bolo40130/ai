# AI Italian App — Current Project Handoff

**Last verified handoff update:** 2026-12-14 (Europe/Rome)
**Repository:** `bolo40130/ai`
**Active work branch at handoff:** `feat/v1.1.2-speaker-perf`
**Recorded HEAD:** `76fc5165f7b34de3fb430a70a1922f459da0b487`
**Active product release:** 1.1.2
**Current phase:** Stage 1 — audit/integration/validation; not release-ready.

> This snapshot is a navigation aid, not live proof. On every resume, verify branch, HEAD, PR and CI against GitHub before editing. If live HEAD differs, reconcile commits and update this file.

## Release dependency and scope
- 1.1.2 is stacked on `feat/v1.1.1-gemini-groq-router`; PR #138 remains a dependency and must be integrated first or explicitly preserved as the parent during branch reconciliation.
- 1.1.2 PR #139: https://github.com/bolo40130/ai/pull/139 (Draft at last recorded check).
- Do not merge 1.1.2 directly into the 1.1.0 integration baseline while the 1.1.1 dependency is unresolved.
- Frozen scope: `docs/AI_ITALIAN_1_1_2_SCOPE_FREEZE.md`.
- Active plan: `V1_1_2_DEVELOPMENT_PLAN.md`.
- Final evidence ledger: `V1_1_2_FINAL_AUDIT_CHECKLIST.md`.

## Verified repository facts at last check
- Latest application-source commit recorded: `6345a1b5a8effdbaa409d35466f2cdec24852612` (ASR capture cleanup/dialog text).
- Recorded HEAD `76fc516...` was a test-center progress-document update, not an application-source change.
- The 1.1.2 plan and checklist contain source-review findings and multiple implementation checkpoints; read them before changing code.
- Earlier source checkpoint `b4a792db484e3677c4d36e00766f159d47a313c1` passed standard Android and ARM64 native CI at that time. This does **not** validate later source commits.
- At the last status review, the current HEAD had no matching CI workflow runs and no combined status checks. Recheck live status; do not repeat this as a current fact without verification.

## Stage status

| Stage | Status | Evidence / exit condition |
|---|---|---|
| 1. Audit and integration readiness | In progress | Complete source audit, connect real test runners, focused tests and current-source build validation. |
| 2. Speaker reliability | In progress / evidence incomplete | Source changes recorded in plan; JVM/instrumentation/native/device results must be verified at exact SHA. |
| 3. Performance instrumentation | Source iteration present; device evidence pending | Capture repeatable local/cloud metrics and establish ROG Phone 7 baseline. |
| 4. Measured tuning | Not complete | A/B evidence on target device; adopt only measured improvements. |
| 5. Integration and acceptance | Not started / not passed | Coherent Debug + ARM64 native build, artifact verification and physical-device acceptance. |

Do not treat this table as a replacement for the detailed checklist. Update it only after checking evidence.

## Known integration and validation gaps
- Unified test center: only `STORAGE-PERSISTENCE` was recorded as connected to an automatic runner at the last review; remaining runners need real completion-callback adapters. Unconnected tests must display Not tested.
- Latest source changes had not been proven by a current Android build at the last recorded check.
- UI redesign and persisted light/dark/follow-system theme acceptance were not complete at the last review.
- Emulator and ROG Phone 7 acceptance were not complete.
- No final APK artifact, APK SHA-256 or device acceptance was established by this handoff.

## Next bounded tasks
1. Verify the live branch/HEAD, PR #139 state and all CI/workflow runs. Update this handoff if any differ.
2. Re-read `DEVELOPMENT_RULES.md`, sections 1.1.2 and the mandatory project-handbook execution contract in the active plan, frozen scope, test architecture and final audit checklist.
3. Finish the real test-runner adapters and truthful Not tested behavior without introducing duplicate test engines.
4. Run the focused JVM tests for changed production/test code; then one coherent current-source Android Debug build and ARM64 native build at the authorized integration checkpoint.
5. Record exact test/build SHA and outcomes. Only then proceed to emulator/device validation and remaining frozen acceptance criteria.

## Required resume prompt
Continue the AI Italian app from the repository, not from chat assumptions. Read the development handbook, active 1.1.2 plan, frozen scope, continuity protocol, this handoff and final audit checklist. Verify live branch, HEAD, PR and CI/workflow state; reconcile this file first, then continue the next bounded task without expanding frozen scope.

## State classification
- Source: partial implementation exists; not all frozen criteria complete.
- Tests: evidence is mixed and commit-specific; latest-source full validation not established here.
- Build: no verified build for the recorded HEAD established here.
- APK: no final verified APK established here.
- Device acceptance: not completed.


## Documentation PR synchronization note — 2026-12-14 21:42 Europe/Rome

- Continuity documentation is proposed in PR #140: https://github.com/bolo40130/ai/pull/140.
- PR #140 was created against `feat/v1.1.2-speaker-perf`. At PR creation GitHub reported base SHA `6860aa4f507ffc9c03054d1e543414590d317541`, while this documentation branch was forked from `76fc5165f7b34de3fb430a70a1922f459da0b487`.
- Commit comparison reported the docs branch 5 commits ahead and 7 commits behind its base, with merge-base `76fc516...`. The base branch advanced during this work; therefore PR #140 remains Draft and must be synchronized/reconciled with the latest base before merge. Do not treat PR creation as integration.
- The application handoff facts above describe the recorded 1.1.2 source snapshot, not a claim that the current live base still has that exact HEAD. The mandatory resume procedure requires live verification.
