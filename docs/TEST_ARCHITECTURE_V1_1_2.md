# Unified test architecture — AI Italian learning app 1.1.2

Status: user-approved architecture baseline; implementation is not yet claimed complete.

## 1. One unified test center, three execution modes

The app exposes one global **AI Performance & System Experience Center** under Tool Center. It is the only place where users manually launch system-wide or individual-module test suites and review the shared test history.

### A. Full system test — manual, global

- One action starts the complete applicable test plan across AI/provider routing, local models, speech recognition, speech synthesis, speaker profiles, OCR, data/storage and stability.
- Show scope and an estimated duration before starting.
- Execute in a safe dependency-aware order; do not run competing model workloads simultaneously.
- Mark unavailable or inapplicable cases as **Not tested / unavailable** or **Skipped / not applicable**. A skipped case is never a pass.
- Report each module and test case independently. The overall result must not hide a failed, skipped or device-only critical check.

### B. Individual module test — manual, global center only

- The user selects a module inside the unified test center (AI performance, local model, ASR, TTS, speaker cloning, OCR, data/storage, etc.) and starts only that module's suite.
- Do not place duplicate manual test-launch buttons in Tool Center category cards or feature pages. Feature pages may show health, progress, the latest relevant result and a navigation link to the unified test center; they do not own a second manual test entry.
- A module test must not trigger unrelated full-system tests.
- Feature-specific validation that is inherently part of a workflow (such as validating a newly created speaker profile) remains automatic and is not considered a separate manual test entry.

### C. Model activation smoke test — automatic

Trigger a lightweight activation check after a model is newly installed, updated or reloaded when applicable.

Check only what is needed to establish that the exact model artifact is usable:
1. artifact/file integrity and expected identity;
2. runtime initialization/load;
3. a minimal real inference or model-specific operation;
4. output validity and a clear failure reason.

This is not a full performance benchmark and must not automatically run the lengthy full test suite. Do not claim a model is operational based only on file presence or a successful download. Keep model activation status distinct from benchmark and physical-device acceptance.

## 2. Shared execution and result model

- Implement one shared test orchestration/result model. Module-specific executors own their real checks; the central center schedules them and aggregates results.
- Each test result records, where applicable: test ID/revision, module, app version, source/build SHA, device/Android version, model artifact and backend, start/end time, duration, outcome, skipped reason, error details and whether evidence is automated, emulator-based or physical-device-only.
- Outcomes distinguish **Passed**, **Failed**, **Not tested**, **Skipped/not applicable**, **Needs physical-device check** and **Cancelled**.
- Retain history centrally. A feature page may display its latest relevant result, but must not maintain a separate incompatible history.
- Reuse prior passing evidence only when the exact relevant source inputs, dependencies, configuration, model artifact and runtime assumptions remain unchanged. Preserve original tested commit and timestamp; never relabel old evidence as a fresh run.
- Support progress, elapsed time, cancellation and recoverable failure states. Navigation away from a screen must not silently cancel a background test; its ongoing state remains inspectable from the test center.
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

The AI prompt suite does not prove ASR, speaker extraction or TTS. Speech checks remain distinct and include the actual native/PCM/playback path where applicable.

## 4. UI placement and navigation

- Tool Center → category page → specific feature page is the standard navigation structure; avoid unnecessary deeper nesting.
- Tool Center's category landing page uses a responsive two-column grid of concise square/rounded cards. Category pages use short vertical feature lists; actual feature operations live on their specific pages.
- Keep the **AI Performance & System Experience Center** as the only global manual test entry.
- Keep the **Voice Center** as a functional category (ASR, TTS, speaker cloning and voice runtime status). It may show the latest voice result and a link to the test center, but no duplicate manual test-launch controls or separate test history.
- AI/model, OCR and data feature pages follow the same rule: show operational status and latest result; route manual test requests to the unified center.
- Model installation/management screens do not need a second test center. The model activation smoke test runs automatically after successful install/update/reload; its result is visible in the central history and relevant model page.

## 5. Privacy, safety and truthful reporting

- Use fixed synthetic prompts for AI performance tests by default.
- Never upload recordings, speaker embeddings, private learning history or the full vocabulary database as part of tests. Feature-specific local tests stay on-device unless the user separately enables and consents to the relevant cloud request.
- Do not trigger billable cloud inference unless the provider is explicitly enabled and the user has consented.
- Clearly separate automated checks from subjective teaching-quality feedback and real-device listening/recording checks.
- A CI build, file check, model load, PCM metadata check or playback-head completion alone must not be presented as proof of natural/intelligible sound or successful physical-device acceptance.

## 6. Acceptance criteria

- Exactly one global full-system test entry and one global individual-module test selector.
- One shared orchestration layer and one shared result history.
- Model activation smoke checks trigger automatically on relevant model lifecycle events and do not launch the full benchmark suite.
- Full test displays scope/estimated duration, progress, per-case outcomes, skipped items and failure details.
- Feature pages show relevant live status without duplicating manual test launch controls or test histories.
- Navigation does not lose a running test or its status.
- No skipped, unavailable, stale or device-only check is shown as passed.
- ROG Phone 7 physical-device checks remain a separately identified acceptance gate.

## User-requested portable diagnostic reports and TTS performance deferral — 2026-12-16

### Portable report from the unified Test Center
- The unified Test Center remains the only manual test-launch area and shared-history owner.
- Users must be able to view the latest run and per-case evidence in-app, then generate and export/share a portable report for support/ChatGPT review.
- Include app/source/build identity, device/Android/ABI, run timestamp, suite/module/case ID and revision, outcome, duration, evidence type, model artifact/backend, and available failure reasons.
- Include only real measurements. TTS fields should be captured separately where available: model/runtime load, saved speaker-feature read/decrypt, text preparation, synthesis start/end, first audio chunk only when genuinely observable, playback start, PCM duration, real-time factor, memory/PSS, thermal state and backend/thread configuration.
- Missing metrics must be marked **未采集** or null, never fabricated as 0. A PCM validity check must not be represented as audible-quality or voice-similarity acceptance.
- Provide readable UTF-8 text and structured JSON export (or equivalent), using Android save/share intents. Report generation must work for both full-system and individual-module runs and must preserve the evidence classification.
- Privacy rules: do not export prompts, generated answers, chat transcripts, recordings, PCM, speaker embeddings, API secrets, private learning data or vocabulary content. Cloud requests remain subject to explicit provider selection and consent.
- Keep one central history; feature pages may link to the center but must not create parallel histories or manual test launchers.

### TTS performance/fidelity scope boundary
- Dedicated TTS speed and voice-similarity optimization is deferred until after 1.1.2 functional closeout.
- Later work must instrument each stage, reproduce cold/warm behavior on ROG Phone 7, compare candidates under identical conditions, and separate engineering/runtime bottlenecks from model-quality limitations.
- Keep clone-only output. Preserve ZONOS3 and imported voice references; do not assume one model's speaker embedding is compatible with another.
- No system TTS fallback, new paid/cloud speech service, model replacement or unmeasured optimization is introduced by this report requirement.
