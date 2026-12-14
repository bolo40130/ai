# Unified test architecture — AI Italian learning app 1.1.2

Status: user-approved design baseline; implementation is not yet claimed complete.

## 1. One test center, three execution modes

The app exposes one unified **AI Performance & System Experience Center**. It is the central entry point for starting tests and reviewing their shared history. It does not duplicate module test logic.

### A. Full system test — manual

- One action starts the complete applicable system test plan across AI/provider routing, local models, speech recognition, speech synthesis, speaker profiles, OCR, data/storage and stability.
- Show the scope and estimated duration before starting.
- Run tests in a safe dependency-aware order; do not run competing model workloads simultaneously.
- Skip tests that are unavailable or inapplicable, and label them **Not tested / unavailable**. A skipped test is never a pass.
- Report each module and each test case independently, plus an overall result that cannot hide a failed or skipped critical check.

### B. Individual module test — manual

- Allow a user to run only the selected module's test suite (for example AI performance, local model, ASR, TTS, speaker cloning, OCR, or data/storage).
- Module screens may provide a shortcut to their own relevant test. These shortcuts call the same shared test runner and result store as the central test center; they must not implement parallel copies of the test logic.
- A module test must not trigger unrelated full-system tests.

### C. Model activation smoke test — automatic

Trigger a lightweight activation check after a model is newly installed, updated, or reloaded when applicable.

Check only what is needed to establish that the exact model artifact is usable:
1. artifact/file integrity and expected identity;
2. runtime initialization/load;
3. a minimal real inference or model-specific operation;
4. output validity and a clear failure reason.

This is not a full performance benchmark and must not automatically run the lengthy full test suite. Do not claim a model is operational based only on file presence or a successful download. Keep model activation status distinct from benchmark and physical-device acceptance.

## 2. Shared execution and result model

- Implement one shared test orchestration/result model. Module-specific test executors own their real checks; the central center schedules them and aggregates results.
- Each test result records, where applicable: test ID/revision, module, app version, source/build SHA, device/Android version, model artifact and backend, start/end time, duration, outcome, skipped reason, error details and whether the evidence is automated, emulator-based or physical-device-only.
- Outcomes must distinguish **Passed**, **Failed**, **Not tested**, **Skipped/not applicable**, **Needs physical-device check**, and **Cancelled**.
- Retain history centrally. A module screen may display its latest relevant result, but must not maintain a separate incompatible history.
- Reuse prior passing evidence only when the exact relevant source inputs, dependencies, configuration, model artifact and runtime assumptions remain unchanged. Preserve the original tested commit and timestamp; never relabel old evidence as a fresh run.
- Support progress, elapsed time, cancellation and recoverable failure states. Navigation away from a screen must not silently cancel a background test; the user can inspect its ongoing state from the test center.
- Do not display fabricated percentages, sample metrics or placeholder pass states.

## 3. Module ownership and scope

| Module | Example checks |
|---|---|
| AI and providers | Fixed prompt suite, real backend/model identity, stream first-chunk and end-to-end latency, answer validity |
| Local models | Artifact integrity, load/inference, residency, memory and supported thermal readings |
| Speech recognition (ASR) | Chinese/Italian recognition path, permission/recording lifecycle; real phrase accuracy needs device testing |
| Speech synthesis (TTS) | Native generation, valid non-silent PCM, AudioTrack playback state; audible quality needs listening |
| Speaker cloning | Import/preparation, feature extraction, encrypted persistence/recovery, profile-to-TTS usability |
| OCR | Image intake, text extraction and result handling using representative images |
| Data/storage | Persistence, backup/restore and integrity/recovery paths |

The AI prompt suite does not prove ASR, speaker extraction or TTS. Speech checks remain distinct and must include the actual native/PCM/playback path where applicable.

## 4. UI placement and navigation

- Tool Center → category page → specific feature page is the standard navigation structure; avoid unnecessary deeper nesting.
- Keep the **AI Performance & System Experience Center** as the single global test entry.
- Keep the **Voice Center** as a functional category (ASR, TTS, speaker cloning and voice runtime status). It can show the latest voice test status and link to the relevant test, but it does not host a duplicate test engine or separate history.
- Feature pages may expose contextual **Test this feature** actions. They invoke the shared module executor and publish results to the unified history.
- Model installation/management screens do not need a second test center. The model activation smoke test runs automatically after successful install/update/reload and its result is visible in the central history and the relevant model page.

## 5. Privacy, safety and truthful reporting

- Use fixed synthetic prompts for AI performance tests by default.
- Never upload recordings, speaker embeddings, private learning history or the full vocabulary database as part of tests. Feature-specific local tests stay on-device unless the user separately enables and consents to the relevant cloud request.
- Do not trigger billable cloud inference unless the provider is explicitly enabled and the user has consented.
- Clearly separate automated checks from subjective teaching-quality feedback and real-device listening/recording checks.
- A CI build, file check, model load, PCM metadata check or playback-head completion alone must not be presented as proof of natural/intelligible sound or successful physical-device acceptance.

## 6. Acceptance criteria

- Exactly one global full-system test entry and one shared result history.
- Individual module test shortcuts reuse the same orchestration and persistence.
- Model activation smoke checks trigger automatically on relevant model lifecycle events and do not launch the full benchmark suite.
- Full test displays scope/estimated duration, progress, per-case outcomes, skipped items and failure details.
- Navigation does not lose a running test or its status.
- No skipped, unavailable, stale or device-only check is shown as passed.
- The ROG Phone 7 physical-device checks remain a separately identified acceptance gate.

