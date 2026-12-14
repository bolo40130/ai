# Project Continuity Protocol

**Applies to:** AI Italian Learning App, all active release and feature branches.
**Purpose:** Preserve verified engineering state across long sessions, context limits, interruptions and new chat windows.

## 1. Sources of truth

Use this precedence order:
1. Live repository state: branch, HEAD SHA, PR base/head, CI/workflow runs and generated artifacts.
2. Active version development plan and frozen scope.
3. `DEVELOPMENT_RULES.md`, specialist architecture/specification documents and final audit checklist.
4. `PROJECT_HANDOFF.md` as the concise navigation snapshot into the above.
5. Chat history and memory are navigation aids only; they are never proof that code, tests, builds or uploads exist.

If the handoff conflicts with GitHub, CI or the active plan, the live repository/evidence wins. Correct the handoff before implementation continues.

## 2. Required state levels

Every feature/work package must report these independently:
- **Source:** implemented/reviewed at exact commit; distinguish partial from complete.
- **Tests:** exact test command/suite, tested commit, result, timestamp and gaps.
- **Build:** exact workflow/job, source SHA, artifact identity and result.
- **APK:** exact downloadable artifact URL, package/version/ABI and SHA-256 verified. A build job passing without a retrievable verified APK is not APK delivery.
- **Device acceptance:** device/model/OS, tested journey, outcome and remaining limitations.

Never promote one level into another. Source completion is not test completion; CI is not physical-device acceptance.

## 3. Bounded work-batch closeout

At the end of each coherent batch, or before a context/window transition:
1. Re-read applicable handbook, active plan, frozen scope and checklist.
2. Inspect live branch and HEAD; record exact SHA.
3. Record changed paths and concise behavior-level changes.
4. Record tests/builds actually run, exact tested SHA, results and logs/artifacts. Explicitly identify reused evidence and why inputs remain applicable.
5. List unresolved defects, risks, untested paths and device-only checks.
6. Identify the next smallest deliverable batch and its acceptance criterion.
7. Update `PROJECT_HANDOFF.md` in the same branch. Update the active plan/checklist when a work-package checkpoint or acceptance evidence changes.
8. Commit documentation changes. Do not claim the handoff is current until the commit is verified.

Do not create artificial commits or redundant builds just to create activity. Documentation-only changes do not require an Android build unless their changes affect build inputs.

## 4. Chat capacity and handoff

The chat platform may not reliably warn at a fixed context threshold and the assistant cannot guarantee automatic creation of a new chat. Therefore:
- Keep the handoff current at meaningful milestones, not only when the conversation is nearly full.
- When the conversation becomes long, the user opens a new chat, or work is interrupted, use the startup procedure below.
- The assistant must not claim that a new chat was created automatically.
- If an interruption occurs before a handoff update, the next session must reconstruct state from live repository and CI evidence rather than infer progress from chat text.

## 5. New-chat startup procedure (mandatory)

Before editing code or claiming progress:
1. Read `DEVELOPMENT_RULES.md`.
2. Read the active version plan, frozen scope, relevant specialist specifications and final audit checklist.
3. Read `PROJECT_CONTINUITY_PROTOCOL.md` and `PROJECT_HANDOFF.md`.
4. Query the live repository: confirm active branch, HEAD SHA, PR status/base/head and latest workflow runs/checks.
5. Compare the live state with the handoff's recorded branch/SHA. Inspect commits and changed files since that SHA if they differ.
6. Reconcile any mismatch and update the handoff.
7. State the verified current phase, actual blockers and next bounded task. Only then resume implementation.

Suggested first message in a new chat:

> Continue the AI Italian app from the repository, not from chat assumptions. First read DEVELOPMENT_RULES.md, the active version plan and frozen scope, PROJECT_CONTINUITY_PROTOCOL.md, PROJECT_HANDOFF.md, and the final audit checklist. Verify the live branch, HEAD SHA, PR and CI/workflow state. Reconcile any mismatch, report the exact current stage and next bounded task, then continue without expanding frozen scope.

## 6. Parallel work and conflict prevention

Parallelize only tasks with independent file ownership, test resources and integration boundaries.
- Assign one owner/workstream per shared file; do not make concurrent edits to the same file.
- Serialize Gradle packaging, shared emulator/device tests, release artifact generation and changes to shared integration configuration.
- Give each workstream a bounded deliverable, exact target branch/base SHA, owned paths, tests and handoff format.
- Integrate only after reviewing commits and resolving overlap. Re-run the smallest affected checks, then the planned coherent integration gate.
- Do not let parallel work bypass the active plan, frozen scope or dependency order.

## 7. Interruption, failure and recovery

For failed tests/builds, record the first failing step, exact SHA, logs, environment and whether the failure is reproducible. Classify as code defect, environment/tool failure, flaky test or unknown; do not silently relabel failure as pass.
After a fix, rerun the smallest affected check and required downstream gate. Reuse unaffected passing evidence only when all relevant inputs are unchanged and the original tested SHA is retained.
For a branch reset, rebase, force update or PR retarget, verify the resulting HEAD and dependency chain before continuing. Never discard user work or rewrite shared history merely to simplify a handoff.

## 8. Handoff quality rules

- Use absolute dates and timestamps with timezone where available.
- Prefer exact commit SHAs, workflow run IDs, job names, artifact URLs and checksums.
- Label estimates as estimates and plans as plans.
- Use explicit statuses: Done (evidence linked), In progress, Blocked, Not tested, Not applicable.
- Keep the handoff concise; put detailed reasoning in the version plan/checklist.
- Never put credentials, API keys, private audio, embeddings or other secrets in project documentation.

## 9. Project-specific guardrails

For 1.1.2, preserve the stacked 1.1.1 dependency and frozen scope. The final deliverable remains the integrated ARM64 native-enabled APK; standard APK, source-only changes or UI presence are not substitutes. ROG Phone 7 acceptance remains a separate evidence level. Do not start 1.1.3 feature work before the 1.1.2 candidate is delivered and user feedback is assessed.


## 10. Confirmed dual-track module execution policy (2026-12-14)

UI and functional work proceed in parallel by independent module; neither must finish globally before the other starts. Each module follows: real functional implementation/fix → UI refinement against actual behavior → module-level integration → focused tests and acceptance evidence. UI remains iterative after wiring and usage feedback. Parallelize only when file ownership, runtime state and integration boundaries are independent; serialize shared-file edits, Gradle builds and physical-device tests. This policy does not bypass the separate Stage 1 runtime/test and Stage 2 visual/navigation exit gates, frozen WP-A–WP-G scope, PR #138 dependency, or Stage 3 controlled global integration gate. Never use static/demo UI as a substitute for working behavior.
